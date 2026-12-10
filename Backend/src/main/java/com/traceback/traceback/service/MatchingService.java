package com.traceback.traceback.service;

import com.traceback.traceback.dto.MatchingResponse;
import com.traceback.traceback.exception.ReportNotFoundException;
import com.traceback.traceback.model.FoundItem;
import com.traceback.traceback.model.ItemCategory;
import com.traceback.traceback.model.ItemMatch;
import com.traceback.traceback.model.LostReport;
import com.traceback.traceback.model.User;
import com.traceback.traceback.repository.FoundItemRepository;
import com.traceback.traceback.repository.ItemMatchRepository;
import com.traceback.traceback.repository.ItemRequestRepository;
import com.traceback.traceback.repository.LostReportRepository;
import com.traceback.traceback.repository.UserRepository;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@Service
public class MatchingService {

    private static final Set<String> STOP_WORDS = Set.of(
            "a", "an", "the", "with", "and", "or", "in", "on", "at", "near",
            "by", "of", "to", "for", "from", "is", "it", "its", "my", "was",
            "this", "that", "has", "have", "had", "around", "inside", "outside",
            "lost", "found", "item", "report", "please", "control"
    );

    private static final List<Set<ItemCategory>> RELATED_CATEGORIES = List.of(
            Set.of(ItemCategory.ACCESSORIES, ItemCategory.WALLET_AND_PURSE, ItemCategory.KEYS),
            Set.of(ItemCategory.ELECTRONICS, ItemCategory.ACCESSORIES),
            Set.of(ItemCategory.BOOKS_AND_NOTES, ItemCategory.DOCUMENTS, ItemCategory.ID_CARDS),
            Set.of(ItemCategory.BAGS, ItemCategory.PERSONAL_ITEMS),
            Set.of(ItemCategory.WATER_BOTTLES, ItemCategory.PERSONAL_ITEMS)
    );

    private static final List<Set<String>> RELATED_LOCATIONS = List.of(
            Set.of("MAIN_BLOCK", "CLASSROOMS", "SEMINAR_HALLS", "AUDITORIUM"),
            Set.of("COMPUTER_LABS", "ELECTRONICS_LABS"),
            Set.of("CANTEEN", "RESTROOMS"),
            Set.of("SPORTS_GROUND", "PARKING_AREA")
    );

    private final LostReportRepository lostReportRepository;
    private final FoundItemRepository foundItemRepository;
    private final UserRepository userRepository;
    private final ItemMatchRepository itemMatchRepository;
    private final ItemRequestRepository itemRequestRepository;
    private final NotificationService notificationService;

    @Value("${app.matching.weight.title:40}")
    private double titleWeight;

    @Value("${app.matching.weight.description:30}")
    private double descriptionWeight;

    @Value("${app.matching.weight.category:20}")
    private double categoryWeight;

    @Value("${app.matching.weight.location:10}")
    private double locationWeight;

    @Value("${app.matching.date-window-days:7}")
    private long dateWindowDays;

    @Value("${app.matching.min-score:60}")
    private int minScore;

    @Value("${app.matching.min-title-similarity:0.25}")
    private double minTitleSimilarity;

    public MatchingService(
            LostReportRepository lostReportRepository,
            FoundItemRepository foundItemRepository,
            UserRepository userRepository,
            ItemMatchRepository itemMatchRepository,
            ItemRequestRepository itemRequestRepository,
            NotificationService notificationService
    ) {
        this.lostReportRepository = lostReportRepository;
        this.foundItemRepository = foundItemRepository;
        this.userRepository = userRepository;
        this.itemMatchRepository = itemMatchRepository;
        this.itemRequestRepository = itemRequestRepository;
        this.notificationService = notificationService;
    }

    /**
     * Returns all active potential matches across all OPEN lost reports owned by the user.
     */
    public List<MatchingResponse> getMyMatches(String email) {
        User user = getUser(email);

        List<LostReport> openReports = lostReportRepository.findByUserId(user.getId())
                .stream()
                .filter(report -> !report.isArchived() && "OPEN".equals(report.getStatus()))
                .toList();

        List<FoundItem> availableItems = foundItemRepository.findByStatus("AVAILABLE")
                .stream()
                .filter(item -> !item.isArchived())
                .toList();
        Map<String, MatchingResponse> results = new LinkedHashMap<>();

        for (LostReport report : openReports) {
            if (report.getLostDate() == null) {
                continue;
            }
            List<MatchingResponse> reportMatches = evaluateAndSyncForLostReport(report, availableItems);
            for (MatchingResponse match : reportMatches) {
                String key = match.getLostReportId() + ":" + match.getFoundItemId();
                results.putIfAbsent(key, match);
            }
        }

        return results.values().stream()
                .sorted(Comparator.comparingInt(MatchingResponse::getMatchScore).reversed())
                .toList();
    }

    /**
     * Returns all potential matches for a specific OPEN lost report owned by the user.
     */
    public List<MatchingResponse> findMatches(String reportId, String email) {
        User user = getUser(email);

        LostReport lostReport = lostReportRepository.findById(reportId)
                .orElseThrow(() -> new ReportNotFoundException("Lost report not found"));

        if (!Objects.equals(lostReport.getUserId(), user.getId())) {
            throw new AccessDeniedException("You can only search matches for your own lost reports");
        }

        if (lostReport.isArchived() || !"OPEN".equals(lostReport.getStatus())) {
            throw new IllegalArgumentException("Matches are available only for open lost reports");
        }

        if (lostReport.getLostDate() == null) {
            throw new IllegalArgumentException("Lost report date is missing");
        }

        List<FoundItem> availableItems = foundItemRepository.findByStatus("AVAILABLE")
                .stream()
                .filter(item -> !item.isArchived())
                .toList();
        return evaluateAndSyncForLostReport(lostReport, availableItems);
    }

    /**
     * Synchronizes matches and sends match notifications when a new LostReport is created.
     */
    public void syncMatchesForLostReport(LostReport lostReport) {
        if (lostReport == null || lostReport.isArchived()
                || !"OPEN".equals(lostReport.getStatus())
                || lostReport.getLostDate() == null) {
            return;
        }
        List<FoundItem> availableItems = foundItemRepository.findByStatus("AVAILABLE")
                .stream()
                .filter(item -> !item.isArchived())
                .toList();
        evaluateAndSyncForLostReport(lostReport, availableItems);
    }

    /**
     * Synchronizes matches and sends match notifications when a new FoundItem is registered.
     */
    public void syncMatchesForFoundItem(FoundItem foundItem) {
        if (foundItem == null || foundItem.isArchived()
                || !"AVAILABLE".equals(foundItem.getStatus())
                || foundItem.getFoundDate() == null) {
            return;
        }
        List<LostReport> openReports = lostReportRepository.findByStatus("OPEN")
                .stream()
                .filter(report -> !report.isArchived())
                .toList();
        for (LostReport lostReport : openReports) {
            if (lostReport.getLostDate() == null) {
                continue;
            }
            evaluateSinglePair(lostReport, foundItem);
        }
    }

    public void removeMatchesForLostReport(String lostReportId) {
        if (lostReportId != null) {
            itemMatchRepository.deleteByLostReportId(lostReportId);
        }
    }

    public void removeMatchesForFoundItem(String foundItemId) {
        if (foundItemId != null) {
            itemMatchRepository.deleteByFoundItemId(foundItemId);
        }
    }

    /**
     * Checks whether a user owns at least one OPEN lost report that matches the given found item.
     * Used by ImageService to authorize protected found item image visibility for eligible claimants.
     */
    public boolean isUserMatchedToFoundItem(String userId, String foundItemId) {
        if (userId == null || foundItemId == null) {
            return false;
        }

        if (itemMatchRepository.existsByLostOwnerIdAndFoundItemId(userId, foundItemId)) {
            return true;
        }

        FoundItem foundItem = foundItemRepository.findById(foundItemId).orElse(null);
        if (foundItem == null || !"AVAILABLE".equals(foundItem.getStatus()) || foundItem.getFoundDate() == null) {
            return false;
        }

        List<LostReport> userOpenReports = lostReportRepository.findByUserId(userId).stream()
                .filter(report -> "OPEN".equals(report.getStatus()) && report.getLostDate() != null)
                .toList();

        for (LostReport report : userOpenReports) {
            if (scorePair(report, foundItem) != null) {
                return true;
            }
        }
        return false;
    }

    private List<MatchingResponse> evaluateAndSyncForLostReport(
            LostReport lostReport,
            List<FoundItem> availableItems
    ) {
        List<MatchingResponse> matches = new ArrayList<>();

        for (FoundItem foundItem : availableItems) {
            ItemMatch persisted = evaluateSinglePair(lostReport, foundItem);
            if (persisted != null) {
                boolean alreadyRequested = itemRequestRepository.existsByLostReportIdAndFoundItemId(
                        lostReport.getId(),
                        foundItem.getId()
                );
                matches.add(toMatchingResponse(persisted, lostReport, foundItem, alreadyRequested));
            }
        }

        matches.sort(Comparator.comparingInt(MatchingResponse::getMatchScore).reversed());
        return matches;
    }

    private ItemMatch evaluateSinglePair(LostReport lostReport, FoundItem foundItem) {
        if (Objects.equals(lostReport.getUserId(), foundItem.getUserId())) {
            return null;
        }

        MatchScoreResult result = scorePair(lostReport, foundItem);
        if (result == null) {
            itemMatchRepository.findByLostReportIdAndFoundItemId(lostReport.getId(), foundItem.getId())
                    .ifPresent(itemMatchRepository::delete);
            return null;
        }

        LocalDateTime now = LocalDateTime.now();
        ItemMatch existing = itemMatchRepository
                .findByLostReportIdAndFoundItemId(lostReport.getId(), foundItem.getId())
                .orElse(null);

        if (existing != null) {
            existing.setMatchScore(result.score);
            existing.setMatchExplanation(result.explanation);
            existing.setUpdatedAt(now);
            ItemMatch saved = itemMatchRepository.save(existing);
            if (!saved.isNotified()) {
                sendMatchNotification(saved, lostReport, foundItem);
            }
            return saved;
        }

        ItemMatch match = new ItemMatch();
        match.setLostReportId(lostReport.getId());
        match.setFoundItemId(foundItem.getId());
        match.setLostOwnerId(lostReport.getUserId());
        match.setFoundOwnerId(foundItem.getUserId());
        match.setMatchScore(result.score);
        match.setMatchExplanation(result.explanation);
        match.setNotified(true);
        match.setCreatedAt(now);
        match.setUpdatedAt(now);

        ItemMatch saved = itemMatchRepository.save(match);
        sendMatchNotification(saved, lostReport, foundItem);
        return saved;
    }

    private void sendMatchNotification(ItemMatch match, LostReport lostReport, FoundItem foundItem) {
        User owner = userRepository.findById(lostReport.getUserId()).orElse(null);
        if (owner != null && !owner.isMatchNotificationsEnabled()) {
            return;
        }

        String title = "Potential Match Found";
        String message = String.format(
                "A found item (%s: \"%s\") matched your lost report \"%s\" with a %d%% similarity score.",
                foundItem.getFoundNumber(),
                foundItem.getTitle(),
                lostReport.getTitle(),
                match.getMatchScore()
        );

        notificationService.createNotification(
                lostReport.getUserId(),
                title,
                message,
                "MATCH_FOUND",
                null,
                lostReport.getId(),
                foundItem.getId()
        );

        if (!match.isNotified()) {
            match.setNotified(true);
            itemMatchRepository.save(match);
        }
    }

    private MatchScoreResult scorePair(LostReport lostReport, FoundItem foundItem) {
        if (lostReport.getLostDate() == null || foundItem.getFoundDate() == null) {
            return null;
        }

        long daysApart = Math.abs(ChronoUnit.DAYS.between(
                lostReport.getLostDate().toLocalDate(),
                foundItem.getFoundDate().toLocalDate()
        ));

        if (daysApart > dateWindowDays) {
            return null;
        }

        double nameSim = computeTitleSimilarity(lostReport.getTitle(), foundItem.getTitle());
        if (nameSim < minTitleSimilarity) {
            return null;
        }

        double descSim = computeDescriptionSimilarity(lostReport.getDescription(), foundItem.getDescription());
        double categorySim = computeCategorySimilarity(lostReport.getCategory(), foundItem.getCategory());
        double locationSim = computeLocationSimilarity(lostReport.getLocation(), foundItem.getLocation());

        double weightTotal = titleWeight + descriptionWeight + categoryWeight + locationWeight;
        if (weightTotal <= 0) {
            weightTotal = 100.0;
        }

        double rawScore = (nameSim * titleWeight
                + descSim * descriptionWeight
                + categorySim * categoryWeight
                + locationSim * locationWeight) / weightTotal * 100.0;

        // Penalize completely mismatched categories so unrelated items do not false-match
        if (categorySim == 0.0) {
            rawScore *= 0.65;
        }

        int finalScore = (int) Math.round(Math.min(100.0, Math.max(0.0, rawScore)));
        if (finalScore < minScore) {
            return null;
        }

        String explanation = buildExplanation(nameSim, descSim, categorySim, locationSim, daysApart);
        return new MatchScoreResult(finalScore, explanation);
    }

    private String buildExplanation(
            double nameSim,
            double descSim,
            double categorySim,
            double locationSim,
            long daysApart
    ) {
        List<String> parts = new ArrayList<>();
        parts.add("Name match " + Math.round(nameSim * 100) + "%");
        if (descSim > 0.1) {
            parts.add("Description match " + Math.round(descSim * 100) + "%");
        }
        if (categorySim == 1.0) {
            parts.add("Same category");
        } else if (categorySim > 0.0) {
            parts.add("Related category");
        }
        if (locationSim == 1.0) {
            parts.add("Same location");
        } else if (locationSim > 0.0) {
            parts.add("Nearby campus area");
        }
        parts.add(daysApart == 0 ? "Same day" : daysApart + (daysApart == 1 ? " day apart" : " days apart"));
        return String.join(" · ", parts);
    }

    private double computeTitleSimilarity(String a, String b) {
        String normA = normalizeText(a);
        String normB = normalizeText(b);
        if (normA.isEmpty() || normB.isEmpty()) {
            return 0.0;
        }

        String compactA = normA.replace(" ", "");
        String compactB = normB.replace(" ", "");
        double compactScore = Math.max(
                jaroWinkler(compactA, compactB),
                normalizedLevenshtein(compactA, compactB)
        );

        List<String> tokensA = meaningfulTokens(normA, false);
        List<String> tokensB = meaningfulTokens(normB, false);
        double tokenF1 = softTokenF1(tokensA, tokensB);
        double jw = jaroWinkler(normA, normB);

        return Math.min(1.0, Math.max(compactScore * 0.98, 0.45 * jw + 0.55 * tokenF1));
    }

    private double computeDescriptionSimilarity(String a, String b) {
        String normA = normalizeText(a);
        String normB = normalizeText(b);
        if (normA.isEmpty() || normB.isEmpty()) {
            return 0.0;
        }

        List<String> tokensA = meaningfulTokens(normA, true);
        List<String> tokensB = meaningfulTokens(normB, true);
        if (tokensA.isEmpty() || tokensB.isEmpty()) {
            return jaroWinkler(normA, normB) * 0.5;
        }

        return softTokenF1(tokensA, tokensB);
    }

    private double computeCategorySimilarity(ItemCategory catA, ItemCategory catB) {
        if (catA == null || catB == null) {
            return 0.0;
        }
        if (catA == catB) {
            return 1.0;
        }
        for (Set<ItemCategory> group : RELATED_CATEGORIES) {
            if (group.contains(catA) && group.contains(catB)) {
                return 0.35;
            }
        }
        return 0.0;
    }

    private double computeLocationSimilarity(String locA, String locB) {
        if (locA == null || locB == null) {
            return 0.0;
        }
        String a = locA.trim().toUpperCase(Locale.ROOT);
        String b = locB.trim().toUpperCase(Locale.ROOT);
        if (a.equals(b)) {
            return 1.0;
        }
        if ("OTHER_CAMPUS_AREAS".equals(a) || "OTHER_CAMPUS_AREAS".equals(b)) {
            return 0.4;
        }
        for (Set<String> group : RELATED_LOCATIONS) {
            if (group.contains(a) && group.contains(b)) {
                return 0.5;
            }
        }
        return 0.0;
    }

    private String normalizeText(String input) {
        if (input == null) {
            return "";
        }
        return input.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9\\s]", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }

    private List<String> meaningfulTokens(String normalized, boolean filterStopWords) {
        if (normalized.isEmpty()) {
            return List.of();
        }
        return Arrays.stream(normalized.split(" "))
                .map(this::stemToken)
                .filter(token -> !token.isEmpty())
                .filter(token -> !filterStopWords || (token.length() > 1 && !STOP_WORDS.contains(token)))
                .distinct()
                .toList();
    }

    private String stemToken(String token) {
        if (token.length() > 4 && token.endsWith("ies")) {
            return token.substring(0, token.length() - 3) + "y";
        }
        if (token.length() > 4 && token.endsWith("es") && !token.endsWith("ses")) {
            return token.substring(0, token.length() - 2);
        }
        if (token.length() > 4 && token.endsWith("s") && !token.endsWith("ss")) {
            return token.substring(0, token.length() - 1);
        }
        return token;
    }

    private double softTokenF1(List<String> tokensA, List<String> tokensB) {
        if (tokensA.isEmpty() || tokensB.isEmpty()) {
            return 0.0;
        }
        double sumA = averageBestTokenMatch(tokensA, tokensB);
        double sumB = averageBestTokenMatch(tokensB, tokensA);
        if (sumA + sumB == 0.0) {
            return 0.0;
        }
        return (2.0 * sumA * sumB) / (sumA + sumB);
    }

    private double averageBestTokenMatch(List<String> source, List<String> target) {
        double total = 0.0;
        for (String token : source) {
            double best = 0.0;
            for (String candidate : target) {
                if (token.equals(candidate)) {
                    best = 1.0;
                    break;
                }
                double sim = Math.max(jaroWinkler(token, candidate), normalizedLevenshtein(token, candidate));
                if (sim >= 0.82 && sim > best) {
                    best = sim;
                }
            }
            total += best;
        }
        return total / source.size();
    }

    private double normalizedLevenshtein(String s1, String s2) {
        int maxLen = Math.max(s1.length(), s2.length());
        if (maxLen == 0) {
            return 1.0;
        }
        int[] prev = new int[s2.length() + 1];
        int[] curr = new int[s2.length() + 1];
        for (int j = 0; j <= s2.length(); j++) {
            prev[j] = j;
        }
        for (int i = 1; i <= s1.length(); i++) {
            curr[0] = i;
            for (int j = 1; j <= s2.length(); j++) {
                int cost = s1.charAt(i - 1) == s2.charAt(j - 1) ? 0 : 1;
                curr[j] = Math.min(Math.min(curr[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost);
            }
            int[] tmp = prev;
            prev = curr;
            curr = tmp;
        }
        return 1.0 - ((double) prev[s2.length()] / maxLen);
    }

    private double jaroWinkler(String s1, String s2) {
        if (s1.equals(s2)) {
            return 1.0;
        }
        int len1 = s1.length();
        int len2 = s2.length();
        if (len1 == 0 || len2 == 0) {
            return 0.0;
        }
        int matchDistance = Math.max(0, Math.max(len1, len2) / 2 - 1);
        boolean[] s1Matches = new boolean[len1];
        boolean[] s2Matches = new boolean[len2];

        int matches = 0;
        for (int i = 0; i < len1; i++) {
            int start = Math.max(0, i - matchDistance);
            int end = Math.min(i + matchDistance + 1, len2);
            for (int j = start; j < end; j++) {
                if (!s2Matches[j] && s1.charAt(i) == s2.charAt(j)) {
                    s1Matches[i] = true;
                    s2Matches[j] = true;
                    matches++;
                    break;
                }
            }
        }
        if (matches == 0) {
            return 0.0;
        }
        double t = 0.0;
        int k = 0;
        for (int i = 0; i < len1; i++) {
            if (s1Matches[i]) {
                while (!s2Matches[k]) {
                    k++;
                }
                if (s1.charAt(i) != s2.charAt(k)) {
                    t += 1.0;
                }
                k++;
            }
        }
        double jaro = ((double) matches / len1 + (double) matches / len2 + (matches - t / 2.0) / matches) / 3.0;
        int prefix = 0;
        int maxPrefix = Math.min(4, Math.min(len1, len2));
        while (prefix < maxPrefix && s1.charAt(prefix) == s2.charAt(prefix)) {
            prefix++;
        }
        return jaro + 0.1 * prefix * (1.0 - jaro);
    }

    private MatchingResponse toMatchingResponse(
            ItemMatch match,
            LostReport lostReport,
            FoundItem foundItem,
            boolean alreadyRequested
    ) {
        return new MatchingResponse(
                match.getId(),
                lostReport.getId(),
                lostReport.getComplaintNumber(),
                lostReport.getTitle(),
                foundItem.getId(),
                foundItem.getFoundNumber(),
                foundItem.getTitle(),
                foundItem.getDescription(),
                foundItem.getCategory(),
                foundItem.getLocation(),
                foundItem.getFoundDate(),
                foundItem.getImageId(),
                match.getMatchScore(),
                match.getMatchExplanation(),
                alreadyRequested
        );
    }

    private User getUser(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
    }

    private static class MatchScoreResult {
        private final int score;
        private final String explanation;

        private MatchScoreResult(int score, String explanation) {
            this.score = score;
            this.explanation = explanation;
        }
    }
}

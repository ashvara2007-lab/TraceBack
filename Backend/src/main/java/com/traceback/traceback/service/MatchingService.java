package com.traceback.traceback.service;

import com.traceback.traceback.dto.MatchingResponse;
import com.traceback.traceback.exception.ReportNotFoundException;
import com.traceback.traceback.model.FoundItem;
import com.traceback.traceback.model.ItemMatch;
import com.traceback.traceback.model.ItemRequest;
import com.traceback.traceback.model.LostReport;
import com.traceback.traceback.model.RequestStatus;
import com.traceback.traceback.model.User;
import com.traceback.traceback.repository.FoundItemRepository;
import com.traceback.traceback.repository.ItemMatchRepository;
import com.traceback.traceback.repository.ItemRequestRepository;
import com.traceback.traceback.repository.LostReportRepository;
import com.traceback.traceback.repository.UserRepository;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class MatchingService {

    private final LostReportRepository lostReportRepository;
    private final FoundItemRepository foundItemRepository;
    private final UserRepository userRepository;
    private final ItemMatchRepository itemMatchRepository;
    private final ItemRequestRepository itemRequestRepository;
    private final NotificationService notificationService;
    private final ItemSimilarityCalculator similarityCalculator;

    public MatchingService(
            LostReportRepository lostReportRepository,
            FoundItemRepository foundItemRepository,
            UserRepository userRepository,
            ItemMatchRepository itemMatchRepository,
            ItemRequestRepository itemRequestRepository,
            NotificationService notificationService,
            ItemSimilarityCalculator similarityCalculator
    ) {
        this.lostReportRepository = lostReportRepository;
        this.foundItemRepository = foundItemRepository;
        this.userRepository = userRepository;
        this.itemMatchRepository = itemMatchRepository;
        this.itemRequestRepository = itemRequestRepository;
        this.notificationService = notificationService;
        this.similarityCalculator = similarityCalculator;
    }

    /**
     * Read-only lookup of active persisted matches for the authenticated user.
     * Avoids full-collection similarity recomputation and write side effects on GET.
     */
    public List<MatchingResponse> getMyMatches(String email) {
        User user = getUser(email);
        List<ItemMatch> stored = itemMatchRepository.findByLostOwnerIdOrderByMatchScoreDesc(user.getId());
        return hydrateActiveMatches(stored, user.getId());
    }

    /**
     * Read-only lookup of active persisted matches for a specific OPEN lost report owned by the user.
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

        List<ItemMatch> stored = itemMatchRepository.findByLostReportIdOrderByMatchScoreDesc(reportId);
        return hydrateActiveMatches(stored, user.getId());
    }

    /**
     * Lightweight read-only active match count for dashboard summary without similarity recomputation.
     */
    public long countActiveMatchesForOwner(String ownerId) {
        if (ownerId == null) {
            return 0L;
        }
        List<ItemMatch> stored = itemMatchRepository.findByLostOwnerIdOrderByMatchScoreDesc(ownerId);
        if (stored.isEmpty()) {
            return 0L;
        }
        return hydrateActiveMatches(stored, ownerId).size();
    }

    /**
     * Evaluates date-windowed candidate found items and persists/notifies matches when a LostReport is created.
     */
    public void syncMatchesForLostReport(LostReport lostReport) {
        if (lostReport == null || lostReport.isArchived()
                || !"OPEN".equals(lostReport.getStatus())
                || lostReport.getLostDate() == null) {
            return;
        }
        long windowDays = Math.max(0L, similarityCalculator.getDateWindowDays());
        LocalDateTime start = lostReport.getLostDate().minusDays(windowDays);
        LocalDateTime end = lostReport.getLostDate().plusDays(windowDays);

        List<FoundItem> candidates = foundItemRepository.findActiveCandidatesInDateWindow("AVAILABLE", start, end);
        ItemSimilarityCalculator.PreparedItem preparedLost = similarityCalculator.prepare(lostReport);

        for (FoundItem foundItem : candidates) {
            ItemSimilarityCalculator.PreparedItem preparedFound = similarityCalculator.prepare(foundItem);
            evaluateSinglePair(lostReport, preparedLost, foundItem, preparedFound);
        }
    }

    /**
     * Evaluates date-windowed candidate open lost reports and persists/notifies matches when a FoundItem is created.
     */
    public void syncMatchesForFoundItem(FoundItem foundItem) {
        if (foundItem == null || foundItem.isArchived()
                || !"AVAILABLE".equals(foundItem.getStatus())
                || foundItem.getFoundDate() == null) {
            return;
        }
        long windowDays = Math.max(0L, similarityCalculator.getDateWindowDays());
        LocalDateTime start = foundItem.getFoundDate().minusDays(windowDays);
        LocalDateTime end = foundItem.getFoundDate().plusDays(windowDays);

        List<LostReport> candidates = lostReportRepository.findActiveCandidatesInDateWindow("OPEN", start, end);
        ItemSimilarityCalculator.PreparedItem preparedFound = similarityCalculator.prepare(foundItem);

        for (LostReport lostReport : candidates) {
            ItemSimilarityCalculator.PreparedItem preparedLost = similarityCalculator.prepare(lostReport);
            evaluateSinglePair(lostReport, preparedLost, foundItem, preparedFound);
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
     * Checks whether a user owns at least one active OPEN lost report matched to the given AVAILABLE found item,
     * and has not been rejected on a claim for that found item.
     */
    public boolean isUserMatchedToFoundItem(String userId, String foundItemId) {
        if (userId == null || foundItemId == null) {
            return false;
        }

        FoundItem foundItem = foundItemRepository.findById(foundItemId).orElse(null);
        if (foundItem == null
                || foundItem.isArchived()
                || !"AVAILABLE".equals(foundItem.getStatus())
                || foundItem.getFoundDate() == null) {
            return false;
        }

        if (itemRequestRepository.existsByClaimantIdAndFoundItemIdAndStatus(
                userId, foundItemId, RequestStatus.REJECTED)) {
            return false;
        }

        List<LostReport> userOpenReports = lostReportRepository.findByUserId(userId).stream()
                .filter(report -> !report.isArchived()
                        && "OPEN".equals(report.getStatus())
                        && report.getLostDate() != null)
                .toList();

        if (userOpenReports.isEmpty()) {
            return false;
        }

        ItemSimilarityCalculator.PreparedItem preparedFound = null;
        for (LostReport report : userOpenReports) {
            if (itemMatchRepository.findByLostReportIdAndFoundItemId(report.getId(), foundItemId).isPresent()) {
                return true;
            }
            if (preparedFound == null) {
                preparedFound = similarityCalculator.prepare(foundItem);
            }
            if (similarityCalculator.score(similarityCalculator.prepare(report), preparedFound) != null) {
                return true;
            }
        }
        return false;
    }

    /**
     * Batch-computes the set of AVAILABLE foundItemIds that viewerId is authorized to view via matches.
     */
    public Set<String> getAuthorizedMatchedFoundItemIds(String userId) {
        if (userId == null) {
            return Set.of();
        }
        List<ItemMatch> stored = itemMatchRepository.findByLostOwnerIdOrderByMatchScoreDesc(userId);
        if (stored.isEmpty()) {
            return Set.of();
        }
        return hydrateActiveMatches(stored, userId).stream()
                .map(MatchingResponse::getFoundItemId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
    }

    public static String computeConfidenceLevel(int score) {
        return ItemSimilarityCalculator.computeConfidenceLevel(score);
    }

    private List<MatchingResponse> hydrateActiveMatches(List<ItemMatch> storedMatches, String ownerId) {
        if (storedMatches == null || storedMatches.isEmpty()) {
            return List.of();
        }

        Set<String> lostIds = new HashSet<>();
        Set<String> foundIds = new HashSet<>();
        for (ItemMatch match : storedMatches) {
            if (match.getLostReportId() != null) lostIds.add(match.getLostReportId());
            if (match.getFoundItemId() != null) foundIds.add(match.getFoundItemId());
        }

        Map<String, LostReport> lostMap = new HashMap<>();
        lostReportRepository.findAllById(lostIds).forEach(r -> lostMap.put(r.getId(), r));

        Map<String, FoundItem> foundMap = new HashMap<>();
        foundItemRepository.findAllById(foundIds).forEach(f -> foundMap.put(f.getId(), f));

        Set<String> requestedPairs = new HashSet<>();
        Set<String> rejectedFoundIds = new HashSet<>();
        for (ItemRequest req : itemRequestRepository.findByClaimantId(ownerId)) {
            requestedPairs.add(req.getLostReportId() + ":" + req.getFoundItemId());
            if (req.getStatus() == RequestStatus.REJECTED && req.getFoundItemId() != null) {
                rejectedFoundIds.add(req.getFoundItemId());
            }
        }

        Map<String, MatchingResponse> deduped = new LinkedHashMap<>();
        for (ItemMatch match : storedMatches) {
            LostReport lost = lostMap.get(match.getLostReportId());
            FoundItem found = foundMap.get(match.getFoundItemId());
            if (lost == null || found == null) {
                continue;
            }
            if (lost.isArchived() || !"OPEN".equals(lost.getStatus())) {
                continue;
            }
            if (found.isArchived() || !"AVAILABLE".equals(found.getStatus())) {
                continue;
            }
            if (Objects.equals(lost.getUserId(), found.getUserId()) || rejectedFoundIds.contains(found.getId())) {
                continue;
            }
            String pairKey = lost.getId() + ":" + found.getId();
            boolean alreadyRequested = requestedPairs.contains(pairKey);
            deduped.putIfAbsent(pairKey, toMatchingResponse(match, lost, found, alreadyRequested));
        }

        return new ArrayList<>(deduped.values());
    }

    private ItemMatch evaluateSinglePair(
            LostReport lostReport,
            ItemSimilarityCalculator.PreparedItem preparedLost,
            FoundItem foundItem,
            ItemSimilarityCalculator.PreparedItem preparedFound
    ) {
        if (Objects.equals(lostReport.getUserId(), foundItem.getUserId())) {
            return null;
        }

        ItemSimilarityCalculator.MatchScoreResult result = similarityCalculator.score(preparedLost, preparedFound);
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
            existing.setMatchScore(result.getScore());
            existing.setConfidenceLevel(result.getConfidenceLevel());
            existing.setMatchExplanation(result.getExplanation());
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
        match.setMatchScore(result.getScore());
        match.setConfidenceLevel(result.getConfidenceLevel());
        match.setMatchExplanation(result.getExplanation());
        match.setNotified(true);
        match.setCreatedAt(now);
        match.setUpdatedAt(now);

        ItemMatch saved;
        try {
            saved = itemMatchRepository.save(match);
        } catch (DuplicateKeyException ignored) {
            saved = itemMatchRepository
                    .findByLostReportIdAndFoundItemId(lostReport.getId(), foundItem.getId())
                    .orElse(null);
            if (saved == null) {
                return null;
            }
            if (!saved.isNotified()) {
                sendMatchNotification(saved, lostReport, foundItem);
            }
            return saved;
        }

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

    private MatchingResponse toMatchingResponse(
            ItemMatch match,
            LostReport lostReport,
            FoundItem foundItem,
            boolean alreadyRequested
    ) {
        MatchingResponse response = new MatchingResponse(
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
        String confidence = match.getConfidenceLevel();
        if (confidence == null || confidence.isBlank()) {
            confidence = computeConfidenceLevel(match.getMatchScore());
        }
        response.setConfidenceLevel(confidence);
        return response;
    }

    private User getUser(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
    }
}

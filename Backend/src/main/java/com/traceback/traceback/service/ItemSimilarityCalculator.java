package com.traceback.traceback.service;

import com.traceback.traceback.model.FoundItem;
import com.traceback.traceback.model.ItemCategory;
import com.traceback.traceback.model.LostReport;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Isolated, unit-testable hybrid text/metadata similarity scoring engine.
 * Supports pre-tokenizing items so batch comparisons avoid repeated normalization and stemming.
 */
@Component
public class ItemSimilarityCalculator {

    private static final Set<String> STOP_WORDS = Set.of(
            "a", "an", "the", "with", "and", "or", "in", "on", "at", "near",
            "by", "of", "to", "for", "from", "is", "it", "its", "my", "was",
            "this", "that", "has", "have", "had", "around", "inside", "outside",
            "lost", "found", "item", "report", "please", "control"
    );

    private static final List<Set<ItemCategory>> RELATED_CATEGORIES = List.of(
            Set.of(ItemCategory.ACCESSORIES, ItemCategory.KEYS, ItemCategory.DOCUMENTS),
            Set.of(ItemCategory.ELECTRONICS, ItemCategory.ACCESSORIES),
            Set.of(ItemCategory.BOOKS_AND_NOTES, ItemCategory.DOCUMENTS),
            Set.of(ItemCategory.BAGS, ItemCategory.PERSONAL_ITEMS),
            Set.of(ItemCategory.WATER_BOTTLES, ItemCategory.PERSONAL_ITEMS),
            Set.of(ItemCategory.SPORTS_EQUIPMENT, ItemCategory.BAGS, ItemCategory.CLOTHING)
    );

    private static final Map<String, String> COMPOUND_PHRASES = Map.ofEntries(
            Map.entry("one plus", "oneplus"),
            Map.entry("ear buds", "earbuds"),
            Map.entry("ear phones", "earphones"),
            Map.entry("head phones", "headphones"),
            Map.entry("neck band", "neckband"),
            Map.entry("power bank", "powerbank"),
            Map.entry("id card", "idcard"),
            Map.entry("water bottle", "waterbottle"),
            Map.entry("key chain", "keychain"),
            Map.entry("key ring", "keyring"),
            Map.entry("smart watch", "smartwatch"),
            Map.entry("ray ban", "rayban"),
            Map.entry("air pods", "airpods")
    );

    private static final List<Set<String>> SYNONYM_GROUPS = List.of(
            Set.of("earbud", "earphone", "headphone", "headset", "airpod", "pod", "neckband", "tws", "airdope", "bud"),
            Set.of("wireles", "wireless", "bluetooth", "bt", "cordless"),
            Set.of("bag", "backpack", "rucksack", "knapsack", "satchel", "tote", "luggage", "suitcase", "duffel", "sack"),
            Set.of("wallet", "purse", "cardholder", "billfold", "clutch", "pouch"),
            Set.of("bottle", "waterbottle", "flask", "thermos", "tumbler", "sipper", "canteen", "hydroflask"),
            Set.of("glass", "glasses", "glasse", "eyeglass", "eyeglasse", "spectacle", "spectacl", "spec", "sunglass", "sunglasse", "goggle", "frame"),
            Set.of("charger", "adapter", "adaptor", "cable", "cord", "powerbank", "brick"),
            Set.of("notebook", "book", "register", "diary", "binder", "journal", "textbook", "copy"),
            Set.of("pen", "pencil", "stationery", "stylus", "marker"),
            Set.of("key", "keychain", "keyring", "fob", "lanyard"),
            Set.of("id", "idcard", "identity", "card", "badge", "passport", "license", "permit", "document", "certificate"),
            Set.of("jacket", "hoodie", "sweater", "sweatshirt", "coat", "pullover", "cardigan", "blazer"),
            Set.of("shoe", "sneaker", "footwear", "boot", "sandal", "trainer"),
            Set.of("watch", "smartwatch", "timepiece", "band", "tracker"),
            Set.of("umbrella", "parasol", "brolly"),
            Set.of("phone", "mobile", "smartphone", "cellphone", "iphone", "handset"),
            Set.of("laptop", "macbook", "chromebook", "ultrabook", "computer"),
            Set.of("red", "crimson", "scarlet", "maroon"),
            Set.of("blue", "navy", "cobalt", "azure"),
            Set.of("grey", "gray", "charcoal", "slate"),
            Set.of("silver", "metallic", "chrome", "steel"),
            Set.of("black", "dark", "ebony", "jet")
    );

    private static final List<Set<String>> RELATED_LOCATIONS = List.of(
            Set.of("MAIN_BLOCK", "CLASSROOMS", "SEMINAR_HALLS", "AUDITORIUM"),
            Set.of("COMPUTER_LABS", "ELECTRONICS_LABS"),
            Set.of("CANTEEN", "RESTROOMS"),
            Set.of("SPORTS_GROUND", "PARKING_AREA")
    );

    private final double titleWeight;
    private final double descriptionWeight;
    private final double categoryWeight;
    private final double locationWeight;
    private final long dateWindowDays;
    private final int minScore;
    private final double minTitleSimilarity;

    @Autowired
    public ItemSimilarityCalculator(
            @Value("${app.matching.weight.title:40}") double titleWeight,
            @Value("${app.matching.weight.description:30}") double descriptionWeight,
            @Value("${app.matching.weight.category:20}") double categoryWeight,
            @Value("${app.matching.weight.location:10}") double locationWeight,
            @Value("${app.matching.date-window-days:7}") long dateWindowDays,
            @Value("${app.matching.min-score:60}") int minScore,
            @Value("${app.matching.min-title-similarity:0.25}") double minTitleSimilarity
    ) {
        this.titleWeight = titleWeight;
        this.descriptionWeight = descriptionWeight;
        this.categoryWeight = categoryWeight;
        this.locationWeight = locationWeight;
        this.dateWindowDays = dateWindowDays;
        this.minScore = minScore;
        this.minTitleSimilarity = minTitleSimilarity;
    }

    public ItemSimilarityCalculator() {
        this(40, 30, 20, 10, 7, 60, 0.25);
    }

    public long getDateWindowDays() {
        return dateWindowDays;
    }

    public PreparedItem prepare(LostReport report) {
        return new PreparedItem(
                report.getLostDate(),
                report.getCategory(),
                report.getLocation(),
                report.getBrand(),
                prepareText(combineParts(report.getTitle(), report.getBrand()), false),
                prepareText(combineParts(report.getDescription(), report.getDistinguishingFeatures()), true),
                hasText(report.getBrand()) ? prepareText(report.getBrand(), false) : null
        );
    }

    public PreparedItem prepare(FoundItem item) {
        return new PreparedItem(
                item.getFoundDate(),
                item.getCategory(),
                item.getLocation(),
                item.getBrand(),
                prepareText(combineParts(item.getTitle(), item.getBrand()), false),
                prepareText(combineParts(item.getDescription(), item.getDistinguishingFeatures()), true),
                hasText(item.getBrand()) ? prepareText(item.getBrand(), false) : null
        );
    }

    public MatchScoreResult score(LostReport lostReport, FoundItem foundItem) {
        if (lostReport == null || foundItem == null
                || lostReport.getLostDate() == null || foundItem.getFoundDate() == null) {
            return null;
        }
        long daysApart = Math.abs(ChronoUnit.DAYS.between(
                lostReport.getLostDate().toLocalDate(),
                foundItem.getFoundDate().toLocalDate()
        ));
        if (daysApart > dateWindowDays) {
            return null;
        }
        return score(prepare(lostReport), prepare(foundItem));
    }

    public MatchScoreResult score(PreparedItem lost, PreparedItem found) {
        if (lost == null || found == null || lost.date == null || found.date == null) {
            return null;
        }

        long daysApart = Math.abs(ChronoUnit.DAYS.between(
                lost.date.toLocalDate(),
                found.date.toLocalDate()
        ));

        if (daysApart > dateWindowDays) {
            return null;
        }

        double nameSim = computeTitleSimilarity(lost.titleText, found.titleText);
        if (nameSim < minTitleSimilarity) {
            return null;
        }

        double descSim = computeDescriptionSimilarity(lost.descriptionText, found.descriptionText);
        double categorySim = computeCategorySimilarity(lost.category, found.category);
        double locationSim = computeLocationSimilarity(lost.location, found.location);

        double weightTotal = titleWeight + descriptionWeight + categoryWeight + locationWeight;
        if (weightTotal <= 0) {
            weightTotal = 100.0;
        }

        double rawScore = (nameSim * titleWeight
                + descSim * descriptionWeight
                + categorySim * categoryWeight
                + locationSim * locationWeight) / weightTotal * 100.0;

        if (categorySim == 0.0) {
            rawScore *= 0.65;
        }

        if (lost.brandText != null && found.brandText != null) {
            double brandSim = computeTitleSimilarity(lost.brandText, found.brandText);
            if (brandSim >= 0.85) {
                rawScore += 5.0;
            } else if (brandSim < 0.40) {
                rawScore -= 12.0;
            }
        }

        if (daysApart <= 1) {
            rawScore += 3.0;
        } else if (daysApart >= 4) {
            rawScore -= 4.0;
        }

        int finalScore = (int) Math.round(Math.min(100.0, Math.max(0.0, rawScore)));
        if (finalScore < minScore) {
            return null;
        }

        String confidence = computeConfidenceLevel(finalScore);
        String explanation = buildExplanation(confidence, nameSim, descSim, categorySim, locationSim, daysApart);
        return new MatchScoreResult(finalScore, confidence, explanation);
    }

    public static String computeConfidenceLevel(int score) {
        if (score >= 82) {
            return "HIGH";
        }
        if (score >= 68) {
            return "MEDIUM";
        }
        return "LOW";
    }

    private PreparedText prepareText(String input, boolean filterStopWords) {
        String normalized = normalizeText(input);
        String compact = normalized.replace(" ", "");
        List<String> tokens = meaningfulTokens(normalized, filterStopWords);
        return new PreparedText(normalized, compact, tokens);
    }

    private double computeTitleSimilarity(PreparedText a, PreparedText b) {
        if (a.normalized.isEmpty() || b.normalized.isEmpty()) {
            return 0.0;
        }
        if (a.compact.equals(b.compact)) {
            return 1.0;
        }

        double compactScore = Math.max(
                jaroWinkler(a.compact, b.compact),
                normalizedLevenshtein(a.compact, b.compact)
        );
        double tokenF1 = softTokenF1(a.tokens, b.tokens);
        double jw = jaroWinkler(a.normalized, b.normalized);

        return Math.min(1.0, Math.max(compactScore * 0.98, 0.45 * jw + 0.55 * tokenF1));
    }

    private double computeDescriptionSimilarity(PreparedText a, PreparedText b) {
        if (a.normalized.isEmpty() || b.normalized.isEmpty()) {
            return 0.0;
        }
        if (a.tokens.isEmpty() || b.tokens.isEmpty()) {
            return jaroWinkler(a.normalized, b.normalized) * 0.5;
        }
        return softTokenF1(a.tokens, b.tokens);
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
        String normalized = input.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9\\s]", " ")
                .replaceAll("\\s+", " ")
                .trim();
        for (Map.Entry<String, String> entry : COMPOUND_PHRASES.entrySet()) {
            normalized = normalized.replace(entry.getKey(), entry.getValue());
        }
        return normalized;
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
                if (areSynonyms(token, candidate)) {
                    best = Math.max(best, 0.88);
                    continue;
                }
                double sim = Math.max(jaroWinkler(token, candidate), normalizedLevenshtein(token, candidate));
                if (sim >= 0.80 && sim > best) {
                    best = sim;
                }
            }
            total += best;
        }
        return total / source.size();
    }

    private boolean areSynonyms(String a, String b) {
        for (Set<String> group : SYNONYM_GROUPS) {
            if (matchesSynonymGroup(group, a) && matchesSynonymGroup(group, b)) {
                return true;
            }
        }
        return false;
    }

    private boolean matchesSynonymGroup(Set<String> group, String token) {
        if (group.contains(token)) {
            return true;
        }
        if (token.length() >= 4) {
            for (String member : group) {
                if (member.length() >= 4
                        && Math.max(jaroWinkler(token, member), normalizedLevenshtein(token, member)) >= 0.86) {
                    return true;
                }
            }
        }
        return false;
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

    private String buildExplanation(
            String confidence,
            double nameSim,
            double descSim,
            double categorySim,
            double locationSim,
            long daysApart
    ) {
        List<String> parts = new ArrayList<>();
        String confidenceText = switch (confidence) {
            case "HIGH" -> "High confidence";
            case "MEDIUM" -> "Medium confidence";
            default -> "Low confidence";
        };
        parts.add(confidenceText);
        parts.add("Name match " + Math.round(nameSim * 100) + "%");
        if (descSim > 0.1) {
            parts.add("Details match " + Math.round(descSim * 100) + "%");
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

    private String combineParts(String primary, String secondary) {
        if (!hasText(secondary)) {
            return primary == null ? "" : primary;
        }
        if (!hasText(primary)) {
            return secondary;
        }
        return primary.trim() + " " + secondary.trim();
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private record PreparedText(String normalized, String compact, List<String> tokens) {
    }

    public static final class PreparedItem {
        private final LocalDateTime date;
        private final ItemCategory category;
        private final String location;
        private final PreparedText titleText;
        private final PreparedText descriptionText;
        private final PreparedText brandText;

        private PreparedItem(
                LocalDateTime date,
                ItemCategory category,
                String location,
                String brand,
                PreparedText titleText,
                PreparedText descriptionText,
                PreparedText brandText
        ) {
            this.date = date;
            this.category = category;
            this.location = location;
            this.titleText = titleText;
            this.descriptionText = descriptionText;
            this.brandText = brandText;
        }
    }

    public static final class MatchScoreResult {
        private final int score;
        private final String confidenceLevel;
        private final String explanation;

        public MatchScoreResult(int score, String confidenceLevel, String explanation) {
            this.score = score;
            this.confidenceLevel = confidenceLevel;
            this.explanation = explanation;
        }

        public int getScore() {
            return score;
        }

        public String getConfidenceLevel() {
            return confidenceLevel;
        }

        public String getExplanation() {
            return explanation;
        }
    }
}

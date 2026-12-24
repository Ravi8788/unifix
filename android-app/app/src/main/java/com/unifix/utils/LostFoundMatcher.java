package com.unifix.utils;

import androidx.annotation.Nullable;

import com.unifix.models.LostFoundItem;

import java.text.Normalizer;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class LostFoundMatcher {
    public static final String ENGINE_VERSION = "weighted-v1";
    public static final long MATCH_WINDOW_MS = 14L * 24L * 60L * 60L * 1000L;
    private static final Pattern TOKEN_PATTERN = Pattern.compile("[a-z0-9]+");
    private static final int CATEGORY_WEIGHT = 25;
    private static final int NAME_WEIGHT = 30;
    private static final int DESCRIPTION_WEIGHT = 20;
    private static final int LOCATION_WEIGHT = 15;
    private static final int TIME_WEIGHT = 10;

    private LostFoundMatcher() {
    }

    @Nullable
    public static MatchScore score(
            @Nullable LostFoundItem lost,
            @Nullable LostFoundItem found
    ) {
        if (lost == null || found == null || lost.getLostAt() == null
                || found.getFoundAt() == null) return null;
        long lostAt = lost.getLostAt();
        long foundAt = found.getFoundAt();
        if (lostAt <= 0 || foundAt < lostAt || foundAt - lostAt > MATCH_WINDOW_MS) {
            return null;
        }

        double weightedPoints = 0;
        int availableWeight = 0;
        boolean hasSharedItemTerms = false;
        Map<String, String> reasons = new LinkedHashMap<>();

        String lostCategory = normalizedValue(lost.getItemCategory());
        String foundCategory = normalizedValue(found.getItemCategory());
        if (!lostCategory.isEmpty() && !foundCategory.isEmpty()) {
            int points = lostCategory.equals(foundCategory) ? CATEGORY_WEIGHT : 0;
            weightedPoints += points;
            availableWeight += CATEGORY_WEIGHT;
            reasons.put("category", reason("Category", points, CATEGORY_WEIGHT));
        }

        String lostName = valueOrFallback(lost.getNameNormalized(), lost.getName());
        String foundName = valueOrFallback(found.getNameNormalized(), found.getName());
        Set<String> lostNameTokens = tokens(lostName);
        Set<String> foundNameTokens = tokens(foundName);
        if (!lostNameTokens.isEmpty() && !foundNameTokens.isEmpty()) {
            int similarity = jaccardPercent(lostNameTokens, foundNameTokens);
            int points = weightedPoints(NAME_WEIGHT, similarity);
            weightedPoints += points;
            availableWeight += NAME_WEIGHT;
            hasSharedItemTerms |= similarity > 0;
            reasons.put("name", reason("Name similarity " + similarity + "%", points, NAME_WEIGHT));
        }

        Set<String> lostDescriptionTokens = tokens(lost.getDescription());
        Set<String> foundDescriptionTokens = tokens(found.getDescription());
        if (!lostDescriptionTokens.isEmpty() && !foundDescriptionTokens.isEmpty()) {
            int similarity = jaccardPercent(lostDescriptionTokens, foundDescriptionTokens);
            int points = weightedPoints(DESCRIPTION_WEIGHT, similarity);
            weightedPoints += points;
            availableWeight += DESCRIPTION_WEIGHT;
            hasSharedItemTerms |= similarity > 0;
            reasons.put("description", reason(
                    "Description similarity " + similarity + "%", points, DESCRIPTION_WEIGHT));
        }

        String lostLocation = normalizedValue(lost.getLocationId());
        String foundLocation = normalizedValue(found.getLocationId());
        if (!lostLocation.isEmpty() && !foundLocation.isEmpty()) {
            int points = lostLocation.equals(foundLocation) ? LOCATION_WEIGHT : 0;
            weightedPoints += points;
            availableWeight += LOCATION_WEIGHT;
            reasons.put("location", reason(
                    lostLocation.equals(foundLocation) ? "Same location" : "Different location",
                    points,
                    LOCATION_WEIGHT));
        }

        long daysAfterLoss = (foundAt - lostAt) / (24L * 60L * 60L * 1000L);
        int timeSimilarity = (int) Math.round(
                (MATCH_WINDOW_MS - (double) (foundAt - lostAt)) * 100.0 / MATCH_WINDOW_MS);
        int timePoints = weightedPoints(TIME_WEIGHT, timeSimilarity);
        weightedPoints += timePoints;
        availableWeight += TIME_WEIGHT;
        reasons.put("time", reason(
                "Found " + daysAfterLoss + " day(s) after loss",
                timePoints,
                TIME_WEIGHT));

        if (availableWeight == 0 || !hasSharedItemTerms) return null;
        int score = (int) Math.round(weightedPoints * 100.0 / availableWeight);
        return new MatchScore(score, reasons);
    }

    public static boolean meetsThreshold(@Nullable MatchScore score, int threshold) {
        return score != null && threshold >= 10 && threshold <= 100 && score.score >= threshold;
    }

    private static int weightedPoints(int weight, int similarity) {
        return (int) Math.round(weight * similarity / 100.0);
    }

    private static int jaccardPercent(Set<String> left, Set<String> right) {
        Set<String> union = new HashSet<>(left);
        union.addAll(right);
        Set<String> intersection = new HashSet<>(left);
        intersection.retainAll(right);
        return union.isEmpty() ? 0
                : (int) Math.round(intersection.size() * 100.0 / union.size());
    }

    private static String reason(String description, int points, int maximum) {
        return description + " (+" + points + "/" + maximum + ")";
    }

    private static Set<String> tokens(@Nullable String value) {
        String normalized = Normalizer.normalize(
                value == null ? "" : value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT);
        Matcher matcher = TOKEN_PATTERN.matcher(normalized);
        Set<String> result = new HashSet<>();
        while (matcher.find()) result.add(canonicalToken(matcher.group()));
        return result;
    }

    private static String canonicalToken(String token) {
        switch (token) {
            case "cell":
            case "cellphone":
            case "mobile":
            case "smartphone":
                return "phone";
            case "backpack":
            case "rucksack":
                return "bag";
            case "purse":
                return "wallet";
            case "flask":
                return "bottle";
            case "earphones":
            case "headphones":
                return "earbuds";
            case "identity":
            case "idcard":
                return "id";
            case "colour":
                return "color";
            default:
                return token;
        }
    }

    private static String valueOrFallback(@Nullable String preferred, @Nullable String fallback) {
        return preferred == null || preferred.trim().isEmpty() ? fallback : preferred;
    }

    private static String normalizedValue(@Nullable String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    public static final class MatchScore {
        private final int score;
        private final Map<String, String> reasons;

        private MatchScore(int score, Map<String, String> reasons) {
            this.score = score;
            this.reasons = new LinkedHashMap<>(reasons);
        }

        public int getScore() {
            return score;
        }

        public Map<String, String> getReasons() {
            return new LinkedHashMap<>(reasons);
        }
    }
}

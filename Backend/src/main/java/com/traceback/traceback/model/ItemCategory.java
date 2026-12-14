package com.traceback.traceback.model;

import com.fasterxml.jackson.annotation.JsonCreator;

import java.util.Locale;

public enum ItemCategory {
    ELECTRONICS("Electronics"),
    BAGS("Bags & Luggage"),
    DOCUMENTS("ID & Documents"),
    CLOTHING("Clothing"),
    ACCESSORIES("Accessories"),
    KEYS("Keys"),
    BOOKS_AND_NOTES("Books & Stationery"),
    WATER_BOTTLES("Bottles & Containers"),
    SPORTS_EQUIPMENT("Sports & Fitness"),
    PERSONAL_ITEMS("Personal Items"),
    OTHER("Other");

    private final String displayName;

    ItemCategory(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    /**
     * Maps current and legacy MongoDB / JSON category strings to the 11 canonical categories
     * so historical records remain readable without data loss.
     */
    @JsonCreator
    public static ItemCategory fromValue(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String normalized = raw.trim()
                .toUpperCase(Locale.ROOT)
                .replace('&', ' ')
                .replace('-', '_')
                .replaceAll("\\s+", "_")
                .replaceAll("_+", "_");

        return switch (normalized) {
            case "ELECTRONICS" -> ELECTRONICS;
            case "BAGS", "BAGS_LUGGAGE", "BAGS_AND_LUGGAGE" -> BAGS;
            case "DOCUMENTS", "ID_CARDS", "ID_DOCUMENTS", "ID_AND_DOCUMENTS" -> DOCUMENTS;
            case "CLOTHING", "FOOTWEAR" -> CLOTHING;
            case "ACCESSORIES", "WALLET_AND_PURSE", "WALLET_PURSE" -> ACCESSORIES;
            case "KEYS" -> KEYS;
            case "BOOKS_AND_NOTES", "STATIONERY", "BOOKS_STATIONERY", "BOOKS_AND_STATIONERY" -> BOOKS_AND_NOTES;
            case "WATER_BOTTLES", "BOTTLES_CONTAINERS", "BOTTLES_AND_CONTAINERS" -> WATER_BOTTLES;
            case "SPORTS_EQUIPMENT", "SPORTS_FITNESS", "SPORTS_AND_FITNESS" -> SPORTS_EQUIPMENT;
            case "PERSONAL_ITEMS" -> PERSONAL_ITEMS;
            case "OTHER" -> OTHER;
            default -> throw new IllegalArgumentException("Unknown category: " + raw);
        };
    }
}

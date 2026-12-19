package com.greenmine.hearthling.settlement;

/**
 * The primary Work Area roles configurable on the Rune Stone map.
 */
public enum WorkAreaType {
    COOK("work_area.hearthling.cook", 0xFFFF9E44, "Cook"),
    BARN("work_area.hearthling.barn", 0xFFD98A4E, "Barn"),
    FARM("work_area.hearthling.farm", 0xFF66CC55, "Farm"),
    GUARD("work_area.hearthling.guard", 0xFFE84855, "Guard"),
    BUILDING("work_area.hearthling.building", 0xFFC77DFF, "Building"),
    FORESTRY("work_area.hearthling.forestry", 0xFF3E9C5C, "Forestry"),
    STORAGE("work_area.hearthling.storage", 0xFFE8B84B, "Storage"),
    SHRINE("work_area.hearthling.shrine", 0xFFB36BFF, "Shrine"),
    BLACKSMITH("work_area.hearthling.blacksmith", 0xFFE07A3C, "Blacksmith"),
    FISHING("work_area.hearthling.fishing", 0xFF38B6FF, "Fishing");

    private final String translationKey;
    private final int mapColor;
    private final String defaultLabel;

    WorkAreaType(String translationKey, int mapColor, String defaultLabel) {
        this.translationKey = translationKey;
        this.mapColor = mapColor;
        this.defaultLabel = defaultLabel;
    }

    public String getTranslationKey() {
        return translationKey;
    }

    public int getMapColor() {
        return mapColor;
    }

    public String getDefaultLabel() {
        return defaultLabel;
    }

    public static WorkAreaType byNameOrDefault(String name, WorkAreaType fallback) {
        if (name == null || name.isBlank()) return fallback;
        try {
            return valueOf(name.trim().toUpperCase());
        } catch (IllegalArgumentException ignored) {
            return fallback;
        }
    }

    public static WorkAreaType byIndex(int idx) {
        WorkAreaType[] vals = values();
        if (idx < 0 || idx >= vals.length) return FARM;
        return vals[idx];
    }
}

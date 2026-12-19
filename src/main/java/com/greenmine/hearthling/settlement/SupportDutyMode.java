package com.greenmine.hearthling.settlement;

/**
 * Deployment mode for Hybrid Mystic Support Duty on an EarthlingRecord.
 */
public enum SupportDutyMode {
    NONE("OFF"),
    COVER_AREAS("Areas"),
    ESCORT_EARTHLING("Escort"),
    FOLLOW_PLAYER("Follow");

    private final String shortLabel;

    SupportDutyMode(String shortLabel) {
        this.shortLabel = shortLabel;
    }

    public String getShortLabel() {
        return shortLabel;
    }

    public boolean isSupportActive() {
        return this != NONE;
    }

    public SupportDutyMode next() {
        SupportDutyMode[] vals = values();
        return vals[(ordinal() + 1) % vals.length];
    }

    public static SupportDutyMode byNameOrDefault(String name, SupportDutyMode fallback) {
        if (name == null || name.isBlank()) return fallback;
        try {
            return valueOf(name.trim().toUpperCase());
        } catch (IllegalArgumentException ignored) {
            return fallback;
        }
    }
}

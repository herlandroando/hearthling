package com.greenmine.hearthling.settlement;

/**
 * Deployment mode for Hybrid Guard Duty on an EarthlingRecord.
 */
public enum GuardDutyMode {
    NONE("OFF"),
    GUARD_AREAS("Areas"),
    ESCORT_EARTHLING("Escort"),
    FOLLOW_PLAYER("Follow");

    private final String shortLabel;

    GuardDutyMode(String shortLabel) {
        this.shortLabel = shortLabel;
    }

    public String getShortLabel() {
        return shortLabel;
    }

    public boolean isGuardActive() {
        return this != NONE;
    }

    public GuardDutyMode next() {
        GuardDutyMode[] vals = values();
        return vals[(ordinal() + 1) % vals.length];
    }

    public static GuardDutyMode byNameOrDefault(String name, GuardDutyMode fallback) {
        if (name == null || name.isBlank()) return fallback;
        try {
            return valueOf(name.trim().toUpperCase());
        } catch (IllegalArgumentException ignored) {
            return fallback;
        }
    }
}

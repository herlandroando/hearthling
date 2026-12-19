package com.greenmine.hearthling.earthling.task;

/**
 * Controls which foods an Earthling is allowed to eat.
 */
public enum DietMode {
    COOKED_ONLY("diet_mode.hearthling.cooked_only", "Cooked"),
    PREFER_COOKED("diet_mode.hearthling.prefer_cooked", "Prefer"),
    ANY_FOOD("diet_mode.hearthling.any_food", "Any");

    private final String translationKey;
    private final String shortLabel;

    DietMode(String translationKey, String shortLabel) {
        this.translationKey = translationKey;
        this.shortLabel = shortLabel;
    }

    public String getTranslationKey() {
        return translationKey;
    }

    public String getShortLabel() {
        return shortLabel;
    }

    public DietMode next() {
        DietMode[] vals = values();
        return vals[(ordinal() + 1) % vals.length];
    }

    public static DietMode byIndex(int idx) {
        DietMode[] vals = values();
        if (idx < 0 || idx >= vals.length) return COOKED_ONLY;
        return vals[idx];
    }
}

package com.greenmine.hearthling.settlement;

/**
 * Spell domain focus for Mystic Earthlings & Shrine Work Areas.
 */
public enum MysticSpellFocus {
    AUTO("Auto", 0xFFB36BFF),
    VITALITY_HEAL("Heal & Mood", 0xFF56E39F),
    HARVEST_FLOCK("Farm & Barn", 0xFF7AD957),
    FORTUNE_HASTE("Luck & Haste", 0xFF5EEAD4),
    VALOR_WARD("Valor & Ward", 0xFFF59E0B);

    private final String shortLabel;
    private final int accentColor;

    MysticSpellFocus(String shortLabel, int accentColor) {
        this.shortLabel = shortLabel;
        this.accentColor = accentColor;
    }

    public String getShortLabel() {
        return shortLabel;
    }

    public int getAccentColor() {
        return accentColor;
    }

    public MysticSpellFocus next() {
        MysticSpellFocus[] vals = values();
        return vals[(ordinal() + 1) % vals.length];
    }

    public static MysticSpellFocus byIndex(int idx) {
        MysticSpellFocus[] vals = values();
        if (idx < 0 || idx >= vals.length) return AUTO;
        return vals[idx];
    }

    public static MysticSpellFocus byNameOrDefault(String name, MysticSpellFocus fallback) {
        if (name == null || name.isBlank()) return fallback;
        try {
            return valueOf(name.trim().toUpperCase());
        } catch (IllegalArgumentException ignored) {
            return fallback;
        }
    }
}

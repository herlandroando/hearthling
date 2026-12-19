package com.greenmine.hearthling.client.gui.ui;

/**
 * Shared Dark-Astral color tokens, spacing constants, and semantic color helpers
 * used across all Hearthling screens and HUD overlays.
 */
public final class AstralTheme {
    private AstralTheme() {}

    // Root surfaces & elevation
    public static final int BACKDROP_DIM = 0x8C060911;
    public static final int PANEL_BG_TOP = 0xF20D131D;
    public static final int PANEL_BG_BOTTOM = 0xF2121A28;
    public static final int HEADER_BG = 0xFF151E2E;
    public static final int CARD_BG = 0xFF151D2C;
    public static final int CARD_BG_HOVER = 0xFF1C273B;
    public static final int WELL_BG = 0xFF0C111A;
    public static final int SHADOW_OUTER = 0x55000000;

    // Borders & specular highlights
    public static final int BORDER_PRIMARY = 0xFF345E87;
    public static final int BORDER_SUBTLE = 0xFF233046;
    public static final int BORDER_FOCUS = 0xFF66D9FF;
    public static final int SPECULAR_SHEEN = 0x389AD8FF;
    public static final int DIVIDER = 0xFF202B3E;

    // Slot frames
    public static final int SLOT_BG = 0xFF121925;
    public static final int SLOT_BG_DISABLED = 0xFF0C1018;
    public static final int SLOT_BORDER = 0xFF2D3B54;
    public static final int SLOT_BORDER_ACTIVE = 0xFF2CE6FF;

    // Semantic accents
    public static final int ACCENT_CYAN = 0xFF5EC2FF;
    public static final int ACCENT_ICE = 0xFF8DE4FF;
    public static final int ACCENT_EMERALD = 0xFF3EE68A;
    public static final int ACCENT_AMETHYST = 0xFFA78BFA;
    public static final int ACCENT_AMBER = 0xFFFFB84D;
    public static final int ACCENT_ROSE = 0xFFFF5E73;
    public static final int ACCENT_SLATE = 0xFF5B6B84;

    // Typography
    public static final int TEXT_PRIMARY = 0xFFEBF3FF;
    public static final int TEXT_SECONDARY = 0xFF9FB2CC;
    public static final int TEXT_MUTED = 0xFF64758F;

    /**
     * Replaces the alpha byte of an ARGB color.
     */
    public static int withAlpha(int argb, int alpha) {
        int a = Math.max(0, Math.min(255, alpha));
        return (a << 24) | (argb & 0x00FFFFFF);
    }

    /**
     * Blends two ARGB colors linearly by t in [0, 1].
     */
    public static int lerpColor(int a, int b, float t) {
        float clamped = Math.max(0.0f, Math.min(1.0f, t));
        int aa = (a >>> 24) & 0xFF;
        int ar = (a >>> 16) & 0xFF;
        int ag = (a >>> 8) & 0xFF;
        int ab = a & 0xFF;

        int ba = (b >>> 24) & 0xFF;
        int br = (b >>> 16) & 0xFF;
        int bg = (b >>> 8) & 0xFF;
        int bb = b & 0xFF;

        int oa = Math.round(aa + (ba - aa) * clamped);
        int or = Math.round(ar + (br - ar) * clamped);
        int og = Math.round(ag + (bg - ag) * clamped);
        int ob = Math.round(ab + (bb - ab) * clamped);
        return (oa << 24) | (or << 16) | (og << 8) | ob;
    }
}

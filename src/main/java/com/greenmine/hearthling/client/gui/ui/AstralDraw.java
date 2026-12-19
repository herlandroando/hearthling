package com.greenmine.hearthling.client.gui.ui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;

/**
 * Shared Dark-Astral drawing primitives for layered panels, cards, pill buttons,
 * progress bars, scrollbars, recessed slots, and styled input frames.
 */
public final class AstralDraw {
    private AstralDraw() {}

    /**
     * Draws a primary modal panel with outer shadow, vertical gradient, border, and top specular hairline.
     */
    public static void drawPanel(GuiGraphics g, int x, int y, int w, int h, int borderAccent) {
        g.fill(x + 2, y + 3, x + w + 2, y + h + 3, AstralTheme.SHADOW_OUTER);
        g.fillGradient(x, y, x + w, y + h, AstralTheme.PANEL_BG_TOP, AstralTheme.PANEL_BG_BOTTOM);
        g.renderOutline(x, y, w, h, borderAccent);
        // Subtle inner top specular sheen
        if (w > 4) {
            g.fill(x + 1, y + 1, x + w - 1, y + 2, AstralTheme.SPECULAR_SHEEN);
        }
    }

    /**
     * Draws a panel header strip with bottom divider and optional accent bar on the left.
     */
    public static void drawHeaderStrip(GuiGraphics g, int x, int y, int w, int h, int accent) {
        g.fill(x + 1, y + 1, x + w - 1, y + h, AstralTheme.HEADER_BG);
        g.fill(x + 1, y + 1, x + 3, y + h, accent);
        g.fill(x + 1, y + h, x + w - 1, y + h + 1, AstralTheme.DIVIDER);
    }

    /**
     * Draws an elevated card surface with optional hover/selected highlight.
     */
    public static void drawCard(GuiGraphics g, int x, int y, int w, int h, boolean selected, boolean hovered, int accent) {
        int bg = selected ? AstralTheme.lerpColor(AstralTheme.CARD_BG, accent, 0.16f)
                : (hovered ? AstralTheme.CARD_BG_HOVER : AstralTheme.CARD_BG);
        int border = selected ? accent : (hovered ? AstralTheme.lerpColor(AstralTheme.BORDER_SUBTLE, accent, 0.55f) : AstralTheme.BORDER_SUBTLE);
        g.fill(x, y, x + w, y + h, bg);
        g.renderOutline(x, y, w, h, border);
        if (selected && h > 4) {
            g.fill(x + 1, y + 1, x + 3, y + h - 1, accent);
        }
    }

    /**
     * Draws a recessed well (used for previews, lists, and read-only insets).
     */
    public static void drawWell(GuiGraphics g, int x, int y, int w, int h, int border) {
        g.fill(x, y, x + w, y + h, AstralTheme.WELL_BG);
        g.renderOutline(x, y, w, h, border);
        if (w > 2) {
            g.fill(x + 1, y + 1, x + w - 1, y + 2, 0x33000000);
        }
    }

    /**
     * Draws a styled interactive button with semantic accent tint, top sheen, and optional leading item icon.
     */
    public static void drawButton(GuiGraphics g, Font font, int x, int y, int w, int h,
                                  String label, int accent, boolean enabled, boolean active,
                                  boolean hovered, ItemStack icon) {
        int baseBg = active ? AstralTheme.lerpColor(AstralTheme.CARD_BG, accent, 0.24f) : AstralTheme.CARD_BG;
        int bg = !enabled ? AstralTheme.WELL_BG
                : (hovered ? AstralTheme.lerpColor(baseBg, accent, 0.22f) : baseBg);
        int border = !enabled ? AstralTheme.BORDER_SUBTLE
                : (active || hovered ? accent : AstralTheme.lerpColor(AstralTheme.BORDER_SUBTLE, accent, 0.65f));
        int textCol = !enabled ? AstralTheme.TEXT_MUTED : AstralTheme.TEXT_PRIMARY;

        g.fill(x, y, x + w, y + h, bg);
        g.renderOutline(x, y, w, h, border);
        if (enabled && w > 4) {
            g.fill(x + 1, y + 1, x + w - 1, y + 2, AstralTheme.withAlpha(accent, active || hovered ? 75 : 35));
        }

        boolean hasIcon = icon != null && !icon.isEmpty() && w >= 28 && h >= 16;
        if (hasIcon) {
            g.pose().pushPose();
            float scale = h < 20 ? 0.70f : 0.85f;
            int iy = y + Math.round((h - 16 * scale) * 0.5f);
            int ix = x + 3;
            g.pose().translate(ix, iy, 0);
            g.pose().scale(scale, scale, 1.0f);
            g.renderItem(icon, 0, 0);
            g.pose().popPose();

            int textX = x + Math.round(16 * scale) + 5;
            int maxTextW = Math.max(4, w - (textX - x) - 3);
            String clipped = font.plainSubstrByWidth(label, maxTextW);
            g.drawString(font, clipped, textX, y + (h - 8) / 2, textCol, false);
        } else {
            int pad = w <= 70 ? 4 : 8;
            String clipped = font.plainSubstrByWidth(label, Math.max(4, w - pad));
            g.drawCenteredString(font, clipped, x + w / 2, y + (h - 8) / 2, textCol);
        }
    }

    /**
     * Draws a compact status badge pill.
     */
    public static void drawBadge(GuiGraphics g, Font font, int x, int y, String text, int accent) {
        int textW = font.width(text);
        int w = textW + 8;
        int h = 11;
        g.fill(x, y, x + w, y + h, AstralTheme.withAlpha(accent, 42));
        g.renderOutline(x, y, w, h, AstralTheme.withAlpha(accent, 190));
        g.drawString(font, text, x + 4, y + 2, accent, false);
    }

    /**
     * Draws a smooth progress bar with top sheen and centered label.
     */
    public static void drawProgressBar(GuiGraphics g, Font font, int x, int y, int w, int h,
                                       float fraction, int fillColor, String label) {
        g.fill(x, y, x + w, y + h, AstralTheme.WELL_BG);
        float clamped = Math.max(0.0f, Math.min(1.0f, fraction));
        int fillW = Math.round((w - 2) * clamped);
        if (fillW > 0) {
            int topCol = AstralTheme.withAlpha(fillColor, 225);
            int botCol = AstralTheme.lerpColor(topCol, 0xFF000000, 0.25f);
            g.fillGradient(x + 1, y + 1, x + 1 + fillW, y + h - 1, topCol, botCol);
            g.fill(x + 1, y + 1, x + 1 + fillW, y + 2, 0x44FFFFFF);
        }
        g.renderOutline(x, y, w, h, AstralTheme.BORDER_SUBTLE);
        g.drawCenteredString(font, label, x + w / 2, y + (h - 8) / 2, AstralTheme.TEXT_PRIMARY);
    }

    /**
     * Draws a recessed inventory slot frame.
     */
    public static void drawSlotFrame(GuiGraphics g, int x, int y, boolean activeHighlight, boolean enabled) {
        g.fill(x, y, x + 18, y + 18, enabled ? AstralTheme.SLOT_BG : AstralTheme.SLOT_BG_DISABLED);
        g.renderOutline(x, y, 18, 18,
                !enabled ? 0xFF1B2331 : (activeHighlight ? AstralTheme.SLOT_BORDER_ACTIVE : AstralTheme.SLOT_BORDER));
        if (enabled) {
            g.fill(x + 1, y + 1, x + 17, y + 2, 0x2A000000);
        }
        if (activeHighlight) {
            g.fill(x + 1, y + 1, x + 17, y + 17, 0x222CE6FF);
        }
    }

    /**
     * Draws a styled frame around a borderless EditBox.
     */
    public static void drawEditBoxFrame(GuiGraphics g, int x, int y, int w, int h, boolean focused, boolean valid) {
        g.fill(x, y, x + w, y + h, AstralTheme.WELL_BG);
        int border = !valid ? AstralTheme.ACCENT_ROSE : (focused ? AstralTheme.BORDER_FOCUS : AstralTheme.BORDER_SUBTLE);
        g.renderOutline(x, y, w, h, border);
    }

    /**
     * Draws a proportional vertical scrollbar track and thumb when content overflows.
     */
    public static void drawScrollbar(GuiGraphics g, int x, int y, int h, int contentH, int viewH, double scrollOffset) {
        if (contentH <= viewH || viewH <= 0) return;
        g.fill(x, y, x + 4, y + h, AstralTheme.WELL_BG);
        int maxScroll = Math.max(1, contentH - viewH);
        int thumbH = Math.max(12, Math.round((viewH / (float) contentH) * h));
        int trackRange = Math.max(1, h - thumbH);
        int thumbY = y + Math.round((float) (Math.min(maxScroll, Math.max(0.0, scrollOffset)) / maxScroll) * trackRange);
        g.fill(x + 1, thumbY, x + 3, thumbY + thumbH, AstralTheme.ACCENT_CYAN);
    }
}

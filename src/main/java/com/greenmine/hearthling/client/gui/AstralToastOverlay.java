package com.greenmine.hearthling.client.gui;

import com.greenmine.hearthling.client.gui.ui.AstralTheme;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.LayeredDraw;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Stackable Dark-Astral Toast Notification HUD layer for Earthling status & alert messages.
 * Displays up to 3 smooth, non-intrusive top-right toast cards with fade-in/out and deduping.
 */
public final class AstralToastOverlay implements LayeredDraw.Layer {
    private static final long DURATION_MS = 4500L;
    private static final long DEDUP_WINDOW_MS = 2000L;
    private static final int MAX_VISIBLE = 3;

    private static final class Toast {
        final String key;
        final String text;
        final boolean isError;
        long createdAtMs;

        Toast(String key, String text, boolean isError, long createdAtMs) {
            this.key = key;
            this.text = text;
            this.isError = isError;
            this.createdAtMs = createdAtMs;
        }
    }

    private static final List<Toast> TOASTS = new ArrayList<>();

    public static void push(String translationKey, boolean isError) {
        if (translationKey == null || translationKey.isBlank()) return;
        String resolved = Component.translatable(translationKey).getString();
        long now = System.currentTimeMillis();
        synchronized (TOASTS) {
            for (Toast t : TOASTS) {
                if (t.key.equals(translationKey) && (now - t.createdAtMs) < DEDUP_WINDOW_MS) {
                    t.createdAtMs = now;
                    return;
                }
            }
            TOASTS.add(0, new Toast(translationKey, resolved, isError, now));
            while (TOASTS.size() > MAX_VISIBLE) {
                TOASTS.remove(TOASTS.size() - 1);
            }
        }
    }

    public static void clear() {
        synchronized (TOASTS) {
            TOASTS.clear();
        }
    }

    @Override
    public void render(GuiGraphics g, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) return;

        long now = System.currentTimeMillis();
        List<Toast> snapshot;
        synchronized (TOASTS) {
            Iterator<Toast> it = TOASTS.iterator();
            while (it.hasNext()) {
                if (now - it.next().createdAtMs >= DURATION_MS) {
                    it.remove();
                }
            }
            if (TOASTS.isEmpty()) return;
            snapshot = new ArrayList<>(TOASTS);
        }

        Font font = mc.font;
        int screenW = g.guiWidth();
        int maxToastW = Math.min(200, Math.max(130, screenW / 2 - 16));
        int yCursor = 8;

        for (Toast toast : snapshot) {
            long age = now - toast.createdAtMs;
            float fadeIn = Math.min(1.0f, age / 180.0f);
            float fadeOut = age > DURATION_MS - 450L
                    ? Math.max(0.0f, (DURATION_MS - age) / 450.0f)
                    : 1.0f;
            float alpha = fadeIn * fadeOut;
            if (alpha <= 0.04f) continue;

            List<FormattedCharSequence> lines = font.split(Component.literal(toast.text), maxToastW - 18);
            int lineCount = Math.min(2, lines.size());
            int cardH = 8 + lineCount * 10;
            int contentW = 0;
            for (int i = 0; i < lineCount; i++) {
                contentW = Math.max(contentW, font.width(lines.get(i)));
            }
            int cardW = Math.max(96, Math.min(maxToastW, contentW + 20));
            int slideOffset = Math.round((1.0f - fadeIn) * 18.0f);
            int x = screenW - cardW - 8 + slideOffset;
            int y = yCursor;

            int aByte = Math.max(18, Math.min(255, Math.round(alpha * 255.0f)));
            int bgTop = AstralTheme.withAlpha(0x0D131D, Math.round(alpha * 224.0f));
            int bgBot = AstralTheme.withAlpha(0x131C2B, Math.round(alpha * 224.0f));
            int accent = toast.isError ? AstralTheme.ACCENT_AMBER : AstralTheme.ACCENT_CYAN;
            int borderCol = AstralTheme.withAlpha(accent, Math.round(alpha * 200.0f));
            int accentCol = AstralTheme.withAlpha(accent, aByte);
            int textCol = AstralTheme.withAlpha(AstralTheme.TEXT_PRIMARY, aByte);

            g.fillGradient(x, y, x + cardW, y + cardH, bgTop, bgBot);
            g.renderOutline(x, y, cardW, cardH, borderCol);
            g.fill(x + 1, y + 1, x + 3, y + cardH - 1, accentCol);

            String icon = toast.isError ? "!" : "◆";
            g.drawString(font, icon, x + 6, y + 5, accentCol, false);
            for (int i = 0; i < lineCount; i++) {
                g.drawString(font, lines.get(i), x + 14, y + 5 + i * 10, textCol, false);
            }

            yCursor += cardH + 5;
        }
    }
}

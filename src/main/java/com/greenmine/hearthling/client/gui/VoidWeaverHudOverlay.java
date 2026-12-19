package com.greenmine.hearthling.client.gui;

import com.greenmine.hearthling.client.ClientVoidWeaverState;
import com.greenmine.hearthling.client.gui.ui.AstralTheme;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.LayeredDraw;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/**
 * Dark-Astral HUD overlay rendering Void Weaver's Dark Sight purple edge vignette
 * and the Weave Bind sever counter / countdown bar above the hotbar.
 */
public final class VoidWeaverHudOverlay implements LayeredDraw.Layer {
    @Override
    public void render(GuiGraphics g, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.options.hideGui) {
            return;
        }

        int w = g.guiWidth();
        int h = g.guiHeight();

        if (ClientVoidWeaverState.isDarkSightActive()) {
            float pulse = 0.78F + 0.22F * Mth.sin((mc.player.tickCount + deltaTracker.getGameTimeDeltaPartialTick(false)) * 0.12F);
            int maxAlpha = ClientVoidWeaverState.isInsideBrightAura() ? 42 : 84;
            int edgeAlpha = Math.round(maxAlpha * pulse);
            int innerAlpha = edgeAlpha / 3;
            int outerCol = (edgeAlpha << 24) | 0x1A082E;
            int innerCol = (innerAlpha << 24) | 0x2B0C4A;

            // Soft dark-violet vignette bands along screen perimeter
            g.fillGradient(0, 0, w, 44, outerCol, 0x00000000);
            g.fillGradient(0, h - 44, w, h, 0x00000000, outerCol);
            g.fill(0, 0, 22, h, innerCol);
            g.fill(w - 22, 0, w, h, innerCol);
        }

        int flashArgb = ClientVoidWeaverState.getScreenFlashArgb(deltaTracker.getGameTimeDeltaPartialTick(false));
        if (flashArgb != 0) {
            g.fill(0, 0, w, h, flashArgb);
        }

        if (ClientVoidWeaverState.isBoundActive()) {
            renderBindPanel(g, mc.font, w, h);
        }
    }

    private void renderBindPanel(GuiGraphics g, Font font, int screenW, int screenH) {
        int done = ClientVoidWeaverState.getSwingsDone();
        int req = Math.max(1, ClientVoidWeaverState.getSwingsRequired());
        int ticksRem = ClientVoidWeaverState.getBindTicksRemaining();
        int totalTicks = Math.max(1, ClientVoidWeaverState.getBindTotalTicks());

        int percent = Mth.clamp(Math.round((done * 100.0F) / req), 0, 100);
        float severRatio = Mth.clamp(done / (float) req, 0.0F, 1.0F);
        float timeRatio = Mth.clamp(ticksRem / (float) totalTicks, 0.0F, 1.0F);
        float sec = ticksRem / 20.0F;
        boolean urgent = timeRatio <= 0.35F;

        int boxW = 244;
        int boxH = 40;
        int x0 = (screenW - boxW) / 2;
        int y0 = screenH - 92;

        g.fillGradient(x0, y0, x0 + boxW, y0 + boxH, AstralTheme.PANEL_BG_TOP, AstralTheme.PANEL_BG_BOTTOM);
        int border = urgent ? AstralTheme.ACCENT_ROSE : AstralTheme.ACCENT_AMETHYST;
        g.renderOutline(x0, y0, boxW, boxH, border);

        String title = Component.translatable("hud.hearthling.void_weave_title", percent, String.format("%.1fs", sec)).getString();
        int titleColor = urgent ? AstralTheme.ACCENT_ROSE : AstralTheme.TEXT_PRIMARY;
        g.drawCenteredString(font, title, screenW / 2, y0 + 5, titleColor);

        String sub = Component.translatable("hud.hearthling.void_weave_hint").getString();
        g.drawCenteredString(font, sub, screenW / 2, y0 + 16, AstralTheme.TEXT_SECONDARY);

        int barX = x0 + 8;
        int barW = boxW - 16;

        // Sever progress bar
        int severBarY = y0 + 27;
        g.fill(barX, severBarY, barX + barW, severBarY + 3, AstralTheme.WELL_BG);
        int severFillW = Math.round(barW * severRatio);
        g.fill(barX, severBarY, barX + severFillW, severBarY + 3, AstralTheme.ACCENT_EMERALD);

        // Countdown bar along bottom of panel
        int timerBarY = y0 + 33;
        g.fill(barX, timerBarY, barX + barW, timerBarY + 3, AstralTheme.WELL_BG);
        int fillW = Math.round(barW * timeRatio);
        int fillCol = urgent ? AstralTheme.ACCENT_ROSE : AstralTheme.ACCENT_AMETHYST;
        g.fill(barX, timerBarY, barX + fillW, timerBarY + 3, fillCol);
    }
}

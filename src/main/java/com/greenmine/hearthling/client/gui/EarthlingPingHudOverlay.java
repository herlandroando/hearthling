package com.greenmine.hearthling.client.gui;

import com.greenmine.hearthling.client.EarthlingPingManager;
import com.greenmine.hearthling.client.gui.ui.AstralTheme;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.LayeredDraw;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import java.util.List;

/**
 * Dark-Astral HUD overlay displaying a sleek floating badge over pinged Earthlings,
 * or clamping to the screen edge with a directional arrow when off-screen.
 */
public final class EarthlingPingHudOverlay implements LayeredDraw.Layer {
    private static final int MARGIN_X = 48;
    private static final int MARGIN_Y = 26;

    @Override
    public void render(GuiGraphics g, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.options.hideGui) {
            return;
        }
        if (!EarthlingPingManager.hasActivePings() || !EarthlingPingManager.hasCameraMatrices()) {
            return;
        }

        List<EarthlingPingManager.PingEntry> pings = EarthlingPingManager.getActivePings();
        if (pings.isEmpty()) return;

        int screenWidth = g.guiWidth();
        int screenHeight = g.guiHeight();
        float partialTick = deltaTracker.getGameTimeDeltaPartialTick(false);
        Matrix4f modelView = EarthlingPingManager.getLastModelView();
        Matrix4f projection = EarthlingPingManager.getLastProjection();
        Vec3 camPos = EarthlingPingManager.getLastCamPos();
        Font font = mc.font;
        long now = System.currentTimeMillis();

        for (EarthlingPingManager.PingEntry entry : pings) {
            float alpha = entry.computeAlpha(now);
            if (alpha <= 0.05f) continue;

            Vec3 worldPos = EarthlingPingManager.resolveWorldPos(mc.level, entry, partialTick);
            long distMeters = Math.round(mc.player.position().distanceTo(worldPos));

            Vector4f clip = new Vector4f(
                    (float) (worldPos.x - camPos.x),
                    (float) (worldPos.y + 1.65 - camPos.y),
                    (float) (worldPos.z - camPos.z),
                    1.0f
            );
            modelView.transform(clip);
            projection.transform(clip);

            boolean inFront = clip.w > 0.001f;
            float sx;
            float sy;
            boolean offScreen;

            if (inFront) {
                float ndcX = clip.x / clip.w;
                float ndcY = clip.y / clip.w;
                sx = (ndcX * 0.5f + 0.5f) * screenWidth;
                sy = (0.5f - ndcY * 0.5f) * screenHeight;
                offScreen = ndcX < -0.92f || ndcX > 0.92f || ndcY < -0.92f || ndcY > 0.92f;
            } else {
                offScreen = true;
                sx = screenWidth * 0.5f + clip.x * 100.0f;
                sy = screenHeight * 0.5f - clip.y * 100.0f;
            }

            int aByte = Math.max(20, Math.min(255, Math.round(alpha * 255.0f)));
            int bgTop = AstralTheme.withAlpha(0x0E1522, Math.round(alpha * 218.0f));
            int bgBot = AstralTheme.withAlpha(0x141F32, Math.round(alpha * 218.0f));
            int borderCol = AstralTheme.withAlpha(AstralTheme.ACCENT_EMERALD, aByte);
            int sheenCol = AstralTheme.withAlpha(AstralTheme.ACCENT_ICE, Math.round(alpha * 70.0f));
            int textCol = AstralTheme.withAlpha(AstralTheme.TEXT_PRIMARY, aByte);
            int distCol = AstralTheme.withAlpha(AstralTheme.ACCENT_ICE, aByte);
            int glyphCol = AstralTheme.withAlpha(AstralTheme.ACCENT_EMERALD, aByte);

            if (!offScreen) {
                String glyph = "◆ ";
                String namePart = entry.name() + " · ";
                String distStr = distMeters + "m";
                int textW = font.width(glyph + namePart + distStr);
                int boxW = textW + 12;
                int boxH = 15;
                int bx = Math.round(sx) - boxW / 2;
                int by = Math.max(6, Math.min(screenHeight - boxH - 10, Math.round(sy) - boxH - 4));
                bx = Math.max(6, Math.min(screenWidth - boxW - 6, bx));

                g.fillGradient(bx, by, bx + boxW, by + boxH, bgTop, bgBot);
                g.renderOutline(bx, by, boxW, boxH, borderCol);
                g.fill(bx + 1, by + 1, bx + boxW - 1, by + 2, sheenCol);
                int tx = bx + 6;
                g.drawString(font, glyph, tx, by + 4, glyphCol, false);
                tx += font.width(glyph);
                g.drawString(font, namePart, tx, by + 4, textCol, false);
                tx += font.width(namePart);
                g.drawString(font, distStr, tx, by + 4, distCol, false);

                int cx = Math.max(bx + 2, Math.min(bx + boxW - 3, Math.round(sx)));
                g.fill(cx - 1, by + boxH, cx + 2, by + boxH + 3, borderCol);
            } else {
                float cx = screenWidth * 0.5f;
                float cy = screenHeight * 0.5f;
                float dx = sx - cx;
                float dy = sy - cy;
                if (Math.abs(dx) < 1e-3f && Math.abs(dy) < 1e-3f) {
                    dy = 1.0f;
                }
                float maxRx = Math.max(10.0f, cx - MARGIN_X);
                float maxRy = Math.max(10.0f, cy - MARGIN_Y);
                float scaleX = Math.abs(dx) > 1e-4f ? maxRx / Math.abs(dx) : Float.MAX_VALUE;
                float scaleY = Math.abs(dy) > 1e-4f ? maxRy / Math.abs(dy) : Float.MAX_VALUE;
                float scale = Math.min(scaleX, scaleY);
                float ex = cx + dx * scale;
                float ey = cy + dy * scale;

                String arrow;
                if (Math.abs(dx / maxRx) >= Math.abs(dy / maxRy)) {
                    arrow = dx >= 0 ? "▶" : "◀";
                } else {
                    arrow = dy >= 0 ? "▼" : "▲";
                }

                String prefix = arrow + " " + entry.name() + " · ";
                String distStr = distMeters + "m";
                int boxW = font.width(prefix + distStr) + 12;
                int boxH = 15;
                int bx = Math.max(6, Math.min(screenWidth - boxW - 6, Math.round(ex) - boxW / 2));
                int by = Math.max(6, Math.min(screenHeight - boxH - 6, Math.round(ey) - boxH / 2));

                g.fillGradient(bx, by, bx + boxW, by + boxH, bgTop, bgBot);
                g.renderOutline(bx, by, boxW, boxH, borderCol);
                g.fill(bx + 1, by + 1, bx + boxW - 1, by + 2, sheenCol);
                g.drawString(font, prefix, bx + 6, by + 4, textCol, false);
                g.drawString(font, distStr, bx + 6 + font.width(prefix), by + 4, distCol, false);
            }
        }
    }
}

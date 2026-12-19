package com.greenmine.hearthling.client.gui;

import com.greenmine.hearthling.client.ClientAreaSelectionManager;
import com.greenmine.hearthling.client.ClientBlueprintPlacementManager;
import com.greenmine.hearthling.client.gui.ui.AstralDraw;
import com.greenmine.hearthling.client.gui.ui.AstralTheme;
import com.greenmine.hearthling.earthling.task.BuildingPresets;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.LayeredDraw;
import net.minecraft.core.BlockPos;

/**
 * Top-center Dark-Astral HUD overlay displayed during Ghost Freecam 3D Area Selection
 * or Builder Blueprint Placement (Wall Ghost View / Building Shadow).
 */
public final class AreaSelectionHudOverlay implements LayeredDraw.Layer {
    @Override
    public void render(GuiGraphics g, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen != null || mc.player == null) return;

        if (ClientBlueprintPlacementManager.isActive()) {
            renderBlueprintHud(g, mc.font);
            return;
        }
        if (!ClientAreaSelectionManager.isActive()) return;

        Font font = mc.font;
        String hint = "WASD/Space/Shift: Ghost Fly | F: Air-Lock | LMB: C1 | RMB: C2 | Scroll: Height | Enter: Save | Esc: Cancel";
        int screenW = g.guiWidth();
        int boxW = Math.min(screenW - 16, Math.max(430, font.width(hint) + 18));
        int boxH = 44;
        int x = (screenW - boxW) / 2;
        int y = 8;

        int accent = ClientAreaSelectionManager.getStationType().getMapColor();
        AstralDraw.drawPanel(g, x, y, boxW, boxH, accent);

        ClientAreaSelectionManager.AimTarget aimTarget = ClientAreaSelectionManager.resolveAimTarget();
        String modeTag;
        int statusColor = AstralTheme.TEXT_PRIMARY;
        if (aimTarget != null && !aimTarget.inBrightAura()) {
            modeTag = "[OUTSIDE BRIGHT AURA]";
            statusColor = AstralTheme.ACCENT_ROSE;
        } else if (ClientAreaSelectionManager.isAirLockEnabled()) {
            modeTag = "[AIR-LOCK]";
        } else if (aimTarget != null && aimTarget.isAir()) {
            modeTag = "[AIR]";
        } else {
            modeTag = "[TERRAIN]";
        }

        String title = "Ghost 3D Area: " + ClientAreaSelectionManager.getStationName()
                + " [" + ClientAreaSelectionManager.getStationType().getDefaultLabel() + "] "
                + modeTag;
        g.drawString(font, font.plainSubstrByWidth(title, boxW - 16), x + 8, y + 6, accent, true);

        BlockPos min = ClientAreaSelectionManager.getPreviewMin();
        BlockPos max = ClientAreaSelectionManager.getPreviewMax();
        String dims;
        if (min != null && max != null) {
            int w = max.getX() - min.getX() + 1;
            int h = max.getY() - min.getY() + 1;
            int d = max.getZ() - min.getZ() + 1;
            String c1 = ClientAreaSelectionManager.getCorner1() != null ? "C1 OK" : "C1 --";
            String c2 = ClientAreaSelectionManager.getCorner2() != null ? "C2 OK" : "C2 --";
            String aimStr = aimTarget != null
                    ? "  | Target (" + aimTarget.pos().getX() + ", " + aimTarget.pos().getY() + ", " + aimTarget.pos().getZ() + ")"
                    : "";
            dims = c1 + " | " + c2 + " | " + w + "x" + h + "x" + d + " (Y " + min.getY() + ".." + max.getY() + ")" + aimStr;
        } else {
            dims = "Fly Ghost camera inside Bright Aura to select";
        }
        g.drawString(font, font.plainSubstrByWidth(dims, boxW - 16), x + 8, y + 18, statusColor, false);
        g.drawString(font, font.plainSubstrByWidth(hint, boxW - 16), x + 8, y + 30, AstralTheme.TEXT_MUTED, false);
    }

    private void renderBlueprintHud(GuiGraphics g, Font font) {
        boolean wall = ClientBlueprintPlacementManager.isWallMode();
        String hint = wall
                ? "WASD/Space/Shift: Fly | F: Air-Lock | LMB: Start | RMB: End | Scroll: Height | Enter: Place | Esc: Cancel"
                : "WASD/Space/Shift: Fly | F: Air-Lock | LMB: Lock | R/RMB: Rotate | Scroll: Y-Offset | Enter: Place | Esc: Cancel";
        int screenW = g.guiWidth();
        int boxW = Math.min(screenW - 16, Math.max(440, font.width(hint) + 18));
        int boxH = 44;
        int x = (screenW - boxW) / 2;
        int y = 8;

        int accent = wall ? AstralTheme.ACCENT_CYAN : AstralTheme.ACCENT_AMETHYST;
        AstralDraw.drawPanel(g, x, y, boxW, boxH, accent);

        boolean validAura = ClientBlueprintPlacementManager.isPreviewInsideBrightAura();
        String modeTag = !validAura
                ? "[OUTSIDE BRIGHT AURA]"
                : (wall ? "[WALL GHOST VIEW]" : "[BUILDING SHADOW]");
        int statusColor = validAura ? AstralTheme.TEXT_PRIMARY : AstralTheme.ACCENT_ROSE;

        String title = "Blueprint: " + ClientBlueprintPlacementManager.getPreset().name()
                + " (" + ClientBlueprintPlacementManager.getStationName() + ") " + modeTag;
        g.drawString(font, font.plainSubstrByWidth(title, boxW - 16), x + 8, y + 6, accent, true);

        BuildingPresets.Bounds b = ClientBlueprintPlacementManager.getPreviewBounds();
        String info;
        if (wall) {
            String s1 = ClientBlueprintPlacementManager.getOriginPos() != null ? "Start OK" : "Start --";
            String s2 = ClientBlueprintPlacementManager.getWallEndPos() != null ? "End OK" : "End --";
            int blocks = ClientBlueprintPlacementManager.getPreviewSteps().size();
            info = s1 + " | " + s2 + " | H:" + ClientBlueprintPlacementManager.getBuildHeight() + " | " + blocks + " blocks";
        } else if (b != null) {
            int w = b.max().getX() - b.min().getX() + 1;
            int h = b.max().getY() - b.min().getY() + 1;
            int d = b.max().getZ() - b.min().getZ() + 1;
            String lock = ClientBlueprintPlacementManager.getOriginPos() != null ? "[LOCKED]" : "[AIM]";
            info = lock + " Facing: " + ClientBlueprintPlacementManager.getFacing().getName().toUpperCase()
                    + " | " + w + "x" + h + "x" + d + " | Y:" + b.min().getY() + ".." + b.max().getY();
        } else {
            info = "Fly Ghost camera inside Bright Aura to place blueprint";
        }
        g.drawString(font, font.plainSubstrByWidth(info, boxW - 16), x + 8, y + 18, statusColor, false);
        g.drawString(font, font.plainSubstrByWidth(hint, boxW - 16), x + 8, y + 30, AstralTheme.TEXT_MUTED, false);
    }
}

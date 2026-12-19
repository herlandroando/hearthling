package com.greenmine.hearthling.client.gui;

import com.greenmine.hearthling.client.gui.ui.AstralDraw;
import com.greenmine.hearthling.client.gui.ui.AstralTheme;
import com.greenmine.hearthling.inventory.TrashBinMenuHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;

/**
 * Shared Dark-Astral Trash Bin sidebar renderer and click/tooltip handler for
 * LinkedChestScreen and RemoteStorageScreen.
 */
public final class TrashBinScreenHelper {
    public static final int MAIN_PANEL_WIDTH = 176;
    public static final int SCREEN_TOTAL_WIDTH = 206;

    private static final int PANEL_OFFSET_X = MAIN_PANEL_WIDTH - 1;
    private static final int PANEL_W = 31;
    private static final int PANEL_H = 52;
    private static final int BTN_W = 24;
    private static final int BTN_H = 12;

    private TrashBinScreenHelper() {}

    public static void renderTrashSidebar(GuiGraphics g, Font font, int x0, int y0, int playerInvY,
                                          TrashBinMenuHelper trashHelper, int mouseX, int mouseY) {
        int panelX = x0 + PANEL_OFFSET_X;
        int panelY = y0 + playerInvY - 14;
        boolean hasItem = trashHelper.hasBufferedItem();
        AstralDraw.drawPanel(g, panelX, panelY, PANEL_W, PANEL_H,
                hasItem ? AstralTheme.ACCENT_ROSE : AstralTheme.BORDER_PRIMARY);

        // Compact header
        String header = Component.translatable("gui.hearthling.trash_bin").getString();
        g.pose().pushPose();
        g.pose().scale(0.75F, 0.75F, 1.0F);
        int hx = Math.round((panelX + PANEL_W / 2.0F) / 0.75F) - font.width(header) / 2;
        int hy = Math.round((panelY + 3.0F) / 0.75F);
        g.drawString(font, header, hx, hy, 0xFFFF9AA8, false);
        g.pose().popPose();

        // Red-accented trash slot box
        int slotFrameX = x0 + TrashBinMenuHelper.TRASH_SLOT_X - 1;
        int slotFrameY = y0 + playerInvY - 1;
        boolean slotHover = isInside(mouseX, mouseY, slotFrameX, slotFrameY, 18, 18);
        g.fill(slotFrameX, slotFrameY, slotFrameX + 18, slotFrameY + 18, slotHover ? 0xFF3B1D28 : 0xFF24131B);
        g.renderOutline(slotFrameX, slotFrameY, 18, 18, slotHover ? 0xFFFF8FA0 : AstralTheme.ACCENT_ROSE);

        if (!hasItem) {
            drawTrashCanGlyph(g, slotFrameX + 4, slotFrameY + 3);
        }

        // Empty button below slot
        int btnX = x0 + TrashBinMenuHelper.TRASH_SLOT_X - 4;
        int btnY = y0 + playerInvY + 21;
        boolean btnHover = hasItem && isInside(mouseX, mouseY, btnX, btnY, BTN_W, BTN_H);
        g.fill(btnX, btnY, btnX + BTN_W, btnY + BTN_H, btnHover ? 0xFF471F2C : (hasItem ? 0xFF28161E : AstralTheme.WELL_BG));
        g.renderOutline(btnX, btnY, BTN_W, BTN_H, hasItem ? AstralTheme.ACCENT_ROSE : AstralTheme.BORDER_SUBTLE);

        String btnLabel = Component.translatable("gui.hearthling.trash_empty").getString();
        g.pose().pushPose();
        g.pose().scale(0.72F, 0.72F, 1.0F);
        int bx = Math.round((btnX + BTN_W / 2.0F) / 0.72F) - font.width(btnLabel) / 2;
        int by = Math.round((btnY + 3.0F) / 0.72F);
        g.drawString(font, btnLabel, bx, by, hasItem ? 0xFFFFD6DC : AstralTheme.TEXT_MUTED, false);
        g.pose().popPose();
    }

    public static boolean handleMouseClicked(Minecraft mc, AbstractContainerMenu menu, int emptyBtnId,
                                             int x0, int y0, int playerInvY,
                                             TrashBinMenuHelper trashHelper, double mouseX, double mouseY, int button) {
        if (button != 0 || mc == null || mc.gameMode == null || !trashHelper.hasBufferedItem()) {
            return false;
        }
        int btnX = x0 + TrashBinMenuHelper.TRASH_SLOT_X - 4;
        int btnY = y0 + playerInvY + 21;
        if (isInside(mouseX, mouseY, btnX, btnY, BTN_W, BTN_H)) {
            mc.gameMode.handleInventoryButtonClick(menu.containerId, emptyBtnId);
            return true;
        }
        return false;
    }

    public static boolean renderTooltipIfHovered(GuiGraphics g, Font font, int x0, int y0, int playerInvY,
                                                 TrashBinMenuHelper trashHelper, int mouseX, int mouseY) {
        int btnX = x0 + TrashBinMenuHelper.TRASH_SLOT_X - 4;
        int btnY = y0 + playerInvY + 21;
        if (isInside(mouseX, mouseY, btnX, btnY, BTN_W, BTN_H)) {
            g.renderTooltip(font, Component.translatable("tooltip.hearthling.trash_empty"), mouseX, mouseY);
            return true;
        }
        int slotFrameX = x0 + TrashBinMenuHelper.TRASH_SLOT_X - 1;
        int slotFrameY = y0 + playerInvY - 1;
        if (!trashHelper.hasBufferedItem() && isInside(mouseX, mouseY, slotFrameX, slotFrameY, 18, 18)) {
            g.renderTooltip(font, Component.translatable("tooltip.hearthling.trash_slot"), mouseX, mouseY);
            return true;
        }
        return false;
    }

    public static void renderSlotGrid(GuiGraphics g, int x0, int y0, int chestRows, int chestStartY, int playerInvY) {
        for (int r = 0; r < chestRows; r++) {
            for (int c = 0; c < 9; c++) {
                AstralDraw.drawSlotFrame(g, x0 + 7 + c * 18, y0 + chestStartY - 1 + r * 18, false, true);
            }
        }
        int py = y0 + playerInvY - 1;
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 9; c++) {
                AstralDraw.drawSlotFrame(g, x0 + 7 + c * 18, py + r * 18, false, true);
            }
        }
        for (int c = 0; c < 9; c++) {
            AstralDraw.drawSlotFrame(g, x0 + 7 + c * 18, py + 58, false, true);
        }
    }

    private static void drawTrashCanGlyph(GuiGraphics g, int x, int y) {
        int col = 0xAAFF7A8C;
        int barCol = 0x88FF7A8C;
        g.fill(x + 3, y + 1, x + 7, y + 2, col);
        g.fill(x + 1, y + 2, x + 9, y + 3, col);
        g.fill(x + 2, y + 4, x + 8, y + 11, 0x33FF5E73);
        g.fill(x + 2, y + 4, x + 3, y + 11, col);
        g.fill(x + 7, y + 4, x + 8, y + 11, col);
        g.fill(x + 2, y + 10, x + 8, y + 11, col);
        g.fill(x + 4, y + 5, x + 5, y + 9, barCol);
        g.fill(x + 6, y + 5, x + 7, y + 9, barCol);
    }

    private static boolean isInside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }
}

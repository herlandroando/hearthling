package com.greenmine.hearthling.client.gui;

import com.greenmine.hearthling.client.gui.ui.AstralDraw;
import com.greenmine.hearthling.client.gui.ui.AstralTheme;
import com.greenmine.hearthling.inventory.RemoteStorageMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * Clean paged Dark-Astral screen for remote modded IItemHandler chests (e.g. Sophisticated Storage),
 * supporting >54 slots via Prev/Next page buttons and oversized stack count labels.
 */
public final class RemoteStorageScreen extends AbstractContainerScreen<RemoteStorageMenu> {
    private int prevBtnX, prevBtnY, nextBtnX, nextBtnY;
    private static final int BTN_W = 16, BTN_H = 12;

    public RemoteStorageScreen(RemoteStorageMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = TrashBinScreenHelper.SCREEN_TOTAL_WIDTH;
        this.imageHeight = menu.getPlayerInvY() + 82;
        this.titleLabelX = 8;
        this.titleLabelY = 5;
        this.inventoryLabelX = 8;
        this.inventoryLabelY = menu.getPlayerInvY() - 10;
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        int x0 = this.leftPos;
        int y0 = this.topPos;

        AstralDraw.drawPanel(g, x0, y0, TrashBinScreenHelper.MAIN_PANEL_WIDTH, this.imageHeight, AstralTheme.BORDER_PRIMARY);
        AstralDraw.drawHeaderStrip(g, x0, y0, TrashBinScreenHelper.MAIN_PANEL_WIDTH, 18, AstralTheme.ACCENT_CYAN);

        int page = menu.getPage();
        int totalSlots = menu.getTotalSlots();
        int rows = menu.getRows();

        // Storage slot grid
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < 9; c++) {
                int idx = r * 9 + c;
                int realIdx = page * RemoteStorageMenu.PAGE_SIZE + idx;
                boolean active = realIdx < totalSlots;
                int sx = x0 + 7 + c * 18;
                int sy = y0 + 21 + r * 18;
                AstralDraw.drawSlotFrame(g, sx, sy, false, active);
            }
        }

        // Player 3x9 + hotbar slot frames
        int py = y0 + menu.getPlayerInvY() - 1;
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 9; c++) {
                AstralDraw.drawSlotFrame(g, x0 + 7 + c * 18, py + r * 18, false, true);
            }
        }
        for (int c = 0; c < 9; c++) {
            AstralDraw.drawSlotFrame(g, x0 + 7 + c * 18, py + 58, false, true);
        }

        TrashBinScreenHelper.renderTrashSidebar(
                g, this.font, x0, y0, menu.getPlayerInvY(), menu.getTrashHelper(), mouseX, mouseY
        );

        // Pagination header controls when > 1 page
        int totalPages = menu.getTotalPages();
        if (totalPages > 1) {
            prevBtnX = x0 + TrashBinScreenHelper.MAIN_PANEL_WIDTH - 68;
            prevBtnY = y0 + 4;
            nextBtnX = x0 + TrashBinScreenHelper.MAIN_PANEL_WIDTH - 23;
            nextBtnY = y0 + 4;

            drawPageButton(g, prevBtnX, prevBtnY, "<", page > 0, mouseX, mouseY);
            drawPageButton(g, nextBtnX, nextBtnY, ">", page + 1 < totalPages, mouseX, mouseY);

            String pageLabel = (page + 1) + "/" + totalPages;
            g.drawCenteredString(this.font, pageLabel, x0 + TrashBinScreenHelper.MAIN_PANEL_WIDTH - 37, y0 + 6, AstralTheme.ACCENT_ICE);
        }
    }

    private void drawPageButton(GuiGraphics g, int x, int y, String txt, boolean enabled, int mx, int my) {
        boolean hover = enabled && mx >= x && mx <= x + BTN_W && my >= y && my <= y + BTN_H;
        AstralDraw.drawButton(g, this.font, x, y, BTN_W, BTN_H, txt,
                enabled ? AstralTheme.ACCENT_EMERALD : AstralTheme.ACCENT_SLATE,
                enabled, false, hover, ItemStack.EMPTY);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        String titleStr = this.font.plainSubstrByWidth(this.title.getString(), menu.getTotalPages() > 1 ? 94 : 158);
        g.drawString(this.font, titleStr, this.titleLabelX, this.titleLabelY, AstralTheme.TEXT_PRIMARY, false);
        g.drawString(this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, AstralTheme.TEXT_SECONDARY, false);

        // Render compact oversized-stack count badge when modded storage holds > 64 in a slot
        for (int i = 0; i < menu.getVisibleSlots(); i++) {
            int realCount = menu.getRealSlotCount(i);
            if (realCount > 64) {
                int r = i / 9;
                int c = i % 9;
                String label = formatCompactCount(realCount);
                g.pose().pushPose();
                g.pose().translate(0.0F, 0.0F, 300.0F);
                g.pose().scale(0.65F, 0.65F, 1.0F);
                int tx = Math.round((8 + c * 18 + 15) / 0.65F) - this.font.width(label);
                int ty = Math.round((22 + r * 18 + 1) / 0.65F);
                g.fill(tx - 2, ty - 1, tx + this.font.width(label) + 1, ty + 9, 0xCC0D131D);
                g.drawString(this.font, label, tx, ty, AstralTheme.ACCENT_ICE, true);
                g.pose().popPose();
            }
        }
    }

    private static String formatCompactCount(int count) {
        if (count >= 1000) {
            return String.format("%.1fk", count / 1000.0f);
        }
        return String.valueOf(count);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        if (!TrashBinScreenHelper.renderTooltipIfHovered(
                g, this.font, this.leftPos, this.topPos, menu.getPlayerInvY(),
                menu.getTrashHelper(), mouseX, mouseY)) {
            this.renderTooltip(g, mouseX, mouseY);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (TrashBinScreenHelper.handleMouseClicked(
                this.minecraft, menu, RemoteStorageMenu.BTN_EMPTY_TRASH,
                this.leftPos, this.topPos, menu.getPlayerInvY(),
                menu.getTrashHelper(), mouseX, mouseY, button)) {
            return true;
        }
        if (button == 0 && menu.getTotalPages() > 1 && this.minecraft != null && this.minecraft.gameMode != null) {
            if (mouseX >= prevBtnX && mouseX <= prevBtnX + BTN_W && mouseY >= prevBtnY && mouseY <= prevBtnY + BTN_H) {
                this.minecraft.gameMode.handleInventoryButtonClick(menu.containerId, RemoteStorageMenu.BTN_PREV_PAGE);
                return true;
            }
            if (mouseX >= nextBtnX && mouseX <= nextBtnX + BTN_W && mouseY >= nextBtnY && mouseY <= nextBtnY + BTN_H) {
                this.minecraft.gameMode.handleInventoryButtonClick(menu.containerId, RemoteStorageMenu.BTN_NEXT_PAGE);
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }
}

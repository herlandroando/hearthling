package com.greenmine.hearthling.client.gui;

import com.greenmine.hearthling.client.gui.ui.AstralDraw;
import com.greenmine.hearthling.client.gui.ui.AstralTheme;
import com.greenmine.hearthling.inventory.LinkedChestMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/**
 * Dark-Astral screen for Earthling Linked Chests (vanilla Chest/Barrel containers),
 * matching RemoteStorageScreen with a shared 1-slot undoable Trash Bin sidebar.
 */
public final class LinkedChestScreen extends AbstractContainerScreen<LinkedChestMenu> {
    public LinkedChestScreen(LinkedChestMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = TrashBinScreenHelper.SCREEN_TOTAL_WIDTH;
        this.imageHeight = 114 + menu.getRowCount() * 18;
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
        AstralDraw.drawHeaderStrip(g, x0, y0, TrashBinScreenHelper.MAIN_PANEL_WIDTH, 16, AstralTheme.ACCENT_CYAN);

        TrashBinScreenHelper.renderSlotGrid(g, x0, y0, menu.getRowCount(), 18, menu.getPlayerInvY());
        TrashBinScreenHelper.renderTrashSidebar(
                g, this.font, x0, y0, menu.getPlayerInvY(), menu.getTrashHelper(), mouseX, mouseY
        );
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        String titleStr = this.font.plainSubstrByWidth(this.title.getString(), 158);
        g.drawString(this.font, titleStr, this.titleLabelX, this.titleLabelY, AstralTheme.TEXT_PRIMARY, false);
        g.drawString(this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, AstralTheme.TEXT_SECONDARY, false);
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
                this.minecraft, menu, LinkedChestMenu.BTN_EMPTY_TRASH,
                this.leftPos, this.topPos, menu.getPlayerInvY(),
                menu.getTrashHelper(), mouseX, mouseY, button)) {
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }
}

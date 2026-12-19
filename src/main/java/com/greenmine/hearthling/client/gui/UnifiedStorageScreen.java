package com.greenmine.hearthling.client.gui;

import com.greenmine.hearthling.client.gui.ui.AstralCustomButton;
import com.greenmine.hearthling.client.gui.ui.AstralDraw;
import com.greenmine.hearthling.client.gui.ui.AstralEditBox;
import com.greenmine.hearthling.client.gui.ui.AstralTheme;
import com.greenmine.hearthling.inventory.UnifiedStorageMenu;
import com.greenmine.hearthling.network.C2SWorkStationActionPacket;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Locale;

/**
 * Dark-Astral unified multi-chest storage screen for Inventory Shelf & Earthling linked storage.
 * Features category filter tabs, search highlight bar, paging, Auto-Sort, Trash sidebar, and Config switch.
 */
public final class UnifiedStorageScreen extends AbstractContainerScreen<UnifiedStorageMenu> {
    private static final String[] CAT_LABELS = {
            "All", "Ore", "Fd", "Wd", "Rk", "Mb", "Rd", "Gr", "Ex"
    };
    private static final int SIDE_PANEL_W = 86;

    private AstralEditBox searchBox;

    public UnifiedStorageScreen(UnifiedStorageMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = TrashBinScreenHelper.MAIN_PANEL_WIDTH + SIDE_PANEL_W;
        this.imageHeight = menu.getPlayerInvY() + 82;
        this.titleLabelX = 8;
        this.titleLabelY = 5;
        this.inventoryLabelX = 8;
        this.inventoryLabelY = menu.getPlayerInvY() - 10;
    }

    @Override
    protected void init() {
        super.init();

        // Top-right header buttons on the main 176px panel: [Sort] [Cfg]
        addRenderableWidget(new AstralCustomButton(
                leftPos + TrashBinScreenHelper.MAIN_PANEL_WIDTH - 76, topPos + 3, 34, 12,
                Component.literal("Sort"), AstralTheme.ACCENT_CYAN,
                b -> sendButton(UnifiedStorageMenu.BTN_AUTO_SORT)
        ).withTooltip("Consolidate stacks & Smart-Sort all connected chests"));

        addRenderableWidget(new AstralCustomButton(
                leftPos + TrashBinScreenHelper.MAIN_PANEL_WIDTH - 39, topPos + 3, 33, 12,
                Component.literal("Cfg"), AstralTheme.ACCENT_AMBER,
                b -> PacketDistributor.sendToServer(new C2SWorkStationActionPacket(
                        C2SWorkStationActionPacket.Action.OPEN_STATION_CONFIG,
                        menu.getStationPos(), menu.getAreaId(), null, new CompoundTag()))
        ).withTooltip("Open Inventory Shelf configuration & 3D Area selector"));

        // Category tabs row (y = topPos + 18) across the 9-slot grid
        int tabX = leftPos + 7;
        int tabW = 18;
        for (int i = 0; i < CAT_LABELS.length; i++) {
            final int catIdx = i;
            addRenderableWidget(new AstralCustomButton(
                    tabX + i * tabW, topPos + 18, tabW - 1, 13,
                    Component.literal(CAT_LABELS[i]),
                    menu.getCategoryFilterIdx() == i ? AstralTheme.ACCENT_AMBER : AstralTheme.ACCENT_SLATE,
                    b -> sendButton(UnifiedStorageMenu.BTN_CAT_BASE + catIdx)
            ).withSelected(menu.getCategoryFilterIdx() == i));
        }

        // Right-side Search & Paging controls inside the 86px side panel
        int sideX = leftPos + TrashBinScreenHelper.MAIN_PANEL_WIDTH + 4;
        searchBox = new AstralEditBox(this.font, sideX, topPos + 18, 76, 14, Component.literal("Search..."));
        searchBox.setMaxLength(32);
        addRenderableWidget(searchBox);

        addRenderableWidget(new AstralCustomButton(
                sideX, topPos + 36, 36, 14,
                Component.literal("Prev"), AstralTheme.ACCENT_SLATE,
                b -> sendButton(UnifiedStorageMenu.BTN_PREV_PAGE)
        ));
        addRenderableWidget(new AstralCustomButton(
                sideX + 40, topPos + 36, 36, 14,
                Component.literal("Next"), AstralTheme.ACCENT_SLATE,
                b -> sendButton(UnifiedStorageMenu.BTN_NEXT_PAGE)
        ));
    }

    private void sendButton(int btnId) {
        if (this.minecraft != null && this.minecraft.gameMode != null) {
            this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId, btnId);
        }
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        int x0 = this.leftPos;
        int y0 = this.topPos;
        int mainW = TrashBinScreenHelper.MAIN_PANEL_WIDTH;

        AstralDraw.drawPanel(g, x0, y0, mainW, this.imageHeight, AstralTheme.ACCENT_AMBER);
        AstralDraw.drawHeaderStrip(g, x0, y0, mainW, 17, AstralTheme.ACCENT_AMBER);

        // Right side Search/Paging panel
        int sidePanelX = x0 + mainW - 1;
        AstralDraw.drawPanel(g, sidePanelX, y0, SIDE_PANEL_W, 92, AstralTheme.BORDER_PRIMARY);
        g.drawString(this.font, "Search & Page", sidePanelX + 6, y0 + 5, AstralTheme.ACCENT_ICE, false);

        // Draw 6x9 storage slots
        for (int r = 0; r < 6; r++) {
            for (int c = 0; c < 9; c++) {
                int idx = r * 9 + c;
                boolean active = idx < menu.slots.size() && menu.slots.get(idx).isActive();
                int sx = x0 + 7 + c * 18;
                int sy = y0 + 33 + r * 18;
                AstralDraw.drawSlotFrame(g, sx, sy, false, active);
            }
        }

        // Draw player inventory slots
        int py = y0 + menu.getPlayerInvY() - 1;
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 9; c++) {
                AstralDraw.drawSlotFrame(g, x0 + 7 + c * 18, py + r * 18, false, true);
            }
        }
        for (int c = 0; c < 9; c++) {
            AstralDraw.drawSlotFrame(g, x0 + 7 + c * 18, py + 58, false, true);
        }

        // Shared Dark-Astral Trash Bin sidebar
        TrashBinScreenHelper.renderTrashSidebar(
                g, this.font, x0, y0, menu.getPlayerInvY(), menu.getTrashHelper(), mouseX, mouseY
        );

        // Search highlight overlay
        String query = searchBox != null ? searchBox.getValue().trim().toLowerCase(Locale.ROOT) : "";
        if (!query.isEmpty()) {
            for (int i = 0; i < UnifiedStorageMenu.PAGE_SIZE && i < menu.slots.size(); i++) {
                Slot slot = menu.slots.get(i);
                ItemStack stack = slot.getItem();
                if (!stack.isEmpty()) {
                    String name = stack.getHoverName().getString().toLowerCase(Locale.ROOT);
                    if (name.contains(query)) {
                        g.fill(x0 + slot.x, y0 + slot.y,
                                x0 + slot.x + 16, y0 + slot.y + 16, 0x6640E8A0);
                    } else {
                        g.fill(x0 + slot.x, y0 + slot.y,
                                x0 + slot.x + 16, y0 + slot.y + 16, 0xAA08060E);
                    }
                }
            }
        }

        // Side page & container info
        int sideInfoX = x0 + mainW + 5;
        String pageStr = "Page " + (menu.getPage() + 1) + "/" + menu.getTotalPages();
        g.drawString(this.font, pageStr, sideInfoX, y0 + 55, AstralTheme.TEXT_PRIMARY, false);
        g.drawString(this.font, menu.getContainerCount() + " Chests", sideInfoX, y0 + 67, AstralTheme.TEXT_MUTED, false);
        g.drawString(this.font, menu.getTotalSlots() + " Slots", sideInfoX, y0 + 78, AstralTheme.TEXT_MUTED, false);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        String titleStr = this.font.plainSubstrByWidth(menu.getStationName(), 92);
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
                this.minecraft, this.menu, UnifiedStorageMenu.BTN_EMPTY_TRASH,
                this.leftPos, this.topPos, menu.getPlayerInvY(),
                menu.getTrashHelper(), mouseX, mouseY, button)) {
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (searchBox != null && searchBox.isFocused()) {
            if (keyCode == 256) {
                searchBox.setFocused(false);
                return true;
            }
            if (searchBox.keyPressed(keyCode, scanCode, modifiers)) {
                return true;
            }
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
}

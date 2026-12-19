package com.greenmine.hearthling.client.gui;

import com.greenmine.hearthling.client.ClientSettlementCache;
import com.greenmine.hearthling.client.gui.ui.AstralDraw;
import com.greenmine.hearthling.client.gui.ui.AstralTheme;
import com.greenmine.hearthling.earthling.sim.SimActivity;
import com.greenmine.hearthling.earthling.task.DietMode;
import com.greenmine.hearthling.earthling.task.EarthlingWorkState;
import com.greenmine.hearthling.earthling.task.TaskSettings;
import com.greenmine.hearthling.entity.EarthlingEntity;
import com.greenmine.hearthling.inventory.EarthlingMenu;
import com.greenmine.hearthling.network.C2SEarthlingActionPacket;
import com.greenmine.hearthling.network.C2SPingEarthlingPacket;
import com.greenmine.hearthling.network.C2SUpdateEarthlingTaskPacket;
import com.greenmine.hearthling.settlement.EarthlingRecord;
import com.greenmine.hearthling.settlement.MineShaftGateRecord;
import com.greenmine.hearthling.settlement.PlayerSettlement;
import com.greenmine.hearthling.settlement.WorkArea;
import com.greenmine.hearthling.settlement.WorkAreaType;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Compact Dark-Astral GUI for an Earthling's personal 12-slot Tooling & Supplies inventory,
 * Mood/HP/Arcane status, Diet preference, Quick Actions (Chest, Recall, Call, Ping),
 * and read-only Assigned Tool Blocks summary.
 * All job configuration, filters, tool saver, drill, and duty settings live on the Tool Blocks.
 */
public final class EarthlingScreen extends AbstractContainerScreen<EarthlingMenu> {
    private record BtnRect(
            int x, int y, int w, int h,
            String label,
            int accent,
            boolean active,
            boolean enabled,
            ItemStack icon,
            String tooltip,
            Runnable action
    ) {
        boolean contains(double mx, double my) {
            return mx >= x && mx <= x + w && my >= y && my <= y + h;
        }
    }

    private final List<BtnRect> buttons = new ArrayList<>();
    private TaskSettings draftSettings;
    private CompoundTag lastSyncedTag = null;
    private boolean initializedDraft = false;

    public EarthlingScreen(EarthlingMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = 276;
        this.imageHeight = 216;
        this.inventoryLabelX = EarthlingMenu.PLAYER_INV_X;
        this.inventoryLabelY = EarthlingMenu.PLAYER_INV_Y - 10;
        this.titleLabelX = 8;
        this.titleLabelY = 5;
    }

    @Override
    protected void init() {
        super.init();
        EarthlingEntity e = menu.getEarthling();
        if (!initializedDraft) {
            if (e != null) {
                this.draftSettings = e.getClientSyncedTaskSettings();
            } else {
                this.draftSettings = new TaskSettings();
                this.draftSettings.fromTag(menu.getInitialSettingsTag());
            }
            this.lastSyncedTag = this.draftSettings.toTag();
            initializedDraft = true;
        }
        rebuildButtons();
    }

    private void addBtn(int x, int y, int w, int h, String label, int accent, boolean active, String tooltip, Runnable action) {
        buttons.add(new BtnRect(x, y, w, h, label, accent, active, true, ItemStack.EMPTY, tooltip, action));
    }

    private void addIconBtn(int x, int y, int w, int h, String label, int accent, boolean active, ItemStack icon, String tooltip, Runnable action) {
        buttons.add(new BtnRect(x, y, w, h, label, accent, active, true, icon, tooltip, action));
    }

    private void rebuildButtons() {
        buttons.clear();
        if (draftSettings == null) return;
        int x0 = this.leftPos;
        int y0 = this.topPos;

        EarthlingWorkState state = EarthlingWorkState.byIndex(menu.getData(EarthlingMenu.DATA_WORK_STATE));
        boolean hasChest = menu.getData(EarthlingMenu.DATA_HAS_CHEST) == 1 || menu.getInitialChestPos() != null;

        int chestColor = (state == EarthlingWorkState.PAUSED_CHEST_FULL) ? AstralTheme.ACCENT_AMBER
                : (hasChest ? AstralTheme.ACCENT_EMERALD : AstralTheme.ACCENT_SLATE);
        addIconBtn(x0 + 8, y0 + 146, 88, 18,
                hasChest ? "Open Chest" : "No Chest",
                chestColor, hasChest,
                new ItemStack(Items.CHEST),
                hasChest ? "Open the linked harvest chest remotely" : "Link a chest on the assigned Tool Block or place one inside its 3D area",
                () -> sendAction(C2SEarthlingActionPacket.Action.OPEN_LINKED_CHEST));

        addBtn(x0 + 8, y0 + 168, 88, 18,
                "Recall Totem", AstralTheme.ACCENT_ICE, false,
                "Store this Earthling safely back into your Hearthling Totem",
                () -> {
                    sendAction(C2SEarthlingActionPacket.Action.RECALL_TO_TOTEM);
                    onClose();
                });

        addBtn(x0 + 8, y0 + 190, 43, 18,
                "Call", AstralTheme.ACCENT_CYAN, false,
                "Teleport/call Earthling to your side",
                () -> sendAction(C2SEarthlingActionPacket.Action.CALL_TO_PLAYER));

        addBtn(x0 + 53, y0 + 190, 43, 18,
                "Ping", AstralTheme.ACCENT_EMERALD, false,
                "Highlight Earthling location in the world & HUD",
                () -> {
                    int entityId = menu.getEntityId();
                    if (entityId >= 0) {
                        PacketDistributor.sendToServer(new C2SPingEarthlingPacket(entityId));
                    }
                    onClose();
                });

        // Personal Diet toggle right of 4x3 tool grid
        DietMode diet = draftSettings.getDietMode();
        int dietColor = diet == DietMode.COOKED_ONLY ? AstralTheme.ACCENT_EMERALD
                : (diet == DietMode.PREFER_COOKED ? AstralTheme.ACCENT_AMBER : AstralTheme.ACCENT_SLATE);
        addBtn(x0 + 226, y0 + 36, 41, 16,
                diet.getShortLabel(),
                dietColor, diet != DietMode.ANY_FOOD,
                "Personal Diet (" + Component.translatable(diet.getTranslationKey()).getString()
                        + "): Controls whether raw cookable or harmful food is eaten",
                () -> {
                    draftSettings.setDietMode(diet.next());
                    pushTaskSettings();
                });
    }

    private void pushTaskSettings() {
        int entityId = menu.getEntityId();
        if (entityId >= 0) {
            PacketDistributor.sendToServer(new C2SUpdateEarthlingTaskPacket(entityId, draftSettings, false));
        }
        rebuildButtons();
    }

    private void sendAction(C2SEarthlingActionPacket.Action action) {
        int entityId = menu.getEntityId();
        if (entityId >= 0) {
            PacketDistributor.sendToServer(new C2SEarthlingActionPacket(entityId, action));
        }
    }

    private EarthlingRecord resolveEarthlingRecord(EarthlingEntity e) {
        if (e == null) return null;
        PlayerSettlement s = ClientSettlementCache.get();
        if (s == null) return null;
        UUID recId = e.getRecordId();
        return recId != null ? s.getEarthling(recId) : s.findEarthlingByEntityId(e.getUUID());
    }

    private List<WorkArea> resolveAssignedWorkAreas(EarthlingRecord rec) {
        PlayerSettlement settlement = ClientSettlementCache.get();
        if (settlement == null || rec == null || rec.getAssignedWorkAreaIds().isEmpty()) return List.of();
        List<WorkArea> result = new ArrayList<>();
        for (UUID id : rec.getAssignedWorkAreaIds()) {
            WorkArea wa = settlement.getWorkArea(id);
            if (wa != null) result.add(wa);
        }
        return result;
    }

    private List<MineShaftGateRecord> resolveAssignedMineGates(EarthlingRecord rec) {
        PlayerSettlement settlement = ClientSettlementCache.get();
        if (settlement == null || rec == null || rec.getAssignedMineGateIds().isEmpty()) return List.of();
        List<MineShaftGateRecord> result = new ArrayList<>();
        for (UUID id : rec.getAssignedMineGateIds()) {
            MineShaftGateRecord g = settlement.getMineShaftGate(id);
            if (g != null) result.add(g);
        }
        return result;
    }

    @Override
    public void containerTick() {
        super.containerTick();
        EarthlingEntity e = menu.getEarthling();
        if (e != null) {
            TaskSettings synced = e.getClientSyncedTaskSettings();
            CompoundTag syncedTag = synced.toTag();
            if (!syncedTag.equals(lastSyncedTag)) {
                lastSyncedTag = syncedTag;
                draftSettings = synced;
            }
        }
        rebuildButtons();
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        int x0 = this.leftPos;
        int y0 = this.topPos;

        AstralDraw.drawPanel(g, x0, y0, this.imageWidth, this.imageHeight, AstralTheme.BORDER_PRIMARY);
        AstralDraw.drawHeaderStrip(g, x0, y0, this.imageWidth, 17, AstralTheme.ACCENT_CYAN);
        g.fill(x0 + 100, y0 + 18, x0 + 101, y0 + this.imageHeight - 6, AstralTheme.DIVIDER);

        AstralDraw.drawWell(g, x0 + 8, y0 + 21, 88, 58, AstralTheme.BORDER_SUBTLE);
        g.fillGradient(x0 + 9, y0 + 22, x0 + 95, y0 + 78, 0xFF141D2D, 0xFF0B1018);

        EarthlingEntity e = menu.getEarthling();
        if (e != null) {
            InventoryScreen.renderEntityInInventoryFollowsMouse(
                    g, x0 + 8, y0 + 21, x0 + 96, y0 + 79, 21, 0.0625F,
                    (float) mouseX, (float) mouseY, e);
        } else {
            g.drawCenteredString(this.font, "Remote Link", x0 + 52, y0 + 38, AstralTheme.ACCENT_ICE);
            g.drawCenteredString(this.font, "(Far Away)", x0 + 52, y0 + 50, AstralTheme.TEXT_MUTED);
        }

        int hp = menu.getData(EarthlingMenu.DATA_HEALTH);
        int maxHp = Math.max(1, menu.getData(EarthlingMenu.DATA_MAX_HEALTH));
        AstralDraw.drawProgressBar(g, this.font, x0 + 8, y0 + 82, 88, 10,
                hp / (float) maxHp, AstralTheme.ACCENT_EMERALD, "HP " + hp + "/" + maxHp);

        int mood = menu.getData(EarthlingMenu.DATA_MOOD);
        int moodColor = mood > 100 ? AstralTheme.ACCENT_CYAN
                : (mood >= 70 ? AstralTheme.ACCENT_EMERALD
                : (mood >= 30 ? AstralTheme.ACCENT_AMBER : AstralTheme.ACCENT_ROSE));
        AstralDraw.drawProgressBar(g, this.font, x0 + 8, y0 + 95, 88, 10,
                Math.min(1.0f, mood / 100.0f), moodColor, "Mood " + mood + "%");

        int arcane = menu.getData(EarthlingMenu.DATA_ARCANE_CHARGE);
        AstralDraw.drawProgressBar(g, this.font, x0 + 8, y0 + 108, 88, 10,
                Math.min(1.0f, arcane / 100.0f), AstralTheme.ACCENT_AMETHYST, "Arcane " + arcane + "/100");

        EarthlingWorkState st = EarthlingWorkState.byIndex(menu.getData(EarthlingMenu.DATA_WORK_STATE));
        SimActivity simAct = SimActivity.byIndex(menu.getData(EarthlingMenu.DATA_SIM_ACTIVITY));
        int stateColor = st.isPausedError() ? AstralTheme.ACCENT_AMBER
                : (st == EarthlingWorkState.WORKING ? AstralTheme.ACCENT_EMERALD
                : (st == EarthlingWorkState.RESTING ? AstralTheme.ACCENT_ICE : AstralTheme.TEXT_SECONDARY));
        AstralDraw.drawCard(g, x0 + 8, y0 + 122, 88, 19, st == EarthlingWorkState.WORKING || st.isPausedError(), false, stateColor);
        g.fill(x0 + 13, y0 + 130, x0 + 16, y0 + 133, stateColor);
        String stLabel = (!st.isPausedError() && draftSettings != null && draftSettings.getMode().isBaseAutomationMode() && simAct != SimActivity.NONE)
                ? Component.translatable(simAct.getTranslationKey()).getString()
                : Component.translatable(st.getTranslationKey()).getString();
        g.drawString(this.font, this.font.plainSubstrByWidth(stLabel, 72), x0 + 20, y0 + 128, stateColor, false);

        g.drawString(this.font, "Tooling & Supplies", x0 + 105, y0 + 6, AstralTheme.TEXT_SECONDARY, false);
        AstralDraw.drawBadge(g, this.font, x0 + 244, y0 + 4, "12", AstralTheme.ACCENT_CYAN);

        // Read-only Assigned Jobs card
        EarthlingRecord rec = resolveEarthlingRecord(e);
        List<WorkArea> assignedZones = resolveAssignedWorkAreas(rec);
        List<MineShaftGateRecord> assignedGates = resolveAssignedMineGates(rec);
        int totalJobs = assignedZones.size() + assignedGates.size();
        WorkAreaType activeRole = e != null ? e.getActiveWorkRole() : null;
        if (activeRole == null && !assignedZones.isEmpty()) {
            activeRole = assignedZones.get(0).getType();
        }
        int zoneAccent = !assignedGates.isEmpty() && assignedZones.isEmpty()
                ? AstralTheme.ACCENT_CYAN
                : (activeRole != null ? activeRole.getMapColor() : AstralTheme.ACCENT_SLATE);
        boolean zoneHov = hit(mouseX, mouseY, x0 + 105, y0 + 25, 42, 54);
        AstralDraw.drawCard(g, x0 + 105, y0 + 25, 42, 54, totalJobs > 0, zoneHov, zoneAccent);
        g.drawCenteredString(this.font, "Jobs", x0 + 126, y0 + 29, AstralTheme.TEXT_MUTED);
        if (totalJobs == 0) {
            g.drawCenteredString(this.font, "None", x0 + 126, y0 + 43, AstralTheme.TEXT_SECONDARY);
            g.drawCenteredString(this.font, "Follow", x0 + 126, y0 + 57, AstralTheme.ACCENT_ICE);
        } else {
            String roleShort = !assignedGates.isEmpty() && activeRole == null
                    ? "Mining"
                    : (activeRole != null ? this.font.plainSubstrByWidth(activeRole.getDefaultLabel(), 36) : "Work");
            g.drawCenteredString(this.font, roleShort, x0 + 126, y0 + 43, zoneAccent);
            g.drawCenteredString(this.font, totalJobs + (totalJobs == 1 ? " block" : " blks"),
                    x0 + 126, y0 + 57, AstralTheme.TEXT_PRIMARY);
        }

        g.drawString(this.font, "Diet", x0 + 226, y0 + 26, AstralTheme.TEXT_SECONDARY, false);

        // Read-only Chest & Tool Block Rule Info box (y0 + 83 .. 117)
        boolean hasChest = menu.getData(EarthlingMenu.DATA_HAS_CHEST) == 1 || menu.getInitialChestPos() != null;
        BlockPos chestPos = e != null ? e.getLinkedChestPos() : menu.getInitialChestPos();
        AstralDraw.drawWell(g, x0 + 105, y0 + 83, 162, 34, AstralTheme.BORDER_SUBTLE);
        String chestText = (hasChest && chestPos != null)
                ? "Chest: " + chestPos.getX() + ", " + chestPos.getY() + ", " + chestPos.getZ()
                : "Chest: None (set on Tool Block)";
        g.drawString(this.font, this.font.plainSubstrByWidth(chestText, 154),
                x0 + 110, y0 + 88, hasChest ? AstralTheme.ACCENT_EMERALD : AstralTheme.TEXT_MUTED, false);
        g.drawString(this.font, this.font.plainSubstrByWidth("Edit jobs at Tool Block", 154),
                x0 + 110, y0 + 102, AstralTheme.ACCENT_ICE, false);

        // 4x3 Tooling & Supplies slot frames
        int activeToolSlot = menu.getData(EarthlingMenu.DATA_ACTIVE_TOOL_SLOT);
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 4; col++) {
                int idx = row * 4 + col;
                int sx = x0 + EarthlingMenu.TOOL_GRID_X + col * 18 - 1;
                int sy = y0 + EarthlingMenu.TOOL_GRID_Y + row * 18 - 1;
                AstralDraw.drawSlotFrame(g, sx, sy, idx == activeToolSlot, true);
            }
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                AstralDraw.drawSlotFrame(g, x0 + EarthlingMenu.PLAYER_INV_X + col * 18 - 1,
                        y0 + EarthlingMenu.PLAYER_INV_Y + row * 18 - 1, false, true);
            }
        }
        for (int col = 0; col < 9; col++) {
            AstralDraw.drawSlotFrame(g, x0 + EarthlingMenu.PLAYER_INV_X + col * 18 - 1,
                    y0 + EarthlingMenu.PLAYER_INV_Y + 58 - 1, false, true);
        }

        for (BtnRect btn : buttons) {
            boolean hover = btn.contains(mouseX, mouseY);
            AstralDraw.drawButton(g, this.font, btn.x, btn.y, btn.w, btn.h,
                    btn.label, btn.accent, btn.enabled, btn.active, hover, btn.icon);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(this.font, this.title, this.titleLabelX, this.titleLabelY, AstralTheme.TEXT_PRIMARY, false);
        g.drawString(this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, AstralTheme.TEXT_SECONDARY, false);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        if (!renderMainHoverTooltips(g, mouseX, mouseY)) {
            this.renderTooltip(g, mouseX, mouseY);
        }
    }

    private boolean renderMainHoverTooltips(GuiGraphics g, int mouseX, int mouseY) {
        int x0 = this.leftPos;
        int y0 = this.topPos;
        if (hit(mouseX, mouseY, x0 + 105, y0 + 25, 42, 54)) {
            EarthlingRecord rec = resolveEarthlingRecord(menu.getEarthling());
            List<WorkArea> assigned = resolveAssignedWorkAreas(rec);
            List<MineShaftGateRecord> gates = resolveAssignedMineGates(rec);
            List<Component> lines = new ArrayList<>();
            if (assigned.isEmpty() && gates.isEmpty()) {
                lines.add(Component.literal("No Tool Blocks Assigned"));
                lines.add(Component.literal("Assign this Earthling from any placed Tool Block").withColor(AstralTheme.TEXT_MUTED));
            } else {
                lines.add(Component.literal("Assigned Tool Blocks (Priority):"));
                for (MineShaftGateRecord gate : gates) {
                    lines.add(Component.literal("⛏ " + gate.getName() + " [Mine Gate]").withColor(AstralTheme.ACCENT_CYAN));
                }
                for (int i = 0; i < assigned.size(); i++) {
                    WorkArea wa = assigned.get(i);
                    lines.add(Component.literal((i + 1) + ". " + wa.getName() + " [" + wa.getType().getDefaultLabel() + "]")
                            .withColor(wa.getType().getMapColor()));
                }
                lines.add(Component.literal("Reorder priority in Rune Stone · Edit at Tool Block").withColor(AstralTheme.TEXT_MUTED));
            }
            g.renderComponentTooltip(this.font, lines, mouseX, mouseY);
            return true;
        }
        for (BtnRect btn : buttons) {
            if (btn.contains(mouseX, mouseY) && btn.tooltip != null && !btn.tooltip.isBlank()) {
                g.renderTooltip(this.font, Component.literal(btn.tooltip), mouseX, mouseY);
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            for (BtnRect btn : buttons) {
                if (btn.contains(mouseX, mouseY)) {
                    btn.action.run();
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private static boolean hit(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }
}

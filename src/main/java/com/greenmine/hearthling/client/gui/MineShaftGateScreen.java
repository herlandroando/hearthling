package com.greenmine.hearthling.client.gui;

import com.greenmine.hearthling.client.gui.ui.AstralCustomButton;
import com.greenmine.hearthling.client.gui.ui.AstralDraw;
import com.greenmine.hearthling.client.gui.ui.AstralEditBox;
import com.greenmine.hearthling.client.gui.ui.AstralTheme;
import com.greenmine.hearthling.earthling.task.EarthlingWorkState;
import com.greenmine.hearthling.earthling.task.ToolSaverMode;
import com.greenmine.hearthling.network.C2SMineGateActionPacket;
import com.greenmine.hearthling.registry.ModItems;
import com.greenmine.hearthling.settlement.BlacksmithMaterialFilter;
import com.greenmine.hearthling.settlement.BrightAuraService;
import com.greenmine.hearthling.settlement.ChestGroup;
import com.greenmine.hearthling.settlement.CookItemFilter;
import com.greenmine.hearthling.settlement.EarthlingRecord;
import com.greenmine.hearthling.settlement.FarmCropFilter;
import com.greenmine.hearthling.settlement.MineShaftGateRecord;
import com.greenmine.hearthling.settlement.PlayerSettlement;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Dark-Astral UI screen opened when right-clicking a placed Mine Shaft Gate block.
 * Lets the player name the gate, choose mining mode & target depth (default Y = -58),
 * adjust scan radius, assign Earthlings, link harvest chests/groups, and rescan.
 */
public final class MineShaftGateScreen extends Screen implements StationOverlayPickers.Host {
    private final BlockPos gatePos;
    private final UUID gateId;
    private PlayerSettlement settlement;
    private String feedbackMessage;

    private final StationOverlayPickers overlayPickers = new StationOverlayPickers(this);

    private String draftName = "Mine Gate";
    private int draftTargetY = MineShaftGateRecord.DEFAULT_TARGET_Y;
    private int draftMineMinY = MineShaftGateRecord.DEFAULT_TARGET_Y;
    private int draftMineMaxY = MineShaftGateRecord.DEFAULT_TARGET_Y;
    private boolean draftMineYConfirmed = false;
    private int draftRadius = MineShaftGateRecord.DEFAULT_RADIUS;
    private int draftStairWidth = MineShaftGateRecord.DEFAULT_STAIR_WIDTH;
    private MineShaftGateRecord.GateMineMode draftMode = MineShaftGateRecord.GateMineMode.ORE_TO_BOTTOM;
    private MineShaftGateRecord.GateShaftType draftShaftType = MineShaftGateRecord.GateShaftType.ROPE;
    private final Set<BlockPos> draftLinkedChests = new LinkedHashSet<>();
    private final Set<UUID> draftLinkedChestGroups = new LinkedHashSet<>();
    private boolean draftCopperDrill = false;
    private ToolSaverMode draftToolSaver = ToolSaverMode.VALUABLE;
    private boolean draftDropIfNoChest = false;
    private boolean draftHarvestFilterEnabled = false;
    private List<String> draftHarvestFilterRules = new ArrayList<>();
    private boolean draftAllowProtectedZones = false;

    private boolean chestPickerOpen = false;
    private double chestPickerScroll = 0;

    private AstralEditBox nameBox;
    private AstralEditBox mineMinYBox;
    private AstralEditBox mineMaxYBox;
    private int panelX, panelY, panelW, panelH;

    public MineShaftGateScreen(BlockPos gatePos, UUID gateId, CompoundTag settlementNbt, String feedbackMessage) {
        super(Component.translatable("screen.hearthling.mine_gate.title"));
        this.gatePos = gatePos != null ? gatePos.immutable() : BlockPos.ZERO;
        this.gateId = gateId;
        this.settlement = PlayerSettlement.fromNbt(settlementNbt);
        this.feedbackMessage = feedbackMessage != null ? feedbackMessage : "";
        loadGateIntoDraft();
    }

    public boolean isForGate(UUID id) {
        return id != null && id.equals(this.gateId);
    }

    public void refreshSnapshot(CompoundTag settlementNbt, String feedbackMessage) {
        this.settlement = PlayerSettlement.fromNbt(settlementNbt);
        this.feedbackMessage = feedbackMessage != null ? feedbackMessage : "";
        if (resolveGate() != null && !hasUnsavedDraftDiff()) {
            loadGateIntoDraft();
        }
        rebuildWidgets();
    }

    public void openChestPickerForTest() {
        this.chestPickerOpen = true;
        this.chestPickerScroll = 0;
        rebuildWidgets();
    }

    public void saveSettingsForTest(String newName, int newRadius) {
        this.chestPickerOpen = false;
        this.draftName = newName;
        this.draftRadius = newRadius;
        if (this.nameBox != null) {
            this.nameBox.setValue(newName);
        }
        rebuildWidgets();
        sendSaveSettings();
    }

    private boolean hasUnsavedDraftDiff() {
        MineShaftGateRecord gate = resolveGate();
        if (gate == null) return false;
        String currentName = nameBox != null ? nameBox.getValue() : draftName;
        int curMinY = parseDraftY(mineMinYBox, draftMineMinY);
        int curMaxY = parseDraftY(mineMaxYBox, draftMineMaxY);
        return !gate.getName().equals(currentName)
                || gate.getTargetY() != draftTargetY
                || gate.getEffectiveMineMinY() != curMinY
                || gate.getEffectiveMineMaxY() != curMaxY
                || gate.isMineYConfirmed() != draftMineYConfirmed
                || gate.getHorizontalRadius() != draftRadius
                || gate.getStairWidth() != draftStairWidth
                || gate.getMineMode() != draftMode
                || gate.getShaftType() != draftShaftType
                || !gate.getLinkedChestPositions().equals(draftLinkedChests)
                || !gate.getLinkedChestGroupIds().equals(draftLinkedChestGroups)
                || gate.isCopperDrillEnabled() != draftCopperDrill
                || gate.getToolSaverMode() != draftToolSaver
                || gate.isDropIfNoChest() != draftDropIfNoChest
                || gate.isHarvestFilterEnabled() != draftHarvestFilterEnabled
                || !gate.getHarvestFilterRules().equals(draftHarvestFilterRules)
                || gate.isAllowProtectedZones() != draftAllowProtectedZones;
    }

    private void loadGateIntoDraft() {
        MineShaftGateRecord gate = resolveGate();
        if (gate == null) return;
        this.draftName = gate.getName();
        this.draftTargetY = gate.getTargetY();
        this.draftMineMinY = gate.getEffectiveMineMinY();
        this.draftMineMaxY = gate.getEffectiveMineMaxY();
        this.draftMineYConfirmed = gate.isMineYConfirmed();
        this.draftRadius = gate.getHorizontalRadius();
        this.draftStairWidth = gate.getStairWidth();
        this.draftMode = gate.getMineMode();
        this.draftShaftType = MineShaftGateRecord.GateShaftType.ROPE;
        this.draftLinkedChests.clear();
        this.draftLinkedChests.addAll(gate.getLinkedChestPositions());
        this.draftLinkedChestGroups.clear();
        this.draftLinkedChestGroups.addAll(gate.getLinkedChestGroupIds());
        this.draftCopperDrill = gate.isCopperDrillEnabled();
        this.draftToolSaver = gate.getToolSaverMode();
        this.draftDropIfNoChest = gate.isDropIfNoChest();
        this.draftHarvestFilterEnabled = gate.isHarvestFilterEnabled();
        this.draftHarvestFilterRules = new ArrayList<>(gate.getHarvestFilterRules());
        this.draftAllowProtectedZones = gate.isAllowProtectedZones();
        syncOverlayContext(gate);
    }

    private void syncOverlayContext(MineShaftGateRecord gate) {
        overlayPickers.syncContext(
                settlement,
                gate != null ? gate.getDimension() : "minecraft:overworld",
                new ArrayList<>(draftLinkedChests),
                new ArrayList<>(draftLinkedChestGroups),
                draftHarvestFilterEnabled,
                draftHarvestFilterRules,
                FarmCropFilter.ANY,
                CookItemFilter.ANY,
                CookItemFilter.ANY,
                BlacksmithMaterialFilter.DEFAULT
        );
    }

    private int clampGateY(int y) {
        int topBound = Math.max(-62, gatePos.getY() - 1);
        return Math.max(-62, Math.min(topBound, y));
    }

    private int parseDraftY(AstralEditBox box, int fallback) {
        if (box == null) return clampGateY(fallback);
        String raw = box.getValue().trim();
        if (raw.isEmpty() || "-".equals(raw)) return clampGateY(fallback);
        try {
            return clampGateY(Integer.parseInt(raw));
        } catch (NumberFormatException ignored) {
            return clampGateY(fallback);
        }
    }

    private MineShaftGateRecord resolveGate() {
        if (settlement == null) return null;
        if (gateId != null) {
            MineShaftGateRecord g = settlement.getMineShaftGate(gateId);
            if (g != null) return g;
        }
        for (MineShaftGateRecord g : settlement.getMineShaftGates()) {
            if (gatePos.equals(g.getGatePos())) return g;
        }
        return null;
    }

    @Override
    protected void init() {
        panelW = Math.max(364, Math.min(448, this.width - 24));
        panelH = Math.max(276, Math.min(304, this.height - 16));
        panelX = (this.width - panelW) / 2;
        panelY = (this.height - panelH) / 2;
        overlayPickers.initLayout(this.font, this.width, this.height);
        syncOverlayContext(resolveGate());

        int leftX = panelX + 10;
        int leftW = (panelW - 28) / 2;
        int rightX = leftX + leftW + 8;
        int rightW = panelW - leftW - 28;

        // Close button
        addRenderableWidget(new AstralCustomButton(
                panelX + panelW - 24, panelY + 4, 18, 16,
                Component.literal("×"), AstralTheme.ACCENT_ROSE, b -> onClose())
                .withTooltip("Close (Esc)"));

        // Left column: Name, Mode, Stair Depth, Mine Y Range, Radius, Width, Chests
        String prevName = nameBox != null ? nameBox.getValue() : draftName;
        nameBox = new AstralEditBox(this.font, leftX, panelY + 38, leftW, 14, Component.literal("Gate Name"));
        nameBox.setMaxLength(24);
        nameBox.setValue(prevName);
        nameBox.setResponder(s -> draftName = s);
        addRenderableWidget(nameBox);

        String modeText = draftMode == MineShaftGateRecord.GateMineMode.ORE_TO_BOTTOM
                ? "Ore + Rope"
                : "Rope Only";
        addRenderableWidget(new AstralCustomButton(
                leftX, panelY + 55, leftW, 14,
                Component.literal(modeText),
                AstralTheme.ACCENT_CYAN,
                b -> {
                    draftMode = draftMode.next();
                    rebuildWidgets();
                })
                .withSelected(true)
                .withTooltip("Ore + Rope carves the diagonal rope tunnel first, then mines ores inside Mine Y Min..Max; Rope Only carves the rope tunnel"));

        // Stair Target Y row: [Y -8] [Bottom] [Y +8]
        int thirdW = (leftW - 6) / 3;
        addRenderableWidget(new AstralCustomButton(
                leftX, panelY + 82, thirdW, 14,
                Component.literal("Y -8"), AstralTheme.ACCENT_ICE,
                b -> {
                    draftTargetY = Math.max(-62, draftTargetY - 8);
                    rebuildWidgets();
                })
                .withTooltip("Dig rope shaft deeper by 8 blocks"));

        addRenderableWidget(new AstralCustomButton(
                leftX + thirdW + 3, panelY + 82, thirdW, 14,
                Component.literal("Bottom"), draftTargetY <= -56 ? AstralTheme.ACCENT_EMERALD : AstralTheme.ACCENT_SLATE,
                b -> {
                    draftTargetY = MineShaftGateRecord.DEFAULT_TARGET_Y;
                    rebuildWidgets();
                })
                .withSelected(draftTargetY <= -56)
                .withTooltip("Reset rope target depth to bottom (Y = -58)"));

        addRenderableWidget(new AstralCustomButton(
                leftX + (thirdW + 3) * 2, panelY + 82, leftW - (thirdW + 3) * 2, 14,
                Component.literal("Y +8"), AstralTheme.ACCENT_ICE,
                b -> {
                    draftTargetY = Math.min(Math.max(-62, gatePos.getY() - 1), draftTargetY + 8);
                    rebuildWidgets();
                })
                .withTooltip("Set shallower rope target depth"));

        // Mine Y Min .. Max numeric inputs
        int boxW = (leftW - 16) / 2;
        String prevMin = mineMinYBox != null ? mineMinYBox.getValue() : String.valueOf(draftMineMinY);
        mineMinYBox = new AstralEditBox(this.font, leftX, panelY + 109, boxW, 14, Component.literal("Min Y"));
        mineMinYBox.setMaxLength(5);
        mineMinYBox.setValue(prevMin);
        mineMinYBox.setResponder(s -> {
            try {
                if (!s.isBlank() && !"-".equals(s.trim())) {
                    draftMineMinY = clampGateY(Integer.parseInt(s.trim()));
                }
            } catch (NumberFormatException ignored) {}
        });
        addRenderableWidget(mineMinYBox);

        String prevMax = mineMaxYBox != null ? mineMaxYBox.getValue() : String.valueOf(draftMineMaxY);
        mineMaxYBox = new AstralEditBox(this.font, leftX + leftW - boxW, panelY + 109, boxW, 14, Component.literal("Max Y"));
        mineMaxYBox.setMaxLength(5);
        mineMaxYBox.setValue(prevMax);
        mineMaxYBox.setResponder(s -> {
            try {
                if (!s.isBlank() && !"-".equals(s.trim())) {
                    draftMineMaxY = clampGateY(Integer.parseInt(s.trim()));
                }
            } catch (NumberFormatException ignored) {}
        });
        addRenderableWidget(mineMaxYBox);

        // Radius row: 16 / 24 / 32
        addRenderableWidget(new AstralCustomButton(
                leftX, panelY + 126, thirdW, 14,
                Component.literal("R:16"), draftRadius == 16 ? AstralTheme.ACCENT_AMETHYST : AstralTheme.ACCENT_SLATE,
                b -> { draftRadius = 16; rebuildWidgets(); })
                .withSelected(draftRadius == 16));
        addRenderableWidget(new AstralCustomButton(
                leftX + thirdW + 3, panelY + 126, thirdW, 14,
                Component.literal("R:24"), draftRadius == 24 ? AstralTheme.ACCENT_AMETHYST : AstralTheme.ACCENT_SLATE,
                b -> { draftRadius = 24; rebuildWidgets(); })
                .withSelected(draftRadius == 24));
        addRenderableWidget(new AstralCustomButton(
                leftX + (thirdW + 3) * 2, panelY + 126, leftW - (thirdW + 3) * 2, 14,
                Component.literal("R:32"), draftRadius == 32 ? AstralTheme.ACCENT_AMETHYST : AstralTheme.ACCENT_SLATE,
                b -> { draftRadius = 32; rebuildWidgets(); })
                .withSelected(draftRadius == 32));

        // Shaft width row: W:1 / W:2 / W:3
        addRenderableWidget(new AstralCustomButton(
                leftX, panelY + 143, thirdW, 14,
                Component.literal("W:1"), draftStairWidth == 1 ? AstralTheme.ACCENT_CYAN : AstralTheme.ACCENT_SLATE,
                b -> { draftStairWidth = 1; rebuildWidgets(); })
                .withSelected(draftStairWidth == 1)
                .withTooltip("1-block wide straight rope shaft"));
        addRenderableWidget(new AstralCustomButton(
                leftX + thirdW + 3, panelY + 143, thirdW, 14,
                Component.literal("W:2"), draftStairWidth == 2 ? AstralTheme.ACCENT_CYAN : AstralTheme.ACCENT_SLATE,
                b -> { draftStairWidth = 2; rebuildWidgets(); })
                .withSelected(draftStairWidth == 2)
                .withTooltip("2-block wide straight rope shaft"));
        addRenderableWidget(new AstralCustomButton(
                leftX + (thirdW + 3) * 2, panelY + 143, leftW - (thirdW + 3) * 2, 14,
                Component.literal("W:3"), draftStairWidth == 3 ? AstralTheme.ACCENT_CYAN : AstralTheme.ACCENT_SLATE,
                b -> { draftStairWidth = 3; rebuildWidgets(); })
                .withSelected(draftStairWidth == 3)
                .withTooltip("3-block wide straight rope shaft"));

        // Linked Chests / Groups picker button
        boolean hasChestLink = !draftLinkedChests.isEmpty() || !draftLinkedChestGroups.isEmpty();
        addRenderableWidget(new AstralCustomButton(
                leftX, panelY + 160, leftW - 19, 15,
                Component.literal(this.font.plainSubstrByWidth(buildChestSummary(), leftW - 25)),
                hasChestLink ? AstralTheme.ACCENT_AMBER : AstralTheme.ACCENT_CYAN,
                b -> {
                    chestPickerOpen = !chestPickerOpen;
                    chestPickerScroll = 0;
                    rebuildWidgets();
                })
                .withSelected(chestPickerOpen || hasChestLink)
                .withTooltip("Link a harvest chest or Chest Group (otherwise auto-detects nearby or Storage chests)"));

        addRenderableWidget(new AstralCustomButton(
                leftX + leftW - 17, panelY + 160, 17, 15,
                Component.literal("×"), hasChestLink ? AstralTheme.ACCENT_ROSE : AstralTheme.ACCENT_SLATE,
                b -> {
                    draftLinkedChests.clear();
                    draftLinkedChestGroups.clear();
                    rebuildWidgets();
                })
                .withTooltip("Reset chests to Auto-detect"));

        MineShaftGateRecord currentGate = resolveGate();
        boolean protectedPending = currentGate != null && currentGate.isProtectedZonePendingApproval();
        if (protectedPending && !draftAllowProtectedZones) {
            addRenderableWidget(new AstralCustomButton(
                    leftX, panelY + 203, leftW, 15,
                    Component.literal("! Approve Protected Area"),
                    AstralTheme.ACCENT_AMBER,
                    b -> sendApproveProtectedZones())
                    .withSelected(true)
                    .withTooltip("Miner paused at a protected Work Area/Totem zone. Click to allow mining through protected zones (anchors & containers stay safe)."));
        } else {
            addRenderableWidget(new AstralCustomButton(
                    leftX, panelY + 203, leftW, 15,
                    Component.literal(draftAllowProtectedZones ? "Protected Area: Allowed" : "Protected Area: Blocked"),
                    draftAllowProtectedZones ? AstralTheme.ACCENT_EMERALD : AstralTheme.ACCENT_SLATE,
                    b -> {
                        draftAllowProtectedZones = !draftAllowProtectedZones;
                        sendSaveSettings();
                    })
                    .withSelected(draftAllowProtectedZones)
                    .withTooltip("Allow mining inside settlement Work Area & Totem 4-block zones (Gates, Torches, Chests, Totem, WorkStations & containers stay protected)."));
        }

        // Confirm Mine Y + Save & Rescan buttons
        if (draftMode == MineShaftGateRecord.GateMineMode.ORE_TO_BOTTOM) {
            addRenderableWidget(new AstralCustomButton(
                    leftX, panelY + panelH - 56, leftW, 15,
                    Component.literal(draftMineYConfirmed ? "✓ Update & Mine Y Range" : "Confirm & Start Mining"),
                    draftMineYConfirmed ? AstralTheme.ACCENT_EMERALD : AstralTheme.ACCENT_AMBER,
                    b -> sendConfirmMineY())
                    .withSelected(true)
                    .withTooltip("Confirm Mine Y Min..Max and start/resume ore mining after the staircase finishes"));
        }

        int halfLeft = (leftW - 4) / 2;
        addRenderableWidget(new AstralCustomButton(
                leftX, panelY + panelH - 38, halfLeft, 16,
                Component.literal("Save Gate"), AstralTheme.ACCENT_EMERALD,
                b -> sendSaveSettings())
                .withSelected(true)
                .withTooltip("Apply name, depth, radius, mode, Mine Y range, and chest links"));

        addRenderableWidget(new AstralCustomButton(
                leftX + halfLeft + 4, panelY + panelH - 38, leftW - halfLeft - 4, 16,
                Component.literal("Rescan"), AstralTheme.ACCENT_AMBER,
                b -> PacketDistributor.sendToServer(new C2SMineGateActionPacket(
                        C2SMineGateActionPacket.Action.RESCAN_MINE, gateId, null, null)))
                .withTooltip("Rescan shaft and ores for assigned miners"));

        // Right column: Earthling Assignment toggles (hidden while Chest Picker overlay covers right pane)
        if (!chestPickerOpen) {
            List<EarthlingRecord> roster = new ArrayList<>(settlement.getEarthlings());
            int pillCols = 2;
            int pillGap = 4;
            int pillW = (rightW - pillGap) / pillCols;
            int listStartY = panelY + 46;
            int maxVisible = Math.min(roster.size(), 8);
            for (int i = 0; i < maxVisible; i++) {
                EarthlingRecord rec = roster.get(i);
                boolean assigned = gateId != null && rec.getAssignedMineGateIds().contains(gateId);
                int col = i % pillCols;
                int row = i / pillCols;
                int bx = rightX + col * (pillW + pillGap);
                int by = listStartY + row * 19;
                String label = (assigned ? "✓ " : "+ ") + this.font.plainSubstrByWidth(rec.getName(), pillW - 14);
                addRenderableWidget(new AstralCustomButton(
                        bx, by, pillW, 16,
                        Component.literal(label),
                        assigned ? AstralTheme.ACCENT_EMERALD : AstralTheme.ACCENT_SLATE,
                        b -> PacketDistributor.sendToServer(new C2SMineGateActionPacket(
                                C2SMineGateActionPacket.Action.TOGGLE_EARTHLING, gateId, rec.getEarthlingId(), null)))
                        .withSelected(assigned)
                        .withTooltip((assigned ? "Unassign " : "Assign ") + rec.getName() + " to this Mine Shaft Gate"));
            }

            // Bottom-right Mining Rules: Copper Drill, Tool Saver, No-Chest Fallback, Harvest Filter
            int rHalf = (rightW - 4) / 2;
            int rRow1Y = panelY + panelH - 60;
            int rRow2Y = panelY + panelH - 42;
            addRenderableWidget(new AstralCustomButton(
                    rightX, rRow1Y, rHalf, 15,
                    Component.literal("Drill: " + (draftCopperDrill ? "ON" : "OFF")),
                    draftCopperDrill ? AstralTheme.ACCENT_AMBER : AstralTheme.ACCENT_SLATE,
                    b -> { draftCopperDrill = !draftCopperDrill; sendSaveSettings(); })
                    .withSelected(draftCopperDrill)
                    .withTooltip("Copper Drill Boost: consumes Copper for 2.5x mining speed & ore vein bursts"));

            String saverLbl = switch (draftToolSaver) {
                case VALUABLE -> "Save:Val";
                case ENCHANTED_ONLY -> "Save:Ench";
                case OFF -> "Save:Off";
            };
            addRenderableWidget(new AstralCustomButton(
                    rightX + rHalf + 4, rRow1Y, rightW - rHalf - 4, 15,
                    Component.literal(saverLbl),
                    draftToolSaver == ToolSaverMode.OFF ? AstralTheme.ACCENT_SLATE : AstralTheme.ACCENT_ICE,
                    b -> { draftToolSaver = draftToolSaver.next(); sendSaveSettings(); })
                    .withSelected(draftToolSaver != ToolSaverMode.OFF)
                    .withTooltip("Tool Saver: stop using tools at 1 durability & pull replacements"));

            addRenderableWidget(new AstralCustomButton(
                    rightX, rRow2Y, rHalf, 15,
                    Component.literal(draftDropIfNoChest ? "NoCh:Drop" : "NoCh:Pause"),
                    draftDropIfNoChest ? AstralTheme.ACCENT_AMBER : AstralTheme.ACCENT_CYAN,
                    b -> { draftDropIfNoChest = !draftDropIfNoChest; sendSaveSettings(); })
                    .withTooltip("Fallback if linked chest is missing or full"));

            addRenderableWidget(new AstralCustomButton(
                    rightX + rHalf + 4, rRow2Y, rightW - rHalf - 4, 15,
                    Component.literal((draftHarvestFilterEnabled ? "Flt:ON(" : "Filter(") + draftHarvestFilterRules.size() + ")"),
                    draftHarvestFilterEnabled ? AstralTheme.ACCENT_EMERALD : AstralTheme.ACCENT_SLATE,
                    b -> {
                        syncOverlayContext(resolveGate());
                        overlayPickers.open(StationOverlayPickers.Mode.HARVEST_FILTER);
                    })
                    .withSelected(draftHarvestFilterEnabled)
                    .withTooltip("Open Harvest Filter catalog (keep listed ores/blocks/#tags, void others)"));
        } else {
            int px = rightX - 2;
            int py = panelY + 29;
            int pw = rightW + 4;
            addRenderableWidget(new AstralCustomButton(
                    px + pw - 39, py + 3, 35, 14,
                    Component.literal("Done"), AstralTheme.ACCENT_EMERALD,
                    b -> { chestPickerOpen = false; rebuildWidgets(); }));
        }
    }

    private CompoundTag buildSettingsTag() {
        CompoundTag tag = new CompoundTag();
        String finalName = nameBox != null ? nameBox.getValue().trim() : draftName;
        if (finalName.isEmpty()) finalName = "Mine Gate";
        int parsedMin = parseDraftY(mineMinYBox, draftMineMinY);
        int parsedMax = parseDraftY(mineMaxYBox, draftMineMaxY);
        draftMineMinY = Math.min(parsedMin, parsedMax);
        draftMineMaxY = Math.max(parsedMin, parsedMax);
        if (mineMinYBox != null) mineMinYBox.setValue(String.valueOf(draftMineMinY));
        if (mineMaxYBox != null) mineMaxYBox.setValue(String.valueOf(draftMineMaxY));

        tag.putString("Name", finalName);
        tag.putInt("TargetY", draftTargetY);
        tag.putInt("MineMinY", draftMineMinY);
        tag.putInt("MineMaxY", draftMineMaxY);
        tag.putInt("Radius", draftRadius);
        tag.putInt("StairWidth", draftStairWidth);
        tag.putString("Mode", draftMode.name());
        tag.putString("ShaftType", draftShaftType.name());

        ListTag chestList = new ListTag();
        for (BlockPos p : draftLinkedChests) {
            CompoundTag pt = new CompoundTag();
            pt.putInt("X", p.getX());
            pt.putInt("Y", p.getY());
            pt.putInt("Z", p.getZ());
            chestList.add(pt);
        }
        tag.put("LinkedChests", chestList);

        ListTag groupList = new ListTag();
        for (UUID gid : draftLinkedChestGroups) {
            CompoundTag gt = new CompoundTag();
            gt.putUUID("Id", gid);
            groupList.add(gt);
        }
        tag.put("LinkedChestGroups", groupList);
        tag.putBoolean("CopperDrillEnabled", draftCopperDrill);
        tag.putString("ToolSaverMode", draftToolSaver.name());
        tag.putBoolean("DropIfNoChest", draftDropIfNoChest);
        tag.putBoolean("HarvestFilterEnabled", draftHarvestFilterEnabled);
        ListTag hfList = new ListTag();
        for (String rule : draftHarvestFilterRules) {
            hfList.add(StringTag.valueOf(rule));
        }
        tag.put("HarvestFilterRules", hfList);
        tag.putBoolean("AllowProtectedZones", draftAllowProtectedZones);
        return tag;
    }

    @Override
    public void onOverlayUpdated(boolean saveImmediately) {
        draftHarvestFilterEnabled = overlayPickers.isHarvestFilterEnabled();
        draftHarvestFilterRules = new ArrayList<>(overlayPickers.getHarvestFilterRules());
        if (saveImmediately) {
            sendSaveSettings();
        } else {
            rebuildWidgets();
        }
    }

    public void openHarvestFilterOverlayForTest() {
        syncOverlayContext(resolveGate());
        overlayPickers.open(StationOverlayPickers.Mode.HARVEST_FILTER);
    }

    private void sendSaveSettings() {
        PacketDistributor.sendToServer(new C2SMineGateActionPacket(
                C2SMineGateActionPacket.Action.SAVE_SETTINGS, gateId, null, buildSettingsTag()));
    }

    private void sendConfirmMineY() {
        draftMineYConfirmed = true;
        CompoundTag tag = buildSettingsTag();
        tag.putBoolean("MineYConfirmed", true);
        PacketDistributor.sendToServer(new C2SMineGateActionPacket(
                C2SMineGateActionPacket.Action.CONFIRM_MINE_Y, gateId, null, tag));
    }

    private void sendApproveProtectedZones() {
        draftAllowProtectedZones = true;
        CompoundTag tag = buildSettingsTag();
        tag.putBoolean("AllowProtectedZones", true);
        PacketDistributor.sendToServer(new C2SMineGateActionPacket(
                C2SMineGateActionPacket.Action.APPROVE_PROTECTED_ZONES, gateId, null, tag));
    }

    private String buildChestSummary() {
        if (draftLinkedChests.isEmpty() && draftLinkedChestGroups.isEmpty()) {
            return "Chests: Auto";
        }
        return "Chests: " + draftLinkedChests.size() + "c / " + draftLinkedChestGroups.size() + "g";
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // Rendered explicitly as solid dim backdrop in render() without post-panel blur
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, this.width, this.height, AstralTheme.BACKDROP_DIM);
        AstralDraw.drawPanel(g, panelX, panelY, panelW, panelH, AstralTheme.ACCENT_CYAN);
        AstralDraw.drawHeaderStrip(g, panelX, panelY, panelW, 24, AstralTheme.ACCENT_CYAN);

        g.renderItem(new ItemStack(ModItems.MINE_SHAFT_GATE.get()), panelX + 6, panelY + 4);
        String title = "Mine Shaft Gate · (" + gatePos.getX() + ", " + gatePos.getY() + ", " + gatePos.getZ() + ")";
        g.drawString(this.font, this.font.plainSubstrByWidth(title, panelW - 56), panelX + 26, panelY + 8, AstralTheme.TEXT_PRIMARY, false);

        int leftX = panelX + 10;
        int leftW = (panelW - 28) / 2;
        int rightX = leftX + leftW + 8;
        int rightW = panelW - leftW - 28;

        g.drawString(this.font, "Gate Name", leftX, panelY + 28, AstralTheme.TEXT_SECONDARY, false);
        String depthLabel = "Rope Y:" + draftTargetY + "  R:" + draftRadius + "m  W:" + draftStairWidth;
        g.drawString(this.font, depthLabel, leftX, panelY + 72, AstralTheme.ACCENT_ICE, false);
        String mineYLabel = draftMode == MineShaftGateRecord.GateMineMode.ORE_TO_BOTTOM
                ? (draftMineYConfirmed ? "Mine Y Range (Confirmed)" : "Mine Y Range (Pending)")
                : "Mine Y Range (Rope Only)";
        int mineYColor = draftMineYConfirmed ? AstralTheme.ACCENT_EMERALD : AstralTheme.ACCENT_AMBER;
        g.drawString(this.font, this.font.plainSubstrByWidth(mineYLabel, leftW), leftX, panelY + 99, mineYColor, false);
        g.drawCenteredString(this.font, "..", leftX + leftW / 2, panelY + 112, AstralTheme.TEXT_MUTED);

        // Bright Torch requirement & shaft hint box
        int infoY = panelY + 178;
        AstralDraw.drawWell(g, leftX, infoY, leftW, 22, AstralTheme.BORDER_SUBTLE);
        g.drawString(this.font, this.font.plainSubstrByWidth(
                "Rope Pulley · Bright Torch Req.", leftW - 10),
                leftX + 5, infoY + 3, AstralTheme.ACCENT_EMERALD, false);
        g.drawString(this.font, this.font.plainSubstrByWidth(
                "Shift+Use Gate or Rope to Zip!", leftW - 10),
                leftX + 5, infoY + 12, AstralTheme.TEXT_MUTED, false);

        // Right column: Miners roster (suppressed while Chest Picker overlay occupies right pane)
        if (!chestPickerOpen) {
            AstralDraw.drawWell(g, rightX - 2, panelY + 29, rightW + 4, panelH - 52, AstralTheme.BORDER_SUBTLE);
            g.drawString(this.font, "Assign Miners", rightX + 3, panelY + 34, AstralTheme.TEXT_PRIMARY, false);

            MineShaftGateRecord gate = resolveGate();
            String dim = gate != null ? gate.getDimension() : "minecraft:overworld";
            BlockPos bottomCheck = gate != null ? gate.getStairBottomPos() : new BlockPos(gatePos.getX(), draftTargetY, gatePos.getZ());
            boolean targetLit = BrightAuraService.isInsideBrightAura(settlement, dim, bottomCheck);

            if (settlement.getEarthlings().isEmpty()) {
                g.drawCenteredString(this.font, "No Earthlings summoned", rightX + rightW / 2, panelY + 62, AstralTheme.TEXT_MUTED);
                AstralDraw.drawBadge(g, this.font, rightX + 2, panelY + 90,
                        targetLit ? "Bottom Lit" : "Needs Miner Torch",
                        targetLit ? AstralTheme.ACCENT_EMERALD : AstralTheme.ACCENT_AMBER);
            } else {
                // Show active miner status summary dynamically right below the Earthling toggle pills
                int maxVisible = Math.min(settlement.getEarthlings().size(), 8);
                int rows = (maxVisible + 1) / 2;
                int statusY = Math.max(panelY + 90, panelY + 46 + rows * 19 + 4);
                AstralDraw.drawBadge(g, this.font, rightX + 2, statusY,
                        targetLit ? "Bottom Lit" : "Needs Miner Torch",
                        targetLit ? AstralTheme.ACCENT_EMERALD : AstralTheme.ACCENT_AMBER);

                int rowY = statusY + 17;
                for (EarthlingRecord rec : settlement.getEarthlings()) {
                    if (gateId == null || !rec.getAssignedMineGateIds().contains(gateId)) continue;
                    if (rowY > panelY + panelH - 72) break;
                    String st = rec.isLastScared() ? "Too Dark!" : formatState(rec.getLastWorkState());
                    int col = rec.isLastScared() ? AstralTheme.ACCENT_ROSE : AstralTheme.ACCENT_CYAN;
                    g.drawString(this.font, this.font.plainSubstrByWidth(rec.getName() + ": " + st, rightW - 6),
                            rightX + 3, rowY, col, false);
                    rowY += 11;
                }
            }
        }

        if (!feedbackMessage.isEmpty()) {
            g.drawString(this.font, this.font.plainSubstrByWidth(feedbackMessage, panelW - 20),
                    panelX + 10, panelY + panelH - 14, AstralTheme.ACCENT_AMBER, false);
        }

        int effectiveMX = overlayPickers.isOpen() ? -1 : mouseX;
        int effectiveMY = overlayPickers.isOpen() ? -1 : mouseY;
        super.render(g, effectiveMX, effectiveMY, partialTick);

        if (chestPickerOpen) {
            renderChestPickerOverlay(g, mouseX, mouseY);
        } else if (overlayPickers.isOpen()) {
            overlayPickers.render(g, mouseX, mouseY, partialTick);
        }
    }

    private static String formatState(EarthlingWorkState st) {
        if (st == null) return "Idle";
        return switch (st) {
            case WORKING -> "Mining";
            case COMPLETED -> "Done";
            case PAUSED_NO_TOOL -> "Need Tool!";
            case PAUSED_CHEST_FULL -> "Chest Full!";
            case PAUSED_NO_CHEST -> "Need Chest!";
            case PAUSED_LOW_MOOD -> "Low Mood!";
            case PAUSED_WAIT_MINE_Y -> "Confirm Mine Y!";
            case PAUSED_PROTECTED_ZONE -> "Protected Zone!";
            default -> "Idle";
        };
    }

    private void renderChestPickerOverlay(GuiGraphics g, int mouseX, int mouseY) {
        int leftW = (panelW - 28) / 2;
        int rightX = panelX + 10 + leftW + 8;
        int rightW = panelW - leftW - 28;
        int px = rightX - 2;
        int py = panelY + 29;
        int pw = rightW + 4;
        int ph = panelH - 52;
        AstralDraw.drawPanel(g, px, py, pw, ph, AstralTheme.ACCENT_AMBER);
        AstralDraw.drawHeaderStrip(g, px, py, pw, 20, AstralTheme.ACCENT_AMBER);
        g.drawString(this.font, "Link Chests", px + 6, py + 6, AstralTheme.TEXT_PRIMARY, false);

        MineShaftGateRecord gate = resolveGate();
        String dim = gate != null ? gate.getDimension() : "minecraft:overworld";
        int listX = px + 5;
        int listY = py + 24;
        int listW = pw - 10;
        int rowH = 19;
        int row = 0;

        g.enableScissor(px + 2, listY, px + pw - 2, py + ph - 3);
        BlockPos picked = settlement.getPickedChestPos();
        if (picked != null && dim.equals(settlement.getPickedChestDim())) {
            int ry = (int) (listY + row * rowH - chestPickerScroll);
            boolean linked = draftLinkedChests.contains(picked);
            boolean hov = mouseX >= listX && mouseX <= listX + listW && mouseY >= ry && mouseY < ry + rowH - 2;
            AstralDraw.drawCard(g, listX, ry, listW, rowH - 2, linked, hov, AstralTheme.ACCENT_EMERALD);
            g.drawString(this.font, this.font.plainSubstrByWidth((linked ? "[✓] " : "[+] ") + picked.getX() + "," + picked.getY() + "," + picked.getZ(), listW - 8),
                    listX + 4, ry + 5, linked ? AstralTheme.ACCENT_EMERALD : AstralTheme.TEXT_PRIMARY, false);
            row++;
        }

        for (ChestGroup grp : settlement.getChestGroupsInDimension(dim)) {
            int ry = (int) (listY + row * rowH - chestPickerScroll);
            boolean linked = draftLinkedChestGroups.contains(grp.getId());
            boolean hov = mouseX >= listX && mouseX <= listX + listW && mouseY >= ry && mouseY < ry + rowH - 2;
            AstralDraw.drawCard(g, listX, ry, listW, rowH - 2, linked, hov, AstralTheme.ACCENT_AMBER);
            g.drawString(this.font, this.font.plainSubstrByWidth((linked ? "[✓] Grp: " : "[ ] Grp: ") + grp.getName(), listW - 8),
                    listX + 4, ry + 5, linked ? AstralTheme.ACCENT_AMBER : AstralTheme.TEXT_PRIMARY, false);
            row++;
        }
        g.disableScissor();

        if (row == 0) {
            g.drawCenteredString(this.font, "Shift+Click chest", px + pw / 2, py + ph / 2 - 8, AstralTheme.TEXT_MUTED);
            g.drawCenteredString(this.font, "with Rune Stone", px + pw / 2, py + ph / 2 + 4, AstralTheme.TEXT_MUTED);
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (overlayPickers.isOpen() && overlayPickers.mouseScrolled(mouseX, mouseY, scrollY)) {
            return true;
        }
        if (chestPickerOpen) {
            int leftW = (panelW - 28) / 2;
            int rightX = panelX + 10 + leftW + 8;
            int rightW = panelW - leftW - 28;
            int px = rightX - 2;
            int py = panelY + 29;
            int pw = rightW + 4;
            int ph = panelH - 52;
            if (mouseX >= px && mouseX <= px + pw && mouseY >= py && mouseY <= py + ph) {
                MineShaftGateRecord gate = resolveGate();
                String dim = gate != null ? gate.getDimension() : "minecraft:overworld";
                int count = settlement.getChestGroupsInDimension(dim).size()
                        + (settlement.getPickedChestPos() != null && dim.equals(settlement.getPickedChestDim()) ? 1 : 0);
                double maxScroll = Math.max(0, count * 19.0 - (ph - 28));
                chestPickerScroll = Math.max(0, Math.min(maxScroll, chestPickerScroll - scrollY * 14));
                return true;
            }
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (overlayPickers.isOpen() && overlayPickers.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        if (chestPickerOpen && button == 0) {
            int leftW = (panelW - 28) / 2;
            int rightX = panelX + 10 + leftW + 8;
            int rightW = panelW - leftW - 28;
            int px = rightX - 2;
            int py = panelY + 29;
            int pw = rightW + 4;
            int ph = panelH - 52;
            if (mouseX >= px && mouseX <= px + pw && mouseY >= py + 24 && mouseY <= py + ph) {
                MineShaftGateRecord gate = resolveGate();
                String dim = gate != null ? gate.getDimension() : "minecraft:overworld";
                int idx = (int) ((mouseY - (py + 24) + chestPickerScroll) / 19);
                int cursor = 0;
                BlockPos picked = settlement.getPickedChestPos();
                if (picked != null && dim.equals(settlement.getPickedChestDim())) {
                    if (idx == cursor) {
                        if (!draftLinkedChests.remove(picked)) {
                            draftLinkedChests.add(picked);
                        }
                        rebuildWidgets();
                        return true;
                    }
                    cursor++;
                }
                List<ChestGroup> groups = settlement.getChestGroupsInDimension(dim);
                if (idx >= cursor && idx < cursor + groups.size()) {
                    UUID gid = groups.get(idx - cursor).getId();
                    if (!draftLinkedChestGroups.remove(gid)) {
                        draftLinkedChestGroups.add(gid);
                    }
                    rebuildWidgets();
                    return true;
                }
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (overlayPickers.isOpen() && overlayPickers.keyPressed(keyCode, scanCode, modifiers)) {
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            if (chestPickerOpen) {
                chestPickerOpen = false;
                rebuildWidgets();
                return true;
            }
            onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        if (overlayPickers.isOpen() && overlayPickers.charTyped(codePoint, modifiers)) {
            return true;
        }
        return super.charTyped(codePoint, modifiers);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}

package com.greenmine.hearthling.client.gui;

import com.greenmine.hearthling.client.EarthlingPingManager;
import com.greenmine.hearthling.client.gui.ui.AstralCustomButton;
import com.greenmine.hearthling.client.gui.ui.AstralDraw;
import com.greenmine.hearthling.client.gui.ui.AstralTheme;
import com.greenmine.hearthling.earthling.task.TaskSettings;
import com.greenmine.hearthling.network.C2SRequestMapSlicePacket;
import com.greenmine.hearthling.network.C2SWorkAreaCommandPacket;
import com.greenmine.hearthling.registry.ModItems;
import com.greenmine.hearthling.settlement.BrightAuraService;
import com.greenmine.hearthling.settlement.BrightTorchRecord;
import com.greenmine.hearthling.settlement.EarthlingRecord;
import com.greenmine.hearthling.settlement.GuardDutyMode;
import com.greenmine.hearthling.settlement.MapSliceSampler;
import com.greenmine.hearthling.settlement.MineShaftGateRecord;
import com.greenmine.hearthling.settlement.PlayerSettlement;
import com.greenmine.hearthling.settlement.SupportDutyMode;
import com.greenmine.hearthling.settlement.WorkArea;
import com.greenmine.hearthling.settlement.WorkAreaType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/**
 * Pure Read-Only Dark-Astral Rune Stone Command Overview:
 * - Left: Earthling Roster with HP/Mood bars, Inv, Find & read-only Priority Queue ordering
 * - Center: Interactive Fog-of-War X/Y/Z Map showing Tool Blocks, Mine Shaft Gates & 3D Areas
 * - Right: Scrollable 'Tool Blocks & Areas' Directory + compact Read-Only Inspector & Ping
 *
 * All job configuration, filters, Earthling assignments, and 3D Area setup live at the placed Tool Blocks.
 */
public final class RuneStoneScreen extends Screen {
    private enum DirectoryFilter { ALL, STATIONS, MINES }

    private sealed interface DirectoryEntry permits StationEntry, GateEntry {
        UUID id();
        String name();
        String typeLabel();
        int accentColor();
        BlockPos blockPos();
        String statusBadge();
        int statusColor();
    }

    private record StationEntry(WorkArea area) implements DirectoryEntry {
        @Override public UUID id() { return area.getId(); }
        @Override public String name() { return area.getName(); }
        @Override public String typeLabel() { return area.getType().getDefaultLabel(); }
        @Override public int accentColor() { return area.getType().getMapColor(); }
        @Override public BlockPos blockPos() {
            return area.hasStationPos() ? area.getStationPos() : area.getCenter();
        }
        @Override public String statusBadge() {
            if (area.getType() == WorkAreaType.BUILDING) {
                if (area.isBlueprintCompleted()) return "Done";
                return area.isBlueprintConfigured() ? "BP OK" : "Unset";
            }
            return area.isAreaConfigured() ? "3D OK" : "Unset";
        }
        @Override public int statusColor() {
            if (area.getType() == WorkAreaType.BUILDING) {
                return area.isBlueprintConfigured() ? AstralTheme.ACCENT_EMERALD : AstralTheme.ACCENT_AMBER;
            }
            return area.isAreaConfigured() ? AstralTheme.ACCENT_EMERALD : AstralTheme.ACCENT_AMBER;
        }
    }

    private record GateEntry(MineShaftGateRecord gate) implements DirectoryEntry {
        @Override public UUID id() { return gate.getId(); }
        @Override public String name() { return gate.getName(); }
        @Override public String typeLabel() { return "Mine Gate"; }
        @Override public int accentColor() { return AstralTheme.ACCENT_CYAN; }
        @Override public BlockPos blockPos() { return gate.getGatePos(); }
        @Override public String statusBadge() { return "Y:" + gate.getTargetY(); }
        @Override public int statusColor() { return AstralTheme.ACCENT_CYAN; }
    }

    private final String dimension;
    private PlayerSettlement settlement;
    private String feedback;

    // Map viewport state
    private int mapCenterX;
    private int mapSliceY;
    private int mapCenterZ;
    private int mapStep = 2;
    private boolean surfaceMode = true;
    private int[] mapPixels = new int[MapSliceSampler.GRID_SIZE * MapSliceSampler.GRID_SIZE];

    // Layout geometry
    private int rootX, rootY;
    private int rootW = 436;
    private int rootH = 240;
    private int leftColW = 122;
    private int rightColW = 148;
    private int mapX, mapY;
    private int mapDrawSize = 160;

    // Pan state
    private boolean panning = false;
    private double panStartMouseX, panStartMouseY;
    private int panStartCenterX, panStartCenterZ;
    private long lastPanRefreshMs = 0L;

    // Selection & directory scroll state
    private int rosterPage = 0;
    private UUID selectedEarthlingId;
    private UUID selectedAreaId;
    private UUID selectedGateId;
    private DirectoryFilter dirFilter = DirectoryFilter.ALL;
    private double dirScroll = 0;

    private int dirListX, dirListY, dirListW, dirListH;

    public RuneStoneScreen(String dimension, BlockPos initialCenter, CompoundTag settlementNbt, String feedback) {
        super(Component.translatable("screen.hearthling.rune_stone.title"));
        this.dimension = dimension != null ? dimension : "minecraft:overworld";
        this.mapCenterX = initialCenter != null ? initialCenter.getX() : 0;
        this.mapSliceY = initialCenter != null ? initialCenter.getY() : 64;
        this.mapCenterZ = initialCenter != null ? initialCenter.getZ() : 0;
        this.settlement = PlayerSettlement.fromNbt(settlementNbt);
        this.feedback = feedback != null ? feedback : "";
        Arrays.fill(this.mapPixels, MapSliceSampler.FOG_BLACK);
    }

    public void updateSettlement(CompoundTag settlementNbt, String feedback) {
        this.settlement = PlayerSettlement.fromNbt(settlementNbt);
        if (feedback != null && !feedback.isEmpty()) {
            this.feedback = feedback;
        }
        rebuildWidgets();
    }

    public void updateMapSlice(int centerX, int sliceY, int centerZ, int step, boolean surface, int[] pixels) {
        this.mapCenterX = centerX;
        this.mapSliceY = sliceY;
        this.mapCenterZ = centerZ;
        this.mapStep = Math.max(1, Math.min(4, step));
        this.surfaceMode = surface;
        if (pixels != null && pixels.length == MapSliceSampler.GRID_SIZE * MapSliceSampler.GRID_SIZE) {
            this.mapPixels = pixels;
        }
    }

    private void requestMapRefresh() {
        PacketDistributor.sendToServer(
                new C2SRequestMapSlicePacket(mapCenterX, mapSliceY, mapCenterZ, mapStep, surfaceMode));
    }

    private List<DirectoryEntry> buildDirectoryEntries() {
        List<DirectoryEntry> out = new ArrayList<>();
        if (dirFilter != DirectoryFilter.MINES) {
            for (WorkArea area : settlement.getWorkAreas()) {
                if (dimension.equals(area.getDimension())) {
                    out.add(new StationEntry(area));
                }
            }
        }
        if (dirFilter != DirectoryFilter.STATIONS) {
            for (MineShaftGateRecord gate : settlement.getMineShaftGates()) {
                if (dimension.equals(gate.getDimension())) {
                    out.add(new GateEntry(gate));
                }
            }
        }
        return out;
    }

    private DirectoryEntry resolveSelectedEntry() {
        if (selectedGateId != null) {
            MineShaftGateRecord g = settlement.getMineShaftGate(selectedGateId);
            if (g != null) return new GateEntry(g);
            selectedGateId = null;
        }
        if (selectedAreaId != null) {
            WorkArea a = settlement.getWorkArea(selectedAreaId);
            if (a != null) return new StationEntry(a);
            selectedAreaId = null;
        }
        List<DirectoryEntry> all = buildDirectoryEntries();
        if (!all.isEmpty()) {
            DirectoryEntry first = all.get(0);
            if (first instanceof GateEntry ge) selectedGateId = ge.id();
            else selectedAreaId = first.id();
            return first;
        }
        return null;
    }

    @Override
    protected void init() {
        rootW = Math.min(568, this.width - 8);
        rootH = Math.min(312, this.height - 10);
        rootX = (this.width - rootW) / 2;
        rootY = (this.height - rootH) / 2;

        leftColW = Math.max(106, Math.min(136, (rootW * 26) / 100));
        rightColW = Math.max(134, Math.min(164, (rootW * 33) / 100));

        int centerPaneX = rootX + 7 + leftColW + 6;
        int centerPaneW = rootW - leftColW - rightColW - 26;
        int maxMapH = rootH - 72;
        mapDrawSize = Math.max(120, Math.min(centerPaneW - 2, maxMapH));
        mapX = centerPaneX + (centerPaneW - mapDrawSize) / 2;
        mapY = rootY + 41;

        // Top-right Chronicle & Close
        addRenderableWidget(new AstralCustomButton(
                rootX + rootW - 88, rootY + 3, 62, 14,
                Component.literal("Chronicle"), AstralTheme.ACCENT_AMETHYST,
                b -> Minecraft.getInstance().setScreen(new ChronicleScreen(this.settlement, this)))
                .withTooltip("Read Hearthling Chronicle ("
                        + settlement.getChronicle().getUnlockedCount() + "/"
                        + settlement.getChronicle().getTotalChapters() + ")"));

        addRenderableWidget(new AstralCustomButton(
                rootX + rootW - 22, rootY + 3, 16, 14,
                Component.literal("×"), AstralTheme.ACCENT_ROSE, b -> onClose())
                .withTooltip("Close (Esc)"));

        List<EarthlingRecord> roster = new ArrayList<>(settlement.getEarthlings());
        if (selectedEarthlingId == null && !roster.isEmpty()) {
            selectedEarthlingId = roster.get(0).getEarthlingId();
        } else if (selectedEarthlingId != null && settlement.getEarthling(selectedEarthlingId) == null) {
            selectedEarthlingId = roster.isEmpty() ? null : roster.get(0).getEarthlingId();
        }

        // ---- Left Panel: Earthling Roster ----
        int lx = rootX + 7;
        int pageSize = rootH >= 278 ? 6 : 4;
        int maxPage = Math.max(0, (roster.size() - 1) / pageSize);
        rosterPage = Math.max(0, Math.min(rosterPage, maxPage));
        int startIdx = rosterPage * pageSize;
        int ry = rootY + 33;
        for (int i = startIdx; i < Math.min(roster.size(), startIdx + pageSize); i++) {
            EarthlingRecord rec = roster.get(i);
            final UUID id = rec.getEarthlingId();
            boolean isSel = id.equals(selectedEarthlingId);
            String badge = resolveRosterBadge(rec);
            int col = resolveRosterColor(rec, isSel);
            addRenderableWidget(new AstralCustomButton(
                    lx, ry, leftColW, 15,
                    Component.literal(this.font.plainSubstrByWidth(rec.getName(), leftColW - this.font.width(badge) - 10) + badge),
                    col,
                    b -> { selectedEarthlingId = id; rebuildWidgets(); })
                    .withSelected(isSel));
            ry += 16;
        }
        if (roster.size() > pageSize) {
            addRenderableWidget(new AstralCustomButton(
                    lx + leftColW - 34, rootY + 21, 16, 11,
                    Component.literal("<"), AstralTheme.ACCENT_CYAN,
                    b -> { if (rosterPage > 0) { rosterPage--; rebuildWidgets(); } }));
            addRenderableWidget(new AstralCustomButton(
                    lx + leftColW - 16, rootY + 21, 16, 11,
                    Component.literal(">"), AstralTheme.ACCENT_CYAN,
                    b -> { if (rosterPage < maxPage) { rosterPage++; rebuildWidgets(); } }));
        }

        int statBaseY = rootY + 35 + pageSize * 16;
        if (selectedEarthlingId != null) {
            EarthlingRecord sel = settlement.getEarthling(selectedEarthlingId);
            if (sel != null) {
                int btnY = statBaseY + 13;
                int halfActW = (leftColW - 2) / 2;
                addRenderableWidget(new AstralCustomButton(
                        lx, btnY, halfActW, 14,
                        Component.literal("Inv"), AstralTheme.ACCENT_CYAN,
                        b -> PacketDistributor.sendToServer(
                                new C2SWorkAreaCommandPacket(C2SWorkAreaCommandPacket.Action.OPEN_EARTHLING_GUI, selectedEarthlingId, null, null)))
                        .withTooltip("Open " + sel.getName() + "'s personal inventory & Diet"));

                addRenderableWidget(new AstralCustomButton(
                        lx + halfActW + 2, btnY, leftColW - halfActW - 2, 14,
                        Component.literal("Find"), AstralTheme.ACCENT_ICE,
                        b -> {
                            mapCenterX = sel.getLastPos().getX();
                            mapCenterZ = sel.getLastPos().getZ();
                            if (!surfaceMode) mapSliceY = sel.getLastPos().getY();
                            requestMapRefresh();
                        })
                        .withTooltip("Center map on " + sel.getName()));

                // Priority Queue (read-only list + priority reorder arrows only)
                List<UUID> assignedGates = sel.getAssignedMineGateIds();
                List<UUID> assigned = sel.getAssignedWorkAreaIds();
                int py = btnY + 27;
                int maxBottom = rootY + rootH - 18;
                for (int gi = 0; gi < assignedGates.size() && py + 14 <= maxBottom; gi++) {
                    final int gIdx = gi;
                    UUID gid = assignedGates.get(gi);
                    MineShaftGateRecord gate = settlement.getMineShaftGate(gid);
                    String gLabel = "⛏ " + (gate != null ? gate.getName() : "Mine Gate");
                    boolean canReorder = assignedGates.size() > 1;
                    int labelW = canReorder ? (leftColW - 32) : leftColW;
                    addRenderableWidget(new AstralCustomButton(
                            lx, py, labelW, 14,
                            Component.literal(this.font.plainSubstrByWidth(gLabel, labelW - 6)), AstralTheme.ACCENT_CYAN,
                            b -> {
                                if (gate != null) {
                                    selectGate(gate);
                                }
                            }).withSelected(gid.equals(selectedGateId)));
                    if (canReorder) {
                        addRenderableWidget(new AstralCustomButton(
                                lx + labelW + 2, py, 14, 14,
                                Component.literal("^"), AstralTheme.ACCENT_SLATE,
                                b -> {
                                    if (gIdx > 0) {
                                        List<UUID> list = new ArrayList<>(assignedGates);
                                        list.add(gIdx - 1, list.remove(gIdx));
                                        PacketDistributor.sendToServer(new C2SWorkAreaCommandPacket(
                                                C2SWorkAreaCommandPacket.Action.SET_EARTHLING_MINE_GATES, selectedEarthlingId, null, list));
                                    }
                                }));
                        addRenderableWidget(new AstralCustomButton(
                                lx + labelW + 17, py, 14, 14,
                                Component.literal("v"), AstralTheme.ACCENT_SLATE,
                                b -> {
                                    if (gIdx + 1 < assignedGates.size()) {
                                        List<UUID> list = new ArrayList<>(assignedGates);
                                        list.add(gIdx + 1, list.remove(gIdx));
                                        PacketDistributor.sendToServer(new C2SWorkAreaCommandPacket(
                                                C2SWorkAreaCommandPacket.Action.SET_EARTHLING_MINE_GATES, selectedEarthlingId, null, list));
                                    }
                                }));
                    }
                    py += 16;
                }

                int maxQueueRows = Math.max(0, (maxBottom - py) / 16);
                boolean canReorderWork = assigned.size() > 1;
                for (int i = 0; i < Math.min(maxQueueRows, assigned.size()); i++) {
                    final int idx = i;
                    UUID aid = assigned.get(i);
                    WorkArea wa = settlement.getWorkArea(aid);
                    String label = (i + 1) + ". " + (wa != null ? wa.getName() : "Area");
                    int roleCol = wa != null ? wa.getType().getMapColor() : AstralTheme.ACCENT_CYAN;
                    int labelW = canReorderWork ? (leftColW - 32) : leftColW;

                    addRenderableWidget(new AstralCustomButton(
                            lx, py, labelW, 14,
                            Component.literal(this.font.plainSubstrByWidth(label, labelW - 6)), roleCol,
                            b -> { if (wa != null) selectWorkArea(wa); })
                            .withSelected(selectedGateId == null && wa != null && wa.getId().equals(selectedAreaId)));

                    if (canReorderWork) {
                        addRenderableWidget(new AstralCustomButton(
                                lx + labelW + 2, py, 14, 14,
                                Component.literal("^"), AstralTheme.ACCENT_SLATE,
                                b -> {
                                    if (idx > 0) {
                                        List<UUID> list = new ArrayList<>(assigned);
                                        list.add(idx - 1, list.remove(idx));
                                        PacketDistributor.sendToServer(new C2SWorkAreaCommandPacket(
                                                C2SWorkAreaCommandPacket.Action.SET_EARTHLING_AREAS, selectedEarthlingId, null, list));
                                    }
                                }));
                        addRenderableWidget(new AstralCustomButton(
                                lx + labelW + 17, py, 14, 14,
                                Component.literal("v"), AstralTheme.ACCENT_SLATE,
                                b -> {
                                    if (idx + 1 < assigned.size()) {
                                        List<UUID> list = new ArrayList<>(assigned);
                                        list.add(idx + 1, list.remove(idx));
                                        PacketDistributor.sendToServer(new C2SWorkAreaCommandPacket(
                                                C2SWorkAreaCommandPacket.Action.SET_EARTHLING_AREAS, selectedEarthlingId, null, list));
                                    }
                                }));
                    }
                    py += 16;
                }
            }
        }

        // ---- Center Panel: Map Top Controls ----
        int barY = rootY + 23;
        int surfW = 36;
        int btnStepW = Math.max(18, (mapDrawSize - surfW - 10) / 5);
        addRenderableWidget(new AstralCustomButton(
                mapX, barY, surfW, 15,
                Component.literal(surfaceMode ? "Surf" : "Y:" + mapSliceY),
                surfaceMode ? AstralTheme.ACCENT_EMERALD : AstralTheme.ACCENT_CYAN,
                b -> { surfaceMode = !surfaceMode; requestMapRefresh(); rebuildWidgets(); })
                .withSelected(surfaceMode));

        addRenderableWidget(new AstralCustomButton(
                mapX + surfW + 2, barY, btnStepW, 15,
                Component.literal("Y-"), AstralTheme.ACCENT_CYAN,
                b -> { surfaceMode = false; mapSliceY -= 2; requestMapRefresh(); rebuildWidgets(); }));

        addRenderableWidget(new AstralCustomButton(
                mapX + surfW + 4 + btnStepW, barY, btnStepW, 15,
                Component.literal("Y+"), AstralTheme.ACCENT_CYAN,
                b -> { surfaceMode = false; mapSliceY += 2; requestMapRefresh(); rebuildWidgets(); }));

        addRenderableWidget(new AstralCustomButton(
                mapX + surfW + 6 + btnStepW * 2, barY, btnStepW, 15,
                Component.literal("Z-"), AstralTheme.ACCENT_ICE,
                b -> { mapStep = Math.min(4, mapStep + 1); requestMapRefresh(); }));

        addRenderableWidget(new AstralCustomButton(
                mapX + surfW + 8 + btnStepW * 3, barY, btnStepW, 15,
                Component.literal("Z+"), AstralTheme.ACCENT_ICE,
                b -> { mapStep = Math.max(1, mapStep - 1); requestMapRefresh(); }));

        addRenderableWidget(new AstralCustomButton(
                mapX + surfW + 10 + btnStepW * 4, barY, Math.max(19, mapDrawSize - (surfW + 10 + btnStepW * 4)), 15,
                Component.literal("⌂"), AstralTheme.ACCENT_AMETHYST,
                b -> {
                    if (settlement.hasPlacedTotem()) {
                        mapCenterX = settlement.getTotemPos().getX();
                        mapSliceY = settlement.getTotemPos().getY();
                        mapCenterZ = settlement.getTotemPos().getZ();
                        requestMapRefresh();
                    }
                })
                .withTooltip("Center map on Hearthling Totem"));

        // ---- Right Panel: Tool Blocks & Areas Filter Tabs + Action Buttons ----
        int rx = rootX + rootW - rightColW - 7;
        int tabGap = 2;
        int tabW = (rightColW - tabGap * 2) / 3;
        DirectoryFilter[] filters = DirectoryFilter.values();
        for (int i = 0; i < filters.length; i++) {
            final DirectoryFilter f = filters[i];
            String lbl = switch (f) {
                case ALL -> "All";
                case STATIONS -> "Jobs";
                case MINES -> "Mines";
            };
            boolean sel = dirFilter == f;
            addRenderableWidget(new AstralCustomButton(
                    rx + i * (tabW + tabGap), rootY + 34, i == 2 ? (rightColW - (tabW + tabGap) * 2) : tabW, 13,
                    Component.literal(lbl), sel ? AstralTheme.ACCENT_AMETHYST : AstralTheme.ACCENT_SLATE,
                    b -> { dirFilter = f; dirScroll = 0; rebuildWidgets(); }
            ).withSelected(sel));
        }

        dirListX = rx;
        dirListY = rootY + 50;
        dirListW = rightColW - 5;
        dirListH = Math.max(66, rootH - 146);

        DirectoryEntry inspected = resolveSelectedEntry();
        int btnY = rootY + rootH - 38;
        int halfR = (rightColW - 4) / 2;
        addRenderableWidget(new AstralCustomButton(
                rx, btnY, halfR, 15,
                Component.literal("Center"), AstralTheme.ACCENT_CYAN,
                b -> {
                    if (inspected != null) {
                        BlockPos bp = inspected.blockPos();
                        mapCenterX = bp.getX();
                        mapSliceY = bp.getY();
                        mapCenterZ = bp.getZ();
                        requestMapRefresh();
                    }
                })
                .withTooltip("Center map on selected Tool Block"));

        addRenderableWidget(new AstralCustomButton(
                rx + halfR + 4, btnY, rightColW - halfR - 4, 15,
                Component.literal("Ping"), AstralTheme.ACCENT_AMBER,
                b -> {
                    if (inspected != null) {
                        BlockPos bp = inspected.blockPos();
                        int pingId = -Math.abs(bp.hashCode()) - 10;
                        EarthlingPingManager.onPingReceived(pingId, inspected.name(),
                                bp.getX() + 0.5, bp.getY() + 1.0, bp.getZ() + 0.5, 240);
                        feedback = "Pinged " + inspected.name() + " at " + bp.getX() + "," + bp.getY() + "," + bp.getZ();
                    }
                })
                .withTooltip("Highlight selected Tool Block location in the 3D world & HUD"));
    }

    private void selectWorkArea(WorkArea area) {
        if (area == null) return;
        selectedGateId = null;
        selectedAreaId = area.getId();
        BlockPos focus = area.hasStationPos() ? area.getStationPos() : area.getCenter();
        mapCenterX = focus.getX();
        mapCenterZ = focus.getZ();
        if (!surfaceMode) mapSliceY = focus.getY();
        feedback = "Selected: " + area.getName() + " [" + area.getType().getDefaultLabel() + "]";
        requestMapRefresh();
        rebuildWidgets();
    }

    private void selectGate(MineShaftGateRecord gate) {
        if (gate == null) return;
        selectedAreaId = null;
        selectedGateId = gate.getId();
        mapCenterX = gate.getGatePos().getX();
        mapCenterZ = gate.getGatePos().getZ();
        if (!surfaceMode) mapSliceY = gate.getGatePos().getY();
        feedback = "Selected Gate: " + gate.getName() + " (Target Y:" + gate.getTargetY() + ")";
        requestMapRefresh();
        rebuildWidgets();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && mouseX >= dirListX && mouseX <= dirListX + dirListW
                && mouseY >= dirListY && mouseY <= dirListY + dirListH) {
            List<DirectoryEntry> entries = buildDirectoryEntries();
            int idx = (int) ((mouseY - dirListY + dirScroll) / 22);
            if (idx >= 0 && idx < entries.size()) {
                DirectoryEntry chosen = entries.get(idx);
                if (chosen instanceof StationEntry se) selectWorkArea(se.area());
                else if (chosen instanceof GateEntry ge) selectGate(ge.gate());
                return true;
            }
        }
        if (isInsideMap(mouseX, mouseY)) {
            if (button == 1 || button == 2) {
                panning = true;
                panStartMouseX = mouseX;
                panStartMouseY = mouseY;
                panStartCenterX = mapCenterX;
                panStartCenterZ = mapCenterZ;
                return true;
            }
            if (button == 0) {
                for (MineShaftGateRecord gate : settlement.getMineShaftGates()) {
                    if (!dimension.equals(gate.getDimension())) continue;
                    int gx = worldToScreenX(gate.getGatePos().getX());
                    int gz = worldToScreenZ(gate.getGatePos().getZ());
                    if (Math.abs(mouseX - gx) <= 5 && Math.abs(mouseY - gz) <= 5) {
                        selectGate(gate);
                        return true;
                    }
                }
                for (WorkArea area : settlement.getWorkAreas()) {
                    if (!dimension.equals(area.getDimension()) || !area.hasStationPos()) continue;
                    int sx = worldToScreenX(area.getStationPos().getX());
                    int sz = worldToScreenZ(area.getStationPos().getZ());
                    if (Math.abs(mouseX - sx) <= 5 && Math.abs(mouseY - sz) <= 5) {
                        selectWorkArea(area);
                        return true;
                    }
                }
                WorkArea hit = findAreaAt(screenToWorldX(mouseX), screenToWorldZ(mouseY));
                if (hit != null) {
                    selectWorkArea(hit);
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (panning) {
            double cellScale = mapDrawSize / (double) MapSliceSampler.GRID_SIZE;
            int dxCells = (int) Math.round((mouseX - panStartMouseX) / cellScale);
            int dzCells = (int) Math.round((mouseY - panStartMouseY) / cellScale);
            mapCenterX = panStartCenterX - dxCells * mapStep;
            mapCenterZ = panStartCenterZ - dzCells * mapStep;
            long now = System.currentTimeMillis();
            if (now - lastPanRefreshMs >= 90L) {
                lastPanRefreshMs = now;
                requestMapRefresh();
            }
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (panning) {
            panning = false;
            requestMapRefresh();
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (mouseX >= dirListX && mouseX <= dirListX + dirListW + 6
                && mouseY >= dirListY && mouseY <= dirListY + dirListH) {
            int max = Math.max(0, buildDirectoryEntries().size() * 22 - dirListH);
            dirScroll = Math.max(0, Math.min(max, dirScroll - scrollY * 22));
            return true;
        }
        if (isInsideMap(mouseX, mouseY)) {
            if (hasShiftDown()) {
                surfaceMode = false;
                mapSliceY += scrollY > 0 ? 2 : -2;
                requestMapRefresh();
                rebuildWidgets();
            } else {
                int next = scrollY > 0 ? Math.max(1, mapStep - 1) : Math.min(4, mapStep + 1);
                if (next != mapStep) {
                    mapStep = next;
                    requestMapRefresh();
                }
            }
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    private WorkArea findAreaAt(int wx, int wz) {
        for (WorkArea area : settlement.getWorkAreas()) {
            if (!dimension.equals(area.getDimension())) continue;
            if (wx >= area.getMinPos().getX() && wx <= area.getMaxPos().getX()
                    && wz >= area.getMinPos().getZ() && wz <= area.getMaxPos().getZ()) {
                return area;
            }
        }
        return null;
    }

    private boolean isInsideMap(double mx, double my) {
        return mx >= mapX && mx < mapX + mapDrawSize && my >= mapY && my < mapY + mapDrawSize;
    }

    private int screenToWorldX(double sx) {
        double cellScale = mapDrawSize / (double) MapSliceSampler.GRID_SIZE;
        int gx = (int) Math.floor((sx - mapX) / cellScale);
        return mapCenterX + (gx - MapSliceSampler.GRID_SIZE / 2) * mapStep;
    }

    private int screenToWorldZ(double sy) {
        double cellScale = mapDrawSize / (double) MapSliceSampler.GRID_SIZE;
        int gz = (int) Math.floor((sy - mapY) / cellScale);
        return mapCenterZ + (gz - MapSliceSampler.GRID_SIZE / 2) * mapStep;
    }

    private int worldToScreenX(int wx) {
        double cellScale = mapDrawSize / (double) MapSliceSampler.GRID_SIZE;
        double gx = (wx - mapCenterX) / (double) mapStep + MapSliceSampler.GRID_SIZE / 2.0;
        return mapX + (int) Math.round(gx * cellScale);
    }

    private int worldToScreenZ(int wz) {
        double cellScale = mapDrawSize / (double) MapSliceSampler.GRID_SIZE;
        double gz = (wz - mapCenterZ) / (double) mapStep + MapSliceSampler.GRID_SIZE / 2.0;
        return mapY + (int) Math.round(gz * cellScale);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // Explicit backdrop in render() without blur
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, this.width, this.height, AstralTheme.BACKDROP_DIM);

        AstralDraw.drawPanel(g, rootX, rootY, rootW, rootH, AstralTheme.ACCENT_AMETHYST);
        AstralDraw.drawHeaderStrip(g, rootX, rootY, rootW, 19, AstralTheme.ACCENT_AMETHYST);

        g.renderItem(new ItemStack(ModItems.RUNE_STONE.get()), rootX + 6, rootY + 2);
        g.drawString(this.font, "Rune Stone Command", rootX + 25, rootY + 6, AstralTheme.TEXT_PRIMARY, false);
        String dimShort = dimension.contains(":") ? dimension.substring(dimension.indexOf(':') + 1) : dimension;
        AstralDraw.drawBadge(g, this.font, rootX + 25 + this.font.width("Rune Stone Command") + 8, rootY + 4, dimShort, AstralTheme.ACCENT_CYAN);

        int div1X = rootX + 7 + leftColW + 3;
        int div2X = rootX + rootW - rightColW - 11;
        g.fill(div1X, rootY + 21, div1X + 1, rootY + rootH - 18, AstralTheme.DIVIDER);
        g.fill(div2X, rootY + 21, div2X + 1, rootY + rootH - 18, AstralTheme.DIVIDER);

        // ---- Left Panel Labels ----
        int lx = rootX + 7;
        g.drawString(this.font, "Earthlings", lx, rootY + 23, AstralTheme.TEXT_SECONDARY, false);
        int pageSize = rootH >= 278 ? 6 : 4;
        int statBaseY = rootY + 35 + pageSize * 16;
        if (selectedEarthlingId != null) {
            EarthlingRecord sel = settlement.getEarthling(selectedEarthlingId);
            if (sel != null) {
                int half = (leftColW - 4) / 2;
                AstralDraw.drawProgressBar(g, this.font, lx, statBaseY, half, 10,
                        (float) (sel.getLastHp() / Math.max(1.0, sel.getMaxHealth())),
                        AstralTheme.ACCENT_EMERALD, Math.round(sel.getLastHp()) + "HP");
                int mood = Math.round(sel.getLastMood());
                AstralDraw.drawProgressBar(g, this.font, lx + half + 4, statBaseY, leftColW - half - 4, 10,
                        Math.min(1.0f, mood / 100.0f), mood >= 70 ? AstralTheme.ACCENT_CYAN : AstralTheme.ACCENT_AMBER, mood + "%");
                g.drawString(this.font, "Priority Queue", lx, statBaseY + 30, AstralTheme.ACCENT_AMBER, false);
            }
        }

        // ---- Center Fog-of-War Map ----
        AstralDraw.drawWell(g, mapX - 1, mapY - 1, mapDrawSize + 2, mapDrawSize + 2, AstralTheme.BORDER_PRIMARY);
        for (int gz = 0; gz < MapSliceSampler.GRID_SIZE; gz++) {
            int py1 = mapY + (gz * mapDrawSize) / MapSliceSampler.GRID_SIZE;
            int py2 = mapY + ((gz + 1) * mapDrawSize) / MapSliceSampler.GRID_SIZE;
            for (int gx = 0; gx < MapSliceSampler.GRID_SIZE; gx++) {
                int argb = mapPixels[gz * MapSliceSampler.GRID_SIZE + gx];
                int px1 = mapX + (gx * mapDrawSize) / MapSliceSampler.GRID_SIZE;
                int px2 = mapX + ((gx + 1) * mapDrawSize) / MapSliceSampler.GRID_SIZE;
                g.fill(px1, py1, px2, py2, argb);
            }
        }

        // Draw 3D Work Areas + Tool Block station pins
        for (WorkArea area : settlement.getWorkAreas()) {
            if (!dimension.equals(area.getDimension())) continue;
            int c = area.getType().getMapColor();
            boolean isSel = selectedGateId == null && area.getId().equals(selectedAreaId);
            if (area.isAreaConfigured()) {
                int sx1 = Math.max(mapX, worldToScreenX(area.getMinPos().getX()));
                int sz1 = Math.max(mapY, worldToScreenZ(area.getMinPos().getZ()));
                int sx2 = Math.min(mapX + mapDrawSize, worldToScreenX(area.getMaxPos().getX() + 1));
                int sz2 = Math.min(mapY + mapDrawSize, worldToScreenZ(area.getMaxPos().getZ() + 1));
                if (sx2 > sx1 && sz2 > sz1) {
                    g.fill(sx1, sz1, sx2, sz2, (c & 0x00FFFFFF) | (isSel ? 0x55000000 : 0x38000000));
                    g.renderOutline(sx1, sz1, sx2 - sx1, sz2 - sz1, isSel ? 0xFFFFFFFF : c);
                }
            }
            if (area.hasStationPos()) {
                int bx = worldToScreenX(area.getStationPos().getX());
                int bz = worldToScreenZ(area.getStationPos().getZ());
                if (isInsideMap(bx, bz)) {
                    g.fill(bx - 2, bz - 2, bx + 3, bz + 3, c);
                    g.renderOutline(bx - 3, bz - 3, 7, 7, isSel ? 0xFFFFFFFF : 0xFF0D111A);
                }
            }
        }

        // Draw Totem, Mine Gates, Bright Torches, Earthlings
        if (settlement.hasPlacedTotem() && dimension.equals(settlement.getTotemDimension())) {
            int tx = worldToScreenX(settlement.getTotemPos().getX());
            int tz = worldToScreenZ(settlement.getTotemPos().getZ());
            if (isInsideMap(tx, tz)) {
                g.fill(tx - 3, tz - 3, tx + 4, tz + 4, AstralTheme.ACCENT_AMETHYST);
                g.renderOutline(tx - 3, tz - 3, 7, 7, AstralTheme.ACCENT_AMBER);
            }
        }
        for (MineShaftGateRecord gate : settlement.getMineShaftGates()) {
            if (!dimension.equals(gate.getDimension())) continue;
            int gx = worldToScreenX(gate.getGatePos().getX());
            int gz = worldToScreenZ(gate.getGatePos().getZ());
            if (isInsideMap(gx, gz)) {
                boolean isSel = gate.getId().equals(selectedGateId);
                g.fill(gx - 3, gz - 3, gx + 4, gz + 4, AstralTheme.ACCENT_CYAN);
                g.renderOutline(gx - 3, gz - 3, 7, 7, isSel ? 0xFFFFFFFF : AstralTheme.ACCENT_AMETHYST);
            }
        }
        for (BrightTorchRecord torch : settlement.getBrightTorches()) {
            if (!dimension.equals(torch.getDimension())) continue;
            int bx = worldToScreenX(torch.getPos().getX());
            int bz = worldToScreenZ(torch.getPos().getZ());
            if (isInsideMap(bx, bz)) {
                g.fill(bx - 1, bz - 1, bx + 2, bz + 2, torch.isDestroyed() ? 0xFF9E2A2B : 0xFFFFB703);
            }
        }
        long pulse = (System.currentTimeMillis() / 250L) % 2L;
        for (EarthlingRecord rec : settlement.getEarthlings()) {
            if (rec.getStatus() != EarthlingRecord.Status.ACTIVE || !dimension.equals(rec.getLastDimension())) continue;
            int ex = worldToScreenX(rec.getLastPos().getX());
            int ez = worldToScreenZ(rec.getLastPos().getZ());
            if (isInsideMap(ex, ez)) {
                int pinColor = rec.isLastGuardAlert()
                        ? (pulse == 0 ? 0xFFFF2A2A : 0xFFFF9999)
                        : (rec.isLastScared() ? AstralTheme.ACCENT_ICE : AstralTheme.ACCENT_EMERALD);
                g.fill(ex - 2, ez - 2, ex + 3, ez + 3, pinColor);
                if (rec.getEarthlingId().equals(selectedEarthlingId)) {
                    g.renderOutline(ex - 3, ez - 3, 7, 7, 0xFFFFFFFF);
                }
            }
        }

        // Map footer + legend
        int footY = mapY + mapDrawSize + 3;
        if (isInsideMap(mouseX, mouseY)) {
            String cursorTxt = "Cursor: " + screenToWorldX(mouseX) + ", " + screenToWorldZ(mouseY) + " (" + mapStep + "x)";
            g.drawString(this.font, this.font.plainSubstrByWidth(cursorTxt, mapDrawSize), mapX, footY, AstralTheme.ACCENT_ICE, false);
        } else {
            g.drawString(this.font, this.font.plainSubstrByWidth("L-Click:Select · R-Drag:Pan · Scroll:Zoom", mapDrawSize),
                    mapX, footY, AstralTheme.TEXT_MUTED, false);
        }
        int legY = footY + 10;
        int legStep = Math.max(28, mapDrawSize / 5);
        drawLegendDot(g, mapX, legY, AstralTheme.ACCENT_AMETHYST, "Totm");
        drawLegendDot(g, mapX + legStep, legY, AstralTheme.ACCENT_EMERALD, "Blk");
        drawLegendDot(g, mapX + legStep * 2, legY, AstralTheme.ACCENT_CYAN, "Gate");
        drawLegendDot(g, mapX + legStep * 3, legY, 0xFFFFB703, "Trch");
        drawLegendDot(g, mapX + legStep * 4, legY, AstralTheme.ACCENT_ROSE, "Alrt");

        // ---- Right Panel: Tool Blocks & Areas Directory + Read-Only Inspector ----
        int rx = rootX + rootW - rightColW - 7;
        List<DirectoryEntry> entries = buildDirectoryEntries();
        g.drawString(this.font, "Tool Blocks (" + entries.size() + ")", rx, rootY + 23, AstralTheme.TEXT_PRIMARY, false);

        AstralDraw.drawWell(g, dirListX, dirListY, dirListW, dirListH, AstralTheme.BORDER_SUBTLE);
        if (entries.isEmpty()) {
            g.drawCenteredString(this.font, "No Tool Blocks placed",
                    dirListX + dirListW / 2, dirListY + dirListH / 2 - 4, AstralTheme.TEXT_MUTED);
        } else {
            g.enableScissor(dirListX + 1, dirListY + 1, dirListX + dirListW - 1, dirListY + dirListH - 1);
            for (int i = 0; i < entries.size(); i++) {
                int ey = (int) (dirListY + 1 + i * 22 - dirScroll);
                if (ey + 22 < dirListY || ey > dirListY + dirListH) continue;
                DirectoryEntry entry = entries.get(i);
                boolean isSel = (entry instanceof GateEntry && entry.id().equals(selectedGateId))
                        || (entry instanceof StationEntry && selectedGateId == null && entry.id().equals(selectedAreaId));
                boolean hov = mouseX >= dirListX && mouseX <= dirListX + dirListW && mouseY >= ey && mouseY < ey + 20;
                AstralDraw.drawCard(g, dirListX + 1, ey, dirListW - 2, 20, isSel, hov, entry.accentColor());

                g.fill(dirListX + 5, ey + 7, dirListX + 10, ey + 12, entry.accentColor());
                String badge = entry.statusBadge();
                int badgeW = this.font.width(badge) + 4;
                g.drawString(this.font, this.font.plainSubstrByWidth(entry.name(), Math.max(24, dirListW - 18 - badgeW)),
                        dirListX + 14, ey + 3, isSel ? AstralTheme.TEXT_PRIMARY : AstralTheme.TEXT_SECONDARY, false);
                g.drawString(this.font, badge, dirListX + dirListW - badgeW - 3, ey + 3, entry.statusColor(), false);
                BlockPos bp = entry.blockPos();
                String sub = entry.typeLabel() + " · " + bp.getX() + "," + bp.getY() + "," + bp.getZ();
                g.drawString(this.font, this.font.plainSubstrByWidth(sub, dirListW - 18),
                        dirListX + 14, ey + 11, AstralTheme.TEXT_MUTED, false);
            }
            g.disableScissor();
            AstralDraw.drawScrollbar(g, dirListX + dirListW + 1, dirListY, dirListH, entries.size() * 22, dirListH, dirScroll);
        }

        // Read-Only Details Card below directory list
        int cardY = dirListY + dirListH + 4;
        int cardH = Math.max(46, (rootY + rootH - 42) - cardY);
        DirectoryEntry selEntry = resolveSelectedEntry();
        AstralDraw.drawWell(g, rx, cardY, rightColW, cardH,
                selEntry != null ? selEntry.accentColor() : AstralTheme.BORDER_SUBTLE);
        if (selEntry != null) {
            BlockPos bp = selEntry.blockPos();
            g.drawString(this.font, this.font.plainSubstrByWidth(selEntry.name(), rightColW - 8),
                    rx + 4, cardY + 4, selEntry.accentColor(), false);
            g.drawString(this.font, this.font.plainSubstrByWidth("Block: " + bp.getX() + ", " + bp.getY() + ", " + bp.getZ(), rightColW - 8),
                    rx + 4, cardY + 14, AstralTheme.TEXT_SECONDARY, false);
            String line2;
            String line3;
            if (selEntry instanceof StationEntry se) {
                WorkArea wa = se.area();
                if (wa.getType() == WorkAreaType.BUILDING) {
                    if (wa.isBlueprintConfigured()) {
                        int w = wa.getMaxPos().getX() - wa.getMinPos().getX() + 1;
                        int h = wa.getMaxPos().getY() - wa.getMinPos().getY() + 1;
                        int d = wa.getMaxPos().getZ() - wa.getMinPos().getZ() + 1;
                        TaskSettings.BuildingPreset preset = TaskSettings.BuildingPreset.byIndex(wa.getBuildingPresetIndex());
                        line2 = "BP: " + preset.name() + " " + w + "x" + h + "x" + d + (wa.isBlueprintCompleted() ? " [DONE]" : "");
                    } else {
                        line2 = "Blueprint: Not placed yet";
                    }
                } else if (wa.isAreaConfigured()) {
                    int w = wa.getMaxPos().getX() - wa.getMinPos().getX() + 1;
                    int h = wa.getMaxPos().getY() - wa.getMinPos().getY() + 1;
                    int d = wa.getMaxPos().getZ() - wa.getMinPos().getZ() + 1;
                    line2 = "Area: " + w + "x" + h + "x" + d + " (Y:" + wa.getMinPos().getY() + ".." + wa.getMaxPos().getY() + ")";
                } else {
                    line2 = "Area: Not set yet (Set 3D at block)";
                }
                line3 = "Workers: " + countAssignedWorkers(wa.getId(), false);
            } else {
                MineShaftGateRecord gRec = ((GateEntry) selEntry).gate();
                line2 = "Goal Y:" + gRec.getTargetY() + " · R:" + gRec.getHorizontalRadius() + " · W:" + gRec.getStairWidth();
                line3 = "Miners: " + countAssignedWorkers(gRec.getId(), true);
            }
            g.drawString(this.font, this.font.plainSubstrByWidth(line2, rightColW - 8),
                    rx + 4, cardY + 24, AstralTheme.ACCENT_ICE, false);
            g.drawString(this.font, this.font.plainSubstrByWidth(line3, rightColW - 8),
                    rx + 4, cardY + 34, AstralTheme.TEXT_MUTED, false);
        } else {
            g.drawString(this.font, "Place a Tool Block in world", rx + 4, cardY + 12, AstralTheme.TEXT_MUTED, false);
        }
        g.drawString(this.font, this.font.plainSubstrByWidth("Edit at Tool Block", rightColW),
                rx, rootY + rootH - 21, AstralTheme.TEXT_MUTED, false);

        if (!feedback.isEmpty()) {
            g.drawString(this.font, this.font.plainSubstrByWidth(feedback, rootW - 18),
                    rootX + 7, rootY + rootH - 12, AstralTheme.ACCENT_AMBER, false);
        }

        super.render(g, mouseX, mouseY, partialTick);
        renderMapHoverTooltip(g, mouseX, mouseY);
    }

    private String countAssignedWorkers(UUID targetId, boolean isGate) {
        List<String> names = new ArrayList<>();
        for (EarthlingRecord rec : settlement.getEarthlings()) {
            boolean match = isGate
                    ? rec.getAssignedMineGateIds().contains(targetId)
                    : rec.getAssignedWorkAreaIds().contains(targetId);
            if (match) names.add(rec.getName());
        }
        return names.isEmpty() ? "None" : String.join(", ", names);
    }

    private void drawLegendDot(GuiGraphics g, int x, int y, int col, String label) {
        g.fill(x, y + 2, x + 5, y + 7, col);
        g.drawString(this.font, label, x + 7, y, AstralTheme.TEXT_MUTED, false);
    }

    private void renderMapHoverTooltip(GuiGraphics g, int mouseX, int mouseY) {
        if (!isInsideMap(mouseX, mouseY) || panning) return;
        List<Component> lines = new ArrayList<>();

        for (EarthlingRecord rec : settlement.getEarthlings()) {
            if (rec.getStatus() != EarthlingRecord.Status.ACTIVE || !dimension.equals(rec.getLastDimension())) continue;
            int ex = worldToScreenX(rec.getLastPos().getX());
            int ez = worldToScreenZ(rec.getLastPos().getZ());
            if (Math.abs(mouseX - ex) <= 4 && Math.abs(mouseY - ez) <= 4) {
                lines.add(Component.literal(rec.getName() + " (Earthling)"));
                lines.add(Component.literal("HP " + Math.round(rec.getLastHp()) + "/" + (int) rec.getMaxHealth()
                        + " · Mood " + Math.round(rec.getLastMood()) + "%"));
                g.renderComponentTooltip(this.font, lines, mouseX, mouseY);
                return;
            }
        }
        if (settlement.hasPlacedTotem() && dimension.equals(settlement.getTotemDimension())) {
            int tx = worldToScreenX(settlement.getTotemPos().getX());
            int tz = worldToScreenZ(settlement.getTotemPos().getZ());
            if (Math.abs(mouseX - tx) <= 5 && Math.abs(mouseY - tz) <= 5) {
                BlockPos tp = settlement.getTotemPos();
                lines.add(Component.literal("Hearthling Totem"));
                lines.add(Component.literal("Pos: " + tp.getX() + ", " + tp.getY() + ", " + tp.getZ()));
                g.renderComponentTooltip(this.font, lines, mouseX, mouseY);
                return;
            }
        }
        for (MineShaftGateRecord gate : settlement.getMineShaftGates()) {
            if (!dimension.equals(gate.getDimension())) continue;
            int gx = worldToScreenX(gate.getGatePos().getX());
            int gz = worldToScreenZ(gate.getGatePos().getZ());
            if (Math.abs(mouseX - gx) <= 5 && Math.abs(mouseY - gz) <= 5) {
                lines.add(Component.literal(gate.getName() + " [Mine Gate]"));
                lines.add(Component.literal("Goal Y: " + gate.getTargetY() + " · Click to inspect"));
                g.renderComponentTooltip(this.font, lines, mouseX, mouseY);
                return;
            }
        }
        for (WorkArea area : settlement.getWorkAreas()) {
            if (!dimension.equals(area.getDimension()) || !area.hasStationPos()) continue;
            int bx = worldToScreenX(area.getStationPos().getX());
            int bz = worldToScreenZ(area.getStationPos().getZ());
            if (Math.abs(mouseX - bx) <= 5 && Math.abs(mouseY - bz) <= 5) {
                lines.add(Component.literal(area.getName() + " [" + area.getType().getDefaultLabel() + "]"));
                lines.add(Component.literal("Tool Block: " + area.getStationPos().getX() + ", " + area.getStationPos().getY() + ", " + area.getStationPos().getZ()));
                g.renderComponentTooltip(this.font, lines, mouseX, mouseY);
                return;
            }
        }
        for (BrightTorchRecord torch : settlement.getBrightTorches()) {
            if (!dimension.equals(torch.getDimension())) continue;
            int bx = worldToScreenX(torch.getPos().getX());
            int bz = worldToScreenZ(torch.getPos().getZ());
            if (Math.abs(mouseX - bx) <= 3 && Math.abs(mouseY - bz) <= 3) {
                lines.add(Component.literal(torch.isDestroyed() ? "Bright Torch [EXTINGUISHED]" : "Bright Torch"));
                g.renderComponentTooltip(this.font, lines, mouseX, mouseY);
                return;
            }
        }
        WorkArea hovered = findAreaAt(screenToWorldX(mouseX), screenToWorldZ(mouseY));
        if (hovered != null) {
            lines.add(Component.literal(hovered.getName() + " [" + hovered.getType().getDefaultLabel() + "]"));
            lines.add(Component.literal("Click to inspect"));
            g.renderComponentTooltip(this.font, lines, mouseX, mouseY);
        }
    }

    private static String resolveRosterBadge(EarthlingRecord rec) {
        if (rec.getStatus() == EarthlingRecord.Status.FALLEN) return " [Fallen]";
        if (rec.getStatus() == EarthlingRecord.Status.STORED) return " [Stored]";
        if (rec.isLastGuardAlert()) return " [Alert]";
        if (rec.isLastScared()) return " [Scared]";
        if (rec.getGuardDutyMode() == GuardDutyMode.GUARD_AREAS) return " [Guard]";
        if (rec.getGuardDutyMode() == GuardDutyMode.ESCORT_EARTHLING) return " [Escort]";
        if (rec.getGuardDutyMode() == GuardDutyMode.FOLLOW_PLAYER) return " [Bodyguard]";
        if (rec.getSupportDutyMode() == SupportDutyMode.COVER_AREAS) return " [Mystic]";
        if (rec.getSupportDutyMode() == SupportDutyMode.ESCORT_EARTHLING) return " [M-Esc]";
        if (rec.getSupportDutyMode() == SupportDutyMode.FOLLOW_PLAYER) return " [Bless]";
        return switch (rec.getLastWorkState()) {
            case PAUSED_NO_TOOL -> " [Tool!]";
            case PAUSED_CHEST_FULL -> " [Full!]";
            case PAUSED_NO_CHEST -> " [Chest!]";
            case PAUSED_NO_BLOCKS -> " [Blocks!]";
            case PAUSED_NO_ORB -> " [Orb!]";
            case PAUSED_LOW_MOOD -> " [Mood!]";
            case PAUSED_WAIT_MINE_Y -> " [Mine Y?]";
            case PAUSED_PROTECTED_ZONE -> " [Protected!]";
            case WORKING -> " [Work]";
            case RESTING -> " [Rest]";
            default -> "";
        };
    }

    private static int resolveRosterColor(EarthlingRecord rec, boolean isSel) {
        if (rec.getStatus() == EarthlingRecord.Status.FALLEN || rec.isLastGuardAlert()) {
            return AstralTheme.ACCENT_ROSE;
        }
        if (rec.getLastWorkState().isPausedError() || rec.isLastScared()) {
            return AstralTheme.ACCENT_AMBER;
        }
        if (rec.getStatus() == EarthlingRecord.Status.STORED) {
            return AstralTheme.ACCENT_ICE;
        }
        return isSel ? AstralTheme.ACCENT_EMERALD : AstralTheme.ACCENT_CYAN;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}

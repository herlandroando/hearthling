package com.greenmine.hearthling.client.gui;

import com.greenmine.hearthling.block.WorkStationBlock;
import com.greenmine.hearthling.client.ClientAreaSelectionManager;
import com.greenmine.hearthling.client.ClientBlueprintPlacementManager;
import com.greenmine.hearthling.client.gui.ui.AstralCustomButton;
import com.greenmine.hearthling.client.gui.ui.AstralDraw;
import com.greenmine.hearthling.client.gui.ui.AstralEditBox;
import com.greenmine.hearthling.client.gui.ui.AstralTheme;
import com.greenmine.hearthling.earthling.task.TaskSettings;
import com.greenmine.hearthling.earthling.task.ToolSaverMode;
import com.greenmine.hearthling.network.C2SWorkStationActionPacket;
import com.greenmine.hearthling.settlement.BarnLivestockRules;
import com.greenmine.hearthling.settlement.BarnLivestockRules.BarnMobRule;
import com.greenmine.hearthling.settlement.BarnLivestockRules.BarnPenStats;
import com.greenmine.hearthling.settlement.BarnLivestockRules.BarnSpeciesSummary;
import com.greenmine.hearthling.settlement.BlacksmithMaterialFilter;
import com.greenmine.hearthling.settlement.CookItemFilter;
import com.greenmine.hearthling.settlement.EarthlingRecord;
import com.greenmine.hearthling.settlement.FarmCropFilter;
import com.greenmine.hearthling.settlement.FishingLootFilter;
import com.greenmine.hearthling.settlement.GuardDutyMode;
import com.greenmine.hearthling.settlement.MysticSpellFocus;
import com.greenmine.hearthling.settlement.PlayerSettlement;
import com.greenmine.hearthling.settlement.StationCopperBoostLogic;
import com.greenmine.hearthling.settlement.SupportDutyMode;
import com.greenmine.hearthling.settlement.TemperingCatalyst;
import com.greenmine.hearthling.settlement.WorkArea;
import com.greenmine.hearthling.settlement.WorkAreaType;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Single source of truth Dark-Astral configuration screen for all 10 Job Tool Blocks.
 * Hosts 3D Area setup, block naming, Earthling assignment, Chest/Group links,
 * Tool Saver / No-Chest / Harvest Filters, and all job-specific pickers & settings.
 */
public final class WorkStationScreen extends Screen implements StationOverlayPickers.Host {
    private final BlockPos stationPos;
    private final UUID areaId;
    private PlayerSettlement settlement;
    private CompoundTag stationSummary;
    private String feedbackMessage;

    private AstralEditBox nameBox;
    private int panelX, panelY, panelW, panelH;
    private int rosterPage = 0;

    private final StationOverlayPickers overlayPickers = new StationOverlayPickers(this);

    // Draft settings synced from WorkArea
    private String draftName = "";
    private boolean draftAutoSmartSort = true;
    private boolean draftCompostSeeds = true;
    private int draftMaxSeeds = 64;
    private boolean draftCompostCrops = false;
    private int draftMaxCrops = 256;
    private boolean draftSmartHydration = true;
    private boolean draftSmartHarvestCap = false;
    private boolean draftAutoRepair = true;
    private boolean draftAutoCraftQuotas = true;
    private boolean draftTempering = false;
    private TemperingCatalyst draftCatalyst = TemperingCatalyst.AUTO;
    private int draftLivestockCap = 8;
    private boolean draftHarvestMobs = true;
    private boolean draftAutoCull = false;
    private boolean draftAutoHeal = true;
    private boolean draftHarvestBeehives = true;
    private boolean draftBarnCapture = false;
    private Map<String, BarnMobRule> draftBarnMobRules = new LinkedHashMap<>();
    private BarnPenStats draftBarnPenStats = BarnPenStats.EMPTY;
    private boolean draftForestryReplant = true;
    private boolean draftCompostSaplings = false;
    private int draftMaxSaplings = 64;
    private FishingLootFilter draftFishingFilter = FishingLootFilter.ALL;
    private UUID focusedEscortWorkerId;
    private MysticSpellFocus draftMysticFocus = MysticSpellFocus.AUTO;
    private boolean draftAllowCatalysts = false;
    private int draftBuildPreset = 0;
    private int draftBuildWidth = 5;
    private int draftBuildHeight = 4;
    private int draftBuildDepth = 5;
    private boolean draftBuildRoomSolid = false;
    private String draftBuildBlockId = "";
    private ToolSaverMode draftToolSaver = ToolSaverMode.VALUABLE;
    private boolean draftDropIfNoChest = false;
    private boolean draftCopperBoost = false;
    private boolean draftHarvestFilterEnabled = false;
    private List<String> draftHarvestFilterRules = new ArrayList<>();
    private FarmCropFilter draftFarmCrop = FarmCropFilter.ANY;
    private CookItemFilter draftCookFilter = CookItemFilter.ANY;
    private CookItemFilter draftSmeltFilter = CookItemFilter.ANY;
    private BlacksmithMaterialFilter draftBlacksmithMaterials = BlacksmithMaterialFilter.DEFAULT;
    private List<BlockPos> draftLinkedChests = new ArrayList<>();
    private List<UUID> draftLinkedChestGroups = new ArrayList<>();

    public WorkStationScreen(BlockPos stationPos, UUID areaId, CompoundTag settlementNbt,
                             CompoundTag stationSummary, String feedbackMessage) {
        super(Component.literal("Job Station"));
        this.stationPos = stationPos != null ? stationPos.immutable() : BlockPos.ZERO;
        this.areaId = areaId;
        this.settlement = PlayerSettlement.fromNbt(settlementNbt);
        this.stationSummary = stationSummary != null ? stationSummary : new CompoundTag();
        this.feedbackMessage = feedbackMessage != null ? feedbackMessage : "";
        loadDraft();
    }

    public boolean isForArea(UUID id) {
        return id != null && id.equals(this.areaId);
    }

    public void refreshSnapshot(CompoundTag settlementNbt, CompoundTag summaryNbt, String feedback) {
        this.settlement = PlayerSettlement.fromNbt(settlementNbt);
        if (summaryNbt != null) this.stationSummary = summaryNbt;
        this.feedbackMessage = feedback != null ? feedback : "";
        loadDraft();
        rebuildWidgets();
    }

    private WorkArea resolveArea() {
        return settlement != null && areaId != null ? settlement.getWorkArea(areaId) : null;
    }

    private void loadDraft() {
        WorkArea a = resolveArea();
        if (a == null) return;
        draftName = a.getName();
        draftAutoSmartSort = a.isAutoSmartSortEnabled();
        draftCompostSeeds = a.isCompostExcessSeeds();
        draftMaxSeeds = a.getMaxSeedReservePerType();
        draftCompostCrops = a.isCompostExcessCrops();
        draftMaxCrops = a.getMaxCropStorageCap();
        draftSmartHydration = a.isSmartHydrationEnabled();
        draftSmartHarvestCap = a.isSmartHarvestCapEnabled();
        draftAutoRepair = a.isAutoRepairEnabled();
        draftAutoCraftQuotas = a.isAutoCraftQuotasEnabled();
        draftTempering = a.isTemperingEnabled();
        draftCatalyst = a.getTemperingCatalyst();
        draftLivestockCap = a.getLivestockMaxPerSpecies();
        draftHarvestMobs = a.isHarvestMobsEnabled();
        draftAutoCull = a.isAutoCullExcess();
        draftAutoHeal = a.isAutoHealAnimals();
        draftHarvestBeehives = a.isHarvestBeehives();
        draftBarnCapture = a.isBarnCaptureEnabled();
        draftBarnMobRules = new LinkedHashMap<>(a.getBarnMobRules());
        draftBarnPenStats = a.getType() == WorkAreaType.BARN
                ? BarnPenStats.fromSummaryTag(stationSummary)
                : BarnPenStats.EMPTY;
        draftForestryReplant = a.isForestryReplant();
        draftCompostSaplings = a.isCompostExcessSaplings();
        draftMaxSaplings = a.getMaxSaplingReserve();
        draftFishingFilter = a.getFishingLootFilter();
        draftMysticFocus = a.getMysticSpellFocus();
        draftAllowCatalysts = a.isAllowSpecialtyCatalysts();
        draftBuildPreset = a.getBuildingPresetIndex();
        draftBuildWidth = a.getBuildWidth();
        draftBuildHeight = a.getBuildHeight();
        draftBuildDepth = a.getBuildDepth();
        draftBuildRoomSolid = a.isBuildRoomSolid();
        draftBuildBlockId = a.getBuildBlockId();
        draftToolSaver = a.getToolSaverMode();
        draftDropIfNoChest = a.isDropIfNoChest();
        draftCopperBoost = a.isCopperBoostEnabled();
        draftHarvestFilterEnabled = a.isHarvestFilterEnabled();
        draftHarvestFilterRules = new ArrayList<>(a.getHarvestFilterRules());
        draftFarmCrop = a.getFarmCropFilter();
        draftCookFilter = a.getCookItemFilter();
        draftSmeltFilter = a.getSmeltItemFilter();
        draftBlacksmithMaterials = a.getBlacksmithMaterialFilter();
        draftLinkedChests = new ArrayList<>(a.getLinkedChestPositions());
        draftLinkedChestGroups = new ArrayList<>(a.getLinkedChestGroupIds());
        syncOverlayContext(a);
    }

    private void syncOverlayContext(WorkArea a) {
        overlayPickers.syncContext(
                settlement,
                a != null ? a.getDimension() : "minecraft:overworld",
                draftLinkedChests,
                draftLinkedChestGroups,
                draftHarvestFilterEnabled,
                draftHarvestFilterRules,
                draftFarmCrop,
                draftCookFilter,
                draftSmeltFilter,
                draftBlacksmithMaterials
        );
        overlayPickers.syncBarnContext(
                draftHarvestMobs,
                draftAutoCull,
                draftLivestockCap,
                draftBarnMobRules,
                draftBarnPenStats
        );
    }

    @Override
    protected void init() {
        panelW = Math.min(418, this.width - 20);
        panelH = Math.min(268, this.height - 16);
        panelX = (this.width - panelW) / 2;
        panelY = (this.height - panelH) / 2;

        overlayPickers.initLayout(this.font, this.width, this.height);

        WorkArea area = resolveArea();
        if (area == null) return;
        syncOverlayContext(area);
        WorkAreaType type = area.getType();
        int accent = type.getMapColor();

        // Top name box + Save + Set Area (3D)
        String prevName = nameBox != null ? nameBox.getValue() : draftName;
        nameBox = new AstralEditBox(this.font, panelX + 12, panelY + 28, 165, 16, Component.literal("Station Name"));
        nameBox.setMaxLength(24);
        nameBox.setValue(prevName);
        nameBox.setResponder(s -> draftName = s);
        addRenderableWidget(nameBox);

        addRenderableWidget(new AstralCustomButton(
                panelX + 182, panelY + 28, 56, 16,
                Component.literal("Save"), AstralTheme.ACCENT_EMERALD,
                b -> sendSaveSettings()
        ));

        if (type == WorkAreaType.BUILDING) {
            String bpBtnLabel = area.isBlueprintConfigured() ? "Move Blueprint (3D)" : "Place Blueprint (3D)";
            addRenderableWidget(new AstralCustomButton(
                    panelX + 244, panelY + 28, panelW - 256, 16,
                    Component.literal(bpBtnLabel),
                    area.isBlueprintConfigured() ? AstralTheme.ACCENT_CYAN : AstralTheme.ACCENT_AMBER,
                    b -> {
                        TaskSettings.BuildingPreset[] presets = TaskSettings.BuildingPreset.values();
                        TaskSettings.BuildingPreset chosen = presets[Math.floorMod(draftBuildPreset, presets.length)];
                        ClientBlueprintPlacementManager.begin(
                                area.getId(),
                                stationPos,
                                area.getName(),
                                area.getDimension(),
                                chosen,
                                draftBuildWidth,
                                draftBuildHeight,
                                draftBuildDepth,
                                draftBuildRoomSolid,
                                draftBuildBlockId,
                                area.getBlueprintOrigin(),
                                area.getBlueprintEndPos(),
                                area.getBlueprintFacing(),
                                area.isBlueprintConfigured()
                        );
                    }
            ).withTooltip("Enter Ghost Freecam to place Wall Ghost View or Building Shadow inside Bright Aura"));
        } else {
            String areaBtnLabel = area.isAreaConfigured() ? "Reselect Area (3D)" : "Set Area (3D)";
            addRenderableWidget(new AstralCustomButton(
                    panelX + 244, panelY + 28, panelW - 256, 16,
                    Component.literal(areaBtnLabel),
                    area.isAreaConfigured() ? AstralTheme.ACCENT_CYAN : AstralTheme.ACCENT_AMBER,
                    b -> ClientAreaSelectionManager.begin(
                            area.getId(),
                            stationPos,
                            area.getName(),
                            area.getType(),
                            area.getDimension(),
                            area.getMinPos(),
                            area.getMaxPos(),
                            area.isAreaConfigured()
                    )
            ).withTooltip("Enter Ghost Freecam and pick 2 corners inside Bright Aura (supports terrain & air)"));
        }

        // Left column: Assigned Earthlings (paged)
        int leftX = panelX + 12;
        int leftW = 165;
        int listY = panelY + 70;
        List<EarthlingRecord> roster = new ArrayList<>(settlement.getEarthlings());
        int pageSize = 7;
        int maxPage = Math.max(0, (roster.size() - 1) / pageSize);
        rosterPage = Math.max(0, Math.min(rosterPage, maxPage));
        int startIdx = rosterPage * pageSize;
        int shown = Math.min(roster.size() - startIdx, pageSize);
        for (int i = 0; i < shown; i++) {
            EarthlingRecord rec = roster.get(startIdx + i);
            boolean assigned = rec.getAssignedWorkAreaIds().contains(area.getId());
            boolean supportsPerWorkerDispatch = assigned && (type == WorkAreaType.GUARD || type == WorkAreaType.SHRINE);
            String label = (assigned ? "[ON] " : "[  ] ") + rec.getName();
            int rowY = listY + i * 20;
            if (supportsPerWorkerDispatch) {
                int toggleW = 103;
                int dutyW = leftW - toggleW - 2;
                addRenderableWidget(new AstralCustomButton(
                        leftX, rowY, toggleW, 17,
                        Component.literal(this.font.plainSubstrByWidth(label, toggleW - 8)),
                        accent,
                        b -> PacketDistributor.sendToServer(new C2SWorkStationActionPacket(
                                C2SWorkStationActionPacket.Action.TOGGLE_EARTHLING,
                                stationPos, area.getId(), rec.getEarthlingId(), new CompoundTag()))
                ).withSelected(true));

                String dutyLabel;
                int dutyColor;
                if (type == WorkAreaType.GUARD) {
                    GuardDutyMode cur = area.getGuardDutyFor(rec.getEarthlingId());
                    dutyLabel = cur.getShortLabel();
                    dutyColor = cur == GuardDutyMode.FOLLOW_PLAYER ? AstralTheme.ACCENT_AMBER
                            : (cur == GuardDutyMode.ESCORT_EARTHLING ? AstralTheme.ACCENT_CYAN : AstralTheme.ACCENT_ROSE);
                } else {
                    SupportDutyMode cur = area.getSupportDutyFor(rec.getEarthlingId());
                    dutyLabel = cur.getShortLabel();
                    dutyColor = cur == SupportDutyMode.FOLLOW_PLAYER ? AstralTheme.ACCENT_AMBER
                            : (cur == SupportDutyMode.ESCORT_EARTHLING ? AstralTheme.ACCENT_CYAN : AstralTheme.ACCENT_AMETHYST);
                }
                addRenderableWidget(new AstralCustomButton(
                        leftX + toggleW + 2, rowY, dutyW, 17,
                        Component.literal(dutyLabel),
                        dutyColor,
                        b -> cycleWorkerDuty(area, type, roster, rec.getEarthlingId())
                ).withTooltip("Cycle " + rec.getName() + "'s dispatch mode (Areas / Escort / Follow)"));
            } else {
                addRenderableWidget(new AstralCustomButton(
                        leftX, rowY, leftW, 17,
                        Component.literal(this.font.plainSubstrByWidth(label, leftW - 8)),
                        assigned ? accent : AstralTheme.ACCENT_SLATE,
                        b -> PacketDistributor.sendToServer(new C2SWorkStationActionPacket(
                                C2SWorkStationActionPacket.Action.TOGGLE_EARTHLING,
                                stationPos, area.getId(), rec.getEarthlingId(), new CompoundTag()))
                ).withSelected(assigned));
            }
        }
        if (roster.size() > pageSize) {
            addRenderableWidget(new AstralCustomButton(
                    leftX + leftW - 34, panelY + 57, 16, 11,
                    Component.literal("<"), AstralTheme.ACCENT_CYAN,
                    b -> { if (rosterPage > 0) { rosterPage--; rebuildWidgets(); } }
            ));
            addRenderableWidget(new AstralCustomButton(
                    leftX + leftW - 16, panelY + 57, 16, 11,
                    Component.literal(">"), AstralTheme.ACCENT_CYAN,
                    b -> { if (rosterPage < maxPage) { rosterPage++; rebuildWidgets(); } }
            ));
        }

        // Right column: Copper Boost pill on Station Controls header + Storage/Buffer + Chest Link + Tool Rules + Job Settings
        int rx = panelX + 186;
        int rw = panelW - 198;
        int ry = panelY + 70;

        int cuCharge = area.getCopperCharge();
        String cuLbl = !draftCopperBoost
                ? "Cu: OFF"
                : (cuCharge > 0 ? ("Cu: ON (" + cuCharge + ")") : "Cu: Empty");
        int cuColor = !draftCopperBoost
                ? AstralTheme.ACCENT_SLATE
                : (cuCharge > 0 ? AstralTheme.ACCENT_AMBER : AstralTheme.ACCENT_ROSE);
        int cuW = Math.min(96, rw - 88);
        addRenderableWidget(new AstralCustomButton(
                rx + rw - cuW, panelY + 56, cuW, 12,
                Component.literal(cuLbl),
                cuColor,
                b -> { draftCopperBoost = !draftCopperBoost; sendSaveSettings(); }
        ).withSelected(draftCopperBoost).withTooltip(
                "Copper Boost: " + StationCopperBoostLogic.getPerkTooltipSummary(type)
                        + " (Ingot=32, Block=288; Buffer -> Inv -> Chests)"));

        if (type == WorkAreaType.STORAGE) {
            addRenderableWidget(new AstralCustomButton(
                    rx, ry, rw, 18,
                    Component.literal("Open Unified Storage"), AstralTheme.ACCENT_AMBER,
                    b -> PacketDistributor.sendToServer(new C2SWorkStationActionPacket(
                            C2SWorkStationActionPacket.Action.OPEN_UNIFIED_STORAGE,
                            stationPos, area.getId(), null, new CompoundTag()))
            ));
        } else {
            String bufLabel = switch (type) {
                case FARM -> "Open Farm Buffer & Composter";
                case BLACKSMITH -> "Open Repair & Fuel Tray";
                case BARN -> "Open Feed Hopper";
                case COOK -> "Open Kitchen Pantry";
                case FORESTRY -> "Open Lumber Supply";
                case FISHING -> "Open Tackle Box";
                case GUARD -> "Open Guard Armory";
                case SHRINE -> "Open Catalyst Tray";
                case BUILDING -> "Open Builder Supply";
                default -> "Open Station Buffer";
            };
            addRenderableWidget(new AstralCustomButton(
                    rx, ry, rw, 18,
                    Component.literal(bufLabel + " (" + stationSummary.getInt("OccupiedSlots") + "/9)"),
                    accent,
                    b -> PacketDistributor.sendToServer(new C2SWorkStationActionPacket(
                            C2SWorkStationActionPacket.Action.OPEN_STATION_BUFFER,
                            stationPos, area.getId(), null, new CompoundTag()))
            ));
        }
        ry += 20;

        // Linked Chests / Groups row
        boolean hasChestLinks = !draftLinkedChests.isEmpty() || !draftLinkedChestGroups.isEmpty();
        addRenderableWidget(new AstralCustomButton(
                rx, ry, rw - 19, 16,
                Component.literal(buildChestSummaryLabel()),
                hasChestLinks ? AstralTheme.ACCENT_AMBER : AstralTheme.ACCENT_CYAN,
                b -> openOverlay(StationOverlayPickers.Mode.CHESTS)
        ).withSelected(hasChestLinks).withTooltip("Link specific chests or Chest Groups (Shift+Click chests in world)"));
        addRenderableWidget(new AstralCustomButton(
                rx + rw - 17, ry, 17, 16,
                Component.literal("×"), hasChestLinks ? AstralTheme.ACCENT_ROSE : AstralTheme.ACCENT_SLATE,
                b -> {
                    if (hasChestLinks) {
                        draftLinkedChests.clear();
                        draftLinkedChestGroups.clear();
                        sendSaveSettings();
                    }
                }
        ).withTooltip("Reset chests to Auto-detect"));
        ry += 19;

        // Tool Saver + No-Chest Fallback + Harvest Filter row
        int saverW = 66;
        int noChestW = 74;
        int filterW = rw - saverW - noChestW - 6;
        String saverLbl = switch (draftToolSaver) {
            case VALUABLE -> "Save:Val";
            case ENCHANTED_ONLY -> "Save:Ench";
            case OFF -> "Save:Off";
        };
        addRenderableWidget(new AstralCustomButton(
                rx, ry, saverW, 16,
                Component.literal(saverLbl),
                draftToolSaver == ToolSaverMode.OFF ? AstralTheme.ACCENT_SLATE : AstralTheme.ACCENT_ICE,
                b -> { draftToolSaver = draftToolSaver.next(); sendSaveSettings(); }
        ).withTooltip("Tool Saver: stop using tools at 1 durability & pull replacements"));

        addRenderableWidget(new AstralCustomButton(
                rx + saverW + 3, ry, noChestW, 16,
                Component.literal(draftDropIfNoChest ? "NoCh:Drop" : "NoCh:Pause"),
                draftDropIfNoChest ? AstralTheme.ACCENT_AMBER : AstralTheme.ACCENT_CYAN,
                b -> { draftDropIfNoChest = !draftDropIfNoChest; sendSaveSettings(); }
        ).withTooltip("Fallback when no linked chest can accept items"));

        addRenderableWidget(new AstralCustomButton(
                rx + saverW + noChestW + 6, ry, filterW, 16,
                Component.literal((draftHarvestFilterEnabled ? "Flt:ON(" : "Filter(") + draftHarvestFilterRules.size() + ")"),
                draftHarvestFilterEnabled ? AstralTheme.ACCENT_EMERALD : AstralTheme.ACCENT_SLATE,
                b -> openOverlay(StationOverlayPickers.Mode.HARVEST_FILTER)
        ).withSelected(draftHarvestFilterEnabled).withTooltip("Open Harvest Filter (Keep listed blocks/items/#tags, void others)"));
        ry += 19;

        buildJobSpecificWidgets(type, area, roster, rx, rw, ry);

        // Bottom Close button
        addRenderableWidget(new AstralCustomButton(
                panelX + panelW - 68, panelY + panelH - 22, 56, 16,
                Component.literal("Close"), AstralTheme.ACCENT_SLATE,
                b -> onClose()
        ));
    }

    private void buildJobSpecificWidgets(WorkAreaType type, WorkArea area, List<EarthlingRecord> roster,
                                         int rx, int rw, int ry) {
        int half = (rw - 4) / 2;
        switch (type) {
            case STORAGE -> {
                addRenderableWidget(new AstralCustomButton(
                        rx, ry, rw, 16,
                        Component.literal("Smart-Sort All Chests Now"), AstralTheme.ACCENT_CYAN,
                        b -> PacketDistributor.sendToServer(new C2SWorkStationActionPacket(
                                C2SWorkStationActionPacket.Action.TRIGGER_AUTO_SORT,
                                stationPos, area.getId(), null, new CompoundTag()))
                ));
                ry += 19;
                addRenderableWidget(new AstralCustomButton(
                        rx, ry, rw, 16,
                        Component.literal("Auto Smart-Sort: " + (draftAutoSmartSort ? "ON" : "OFF")),
                        draftAutoSmartSort ? AstralTheme.ACCENT_EMERALD : AstralTheme.ACCENT_SLATE,
                        b -> { draftAutoSmartSort = !draftAutoSmartSort; sendSaveSettings(); }
                ));
            }
            case FARM -> {
                addRenderableWidget(new AstralCustomButton(
                        rx, ry, rw, 16,
                        Component.literal("Crop Filter: " + draftFarmCrop.getDisplayName()),
                        draftFarmCrop.isAny() ? AstralTheme.ACCENT_CYAN : AstralTheme.ACCENT_EMERALD,
                        b -> openOverlay(StationOverlayPickers.Mode.SEEDS)
                ).withSelected(!draftFarmCrop.isAny()));
                ry += 19;
                addRenderableWidget(new AstralCustomButton(
                        rx, ry, rw, 16,
                        Component.literal("Seed -> Bone Meal: " + (draftCompostSeeds ? "ON" : "OFF")),
                        draftCompostSeeds ? AstralTheme.ACCENT_EMERALD : AstralTheme.ACCENT_SLATE,
                        b -> { draftCompostSeeds = !draftCompostSeeds; sendSaveSettings(); }
                ));
                ry += 19;
                addRenderableWidget(new AstralCustomButton(
                        rx, ry, half, 16,
                        Component.literal("Max Seeds: " + draftMaxSeeds), AstralTheme.ACCENT_CYAN,
                        b -> { draftMaxSeeds = cycleInt(draftMaxSeeds, 32, 64, 128, 256, 512); sendSaveSettings(); }
                ));
                addRenderableWidget(new AstralCustomButton(
                        rx + half + 4, ry, rw - half - 4, 16,
                        Component.literal("Crop Compost: " + (draftCompostCrops ? "ON" : "OFF")),
                        draftCompostCrops ? AstralTheme.ACCENT_EMERALD : AstralTheme.ACCENT_SLATE,
                        b -> { draftCompostCrops = !draftCompostCrops; sendSaveSettings(); }
                ));
                ry += 19;
                addRenderableWidget(new AstralCustomButton(
                        rx, ry, half, 16,
                        Component.literal("Soil Care: " + (draftSmartHydration ? "ON" : "OFF")),
                        draftSmartHydration ? AstralTheme.ACCENT_EMERALD : AstralTheme.ACCENT_SLATE,
                        b -> { draftSmartHydration = !draftSmartHydration; sendSaveSettings(); }
                ));
                addRenderableWidget(new AstralCustomButton(
                        rx + half + 4, ry, rw - half - 4, 16,
                        Component.literal("Cap Harvest: " + (draftSmartHarvestCap ? "ON" : "OFF")),
                        draftSmartHarvestCap ? AstralTheme.ACCENT_AMBER : AstralTheme.ACCENT_SLATE,
                        b -> { draftSmartHarvestCap = !draftSmartHarvestCap; sendSaveSettings(); }
                ));
            }
            case COOK -> {
                addRenderableWidget(new AstralCustomButton(
                        rx, ry, rw, 16,
                        Component.literal("Cook Filter: " + draftCookFilter.getDisplayName()),
                        draftCookFilter.isAny() ? AstralTheme.ACCENT_AMBER : AstralTheme.ACCENT_EMERALD,
                        b -> openOverlay(StationOverlayPickers.Mode.COOK)
                ).withSelected(!draftCookFilter.isAny()));
            }
            case BLACKSMITH -> {
                addRenderableWidget(new AstralCustomButton(
                        rx, ry, half, 16,
                        Component.literal("Smelt: " + draftSmeltFilter.getDisplayName("Ores")),
                        draftSmeltFilter.isAny() ? AstralTheme.ACCENT_AMBER : AstralTheme.ACCENT_EMERALD,
                        b -> openOverlay(StationOverlayPickers.Mode.SMELT)
                ).withSelected(!draftSmeltFilter.isAny()));
                addRenderableWidget(new AstralCustomButton(
                        rx + half + 4, ry, rw - half - 4, 16,
                        Component.literal("Mat: " + draftBlacksmithMaterials.getShortLabel()),
                        AstralTheme.ACCENT_CYAN,
                        b -> openOverlay(StationOverlayPickers.Mode.MATERIALS)
                ));
                ry += 19;
                addRenderableWidget(new AstralCustomButton(
                        rx, ry, half, 16,
                        Component.literal("Repair: " + (draftAutoRepair ? "ON" : "OFF")),
                        draftAutoRepair ? AstralTheme.ACCENT_EMERALD : AstralTheme.ACCENT_SLATE,
                        b -> { draftAutoRepair = !draftAutoRepair; sendSaveSettings(); }
                ));
                addRenderableWidget(new AstralCustomButton(
                        rx + half + 4, ry, rw - half - 4, 16,
                        Component.literal("Quotas: " + (draftAutoCraftQuotas ? "ON" : "OFF")),
                        draftAutoCraftQuotas ? AstralTheme.ACCENT_EMERALD : AstralTheme.ACCENT_SLATE,
                        b -> { draftAutoCraftQuotas = !draftAutoCraftQuotas; sendSaveSettings(); }
                ));
                ry += 19;
                addRenderableWidget(new AstralCustomButton(
                        rx, ry, rw, 16,
                        Component.literal("Tempering (Coal Fuel): " + (draftTempering ? "ON" : "OFF")),
                        draftTempering ? AstralTheme.ACCENT_AMBER : AstralTheme.ACCENT_SLATE,
                        b -> { draftTempering = !draftTempering; sendSaveSettings(); }
                ));
                ry += 19;
                addRenderableWidget(new AstralCustomButton(
                        rx, ry, rw, 16,
                        Component.literal("Catalyst: " + draftCatalyst.getDisplayLabel()),
                        draftCatalyst.getColor(),
                        b -> { draftCatalyst = draftCatalyst.next(); sendSaveSettings(); }
                ));
            }
            case BARN -> {
                addRenderableWidget(new AstralCustomButton(
                        rx, ry, half, 16,
                        Component.literal("Max/Species: " + draftLivestockCap), AstralTheme.ACCENT_CYAN,
                        b -> { draftLivestockCap = cycleInt(draftLivestockCap, 4, 8, 12, 16, 24); sendSaveSettings(); }
                ));
                addRenderableWidget(new AstralCustomButton(
                        rx + half + 4, ry, rw - half - 4, 16,
                        Component.literal("Auto-Cull: " + (draftAutoCull ? "ON" : "OFF")),
                        draftAutoCull ? AstralTheme.ACCENT_ROSE : AstralTheme.ACCENT_SLATE,
                        b -> { draftAutoCull = !draftAutoCull; sendSaveSettings(); }
                ));
                ry += 19;
                addRenderableWidget(new AstralCustomButton(
                        rx, ry, half, 16,
                        Component.literal("Heal Mobs: " + (draftAutoHeal ? "ON" : "OFF")),
                        draftAutoHeal ? AstralTheme.ACCENT_EMERALD : AstralTheme.ACCENT_SLATE,
                        b -> { draftAutoHeal = !draftAutoHeal; sendSaveSettings(); }
                ));
                addRenderableWidget(new AstralCustomButton(
                        rx + half + 4, ry, rw - half - 4, 16,
                        Component.literal("Beehives: " + (draftHarvestBeehives ? "ON" : "OFF")),
                        draftHarvestBeehives ? AstralTheme.ACCENT_AMBER : AstralTheme.ACCENT_SLATE,
                        b -> { draftHarvestBeehives = !draftHarvestBeehives; sendSaveSettings(); }
                ));
                ry += 19;
                addRenderableWidget(new AstralCustomButton(
                        rx, ry, half, 16,
                        Component.literal("Harvest Mobs: " + (draftHarvestMobs ? "ON" : "OFF")),
                        draftHarvestMobs ? AstralTheme.ACCENT_EMERALD : AstralTheme.ACCENT_ROSE,
                        b -> { draftHarvestMobs = !draftHarvestMobs; sendSaveSettings(); }
                ).withSelected(draftHarvestMobs)
                        .withTooltip("Master toggle for mob harvesting (shear, milk, stew, brush, eggs) & culling; Breeding/Healing stay active"));
                int speciesCount = draftBarnPenStats.species().size();
                int customRules = draftBarnMobRules.size();
                String penBtnLbl = customRules > 0
                        ? ("Pen & Mobs (" + speciesCount + "/" + customRules + "*)")
                        : ("Pen & Mobs (" + speciesCount + ")");
                addRenderableWidget(new AstralCustomButton(
                        rx + half + 4, ry, rw - half - 4, 16,
                        Component.literal(penBtnLbl),
                        customRules > 0 ? AstralTheme.ACCENT_AMBER : AstralTheme.ACCENT_CYAN,
                        b -> openOverlay(StationOverlayPickers.Mode.BARN_PEN)
                ).withSelected(customRules > 0)
                        .withTooltip("View live Barn Pen stats & configure Harvest, Breed, Cull, and Cap per species"));
                ry += 19;
                addRenderableWidget(new AstralCustomButton(
                        rx, ry, rw, 16,
                        Component.literal("Wild Capture (Orbs): " + (draftBarnCapture ? "ON" : "OFF")),
                        draftBarnCapture ? AstralTheme.ACCENT_AMETHYST : AstralTheme.ACCENT_SLATE,
                        b -> { draftBarnCapture = !draftBarnCapture; sendSaveSettings(); }
                ));
            }
            case FORESTRY -> {
                addRenderableWidget(new AstralCustomButton(
                        rx, ry, rw, 16,
                        Component.literal("Auto-Replant Saplings: " + (draftForestryReplant ? "ON" : "OFF")),
                        draftForestryReplant ? AstralTheme.ACCENT_EMERALD : AstralTheme.ACCENT_SLATE,
                        b -> { draftForestryReplant = !draftForestryReplant; sendSaveSettings(); }
                ));
                ry += 19;
                addRenderableWidget(new AstralCustomButton(
                        rx, ry, rw, 16,
                        Component.literal("Compost Excess Saplings: " + (draftCompostSaplings ? "ON" : "OFF")),
                        draftCompostSaplings ? AstralTheme.ACCENT_EMERALD : AstralTheme.ACCENT_SLATE,
                        b -> { draftCompostSaplings = !draftCompostSaplings; sendSaveSettings(); }
                ));
                ry += 19;
                addRenderableWidget(new AstralCustomButton(
                        rx, ry, rw, 16,
                        Component.literal("Max Sapling Reserve: " + draftMaxSaplings), AstralTheme.ACCENT_CYAN,
                        b -> { draftMaxSaplings = cycleInt(draftMaxSaplings, 32, 64, 128, 256); sendSaveSettings(); }
                ));
            }
            case FISHING -> addRenderableWidget(new AstralCustomButton(
                    rx, ry, rw, 16,
                    Component.literal("Loot Filter: " + draftFishingFilter.getDisplayName()), AstralTheme.ACCENT_CYAN,
                    b -> { draftFishingFilter = draftFishingFilter.next(); sendSaveSettings(); }
            ));
            case GUARD -> {
                ry = buildEscortControls(area, roster, true, rx, rw, ry);
                addRenderableWidget(new AstralCustomButton(
                        rx, ry, rw, 16,
                        Component.literal("Rally Guards to Post"), AstralTheme.ACCENT_AMBER,
                        b -> PacketDistributor.sendToServer(new C2SWorkStationActionPacket(
                                C2SWorkStationActionPacket.Action.RALLY_GUARDS,
                                stationPos, area.getId(), null, new CompoundTag()))
                ));
            }
            case SHRINE -> {
                ry = buildEscortControls(area, roster, false, rx, rw, ry);
                addRenderableWidget(new AstralCustomButton(
                        rx, ry, rw, 16,
                        Component.literal("Spell Focus: " + draftMysticFocus.name()), AstralTheme.ACCENT_AMETHYST,
                        b -> { draftMysticFocus = draftMysticFocus.next(); sendSaveSettings(); }
                ));
                ry += 19;
                addRenderableWidget(new AstralCustomButton(
                        rx, ry, rw, 16,
                        Component.literal("Specialty Catalysts: " + (draftAllowCatalysts ? "ON" : "OFF")),
                        draftAllowCatalysts ? AstralTheme.ACCENT_EMERALD : AstralTheme.ACCENT_SLATE,
                        b -> { draftAllowCatalysts = !draftAllowCatalysts; sendSaveSettings(); }
                ));
            }
            case BUILDING -> {
                TaskSettings.BuildingPreset[] presets = TaskSettings.BuildingPreset.values();
                TaskSettings.BuildingPreset preset = presets[Math.floorMod(draftBuildPreset, presets.length)];
                addRenderableWidget(new AstralCustomButton(
                        rx, ry, rw, 16,
                        Component.literal("Blueprint: " + preset.name()), AstralTheme.ACCENT_AMETHYST,
                        b -> { draftBuildPreset = (draftBuildPreset + 1) % presets.length; sendSaveSettings(); }
                ));
                ry += 19;
                if (preset == TaskSettings.BuildingPreset.WALL) {
                    addRenderableWidget(new AstralCustomButton(
                            rx, ry, rw, 16,
                            Component.literal("Wall Height: " + draftBuildHeight + " blocks"), AstralTheme.ACCENT_CYAN,
                            b -> { draftBuildHeight = cycleInt(draftBuildHeight, 2, 3, 4, 5, 6, 8, 10, 12, 15); sendSaveSettings(); }
                    ));
                    ry += 19;
                } else if (preset == TaskSettings.BuildingPreset.PLATFORM) {
                    addRenderableWidget(new AstralCustomButton(
                            rx, ry, half, 16,
                            Component.literal("Width: " + draftBuildWidth), AstralTheme.ACCENT_CYAN,
                            b -> { draftBuildWidth = cycleInt(draftBuildWidth, 3, 5, 7, 9, 12, 15); sendSaveSettings(); }
                    ));
                    addRenderableWidget(new AstralCustomButton(
                            rx + half + 4, ry, rw - half - 4, 16,
                            Component.literal("Depth: " + draftBuildDepth), AstralTheme.ACCENT_CYAN,
                            b -> { draftBuildDepth = cycleInt(draftBuildDepth, 3, 5, 7, 9, 12, 15); sendSaveSettings(); }
                    ));
                    ry += 19;
                } else if (preset == TaskSettings.BuildingPreset.CUSTOM_ROOM) {
                    int third = (rw - 6) / 3;
                    int minRoom = draftBuildRoomSolid ? 2 : 3;
                    int minRoomH = draftBuildRoomSolid ? 1 : 3;
                    addRenderableWidget(new AstralCustomButton(
                            rx, ry, third, 16,
                            Component.literal("W:" + draftBuildWidth), AstralTheme.ACCENT_CYAN,
                            b -> { draftBuildWidth = cycleInt(draftBuildWidth, minRoom, 5, 7, 9, 12, 15); sendSaveSettings(); }
                    ));
                    addRenderableWidget(new AstralCustomButton(
                            rx + third + 3, ry, third, 16,
                            Component.literal("H:" + draftBuildHeight), AstralTheme.ACCENT_CYAN,
                            b -> { draftBuildHeight = cycleInt(draftBuildHeight, minRoomH, 4, 5, 7, 9, 12, 15); sendSaveSettings(); }
                    ));
                    addRenderableWidget(new AstralCustomButton(
                            rx + (third + 3) * 2, ry, rw - (third + 3) * 2, 16,
                            Component.literal("D:" + draftBuildDepth), AstralTheme.ACCENT_CYAN,
                            b -> { draftBuildDepth = cycleInt(draftBuildDepth, minRoom, 5, 7, 9, 12, 15); sendSaveSettings(); }
                    ));
                    ry += 19;
                    addRenderableWidget(new AstralCustomButton(
                            rx, ry, rw, 16,
                            Component.literal("Style: " + (draftBuildRoomSolid ? "Solid Box" : "Hollow Room")),
                            draftBuildRoomSolid ? AstralTheme.ACCENT_AMBER : AstralTheme.ACCENT_EMERALD,
                            b -> { draftBuildRoomSolid = !draftBuildRoomSolid; sendSaveSettings(); }
                    ));
                    ry += 19;
                }
                if (area.isBlueprintConfigured()) {
                    addRenderableWidget(new AstralCustomButton(
                            rx, ry, rw, 16,
                            Component.literal(area.isBlueprintCompleted() ? "Rebuild Blueprint" : "Restart Blueprint"),
                            area.isBlueprintCompleted() ? AstralTheme.ACCENT_EMERALD : AstralTheme.ACCENT_SLATE,
                            b -> PacketDistributor.sendToServer(new C2SWorkStationActionPacket(
                                    C2SWorkStationActionPacket.Action.RESET_BLUEPRINT,
                                    stationPos, area.getId(), null, new CompoundTag()))
                    ));
                }
            }
        }
    }

    private void openOverlay(StationOverlayPickers.Mode mode) {
        syncOverlayContext(resolveArea());
        overlayPickers.open(mode);
        if (nameBox != null) nameBox.setFocused(false);
    }

    @Override
    public void onOverlayUpdated(boolean saveImmediately) {
        draftLinkedChests = new ArrayList<>(overlayPickers.getLinkedChests());
        draftLinkedChestGroups = new ArrayList<>(overlayPickers.getLinkedChestGroups());
        draftHarvestFilterEnabled = overlayPickers.isHarvestFilterEnabled();
        draftHarvestFilterRules = new ArrayList<>(overlayPickers.getHarvestFilterRules());
        draftFarmCrop = overlayPickers.getFarmCropFilter();
        draftCookFilter = overlayPickers.getCookItemFilter();
        draftSmeltFilter = overlayPickers.getSmeltItemFilter();
        draftBlacksmithMaterials = overlayPickers.getMaterialFilter();
        draftHarvestMobs = overlayPickers.isBarnHarvestMobs();
        draftBarnMobRules = new LinkedHashMap<>(overlayPickers.getBarnMobRules());
        if (saveImmediately) {
            sendSaveSettings();
        } else {
            rebuildWidgets();
        }
    }

    @Override
    public void onBarnRefreshRequested() {
        WorkArea area = resolveArea();
        if (area == null) return;
        PacketDistributor.sendToServer(new C2SWorkStationActionPacket(
                C2SWorkStationActionPacket.Action.OPEN_STATION_CONFIG,
                stationPos, area.getId(), null, new CompoundTag()
        ));
    }

    private String buildChestSummaryLabel() {
        if (draftLinkedChests.isEmpty() && draftLinkedChestGroups.isEmpty()) return "Chests: Auto";
        return "Chests: " + draftLinkedChests.size() + "c / " + draftLinkedChestGroups.size() + "g";
    }

    private void cycleWorkerDuty(WorkArea area, WorkAreaType type, List<EarthlingRecord> roster, UUID workerId) {
        CompoundTag payload = new CompoundTag();
        if (type == WorkAreaType.GUARD) {
            GuardDutyMode cur = area.getGuardDutyFor(workerId);
            GuardDutyMode next = cur.next();
            if (next == GuardDutyMode.NONE) next = GuardDutyMode.GUARD_AREAS;
            payload.putString("DutyMode", next.name());
            if (next == GuardDutyMode.ESCORT_EARTHLING) {
                focusedEscortWorkerId = workerId;
                UUID escort = area.getGuardEscortTargetFor(workerId);
                if (escort == null || escort.equals(workerId)) {
                    escort = findNextEscortTarget(roster, area.getId(), workerId, null);
                }
                if (escort != null) payload.putUUID("EscortTarget", escort);
            }
        } else if (type == WorkAreaType.SHRINE) {
            SupportDutyMode cur = area.getSupportDutyFor(workerId);
            SupportDutyMode next = cur.next();
            if (next == SupportDutyMode.NONE) next = SupportDutyMode.COVER_AREAS;
            payload.putString("DutyMode", next.name());
            if (next == SupportDutyMode.ESCORT_EARTHLING) {
                focusedEscortWorkerId = workerId;
                UUID escort = area.getSupportEscortTargetFor(workerId);
                if (escort == null || escort.equals(workerId)) {
                    escort = findNextEscortTarget(roster, area.getId(), workerId, null);
                }
                if (escort != null) payload.putUUID("EscortTarget", escort);
            }
        }
        PacketDistributor.sendToServer(new C2SWorkStationActionPacket(
                C2SWorkStationActionPacket.Action.SET_WORKER_DUTY,
                stationPos, area.getId(), workerId, payload
        ));
    }

    private int buildEscortControls(WorkArea area, List<EarthlingRecord> roster, boolean isGuard,
                                    int rx, int rw, int ry) {
        List<EarthlingRecord> escortWorkers = new ArrayList<>();
        for (EarthlingRecord r : roster) {
            if (!r.getAssignedWorkAreaIds().contains(area.getId())) continue;
            boolean isEscort = isGuard
                    ? area.getGuardDutyFor(r.getEarthlingId()) == GuardDutyMode.ESCORT_EARTHLING
                    : area.getSupportDutyFor(r.getEarthlingId()) == SupportDutyMode.ESCORT_EARTHLING;
            if (isEscort) escortWorkers.add(r);
        }
        if (escortWorkers.isEmpty()) return ry;

        EarthlingRecord activeWorker = escortWorkers.get(0);
        if (focusedEscortWorkerId != null) {
            for (EarthlingRecord ew : escortWorkers) {
                if (ew.getEarthlingId().equals(focusedEscortWorkerId)) {
                    activeWorker = ew;
                    break;
                }
            }
        }
        final EarthlingRecord editing = activeWorker;
        focusedEscortWorkerId = editing.getEarthlingId();
        int accent = isGuard ? AstralTheme.ACCENT_AMBER : AstralTheme.ACCENT_AMETHYST;

        if (escortWorkers.size() >= 2) {
            addRenderableWidget(new AstralCustomButton(
                    rx, ry, rw, 16,
                    Component.literal("Editing Escort: " + editing.getName()), AstralTheme.ACCENT_CYAN,
                    b -> {
                        int idx = escortWorkers.indexOf(editing);
                        focusedEscortWorkerId = escortWorkers.get((idx + 1) % escortWorkers.size()).getEarthlingId();
                        rebuildWidgets();
                    }
            ).withTooltip("Switch which Escort worker's target you are editing"));
            ry += 19;
        }

        UUID currentTarget = isGuard
                ? area.getGuardEscortTargetFor(editing.getEarthlingId())
                : area.getSupportEscortTargetFor(editing.getEarthlingId());
        String targetName = resolveEarthlingName(roster, currentTarget);
        String btnLabel = escortWorkers.size() == 1
                ? ("Escort (" + editing.getName() + "): " + targetName)
                : ("Escort Target: " + targetName);
        addRenderableWidget(new AstralCustomButton(
                rx, ry, rw, 16,
                Component.literal(this.font.plainSubstrByWidth(btnLabel, rw - 8)), accent,
                b -> {
                    UUID nextTarget = findNextEscortTarget(roster, area.getId(), editing.getEarthlingId(), currentTarget);
                    CompoundTag payload = new CompoundTag();
                    payload.putString("DutyMode", isGuard
                            ? GuardDutyMode.ESCORT_EARTHLING.name()
                            : SupportDutyMode.ESCORT_EARTHLING.name());
                    if (nextTarget != null) payload.putUUID("EscortTarget", nextTarget);
                    else payload.putBoolean("ClearEscortTarget", true);
                    PacketDistributor.sendToServer(new C2SWorkStationActionPacket(
                            C2SWorkStationActionPacket.Action.SET_WORKER_DUTY,
                            stationPos, area.getId(), editing.getEarthlingId(), payload
                    ));
                }
        ));
        return ry + 19;
    }

    private static String resolveEarthlingName(List<EarthlingRecord> roster, UUID id) {
        if (id == null) return "Auto";
        for (EarthlingRecord r : roster) {
            if (r.getEarthlingId().equals(id)) return r.getName();
        }
        return "Auto";
    }

    private static UUID findNextEscortTarget(List<EarthlingRecord> roster, UUID stationAreaId,
                                             UUID workerId, UUID currentId) {
        List<EarthlingRecord> candidates = new ArrayList<>();
        for (EarthlingRecord r : roster) {
            if (r.getEarthlingId().equals(workerId)) continue;
            if (!r.getAssignedWorkAreaIds().contains(stationAreaId)) {
                candidates.add(r);
            }
        }
        if (candidates.isEmpty()) {
            for (EarthlingRecord r : roster) {
                if (!r.getEarthlingId().equals(workerId)) {
                    candidates.add(r);
                }
            }
        }
        if (candidates.isEmpty()) return null;
        if (currentId == null) return candidates.get(0).getEarthlingId();
        for (int i = 0; i < candidates.size(); i++) {
            if (candidates.get(i).getEarthlingId().equals(currentId)) {
                return candidates.get((i + 1) % candidates.size()).getEarthlingId();
            }
        }
        return candidates.get(0).getEarthlingId();
    }

    private static int cycleInt(int current, int... options) {
        for (int i = 0; i < options.length; i++) {
            if (options[i] == current) return options[(i + 1) % options.length];
        }
        return options[0];
    }

    private void sendSaveSettings() {
        WorkArea area = resolveArea();
        if (area == null) return;
        CompoundTag tag = new CompoundTag();
        String nm = nameBox != null && !nameBox.getValue().isBlank() ? nameBox.getValue().trim() : draftName;
        tag.putString("Name", nm);
        tag.putBoolean("AutoSmartSort", draftAutoSmartSort);
        tag.putBoolean("CompostExcessSeeds", draftCompostSeeds);
        tag.putInt("MaxSeedReserve", draftMaxSeeds);
        tag.putBoolean("CompostExcessCrops", draftCompostCrops);
        tag.putInt("MaxCropStorageCap", draftMaxCrops);
        tag.putBoolean("SmartHydration", draftSmartHydration);
        tag.putBoolean("SmartHarvestCap", draftSmartHarvestCap);
        tag.putBoolean("AutoRepair", draftAutoRepair);
        tag.putBoolean("AutoCraftQuotas", draftAutoCraftQuotas);
        tag.putBoolean("TemperingEnabled", draftTempering);
        tag.putString("TemperingCatalyst", draftCatalyst.name());
        tag.putInt("LivestockMaxPerSpecies", draftLivestockCap);
        tag.putBoolean("HarvestMobs", draftHarvestMobs);
        tag.putBoolean("AutoCullExcess", draftAutoCull);
        tag.putBoolean("AutoHealAnimals", draftAutoHeal);
        tag.putBoolean("HarvestBeehives", draftHarvestBeehives);
        tag.put("BarnMobRules", BarnLivestockRules.serializeRules(draftBarnMobRules));
        tag.putBoolean("BarnCapture", draftBarnCapture);
        tag.putBoolean("ForestryReplant", draftForestryReplant);
        tag.putBoolean("CompostExcessSaplings", draftCompostSaplings);
        tag.putInt("MaxSaplingReserve", draftMaxSaplings);
        tag.putString("FishingLootFilter", draftFishingFilter.name());
        tag.putString("MysticSpell", draftMysticFocus.name());
        tag.putBoolean("AllowMysticCatalysts", draftAllowCatalysts);
        tag.putInt("BuildPreset", draftBuildPreset);
        tag.putInt("BuildW", draftBuildWidth);
        tag.putInt("BuildH", draftBuildHeight);
        tag.putInt("BuildD", draftBuildDepth);
        tag.putBoolean("BuildRoomSolid", draftBuildRoomSolid);
        tag.putString("BuildBlock", draftBuildBlockId);

        tag.putString("ToolSaverMode", draftToolSaver.name());
        tag.putBoolean("DropIfNoChest", draftDropIfNoChest);
        tag.putBoolean("CopperBoostEnabled", draftCopperBoost);
        tag.putBoolean("HarvestFilterEnabled", draftHarvestFilterEnabled);
        ListTag hfList = new ListTag();
        for (String rule : draftHarvestFilterRules) hfList.add(StringTag.valueOf(rule));
        tag.put("HarvestFilterRules", hfList);

        tag.put("FarmSeeds", draftFarmCrop.toNbtList());
        tag.put("CookItems", draftCookFilter.toNbtList());
        tag.putBoolean("CookFilterBlacklist", draftCookFilter.isBlacklist());
        tag.put("SmeltItems", draftSmeltFilter.toNbtList());
        tag.putBoolean("SmeltFilterBlacklist", draftSmeltFilter.isBlacklist());
        tag.put("BlacksmithMaterials", draftBlacksmithMaterials.toNbtList());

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

        PacketDistributor.sendToServer(new C2SWorkStationActionPacket(
                C2SWorkStationActionPacket.Action.SAVE_SETTINGS,
                stationPos, area.getId(), null, tag
        ));
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (overlayPickers.isOpen() && overlayPickers.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (overlayPickers.isOpen() && overlayPickers.mouseScrolled(mouseX, mouseY, scrollY)) {
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (overlayPickers.isOpen() && overlayPickers.keyPressed(keyCode, scanCode, modifiers)) {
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
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // Rendered explicitly without post-panel blur
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, this.width, this.height, AstralTheme.BACKDROP_DIM);
        WorkArea area = resolveArea();
        int accent = area != null ? area.getType().getMapColor() : AstralTheme.ACCENT_AMETHYST;
        AstralDraw.drawPanel(g, panelX, panelY, panelW, panelH, accent);
        AstralDraw.drawHeaderStrip(g, panelX, panelY, panelW, 22, accent);

        String header = area != null
                ? area.getName() + "  [" + WorkStationBlock.defaultStationTitle(area.getType()) + "]"
                : "Job Station";
        g.drawString(this.font, header, panelX + 12, panelY + 7, AstralTheme.TEXT_PRIMARY, false);

        if (area != null) {
            String areaInfo;
            int infoColor;
            if (area.getType() == WorkAreaType.BUILDING) {
                if (area.isBlueprintConfigured()) {
                    int w = area.getMaxPos().getX() - area.getMinPos().getX() + 1;
                    int h = area.getMaxPos().getY() - area.getMinPos().getY() + 1;
                    int d = area.getMaxPos().getZ() - area.getMinPos().getZ() + 1;
                    TaskSettings.BuildingPreset bp = TaskSettings.BuildingPreset.byIndex(area.getBuildingPresetIndex());
                    BlockPos bpOrigin = area.getBlueprintOrigin() != null ? area.getBlueprintOrigin() : area.getMinPos();
                    areaInfo = (area.isBlueprintCompleted() ? "Done: " : "Blueprint: ") + bp.name()
                            + " " + w + "x" + h + "x" + d
                            + " (" + bpOrigin.getX() + "," + bpOrigin.getY() + "," + bpOrigin.getZ() + ")";
                    infoColor = area.isBlueprintCompleted() ? AstralTheme.ACCENT_EMERALD : AstralTheme.TEXT_MUTED;
                } else {
                    areaInfo = "No Blueprint Placed — Click 'Place Blueprint (3D)'!";
                    infoColor = AstralTheme.ACCENT_AMBER;
                }
            } else if (area.isAreaConfigured()) {
                int w = area.getMaxPos().getX() - area.getMinPos().getX() + 1;
                int h = area.getMaxPos().getY() - area.getMinPos().getY() + 1;
                int d = area.getMaxPos().getZ() - area.getMinPos().getZ() + 1;
                areaInfo = "Area: " + w + "x" + h + "x" + d + "  (" + area.getMinPos().getX() + "," + area.getMinPos().getY() + "," + area.getMinPos().getZ() + ")";
                infoColor = AstralTheme.TEXT_MUTED;
            } else {
                areaInfo = "No 3D Area Set Yet — Click 'Set Area (3D)'!";
                infoColor = AstralTheme.ACCENT_AMBER;
            }
            g.drawString(this.font, this.font.plainSubstrByWidth(areaInfo, panelW - 24), panelX + 12, panelY + 47, infoColor, false);

            g.drawString(this.font, "Assigned Earthlings", panelX + 12, panelY + 59, AstralTheme.TEXT_PRIMARY, false);
            g.drawString(this.font, "Station Controls", panelX + 186, panelY + 59, AstralTheme.TEXT_PRIMARY, false);

            if (area.getType() == WorkAreaType.BARN) {
                renderBarnPenStatsCard(g, area, panelX + 186, panelY + 204, panelW - 198, 37);
            }
        }

        if (feedbackMessage != null && !feedbackMessage.isBlank()) {
            g.drawString(this.font, this.font.plainSubstrByWidth(feedbackMessage, panelW - 92),
                    panelX + 12, panelY + panelH - 18, AstralTheme.ACCENT_EMERALD, false);
        }

        int effectiveMouseX = overlayPickers.isOpen() ? -1 : mouseX;
        int effectiveMouseY = overlayPickers.isOpen() ? -1 : mouseY;
        super.render(g, effectiveMouseX, effectiveMouseY, partialTick);

        if (overlayPickers.isOpen()) {
            overlayPickers.render(g, mouseX, mouseY, partialTick);
        }
    }

    public void openSeedPickerForTest() {
        openOverlay(StationOverlayPickers.Mode.SEEDS);
    }

    public void openChestPickerForTest() {
        openOverlay(StationOverlayPickers.Mode.CHESTS);
    }

    public void openHarvestFilterOverlayForTest() {
        openOverlay(StationOverlayPickers.Mode.HARVEST_FILTER);
    }

    public void openBlacksmithSmeltPickerForTest() {
        openOverlay(StationOverlayPickers.Mode.SMELT);
    }

    public void openBlacksmithMaterialPickerForTest() {
        openOverlay(StationOverlayPickers.Mode.MATERIALS);
    }

    public void openCookPickerForTest() {
        openOverlay(StationOverlayPickers.Mode.COOK);
    }

    public void openBarnPenOverlayForTest() {
        openOverlay(StationOverlayPickers.Mode.BARN_PEN);
    }

    private void renderBarnPenStatsCard(GuiGraphics g, WorkArea area, int x, int y, int w, int h) {
        AstralDraw.drawWell(g, x, y, w, h, AstralTheme.BORDER_SUBTLE);
        BarnPenStats stats = draftBarnPenStats;
        String header = "Pen: " + stats.totalAnimals() + " mobs (" + stats.species().size() + " sp)";
        g.drawString(this.font, header, x + 5, y + 4, AstralTheme.TEXT_PRIMARY, false);

        String modeBadge = draftHarvestMobs ? "Harv:ON" : "Harv:OFF";
        int badgeColor = draftHarvestMobs ? AstralTheme.ACCENT_EMERALD : AstralTheme.ACCENT_ROSE;
        int bw = this.font.width(modeBadge) + 4;
        g.drawString(this.font, modeBadge, x + w - bw - 3, y + 4, badgeColor, false);

        String line2 = "A:" + stats.totalAdults() + "  B:" + stats.totalBabies()
                + "  Rdy:" + stats.totalReadyHarvest() + "  Inj:" + stats.totalInjured();
        g.drawString(this.font, this.font.plainSubstrByWidth(line2, w - 10), x + 5, y + 14,
                stats.totalReadyHarvest() > 0 ? AstralTheme.ACCENT_AMBER : AstralTheme.TEXT_SECONDARY, false);

        String line3;
        if (!area.isAreaConfigured() && stats.totalAnimals() == 0) {
            line3 = "Set 3D Area to scope Pen stats";
        } else if (stats.species().isEmpty()) {
            line3 = "No animals inside Pen";
        } else {
            StringBuilder sb = new StringBuilder();
            int limit = Math.min(3, stats.species().size());
            for (int i = 0; i < limit; i++) {
                BarnSpeciesSummary s = stats.species().get(i);
                if (i > 0) sb.append(" | ");
                sb.append(s.displayName()).append(" ").append(s.totalCount());
            }
            if (stats.species().size() > limit) sb.append("...");
            line3 = sb.toString();
        }
        g.drawString(this.font, this.font.plainSubstrByWidth(line3, w - 10), x + 5, y + 24, AstralTheme.TEXT_MUTED, false);
    }

    public void closeOverlayForTest() {
        overlayPickers.close();
        rebuildWidgets();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}

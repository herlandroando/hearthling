package com.greenmine.hearthling.settlement;

import com.greenmine.hearthling.earthling.sim.StoragePlanner;
import com.greenmine.hearthling.earthling.task.TaskSettings;
import com.greenmine.hearthling.earthling.task.ToolSaverMode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Shared Work Area defined inside Bright Aura on the Rune Stone map.
 * Multiple Earthlings may be assigned to the same Work Area, and one Earthling
 * may be assigned to multiple Work Areas in priority order.
 */
public final class WorkArea {
    private final UUID id;
    private String name;
    private WorkAreaType type;
    private String dimension;
    private BlockPos minPos;
    private BlockPos maxPos;
    private BlockPos stationPos;
    private boolean areaConfigured = false;
    private final List<BlockPos> linkedChestPositions = new ArrayList<>(); // empty: auto-discover or use linkedChestGroupIds
    private final List<UUID> linkedChestGroupIds = new ArrayList<>();
    private final Map<BlockPos, StoragePlanner.StorageCategory> chestCategoryOverrides = new LinkedHashMap<>();
    private boolean autoSmartSortEnabled = true;
    private FarmCropFilter farmCropFilter = FarmCropFilter.ANY;
    private boolean compostExcessSeeds = true;
    private int maxSeedReservePerType = 64;
    private boolean compostExcessCrops = false;
    private int maxCropStorageCap = 256;
    private boolean smartHydrationEnabled = true;
    private boolean smartHarvestCapEnabled = false;
    private CookItemFilter cookItemFilter = CookItemFilter.ANY;
    private CookItemFilter smeltItemFilter = CookItemFilter.ANY;
    private BlacksmithMaterialFilter blacksmithMaterialFilter = BlacksmithMaterialFilter.DEFAULT;
    private boolean autoRepairEnabled = true;
    private boolean autoCraftQuotasEnabled = true;
    private boolean temperingEnabled = false;
    private TemperingCatalyst temperingCatalyst = TemperingCatalyst.AUTO;
    private boolean barnCaptureEnabled = false;
    private int livestockMaxPerSpecies = 8;
    private boolean harvestMobsEnabled = true;
    private boolean autoCullExcess = false;
    private boolean autoHealAnimals = true;
    private boolean harvestBeehives = true;
    private final Map<String, BarnLivestockRules.BarnMobRule> barnMobRules = new LinkedHashMap<>();
    private boolean forestryReplant = true;
    private boolean compostExcessSaplings = false;
    private int maxSaplingReserve = 64;
    private GuardDutyMode guardDutyMode = GuardDutyMode.GUARD_AREAS;
    private UUID guardEscortTargetId;
    private SupportDutyMode supportDutyMode = SupportDutyMode.COVER_AREAS;
    private UUID supportEscortTargetId;
    private final Map<UUID, GuardDutyMode> guardDutyAssignments = new LinkedHashMap<>();
    private final Map<UUID, UUID> guardEscortAssignments = new LinkedHashMap<>();
    private final Map<UUID, SupportDutyMode> supportDutyAssignments = new LinkedHashMap<>();
    private final Map<UUID, UUID> supportEscortAssignments = new LinkedHashMap<>();
    private int buildingPresetIndex = 0;
    private boolean blueprintConfigured = false;
    private boolean blueprintCompleted = false;
    private BlockPos blueprintOrigin = null;
    private BlockPos blueprintEndPos = null;
    private Direction blueprintFacing = Direction.NORTH;
    private int buildWidth = 5;
    private int buildHeight = 4;
    private int buildDepth = 5;
    private boolean buildRoomSolid = false;
    private String buildBlockId = "";
    private MysticSpellFocus mysticSpellFocus = MysticSpellFocus.AUTO;
    private boolean allowSpecialtyCatalysts = false;
    private FishingLootFilter fishingLootFilter = FishingLootFilter.ALL;
    private boolean harvestFilterEnabled = false;
    private final List<String> harvestFilterRules = new ArrayList<>();
    private ToolSaverMode toolSaverMode = ToolSaverMode.VALUABLE;
    private boolean dropIfNoChest = false;
    private boolean copperBoostEnabled = false;
    private int copperCharge = 0;
    private transient long mysticBloomUntilTick = 0L;
    private transient long lastZoneBloomPulseTick = -100L;

    public WorkArea(UUID id, String name, WorkAreaType type, String dimension, BlockPos a, BlockPos b) {
        this.id = id != null ? id : UUID.randomUUID();
        this.name = (name == null || name.isBlank()) ? type.getDefaultLabel() : name.trim();
        this.type = type != null ? type : WorkAreaType.FARM;
        this.dimension = dimension != null ? dimension : "minecraft:overworld";
        setBounds(a, b);
    }

    public void setBounds(BlockPos a, BlockPos b) {
        BlockPos p1 = a != null ? a : BlockPos.ZERO;
        BlockPos p2 = b != null ? b : p1;
        this.minPos = new BlockPos(
                Math.min(p1.getX(), p2.getX()),
                Math.min(p1.getY(), p2.getY()),
                Math.min(p1.getZ(), p2.getZ())
        );
        this.maxPos = new BlockPos(
                Math.max(p1.getX(), p2.getX()),
                Math.max(p1.getY(), p2.getY()),
                Math.max(p1.getZ(), p2.getZ())
        );
    }

    public UUID getId() { return id; }
    public String getName() { return name; }
    public void setName(String name) {
        if (name != null && !name.isBlank()) {
            this.name = name.trim();
        }
    }
    public WorkAreaType getType() { return type; }
    public void setType(WorkAreaType type) {
        if (type != null) this.type = type;
    }
    public String getDimension() { return dimension; }
    public void setDimension(String dimension) {
        if (dimension != null && !dimension.isBlank()) this.dimension = dimension;
    }
    public BlockPos getMinPos() { return minPos; }
    public BlockPos getMaxPos() { return maxPos; }
    public BlockPos getStationPos() { return stationPos; }
    public void setStationPos(BlockPos stationPos) {
        this.stationPos = stationPos != null ? stationPos.immutable() : null;
    }
    public boolean hasStationPos() { return stationPos != null; }
    public boolean isAreaConfigured() { return areaConfigured; }
    public void setAreaConfigured(boolean areaConfigured) { this.areaConfigured = areaConfigured; }

    public boolean isCopperBoostEnabled() { return copperBoostEnabled; }
    public void setCopperBoostEnabled(boolean copperBoostEnabled) { this.copperBoostEnabled = copperBoostEnabled; }
    public int getCopperCharge() { return copperCharge; }
    public void setCopperCharge(int copperCharge) { this.copperCharge = StationCopperBoostLogic.clampCharge(copperCharge); }
    public void consumeCopperCharge(int amount) {
        if (amount > 0 && copperCharge > 0) {
            this.copperCharge = Math.max(0, this.copperCharge - amount);
        }
    }
    public boolean isCopperBoostActive() { return copperBoostEnabled && copperCharge > 0; }

    public Map<BlockPos, StoragePlanner.StorageCategory> getChestCategoryOverrides() {
        return Collections.unmodifiableMap(chestCategoryOverrides);
    }
    public void setChestCategoryOverride(BlockPos pos, StoragePlanner.StorageCategory category) {
        if (pos == null) return;
        if (category == null) {
            chestCategoryOverrides.remove(pos);
        } else {
            chestCategoryOverrides.put(pos.immutable(), category);
        }
    }
    public void setChestCategoryOverrides(Map<BlockPos, StoragePlanner.StorageCategory> overrides) {
        chestCategoryOverrides.clear();
        if (overrides == null) return;
        for (Map.Entry<BlockPos, StoragePlanner.StorageCategory> e : overrides.entrySet()) {
            if (e.getKey() != null && e.getValue() != null) {
                chestCategoryOverrides.put(e.getKey().immutable(), e.getValue());
            }
        }
    }
    public boolean isAutoSmartSortEnabled() { return autoSmartSortEnabled; }
    public void setAutoSmartSortEnabled(boolean autoSmartSortEnabled) { this.autoSmartSortEnabled = autoSmartSortEnabled; }

    public boolean isCompostExcessSeeds() { return compostExcessSeeds; }
    public void setCompostExcessSeeds(boolean compostExcessSeeds) { this.compostExcessSeeds = compostExcessSeeds; }
    public int getMaxSeedReservePerType() { return maxSeedReservePerType; }
    public void setMaxSeedReservePerType(int maxSeedReservePerType) {
        this.maxSeedReservePerType = Math.max(8, Math.min(2048, maxSeedReservePerType));
    }
    public boolean isCompostExcessCrops() { return compostExcessCrops; }
    public void setCompostExcessCrops(boolean compostExcessCrops) { this.compostExcessCrops = compostExcessCrops; }
    public int getMaxCropStorageCap() { return maxCropStorageCap; }
    public void setMaxCropStorageCap(int maxCropStorageCap) {
        this.maxCropStorageCap = Math.max(16, Math.min(8192, maxCropStorageCap));
    }
    public boolean isSmartHydrationEnabled() { return smartHydrationEnabled; }
    public void setSmartHydrationEnabled(boolean smartHydrationEnabled) { this.smartHydrationEnabled = smartHydrationEnabled; }
    public boolean isSmartHarvestCapEnabled() { return smartHarvestCapEnabled; }
    public void setSmartHarvestCapEnabled(boolean smartHarvestCapEnabled) { this.smartHarvestCapEnabled = smartHarvestCapEnabled; }

    public boolean isAutoRepairEnabled() { return autoRepairEnabled; }
    public void setAutoRepairEnabled(boolean autoRepairEnabled) { this.autoRepairEnabled = autoRepairEnabled; }
    public boolean isAutoCraftQuotasEnabled() { return autoCraftQuotasEnabled; }
    public void setAutoCraftQuotasEnabled(boolean autoCraftQuotasEnabled) { this.autoCraftQuotasEnabled = autoCraftQuotasEnabled; }
    public boolean isTemperingEnabled() { return temperingEnabled; }
    public void setTemperingEnabled(boolean temperingEnabled) { this.temperingEnabled = temperingEnabled; }
    public TemperingCatalyst getTemperingCatalyst() { return temperingCatalyst; }
    public void setTemperingCatalyst(TemperingCatalyst temperingCatalyst) {
        this.temperingCatalyst = temperingCatalyst != null ? temperingCatalyst : TemperingCatalyst.AUTO;
    }

    public int getLivestockMaxPerSpecies() { return livestockMaxPerSpecies; }
    public void setLivestockMaxPerSpecies(int livestockMaxPerSpecies) {
        this.livestockMaxPerSpecies = Math.max(2, Math.min(64, livestockMaxPerSpecies));
    }
    public boolean isHarvestMobsEnabled() { return harvestMobsEnabled; }
    public void setHarvestMobsEnabled(boolean harvestMobsEnabled) { this.harvestMobsEnabled = harvestMobsEnabled; }
    public boolean isAutoCullExcess() { return autoCullExcess; }
    public void setAutoCullExcess(boolean autoCullExcess) { this.autoCullExcess = autoCullExcess; }
    public boolean isAutoHealAnimals() { return autoHealAnimals; }
    public void setAutoHealAnimals(boolean autoHealAnimals) { this.autoHealAnimals = autoHealAnimals; }
    public boolean isHarvestBeehives() { return harvestBeehives; }
    public void setHarvestBeehives(boolean harvestBeehives) { this.harvestBeehives = harvestBeehives; }
    public Map<String, BarnLivestockRules.BarnMobRule> getBarnMobRules() {
        return Collections.unmodifiableMap(barnMobRules);
    }
    public BarnLivestockRules.BarnMobRule getBarnMobRule(String entityId) {
        String key = BarnLivestockRules.normalizeEntityId(entityId);
        if (key.isEmpty()) return BarnLivestockRules.BarnMobRule.DEFAULT;
        return barnMobRules.getOrDefault(key, BarnLivestockRules.BarnMobRule.DEFAULT);
    }
    public void setBarnMobRule(String entityId, BarnLivestockRules.BarnMobRule rule) {
        String key = BarnLivestockRules.normalizeEntityId(entityId);
        if (key.isEmpty()) return;
        if (rule == null || rule.isDefault()) {
            barnMobRules.remove(key);
        } else {
            barnMobRules.put(key, rule);
        }
    }
    public void setBarnMobRules(Map<String, BarnLivestockRules.BarnMobRule> rules) {
        barnMobRules.clear();
        if (rules == null) return;
        for (Map.Entry<String, BarnLivestockRules.BarnMobRule> entry : rules.entrySet()) {
            setBarnMobRule(entry.getKey(), entry.getValue());
        }
    }

    public boolean isForestryReplant() { return forestryReplant; }
    public void setForestryReplant(boolean forestryReplant) { this.forestryReplant = forestryReplant; }
    public boolean isCompostExcessSaplings() { return compostExcessSaplings; }
    public void setCompostExcessSaplings(boolean compostExcessSaplings) { this.compostExcessSaplings = compostExcessSaplings; }
    public int getMaxSaplingReserve() { return maxSaplingReserve; }
    public void setMaxSaplingReserve(int maxSaplingReserve) {
        this.maxSaplingReserve = Math.max(8, Math.min(2048, maxSaplingReserve));
    }

    public GuardDutyMode getGuardDutyMode() { return guardDutyMode; }
    public void setGuardDutyMode(GuardDutyMode guardDutyMode) {
        this.guardDutyMode = guardDutyMode != null ? guardDutyMode : GuardDutyMode.GUARD_AREAS;
    }
    public UUID getGuardEscortTargetId() { return guardEscortTargetId; }
    public void setGuardEscortTargetId(UUID guardEscortTargetId) { this.guardEscortTargetId = guardEscortTargetId; }
    public SupportDutyMode getSupportDutyMode() { return supportDutyMode; }
    public void setSupportDutyMode(SupportDutyMode supportDutyMode) {
        this.supportDutyMode = supportDutyMode != null ? supportDutyMode : SupportDutyMode.COVER_AREAS;
    }
    public UUID getSupportEscortTargetId() { return supportEscortTargetId; }
    public void setSupportEscortTargetId(UUID supportEscortTargetId) { this.supportEscortTargetId = supportEscortTargetId; }

    public GuardDutyMode getGuardDutyFor(UUID earthlingId) {
        if (earthlingId != null && guardDutyAssignments.containsKey(earthlingId)) {
            return guardDutyAssignments.get(earthlingId);
        }
        return guardDutyMode != GuardDutyMode.NONE ? guardDutyMode : GuardDutyMode.GUARD_AREAS;
    }

    public void setGuardDutyFor(UUID earthlingId, GuardDutyMode mode) {
        if (earthlingId == null) return;
        GuardDutyMode normalized = (mode == null || mode == GuardDutyMode.NONE) ? GuardDutyMode.GUARD_AREAS : mode;
        guardDutyAssignments.put(earthlingId, normalized);
        if (normalized != GuardDutyMode.ESCORT_EARTHLING) {
            guardEscortAssignments.remove(earthlingId);
        }
    }

    public UUID getGuardEscortTargetFor(UUID earthlingId) {
        if (earthlingId != null && guardDutyAssignments.containsKey(earthlingId)) {
            return guardEscortAssignments.get(earthlingId);
        }
        return guardEscortTargetId;
    }

    public void setGuardEscortTargetFor(UUID earthlingId, UUID targetId) {
        if (earthlingId == null) return;
        if (targetId == null) {
            guardEscortAssignments.remove(earthlingId);
        } else {
            guardEscortAssignments.put(earthlingId, targetId);
        }
    }

    public SupportDutyMode getSupportDutyFor(UUID earthlingId) {
        if (earthlingId != null && supportDutyAssignments.containsKey(earthlingId)) {
            return supportDutyAssignments.get(earthlingId);
        }
        return supportDutyMode != SupportDutyMode.NONE ? supportDutyMode : SupportDutyMode.COVER_AREAS;
    }

    public void setSupportDutyFor(UUID earthlingId, SupportDutyMode mode) {
        if (earthlingId == null) return;
        SupportDutyMode normalized = (mode == null || mode == SupportDutyMode.NONE) ? SupportDutyMode.COVER_AREAS : mode;
        supportDutyAssignments.put(earthlingId, normalized);
        if (normalized != SupportDutyMode.ESCORT_EARTHLING) {
            supportEscortAssignments.remove(earthlingId);
        }
    }

    public UUID getSupportEscortTargetFor(UUID earthlingId) {
        if (earthlingId != null && supportDutyAssignments.containsKey(earthlingId)) {
            return supportEscortAssignments.get(earthlingId);
        }
        return supportEscortTargetId;
    }

    public void setSupportEscortTargetFor(UUID earthlingId, UUID targetId) {
        if (earthlingId == null) return;
        if (targetId == null) {
            supportEscortAssignments.remove(earthlingId);
        } else {
            supportEscortAssignments.put(earthlingId, targetId);
        }
    }

    public void clearWorkerDispatch(UUID earthlingId) {
        if (earthlingId == null) return;
        guardDutyAssignments.remove(earthlingId);
        guardEscortAssignments.remove(earthlingId);
        supportDutyAssignments.remove(earthlingId);
        supportEscortAssignments.remove(earthlingId);
    }
    public boolean isHarvestFilterEnabled() { return harvestFilterEnabled; }
    public void setHarvestFilterEnabled(boolean harvestFilterEnabled) { this.harvestFilterEnabled = harvestFilterEnabled; }
    public List<String> getHarvestFilterRules() { return Collections.unmodifiableList(harvestFilterRules); }
    public void setHarvestFilterRules(List<String> rules) {
        harvestFilterRules.clear();
        if (rules == null) return;
        Set<String> seen = new LinkedHashSet<>();
        for (String r : rules) {
            if (r != null && !r.isBlank() && seen.add(r.trim())) {
                harvestFilterRules.add(r.trim());
            }
        }
    }
    public ToolSaverMode getToolSaverMode() { return toolSaverMode; }
    public void setToolSaverMode(ToolSaverMode toolSaverMode) {
        this.toolSaverMode = toolSaverMode != null ? toolSaverMode : ToolSaverMode.VALUABLE;
    }
    public boolean isDropIfNoChest() { return dropIfNoChest; }
    public void setDropIfNoChest(boolean dropIfNoChest) { this.dropIfNoChest = dropIfNoChest; }
    public BlockPos getLinkedChestPos() {
        return linkedChestPositions.isEmpty() ? null : linkedChestPositions.get(0);
    }

    public void setLinkedChestPos(BlockPos linkedChestPos) {
        linkedChestPositions.clear();
        if (linkedChestPos != null) {
            linkedChestPositions.add(linkedChestPos.immutable());
        }
    }

    public List<BlockPos> getLinkedChestPositions() {
        return Collections.unmodifiableList(linkedChestPositions);
    }

    public void setLinkedChestPositions(List<BlockPos> positions) {
        linkedChestPositions.clear();
        if (positions == null) return;
        Set<BlockPos> seen = new LinkedHashSet<>();
        for (BlockPos pos : positions) {
            if (pos != null) {
                BlockPos imm = pos.immutable();
                if (seen.add(imm)) {
                    linkedChestPositions.add(imm);
                }
            }
        }
    }

    public boolean addLinkedChestPos(BlockPos pos) {
        if (pos == null) return false;
        BlockPos imm = pos.immutable();
        if (linkedChestPositions.contains(imm)) return false;
        linkedChestPositions.add(imm);
        return true;
    }

    public boolean removeLinkedChestPos(BlockPos pos) {
        if (pos == null) return false;
        return linkedChestPositions.remove(pos);
    }

    public boolean hasLinkedChestPos(BlockPos pos) {
        return pos != null && linkedChestPositions.contains(pos);
    }

    public List<UUID> getLinkedChestGroupIds() {
        return Collections.unmodifiableList(linkedChestGroupIds);
    }

    public void setLinkedChestGroupIds(List<UUID> groupIds) {
        linkedChestGroupIds.clear();
        if (groupIds == null) return;
        Set<UUID> seen = new LinkedHashSet<>();
        for (UUID id : groupIds) {
            if (id != null && seen.add(id)) {
                linkedChestGroupIds.add(id);
            }
        }
    }

    public boolean addLinkedChestGroup(UUID groupId) {
        if (groupId == null || linkedChestGroupIds.contains(groupId)) return false;
        linkedChestGroupIds.add(groupId);
        return true;
    }

    public boolean removeLinkedChestGroup(UUID groupId) {
        return groupId != null && linkedChestGroupIds.remove(groupId);
    }

    public boolean hasLinkedChestGroup(UUID groupId) {
        return groupId != null && linkedChestGroupIds.contains(groupId);
    }
    public FarmCropFilter getFarmCropFilter() { return farmCropFilter; }
    public void setFarmCropFilter(FarmCropFilter filter) {
        this.farmCropFilter = filter != null ? filter : FarmCropFilter.ANY;
    }
    public CookItemFilter getCookItemFilter() { return cookItemFilter; }
    public void setCookItemFilter(CookItemFilter filter) {
        this.cookItemFilter = filter != null ? filter : CookItemFilter.ANY;
    }
    public CookItemFilter getSmeltItemFilter() { return smeltItemFilter; }
    public void setSmeltItemFilter(CookItemFilter filter) {
        this.smeltItemFilter = filter != null ? filter : CookItemFilter.ANY;
    }
    public BlacksmithMaterialFilter getBlacksmithMaterialFilter() { return blacksmithMaterialFilter; }
    public void setBlacksmithMaterialFilter(BlacksmithMaterialFilter filter) {
        this.blacksmithMaterialFilter = filter != null ? filter : BlacksmithMaterialFilter.DEFAULT;
    }
    public boolean isBarnCaptureEnabled() { return barnCaptureEnabled; }
    public void setBarnCaptureEnabled(boolean barnCaptureEnabled) { this.barnCaptureEnabled = barnCaptureEnabled; }
    public int getBuildingPresetIndex() { return buildingPresetIndex; }
    public void setBuildingPresetIndex(int buildingPresetIndex) { this.buildingPresetIndex = Math.max(0, buildingPresetIndex); }
    public boolean isBlueprintConfigured() { return blueprintConfigured; }
    public void setBlueprintConfigured(boolean blueprintConfigured) { this.blueprintConfigured = blueprintConfigured; }
    public boolean isBlueprintCompleted() { return blueprintCompleted; }
    public void setBlueprintCompleted(boolean blueprintCompleted) { this.blueprintCompleted = blueprintCompleted; }
    public BlockPos getBlueprintOrigin() { return blueprintOrigin; }
    public void setBlueprintOrigin(BlockPos blueprintOrigin) {
        this.blueprintOrigin = blueprintOrigin != null ? blueprintOrigin.immutable() : null;
    }
    public BlockPos getBlueprintEndPos() { return blueprintEndPos; }
    public void setBlueprintEndPos(BlockPos blueprintEndPos) {
        this.blueprintEndPos = blueprintEndPos != null ? blueprintEndPos.immutable() : null;
    }
    public Direction getBlueprintFacing() { return blueprintFacing != null ? blueprintFacing : Direction.NORTH; }
    public void setBlueprintFacing(Direction blueprintFacing) {
        this.blueprintFacing = (blueprintFacing != null && blueprintFacing.getAxis().isHorizontal())
                ? blueprintFacing : Direction.NORTH;
    }
    public int getBuildWidth() { return buildWidth; }
    public void setBuildWidth(int buildWidth) { this.buildWidth = Math.max(2, Math.min(15, buildWidth)); }
    public int getBuildHeight() { return buildHeight; }
    public void setBuildHeight(int buildHeight) { this.buildHeight = Math.max(1, Math.min(15, buildHeight)); }
    public int getBuildDepth() { return buildDepth; }
    public void setBuildDepth(int buildDepth) { this.buildDepth = Math.max(2, Math.min(15, buildDepth)); }
    public boolean isBuildRoomSolid() { return buildRoomSolid; }
    public void setBuildRoomSolid(boolean buildRoomSolid) { this.buildRoomSolid = buildRoomSolid; }
    public String getBuildBlockId() { return buildBlockId; }
    public void setBuildBlockId(String buildBlockId) { this.buildBlockId = buildBlockId != null ? buildBlockId : ""; }

    public void populateTaskSettings(TaskSettings target) {
        if (target == null) return;
        target.setBuildingPreset(TaskSettings.BuildingPreset.byIndex(buildingPresetIndex));
        target.setBuildWidth(buildWidth);
        target.setBuildHeight(buildHeight);
        target.setBuildDepth(buildDepth);
        target.setBuildRoomSolid(buildRoomSolid);
        target.setBuildBlockId(buildBlockId);
        target.setWallEndPos(blueprintEndPos);
    }

    public TaskSettings createBlueprintTaskSettings() {
        TaskSettings s = new TaskSettings();
        populateTaskSettings(s);
        return s;
    }
    public MysticSpellFocus getMysticSpellFocus() { return mysticSpellFocus; }
    public void setMysticSpellFocus(MysticSpellFocus focus) {
        this.mysticSpellFocus = focus != null ? focus : MysticSpellFocus.AUTO;
    }
    public boolean isAllowSpecialtyCatalysts() { return allowSpecialtyCatalysts; }
    public void setAllowSpecialtyCatalysts(boolean allowSpecialtyCatalysts) {
        this.allowSpecialtyCatalysts = allowSpecialtyCatalysts;
    }
    public FishingLootFilter getFishingLootFilter() { return fishingLootFilter; }
    public void setFishingLootFilter(FishingLootFilter filter) {
        this.fishingLootFilter = filter != null ? filter : FishingLootFilter.ALL;
    }
    public long getMysticBloomUntilTick() { return mysticBloomUntilTick; }
    public void setMysticBloomUntilTick(long mysticBloomUntilTick) {
        this.mysticBloomUntilTick = Math.max(this.mysticBloomUntilTick, mysticBloomUntilTick);
    }
    public boolean isMysticBloomActive(long gameTime) {
        return mysticBloomUntilTick > gameTime;
    }
    public boolean tryClaimZoneBloomPulse(long gameTime, long intervalTicks) {
        if (!isMysticBloomActive(gameTime)) return false;
        if (gameTime >= lastZoneBloomPulseTick && (gameTime - lastZoneBloomPulseTick) < intervalTicks) {
            return false;
        }
        lastZoneBloomPulseTick = gameTime;
        return true;
    }

    public BlockPos getCenter() {
        return new BlockPos(
                (minPos.getX() + maxPos.getX()) / 2,
                (minPos.getY() + maxPos.getY()) / 2,
                (minPos.getZ() + maxPos.getZ()) / 2
        );
    }

    public int getHorizontalRadiusApprox() {
        int rx = (maxPos.getX() - minPos.getX() + 1) / 2;
        int rz = (maxPos.getZ() - minPos.getZ() + 1) / 2;
        return Math.max(2, Math.max(rx, rz));
    }

    public boolean contains(BlockPos pos) {
        if (pos == null) return false;
        return pos.getX() >= minPos.getX() && pos.getX() <= maxPos.getX()
                && pos.getY() >= minPos.getY() && pos.getY() <= maxPos.getY()
                && pos.getZ() >= minPos.getZ() && pos.getZ() <= maxPos.getZ();
    }

    public boolean containsXZ(int x, int z) {
        return x >= minPos.getX() && x <= maxPos.getX()
                && z >= minPos.getZ() && z <= maxPos.getZ();
    }

    public List<BlockPos> getFootprintCheckPoints() {
        int midY = (minPos.getY() + maxPos.getY()) / 2;
        return List.of(
                new BlockPos(minPos.getX(), midY, minPos.getZ()),
                new BlockPos(maxPos.getX(), midY, minPos.getZ()),
                new BlockPos(minPos.getX(), midY, maxPos.getZ()),
                new BlockPos(maxPos.getX(), midY, maxPos.getZ()),
                getCenter()
        );
    }

    public CompoundTag toNbt() {
        CompoundTag tag = new CompoundTag();
        tag.putUUID("Id", id);
        tag.putString("Name", name);
        tag.putString("Type", type.name());
        tag.putString("Dim", dimension);
        tag.putInt("MinX", minPos.getX());
        tag.putInt("MinY", minPos.getY());
        tag.putInt("MinZ", minPos.getZ());
        tag.putInt("MaxX", maxPos.getX());
        tag.putInt("MaxY", maxPos.getY());
        tag.putInt("MaxZ", maxPos.getZ());
        if (stationPos != null) {
            tag.putInt("StationX", stationPos.getX());
            tag.putInt("StationY", stationPos.getY());
            tag.putInt("StationZ", stationPos.getZ());
        }
        tag.putBoolean("AreaConfigured", areaConfigured);
        if (!chestCategoryOverrides.isEmpty()) {
            ListTag ovList = new ListTag();
            for (Map.Entry<BlockPos, StoragePlanner.StorageCategory> entry : chestCategoryOverrides.entrySet()) {
                CompoundTag ot = new CompoundTag();
                ot.putInt("X", entry.getKey().getX());
                ot.putInt("Y", entry.getKey().getY());
                ot.putInt("Z", entry.getKey().getZ());
                ot.putString("Cat", entry.getValue().name());
                ovList.add(ot);
            }
            tag.put("ChestCategoryOverrides", ovList);
        }
        tag.putBoolean("AutoSmartSort", autoSmartSortEnabled);
        tag.putBoolean("CompostExcessSeeds", compostExcessSeeds);
        tag.putInt("MaxSeedReserve", maxSeedReservePerType);
        tag.putBoolean("CompostExcessCrops", compostExcessCrops);
        tag.putInt("MaxCropStorageCap", maxCropStorageCap);
        tag.putBoolean("SmartHydration", smartHydrationEnabled);
        tag.putBoolean("SmartHarvestCap", smartHarvestCapEnabled);
        tag.putBoolean("AutoRepair", autoRepairEnabled);
        tag.putBoolean("AutoCraftQuotas", autoCraftQuotasEnabled);
        tag.putBoolean("TemperingEnabled", temperingEnabled);
        tag.putString("TemperingCatalyst", temperingCatalyst.name());
        tag.putInt("LivestockMaxPerSpecies", livestockMaxPerSpecies);
        tag.putBoolean("HarvestMobs", harvestMobsEnabled);
        tag.putBoolean("AutoCullExcess", autoCullExcess);
        tag.putBoolean("AutoHealAnimals", autoHealAnimals);
        tag.putBoolean("HarvestBeehives", harvestBeehives);
        if (!barnMobRules.isEmpty()) {
            tag.put("BarnMobRules", BarnLivestockRules.serializeRules(barnMobRules));
        }
        tag.putBoolean("ForestryReplant", forestryReplant);
        tag.putBoolean("CompostExcessSaplings", compostExcessSaplings);
        tag.putInt("MaxSaplingReserve", maxSaplingReserve);
        tag.putString("GuardDutyMode", guardDutyMode.name());
        if (guardEscortTargetId != null) tag.putUUID("GuardEscortTarget", guardEscortTargetId);
        tag.putString("SupportDutyMode", supportDutyMode.name());
        if (supportEscortTargetId != null) tag.putUUID("SupportEscortTarget", supportEscortTargetId);
        if (!guardDutyAssignments.isEmpty()) {
            ListTag guardWorkers = new ListTag();
            for (Map.Entry<UUID, GuardDutyMode> entry : guardDutyAssignments.entrySet()) {
                CompoundTag wt = new CompoundTag();
                wt.putUUID("WorkerId", entry.getKey());
                wt.putString("Mode", entry.getValue().name());
                UUID escortId = guardEscortAssignments.get(entry.getKey());
                if (escortId != null) wt.putUUID("EscortTarget", escortId);
                guardWorkers.add(wt);
            }
            tag.put("GuardWorkerDuties", guardWorkers);
        }
        if (!supportDutyAssignments.isEmpty()) {
            ListTag supportWorkers = new ListTag();
            for (Map.Entry<UUID, SupportDutyMode> entry : supportDutyAssignments.entrySet()) {
                CompoundTag wt = new CompoundTag();
                wt.putUUID("WorkerId", entry.getKey());
                wt.putString("Mode", entry.getValue().name());
                UUID escortId = supportEscortAssignments.get(entry.getKey());
                if (escortId != null) wt.putUUID("EscortTarget", escortId);
                supportWorkers.add(wt);
            }
            tag.put("SupportWorkerDuties", supportWorkers);
        }
        tag.putBoolean("HarvestFilterEnabled", harvestFilterEnabled);
        ListTag hfList = new ListTag();
        for (String rule : harvestFilterRules) {
            hfList.add(StringTag.valueOf(rule));
        }
        tag.put("HarvestFilterRules", hfList);
        tag.putString("ToolSaverMode", toolSaverMode.name());
        tag.putBoolean("DropIfNoChest", dropIfNoChest);
        if (!linkedChestPositions.isEmpty()) {
            BlockPos primary = linkedChestPositions.get(0);
            tag.putInt("ChestX", primary.getX());
            tag.putInt("ChestY", primary.getY());
            tag.putInt("ChestZ", primary.getZ());

            ListTag chestList = new ListTag();
            for (BlockPos pos : linkedChestPositions) {
                CompoundTag pt = new CompoundTag();
                pt.putInt("X", pos.getX());
                pt.putInt("Y", pos.getY());
                pt.putInt("Z", pos.getZ());
                chestList.add(pt);
            }
            tag.put("LinkedChests", chestList);
        }
        if (!linkedChestGroupIds.isEmpty()) {
            ListTag groupList = new ListTag();
            for (UUID gid : linkedChestGroupIds) {
                CompoundTag gt = new CompoundTag();
                gt.putUUID("Id", gid);
                groupList.add(gt);
            }
            tag.put("LinkedChestGroups", groupList);
        }
        tag.put("FarmSeeds", farmCropFilter.toNbtList());
        tag.put("CookItems", cookItemFilter.toNbtList());
        tag.putBoolean("CookFilterBlacklist", cookItemFilter.isBlacklist());
        tag.put("SmeltItems", smeltItemFilter.toNbtList());
        tag.putBoolean("SmeltFilterBlacklist", smeltItemFilter.isBlacklist());
        tag.put("BlacksmithMaterials", blacksmithMaterialFilter.toNbtList());
        String legacyCrop = farmCropFilter.toLegacyNameOrEmpty();
        if (!legacyCrop.isEmpty()) {
            tag.putString("FarmCrop", legacyCrop);
        }
        tag.putBoolean("BarnCapture", barnCaptureEnabled);
        tag.putInt("BuildPreset", buildingPresetIndex);
        tag.putBoolean("BlueprintConfigured", blueprintConfigured);
        tag.putBoolean("BlueprintCompleted", blueprintCompleted);
        if (blueprintOrigin != null) {
            tag.putInt("BpOriginX", blueprintOrigin.getX());
            tag.putInt("BpOriginY", blueprintOrigin.getY());
            tag.putInt("BpOriginZ", blueprintOrigin.getZ());
        }
        if (blueprintEndPos != null) {
            tag.putInt("BpEndX", blueprintEndPos.getX());
            tag.putInt("BpEndY", blueprintEndPos.getY());
            tag.putInt("BpEndZ", blueprintEndPos.getZ());
        }
        tag.putInt("BpFacing", getBlueprintFacing().get3DDataValue());
        tag.putInt("BuildW", buildWidth);
        tag.putInt("BuildH", buildHeight);
        tag.putInt("BuildD", buildDepth);
        tag.putBoolean("BuildRoomSolid", buildRoomSolid);
        if (!buildBlockId.isEmpty()) {
            tag.putString("BuildBlock", buildBlockId);
        }
        tag.putString("MysticSpell", mysticSpellFocus.name());
        tag.putBoolean("AllowMysticCatalysts", allowSpecialtyCatalysts);
        tag.putString("FishingLootFilter", fishingLootFilter.name());
        tag.putBoolean("CopperBoostEnabled", copperBoostEnabled);
        tag.putInt("CopperCharge", copperCharge);
        return tag;
    }

    public static WorkArea fromNbt(CompoundTag tag) {
        UUID id = tag.hasUUID("Id") ? tag.getUUID("Id") : UUID.randomUUID();
        WorkAreaType type = WorkAreaType.byNameOrDefault(tag.getString("Type"), WorkAreaType.FARM);
        String name = tag.getString("Name");
        String dim = tag.contains("Dim") ? tag.getString("Dim") : "minecraft:overworld";
        BlockPos min = new BlockPos(tag.getInt("MinX"), tag.getInt("MinY"), tag.getInt("MinZ"));
        BlockPos max = new BlockPos(tag.getInt("MaxX"), tag.getInt("MaxY"), tag.getInt("MaxZ"));
        WorkArea area = new WorkArea(id, name, type, dim, min, max);
        if (tag.contains("StationX")) {
            area.setStationPos(new BlockPos(tag.getInt("StationX"), tag.getInt("StationY"), tag.getInt("StationZ")));
        }
        if (tag.contains("AreaConfigured")) {
            area.setAreaConfigured(tag.getBoolean("AreaConfigured"));
        }
        if (tag.contains("ChestCategoryOverrides", Tag.TAG_LIST)) {
            ListTag ovList = tag.getList("ChestCategoryOverrides", Tag.TAG_COMPOUND);
            for (int i = 0; i < ovList.size(); i++) {
                CompoundTag ot = ovList.getCompound(i);
                try {
                    StoragePlanner.StorageCategory cat = StoragePlanner.StorageCategory.valueOf(ot.getString("Cat"));
                    area.setChestCategoryOverride(new BlockPos(ot.getInt("X"), ot.getInt("Y"), ot.getInt("Z")), cat);
                } catch (IllegalArgumentException ignored) {}
            }
        }
        if (tag.contains("AutoSmartSort")) area.setAutoSmartSortEnabled(tag.getBoolean("AutoSmartSort"));
        if (tag.contains("CompostExcessSeeds")) area.setCompostExcessSeeds(tag.getBoolean("CompostExcessSeeds"));
        if (tag.contains("MaxSeedReserve")) area.setMaxSeedReservePerType(tag.getInt("MaxSeedReserve"));
        if (tag.contains("CompostExcessCrops")) area.setCompostExcessCrops(tag.getBoolean("CompostExcessCrops"));
        if (tag.contains("MaxCropStorageCap")) area.setMaxCropStorageCap(tag.getInt("MaxCropStorageCap"));
        if (tag.contains("SmartHydration")) area.setSmartHydrationEnabled(tag.getBoolean("SmartHydration"));
        if (tag.contains("SmartHarvestCap")) area.setSmartHarvestCapEnabled(tag.getBoolean("SmartHarvestCap"));
        if (tag.contains("AutoRepair")) area.setAutoRepairEnabled(tag.getBoolean("AutoRepair"));
        if (tag.contains("AutoCraftQuotas")) area.setAutoCraftQuotasEnabled(tag.getBoolean("AutoCraftQuotas"));
        if (tag.contains("TemperingEnabled")) area.setTemperingEnabled(tag.getBoolean("TemperingEnabled"));
        if (tag.contains("TemperingCatalyst")) {
            area.setTemperingCatalyst(TemperingCatalyst.byNameOrDefault(tag.getString("TemperingCatalyst"), TemperingCatalyst.AUTO));
        }
        if (tag.contains("LivestockMaxPerSpecies")) area.setLivestockMaxPerSpecies(tag.getInt("LivestockMaxPerSpecies"));
        if (tag.contains("HarvestMobs")) area.setHarvestMobsEnabled(tag.getBoolean("HarvestMobs"));
        if (tag.contains("AutoCullExcess")) area.setAutoCullExcess(tag.getBoolean("AutoCullExcess"));
        if (tag.contains("AutoHealAnimals")) area.setAutoHealAnimals(tag.getBoolean("AutoHealAnimals"));
        if (tag.contains("HarvestBeehives")) area.setHarvestBeehives(tag.getBoolean("HarvestBeehives"));
        if (tag.contains("BarnMobRules", Tag.TAG_LIST)) {
            area.setBarnMobRules(BarnLivestockRules.deserializeRules(tag.getList("BarnMobRules", Tag.TAG_COMPOUND)));
        }
        if (tag.contains("ForestryReplant")) area.setForestryReplant(tag.getBoolean("ForestryReplant"));
        if (tag.contains("CompostExcessSaplings")) area.setCompostExcessSaplings(tag.getBoolean("CompostExcessSaplings"));
        if (tag.contains("MaxSaplingReserve")) area.setMaxSaplingReserve(tag.getInt("MaxSaplingReserve"));
        if (tag.contains("GuardDutyMode")) {
            area.setGuardDutyMode(GuardDutyMode.byNameOrDefault(tag.getString("GuardDutyMode"), GuardDutyMode.GUARD_AREAS));
        }
        if (tag.hasUUID("GuardEscortTarget")) area.setGuardEscortTargetId(tag.getUUID("GuardEscortTarget"));
        if (tag.contains("SupportDutyMode")) {
            area.setSupportDutyMode(SupportDutyMode.byNameOrDefault(tag.getString("SupportDutyMode"), SupportDutyMode.COVER_AREAS));
        }
        if (tag.hasUUID("SupportEscortTarget")) area.setSupportEscortTargetId(tag.getUUID("SupportEscortTarget"));
        if (tag.contains("GuardWorkerDuties", Tag.TAG_LIST)) {
            ListTag guardWorkers = tag.getList("GuardWorkerDuties", Tag.TAG_COMPOUND);
            for (int i = 0; i < guardWorkers.size(); i++) {
                CompoundTag wt = guardWorkers.getCompound(i);
                if (!wt.hasUUID("WorkerId")) continue;
                UUID workerId = wt.getUUID("WorkerId");
                area.setGuardDutyFor(workerId, GuardDutyMode.byNameOrDefault(wt.getString("Mode"), GuardDutyMode.GUARD_AREAS));
                if (wt.hasUUID("EscortTarget")) {
                    area.setGuardEscortTargetFor(workerId, wt.getUUID("EscortTarget"));
                }
            }
        }
        if (tag.contains("SupportWorkerDuties", Tag.TAG_LIST)) {
            ListTag supportWorkers = tag.getList("SupportWorkerDuties", Tag.TAG_COMPOUND);
            for (int i = 0; i < supportWorkers.size(); i++) {
                CompoundTag wt = supportWorkers.getCompound(i);
                if (!wt.hasUUID("WorkerId")) continue;
                UUID workerId = wt.getUUID("WorkerId");
                area.setSupportDutyFor(workerId, SupportDutyMode.byNameOrDefault(wt.getString("Mode"), SupportDutyMode.COVER_AREAS));
                if (wt.hasUUID("EscortTarget")) {
                    area.setSupportEscortTargetFor(workerId, wt.getUUID("EscortTarget"));
                }
            }
        }
        if (tag.contains("HarvestFilterEnabled")) area.setHarvestFilterEnabled(tag.getBoolean("HarvestFilterEnabled"));
        if (tag.contains("HarvestFilterRules", Tag.TAG_LIST)) {
            ListTag hf = tag.getList("HarvestFilterRules", Tag.TAG_STRING);
            List<String> loadedHf = new ArrayList<>(hf.size());
            for (int i = 0; i < hf.size(); i++) {
                loadedHf.add(hf.getString(i));
            }
            area.setHarvestFilterRules(loadedHf);
        }
        if (tag.contains("ToolSaverMode")) {
            try {
                area.setToolSaverMode(ToolSaverMode.valueOf(tag.getString("ToolSaverMode")));
            } catch (IllegalArgumentException ignored) {}
        }
        if (tag.contains("DropIfNoChest")) area.setDropIfNoChest(tag.getBoolean("DropIfNoChest"));
        if (tag.contains("LinkedChests", Tag.TAG_LIST)) {
            ListTag chestList = tag.getList("LinkedChests", Tag.TAG_COMPOUND);
            List<BlockPos> loaded = new ArrayList<>(chestList.size());
            for (int i = 0; i < chestList.size(); i++) {
                CompoundTag pt = chestList.getCompound(i);
                loaded.add(new BlockPos(pt.getInt("X"), pt.getInt("Y"), pt.getInt("Z")));
            }
            area.setLinkedChestPositions(loaded);
        } else if (tag.contains("ChestX")) {
            area.setLinkedChestPos(new BlockPos(tag.getInt("ChestX"), tag.getInt("ChestY"), tag.getInt("ChestZ")));
        }
        if (tag.contains("LinkedChestGroups", Tag.TAG_LIST)) {
            ListTag groupList = tag.getList("LinkedChestGroups", Tag.TAG_COMPOUND);
            List<UUID> gids = new ArrayList<>(groupList.size());
            for (int i = 0; i < groupList.size(); i++) {
                CompoundTag gt = groupList.getCompound(i);
                if (gt.hasUUID("Id")) {
                    gids.add(gt.getUUID("Id"));
                }
            }
            area.setLinkedChestGroupIds(gids);
        }
        if (tag.contains("FarmSeeds", Tag.TAG_LIST)) {
            area.setFarmCropFilter(FarmCropFilter.fromNbtList(tag.getList("FarmSeeds", Tag.TAG_STRING)));
        } else {
            area.setFarmCropFilter(FarmCropFilter.byNameOrAny(tag.getString("FarmCrop")));
        }
        if (tag.contains("CookItems", Tag.TAG_LIST)) {
            area.setCookItemFilter(CookItemFilter.fromNbtList(
                    tag.getList("CookItems", Tag.TAG_STRING),
                    tag.getBoolean("CookFilterBlacklist")
            ));
        }
        if (tag.contains("SmeltItems", Tag.TAG_LIST)) {
            area.setSmeltItemFilter(CookItemFilter.fromNbtList(
                    tag.getList("SmeltItems", Tag.TAG_STRING),
                    tag.getBoolean("SmeltFilterBlacklist")
            ));
        }
        if (tag.contains("BlacksmithMaterials", Tag.TAG_LIST)) {
            area.setBlacksmithMaterialFilter(BlacksmithMaterialFilter.fromNbtList(
                    tag.getList("BlacksmithMaterials", Tag.TAG_STRING)
            ));
        }
        area.setBarnCaptureEnabled(tag.getBoolean("BarnCapture"));
        area.setBuildingPresetIndex(tag.getInt("BuildPreset"));
        if (tag.contains("BlueprintConfigured")) area.setBlueprintConfigured(tag.getBoolean("BlueprintConfigured"));
        if (tag.contains("BlueprintCompleted")) area.setBlueprintCompleted(tag.getBoolean("BlueprintCompleted"));
        if (tag.contains("BpOriginX")) {
            area.setBlueprintOrigin(new BlockPos(tag.getInt("BpOriginX"), tag.getInt("BpOriginY"), tag.getInt("BpOriginZ")));
        }
        if (tag.contains("BpEndX")) {
            area.setBlueprintEndPos(new BlockPos(tag.getInt("BpEndX"), tag.getInt("BpEndY"), tag.getInt("BpEndZ")));
        }
        if (tag.contains("BpFacing")) {
            area.setBlueprintFacing(Direction.from3DDataValue(tag.getInt("BpFacing")));
        }
        if (tag.contains("BuildW")) area.setBuildWidth(tag.getInt("BuildW"));
        if (tag.contains("BuildH")) area.setBuildHeight(tag.getInt("BuildH"));
        if (tag.contains("BuildD")) area.setBuildDepth(tag.getInt("BuildD"));
        area.setBuildRoomSolid(tag.getBoolean("BuildRoomSolid"));
        if (tag.contains("BuildBlock")) area.setBuildBlockId(tag.getString("BuildBlock"));
        if (tag.contains("MysticSpell")) {
            area.setMysticSpellFocus(MysticSpellFocus.byNameOrDefault(tag.getString("MysticSpell"), MysticSpellFocus.AUTO));
        }
        area.setAllowSpecialtyCatalysts(tag.getBoolean("AllowMysticCatalysts"));
        if (tag.contains("FishingLootFilter")) {
            area.setFishingLootFilter(FishingLootFilter.byNameOrDefault(tag.getString("FishingLootFilter"), FishingLootFilter.ALL));
        }
        if (tag.contains("CopperBoostEnabled")) area.setCopperBoostEnabled(tag.getBoolean("CopperBoostEnabled"));
        if (tag.contains("CopperCharge")) area.setCopperCharge(tag.getInt("CopperCharge"));
        return area;
    }
}

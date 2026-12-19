package com.greenmine.hearthling.earthling.task;

import com.greenmine.hearthling.settlement.BlacksmithMaterialFilter;
import com.greenmine.hearthling.settlement.CookItemFilter;
import com.greenmine.hearthling.settlement.MysticSpellFocus;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;

import java.util.ArrayList;
import java.util.List;

/**
 * Serializable task configuration for an Earthling across Mine, Make a Way, Make a Stair, and Build modes.
 */
public final class TaskSettings {
    public enum MineMode {
        XRAY_ORES("mine_mode.hearthling.xray_ores"),
        TARGET_VEIN("mine_mode.hearthling.target_vein"),
        QUARRY_BOX("mine_mode.hearthling.quarry_box");

        private final String translationKey;
        MineMode(String translationKey) { this.translationKey = translationKey; }
        public String getTranslationKey() { return translationKey; }
        public static MineMode byIndex(int i) {
            MineMode[] vals = values();
            return (i < 0 || i >= vals.length) ? XRAY_ORES : vals[i];
        }
    }

    public enum WayMode {
        CORRIDOR("way_mode.hearthling.corridor"),
        POINT_TO_POINT("way_mode.hearthling.point_to_point");

        private final String translationKey;
        WayMode(String translationKey) { this.translationKey = translationKey; }
        public String getTranslationKey() { return translationKey; }
        public static WayMode byIndex(int i) {
            WayMode[] vals = values();
            return (i < 0 || i >= vals.length) ? CORRIDOR : vals[i];
        }
    }

    public enum StairDirection {
        DOWN("stair_dir.hearthling.down"),
        UP("stair_dir.hearthling.up");

        private final String translationKey;
        StairDirection(String translationKey) { this.translationKey = translationKey; }
        public String getTranslationKey() { return translationKey; }
        public static StairDirection byIndex(int i) {
            StairDirection[] vals = values();
            return (i < 0 || i >= vals.length) ? DOWN : vals[i];
        }
    }

    public enum BuildingPreset {
        SMALL_SHELTER("build.hearthling.small_shelter"),
        MINING_OUTPOST("build.hearthling.mining_outpost"),
        WATCHTOWER("build.hearthling.watchtower"),
        WALL("build.hearthling.wall"),
        PLATFORM("build.hearthling.platform"),
        CUSTOM_ROOM("build.hearthling.custom_room");

        private final String translationKey;
        BuildingPreset(String translationKey) { this.translationKey = translationKey; }
        public String getTranslationKey() { return translationKey; }
        public static BuildingPreset byIndex(int i) {
            BuildingPreset[] vals = values();
            return (i < 0 || i >= vals.length) ? SMALL_SHELTER : vals[i];
        }
    }

    private EarthlingTaskMode mode = EarthlingTaskMode.IDLE_FOLLOW;
    private boolean taskRunning = false;

    // Mine settings
    private MineMode mineMode = MineMode.XRAY_ORES;
    private int mineRadius = 18;
    private int quarryWidth = 5;
    private int quarryHeight = 4;
    private int quarryDepth = 5;
    private String targetVeinBlockId = "";
    private List<String> xrayTargetRules = new ArrayList<>();

    // Way settings
    private WayMode wayMode = WayMode.CORRIDOR;
    private int wayWidth = 2;
    private int wayHeight = 3;
    private int wayLength = 24;
    private boolean placeTorches = true;
    private boolean hasSecondaryPoint = false;
    private int secondaryX, secondaryY, secondaryZ;

    // Stair settings
    private StairDirection stairDirection = StairDirection.DOWN;
    private int stairWidth = 1;
    private int stairSteps = 20;
    private boolean useTargetY = false;
    private int stairTargetY = -58;

    // Building settings
    private BuildingPreset buildingPreset = BuildingPreset.SMALL_SHELTER;
    private int buildWidth = 5;
    private int buildHeight = 4;
    private int buildDepth = 5;
    private String buildBlockId = "";
    private boolean buildRoomSolid = false;
    private boolean hasWallEnd = false;
    private int wallEndX, wallEndY, wallEndZ;

    // General harvest option (default false: requires Linked Chest)
    private boolean dropIfNoChest = false;
    private boolean harvestFilterEnabled = false;
    private List<String> harvestFilterRules = new ArrayList<>();
    private ToolSaverMode toolSaverMode = ToolSaverMode.VALUABLE;
    private DietMode dietMode = DietMode.COOKED_ONLY;

    // Base Sim / Automation settings
    private int baseRadius = 16;
    private boolean simEnableFarm = true;
    private boolean simEnableCook = true;
    private boolean simEnableLivestock = true;
    private boolean simEnableCapture = false;
    private boolean farmAutoTill = false;
    private boolean farmUseBoneMeal = true;
    private boolean cookAllowNonFood = false;
    private CookItemFilter cookItemFilter = CookItemFilter.ANY;
    private boolean simEnableBlacksmith = false;
    private CookItemFilter smeltItemFilter = CookItemFilter.ANY;
    private BlacksmithMaterialFilter blacksmithMaterialFilter = BlacksmithMaterialFilter.DEFAULT;
    private int livestockMaxPerSpecies = 10;
    private boolean livestockCullExcess = false;
    private int livestockCullAbove = 4;
    private boolean captureReleaseAtPen = true;
    private boolean capturePassive = true;
    private boolean captureNeutral = false;
    private boolean captureHostile = false;
    private List<String> captureEntityFilter = new ArrayList<>();

    // Storage Management settings
    private boolean simEnableStorage = true;
    private boolean storageConsolidate = true;
    private boolean storageCollectWorkChests = true;
    private boolean storagePickUpDrops = true;

    // Mystic Support settings
    private MysticSpellFocus mysticSpellFocus = MysticSpellFocus.AUTO;
    private boolean allowMysticCatalysts = false;
    private boolean copperDrillEnabled = false;

    public void clampValues() {
        mineRadius = Math.max(4, Math.min(48, mineRadius));
        quarryWidth = Math.max(1, Math.min(16, quarryWidth));
        quarryHeight = Math.max(1, Math.min(16, quarryHeight));
        quarryDepth = Math.max(1, Math.min(32, quarryDepth));
        wayWidth = Math.max(1, Math.min(5, wayWidth));
        wayHeight = Math.max(2, Math.min(5, wayHeight));
        wayLength = Math.max(2, Math.min(128, wayLength));
        stairWidth = Math.max(1, Math.min(3, stairWidth));
        stairSteps = Math.max(1, Math.min(128, stairSteps));
        stairTargetY = Math.max(-64, Math.min(319, stairTargetY));
        buildWidth = Math.max(2, Math.min(15, buildWidth));
        buildHeight = Math.max(1, Math.min(15, buildHeight));
        buildDepth = Math.max(2, Math.min(15, buildDepth));
        if (buildBlockId == null) buildBlockId = "";
        if (targetVeinBlockId == null) targetVeinBlockId = "";
        if (xrayTargetRules == null) xrayTargetRules = new ArrayList<>();
        if (harvestFilterRules == null) harvestFilterRules = new ArrayList<>();
        baseRadius = Math.max(4, Math.min(32, baseRadius));
        livestockMaxPerSpecies = Math.max(2, Math.min(32, livestockMaxPerSpecies));
        livestockCullAbove = Math.max(2, Math.min(32, livestockCullAbove));
        if (captureEntityFilter == null) captureEntityFilter = new ArrayList<>();
        if (cookItemFilter == null) cookItemFilter = CookItemFilter.ANY;
        if (smeltItemFilter == null) smeltItemFilter = CookItemFilter.ANY;
        if (blacksmithMaterialFilter == null) blacksmithMaterialFilter = BlacksmithMaterialFilter.DEFAULT;
        if (toolSaverMode == null) toolSaverMode = ToolSaverMode.VALUABLE;
        if (dietMode == null) dietMode = DietMode.COOKED_ONLY;
    }

    public TaskSettings copy() {
        TaskSettings c = new TaskSettings();
        c.fromTag(this.toTag());
        return c;
    }

    public CompoundTag toTag() {
        clampValues();
        CompoundTag tag = new CompoundTag();
        tag.putInt("Mode", mode.ordinal());
        tag.putBoolean("Running", taskRunning);

        tag.putInt("MineMode", mineMode.ordinal());
        tag.putInt("MineRadius", mineRadius);
        tag.putInt("QuarryW", quarryWidth);
        tag.putInt("QuarryH", quarryHeight);
        tag.putInt("QuarryD", quarryDepth);
        tag.putString("TargetVeinBlock", targetVeinBlockId);
        ListTag rulesTag = new ListTag();
        for (String rule : xrayTargetRules) {
            if (rule != null && !rule.isBlank()) {
                rulesTag.add(StringTag.valueOf(rule));
            }
        }
        tag.put("XRayRules", rulesTag);

        tag.putInt("WayMode", wayMode.ordinal());
        tag.putInt("WayW", wayWidth);
        tag.putInt("WayH", wayHeight);
        tag.putInt("WayL", wayLength);
        tag.putBoolean("PlaceTorches", placeTorches);
        tag.putBoolean("HasSecPt", hasSecondaryPoint);
        tag.putInt("SecX", secondaryX);
        tag.putInt("SecY", secondaryY);
        tag.putInt("SecZ", secondaryZ);

        tag.putInt("StairDir", stairDirection.ordinal());
        tag.putInt("StairW", stairWidth);
        tag.putInt("StairSteps", stairSteps);
        tag.putBoolean("UseTargetY", useTargetY);
        tag.putInt("StairTargetY", stairTargetY);

        tag.putInt("BuildPreset", buildingPreset.ordinal());
        tag.putInt("BuildW", buildWidth);
        tag.putInt("BuildH", buildHeight);
        tag.putInt("BuildD", buildDepth);
        tag.putString("BuildBlock", buildBlockId);
        tag.putBoolean("BuildRoomSolid", buildRoomSolid);
        tag.putBoolean("HasWallEnd", hasWallEnd);
        tag.putInt("WallEndX", wallEndX);
        tag.putInt("WallEndY", wallEndY);
        tag.putInt("WallEndZ", wallEndZ);

        tag.putBoolean("DropIfNoChest", dropIfNoChest);
        tag.putBoolean("HarvestFilterEnabled", harvestFilterEnabled);
        ListTag filterTag = new ListTag();
        for (String rule : harvestFilterRules) {
            if (rule != null && !rule.isBlank()) {
                filterTag.add(StringTag.valueOf(rule));
            }
        }
        tag.put("HarvestFilterRules", filterTag);
        tag.putInt("ToolSaverMode", toolSaverMode.ordinal());
        tag.putInt("DietMode", dietMode.ordinal());

        tag.putInt("BaseRadius", baseRadius);
        tag.putBoolean("SimEnableFarm", simEnableFarm);
        tag.putBoolean("SimEnableCook", simEnableCook);
        tag.putBoolean("SimEnableLivestock", simEnableLivestock);
        tag.putBoolean("SimEnableCapture", simEnableCapture);
        tag.putBoolean("FarmAutoTill", farmAutoTill);
        tag.putBoolean("FarmUseBoneMeal", farmUseBoneMeal);
        tag.putBoolean("CookAllowNonFood", cookAllowNonFood);
        tag.put("CookItemFilter", cookItemFilter.toNbtList());
        tag.putBoolean("CookFilterBlacklist", cookItemFilter.isBlacklist());
        tag.putBoolean("SimEnableBlacksmith", simEnableBlacksmith);
        tag.put("SmeltItemFilter", smeltItemFilter.toNbtList());
        tag.putBoolean("SmeltFilterBlacklist", smeltItemFilter.isBlacklist());
        tag.put("BlacksmithMaterials", blacksmithMaterialFilter.toNbtList());
        tag.putInt("LivestockMaxPerSpecies", livestockMaxPerSpecies);
        tag.putBoolean("LivestockCullExcess", livestockCullExcess);
        tag.putInt("LivestockCullAbove", livestockCullAbove);
        tag.putBoolean("CaptureReleaseAtPen", captureReleaseAtPen);
        tag.putBoolean("CapturePassive", capturePassive);
        tag.putBoolean("CaptureNeutral", captureNeutral);
        tag.putBoolean("CaptureHostile", captureHostile);
        ListTag captureFilterTag = new ListTag();
        for (String rule : captureEntityFilter) {
            if (rule != null && !rule.isBlank()) {
                captureFilterTag.add(StringTag.valueOf(rule));
            }
        }
        tag.put("CaptureEntityFilter", captureFilterTag);

        tag.putBoolean("SimEnableStorage", simEnableStorage);
        tag.putBoolean("StorageConsolidate", storageConsolidate);
        tag.putBoolean("StorageCollectWorkChests", storageCollectWorkChests);
        tag.putBoolean("StoragePickUpDrops", storagePickUpDrops);
        tag.putString("MysticSpellFocus", mysticSpellFocus.name());
        tag.putBoolean("AllowMysticCatalysts", allowMysticCatalysts);
        tag.putBoolean("CopperDrill", copperDrillEnabled);
        return tag;
    }

    public void fromTag(CompoundTag tag) {
        if (tag == null) return;
        if (tag.contains("Mode")) mode = EarthlingTaskMode.byIndex(tag.getInt("Mode"));
        taskRunning = tag.getBoolean("Running");

        if (tag.contains("MineMode")) mineMode = MineMode.byIndex(tag.getInt("MineMode"));
        if (tag.contains("MineRadius")) mineRadius = tag.getInt("MineRadius");
        if (tag.contains("QuarryW")) quarryWidth = tag.getInt("QuarryW");
        if (tag.contains("QuarryH")) quarryHeight = tag.getInt("QuarryH");
        if (tag.contains("QuarryD")) quarryDepth = tag.getInt("QuarryD");
        targetVeinBlockId = tag.getString("TargetVeinBlock");
        xrayTargetRules = new ArrayList<>();
        if (tag.contains("XRayRules", Tag.TAG_LIST)) {
            ListTag list = tag.getList("XRayRules", Tag.TAG_STRING);
            for (int i = 0; i < list.size(); i++) {
                xrayTargetRules.add(list.getString(i));
            }
        }

        if (tag.contains("WayMode")) wayMode = WayMode.byIndex(tag.getInt("WayMode"));
        if (tag.contains("WayW")) wayWidth = tag.getInt("WayW");
        if (tag.contains("WayH")) wayHeight = tag.getInt("WayH");
        if (tag.contains("WayL")) wayLength = tag.getInt("WayL");
        if (tag.contains("PlaceTorches")) placeTorches = tag.getBoolean("PlaceTorches");
        hasSecondaryPoint = tag.getBoolean("HasSecPt");
        secondaryX = tag.getInt("SecX");
        secondaryY = tag.getInt("SecY");
        secondaryZ = tag.getInt("SecZ");

        if (tag.contains("StairDir")) stairDirection = StairDirection.byIndex(tag.getInt("StairDir"));
        if (tag.contains("StairW")) stairWidth = tag.getInt("StairW");
        if (tag.contains("StairSteps")) stairSteps = tag.getInt("StairSteps");
        useTargetY = tag.getBoolean("UseTargetY");
        if (tag.contains("StairTargetY")) stairTargetY = tag.getInt("StairTargetY");

        if (tag.contains("BuildPreset")) buildingPreset = BuildingPreset.byIndex(tag.getInt("BuildPreset"));
        if (tag.contains("BuildW")) buildWidth = tag.getInt("BuildW");
        if (tag.contains("BuildH")) buildHeight = tag.getInt("BuildH");
        if (tag.contains("BuildD")) buildDepth = tag.getInt("BuildD");
        buildBlockId = tag.getString("BuildBlock");
        buildRoomSolid = tag.getBoolean("BuildRoomSolid");
        hasWallEnd = tag.getBoolean("HasWallEnd");
        wallEndX = tag.getInt("WallEndX");
        wallEndY = tag.getInt("WallEndY");
        wallEndZ = tag.getInt("WallEndZ");

        dropIfNoChest = tag.getBoolean("DropIfNoChest");
        harvestFilterEnabled = tag.getBoolean("HarvestFilterEnabled");
        harvestFilterRules = new ArrayList<>();
        if (tag.contains("HarvestFilterRules", Tag.TAG_LIST)) {
            ListTag list = tag.getList("HarvestFilterRules", Tag.TAG_STRING);
            for (int i = 0; i < list.size(); i++) {
                String s = list.getString(i);
                if (s != null && !s.isBlank()) {
                    harvestFilterRules.add(s);
                }
            }
        }

        if (tag.contains("ToolSaverMode")) {
            toolSaverMode = ToolSaverMode.byIndex(tag.getInt("ToolSaverMode"));
        } else {
            toolSaverMode = ToolSaverMode.VALUABLE;
        }
        if (tag.contains("DietMode")) {
            dietMode = DietMode.byIndex(tag.getInt("DietMode"));
        } else {
            dietMode = DietMode.COOKED_ONLY;
        }

        if (tag.contains("BaseRadius")) baseRadius = tag.getInt("BaseRadius");
        if (tag.contains("SimEnableFarm")) simEnableFarm = tag.getBoolean("SimEnableFarm");
        if (tag.contains("SimEnableCook")) simEnableCook = tag.getBoolean("SimEnableCook");
        if (tag.contains("SimEnableLivestock")) simEnableLivestock = tag.getBoolean("SimEnableLivestock");
        if (tag.contains("SimEnableCapture")) simEnableCapture = tag.getBoolean("SimEnableCapture");
        if (tag.contains("FarmAutoTill")) farmAutoTill = tag.getBoolean("FarmAutoTill");
        if (tag.contains("FarmUseBoneMeal")) farmUseBoneMeal = tag.getBoolean("FarmUseBoneMeal");
        if (tag.contains("CookAllowNonFood")) cookAllowNonFood = tag.getBoolean("CookAllowNonFood");
        if (tag.contains("CookItemFilter", Tag.TAG_LIST)) {
            cookItemFilter = CookItemFilter.fromNbtList(
                    tag.getList("CookItemFilter", Tag.TAG_STRING),
                    tag.getBoolean("CookFilterBlacklist")
            );
        } else {
            cookItemFilter = CookItemFilter.ANY;
        }
        simEnableBlacksmith = tag.getBoolean("SimEnableBlacksmith");
        if (tag.contains("SmeltItemFilter", Tag.TAG_LIST)) {
            smeltItemFilter = CookItemFilter.fromNbtList(
                    tag.getList("SmeltItemFilter", Tag.TAG_STRING),
                    tag.getBoolean("SmeltFilterBlacklist")
            );
        } else {
            smeltItemFilter = CookItemFilter.ANY;
        }
        if (tag.contains("BlacksmithMaterials", Tag.TAG_LIST)) {
            blacksmithMaterialFilter = BlacksmithMaterialFilter.fromNbtList(
                    tag.getList("BlacksmithMaterials", Tag.TAG_STRING)
            );
        } else {
            blacksmithMaterialFilter = BlacksmithMaterialFilter.DEFAULT;
        }
        if (tag.contains("LivestockMaxPerSpecies")) livestockMaxPerSpecies = tag.getInt("LivestockMaxPerSpecies");
        if (tag.contains("LivestockCullExcess")) livestockCullExcess = tag.getBoolean("LivestockCullExcess");
        if (tag.contains("LivestockCullAbove")) livestockCullAbove = tag.getInt("LivestockCullAbove");
        if (tag.contains("CaptureReleaseAtPen")) captureReleaseAtPen = tag.getBoolean("CaptureReleaseAtPen");
        if (tag.contains("CapturePassive")) capturePassive = tag.getBoolean("CapturePassive");
        if (tag.contains("CaptureNeutral")) captureNeutral = tag.getBoolean("CaptureNeutral");
        if (tag.contains("CaptureHostile")) captureHostile = tag.getBoolean("CaptureHostile");
        captureEntityFilter = new ArrayList<>();
        if (tag.contains("CaptureEntityFilter", Tag.TAG_LIST)) {
            ListTag list = tag.getList("CaptureEntityFilter", Tag.TAG_STRING);
            for (int i = 0; i < list.size(); i++) {
                String s = list.getString(i);
                if (s != null && !s.isBlank()) {
                    captureEntityFilter.add(s);
                }
            }
        }
        simEnableStorage = !tag.contains("SimEnableStorage") || tag.getBoolean("SimEnableStorage");
        storageConsolidate = !tag.contains("StorageConsolidate") || tag.getBoolean("StorageConsolidate");
        storageCollectWorkChests = !tag.contains("StorageCollectWorkChests") || tag.getBoolean("StorageCollectWorkChests");
        storagePickUpDrops = !tag.contains("StoragePickUpDrops") || tag.getBoolean("StoragePickUpDrops");
        if (tag.contains("MysticSpellFocus")) {
            mysticSpellFocus = MysticSpellFocus.byNameOrDefault(tag.getString("MysticSpellFocus"), MysticSpellFocus.AUTO);
        }
        allowMysticCatalysts = tag.getBoolean("AllowMysticCatalysts");
        copperDrillEnabled = tag.getBoolean("CopperDrill");
        clampValues();
    }

    public void toBytes(FriendlyByteBuf buf) {
        buf.writeNbt(toTag());
    }

    public static TaskSettings fromBytes(FriendlyByteBuf buf) {
        TaskSettings s = new TaskSettings();
        s.fromTag(buf.readNbt());
        return s;
    }

    public EarthlingTaskMode getMode() { return mode; }
    public void setMode(EarthlingTaskMode mode) { this.mode = mode == null ? EarthlingTaskMode.IDLE_FOLLOW : mode; }

    public boolean isTaskRunning() { return taskRunning; }
    public void setTaskRunning(boolean taskRunning) { this.taskRunning = taskRunning; }

    public MineMode getMineMode() { return mineMode; }
    public void setMineMode(MineMode mineMode) { this.mineMode = mineMode == null ? MineMode.XRAY_ORES : mineMode; }

    public int getMineRadius() { return mineRadius; }
    public void setMineRadius(int mineRadius) { this.mineRadius = mineRadius; }

    public int getQuarryWidth() { return quarryWidth; }
    public void setQuarryWidth(int quarryWidth) { this.quarryWidth = quarryWidth; }

    public int getQuarryHeight() { return quarryHeight; }
    public void setQuarryHeight(int quarryHeight) { this.quarryHeight = quarryHeight; }

    public int getQuarryDepth() { return quarryDepth; }
    public void setQuarryDepth(int quarryDepth) { this.quarryDepth = quarryDepth; }

    public String getTargetVeinBlockId() { return targetVeinBlockId; }
    public void setTargetVeinBlockId(String targetVeinBlockId) { this.targetVeinBlockId = targetVeinBlockId == null ? "" : targetVeinBlockId; }

    public List<String> getXrayTargetRules() { return xrayTargetRules; }
    public void setXrayTargetRules(List<String> xrayTargetRules) {
        this.xrayTargetRules = xrayTargetRules == null ? new ArrayList<>() : new ArrayList<>(xrayTargetRules);
    }

    public WayMode getWayMode() { return wayMode; }
    public void setWayMode(WayMode wayMode) { this.wayMode = wayMode == null ? WayMode.CORRIDOR : wayMode; }

    public int getWayWidth() { return wayWidth; }
    public void setWayWidth(int wayWidth) { this.wayWidth = wayWidth; }

    public int getWayHeight() { return wayHeight; }
    public void setWayHeight(int wayHeight) { this.wayHeight = wayHeight; }

    public int getWayLength() { return wayLength; }
    public void setWayLength(int wayLength) { this.wayLength = wayLength; }

    public boolean isPlaceTorches() { return placeTorches; }
    public void setPlaceTorches(boolean placeTorches) { this.placeTorches = placeTorches; }

    public boolean hasSecondaryPoint() { return hasSecondaryPoint; }
    public void setSecondaryPoint(int x, int y, int z) {
        this.hasSecondaryPoint = true;
        this.secondaryX = x;
        this.secondaryY = y;
        this.secondaryZ = z;
    }
    public void clearSecondaryPoint() { this.hasSecondaryPoint = false; }
    public int getSecondaryX() { return secondaryX; }
    public int getSecondaryY() { return secondaryY; }
    public int getSecondaryZ() { return secondaryZ; }

    public StairDirection getStairDirection() { return stairDirection; }
    public void setStairDirection(StairDirection stairDirection) { this.stairDirection = stairDirection == null ? StairDirection.DOWN : stairDirection; }

    public int getStairWidth() { return stairWidth; }
    public void setStairWidth(int stairWidth) { this.stairWidth = stairWidth; }

    public int getStairSteps() { return stairSteps; }
    public void setStairSteps(int stairSteps) { this.stairSteps = stairSteps; }

    public boolean isUseTargetY() { return useTargetY; }
    public void setUseTargetY(boolean useTargetY) { this.useTargetY = useTargetY; }

    public int getStairTargetY() { return stairTargetY; }
    public void setStairTargetY(int stairTargetY) { this.stairTargetY = stairTargetY; }

    public BuildingPreset getBuildingPreset() { return buildingPreset; }
    public void setBuildingPreset(BuildingPreset buildingPreset) { this.buildingPreset = buildingPreset == null ? BuildingPreset.SMALL_SHELTER : buildingPreset; }

    public int getBuildWidth() { return buildWidth; }
    public void setBuildWidth(int buildWidth) { this.buildWidth = buildWidth; }

    public int getBuildHeight() { return buildHeight; }
    public void setBuildHeight(int buildHeight) { this.buildHeight = buildHeight; }

    public int getBuildDepth() { return buildDepth; }
    public void setBuildDepth(int buildDepth) { this.buildDepth = buildDepth; }

    public String getBuildBlockId() { return buildBlockId; }
    public void setBuildBlockId(String buildBlockId) { this.buildBlockId = buildBlockId == null ? "" : buildBlockId; }

    public boolean isBuildRoomSolid() { return buildRoomSolid; }
    public void setBuildRoomSolid(boolean buildRoomSolid) { this.buildRoomSolid = buildRoomSolid; }

    public boolean hasWallEnd() { return hasWallEnd; }
    public BlockPos getWallEndPos() { return hasWallEnd ? new BlockPos(wallEndX, wallEndY, wallEndZ) : null; }
    public void setWallEndPos(BlockPos pos) {
        if (pos == null) {
            this.hasWallEnd = false;
            this.wallEndX = 0;
            this.wallEndY = 0;
            this.wallEndZ = 0;
        } else {
            this.hasWallEnd = true;
            this.wallEndX = pos.getX();
            this.wallEndY = pos.getY();
            this.wallEndZ = pos.getZ();
        }
    }

    public boolean isDropIfNoChest() { return dropIfNoChest; }
    public void setDropIfNoChest(boolean dropIfNoChest) { this.dropIfNoChest = dropIfNoChest; }

    public boolean isHarvestFilterEnabled() { return harvestFilterEnabled; }
    public void setHarvestFilterEnabled(boolean harvestFilterEnabled) { this.harvestFilterEnabled = harvestFilterEnabled; }

    public List<String> getHarvestFilterRules() { return harvestFilterRules; }
    public void setHarvestFilterRules(List<String> harvestFilterRules) {
        this.harvestFilterRules = harvestFilterRules == null ? new ArrayList<>() : new ArrayList<>(harvestFilterRules);
    }

    public int getBaseRadius() { return baseRadius; }
    public void setBaseRadius(int baseRadius) { this.baseRadius = baseRadius; }

    public boolean isSimEnableFarm() { return simEnableFarm; }
    public void setSimEnableFarm(boolean simEnableFarm) { this.simEnableFarm = simEnableFarm; }

    public boolean isSimEnableCook() { return simEnableCook; }
    public void setSimEnableCook(boolean simEnableCook) { this.simEnableCook = simEnableCook; }

    public boolean isSimEnableLivestock() { return simEnableLivestock; }
    public void setSimEnableLivestock(boolean simEnableLivestock) { this.simEnableLivestock = simEnableLivestock; }

    public boolean isSimEnableCapture() { return simEnableCapture; }
    public void setSimEnableCapture(boolean simEnableCapture) { this.simEnableCapture = simEnableCapture; }

    public boolean isFarmAutoTill() { return farmAutoTill; }
    public void setFarmAutoTill(boolean farmAutoTill) { this.farmAutoTill = farmAutoTill; }

    public boolean isFarmUseBoneMeal() { return farmUseBoneMeal; }
    public void setFarmUseBoneMeal(boolean farmUseBoneMeal) { this.farmUseBoneMeal = farmUseBoneMeal; }

    public boolean isCookAllowNonFood() { return cookAllowNonFood; }
    public void setCookAllowNonFood(boolean cookAllowNonFood) { this.cookAllowNonFood = cookAllowNonFood; }

    public CookItemFilter getCookItemFilter() { return cookItemFilter; }
    public void setCookItemFilter(CookItemFilter cookItemFilter) {
        this.cookItemFilter = cookItemFilter != null ? cookItemFilter : CookItemFilter.ANY;
    }

    public boolean isSimEnableBlacksmith() { return simEnableBlacksmith; }
    public void setSimEnableBlacksmith(boolean simEnableBlacksmith) { this.simEnableBlacksmith = simEnableBlacksmith; }

    public CookItemFilter getSmeltItemFilter() { return smeltItemFilter; }
    public void setSmeltItemFilter(CookItemFilter smeltItemFilter) {
        this.smeltItemFilter = smeltItemFilter != null ? smeltItemFilter : CookItemFilter.ANY;
    }

    public BlacksmithMaterialFilter getBlacksmithMaterialFilter() { return blacksmithMaterialFilter; }
    public void setBlacksmithMaterialFilter(BlacksmithMaterialFilter blacksmithMaterialFilter) {
        this.blacksmithMaterialFilter = blacksmithMaterialFilter != null
                ? blacksmithMaterialFilter
                : BlacksmithMaterialFilter.DEFAULT;
    }

    public int getLivestockMaxPerSpecies() { return livestockMaxPerSpecies; }
    public void setLivestockMaxPerSpecies(int livestockMaxPerSpecies) { this.livestockMaxPerSpecies = livestockMaxPerSpecies; }

    public boolean isLivestockCullExcess() { return livestockCullExcess; }
    public void setLivestockCullExcess(boolean livestockCullExcess) { this.livestockCullExcess = livestockCullExcess; }

    public int getLivestockCullAbove() { return livestockCullAbove; }
    public void setLivestockCullAbove(int livestockCullAbove) { this.livestockCullAbove = livestockCullAbove; }

    public boolean isCaptureReleaseAtPen() { return captureReleaseAtPen; }
    public void setCaptureReleaseAtPen(boolean captureReleaseAtPen) { this.captureReleaseAtPen = captureReleaseAtPen; }

    public boolean isCapturePassive() { return capturePassive; }
    public void setCapturePassive(boolean capturePassive) { this.capturePassive = capturePassive; }

    public boolean isCaptureNeutral() { return captureNeutral; }
    public void setCaptureNeutral(boolean captureNeutral) { this.captureNeutral = captureNeutral; }

    public boolean isCaptureHostile() { return captureHostile; }
    public void setCaptureHostile(boolean captureHostile) { this.captureHostile = captureHostile; }

    public List<String> getCaptureEntityFilter() { return captureEntityFilter; }
    public void setCaptureEntityFilter(List<String> captureEntityFilter) {
        this.captureEntityFilter = captureEntityFilter == null ? new ArrayList<>() : new ArrayList<>(captureEntityFilter);
    }

    public ToolSaverMode getToolSaverMode() { return toolSaverMode; }
    public void setToolSaverMode(ToolSaverMode toolSaverMode) {
        this.toolSaverMode = toolSaverMode == null ? ToolSaverMode.VALUABLE : toolSaverMode;
    }

    public DietMode getDietMode() { return dietMode; }
    public void setDietMode(DietMode dietMode) {
        this.dietMode = dietMode == null ? DietMode.COOKED_ONLY : dietMode;
    }

    public boolean isSimEnableStorage() { return simEnableStorage; }
    public void setSimEnableStorage(boolean simEnableStorage) { this.simEnableStorage = simEnableStorage; }

    public boolean isStorageConsolidate() { return storageConsolidate; }
    public void setStorageConsolidate(boolean storageConsolidate) { this.storageConsolidate = storageConsolidate; }

    public boolean isStorageCollectWorkChests() { return storageCollectWorkChests; }
    public void setStorageCollectWorkChests(boolean storageCollectWorkChests) { this.storageCollectWorkChests = storageCollectWorkChests; }

    public boolean isStoragePickUpDrops() { return storagePickUpDrops; }
    public void setStoragePickUpDrops(boolean storagePickUpDrops) { this.storagePickUpDrops = storagePickUpDrops; }

    public MysticSpellFocus getMysticSpellFocus() { return mysticSpellFocus; }
    public void setMysticSpellFocus(MysticSpellFocus mysticSpellFocus) {
        this.mysticSpellFocus = mysticSpellFocus == null ? MysticSpellFocus.AUTO : mysticSpellFocus;
    }

    public boolean isAllowMysticCatalysts() { return allowMysticCatalysts; }
    public void setAllowMysticCatalysts(boolean allowMysticCatalysts) { this.allowMysticCatalysts = allowMysticCatalysts; }

    public boolean isCopperDrillEnabled() { return copperDrillEnabled; }
    public void setCopperDrillEnabled(boolean copperDrillEnabled) { this.copperDrillEnabled = copperDrillEnabled; }
}

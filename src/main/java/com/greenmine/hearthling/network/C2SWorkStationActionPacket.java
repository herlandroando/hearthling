package com.greenmine.hearthling.network;

import com.greenmine.hearthling.HearthlingMod;
import com.greenmine.hearthling.block.entity.WorkStationBlockEntity;
import com.greenmine.hearthling.earthling.sim.StoragePlanner;
import com.greenmine.hearthling.earthling.task.BuildingPresets;
import com.greenmine.hearthling.earthling.task.TaskSettings;
import com.greenmine.hearthling.earthling.task.ToolSaverMode;
import com.greenmine.hearthling.entity.EarthlingEntity;
import com.greenmine.hearthling.inventory.AggregatedItemHandler;
import com.greenmine.hearthling.inventory.UnifiedStorageMenu;
import com.greenmine.hearthling.item.RuneStoneItem;
import com.greenmine.hearthling.settlement.BarnLivestockRules;
import com.greenmine.hearthling.settlement.BarnPenSummaryHelper;
import com.greenmine.hearthling.settlement.BlacksmithMaterialFilter;
import com.greenmine.hearthling.settlement.BrightAuraService;
import com.greenmine.hearthling.settlement.CookItemFilter;
import com.greenmine.hearthling.settlement.EarthlingRecord;
import com.greenmine.hearthling.settlement.FarmCropFilter;
import com.greenmine.hearthling.settlement.FishingLootFilter;
import com.greenmine.hearthling.settlement.GuardDutyMode;
import com.greenmine.hearthling.settlement.MysticSpellFocus;
import com.greenmine.hearthling.settlement.PlayerSettlement;
import com.greenmine.hearthling.settlement.SettlementSavedData;
import com.greenmine.hearthling.settlement.SupportDutyMode;
import com.greenmine.hearthling.settlement.TemperingCatalyst;
import com.greenmine.hearthling.settlement.TotemRitualService;
import com.greenmine.hearthling.settlement.WorkArea;
import com.greenmine.hearthling.settlement.WorkAreaType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Client-to-server actions for all 10 Job Working Object stations:
 * 3D area bounds update, settings save, Earthling assignment, unified storage open,
 * built-in buffer open, auto-sort, and guard rally.
 */
public final class C2SWorkStationActionPacket implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<C2SWorkStationActionPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "c2s_work_station_action"));
    public static final StreamCodec<RegistryFriendlyByteBuf, C2SWorkStationActionPacket> STREAM_CODEC =
            StreamCodec.ofMember(C2SWorkStationActionPacket::encode, C2SWorkStationActionPacket::decode);

    public enum Action {
        SET_AREA_BOUNDS,
        SAVE_SETTINGS,
        TOGGLE_EARTHLING,
        OPEN_UNIFIED_STORAGE,
        OPEN_STATION_BUFFER,
        OPEN_STATION_CONFIG,
        SET_CHEST_CATEGORY,
        TRIGGER_AUTO_SORT,
        RALLY_GUARDS,
        SET_WORKER_DUTY,
        SET_BLUEPRINT,
        RESET_BLUEPRINT
    }

    private final Action action;
    private final BlockPos stationPos;
    private final UUID areaId;
    private final UUID targetUuid;
    private final CompoundTag payload;

    public C2SWorkStationActionPacket(Action action, BlockPos stationPos, UUID areaId, UUID targetUuid, CompoundTag payload) {
        this.action = action != null ? action : Action.SAVE_SETTINGS;
        this.stationPos = stationPos != null ? stationPos : BlockPos.ZERO;
        this.areaId = areaId;
        this.targetUuid = targetUuid;
        this.payload = payload != null ? payload : new CompoundTag();
    }

    public static C2SWorkStationActionPacket setAreaBounds(BlockPos stationPos, UUID areaId, BlockPos min, BlockPos max) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("MinX", min.getX());
        tag.putInt("MinY", min.getY());
        tag.putInt("MinZ", min.getZ());
        tag.putInt("MaxX", max.getX());
        tag.putInt("MaxY", max.getY());
        tag.putInt("MaxZ", max.getZ());
        return new C2SWorkStationActionPacket(Action.SET_AREA_BOUNDS, stationPos, areaId, null, tag);
    }

    public static C2SWorkStationActionPacket setBlueprint(
            BlockPos stationPos,
            UUID areaId,
            BlockPos origin,
            BlockPos endPos,
            Direction facing,
            int presetIndex,
            int width,
            int height,
            int depth,
            boolean roomSolid,
            String blockId
    ) {
        CompoundTag tag = new CompoundTag();
        if (origin != null) {
            tag.putInt("OriginX", origin.getX());
            tag.putInt("OriginY", origin.getY());
            tag.putInt("OriginZ", origin.getZ());
        }
        if (endPos != null) {
            tag.putInt("EndX", endPos.getX());
            tag.putInt("EndY", endPos.getY());
            tag.putInt("EndZ", endPos.getZ());
        }
        tag.putInt("Facing", (facing != null && facing.getAxis().isHorizontal() ? facing : Direction.NORTH).get3DDataValue());
        tag.putInt("BuildPreset", presetIndex);
        tag.putInt("BuildW", width);
        tag.putInt("BuildH", height);
        tag.putInt("BuildD", depth);
        tag.putBoolean("BuildRoomSolid", roomSolid);
        if (blockId != null && !blockId.isBlank()) {
            tag.putString("BuildBlock", blockId);
        }
        return new C2SWorkStationActionPacket(Action.SET_BLUEPRINT, stationPos, areaId, null, tag);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void encode(C2SWorkStationActionPacket msg, FriendlyByteBuf buf) {
        buf.writeEnum(msg.action);
        buf.writeBlockPos(msg.stationPos);
        buf.writeBoolean(msg.areaId != null);
        if (msg.areaId != null) buf.writeUUID(msg.areaId);
        buf.writeBoolean(msg.targetUuid != null);
        if (msg.targetUuid != null) buf.writeUUID(msg.targetUuid);
        buf.writeNbt(msg.payload);
    }

    public static C2SWorkStationActionPacket decode(FriendlyByteBuf buf) {
        Action action = buf.readEnum(Action.class);
        BlockPos pos = buf.readBlockPos();
        UUID areaId = buf.readBoolean() ? buf.readUUID() : null;
        UUID targetUuid = buf.readBoolean() ? buf.readUUID() : null;
        CompoundTag payload = buf.readNbt();
        return new C2SWorkStationActionPacket(action, pos, areaId, targetUuid, payload);
    }

    public static void handle(C2SWorkStationActionPacket msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (!(ctx.player() instanceof ServerPlayer sp)) return;
            ServerLevel sl = sp.serverLevel();
            SettlementSavedData data = SettlementSavedData.get(sl.getServer());
            PlayerSettlement settlement = data.getOrCreate(sp.getUUID());
            String dim = sl.dimension().location().toString();

            WorkArea area = msg.areaId != null ? settlement.getWorkArea(msg.areaId) : null;
            if (area == null) {
                area = settlement.findWorkAreaByStationPos(dim, msg.stationPos);
            }
            if (area == null) {
                sp.displayClientMessage(Component.literal("Job station no longer exists."), true);
                return;
            }

            WorkStationBlockEntity be = sl.getBlockEntity(msg.stationPos) instanceof WorkStationBlockEntity ws ? ws : null;
            String feedback = "";

            switch (msg.action) {
                case SET_AREA_BOUNDS -> {
                    BlockPos min = new BlockPos(
                            msg.payload.getInt("MinX"),
                            msg.payload.getInt("MinY"),
                            msg.payload.getInt("MinZ")
                    );
                    BlockPos max = new BlockPos(
                            msg.payload.getInt("MaxX"),
                            msg.payload.getInt("MaxY"),
                            msg.payload.getInt("MaxZ")
                    );
                    if (!BrightAuraService.isWorkAreaCovered(settlement, dim, min, max)) {
                        feedback = "3D Area must stay inside Bright Aura!";
                        sp.displayClientMessage(Component.literal(area.getName() + ": " + feedback), true);
                        sendRefresh(sp, msg.stationPos, area, settlement, be, feedback);
                        return;
                    }
                    area.setBounds(min, max);
                    area.setAreaConfigured(true);
                    data.setDirty();
                    RuneStoneItem.syncSettlementSnapshot(sp);
                    int w = area.getMaxPos().getX() - area.getMinPos().getX() + 1;
                    int h = area.getMaxPos().getY() - area.getMinPos().getY() + 1;
                    int d = area.getMaxPos().getZ() - area.getMinPos().getZ() + 1;
                    feedback = "3D Area saved (" + w + "x" + h + "x" + d + ")!";
                    sp.displayClientMessage(Component.literal(area.getName() + ": " + feedback), true);
                    sendRefresh(sp, msg.stationPos, area, settlement, be, feedback);
                }
                case SAVE_SETTINGS -> {
                    String prevName = area.getName();
                    applySettings(area, msg.payload);
                    if (be != null) {
                        if (msg.payload.contains("Name")) {
                            boolean isRename = !area.getName().equals(prevName) || be.isCustomNamed();
                            be.setStationName(area.getName(), isRename);
                        }
                        be.setCopperBoostActive(area.isCopperBoostActive());
                    }
                    syncStationWorkersAndDuties(sl, settlement, area);
                    data.setDirty();
                    RuneStoneItem.syncSettlementSnapshot(sp);
                    feedback = "Station settings saved.";
                    sendRefresh(sp, msg.stationPos, area, settlement, be, feedback);
                }
                case TOGGLE_EARTHLING -> {
                    if (msg.targetUuid != null) {
                        EarthlingRecord rec = settlement.getEarthling(msg.targetUuid);
                        if (rec != null) {
                            List<UUID> assigned = new ArrayList<>(rec.getAssignedWorkAreaIds());
                            if (assigned.contains(area.getId())) {
                                assigned.remove(area.getId());
                                area.clearWorkerDispatch(rec.getEarthlingId());
                                feedback = "Unassigned " + rec.getName() + ".";
                            } else {
                                assigned.add(area.getId());
                                if (area.getType() == WorkAreaType.GUARD) {
                                    area.setGuardDutyFor(rec.getEarthlingId(), GuardDutyMode.GUARD_AREAS);
                                } else if (area.getType() == WorkAreaType.SHRINE) {
                                    area.setSupportDutyFor(rec.getEarthlingId(), SupportDutyMode.COVER_AREAS);
                                }
                                feedback = "Assigned " + rec.getName() + " to " + area.getName() + ".";
                            }
                            settlement.setEarthlingWorkAreas(rec.getEarthlingId(), assigned);
                            if (rec.getActiveEntityId() != null) {
                                EarthlingEntity entity = TotemRitualService.findActiveEntity(sl.getServer(), rec.getActiveEntityId());
                                if (entity != null && entity.level() == sl) {
                                    entity.refreshLinkedChestFromSettlement(sl);
                                    entity.onWorkAreaChanged(area.getId());
                                }
                            }
                            data.setDirty();
                            RuneStoneItem.syncSettlementSnapshot(sp);
                        }
                    }
                    sendRefresh(sp, msg.stationPos, area, settlement, be, feedback);
                }
                case OPEN_UNIFIED_STORAGE -> {
                    if (area.getType() == WorkAreaType.STORAGE) {
                        if (!UnifiedStorageMenu.openForStation(sp, sl, area, msg.stationPos)) {
                            sendRefresh(sp, msg.stationPos, area, settlement, be,
                                    "No storage containers found! Set Area around chests or link chests first.");
                        }
                    }
                }
                case OPEN_STATION_BUFFER -> {
                    if (be != null) {
                        sp.openMenu(be);
                    }
                }
                case OPEN_STATION_CONFIG -> {
                    sendRefresh(sp, msg.stationPos, area, settlement, be, "");
                }
                case SET_CHEST_CATEGORY -> {
                    BlockPos chestPos = new BlockPos(
                            msg.payload.getInt("ChestX"),
                            msg.payload.getInt("ChestY"),
                            msg.payload.getInt("ChestZ")
                    );
                    String catName = msg.payload.getString("Category");
                    if (catName.isEmpty() || "AUTO".equalsIgnoreCase(catName)) {
                        area.setChestCategoryOverride(chestPos, null);
                        feedback = "Chest set to Auto Smart-Sort.";
                    } else {
                        try {
                            StoragePlanner.StorageCategory cat = StoragePlanner.StorageCategory.valueOf(catName);
                            area.setChestCategoryOverride(chestPos, cat);
                            feedback = "Chest assigned to " + cat.name() + ".";
                        } catch (IllegalArgumentException ignored) {}
                    }
                    data.setDirty();
                    RuneStoneItem.syncSettlementSnapshot(sp);
                    sendRefresh(sp, msg.stationPos, area, settlement, be, feedback);
                }
                case TRIGGER_AUTO_SORT -> {
                    if (area.getType() == WorkAreaType.STORAGE) {
                        AggregatedItemHandler agg = AggregatedItemHandler.discoverForStorageArea(sl, settlement, area);
                        int moved = agg.consolidateAndSmartSort(area);
                        feedback = moved > 0 ? ("Smart-sorted " + moved + " stack(s)!") : "Storage is already neatly sorted.";
                        sendRefresh(sp, msg.stationPos, area, settlement, be, feedback);
                    }
                }
                case RALLY_GUARDS -> {
                    int rallied = 0;
                    for (EarthlingRecord rec : settlement.getEarthlings()) {
                        if (!rec.getAssignedWorkAreaIds().contains(area.getId())) continue;
                        if (rec.getStatus() != EarthlingRecord.Status.ACTIVE || rec.getActiveEntityId() == null) continue;
                        EarthlingEntity entity = TotemRitualService.findActiveEntity(sl.getServer(), rec.getActiveEntityId());
                        if (entity != null && entity.level() == sl) {
                            entity.getNavigation().moveTo(
                                    msg.stationPos.getX() + 0.5,
                                    msg.stationPos.getY() + 0.5,
                                    msg.stationPos.getZ() + 0.5,
                                    1.2D
                            );
                            rallied++;
                        }
                    }
                    feedback = rallied > 0 ? ("Rallied " + rallied + " Guard(s) to post!") : "No active Guards assigned.";
                    sendRefresh(sp, msg.stationPos, area, settlement, be, feedback);
                }
                case SET_WORKER_DUTY -> {
                    if (msg.targetUuid != null) {
                        EarthlingRecord rec = settlement.getEarthling(msg.targetUuid);
                        if (rec != null && rec.getAssignedWorkAreaIds().contains(area.getId())) {
                            if (area.getType() == WorkAreaType.GUARD) {
                                if (msg.payload.contains("DutyMode")) {
                                    GuardDutyMode mode = GuardDutyMode.byNameOrDefault(
                                            msg.payload.getString("DutyMode"), GuardDutyMode.GUARD_AREAS);
                                    if (mode == GuardDutyMode.NONE) mode = GuardDutyMode.GUARD_AREAS;
                                    area.setGuardDutyFor(rec.getEarthlingId(), mode);
                                }
                                if (msg.payload.hasUUID("EscortTarget")) {
                                    area.setGuardEscortTargetFor(rec.getEarthlingId(), msg.payload.getUUID("EscortTarget"));
                                } else if (msg.payload.getBoolean("ClearEscortTarget")) {
                                    area.setGuardEscortTargetFor(rec.getEarthlingId(), null);
                                }
                                feedback = "Set " + rec.getName() + " to "
                                        + area.getGuardDutyFor(rec.getEarthlingId()).getShortLabel() + ".";
                            } else if (area.getType() == WorkAreaType.SHRINE) {
                                if (msg.payload.contains("DutyMode")) {
                                    SupportDutyMode mode = SupportDutyMode.byNameOrDefault(
                                            msg.payload.getString("DutyMode"), SupportDutyMode.COVER_AREAS);
                                    if (mode == SupportDutyMode.NONE) mode = SupportDutyMode.COVER_AREAS;
                                    area.setSupportDutyFor(rec.getEarthlingId(), mode);
                                }
                                if (msg.payload.hasUUID("EscortTarget")) {
                                    area.setSupportEscortTargetFor(rec.getEarthlingId(), msg.payload.getUUID("EscortTarget"));
                                } else if (msg.payload.getBoolean("ClearEscortTarget")) {
                                    area.setSupportEscortTargetFor(rec.getEarthlingId(), null);
                                }
                                feedback = "Set " + rec.getName() + " to "
                                        + area.getSupportDutyFor(rec.getEarthlingId()).getShortLabel() + ".";
                            }
                            settlement.syncEarthlingDuties(rec);
                            if (rec.getActiveEntityId() != null) {
                                EarthlingEntity entity = TotemRitualService.findActiveEntity(sl.getServer(), rec.getActiveEntityId());
                                if (entity != null && entity.level() == sl) {
                                    entity.refreshLinkedChestFromSettlement(sl);
                                    entity.onWorkAreaChanged(area.getId());
                                }
                            }
                            data.setDirty();
                            RuneStoneItem.syncSettlementSnapshot(sp);
                        }
                    }
                    sendRefresh(sp, msg.stationPos, area, settlement, be, feedback);
                }
                case SET_BLUEPRINT -> {
                    if (area.getType() != WorkAreaType.BUILDING) {
                        feedback = "Only Drafting Tables support Blueprints.";
                        sendRefresh(sp, msg.stationPos, area, settlement, be, feedback);
                        return;
                    }
                    if (!msg.payload.contains("OriginX")) {
                        feedback = "Invalid blueprint origin.";
                        sendRefresh(sp, msg.stationPos, area, settlement, be, feedback);
                        return;
                    }
                    BlockPos origin = new BlockPos(
                            msg.payload.getInt("OriginX"),
                            msg.payload.getInt("OriginY"),
                            msg.payload.getInt("OriginZ")
                    );
                    BlockPos endPos = msg.payload.contains("EndX")
                            ? new BlockPos(msg.payload.getInt("EndX"), msg.payload.getInt("EndY"), msg.payload.getInt("EndZ"))
                            : null;
                    Direction facing = Direction.from3DDataValue(msg.payload.getInt("Facing"));
                    if (!facing.getAxis().isHorizontal()) facing = Direction.NORTH;

                    int presetIdx = msg.payload.getInt("BuildPreset");
                    TaskSettings.BuildingPreset preset = TaskSettings.BuildingPreset.byIndex(presetIdx);
                    int w = msg.payload.contains("BuildW") ? msg.payload.getInt("BuildW") : area.getBuildWidth();
                    int h = msg.payload.contains("BuildH") ? msg.payload.getInt("BuildH") : area.getBuildHeight();
                    int d = msg.payload.contains("BuildD") ? msg.payload.getInt("BuildD") : area.getBuildDepth();
                    boolean solid = msg.payload.getBoolean("BuildRoomSolid");
                    String blockId = msg.payload.getString("BuildBlock");

                    TaskSettings temp = new TaskSettings();
                    temp.setBuildingPreset(preset);
                    temp.setBuildWidth(w);
                    temp.setBuildHeight(h);
                    temp.setBuildDepth(d);
                    temp.setBuildRoomSolid(solid);
                    temp.setBuildBlockId(blockId);
                    temp.setWallEndPos(preset == TaskSettings.BuildingPreset.WALL ? endPos : null);
                    temp.clampValues();

                    BuildingPresets.Bounds bounds = BuildingPresets.computeBounds(origin, facing, temp);
                    if (!BrightAuraService.isWorkAreaCovered(settlement, dim, bounds.min(), bounds.max())) {
                        feedback = "Blueprint must stay inside Bright Aura!";
                        sp.displayClientMessage(Component.literal(area.getName() + ": " + feedback), true);
                        sendRefresh(sp, msg.stationPos, area, settlement, be, feedback);
                        return;
                    }

                    area.setBuildingPresetIndex(preset.ordinal());
                    area.setBuildWidth(temp.getBuildWidth());
                    area.setBuildHeight(temp.getBuildHeight());
                    area.setBuildDepth(temp.getBuildDepth());
                    area.setBuildRoomSolid(temp.isBuildRoomSolid());
                    area.setBuildBlockId(temp.getBuildBlockId());
                    area.setBlueprintOrigin(origin);
                    area.setBlueprintEndPos(preset == TaskSettings.BuildingPreset.WALL ? endPos : null);
                    area.setBlueprintFacing(facing);
                    area.setBounds(bounds.min(), bounds.max());
                    area.setAreaConfigured(true);
                    area.setBlueprintConfigured(true);
                    area.setBlueprintCompleted(false);

                    syncStationWorkersAndDuties(sl, settlement, area);
                    data.setDirty();
                    RuneStoneItem.syncSettlementSnapshot(sp);

                    int bw = bounds.max().getX() - bounds.min().getX() + 1;
                    int bh = bounds.max().getY() - bounds.min().getY() + 1;
                    int bd = bounds.max().getZ() - bounds.min().getZ() + 1;
                    feedback = "Blueprint placed: " + preset.name() + " (" + bw + "x" + bh + "x" + bd + ")!";
                    sp.displayClientMessage(Component.literal(area.getName() + ": " + feedback), true);
                    sendRefresh(sp, msg.stationPos, area, settlement, be, feedback);
                }
                case RESET_BLUEPRINT -> {
                    if (area.getType() == WorkAreaType.BUILDING && area.isBlueprintConfigured()) {
                        area.setBlueprintCompleted(false);
                        syncStationWorkersAndDuties(sl, settlement, area);
                        data.setDirty();
                        RuneStoneItem.syncSettlementSnapshot(sp);
                        feedback = "Blueprint reset for construction.";
                    }
                    sendRefresh(sp, msg.stationPos, area, settlement, be, feedback);
                }
            }
        });
    }

    private static void applySettings(WorkArea area, CompoundTag tag) {
        if (tag.contains("Name")) area.setName(tag.getString("Name"));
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
        if (tag.contains("BarnCapture")) area.setBarnCaptureEnabled(tag.getBoolean("BarnCapture"));
        if (tag.contains("ForestryReplant")) area.setForestryReplant(tag.getBoolean("ForestryReplant"));
        if (tag.contains("CompostExcessSaplings")) area.setCompostExcessSaplings(tag.getBoolean("CompostExcessSaplings"));
        if (tag.contains("MaxSaplingReserve")) area.setMaxSaplingReserve(tag.getInt("MaxSaplingReserve"));
        if (tag.contains("FishingLootFilter")) {
            area.setFishingLootFilter(FishingLootFilter.byNameOrDefault(tag.getString("FishingLootFilter"), FishingLootFilter.ALL));
        }
        if (tag.contains("MysticSpell")) {
            area.setMysticSpellFocus(MysticSpellFocus.byNameOrDefault(tag.getString("MysticSpell"), MysticSpellFocus.AUTO));
        }
        if (tag.contains("AllowMysticCatalysts")) area.setAllowSpecialtyCatalysts(tag.getBoolean("AllowMysticCatalysts"));
        int prevPreset = area.getBuildingPresetIndex();
        int prevW = area.getBuildWidth();
        int prevH = area.getBuildHeight();
        int prevD = area.getBuildDepth();
        boolean prevSolid = area.isBuildRoomSolid();
        String prevBlock = area.getBuildBlockId();
        if (tag.contains("BuildPreset")) area.setBuildingPresetIndex(tag.getInt("BuildPreset"));
        if (tag.contains("BuildW")) area.setBuildWidth(tag.getInt("BuildW"));
        if (tag.contains("BuildH")) area.setBuildHeight(tag.getInt("BuildH"));
        if (tag.contains("BuildD")) area.setBuildDepth(tag.getInt("BuildD"));
        if (tag.contains("BuildRoomSolid")) area.setBuildRoomSolid(tag.getBoolean("BuildRoomSolid"));
        if (tag.contains("BuildBlock")) area.setBuildBlockId(tag.getString("BuildBlock"));
        if (area.getType() == WorkAreaType.BUILDING && area.isBlueprintConfigured()) {
            boolean bpChanged = prevPreset != area.getBuildingPresetIndex()
                    || prevW != area.getBuildWidth()
                    || prevH != area.getBuildHeight()
                    || prevD != area.getBuildDepth()
                    || prevSolid != area.isBuildRoomSolid()
                    || !prevBlock.equals(area.getBuildBlockId());
            if (bpChanged) {
                if (TaskSettings.BuildingPreset.byIndex(area.getBuildingPresetIndex()) != TaskSettings.BuildingPreset.WALL) {
                    area.setBlueprintEndPos(null);
                }
                if (area.getBlueprintOrigin() != null) {
                    TaskSettings temp = area.createBlueprintTaskSettings();
                    BuildingPresets.Bounds bounds = BuildingPresets.computeBounds(area.getBlueprintOrigin(), area.getBlueprintFacing(), temp);
                    area.setBounds(bounds.min(), bounds.max());
                }
                area.setBlueprintCompleted(false);
            }
        }
        if (tag.contains("HarvestFilterEnabled")) area.setHarvestFilterEnabled(tag.getBoolean("HarvestFilterEnabled"));
        if (tag.contains("HarvestFilterRules", Tag.TAG_LIST)) {
            ListTag hf = tag.getList("HarvestFilterRules", Tag.TAG_STRING);
            List<String> loaded = new ArrayList<>(hf.size());
            for (int i = 0; i < hf.size(); i++) loaded.add(hf.getString(i));
            area.setHarvestFilterRules(loaded);
        }
        if (tag.contains("ToolSaverMode")) {
            try {
                area.setToolSaverMode(ToolSaverMode.valueOf(tag.getString("ToolSaverMode")));
            } catch (IllegalArgumentException ignored) {}
        }
        if (tag.contains("DropIfNoChest")) area.setDropIfNoChest(tag.getBoolean("DropIfNoChest"));
        if (tag.contains("CopperBoostEnabled")) area.setCopperBoostEnabled(tag.getBoolean("CopperBoostEnabled"));
        if (tag.contains("FarmSeeds", Tag.TAG_LIST)) {
            area.setFarmCropFilter(FarmCropFilter.fromNbtList(tag.getList("FarmSeeds", Tag.TAG_STRING)));
        }
        if (tag.contains("CookItems", Tag.TAG_LIST)) {
            area.setCookItemFilter(CookItemFilter.fromNbtList(
                    tag.getList("CookItems", Tag.TAG_STRING), tag.getBoolean("CookFilterBlacklist")));
        }
        if (tag.contains("SmeltItems", Tag.TAG_LIST)) {
            area.setSmeltItemFilter(CookItemFilter.fromNbtList(
                    tag.getList("SmeltItems", Tag.TAG_STRING), tag.getBoolean("SmeltFilterBlacklist")));
        }
        if (tag.contains("BlacksmithMaterials", Tag.TAG_LIST)) {
            area.setBlacksmithMaterialFilter(BlacksmithMaterialFilter.fromNbtList(
                    tag.getList("BlacksmithMaterials", Tag.TAG_STRING)));
        }
        if (tag.contains("LinkedChests", Tag.TAG_LIST)) {
            ListTag chestList = tag.getList("LinkedChests", Tag.TAG_COMPOUND);
            List<BlockPos> loadedChests = new ArrayList<>(chestList.size());
            for (int i = 0; i < chestList.size(); i++) {
                CompoundTag pt = chestList.getCompound(i);
                loadedChests.add(new BlockPos(pt.getInt("X"), pt.getInt("Y"), pt.getInt("Z")));
            }
            area.setLinkedChestPositions(loadedChests);
        }
        if (tag.contains("LinkedChestGroups", Tag.TAG_LIST)) {
            ListTag groupList = tag.getList("LinkedChestGroups", Tag.TAG_COMPOUND);
            List<UUID> loadedGroups = new ArrayList<>(groupList.size());
            for (int i = 0; i < groupList.size(); i++) {
                CompoundTag gt = groupList.getCompound(i);
                if (gt.hasUUID("Id")) loadedGroups.add(gt.getUUID("Id"));
            }
            area.setLinkedChestGroupIds(loadedGroups);
        }
    }

    private static void syncStationWorkersAndDuties(ServerLevel sl, PlayerSettlement settlement, WorkArea area) {
        for (EarthlingRecord rec : settlement.getEarthlings()) {
            if (!rec.getAssignedWorkAreaIds().contains(area.getId())) continue;
            settlement.syncEarthlingDuties(rec);
            if (rec.getStatus() == EarthlingRecord.Status.ACTIVE && rec.getActiveEntityId() != null) {
                EarthlingEntity entity = TotemRitualService.findActiveEntity(sl.getServer(), rec.getActiveEntityId());
                if (entity != null && entity.level() == sl) {
                    entity.refreshLinkedChestFromSettlement(sl);
                    entity.onWorkAreaChanged(area.getId());
                }
            }
        }
    }

    private static void sendRefresh(ServerPlayer sp, BlockPos stationPos, WorkArea area,
                                    PlayerSettlement settlement, WorkStationBlockEntity be, String feedback) {
        CompoundTag summary = be != null ? be.toUiSummaryTag() : new CompoundTag();
        if (area.getType() == WorkAreaType.BARN) {
            BarnPenSummaryHelper.appendBarnSummary(sp.serverLevel(), area, stationPos, summary);
        }
        PacketDistributor.sendToPlayer(
                sp,
                new S2COpenWorkStationScreenPacket(
                        stationPos,
                        area.getId(),
                        settlement.toNbt(),
                        summary,
                        feedback
                )
        );
    }
}

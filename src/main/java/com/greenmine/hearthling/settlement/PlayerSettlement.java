package com.greenmine.hearthling.settlement;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Complete per-player settlement state: 1 placed Totem, Bright Torches, named Earthlings, and shared Work Areas.
 */
public final class PlayerSettlement {
    private final UUID ownerUuid;
    private String totemDimension; // nullable when Totem not placed
    private BlockPos totemPos;     // nullable when Totem not placed
    private String pickedChestDim; // nullable until player Shift+Right-clicks a chest with Rune Stone
    private BlockPos pickedChestPos;
    private final Map<UUID, BrightTorchRecord> brightTorches = new LinkedHashMap<>();
    private final Map<UUID, EarthlingRecord> earthlings = new LinkedHashMap<>();
    private final Map<UUID, WorkArea> workAreas = new LinkedHashMap<>();
    private final Map<UUID, MineShaftGateRecord> mineShaftGates = new LinkedHashMap<>();
    private final Map<UUID, ChestGroup> chestGroups = new LinkedHashMap<>();
    private ChronicleProgress chronicle = new ChronicleProgress();
    private boolean darkThreatActivated = false;
    private long lastNightRaidGameTime = NightRaidPlanner.NO_PREVIOUS_RAID;
    private int raidLevel = 1;
    private int raidsWon = 0;
    private final List<UUID> activeRaidMobIds = new ArrayList<>();
    private int activeRaidLevel = 0;
    private String activeRaidDimension;
    private boolean raidTimeRestorePending = false;
    private long raidSavedDayTime = 0L;

    public PlayerSettlement(UUID ownerUuid) {
        this.ownerUuid = ownerUuid;
    }

    public UUID getOwnerUuid() { return ownerUuid; }
    public ChronicleProgress getChronicle() { return chronicle; }
    public boolean isTotemAwakened() { return chronicle.isTotemAwakened(); }
    public boolean isDarkThreatActivated() { return darkThreatActivated; }
    public void setDarkThreatActivated(boolean darkThreatActivated) { this.darkThreatActivated = darkThreatActivated; }
    public long getLastNightRaidGameTime() { return lastNightRaidGameTime; }
    public void setLastNightRaidGameTime(long lastNightRaidGameTime) { this.lastNightRaidGameTime = lastNightRaidGameTime; }
    public int getRaidLevel() { return Math.max(1, raidLevel); }
    public void setRaidLevel(int raidLevel) { this.raidLevel = Math.max(1, raidLevel); }
    public int getRaidsWon() { return Math.max(0, raidsWon); }
    public void setRaidsWon(int raidsWon) { this.raidsWon = Math.max(0, raidsWon); }
    public boolean hasActiveRaid() { return !activeRaidMobIds.isEmpty(); }
    public List<UUID> getActiveRaidMobIds() { return Collections.unmodifiableList(activeRaidMobIds); }
    public int getActiveRaidLevel() { return activeRaidLevel; }
    public String getActiveRaidDimension() { return activeRaidDimension; }
    public boolean isRaidTimeRestorePending() { return raidTimeRestorePending; }
    public long getRaidSavedDayTime() { return raidSavedDayTime; }

    public void markRaidTimeShift(long savedDayTime) {
        this.raidTimeRestorePending = true;
        this.raidSavedDayTime = savedDayTime;
    }

    public void clearRaidTimeRestore() {
        this.raidTimeRestorePending = false;
        this.raidSavedDayTime = 0L;
    }

    public void startActiveRaid(int level, String dimension, List<UUID> mobIds) {
        activeRaidMobIds.clear();
        if (mobIds != null) {
            for (UUID id : mobIds) {
                if (id != null) {
                    activeRaidMobIds.add(id);
                }
            }
        }
        this.activeRaidLevel = Math.max(1, level);
        this.activeRaidDimension = dimension;
    }

    public boolean retainLivingActiveRaidMobs(Collection<UUID> stillAliveIds) {
        int before = activeRaidMobIds.size();
        if (stillAliveIds == null || stillAliveIds.isEmpty()) {
            activeRaidMobIds.clear();
            return before > 0;
        }
        activeRaidMobIds.retainAll(stillAliveIds);
        return activeRaidMobIds.size() != before;
    }

    public void clearActiveRaid() {
        activeRaidMobIds.clear();
        activeRaidLevel = 0;
        activeRaidDimension = null;
    }

    public boolean advanceRaidLevelOnVictory(int allowedCap) {
        raidsWon = Math.max(0, raidsWon) + 1;
        int cap = Math.max(1, allowedCap);
        int current = getRaidLevel();
        if (current < cap) {
            raidLevel = current + 1;
            return true;
        }
        return false;
    }

    public boolean stepDownRaidLevelOnDefeat() {
        int current = getRaidLevel();
        if (current > 1) {
            raidLevel = current - 1;
            return true;
        }
        return false;
    }

    public void resetRaidProgression() {
        raidLevel = 1;
        raidsWon = 0;
        clearActiveRaid();
        clearRaidTimeRestore();
    }
    public boolean hasPlacedTotem() { return totemPos != null && totemDimension != null; }
    public String getTotemDimension() { return totemDimension; }
    public BlockPos getTotemPos() { return totemPos; }
    public String getPickedChestDim() { return pickedChestDim; }
    public BlockPos getPickedChestPos() { return pickedChestPos; }

    public void setPickedChest(String dimension, BlockPos pos) {
        if (dimension == null || dimension.isBlank() || pos == null) {
            this.pickedChestDim = null;
            this.pickedChestPos = null;
        } else {
            this.pickedChestDim = dimension;
            this.pickedChestPos = pos.immutable();
        }
    }

    /**
     * Enforces 1 Totem per player. Returns false if another Totem is already placed.
     */
    public boolean tryPlaceTotem(String dimension, BlockPos pos) {
        if (dimension == null || pos == null) return false;
        if (hasPlacedTotem() && !(dimension.equals(totemDimension) && pos.equals(totemPos))) {
            return false;
        }
        this.totemDimension = dimension;
        this.totemPos = pos.immutable();
        this.chronicle.recordTotemPlaced();
        return true;
    }

    /**
     * Clears Totem placement for relocation and marks any active Earthlings as STORED.
     */
    public void removeTotemForRelocation() {
        this.totemDimension = null;
        this.totemPos = null;
        for (EarthlingRecord rec : earthlings.values()) {
            if (rec.getStatus() == EarthlingRecord.Status.ACTIVE) {
                rec.setStatus(EarthlingRecord.Status.STORED);
                rec.setActiveEntityId(null);
            }
        }
    }

    // ---- Bright Torches ----
    public Collection<BrightTorchRecord> getBrightTorches() {
        return Collections.unmodifiableCollection(brightTorches.values());
    }

    public BrightTorchRecord getBrightTorch(UUID id) {
        return brightTorches.get(id);
    }

    public BrightTorchRecord findBrightTorchAt(String dim, BlockPos pos) {
        if (dim == null || pos == null) return null;
        for (BrightTorchRecord rec : brightTorches.values()) {
            if (dim.equals(rec.getDimension()) && pos.equals(rec.getPos())) {
                return rec;
            }
        }
        return null;
    }

    public BrightTorchRecord registerBrightTorch(String dim, BlockPos pos) {
        BrightTorchRecord existing = findBrightTorchAt(dim, pos);
        if (existing != null) return existing;
        BrightTorchRecord created = BrightTorchRecord.createNew(dim, pos);
        brightTorches.put(created.getId(), created);
        return created;
    }

    public boolean removeBrightTorchAt(String dim, BlockPos pos) {
        BrightTorchRecord existing = findBrightTorchAt(dim, pos);
        if (existing != null) {
            brightTorches.remove(existing.getId());
            return true;
        }
        return false;
    }

    // ---- Earthlings ----
    public Collection<EarthlingRecord> getEarthlings() {
        return Collections.unmodifiableCollection(earthlings.values());
    }

    public EarthlingRecord getEarthling(UUID earthlingId) {
        return earthlings.get(earthlingId);
    }

    public EarthlingRecord findEarthlingByEntityId(UUID entityId) {
        if (entityId == null) return null;
        for (EarthlingRecord rec : earthlings.values()) {
            if (entityId.equals(rec.getActiveEntityId())) {
                return rec;
            }
        }
        return null;
    }

    public int countOwnedEarthlings() {
        return earthlings.size();
    }

    public int countActiveEarthlings() {
        int active = 0;
        for (EarthlingRecord rec : earthlings.values()) {
            if (rec.getStatus() == EarthlingRecord.Status.ACTIVE) {
                active++;
            }
        }
        return active;
    }

    /**
     * Creates a new named Earthling entry. Enforces mandatory non-blank name and cap.
     */
    public EarthlingRecord createNamedEarthling(String name, int maxCap) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Earthling name is required");
        }
        if (earthlings.size() >= Math.max(1, maxCap)) {
            return null;
        }
        EarthlingRecord rec = new EarthlingRecord(UUID.randomUUID(), name.trim());
        earthlings.put(rec.getEarthlingId(), rec);
        this.chronicle.recordEarthlingSummoned();
        return rec;
    }

    public boolean markFallen(UUID earthlingId, CompoundTag preservedNbt) {
        EarthlingRecord rec = earthlings.get(earthlingId);
        if (rec == null) return false;
        rec.setStatus(EarthlingRecord.Status.FALLEN);
        rec.setActiveEntityId(null);
        rec.setLastHp(0.0f);
        if (preservedNbt != null) {
            rec.setSerializedNbt(preservedNbt);
        }
        return true;
    }

    public boolean markRespawned(UUID earthlingId, UUID newEntityId, String dim, BlockPos pos) {
        EarthlingRecord rec = earthlings.get(earthlingId);
        if (rec == null || rec.getStatus() != EarthlingRecord.Status.FALLEN) return false;
        rec.setStatus(EarthlingRecord.Status.ACTIVE);
        rec.setActiveEntityId(newEntityId);
        rec.setLastDimension(dim);
        rec.setLastPos(pos);
        rec.setLastHp((float) rec.getMaxHealth());
        rec.setLastMood(100.0f);
        rec.setLastScared(false);
        return true;
    }

    public boolean upgradeHpTier(UUID earthlingId) {
        EarthlingRecord rec = earthlings.get(earthlingId);
        int cap = isTotemAwakened() ? HpUpgradeTier.AWAKENED_MAX_TIER : HpUpgradeTier.MAX_TIER;
        if (rec == null || rec.getHpTier() >= cap) return false;
        rec.setHpTier(rec.getHpTier() + 1);
        rec.setLastHp((float) rec.getMaxHealth());
        return true;
    }

    public boolean upgradeHasteTier(UUID earthlingId) {
        EarthlingRecord rec = earthlings.get(earthlingId);
        int cap = isTotemAwakened() ? InfusionTrack.AWAKENED_MAX_TIER : InfusionTrack.MAX_TIER;
        if (rec == null || rec.getHasteTier() >= cap) return false;
        rec.setHasteTier(rec.getHasteTier() + 1);
        return true;
    }

    public boolean upgradeAegisTier(UUID earthlingId) {
        EarthlingRecord rec = earthlings.get(earthlingId);
        int cap = isTotemAwakened() ? InfusionTrack.AWAKENED_MAX_TIER : InfusionTrack.MAX_TIER;
        if (rec == null || rec.getAegisTier() >= cap) return false;
        rec.setAegisTier(rec.getAegisTier() + 1);
        return true;
    }

    public boolean renameEarthling(UUID earthlingId, String newName) {
        if (newName == null || newName.isBlank()) return false;
        EarthlingRecord rec = earthlings.get(earthlingId);
        if (rec == null) return false;
        String trimmed = newName.trim();
        if (trimmed.length() > 24) {
            trimmed = trimmed.substring(0, 24);
        }
        rec.setName(trimmed);
        return true;
    }

    // ---- Work Areas ----
    public Collection<WorkArea> getWorkAreas() {
        return Collections.unmodifiableCollection(workAreas.values());
    }

    public WorkArea getWorkArea(UUID id) {
        return workAreas.get(id);
    }

    public WorkArea findWorkAreaByStationPos(String dimension, BlockPos pos) {
        if (dimension == null || pos == null) return null;
        for (WorkArea area : workAreas.values()) {
            if (dimension.equals(area.getDimension()) && pos.equals(area.getStationPos())) {
                return area;
            }
        }
        return null;
    }

    /**
     * Registers or returns the 1:1 WorkArea anchored to a placed Job Working Object block.
     * Job blocks may be placed anywhere in the world (even outside Bright Aura).
     */
    public WorkArea registerStationWorkArea(WorkAreaType type, String dimension, BlockPos stationPos, String name) {
        WorkArea existing = findWorkAreaByStationPos(dimension, stationPos);
        if (existing != null) return existing;
        WorkArea created = new WorkArea(UUID.randomUUID(), name, type, dimension, stationPos, stationPos);
        created.setStationPos(stationPos);
        created.setAreaConfigured(false);
        workAreas.put(created.getId(), created);
        return created;
    }

    /**
     * Inserts or updates a station-anchored WorkArea without requiring Bright Aura coverage.
     */
    public boolean upsertStationWorkArea(WorkArea area) {
        if (area == null || !area.hasStationPos()) return false;
        workAreas.put(area.getId(), area);
        return true;
    }

    public boolean deleteWorkAreaByStationPos(String dimension, BlockPos pos) {
        WorkArea existing = findWorkAreaByStationPos(dimension, pos);
        return existing != null && deleteWorkArea(existing.getId());
    }

    public boolean upsertWorkArea(WorkArea area) {
        if (area == null) return false;
        if (!BrightAuraService.isWorkAreaCovered(this, area.getDimension(), area.getMinPos(), area.getMaxPos())) {
            return false;
        }
        workAreas.put(area.getId(), area);
        return true;
    }

    public boolean deleteWorkArea(UUID areaId) {
        if (workAreas.remove(areaId) == null) return false;
        for (EarthlingRecord rec : earthlings.values()) {
            rec.removeAssignedWorkArea(areaId);
            syncEarthlingDuties(rec);
        }
        return true;
    }

    public void setEarthlingWorkAreas(UUID earthlingId, List<UUID> orderedAreaIds) {
        EarthlingRecord rec = earthlings.get(earthlingId);
        if (rec == null) return;
        List<UUID> valid = orderedAreaIds == null ? List.of() : orderedAreaIds.stream()
                .filter(workAreas::containsKey)
                .toList();
        rec.setAssignedWorkAreaIds(valid);
        syncEarthlingDuties(rec);
    }

    /**
     * Resolves an Earthling's active Guard and Support duties from their highest-priority
     * assigned Guard Post / Mystic Shrine in {@code assignedWorkAreaIds}.
     */
    public void syncEarthlingDuties(EarthlingRecord rec) {
        if (rec == null) return;
        GuardDutyMode gMode = GuardDutyMode.NONE;
        UUID gEscort = null;
        SupportDutyMode sMode = SupportDutyMode.NONE;
        UUID sEscort = null;
        for (UUID wid : rec.getAssignedWorkAreaIds()) {
            WorkArea wa = getWorkArea(wid);
            if (wa == null) continue;
            if (wa.getType() == WorkAreaType.GUARD && gMode == GuardDutyMode.NONE) {
                gMode = wa.getGuardDutyFor(rec.getEarthlingId());
                gEscort = gMode == GuardDutyMode.ESCORT_EARTHLING ? wa.getGuardEscortTargetFor(rec.getEarthlingId()) : null;
            } else if (wa.getType() == WorkAreaType.SHRINE && sMode == SupportDutyMode.NONE) {
                sMode = wa.getSupportDutyFor(rec.getEarthlingId());
                sEscort = sMode == SupportDutyMode.ESCORT_EARTHLING ? wa.getSupportEscortTargetFor(rec.getEarthlingId()) : null;
            }
        }
        rec.setGuardDutyMode(gMode);
        rec.setGuardEscortTargetId(gEscort);
        rec.setSupportDutyMode(sMode);
        rec.setSupportEscortTargetId(sEscort);
    }

    // ---- Mine Shaft Gates ----
    public Collection<MineShaftGateRecord> getMineShaftGates() {
        return Collections.unmodifiableCollection(mineShaftGates.values());
    }

    public MineShaftGateRecord getMineShaftGate(UUID gateId) {
        return gateId == null ? null : mineShaftGates.get(gateId);
    }

    public MineShaftGateRecord findMineShaftGateAt(String dimension, BlockPos pos) {
        if (dimension == null || pos == null) return null;
        for (MineShaftGateRecord gate : mineShaftGates.values()) {
            if (dimension.equals(gate.getDimension()) && pos.equals(gate.getGatePos())) {
                return gate;
            }
        }
        return null;
    }

    public boolean upsertMineShaftGate(MineShaftGateRecord gate) {
        if (gate == null) return false;
        mineShaftGates.put(gate.getId(), gate);
        return true;
    }

    public MineShaftGateRecord registerMineShaftGate(String dimension, BlockPos pos, String name) {
        MineShaftGateRecord existing = findMineShaftGateAt(dimension, pos);
        if (existing != null) return existing;
        MineShaftGateRecord created = MineShaftGateRecord.createNew(name, dimension, pos);
        mineShaftGates.put(created.getId(), created);
        return created;
    }

    public boolean deleteMineShaftGate(UUID gateId) {
        if (gateId == null || mineShaftGates.remove(gateId) == null) return false;
        for (EarthlingRecord rec : earthlings.values()) {
            rec.removeAssignedMineGate(gateId);
        }
        return true;
    }

    public boolean removeMineShaftGateAt(String dimension, BlockPos pos) {
        MineShaftGateRecord existing = findMineShaftGateAt(dimension, pos);
        return existing != null && deleteMineShaftGate(existing.getId());
    }

    public void setEarthlingMineGates(UUID earthlingId, List<UUID> orderedGateIds) {
        EarthlingRecord rec = earthlings.get(earthlingId);
        if (rec == null) return;
        List<UUID> valid = orderedGateIds == null ? List.of() : orderedGateIds.stream()
                .filter(mineShaftGates::containsKey)
                .toList();
        rec.setAssignedMineGateIds(valid);
    }

    // ---- Chest Groups ----
    public Collection<ChestGroup> getChestGroups() {
        return Collections.unmodifiableCollection(chestGroups.values());
    }

    public List<ChestGroup> getChestGroupsInDimension(String dimension) {
        if (dimension == null || dimension.isBlank()) return List.of();
        return chestGroups.values().stream()
                .filter(g -> dimension.equals(g.getDimension()))
                .toList();
    }

    public ChestGroup getChestGroup(UUID groupId) {
        return groupId == null ? null : chestGroups.get(groupId);
    }

    public void upsertChestGroup(ChestGroup group) {
        if (group == null) return;
        chestGroups.put(group.getId(), group);
    }

    public boolean deleteChestGroup(UUID groupId) {
        if (groupId == null || chestGroups.remove(groupId) == null) return false;
        for (WorkArea area : workAreas.values()) {
            area.removeLinkedChestGroup(groupId);
        }
        for (MineShaftGateRecord gate : mineShaftGates.values()) {
            gate.removeLinkedChestGroup(groupId);
        }
        return true;
    }

    // ---- NBT Serialization ----
    public CompoundTag toNbt() {
        CompoundTag tag = new CompoundTag();
        tag.putUUID("Owner", ownerUuid);
        if (hasPlacedTotem()) {
            tag.putString("TotemDim", totemDimension);
            tag.putInt("TotemX", totemPos.getX());
            tag.putInt("TotemY", totemPos.getY());
            tag.putInt("TotemZ", totemPos.getZ());
        }
        if (pickedChestPos != null && pickedChestDim != null) {
            tag.putString("PickedChestDim", pickedChestDim);
            tag.putInt("PickedChestX", pickedChestPos.getX());
            tag.putInt("PickedChestY", pickedChestPos.getY());
            tag.putInt("PickedChestZ", pickedChestPos.getZ());
        }

        ListTag torchList = new ListTag();
        for (BrightTorchRecord t : brightTorches.values()) {
            torchList.add(t.toNbt());
        }
        tag.put("BrightTorches", torchList);

        ListTag earthlingList = new ListTag();
        for (EarthlingRecord e : earthlings.values()) {
            earthlingList.add(e.toNbt());
        }
        tag.put("Earthlings", earthlingList);

        ListTag areaList = new ListTag();
        for (WorkArea a : workAreas.values()) {
            areaList.add(a.toNbt());
        }
        tag.put("WorkAreas", areaList);

        ListTag gateList = new ListTag();
        for (MineShaftGateRecord g : mineShaftGates.values()) {
            gateList.add(g.toNbt());
        }
        tag.put("MineShaftGates", gateList);

        ListTag groupList = new ListTag();
        for (ChestGroup g : chestGroups.values()) {
            groupList.add(g.toNbt());
        }
        tag.put("ChestGroups", groupList);
        tag.put("Chronicle", chronicle.toNbt());
        tag.putBoolean("DarkThreatActivated", darkThreatActivated);
        tag.putLong("LastNightRaidTick", lastNightRaidGameTime);
        tag.putInt("RaidLevel", getRaidLevel());
        tag.putInt("RaidsWon", getRaidsWon());
        if (!activeRaidMobIds.isEmpty()) {
            ListTag activeRaidList = new ListTag();
            for (UUID id : activeRaidMobIds) {
                CompoundTag entry = new CompoundTag();
                entry.putUUID("Id", id);
                activeRaidList.add(entry);
            }
            tag.put("ActiveRaidMobs", activeRaidList);
            tag.putInt("ActiveRaidLevel", activeRaidLevel);
            if (activeRaidDimension != null && !activeRaidDimension.isBlank()) {
                tag.putString("ActiveRaidDim", activeRaidDimension);
            }
        }
        if (raidTimeRestorePending) {
            tag.putBoolean("RaidTimeRestorePending", true);
            tag.putLong("RaidSavedDayTime", raidSavedDayTime);
        }
        return tag;
    }

    public static PlayerSettlement fromNbt(CompoundTag tag) {
        UUID owner = tag.hasUUID("Owner") ? tag.getUUID("Owner") : UUID.randomUUID();
        PlayerSettlement s = new PlayerSettlement(owner);
        if (tag.contains("TotemDim") && tag.contains("TotemX")) {
            s.totemDimension = tag.getString("TotemDim");
            s.totemPos = new BlockPos(tag.getInt("TotemX"), tag.getInt("TotemY"), tag.getInt("TotemZ"));
        }
        if (tag.contains("PickedChestDim") && tag.contains("PickedChestX")) {
            s.pickedChestDim = tag.getString("PickedChestDim");
            s.pickedChestPos = new BlockPos(tag.getInt("PickedChestX"), tag.getInt("PickedChestY"), tag.getInt("PickedChestZ"));
        }
        ListTag torchList = tag.getList("BrightTorches", Tag.TAG_COMPOUND);
        for (int i = 0; i < torchList.size(); i++) {
            BrightTorchRecord rec = BrightTorchRecord.fromNbt(torchList.getCompound(i));
            s.brightTorches.put(rec.getId(), rec);
        }
        ListTag areaList = tag.getList("WorkAreas", Tag.TAG_COMPOUND);
        for (int i = 0; i < areaList.size(); i++) {
            CompoundTag areaTag = areaList.getCompound(i);
            if ("MINING".equalsIgnoreCase(areaTag.getString("Type"))) {
                continue;
            }
            WorkArea area = WorkArea.fromNbt(areaTag);
            // Clean reset: drop legacy map-created WorkAreas that are not anchored to a Job Working Object block
            if (!area.hasStationPos()) {
                continue;
            }
            s.workAreas.put(area.getId(), area);
        }
        ListTag gateList = tag.getList("MineShaftGates", Tag.TAG_COMPOUND);
        for (int i = 0; i < gateList.size(); i++) {
            MineShaftGateRecord gate = MineShaftGateRecord.fromNbt(gateList.getCompound(i));
            s.mineShaftGates.put(gate.getId(), gate);
        }
        ListTag earthlingList = tag.getList("Earthlings", Tag.TAG_COMPOUND);
        for (int i = 0; i < earthlingList.size(); i++) {
            EarthlingRecord rec = EarthlingRecord.fromNbt(earthlingList.getCompound(i));
            rec.setAssignedWorkAreaIds(rec.getAssignedWorkAreaIds().stream().filter(s.workAreas::containsKey).toList());
            rec.setAssignedMineGateIds(rec.getAssignedMineGateIds().stream().filter(s.mineShaftGates::containsKey).toList());
            s.earthlings.put(rec.getEarthlingId(), rec);
        }
        ListTag groupList = tag.getList("ChestGroups", Tag.TAG_COMPOUND);
        for (int i = 0; i < groupList.size(); i++) {
            ChestGroup group = ChestGroup.fromNbt(groupList.getCompound(i));
            s.chestGroups.put(group.getId(), group);
        }
        if (tag.contains("Chronicle", Tag.TAG_COMPOUND)) {
            s.chronicle = ChronicleProgress.fromNbt(tag.getCompound("Chronicle"));
        }
        if (tag.contains("DarkThreatActivated")) {
            s.darkThreatActivated = tag.getBoolean("DarkThreatActivated");
        } else {
            s.darkThreatActivated = !s.earthlings.isEmpty();
        }
        if (tag.contains("LastNightRaidTick")) {
            s.lastNightRaidGameTime = tag.getLong("LastNightRaidTick");
        }
        if (tag.contains("RaidLevel")) {
            s.raidLevel = Math.max(1, tag.getInt("RaidLevel"));
        }
        if (tag.contains("RaidsWon")) {
            s.raidsWon = Math.max(0, tag.getInt("RaidsWon"));
        }
        if (tag.contains("ActiveRaidMobs", Tag.TAG_LIST)) {
            ListTag activeRaidList = tag.getList("ActiveRaidMobs", Tag.TAG_COMPOUND);
            for (int i = 0; i < activeRaidList.size(); i++) {
                CompoundTag entry = activeRaidList.getCompound(i);
                if (entry.hasUUID("Id")) {
                    s.activeRaidMobIds.add(entry.getUUID("Id"));
                }
            }
            s.activeRaidLevel = Math.max(0, tag.getInt("ActiveRaidLevel"));
            if (tag.contains("ActiveRaidDim")) {
                s.activeRaidDimension = tag.getString("ActiveRaidDim");
            }
        }
        if (tag.getBoolean("RaidTimeRestorePending")) {
            s.raidTimeRestorePending = true;
            s.raidSavedDayTime = tag.getLong("RaidSavedDayTime");
        }
        if (s.hasPlacedTotem() || !s.earthlings.isEmpty()) {
            s.chronicle.unlockChapter(ChronicleProgress.Chapter.CH1_AWAKENED_PROMISE);
        }
        return s;
    }
}

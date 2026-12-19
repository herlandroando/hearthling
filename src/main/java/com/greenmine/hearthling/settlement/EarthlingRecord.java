package com.greenmine.hearthling.settlement;

import com.greenmine.hearthling.earthling.task.EarthlingWorkState;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * Persistent roster entry for a named Earthling owned by a player's Totem settlement.
 */
public final class EarthlingRecord {
    public enum Status {
        ACTIVE,
        STORED,
        FALLEN;

        public static Status byNameOrDefault(String s, Status fallback) {
            if (s == null || s.isBlank()) return fallback;
            try {
                return valueOf(s.trim().toUpperCase());
            } catch (IllegalArgumentException ignored) {
                return fallback;
            }
        }
    }

    private final UUID earthlingId;
    private UUID activeEntityId; // nullable when STORED or FALLEN
    private String name;
    private Status status;
    private int hpTier; // 0..4
    private int hasteTier; // 0..4
    private int aegisTier; // 0..4
    private final List<UUID> assignedWorkAreaIds = new ArrayList<>();
    private final List<UUID> assignedMineGateIds = new ArrayList<>();
    private CompoundTag serializedNbt = new CompoundTag();
    private String lastDimension = "minecraft:overworld";
    private BlockPos lastPos = BlockPos.ZERO;
    private float lastHp = 30.0f;
    private float lastMood = 100.0f;
    private boolean lastScared = false;
    private boolean lastGuardAlert = false;
    private EarthlingWorkState lastWorkState = EarthlingWorkState.IDLE;
    private GuardDutyMode guardDutyMode = GuardDutyMode.NONE;
    private UUID guardEscortTargetId;
    private SupportDutyMode supportDutyMode = SupportDutyMode.NONE;
    private UUID supportEscortTargetId;
    private int lastArcaneCharge = 0;

    public EarthlingRecord(UUID earthlingId, String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Earthling name must not be blank");
        }
        this.earthlingId = earthlingId != null ? earthlingId : UUID.randomUUID();
        this.name = name.trim();
        this.status = Status.STORED;
        this.hpTier = 0;
        this.hasteTier = 0;
        this.aegisTier = 0;
    }

    public UUID getEarthlingId() { return earthlingId; }
    public UUID getActiveEntityId() { return activeEntityId; }
    public void setActiveEntityId(UUID activeEntityId) { this.activeEntityId = activeEntityId; }
    public String getName() { return name; }
    public void setName(String name) {
        if (name != null && !name.isBlank()) {
            this.name = name.trim();
        }
    }
    public Status getStatus() { return status; }
    public void setStatus(Status status) {
        if (status != null) this.status = status;
    }
    public int getHpTier() { return hpTier; }
    public void setHpTier(int hpTier) {
        this.hpTier = Math.max(0, Math.min(HpUpgradeTier.AWAKENED_MAX_TIER, hpTier));
    }
    public double getMaxHealth() {
        return HpUpgradeTier.byTier(hpTier).getMaxHealth();
    }
    public int getHasteTier() { return hasteTier; }
    public void setHasteTier(int hasteTier) {
        this.hasteTier = Math.max(0, Math.min(InfusionTrack.AWAKENED_MAX_TIER, hasteTier));
    }
    public int getAegisTier() { return aegisTier; }
    public void setAegisTier(int aegisTier) {
        this.aegisTier = Math.max(0, Math.min(InfusionTrack.AWAKENED_MAX_TIER, aegisTier));
    }
    public int getTierForTrack(InfusionTrack track) {
        return switch (track) {
            case VITALITY -> hpTier;
            case HASTE -> hasteTier;
            case AEGIS -> aegisTier;
        };
    }

    public List<UUID> getAssignedWorkAreaIds() {
        return Collections.unmodifiableList(assignedWorkAreaIds);
    }

    public void setAssignedWorkAreaIds(List<UUID> ids) {
        assignedWorkAreaIds.clear();
        if (ids == null) return;
        for (UUID id : ids) {
            if (id != null && !assignedWorkAreaIds.contains(id)) {
                assignedWorkAreaIds.add(id);
            }
        }
    }

    public void addAssignedWorkArea(UUID areaId) {
        if (areaId != null && !assignedWorkAreaIds.contains(areaId)) {
            assignedWorkAreaIds.add(areaId);
        }
    }

    public void removeAssignedWorkArea(UUID areaId) {
        assignedWorkAreaIds.remove(areaId);
    }

    public List<UUID> getAssignedMineGateIds() {
        return Collections.unmodifiableList(assignedMineGateIds);
    }

    public void setAssignedMineGateIds(List<UUID> ids) {
        assignedMineGateIds.clear();
        if (ids == null) return;
        for (UUID id : ids) {
            if (id != null && !assignedMineGateIds.contains(id)) {
                assignedMineGateIds.add(id);
            }
        }
    }

    public void addAssignedMineGate(UUID gateId) {
        if (gateId != null && !assignedMineGateIds.contains(gateId)) {
            assignedMineGateIds.add(gateId);
        }
    }

    public void removeAssignedMineGate(UUID gateId) {
        assignedMineGateIds.remove(gateId);
    }

    public CompoundTag getSerializedNbt() { return serializedNbt; }
    public void setSerializedNbt(CompoundTag nbt) {
        this.serializedNbt = nbt != null ? nbt.copy() : new CompoundTag();
    }

    public String getLastDimension() { return lastDimension; }
    public void setLastDimension(String lastDimension) {
        if (lastDimension != null) this.lastDimension = lastDimension;
    }
    public BlockPos getLastPos() { return lastPos; }
    public void setLastPos(BlockPos lastPos) {
        if (lastPos != null) this.lastPos = lastPos.immutable();
    }
    public float getLastHp() { return lastHp; }
    public void setLastHp(float lastHp) { this.lastHp = Math.max(0.0f, lastHp); }
    public float getLastMood() { return lastMood; }
    public void setLastMood(float lastMood) { this.lastMood = Math.max(0.0f, Math.min(100.0f, lastMood)); }
    public boolean isLastScared() { return lastScared; }
    public void setLastScared(boolean lastScared) { this.lastScared = lastScared; }
    public boolean isLastGuardAlert() { return lastGuardAlert; }
    public void setLastGuardAlert(boolean lastGuardAlert) { this.lastGuardAlert = lastGuardAlert; }
    public EarthlingWorkState getLastWorkState() { return lastWorkState; }
    public void setLastWorkState(EarthlingWorkState lastWorkState) {
        this.lastWorkState = lastWorkState != null ? lastWorkState : EarthlingWorkState.IDLE;
    }
    public GuardDutyMode getGuardDutyMode() { return guardDutyMode; }
    public void setGuardDutyMode(GuardDutyMode guardDutyMode) {
        this.guardDutyMode = guardDutyMode != null ? guardDutyMode : GuardDutyMode.NONE;
    }
    public UUID getGuardEscortTargetId() { return guardEscortTargetId; }
    public void setGuardEscortTargetId(UUID guardEscortTargetId) {
        this.guardEscortTargetId = guardEscortTargetId;
    }
    public SupportDutyMode getSupportDutyMode() { return supportDutyMode; }
    public void setSupportDutyMode(SupportDutyMode supportDutyMode) {
        this.supportDutyMode = supportDutyMode != null ? supportDutyMode : SupportDutyMode.NONE;
    }
    public UUID getSupportEscortTargetId() { return supportEscortTargetId; }
    public void setSupportEscortTargetId(UUID supportEscortTargetId) {
        this.supportEscortTargetId = supportEscortTargetId;
    }
    public int getLastArcaneCharge() { return lastArcaneCharge; }
    public void setLastArcaneCharge(int lastArcaneCharge) {
        this.lastArcaneCharge = Math.max(0, Math.min(100, lastArcaneCharge));
    }

    public CompoundTag toNbt() {
        CompoundTag tag = new CompoundTag();
        tag.putUUID("EarthlingId", earthlingId);
        if (activeEntityId != null) {
            tag.putUUID("ActiveEntityId", activeEntityId);
        }
        tag.putString("Name", name);
        tag.putString("Status", status.name());
        tag.putInt("HpTier", hpTier);
        tag.putInt("HasteTier", hasteTier);
        tag.putInt("AegisTier", aegisTier);

        ListTag areas = new ListTag();
        for (UUID id : assignedWorkAreaIds) {
            areas.add(StringTag.valueOf(id.toString()));
        }
        tag.put("WorkAreas", areas);
        ListTag gates = new ListTag();
        for (UUID id : assignedMineGateIds) {
            gates.add(StringTag.valueOf(id.toString()));
        }
        tag.put("MineGates", gates);
        tag.put("EntityNbt", serializedNbt.copy());
        tag.putString("LastDim", lastDimension);
        tag.putInt("LastX", lastPos.getX());
        tag.putInt("LastY", lastPos.getY());
        tag.putInt("LastZ", lastPos.getZ());
        tag.putFloat("LastHp", lastHp);
        tag.putFloat("LastMood", lastMood);
        tag.putBoolean("LastScared", lastScared);
        tag.putBoolean("LastGuardAlert", lastGuardAlert);
        tag.putInt("LastWorkState", lastWorkState.ordinal());
        tag.putString("GuardDutyMode", guardDutyMode.name());
        if (guardEscortTargetId != null) {
            tag.putUUID("GuardEscortTarget", guardEscortTargetId);
        }
        tag.putString("SupportDutyMode", supportDutyMode.name());
        if (supportEscortTargetId != null) {
            tag.putUUID("SupportEscortTarget", supportEscortTargetId);
        }
        tag.putInt("LastArcaneCharge", lastArcaneCharge);
        return tag;
    }

    public static EarthlingRecord fromNbt(CompoundTag tag) {
        UUID id = tag.hasUUID("EarthlingId") ? tag.getUUID("EarthlingId") : UUID.randomUUID();
        String name = tag.getString("Name");
        if (name.isBlank()) name = "Earthling";
        EarthlingRecord rec = new EarthlingRecord(id, name);
        if (tag.hasUUID("ActiveEntityId")) {
            rec.setActiveEntityId(tag.getUUID("ActiveEntityId"));
        }
        rec.setStatus(Status.byNameOrDefault(tag.getString("Status"), Status.STORED));
        rec.setHpTier(tag.getInt("HpTier"));
        rec.setHasteTier(tag.getInt("HasteTier"));
        rec.setAegisTier(tag.getInt("AegisTier"));

        ListTag areas = tag.getList("WorkAreas", Tag.TAG_STRING);
        List<UUID> areaIds = new ArrayList<>();
        for (int i = 0; i < areas.size(); i++) {
            try {
                areaIds.add(UUID.fromString(areas.getString(i)));
            } catch (IllegalArgumentException ignored) {}
        }
        rec.setAssignedWorkAreaIds(areaIds);
        ListTag gates = tag.getList("MineGates", Tag.TAG_STRING);
        List<UUID> gateIds = new ArrayList<>();
        for (int i = 0; i < gates.size(); i++) {
            try {
                gateIds.add(UUID.fromString(gates.getString(i)));
            } catch (IllegalArgumentException ignored) {}
        }
        rec.setAssignedMineGateIds(gateIds);
        if (tag.contains("EntityNbt")) {
            rec.setSerializedNbt(tag.getCompound("EntityNbt"));
        }
        if (tag.contains("LastDim")) {
            rec.setLastDimension(tag.getString("LastDim"));
        }
        rec.setLastPos(new BlockPos(tag.getInt("LastX"), tag.getInt("LastY"), tag.getInt("LastZ")));
        rec.setLastHp(tag.contains("LastHp") ? tag.getFloat("LastHp") : (float) rec.getMaxHealth());
        rec.setLastMood(tag.contains("LastMood") ? tag.getFloat("LastMood") : 100.0f);
        rec.setLastScared(tag.getBoolean("LastScared"));
        rec.setLastGuardAlert(tag.getBoolean("LastGuardAlert"));
        if (tag.contains("LastWorkState")) {
            rec.setLastWorkState(EarthlingWorkState.byIndex(tag.getInt("LastWorkState")));
        }
        if (tag.contains("GuardDutyMode")) {
            rec.setGuardDutyMode(GuardDutyMode.byNameOrDefault(tag.getString("GuardDutyMode"), GuardDutyMode.NONE));
        }
        if (tag.hasUUID("GuardEscortTarget")) {
            rec.setGuardEscortTargetId(tag.getUUID("GuardEscortTarget"));
        }
        if (tag.contains("SupportDutyMode")) {
            rec.setSupportDutyMode(SupportDutyMode.byNameOrDefault(tag.getString("SupportDutyMode"), SupportDutyMode.NONE));
        }
        if (tag.hasUUID("SupportEscortTarget")) {
            rec.setSupportEscortTargetId(tag.getUUID("SupportEscortTarget"));
        }
        if (tag.contains("LastArcaneCharge")) {
            rec.setLastArcaneCharge(tag.getInt("LastArcaneCharge"));
        }
        return rec;
    }
}

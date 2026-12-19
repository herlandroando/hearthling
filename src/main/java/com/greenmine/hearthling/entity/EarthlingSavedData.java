package com.greenmine.hearthling.entity;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Overworld-persisted tracking of active Earthlings per player and pending recovery data
 * if an Earthling retreats while its Totem was not in the owner's direct inventory.
 */
public final class EarthlingSavedData extends SavedData {
    private static final String DATA_NAME = "hearthling_earthlings";

    // ownerUuid -> set of active Earthling entity UUIDs
    private final Map<UUID, Set<UUID>> activeByOwner = new HashMap<>();
    // totemUid -> serialized EarthlingData waiting to be claimed by that Totem
    private final Map<UUID, CompoundTag> pendingRecoveries = new HashMap<>();
    // totemUid -> active Earthling entity UUID
    private final Map<UUID, UUID> activeEntityByTotem = new HashMap<>();

    public static EarthlingSavedData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(EarthlingSavedData::new, EarthlingSavedData::load, null),
                DATA_NAME
        );
    }

    public EarthlingSavedData() {}

    public static EarthlingSavedData load(CompoundTag tag, HolderLookup.Provider registries) {
        EarthlingSavedData data = new EarthlingSavedData();
        if (tag.contains("ActiveByOwner")) {
            CompoundTag ownersTag = tag.getCompound("ActiveByOwner");
            for (String ownerKey : ownersTag.getAllKeys()) {
                try {
                    UUID ownerId = UUID.fromString(ownerKey);
                    CompoundTag setTag = ownersTag.getCompound(ownerKey);
                    Set<UUID> entities = new HashSet<>();
                    for (String entKey : setTag.getAllKeys()) {
                        entities.add(UUID.fromString(entKey));
                    }
                    if (!entities.isEmpty()) {
                        data.activeByOwner.put(ownerId, entities);
                    }
                } catch (IllegalArgumentException ignored) {}
            }
        }
        if (tag.contains("ActiveByTotem")) {
            CompoundTag totemsTag = tag.getCompound("ActiveByTotem");
            for (String totemKey : totemsTag.getAllKeys()) {
                try {
                    data.activeEntityByTotem.put(UUID.fromString(totemKey), totemsTag.getUUID(totemKey));
                } catch (IllegalArgumentException ignored) {}
            }
        }
        if (tag.contains("PendingRecoveries")) {
            CompoundTag recTag = tag.getCompound("PendingRecoveries");
            for (String totemKey : recTag.getAllKeys()) {
                try {
                    data.pendingRecoveries.put(UUID.fromString(totemKey), recTag.getCompound(totemKey).copy());
                } catch (IllegalArgumentException ignored) {}
            }
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag ownersTag = new CompoundTag();
        for (Map.Entry<UUID, Set<UUID>> e : activeByOwner.entrySet()) {
            if (e.getValue().isEmpty()) continue;
            CompoundTag setTag = new CompoundTag();
            for (UUID ent : e.getValue()) {
                setTag.putBoolean(ent.toString(), true);
            }
            ownersTag.put(e.getKey().toString(), setTag);
        }
        tag.put("ActiveByOwner", ownersTag);

        CompoundTag totemsTag = new CompoundTag();
        for (Map.Entry<UUID, UUID> e : activeEntityByTotem.entrySet()) {
            totemsTag.putUUID(e.getKey().toString(), e.getValue());
        }
        tag.put("ActiveByTotem", totemsTag);

        CompoundTag recTag = new CompoundTag();
        for (Map.Entry<UUID, CompoundTag> e : pendingRecoveries.entrySet()) {
            recTag.put(e.getKey().toString(), e.getValue());
        }
        tag.put("PendingRecoveries", recTag);
        return tag;
    }

    public int countActiveForOwner(UUID ownerId) {
        Set<UUID> set = activeByOwner.get(ownerId);
        return set == null ? 0 : set.size();
    }

    public Set<UUID> getActiveEntitiesForOwner(UUID ownerId) {
        Set<UUID> set = activeByOwner.get(ownerId);
        return set == null ? Set.of() : Set.copyOf(set);
    }

    public void registerActive(UUID ownerId, UUID totemUid, UUID entityId) {
        if (ownerId != null && entityId != null) {
            activeByOwner.computeIfAbsent(ownerId, k -> new HashSet<>()).add(entityId);
        }
        if (totemUid != null && entityId != null) {
            activeEntityByTotem.put(totemUid, entityId);
        }
        setDirty();
    }

    public void unregisterActive(UUID ownerId, UUID totemUid, UUID entityId) {
        if (ownerId != null && entityId != null) {
            Set<UUID> set = activeByOwner.get(ownerId);
            if (set != null) {
                set.remove(entityId);
                if (set.isEmpty()) {
                    activeByOwner.remove(ownerId);
                }
            }
        }
        if (totemUid != null) {
            UUID current = activeEntityByTotem.get(totemUid);
            if (entityId == null || entityId.equals(current)) {
                activeEntityByTotem.remove(totemUid);
            }
        }
        setDirty();
    }

    public UUID getActiveEntityForTotem(UUID totemUid) {
        return totemUid == null ? null : activeEntityByTotem.get(totemUid);
    }

    public void putPendingRecovery(UUID totemUid, CompoundTag earthlingNbt) {
        if (totemUid != null && earthlingNbt != null) {
            pendingRecoveries.put(totemUid, earthlingNbt.copy());
            setDirty();
        }
    }

    public CompoundTag popPendingRecovery(UUID totemUid) {
        if (totemUid == null) return null;
        CompoundTag tag = pendingRecoveries.remove(totemUid);
        if (tag != null) {
            setDirty();
        }
        return tag;
    }
}

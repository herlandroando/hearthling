package com.greenmine.hearthling.settlement;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Overworld-persisted SavedData storing every player's Hearthling settlement:
 * placed Totem, Bright Torches, named Earthlings, and shared Work Areas.
 */
public final class SettlementSavedData extends SavedData {
    private static final String DATA_NAME = "hearthling_settlements";

    private final Map<UUID, PlayerSettlement> settlements = new HashMap<>();

    public static SettlementSavedData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(SettlementSavedData::new, SettlementSavedData::load, null),
                DATA_NAME
        );
    }

    public SettlementSavedData() {}

    public static SettlementSavedData load(CompoundTag tag, HolderLookup.Provider registries) {
        SettlementSavedData data = new SettlementSavedData();
        ListTag list = tag.getList("Settlements", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            PlayerSettlement ps = PlayerSettlement.fromNbt(list.getCompound(i));
            data.settlements.put(ps.getOwnerUuid(), ps);
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (PlayerSettlement ps : settlements.values()) {
            list.add(ps.toNbt());
        }
        tag.put("Settlements", list);
        return tag;
    }

    public PlayerSettlement getOrCreate(UUID ownerUuid) {
        return settlements.computeIfAbsent(ownerUuid, id -> {
            setDirty();
            return new PlayerSettlement(id);
        });
    }

    public PlayerSettlement getIfPresent(UUID ownerUuid) {
        return ownerUuid == null ? null : settlements.get(ownerUuid);
    }

    public Collection<PlayerSettlement> getAllSettlements() {
        return Collections.unmodifiableCollection(settlements.values());
    }

    public PlayerSettlement findOwnerOfTotem(String dimension, BlockPos pos) {
        if (dimension == null || pos == null) return null;
        for (PlayerSettlement ps : settlements.values()) {
            if (ps.hasPlacedTotem() && dimension.equals(ps.getTotemDimension()) && pos.equals(ps.getTotemPos())) {
                return ps;
            }
        }
        return null;
    }

    public record TorchOwnerMatch(PlayerSettlement settlement, BrightTorchRecord torch) {}

    public TorchOwnerMatch findBrightTorchAt(String dimension, BlockPos pos) {
        if (dimension == null || pos == null) return null;
        for (PlayerSettlement ps : settlements.values()) {
            BrightTorchRecord rec = ps.findBrightTorchAt(dimension, pos);
            if (rec != null) {
                return new TorchOwnerMatch(ps, rec);
            }
        }
        return null;
    }

    public record GateOwnerMatch(PlayerSettlement settlement, MineShaftGateRecord gate) {}

    public GateOwnerMatch findMineShaftGateAt(String dimension, BlockPos pos) {
        if (dimension == null || pos == null) return null;
        for (PlayerSettlement ps : settlements.values()) {
            MineShaftGateRecord gate = ps.findMineShaftGateAt(dimension, pos);
            if (gate != null) {
                return new GateOwnerMatch(ps, gate);
            }
        }
        return null;
    }

    public record StationOwnerMatch(PlayerSettlement settlement, WorkArea area) {}

    public StationOwnerMatch findWorkStationAt(String dimension, BlockPos pos) {
        if (dimension == null || pos == null) return null;
        for (PlayerSettlement ps : settlements.values()) {
            WorkArea area = ps.findWorkAreaByStationPos(dimension, pos);
            if (area != null) {
                return new StationOwnerMatch(ps, area);
            }
        }
        return null;
    }
}

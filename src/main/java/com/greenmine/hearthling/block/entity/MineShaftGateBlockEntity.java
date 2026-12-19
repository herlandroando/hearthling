package com.greenmine.hearthling.block.entity;

import com.greenmine.hearthling.registry.ModBlockEntities;
import com.greenmine.hearthling.settlement.MineShaftGateRecord;
import com.greenmine.hearthling.settlement.MineShaftRopeService;
import com.greenmine.hearthling.settlement.PlayerSettlement;
import com.greenmine.hearthling.settlement.SettlementSavedData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.UUID;

/**
 * Stores owning player UUID and linked MineShaftGateRecord ID on a placed Mine Shaft Gate block.
 */
public final class MineShaftGateBlockEntity extends BlockEntity {
    private UUID ownerUuid;
    private UUID gateId;
    private String gateName = "";
    private boolean customNamed = false;
    private int ropeSyncTick = 0;

    public MineShaftGateBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.MINE_SHAFT_GATE.get(), pos, state);
    }

    public UUID getOwnerUuid() {
        return ownerUuid;
    }

    public void setOwnerUuid(UUID ownerUuid) {
        this.ownerUuid = ownerUuid;
        setChanged();
    }

    public UUID getGateId() {
        return gateId;
    }

    public void setGateId(UUID gateId) {
        this.gateId = gateId;
        setChanged();
    }

    public String getGateName() { return gateName; }
    public boolean isCustomNamed() { return customNamed && gateName != null && !gateName.isBlank(); }

    public void setGateName(String gateName, boolean customNamed) {
        this.gateName = gateName != null ? gateName.trim() : "";
        this.customNamed = customNamed && !this.gateName.isBlank();
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (ownerUuid != null) {
            tag.putUUID("OwnerUuid", ownerUuid);
        }
        if (gateId != null) {
            tag.putUUID("GateId", gateId);
        }
        if (gateName != null && !gateName.isBlank()) {
            tag.putString("GateName", gateName);
        }
        tag.putBoolean("CustomNamed", customNamed);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.hasUUID("OwnerUuid")) {
            this.ownerUuid = tag.getUUID("OwnerUuid");
        }
        if (tag.hasUUID("GateId")) {
            this.gateId = tag.getUUID("GateId");
        }
        this.gateName = tag.getString("GateName");
        this.customNamed = tag.getBoolean("CustomNamed");
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        if (gateName != null && !gateName.isBlank()) tag.putString("GateName", gateName);
        tag.putBoolean("CustomNamed", customNamed);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, MineShaftGateBlockEntity be) {
        if (!(level instanceof ServerLevel sl) || sl.isClientSide) {
            return;
        }
        be.ropeSyncTick++;
        if (be.ropeSyncTick < 20) {
            return;
        }
        be.ropeSyncTick = 0;
        String dim = sl.dimension().location().toString();
        SettlementSavedData data = SettlementSavedData.get(sl.getServer());
        MineShaftGateRecord gate = null;
        if (be.ownerUuid != null) {
            PlayerSettlement ps = data.getIfPresent(be.ownerUuid);
            if (ps != null) {
                gate = be.gateId != null ? ps.getMineShaftGate(be.gateId) : ps.findMineShaftGateAt(dim, pos);
            }
        }
        if (gate == null) {
            SettlementSavedData.GateOwnerMatch match = data.findMineShaftGateAt(dim, pos);
            if (match != null) {
                gate = match.gate();
            }
        }
        if (gate != null && gate.isRopeShaft()) {
            MineShaftRopeService.syncShaftRopes(sl, gate);
        }
    }
}

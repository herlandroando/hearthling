package com.greenmine.hearthling.network;

import com.greenmine.hearthling.HearthlingMod;
import com.greenmine.hearthling.client.ClientPacketHandlers;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Syncs a player's full settlement snapshot to the Rune Stone screen (or opens it).
 */
public final class S2CSettlementSnapshotPacket implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<S2CSettlementSnapshotPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "s2c_settlement_snapshot"));
    public static final StreamCodec<RegistryFriendlyByteBuf, S2CSettlementSnapshotPacket> STREAM_CODEC =
            StreamCodec.ofMember(S2CSettlementSnapshotPacket::encode, S2CSettlementSnapshotPacket::decode);

    private final String dimension;
    private final BlockPos mapCenter;
    private final CompoundTag settlementNbt;
    private final boolean openScreen;
    private final String feedback;

    public S2CSettlementSnapshotPacket(String dimension, BlockPos mapCenter, CompoundTag settlementNbt, boolean openScreen, String feedback) {
        this.dimension = dimension != null ? dimension : "minecraft:overworld";
        this.mapCenter = mapCenter != null ? mapCenter : BlockPos.ZERO;
        this.settlementNbt = settlementNbt != null ? settlementNbt : new CompoundTag();
        this.openScreen = openScreen;
        this.feedback = feedback != null ? feedback : "";
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void encode(S2CSettlementSnapshotPacket msg, FriendlyByteBuf buf) {
        buf.writeUtf(msg.dimension, 128);
        buf.writeBlockPos(msg.mapCenter);
        buf.writeNbt(msg.settlementNbt);
        buf.writeBoolean(msg.openScreen);
        buf.writeUtf(msg.feedback, 256);
    }

    public static S2CSettlementSnapshotPacket decode(FriendlyByteBuf buf) {
        String dim = buf.readUtf(128);
        BlockPos center = buf.readBlockPos();
        CompoundTag nbt = buf.readNbt();
        boolean open = buf.readBoolean();
        String fb = buf.readUtf(256);
        return new S2CSettlementSnapshotPacket(dim, center, nbt, open, fb);
    }

    public static void handle(S2CSettlementSnapshotPacket msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> ClientPacketHandlers.handleSettlementSnapshot(
                msg.dimension, msg.mapCenter, msg.settlementNbt, msg.openScreen, msg.feedback));
    }
}

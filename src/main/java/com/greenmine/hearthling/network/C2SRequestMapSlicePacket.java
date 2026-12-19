package com.greenmine.hearthling.network;

import com.greenmine.hearthling.HearthlingMod;
import com.greenmine.hearthling.settlement.MapSliceSampler;
import com.greenmine.hearthling.settlement.PlayerSettlement;
import com.greenmine.hearthling.settlement.SettlementSavedData;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Requests a Fog-of-War map slice centered at (centerX, sliceY, centerZ) with zoom step.
 */
public final class C2SRequestMapSlicePacket implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<C2SRequestMapSlicePacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "c2s_request_map_slice"));
    public static final StreamCodec<RegistryFriendlyByteBuf, C2SRequestMapSlicePacket> STREAM_CODEC =
            StreamCodec.ofMember(C2SRequestMapSlicePacket::encode, C2SRequestMapSlicePacket::decode);

    private final int centerX;
    private final int sliceY;
    private final int centerZ;
    private final int step;
    private final boolean surfaceMode;

    public C2SRequestMapSlicePacket(int centerX, int sliceY, int centerZ, int step, boolean surfaceMode) {
        this.centerX = centerX;
        this.sliceY = sliceY;
        this.centerZ = centerZ;
        this.step = Math.max(1, Math.min(4, step));
        this.surfaceMode = surfaceMode;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void encode(C2SRequestMapSlicePacket msg, FriendlyByteBuf buf) {
        buf.writeInt(msg.centerX);
        buf.writeInt(msg.sliceY);
        buf.writeInt(msg.centerZ);
        buf.writeVarInt(msg.step);
        buf.writeBoolean(msg.surfaceMode);
    }

    public static C2SRequestMapSlicePacket decode(FriendlyByteBuf buf) {
        return new C2SRequestMapSlicePacket(
                buf.readInt(),
                buf.readInt(),
                buf.readInt(),
                buf.readVarInt(),
                buf.readBoolean()
        );
    }

    public static void handle(C2SRequestMapSlicePacket msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (!(ctx.player() instanceof ServerPlayer sp)) return;
            ServerLevel sl = sp.serverLevel();
            PlayerSettlement settlement = SettlementSavedData.get(sl.getServer()).getOrCreate(sp.getUUID());
            int[] pixels = MapSliceSampler.sampleSlice(sl, settlement,
                    msg.centerX, msg.sliceY, msg.centerZ, msg.step, msg.surfaceMode);
            PacketDistributor.sendToPlayer(
                    sp,
                    new S2CMapSlicePacket(msg.centerX, msg.sliceY, msg.centerZ, msg.step, msg.surfaceMode, pixels)
            );
        });
    }
}

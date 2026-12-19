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

import java.util.UUID;

/**
 * Opens or refreshes the Job Working Object station screen on the client.
 */
public final class S2COpenWorkStationScreenPacket implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<S2COpenWorkStationScreenPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "s2c_open_work_station_screen"));
    public static final StreamCodec<RegistryFriendlyByteBuf, S2COpenWorkStationScreenPacket> STREAM_CODEC =
            StreamCodec.ofMember(S2COpenWorkStationScreenPacket::encode, S2COpenWorkStationScreenPacket::decode);

    private final BlockPos stationPos;
    private final UUID areaId;
    private final CompoundTag settlementNbt;
    private final CompoundTag stationSummaryNbt;
    private final String feedbackMessage;

    public S2COpenWorkStationScreenPacket(
            BlockPos stationPos,
            UUID areaId,
            CompoundTag settlementNbt,
            CompoundTag stationSummaryNbt,
            String feedbackMessage
    ) {
        this.stationPos = stationPos != null ? stationPos : BlockPos.ZERO;
        this.areaId = areaId;
        this.settlementNbt = settlementNbt != null ? settlementNbt : new CompoundTag();
        this.stationSummaryNbt = stationSummaryNbt != null ? stationSummaryNbt : new CompoundTag();
        this.feedbackMessage = feedbackMessage != null ? feedbackMessage : "";
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void encode(S2COpenWorkStationScreenPacket msg, FriendlyByteBuf buf) {
        buf.writeBlockPos(msg.stationPos);
        buf.writeBoolean(msg.areaId != null);
        if (msg.areaId != null) buf.writeUUID(msg.areaId);
        buf.writeNbt(msg.settlementNbt);
        buf.writeNbt(msg.stationSummaryNbt);
        buf.writeUtf(msg.feedbackMessage, 256);
    }

    public static S2COpenWorkStationScreenPacket decode(FriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        UUID id = buf.readBoolean() ? buf.readUUID() : null;
        CompoundTag settlement = buf.readNbt();
        CompoundTag summary = buf.readNbt();
        String feedback = buf.readUtf(256);
        return new S2COpenWorkStationScreenPacket(pos, id, settlement, summary, feedback);
    }

    public static void handle(S2COpenWorkStationScreenPacket msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> ClientPacketHandlers.handleOpenWorkStationScreen(
                msg.stationPos, msg.areaId, msg.settlementNbt, msg.stationSummaryNbt, msg.feedbackMessage));
    }
}

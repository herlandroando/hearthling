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
 * Opens or refreshes the Mine Shaft Gate screen on the client with the player's settlement snapshot.
 */
public final class S2COpenMineGateScreenPacket implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<S2COpenMineGateScreenPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "s2c_open_mine_gate_screen"));
    public static final StreamCodec<RegistryFriendlyByteBuf, S2COpenMineGateScreenPacket> STREAM_CODEC =
            StreamCodec.ofMember(S2COpenMineGateScreenPacket::encode, S2COpenMineGateScreenPacket::decode);

    private final BlockPos gatePos;
    private final UUID gateId;
    private final CompoundTag settlementNbt;
    private final String feedbackMessage;

    public S2COpenMineGateScreenPacket(BlockPos gatePos, UUID gateId, CompoundTag settlementNbt, String feedbackMessage) {
        this.gatePos = gatePos != null ? gatePos : BlockPos.ZERO;
        this.gateId = gateId;
        this.settlementNbt = settlementNbt != null ? settlementNbt : new CompoundTag();
        this.feedbackMessage = feedbackMessage != null ? feedbackMessage : "";
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void encode(S2COpenMineGateScreenPacket msg, FriendlyByteBuf buf) {
        buf.writeBlockPos(msg.gatePos);
        buf.writeBoolean(msg.gateId != null);
        if (msg.gateId != null) {
            buf.writeUUID(msg.gateId);
        }
        buf.writeNbt(msg.settlementNbt);
        buf.writeUtf(msg.feedbackMessage, 256);
    }

    public static S2COpenMineGateScreenPacket decode(FriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        UUID id = buf.readBoolean() ? buf.readUUID() : null;
        CompoundTag nbt = buf.readNbt();
        String feedback = buf.readUtf(256);
        return new S2COpenMineGateScreenPacket(pos, id, nbt, feedback);
    }

    public static void handle(S2COpenMineGateScreenPacket msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> ClientPacketHandlers.handleOpenMineGateScreen(
                msg.gatePos, msg.gateId, msg.settlementNbt, msg.feedbackMessage));
    }
}

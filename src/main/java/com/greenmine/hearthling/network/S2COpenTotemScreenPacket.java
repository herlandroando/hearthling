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
 * Opens or refreshes the Hearthling Totem UI on the client with the player's latest settlement snapshot.
 */
public final class S2COpenTotemScreenPacket implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<S2COpenTotemScreenPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "s2c_open_totem_screen"));
    public static final StreamCodec<RegistryFriendlyByteBuf, S2COpenTotemScreenPacket> STREAM_CODEC =
            StreamCodec.ofMember(S2COpenTotemScreenPacket::encode, S2COpenTotemScreenPacket::decode);

    private final BlockPos totemPos;
    private final CompoundTag settlementNbt;
    private final String feedbackMessage;

    public S2COpenTotemScreenPacket(BlockPos totemPos, CompoundTag settlementNbt) {
        this(totemPos, settlementNbt, "");
    }

    public S2COpenTotemScreenPacket(BlockPos totemPos, CompoundTag settlementNbt, String feedbackMessage) {
        this.totemPos = totemPos != null ? totemPos : BlockPos.ZERO;
        this.settlementNbt = settlementNbt != null ? settlementNbt : new CompoundTag();
        this.feedbackMessage = feedbackMessage != null ? feedbackMessage : "";
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void encode(S2COpenTotemScreenPacket msg, FriendlyByteBuf buf) {
        buf.writeBlockPos(msg.totemPos);
        buf.writeNbt(msg.settlementNbt);
        buf.writeUtf(msg.feedbackMessage, 256);
    }

    public static S2COpenTotemScreenPacket decode(FriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        CompoundTag nbt = buf.readNbt();
        String feedback = buf.readUtf(256);
        return new S2COpenTotemScreenPacket(pos, nbt, feedback);
    }

    public static void handle(S2COpenTotemScreenPacket msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> ClientPacketHandlers.handleOpenTotemScreen(
                msg.totemPos, msg.settlementNbt, msg.feedbackMessage));
    }
}

package com.greenmine.hearthling.network;

import com.greenmine.hearthling.HearthlingMod;
import com.greenmine.hearthling.client.ClientPacketHandlers;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Server-to-client alert notification packet (e.g. Linked Chest Full, Tool Broken, Low Mood).
 */
public final class S2CEarthlingAlertPacket implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<S2CEarthlingAlertPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "s2c_earthling_alert"));
    public static final StreamCodec<RegistryFriendlyByteBuf, S2CEarthlingAlertPacket> STREAM_CODEC =
            StreamCodec.ofMember(S2CEarthlingAlertPacket::encode, S2CEarthlingAlertPacket::decode);

    private final String translationKey;
    private final boolean isError;

    public S2CEarthlingAlertPacket(String translationKey, boolean isError) {
        this.translationKey = translationKey == null ? "" : translationKey;
        this.isError = isError;
    }

    public S2CEarthlingAlertPacket(net.minecraft.network.chat.Component message, boolean isError) {
        this(message == null ? "" : message.getString(), isError);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void encode(S2CEarthlingAlertPacket msg, FriendlyByteBuf buf) {
        buf.writeUtf(msg.translationKey, 256);
        buf.writeBoolean(msg.isError);
    }

    public static S2CEarthlingAlertPacket decode(FriendlyByteBuf buf) {
        return new S2CEarthlingAlertPacket(buf.readUtf(256), buf.readBoolean());
    }

    public static void handle(S2CEarthlingAlertPacket msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> ClientPacketHandlers.handleAlert(msg.translationKey, msg.isError));
    }
}

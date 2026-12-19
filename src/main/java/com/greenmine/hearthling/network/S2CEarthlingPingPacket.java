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
 * Server-to-client packet revealing an Earthling's coordinates with a temporary visual ping marker.
 */
public final class S2CEarthlingPingPacket implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<S2CEarthlingPingPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "s2c_earthling_ping"));
    public static final StreamCodec<RegistryFriendlyByteBuf, S2CEarthlingPingPacket> STREAM_CODEC =
            StreamCodec.ofMember(S2CEarthlingPingPacket::encode, S2CEarthlingPingPacket::decode);

    private final int entityId;
    private final String name;
    private final double x;
    private final double y;
    private final double z;
    private final int durationTicks;

    public S2CEarthlingPingPacket(int entityId, String name, double x, double y, double z, int durationTicks) {
        this.entityId = entityId;
        this.name = name == null ? "Earthling" : name;
        this.x = x;
        this.y = y;
        this.z = z;
        this.durationTicks = Math.max(20, durationTicks);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void encode(S2CEarthlingPingPacket msg, FriendlyByteBuf buf) {
        buf.writeInt(msg.entityId);
        buf.writeUtf(msg.name, 64);
        buf.writeDouble(msg.x);
        buf.writeDouble(msg.y);
        buf.writeDouble(msg.z);
        buf.writeInt(msg.durationTicks);
    }

    public static S2CEarthlingPingPacket decode(FriendlyByteBuf buf) {
        return new S2CEarthlingPingPacket(
                buf.readInt(),
                buf.readUtf(64),
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readInt()
        );
    }

    public static void handle(S2CEarthlingPingPacket msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> ClientPacketHandlers.handlePing(
                msg.entityId, msg.name, msg.x, msg.y, msg.z, msg.durationTicks));
    }
}

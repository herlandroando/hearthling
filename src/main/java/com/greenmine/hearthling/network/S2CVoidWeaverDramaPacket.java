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
 * One-shot server-to-client cinematic pulse for Void Weaver boss moments:
 * camera tremor and brief screen flash tint (awakening roar, phase shift, nova blast, death shatter).
 */
public final class S2CVoidWeaverDramaPacket implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<S2CVoidWeaverDramaPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "s2c_void_weaver_drama"));
    public static final StreamCodec<RegistryFriendlyByteBuf, S2CVoidWeaverDramaPacket> STREAM_CODEC =
            StreamCodec.ofMember(S2CVoidWeaverDramaPacket::encode, S2CVoidWeaverDramaPacket::decode);

    private final float shakeIntensity;
    private final int shakeDurationTicks;
    private final int flashColorArgb;
    private final int flashDurationTicks;

    public S2CVoidWeaverDramaPacket(
            float shakeIntensity,
            int shakeDurationTicks,
            int flashColorArgb,
            int flashDurationTicks
    ) {
        this.shakeIntensity = shakeIntensity;
        this.shakeDurationTicks = shakeDurationTicks;
        this.flashColorArgb = flashColorArgb;
        this.flashDurationTicks = flashDurationTicks;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void encode(S2CVoidWeaverDramaPacket msg, FriendlyByteBuf buf) {
        buf.writeFloat(msg.shakeIntensity);
        buf.writeInt(msg.shakeDurationTicks);
        buf.writeInt(msg.flashColorArgb);
        buf.writeInt(msg.flashDurationTicks);
    }

    public static S2CVoidWeaverDramaPacket decode(FriendlyByteBuf buf) {
        return new S2CVoidWeaverDramaPacket(
                buf.readFloat(),
                buf.readInt(),
                buf.readInt(),
                buf.readInt()
        );
    }

    public static void handle(S2CVoidWeaverDramaPacket msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> ClientPacketHandlers.handleVoidWeaverDrama(
                msg.shakeIntensity,
                msg.shakeDurationTicks,
                msg.flashColorArgb,
                msg.flashDurationTicks
        ));
    }
}

package com.greenmine.hearthling.network;

import com.greenmine.hearthling.HearthlingMod;
import com.greenmine.hearthling.client.ClientPacketHandlers;
import com.greenmine.hearthling.entity.boss.VoidWeaverPhaseLogic;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Server-to-client sync for Void Weaver Dark Sight vignette, Weave Bind swing counter, and open Crack Portal count.
 */
public final class S2CVoidWeaverHudPacket implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<S2CVoidWeaverHudPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "s2c_void_weaver_hud"));
    public static final StreamCodec<RegistryFriendlyByteBuf, S2CVoidWeaverHudPacket> STREAM_CODEC =
            StreamCodec.ofMember(S2CVoidWeaverHudPacket::encode, S2CVoidWeaverHudPacket::decode);

    public static final S2CVoidWeaverHudPacket CLEAR =
            new S2CVoidWeaverHudPacket(false, false, false, 0, 10, 0, VoidWeaverPhaseLogic.WEAVE_BIND_DURATION_TICKS, 0);

    private final boolean darkSightActive;
    private final boolean insideBrightAura;
    private final boolean boundActive;
    private final int swingsDone;
    private final int swingsRequired;
    private final int bindTicksRemaining;
    private final int bindTotalTicks;
    private final int openCrackCount;

    public S2CVoidWeaverHudPacket(
            boolean darkSightActive,
            boolean insideBrightAura,
            boolean boundActive,
            int swingsDone,
            int swingsRequired,
            int bindTicksRemaining,
            int bindTotalTicks,
            int openCrackCount
    ) {
        this.darkSightActive = darkSightActive;
        this.insideBrightAura = insideBrightAura;
        this.boundActive = boundActive;
        this.swingsDone = swingsDone;
        this.swingsRequired = swingsRequired;
        this.bindTicksRemaining = bindTicksRemaining;
        this.bindTotalTicks = bindTotalTicks;
        this.openCrackCount = openCrackCount;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void encode(S2CVoidWeaverHudPacket msg, FriendlyByteBuf buf) {
        buf.writeBoolean(msg.darkSightActive);
        buf.writeBoolean(msg.insideBrightAura);
        buf.writeBoolean(msg.boundActive);
        buf.writeInt(msg.swingsDone);
        buf.writeInt(msg.swingsRequired);
        buf.writeInt(msg.bindTicksRemaining);
        buf.writeInt(msg.bindTotalTicks);
        buf.writeInt(msg.openCrackCount);
    }

    public static S2CVoidWeaverHudPacket decode(FriendlyByteBuf buf) {
        return new S2CVoidWeaverHudPacket(
                buf.readBoolean(),
                buf.readBoolean(),
                buf.readBoolean(),
                buf.readInt(),
                buf.readInt(),
                buf.readInt(),
                buf.readInt(),
                buf.readInt()
        );
    }

    public static void handle(S2CVoidWeaverHudPacket msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> ClientPacketHandlers.handleVoidWeaverHud(
                msg.darkSightActive,
                msg.insideBrightAura,
                msg.boundActive,
                msg.swingsDone,
                msg.swingsRequired,
                msg.bindTicksRemaining,
                msg.bindTotalTicks,
                msg.openCrackCount
        ));
    }
}

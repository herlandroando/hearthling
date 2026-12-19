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
 * Streams a Fog-of-War color grid back to the Rune Stone map screen.
 */
public final class S2CMapSlicePacket implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<S2CMapSlicePacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "s2c_map_slice"));
    public static final StreamCodec<RegistryFriendlyByteBuf, S2CMapSlicePacket> STREAM_CODEC =
            StreamCodec.ofMember(S2CMapSlicePacket::encode, S2CMapSlicePacket::decode);

    private final int centerX;
    private final int sliceY;
    private final int centerZ;
    private final int step;
    private final boolean surfaceMode;
    private final int[] pixels;

    public S2CMapSlicePacket(int centerX, int sliceY, int centerZ, int step, boolean surfaceMode, int[] pixels) {
        this.centerX = centerX;
        this.sliceY = sliceY;
        this.centerZ = centerZ;
        this.step = step;
        this.surfaceMode = surfaceMode;
        this.pixels = pixels != null ? pixels : new int[0];
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void encode(S2CMapSlicePacket msg, FriendlyByteBuf buf) {
        buf.writeInt(msg.centerX);
        buf.writeInt(msg.sliceY);
        buf.writeInt(msg.centerZ);
        buf.writeVarInt(msg.step);
        buf.writeBoolean(msg.surfaceMode);
        buf.writeVarIntArray(msg.pixels);
    }

    public static S2CMapSlicePacket decode(FriendlyByteBuf buf) {
        return new S2CMapSlicePacket(
                buf.readInt(),
                buf.readInt(),
                buf.readInt(),
                buf.readVarInt(),
                buf.readBoolean(),
                buf.readVarIntArray()
        );
    }

    public static void handle(S2CMapSlicePacket msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> ClientPacketHandlers.handleMapSlice(
                msg.centerX, msg.sliceY, msg.centerZ, msg.step, msg.surfaceMode, msg.pixels));
    }
}

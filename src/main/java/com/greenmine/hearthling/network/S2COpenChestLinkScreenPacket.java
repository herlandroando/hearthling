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
 * Opens the Chest & Group Linker UI on the client after Shift+Right-clicking a container with the Rune Stone.
 */
public final class S2COpenChestLinkScreenPacket implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<S2COpenChestLinkScreenPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "s2c_open_chest_link_screen"));
    public static final StreamCodec<RegistryFriendlyByteBuf, S2COpenChestLinkScreenPacket> STREAM_CODEC =
            StreamCodec.ofMember(S2COpenChestLinkScreenPacket::encode, S2COpenChestLinkScreenPacket::decode);

    private final BlockPos chestPos;
    private final String dimension;
    private final String containerName;
    private final CompoundTag settlementNbt;

    public S2COpenChestLinkScreenPacket(BlockPos chestPos, String dimension, String containerName, CompoundTag settlementNbt) {
        this.chestPos = chestPos != null ? chestPos.immutable() : BlockPos.ZERO;
        this.dimension = dimension != null ? dimension : "minecraft:overworld";
        this.containerName = containerName != null ? containerName : "Chest";
        this.settlementNbt = settlementNbt != null ? settlementNbt : new CompoundTag();
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void encode(S2COpenChestLinkScreenPacket msg, FriendlyByteBuf buf) {
        buf.writeBlockPos(msg.chestPos);
        buf.writeUtf(msg.dimension, 128);
        buf.writeUtf(msg.containerName, 128);
        buf.writeNbt(msg.settlementNbt);
    }

    public static S2COpenChestLinkScreenPacket decode(FriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        String dim = buf.readUtf(128);
        String name = buf.readUtf(128);
        CompoundTag nbt = buf.readNbt();
        return new S2COpenChestLinkScreenPacket(pos, dim, name, nbt);
    }

    public static void handle(S2COpenChestLinkScreenPacket msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> ClientPacketHandlers.handleOpenChestLinkScreen(
                msg.chestPos, msg.dimension, msg.containerName, msg.settlementNbt));
    }
}

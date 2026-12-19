package com.greenmine.hearthling.network;

import com.greenmine.hearthling.HearthlingMod;
import com.greenmine.hearthling.entity.boss.VoidWeaverEntity;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;

/**
 * Client-to-server notification when a player swings (left-clicks air) while bound by Void Weaver's Weave Bind.
 */
public final class C2SWeaveSwingPacket implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<C2SWeaveSwingPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "c2s_weave_swing"));
    public static final StreamCodec<RegistryFriendlyByteBuf, C2SWeaveSwingPacket> STREAM_CODEC =
            StreamCodec.ofMember(C2SWeaveSwingPacket::encode, C2SWeaveSwingPacket::decode);

    public static final C2SWeaveSwingPacket INSTANCE = new C2SWeaveSwingPacket();

    private C2SWeaveSwingPacket() {}

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void encode(C2SWeaveSwingPacket msg, FriendlyByteBuf buf) {
        // No fields needed
    }

    public static C2SWeaveSwingPacket decode(FriendlyByteBuf buf) {
        return INSTANCE;
    }

    public static void handle(C2SWeaveSwingPacket msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (!(ctx.player() instanceof ServerPlayer player)) return;
            AABB box = player.getBoundingBox().inflate(48.0D);
            List<VoidWeaverEntity> bosses = player.serverLevel().getEntitiesOfClass(VoidWeaverEntity.class, box, VoidWeaverEntity::isAlive);
            for (VoidWeaverEntity boss : bosses) {
                if (boss.handleBoundSwingAttempt(player, null)) {
                    break;
                }
            }
        });
    }
}

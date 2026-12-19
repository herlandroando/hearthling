package com.greenmine.hearthling.network;

import com.greenmine.hearthling.HearthlingMod;
import com.greenmine.hearthling.entity.EarthlingEntity;
import com.greenmine.hearthling.entity.EarthlingSavedData;
import com.greenmine.hearthling.entity.EarthlingVoiceController;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Client-to-server request to ping the location of a specific Earthling (or all active Earthlings owned by the player).
 */
public final class C2SPingEarthlingPacket implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<C2SPingEarthlingPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "c2s_ping_earthling"));
    public static final StreamCodec<RegistryFriendlyByteBuf, C2SPingEarthlingPacket> STREAM_CODEC =
            StreamCodec.ofMember(C2SPingEarthlingPacket::encode, C2SPingEarthlingPacket::decode);

    private static final int PING_DURATION_TICKS = 200;

    private final int entityId;

    public C2SPingEarthlingPacket(int entityId) {
        this.entityId = entityId;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void encode(C2SPingEarthlingPacket msg, FriendlyByteBuf buf) {
        buf.writeInt(msg.entityId);
    }

    public static C2SPingEarthlingPacket decode(FriendlyByteBuf buf) {
        return new C2SPingEarthlingPacket(buf.readInt());
    }

    public static void handle(C2SPingEarthlingPacket msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (!(ctx.player() instanceof ServerPlayer player) || player.server == null) return;

            List<EarthlingEntity> targets = new ArrayList<>();
            boolean foundInOtherDimension = false;

            if (msg.entityId >= 0) {
                EarthlingEntity direct = C2SEarthlingActionPacket.findEarthling(player, msg.entityId);
                if (direct != null && direct.isAlive()
                        && (direct.getOwnerUuid() == null || direct.getOwnerUuid().equals(player.getUUID()))) {
                    if (direct.level() == player.level()) {
                        targets.add(direct);
                    } else {
                        foundInOtherDimension = true;
                    }
                }
            } else {
                MinecraftServer server = player.server;
                Set<UUID> entityUuids = EarthlingSavedData.get(server).getActiveEntitiesForOwner(player.getUUID());
                for (UUID uuid : entityUuids) {
                    EarthlingEntity found = findByUuid(server, uuid);
                    if (found != null && found.isAlive()) {
                        if (found.level() == player.level()) {
                            targets.add(found);
                        } else {
                            foundInOtherDimension = true;
                        }
                    }
                }
            }

            if (targets.isEmpty()) {
                String key = foundInOtherDimension
                        ? "msg.hearthling.ping_other_dimension"
                        : "msg.hearthling.ping_none_active";
                player.displayClientMessage(Component.translatable(key), true);
                return;
            }

            for (EarthlingEntity earthling : targets) {
                String name = earthling.hasCustomName() && earthling.getCustomName() != null
                        ? earthling.getCustomName().getString()
                        : Component.translatable("entity.hearthling.earthling").getString();
                earthling.trySpeak(EarthlingVoiceController.VoiceCategory.GREETING);
                PacketDistributor.sendToPlayer(
                        player,
                        new S2CEarthlingPingPacket(
                                earthling.getId(),
                                name,
                                earthling.getX(),
                                earthling.getY(),
                                earthling.getZ(),
                                PING_DURATION_TICKS
                        )
                );
            }
        });
    }

    private static EarthlingEntity findByUuid(MinecraftServer server, UUID uuid) {
        for (ServerLevel level : server.getAllLevels()) {
            Entity e = level.getEntity(uuid);
            if (e instanceof EarthlingEntity earthling) {
                return earthling;
            }
        }
        return null;
    }
}

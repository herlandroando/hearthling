package com.greenmine.hearthling.network;

import com.greenmine.hearthling.HearthlingMod;
import com.greenmine.hearthling.earthling.task.TaskSettings;
import com.greenmine.hearthling.entity.EarthlingEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Client-to-server packet updating an Earthling's TaskSettings, origin, and facing direction.
 */
public final class C2SUpdateEarthlingTaskPacket implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<C2SUpdateEarthlingTaskPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "c2s_update_earthling_task"));
    public static final StreamCodec<RegistryFriendlyByteBuf, C2SUpdateEarthlingTaskPacket> STREAM_CODEC =
            StreamCodec.ofMember(C2SUpdateEarthlingTaskPacket::encode, C2SUpdateEarthlingTaskPacket::decode);

    private final int entityId;
    private final TaskSettings settings;
    private final boolean updateOriginToPlayer;

    public C2SUpdateEarthlingTaskPacket(int entityId, TaskSettings settings, boolean updateOriginToPlayer) {
        this.entityId = entityId;
        this.settings = settings.copy();
        this.updateOriginToPlayer = updateOriginToPlayer;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void encode(C2SUpdateEarthlingTaskPacket msg, FriendlyByteBuf buf) {
        buf.writeInt(msg.entityId);
        msg.settings.toBytes(buf);
        buf.writeBoolean(msg.updateOriginToPlayer);
    }

    public static C2SUpdateEarthlingTaskPacket decode(FriendlyByteBuf buf) {
        int id = buf.readInt();
        TaskSettings s = TaskSettings.fromBytes(buf);
        boolean updateOrigin = buf.readBoolean();
        return new C2SUpdateEarthlingTaskPacket(id, s, updateOrigin);
    }

    public static void handle(C2SUpdateEarthlingTaskPacket msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (!(ctx.player() instanceof ServerPlayer player)) return;
            EarthlingEntity earthling = C2SEarthlingActionPacket.findEarthling(player, msg.entityId);
            if (earthling == null) return;
            if (earthling.getOwnerUuid() != null && !earthling.getOwnerUuid().equals(player.getUUID())) return;

            if (msg.updateOriginToPlayer) {
                Direction facing = player.getDirection();
                BlockPos origin = player.blockPosition().relative(facing, 2);
                earthling.setWorkOrigin(origin);
                earthling.setWorkDirection(facing);
            }
            earthling.applyTaskSettings(msg.settings);
        });
    }
}

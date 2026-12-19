package com.greenmine.hearthling.network;

import com.greenmine.hearthling.HearthlingMod;
import com.greenmine.hearthling.earthling.task.EarthlingWorkState;
import com.greenmine.hearthling.entity.EarthlingEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Client-to-server packet for quick Earthling actions triggered from EarthlingScreen.
 */
public final class C2SEarthlingActionPacket implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<C2SEarthlingActionPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "c2s_earthling_action"));
    public static final StreamCodec<RegistryFriendlyByteBuf, C2SEarthlingActionPacket> STREAM_CODEC =
            StreamCodec.ofMember(C2SEarthlingActionPacket::encode, C2SEarthlingActionPacket::decode);

    public enum Action {
        START_STOP,
        RECALL_TO_TOTEM,
        OPEN_LINKED_CHEST,
        SET_ORIGIN_HERE,
        CLEAR_LINKED_CHEST,
        TOGGLE_DROP_IF_NO_CHEST,
        CALL_TO_PLAYER,
        SET_PEN_HERE
    }

    private final int entityId;
    private final Action action;

    public C2SEarthlingActionPacket(int entityId, Action action) {
        this.entityId = entityId;
        this.action = action;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void encode(C2SEarthlingActionPacket msg, FriendlyByteBuf buf) {
        buf.writeInt(msg.entityId);
        buf.writeEnum(msg.action);
    }

    public static C2SEarthlingActionPacket decode(FriendlyByteBuf buf) {
        return new C2SEarthlingActionPacket(buf.readInt(), buf.readEnum(Action.class));
    }

    public static void handle(C2SEarthlingActionPacket msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (!(ctx.player() instanceof ServerPlayer player)) return;
            EarthlingEntity earthling = findEarthling(player, msg.entityId);
            if (earthling == null) return;
            if (earthling.getOwnerUuid() != null && !earthling.getOwnerUuid().equals(player.getUUID())) return;

            switch (msg.action) {
                case START_STOP -> {
                    boolean next = !earthling.getTaskSettings().isTaskRunning();
                    earthling.getTaskSettings().setTaskRunning(next);
                    earthling.applyTaskSettings(earthling.getTaskSettings());
                }
                case RECALL_TO_TOTEM -> earthling.recallIntoTotem(player);
                case OPEN_LINKED_CHEST -> earthling.openLinkedChestFor(player);
                case SET_ORIGIN_HERE -> {
                    Direction dir = player.getDirection();
                    BlockPos pos = player.blockPosition().relative(dir, 2);
                    earthling.setWorkOrigin(pos);
                    earthling.setWorkDirection(dir);
                }
                case CLEAR_LINKED_CHEST -> {
                    earthling.setLinkedChest(null, "");
                    if (earthling.getWorkState() == EarthlingWorkState.PAUSED_CHEST_FULL) {
                        earthling.setWorkState(EarthlingWorkState.IDLE);
                    }
                }
                case TOGGLE_DROP_IF_NO_CHEST -> {
                    earthling.getTaskSettings().setDropIfNoChest(!earthling.getTaskSettings().isDropIfNoChest());
                    earthling.syncTaskSettings();
                }
                case CALL_TO_PLAYER -> earthling.callToPlayer(player);
                case SET_PEN_HERE -> {
                    BlockPos pen = player.blockPosition();
                    earthling.getTaskSettings().setSecondaryPoint(pen.getX(), pen.getY(), pen.getZ());
                    earthling.syncTaskSettings();
                    player.displayClientMessage(Component.translatable("msg.hearthling.pen_set",
                            pen.getX(), pen.getY(), pen.getZ()), true);
                }
            }
        });
    }

    public static EarthlingEntity findEarthling(ServerPlayer player, int entityId) {
        Entity direct = player.level().getEntity(entityId);
        if (direct instanceof EarthlingEntity earthling) {
            return earthling;
        }
        if (player.server != null) {
            for (var level : player.server.getAllLevels()) {
                Entity e = level.getEntity(entityId);
                if (e instanceof EarthlingEntity earthling) {
                    return earthling;
                }
            }
        }
        return null;
    }
}

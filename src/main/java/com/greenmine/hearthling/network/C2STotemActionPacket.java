package com.greenmine.hearthling.network;

import com.greenmine.hearthling.HearthlingMod;
import com.greenmine.hearthling.settlement.InfusionTrack;
import com.greenmine.hearthling.settlement.PlayerSettlement;
import com.greenmine.hearthling.settlement.SettlementSavedData;
import com.greenmine.hearthling.settlement.TotemRitualService;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.UUID;

/**
 * Client -> Server actions triggered from the Hearthling Totem UI:
 * SUMMON (with required name), RESPAWN (1 Amethyst Shard), DEPLOY (stored), INFUSE_HP (4 tiers).
 */
public final class C2STotemActionPacket implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<C2STotemActionPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "c2s_totem_action"));
    public static final StreamCodec<RegistryFriendlyByteBuf, C2STotemActionPacket> STREAM_CODEC =
            StreamCodec.ofMember(C2STotemActionPacket::encode, C2STotemActionPacket::decode);

    public enum Action {
        SUMMON,
        RESPAWN,
        DEPLOY,
        INFUSE_HP,
        RENAME,
        DEPLOY_ALL,
        RECALL_ALL,
        RESPAWN_ALL,
        OPEN_INV,
        INFUSE_HASTE,
        INFUSE_AEGIS,
        AWAKEN_TOTEM
    }

    private final BlockPos totemPos;
    private final Action action;
    private final UUID earthlingId;
    private final String name;
    private final boolean confirmActivation;

    public C2STotemActionPacket(BlockPos totemPos, Action action, UUID earthlingId, String name) {
        this(totemPos, action, earthlingId, name, false);
    }

    public C2STotemActionPacket(BlockPos totemPos, Action action, UUID earthlingId, String name, boolean confirmActivation) {
        this.totemPos = totemPos != null ? totemPos : BlockPos.ZERO;
        this.action = action != null ? action : Action.SUMMON;
        this.earthlingId = earthlingId;
        this.name = name != null ? name : "";
        this.confirmActivation = confirmActivation;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void encode(C2STotemActionPacket msg, FriendlyByteBuf buf) {
        buf.writeBlockPos(msg.totemPos);
        buf.writeEnum(msg.action);
        buf.writeBoolean(msg.earthlingId != null);
        if (msg.earthlingId != null) {
            buf.writeUUID(msg.earthlingId);
        }
        buf.writeUtf(msg.name, 64);
        buf.writeBoolean(msg.confirmActivation);
    }

    public static C2STotemActionPacket decode(FriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        Action action = buf.readEnum(Action.class);
        UUID id = buf.readBoolean() ? buf.readUUID() : null;
        String name = buf.readUtf(64);
        boolean confirm = buf.readBoolean();
        return new C2STotemActionPacket(pos, action, id, name, confirm);
    }

    public static void handle(C2STotemActionPacket msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (!(ctx.player() instanceof ServerPlayer player)) return;
            ServerLevel level = player.serverLevel();
            if (player.blockPosition().distSqr(msg.totemPos) > 100.0) return;

            if (msg.action == Action.OPEN_INV) {
                if (TotemRitualService.openEarthlingInventory(level, player, msg.earthlingId)) {
                    return;
                }
                PlayerSettlement settlement = SettlementSavedData.get(level.getServer()).getOrCreate(player.getUUID());
                PacketDistributor.sendToPlayer(
                        player,
                        new S2COpenTotemScreenPacket(msg.totemPos, settlement.toNbt(),
                                Component.translatable("msg.hearthling.earthling_not_found").getString())
                );
                return;
            }

            Component feedback = switch (msg.action) {
                case SUMMON -> TotemRitualService.summonNamedEarthling(level, player, msg.totemPos, msg.name, true, msg.confirmActivation);
                case RESPAWN -> TotemRitualService.respawnFallenEarthling(level, player, msg.totemPos, msg.earthlingId, true, msg.confirmActivation);
                case DEPLOY -> TotemRitualService.deployStoredEarthling(level, player, msg.totemPos, msg.earthlingId, true, msg.confirmActivation);
                case INFUSE_HP -> TotemRitualService.infuseTrack(level, player, msg.totemPos, msg.earthlingId, InfusionTrack.VITALITY);
                case RENAME -> TotemRitualService.renameEarthling(level, player, msg.earthlingId, msg.name);
                case DEPLOY_ALL -> TotemRitualService.deployAllStored(level, player, msg.totemPos, true, msg.confirmActivation);
                case RECALL_ALL -> TotemRitualService.recallAllActive(level, player);
                case RESPAWN_ALL -> TotemRitualService.respawnAllFallen(level, player, msg.totemPos, true, msg.confirmActivation);
                case INFUSE_HASTE -> TotemRitualService.infuseTrack(level, player, msg.totemPos, msg.earthlingId, InfusionTrack.HASTE);
                case INFUSE_AEGIS -> TotemRitualService.infuseTrack(level, player, msg.totemPos, msg.earthlingId, InfusionTrack.AEGIS);
                case AWAKEN_TOTEM -> TotemRitualService.awakenTotemWithHearthCore(level, player, msg.totemPos);
                case OPEN_INV -> Component.empty();
            };

            PlayerSettlement settlement = SettlementSavedData.get(level.getServer()).getOrCreate(player.getUUID());
            PacketDistributor.sendToPlayer(
                    player,
                    new S2COpenTotemScreenPacket(msg.totemPos, settlement.toNbt(), feedback.getString())
            );
        });
    }
}

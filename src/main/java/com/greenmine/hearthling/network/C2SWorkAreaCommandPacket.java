package com.greenmine.hearthling.network;

import com.greenmine.hearthling.HearthlingMod;
import com.greenmine.hearthling.entity.EarthlingEntity;
import com.greenmine.hearthling.item.RuneStoneItem;
import com.greenmine.hearthling.settlement.EarthlingRecord;
import com.greenmine.hearthling.settlement.GuardDutyMode;
import com.greenmine.hearthling.settlement.PlayerSettlement;
import com.greenmine.hearthling.settlement.SettlementSavedData;
import com.greenmine.hearthling.settlement.SupportDutyMode;
import com.greenmine.hearthling.settlement.TotemRitualService;
import com.greenmine.hearthling.settlement.WorkArea;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Client -> Server commands from the Rune Stone UI:
 * - UPSERT_AREA (validated inside Bright Aura!)
 * - DELETE_AREA
 * - SET_EARTHLING_AREAS (ordered Multi-Work priority list)
 * - OPEN_EARTHLING_GUI (remote inventory/inspect)
 */
public final class C2SWorkAreaCommandPacket implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<C2SWorkAreaCommandPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "c2s_work_area_command"));
    public static final StreamCodec<RegistryFriendlyByteBuf, C2SWorkAreaCommandPacket> STREAM_CODEC =
            StreamCodec.ofMember(C2SWorkAreaCommandPacket::encode, C2SWorkAreaCommandPacket::decode);

    public enum Action {
        UPSERT_AREA,
        DELETE_AREA,
        SET_EARTHLING_AREAS,
        OPEN_EARTHLING_GUI,
        CALL_EARTHLING,
        RECALL_EARTHLING,
        SET_GUARD_DUTY,
        SET_SUPPORT_DUTY,
        SET_EARTHLING_MINE_GATES
    }

    private final Action action;
    private final UUID targetId;
    private final CompoundTag areaNbt;
    private final List<UUID> orderedAreaIds;

    public C2SWorkAreaCommandPacket(Action action, UUID targetId, CompoundTag areaNbt, List<UUID> orderedAreaIds) {
        this.action = action;
        this.targetId = targetId;
        this.areaNbt = areaNbt != null ? areaNbt : new CompoundTag();
        this.orderedAreaIds = orderedAreaIds != null ? List.copyOf(orderedAreaIds) : List.of();
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void encode(C2SWorkAreaCommandPacket msg, FriendlyByteBuf buf) {
        buf.writeEnum(msg.action);
        buf.writeBoolean(msg.targetId != null);
        if (msg.targetId != null) buf.writeUUID(msg.targetId);
        buf.writeNbt(msg.areaNbt);
        buf.writeVarInt(msg.orderedAreaIds.size());
        for (UUID id : msg.orderedAreaIds) {
            buf.writeUUID(id);
        }
    }

    public static C2SWorkAreaCommandPacket decode(FriendlyByteBuf buf) {
        Action action = buf.readEnum(Action.class);
        UUID id = buf.readBoolean() ? buf.readUUID() : null;
        CompoundTag nbt = buf.readNbt();
        int n = buf.readVarInt();
        List<UUID> list = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            list.add(buf.readUUID());
        }
        return new C2SWorkAreaCommandPacket(action, id, nbt, list);
    }

    public static void handle(C2SWorkAreaCommandPacket msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (!(ctx.player() instanceof ServerPlayer sp)) return;
            ServerLevel sl = sp.serverLevel();
            SettlementSavedData data = SettlementSavedData.get(sl.getServer());
            PlayerSettlement settlement = data.getOrCreate(sp.getUUID());
            String feedback = "";

            switch (msg.action) {
                case UPSERT_AREA, DELETE_AREA, SET_GUARD_DUTY, SET_SUPPORT_DUTY -> {
                    feedback = "All job & duty controls moved to the placed Tool Block.";
                }
                case SET_EARTHLING_AREAS -> {
                    if (msg.targetId != null) {
                        EarthlingRecord rec = settlement.getEarthling(msg.targetId);
                        if (rec != null) {
                            List<UUID> current = rec.getAssignedWorkAreaIds();
                            List<UUID> reordered = new ArrayList<>();
                            for (UUID id : msg.orderedAreaIds) {
                                if (current.contains(id) && !reordered.contains(id)) reordered.add(id);
                            }
                            for (UUID id : current) {
                                if (!reordered.contains(id)) reordered.add(id);
                            }
                            settlement.setEarthlingWorkAreas(msg.targetId, reordered);
                            data.setDirty();
                            if (rec.getActiveEntityId() != null) {
                                EarthlingEntity entity = TotemRitualService.findActiveEntity(sl.getServer(), rec.getActiveEntityId());
                                if (entity != null && entity.level() == sl) {
                                    entity.onWorkAreaChanged(null);
                                }
                            }
                            feedback = "Reordered priority queue for " + rec.getName();
                        }
                    }
                }
                case OPEN_EARTHLING_GUI -> {
                    if (msg.targetId != null) {
                        EarthlingRecord rec = settlement.getEarthling(msg.targetId);
                        if (rec != null && rec.getActiveEntityId() != null) {
                            EarthlingEntity entity = TotemRitualService.findActiveEntity(sl.getServer(), rec.getActiveEntityId());
                            if (entity != null) {
                                entity.openGuiFor(sp);
                                return;
                            }
                        }
                        feedback = "Earthling is not currently active in the world.";
                    }
                }
                case CALL_EARTHLING -> {
                    if (msg.targetId != null) {
                        EarthlingRecord rec = settlement.getEarthling(msg.targetId);
                        if (rec != null && rec.getActiveEntityId() != null) {
                            EarthlingEntity entity = TotemRitualService.findActiveEntity(sl.getServer(), rec.getActiveEntityId());
                            if (entity != null && entity.callToPlayer(sp)) {
                                data.setDirty();
                                feedback = "Called " + rec.getName() + " to your side.";
                            } else {
                                feedback = "Earthling is in another dimension or unloaded.";
                            }
                        } else {
                            feedback = "Earthling is not currently active in the world.";
                        }
                    }
                }
                case RECALL_EARTHLING -> {
                    if (msg.targetId != null) {
                        EarthlingRecord rec = settlement.getEarthling(msg.targetId);
                        if (rec != null && TotemRitualService.recallSingleRecord(sl.getServer(), rec)) {
                            data.setDirty();
                            feedback = "Recalled " + rec.getName() + " into Totem.";
                        } else {
                            feedback = "Earthling is not currently active.";
                        }
                    }
                }
                case SET_EARTHLING_MINE_GATES -> {
                    if (msg.targetId != null) {
                        EarthlingRecord rec = settlement.getEarthling(msg.targetId);
                        if (rec != null) {
                            List<UUID> current = rec.getAssignedMineGateIds();
                            List<UUID> reordered = new ArrayList<>();
                            for (UUID id : msg.orderedAreaIds) {
                                if (current.contains(id) && !reordered.contains(id)) reordered.add(id);
                            }
                            for (UUID id : current) {
                                if (!reordered.contains(id)) reordered.add(id);
                            }
                            settlement.setEarthlingMineGates(msg.targetId, reordered);
                            data.setDirty();
                            if (rec.getActiveEntityId() != null) {
                                EarthlingEntity entity = TotemRitualService.findActiveEntity(sl.getServer(), rec.getActiveEntityId());
                                if (entity != null && entity.level() == sl) {
                                    entity.onMineGateChanged(null);
                                }
                            }
                            feedback = "Reordered Mine Gates for " + rec.getName();
                        }
                    }
                }
            }

            RuneStoneItem.refreshLiveStats(sl, settlement);
            String dim = sl.dimension().location().toString();
            BlockPos center = settlement.hasPlacedTotem() ? settlement.getTotemPos() : sp.blockPosition();
            PacketDistributor.sendToPlayer(
                    sp,
                    new S2CSettlementSnapshotPacket(dim, center, settlement.toNbt(), false, feedback)
            );
        });
    }
}

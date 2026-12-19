package com.greenmine.hearthling.network;

import com.greenmine.hearthling.HearthlingMod;
import com.greenmine.hearthling.block.entity.MineShaftGateBlockEntity;
import com.greenmine.hearthling.earthling.task.ToolSaverMode;
import com.greenmine.hearthling.entity.EarthlingEntity;
import com.greenmine.hearthling.item.RuneStoneItem;
import com.greenmine.hearthling.settlement.EarthlingRecord;
import com.greenmine.hearthling.settlement.MineShaftGateRecord;
import com.greenmine.hearthling.settlement.MineShaftRopeService;
import com.greenmine.hearthling.settlement.PlayerSettlement;
import com.greenmine.hearthling.settlement.SettlementSavedData;
import com.greenmine.hearthling.settlement.TotemRitualService;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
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
 * Client -> Server actions from the Mine Shaft Gate screen:
 * - SAVE_SETTINGS (name, targetY, radius, mode, linked chests & groups)
 * - TOGGLE_EARTHLING (assign/unassign Earthling to this gate)
 * - RESCAN_MINE (reset completed state on assigned Earthlings)
 */
public final class C2SMineGateActionPacket implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<C2SMineGateActionPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "c2s_mine_gate_action"));
    public static final StreamCodec<RegistryFriendlyByteBuf, C2SMineGateActionPacket> STREAM_CODEC =
            StreamCodec.ofMember(C2SMineGateActionPacket::encode, C2SMineGateActionPacket::decode);

    public enum Action {
        SAVE_SETTINGS,
        TOGGLE_EARTHLING,
        RESCAN_MINE,
        CONFIRM_MINE_Y,
        APPROVE_PROTECTED_ZONES
    }

    private final Action action;
    private final UUID gateId;
    private final UUID earthlingId;
    private final CompoundTag payload;

    public C2SMineGateActionPacket(Action action, UUID gateId, UUID earthlingId, CompoundTag payload) {
        this.action = action;
        this.gateId = gateId;
        this.earthlingId = earthlingId;
        this.payload = payload != null ? payload : new CompoundTag();
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void encode(C2SMineGateActionPacket msg, FriendlyByteBuf buf) {
        buf.writeEnum(msg.action);
        buf.writeBoolean(msg.gateId != null);
        if (msg.gateId != null) buf.writeUUID(msg.gateId);
        buf.writeBoolean(msg.earthlingId != null);
        if (msg.earthlingId != null) buf.writeUUID(msg.earthlingId);
        buf.writeNbt(msg.payload);
    }

    public static C2SMineGateActionPacket decode(FriendlyByteBuf buf) {
        Action action = buf.readEnum(Action.class);
        UUID gateId = buf.readBoolean() ? buf.readUUID() : null;
        UUID earthlingId = buf.readBoolean() ? buf.readUUID() : null;
        CompoundTag payload = buf.readNbt();
        return new C2SMineGateActionPacket(action, gateId, earthlingId, payload);
    }

    public static void handle(C2SMineGateActionPacket msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (!(ctx.player() instanceof ServerPlayer sp)) return;
            ServerLevel sl = sp.serverLevel();
            SettlementSavedData data = SettlementSavedData.get(sl.getServer());
            PlayerSettlement settlement = data.getOrCreate(sp.getUUID());
            MineShaftGateRecord gate = msg.gateId != null ? settlement.getMineShaftGate(msg.gateId) : null;
            if (gate == null) {
                return;
            }

            String feedback = "";
            switch (msg.action) {
                case SAVE_SETTINGS, CONFIRM_MINE_Y, APPROVE_PROTECTED_ZONES -> {
                    String prevName = gate.getName();
                    MineShaftGateRecord.GateShaftType prevShaftType = gate.getShaftType();
                    applySettingsPayload(gate, msg.payload);
                    if (prevShaftType != gate.getShaftType()) {
                        if (gate.isRopeShaft()) {
                            MineShaftRopeService.syncShaftRopes(sl, gate);
                        } else {
                            MineShaftRopeService.clearShaftRopes(sl, gate);
                        }
                    }
                    if (sl.getBlockEntity(gate.getGatePos()) instanceof MineShaftGateBlockEntity gateBe
                            && msg.payload.contains("Name")) {
                        boolean isRename = !gate.getName().equals(prevName) || gateBe.isCustomNamed();
                        gateBe.setGateName(gate.getName(), isRename);
                    }
                    if (msg.action == Action.CONFIRM_MINE_Y) {
                        gate.setMineYConfirmed(true);
                    }
                    if (msg.action == Action.APPROVE_PROTECTED_ZONES) {
                        gate.setAllowProtectedZones(true);
                        gate.setProtectedZonePendingApproval(false);
                    }
                    notifyAssignedEarthlings(sl, settlement, gate.getId());
                    data.setDirty();
                    if (msg.action == Action.CONFIRM_MINE_Y) {
                        feedback = "Confirmed Mine Y (" + gate.getEffectiveMineMinY() + ".." + gate.getEffectiveMineMaxY() + ") for " + gate.getName();
                    } else if (msg.action == Action.APPROVE_PROTECTED_ZONES) {
                        feedback = "Approved protected-area mining for " + gate.getName();
                    } else {
                        feedback = "Saved settings for " + gate.getName();
                    }
                }
                case TOGGLE_EARTHLING -> {
                    if (msg.earthlingId != null) {
                        EarthlingRecord rec = settlement.getEarthling(msg.earthlingId);
                        if (rec != null) {
                            if (rec.getAssignedMineGateIds().contains(gate.getId())) {
                                rec.removeAssignedMineGate(gate.getId());
                                feedback = "Unassigned " + rec.getName();
                            } else {
                                rec.addAssignedMineGate(gate.getId());
                                feedback = "Assigned " + rec.getName() + " to " + gate.getName();
                            }
                            if (rec.getActiveEntityId() != null) {
                                EarthlingEntity entity = TotemRitualService.findActiveEntity(sl.getServer(), rec.getActiveEntityId());
                                if (entity != null && entity.level() == sl) {
                                    entity.onMineGateChanged(gate.getId());
                                }
                            }
                            data.setDirty();
                        }
                    }
                }
                case RESCAN_MINE -> {
                    notifyAssignedEarthlings(sl, settlement, gate.getId());
                    feedback = "Rescanning mine shaft & ores...";
                }
            }

            RuneStoneItem.syncSettlementSnapshot(sp);
            PacketDistributor.sendToPlayer(
                    sp,
                    new S2COpenMineGateScreenPacket(gate.getGatePos(), gate.getId(), settlement.toNbt(), feedback)
            );
        });
    }

    private static void applySettingsPayload(MineShaftGateRecord gate, CompoundTag payload) {
        if (payload == null) return;
        if (payload.contains("Name")) {
            gate.setName(payload.getString("Name"));
        }
        if (payload.contains("TargetY")) {
            gate.setTargetY(payload.getInt("TargetY"));
        }
        if (payload.contains("MineMinY") || payload.contains("MineMaxY")) {
            int minY = payload.contains("MineMinY") ? payload.getInt("MineMinY") : gate.getMineMinY();
            int maxY = payload.contains("MineMaxY") ? payload.getInt("MineMaxY") : gate.getMineMaxY();
            gate.setMineYRange(minY, maxY);
        }
        if (payload.contains("MineYConfirmed")) {
            gate.setMineYConfirmed(payload.getBoolean("MineYConfirmed"));
        }
        if (payload.contains("Radius")) {
            gate.setHorizontalRadius(payload.getInt("Radius"));
        }
        if (payload.contains("StairWidth")) {
            gate.setStairWidth(payload.getInt("StairWidth"));
        }
        if (payload.contains("Mode")) {
            gate.setMineMode(MineShaftGateRecord.GateMineMode.byNameOrDefault(payload.getString("Mode")));
        }
        if (payload.contains("ShaftType")) {
            gate.setShaftType(MineShaftGateRecord.GateShaftType.byNameOrDefault(payload.getString("ShaftType")));
        }
        if (payload.contains("LinkedChests", Tag.TAG_LIST)) {
            ListTag chestList = payload.getList("LinkedChests", Tag.TAG_COMPOUND);
            List<BlockPos> chests = new ArrayList<>(chestList.size());
            for (int i = 0; i < chestList.size(); i++) {
                CompoundTag pt = chestList.getCompound(i);
                chests.add(new BlockPos(pt.getInt("X"), pt.getInt("Y"), pt.getInt("Z")));
            }
            gate.setLinkedChestPositions(chests);
        }
        if (payload.contains("LinkedChestGroups", Tag.TAG_LIST)) {
            ListTag groupList = payload.getList("LinkedChestGroups", Tag.TAG_COMPOUND);
            List<UUID> groups = new ArrayList<>(groupList.size());
            for (int i = 0; i < groupList.size(); i++) {
                CompoundTag gt = groupList.getCompound(i);
                if (gt.hasUUID("Id")) {
                    groups.add(gt.getUUID("Id"));
                }
            }
            gate.setLinkedChestGroupIds(groups);
        }
        if (payload.contains("CopperDrillEnabled")) {
            gate.setCopperDrillEnabled(payload.getBoolean("CopperDrillEnabled"));
        }
        if (payload.contains("ToolSaverMode")) {
            try {
                gate.setToolSaverMode(ToolSaverMode.valueOf(payload.getString("ToolSaverMode")));
            } catch (IllegalArgumentException ignored) {}
        }
        if (payload.contains("DropIfNoChest")) {
            gate.setDropIfNoChest(payload.getBoolean("DropIfNoChest"));
        }
        if (payload.contains("HarvestFilterEnabled")) {
            gate.setHarvestFilterEnabled(payload.getBoolean("HarvestFilterEnabled"));
        }
        if (payload.contains("HarvestFilterRules", Tag.TAG_LIST)) {
            ListTag hf = payload.getList("HarvestFilterRules", Tag.TAG_STRING);
            List<String> loaded = new ArrayList<>(hf.size());
            for (int i = 0; i < hf.size(); i++) loaded.add(hf.getString(i));
            gate.setHarvestFilterRules(loaded);
        }
        if (payload.contains("AllowProtectedZones")) {
            gate.setAllowProtectedZones(payload.getBoolean("AllowProtectedZones"));
        }
    }

    private static void notifyAssignedEarthlings(ServerLevel sl, PlayerSettlement settlement, UUID gateId) {
        for (EarthlingRecord rec : settlement.getEarthlings()) {
            if (!rec.getAssignedMineGateIds().contains(gateId)) continue;
            if (rec.getStatus() != EarthlingRecord.Status.ACTIVE || rec.getActiveEntityId() == null) continue;
            EarthlingEntity entity = TotemRitualService.findActiveEntity(sl.getServer(), rec.getActiveEntityId());
            if (entity != null && entity.level() == sl) {
                entity.refreshLinkedChestFromSettlement(sl);
                entity.onMineGateChanged(gateId);
            }
        }
    }
}

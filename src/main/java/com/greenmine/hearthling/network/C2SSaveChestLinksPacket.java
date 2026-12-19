package com.greenmine.hearthling.network;

import com.greenmine.hearthling.HearthlingMod;
import com.greenmine.hearthling.entity.EarthlingEntity;
import com.greenmine.hearthling.item.RuneStoneItem;
import com.greenmine.hearthling.settlement.ChestGroup;
import com.greenmine.hearthling.settlement.EarthlingRecord;
import com.greenmine.hearthling.settlement.PlayerSettlement;
import com.greenmine.hearthling.settlement.SettlementSavedData;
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
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Saves Chest Group definitions and per-WorkArea direct chest & group links for a dimension
 * from the ChestLinkScreen popup, then refreshes active Earthlings cleanly.
 */
public final class C2SSaveChestLinksPacket implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<C2SSaveChestLinksPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "c2s_save_chest_links"));
    public static final StreamCodec<RegistryFriendlyByteBuf, C2SSaveChestLinksPacket> STREAM_CODEC =
            StreamCodec.ofMember(C2SSaveChestLinksPacket::encode, C2SSaveChestLinksPacket::decode);

    public record AreaLinkSnapshot(UUID areaId, List<BlockPos> directChests, List<UUID> groupIds) {}

    private final BlockPos chestPos;
    private final String dimension;
    private final List<ChestGroup> dimensionGroups;
    private final List<AreaLinkSnapshot> areaLinks;

    public C2SSaveChestLinksPacket(
            BlockPos chestPos,
            String dimension,
            List<ChestGroup> dimensionGroups,
            List<AreaLinkSnapshot> areaLinks
    ) {
        this.chestPos = chestPos != null ? chestPos.immutable() : BlockPos.ZERO;
        this.dimension = dimension != null ? dimension : "minecraft:overworld";
        this.dimensionGroups = dimensionGroups != null ? List.copyOf(dimensionGroups) : List.of();
        this.areaLinks = areaLinks != null ? List.copyOf(areaLinks) : List.of();
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void encode(C2SSaveChestLinksPacket msg, FriendlyByteBuf buf) {
        buf.writeBlockPos(msg.chestPos);
        buf.writeUtf(msg.dimension, 128);
        buf.writeVarInt(msg.dimensionGroups.size());
        for (ChestGroup g : msg.dimensionGroups) {
            buf.writeNbt(g.toNbt());
        }
        buf.writeVarInt(msg.areaLinks.size());
        for (AreaLinkSnapshot entry : msg.areaLinks) {
            buf.writeUUID(entry.areaId());
            buf.writeVarInt(entry.directChests().size());
            for (BlockPos p : entry.directChests()) {
                buf.writeBlockPos(p);
            }
            buf.writeVarInt(entry.groupIds().size());
            for (UUID gid : entry.groupIds()) {
                buf.writeUUID(gid);
            }
        }
    }

    public static C2SSaveChestLinksPacket decode(FriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        String dim = buf.readUtf(128);
        int gCount = buf.readVarInt();
        List<ChestGroup> groups = new ArrayList<>(gCount);
        for (int i = 0; i < gCount; i++) {
            CompoundTag tag = buf.readNbt();
            if (tag != null) {
                groups.add(ChestGroup.fromNbt(tag));
            }
        }
        int aCount = buf.readVarInt();
        List<AreaLinkSnapshot> links = new ArrayList<>(aCount);
        for (int i = 0; i < aCount; i++) {
            UUID areaId = buf.readUUID();
            int cCount = buf.readVarInt();
            List<BlockPos> chests = new ArrayList<>(cCount);
            for (int c = 0; c < cCount; c++) {
                chests.add(buf.readBlockPos());
            }
            int gidCount = buf.readVarInt();
            List<UUID> gids = new ArrayList<>(gidCount);
            for (int g = 0; g < gidCount; g++) {
                gids.add(buf.readUUID());
            }
            links.add(new AreaLinkSnapshot(areaId, chests, gids));
        }
        return new C2SSaveChestLinksPacket(pos, dim, groups, links);
    }

    public static void handle(C2SSaveChestLinksPacket msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (!(ctx.player() instanceof ServerPlayer sp)) return;
            ServerLevel sl = sp.serverLevel();
            SettlementSavedData data = SettlementSavedData.get(sl.getServer());
            PlayerSettlement settlement = data.getOrCreate(sp.getUUID());

            // Replace ChestGroups in this dimension atomically
            List<UUID> existingDimGroupIds = settlement.getChestGroupsInDimension(msg.dimension).stream()
                    .map(ChestGroup::getId)
                    .toList();
            Set<UUID> incomingGroupIds = new LinkedHashSet<>();
            for (ChestGroup g : msg.dimensionGroups) {
                g.setDimension(msg.dimension);
                settlement.upsertChestGroup(g);
                incomingGroupIds.add(g.getId());
            }
            for (UUID oldId : existingDimGroupIds) {
                if (!incomingGroupIds.contains(oldId)) {
                    settlement.deleteChestGroup(oldId);
                }
            }

            Map<UUID, AreaLinkSnapshot> linkByArea = new HashMap<>();
            for (AreaLinkSnapshot snap : msg.areaLinks) {
                linkByArea.put(snap.areaId(), snap);
            }
            int linkedAreaCount = 0;
            for (WorkArea area : settlement.getWorkAreas()) {
                if (!msg.dimension.equals(area.getDimension())) continue;
                AreaLinkSnapshot snap = linkByArea.get(area.getId());
                if (snap == null) continue;
                area.setLinkedChestPositions(snap.directChests());
                List<UUID> validGids = snap.groupIds().stream()
                        .filter(incomingGroupIds::contains)
                        .toList();
                area.setLinkedChestGroupIds(validGids);
                if (!area.getLinkedChestPositions().isEmpty() || !area.getLinkedChestGroupIds().isEmpty()) {
                    linkedAreaCount++;
                }
            }

            settlement.setPickedChest(msg.dimension, msg.chestPos);
            data.setDirty();

            // Refresh active Earthlings cleanly based on their currently active Work Area
            for (EarthlingRecord rec : settlement.getEarthlings()) {
                if (rec.getStatus() != EarthlingRecord.Status.ACTIVE || rec.getActiveEntityId() == null) continue;
                EarthlingEntity entity = TotemRitualService.findActiveEntity(sl.getServer(), rec.getActiveEntityId());
                if (entity != null && entity.level() == sl) {
                    entity.refreshLinkedChestFromSettlement(sl);
                }
            }

            sp.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                    "msg.hearthling.rune_stone_chest_updated",
                    msg.chestPos.getX(), msg.chestPos.getY(), msg.chestPos.getZ(), linkedAreaCount), true);

            RuneStoneItem.refreshLiveStats(sl, settlement);
            String playerDim = sl.dimension().location().toString();
            BlockPos center = (settlement.hasPlacedTotem() && playerDim.equals(settlement.getTotemDimension()))
                    ? settlement.getTotemPos()
                    : sp.blockPosition();
            PacketDistributor.sendToPlayer(
                    sp,
                    new S2CSettlementSnapshotPacket(playerDim, center, settlement.toNbt(), false,
                            "Updated chest & group links (" + linkedAreaCount + " area(s) linked).")
            );
        });
    }
}

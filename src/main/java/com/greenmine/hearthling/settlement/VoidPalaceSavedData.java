package com.greenmine.hearthling.settlement;

import com.greenmine.hearthling.network.S2CVoidPalaceSyncPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/**
 * Overworld-persisted registry of active/cracking Void Crack Palaces, their 10-second
 * staged emergence progress, and their top-to-bottom post-victory block dissolution queues.
 */
public final class VoidPalaceSavedData extends SavedData {
    private static final String DATA_NAME = "hearthling_void_palaces";
    public static final int RITUAL_DURATION_TICKS = 200;

    public static final class ActivePalace {
        private final UUID id;
        private final String dimension;
        private final BlockPos riftBase;
        private final BlockPos palaceCenter;
        private final BlockPos bossSpawnPos;
        private final BlockPos skyRiftAnchor;
        private final BlockPos palaceMin;
        private final BlockPos palaceMax;
        private final Direction forward;
        private final long spawnGameTime;
        private int ritualElapsedTicks;
        private boolean ritualComplete;
        @Nullable
        private UUID activatorPlayerId;
        private final List<BlockPos> dissolveQueue;
        private boolean dissolving;
        private long dissolveReadyTick;

        // Transient runtime ritual queues rebuilt lazily if server restarts mid-ritual
        @Nullable
        private transient VoidPalaceGenerator.RitualRuntime runtime;

        public ActivePalace(
                UUID id,
                String dimension,
                BlockPos riftBase,
                BlockPos palaceCenter,
                BlockPos bossSpawnPos,
                BlockPos skyRiftAnchor,
                BlockPos palaceMin,
                BlockPos palaceMax,
                Direction forward,
                long spawnGameTime,
                int ritualElapsedTicks,
                boolean ritualComplete,
                @Nullable UUID activatorPlayerId,
                List<BlockPos> dissolveQueue,
                boolean dissolving,
                long dissolveReadyTick
        ) {
            this.id = id;
            this.dimension = dimension;
            this.riftBase = riftBase;
            this.palaceCenter = palaceCenter;
            this.bossSpawnPos = bossSpawnPos;
            this.skyRiftAnchor = skyRiftAnchor;
            this.palaceMin = palaceMin;
            this.palaceMax = palaceMax;
            this.forward = (forward != null && forward.getAxis().isHorizontal()) ? forward : Direction.NORTH;
            this.spawnGameTime = spawnGameTime;
            this.ritualElapsedTicks = ritualElapsedTicks;
            this.ritualComplete = ritualComplete;
            this.activatorPlayerId = activatorPlayerId;
            this.dissolveQueue = new ArrayList<>(dissolveQueue);
            this.dissolving = dissolving;
            this.dissolveReadyTick = dissolveReadyTick;
        }

        public UUID getId() { return id; }
        public String getDimension() { return dimension; }
        public BlockPos getRiftBase() { return riftBase; }
        public BlockPos getPalaceCenter() { return palaceCenter; }
        public BlockPos getBossSpawnPos() { return bossSpawnPos; }
        public BlockPos getSkyRiftAnchor() { return skyRiftAnchor; }
        public BlockPos getPalaceMin() { return palaceMin; }
        public BlockPos getPalaceMax() { return palaceMax; }
        public Direction getForward() { return forward; }
        public long getSpawnGameTime() { return spawnGameTime; }
        public int getRitualElapsedTicks() { return ritualElapsedTicks; }
        public boolean isRitualComplete() { return ritualComplete; }
        @Nullable public UUID getActivatorPlayerId() { return activatorPlayerId; }
        public List<BlockPos> getDissolveQueue() { return dissolveQueue; }
        public boolean isDissolving() { return dissolving; }
        public long getDissolveReadyTick() { return dissolveReadyTick; }

        public void setRitualElapsedTicks(int ticks) {
            this.ritualElapsedTicks = Math.max(0, Math.min(RITUAL_DURATION_TICKS, ticks));
        }

        public void markRitualComplete(List<BlockPos> sortedDissolvePositions) {
            this.ritualElapsedTicks = RITUAL_DURATION_TICKS;
            this.ritualComplete = true;
            this.runtime = null;
            this.dissolveQueue.clear();
            this.dissolveQueue.addAll(sortedDissolvePositions);
        }

        @Nullable
        public VoidPalaceGenerator.RitualRuntime getRuntime() {
            return runtime;
        }

        public void setRuntime(@Nullable VoidPalaceGenerator.RitualRuntime runtime) {
            this.runtime = runtime;
        }

        public boolean isInsideBounds(String dim, BlockPos pos) {
            if (dim == null || pos == null || !dim.equals(this.dimension)) return false;
            return pos.getX() >= palaceMin.getX() - 4 && pos.getX() <= palaceMax.getX() + 4
                    && pos.getY() >= palaceMin.getY() - 4 && pos.getY() <= palaceMax.getY() + 6
                    && pos.getZ() >= palaceMin.getZ() - 4 && pos.getZ() <= palaceMax.getZ() + 4;
        }

        public void startDissolve(long readyTick) {
            this.dissolving = true;
            this.dissolveReadyTick = readyTick;
        }

        public S2CVoidPalaceSyncPacket.Entry toSyncEntry() {
            return new S2CVoidPalaceSyncPacket.Entry(
                    id,
                    riftBase,
                    palaceCenter,
                    skyRiftAnchor,
                    forward.get3DDataValue(),
                    spawnGameTime,
                    ritualElapsedTicks,
                    RITUAL_DURATION_TICKS,
                    ritualComplete,
                    dissolving,
                    dissolveReadyTick
            );
        }

        public CompoundTag toNbt() {
            CompoundTag tag = new CompoundTag();
            tag.putUUID("Id", id);
            tag.putString("Dimension", dimension);
            tag.putLong("RiftBase", riftBase.asLong());
            tag.putLong("PalaceCenter", palaceCenter.asLong());
            tag.putLong("BossSpawn", bossSpawnPos.asLong());
            tag.putLong("SkyRiftAnchor", skyRiftAnchor.asLong());
            tag.putLong("Min", palaceMin.asLong());
            tag.putLong("Max", palaceMax.asLong());
            tag.putInt("Forward", forward.get3DDataValue());
            tag.putLong("SpawnGameTime", spawnGameTime);
            tag.putInt("RitualTicks", ritualElapsedTicks);
            tag.putBoolean("RitualComplete", ritualComplete);
            if (activatorPlayerId != null) {
                tag.putUUID("ActivatorId", activatorPlayerId);
            }
            long[] packed = new long[dissolveQueue.size()];
            for (int i = 0; i < dissolveQueue.size(); i++) {
                packed[i] = dissolveQueue.get(i).asLong();
            }
            tag.putLongArray("DissolveQueue", packed);
            tag.putBoolean("Dissolving", dissolving);
            tag.putLong("ReadyTick", dissolveReadyTick);
            return tag;
        }

        public static ActivePalace fromNbt(CompoundTag tag) {
            UUID id = tag.hasUUID("Id") ? tag.getUUID("Id") : UUID.randomUUID();
            String dim = tag.getString("Dimension");
            BlockPos rift = BlockPos.of(tag.getLong("RiftBase"));
            BlockPos boss = BlockPos.of(tag.getLong("BossSpawn"));
            BlockPos center = tag.contains("PalaceCenter") ? BlockPos.of(tag.getLong("PalaceCenter")) : boss.below(2);
            Direction forward = tag.contains("Forward")
                    ? Direction.from3DDataValue(tag.getInt("Forward")) : Direction.NORTH;
            if (!forward.getAxis().isHorizontal()) forward = Direction.NORTH;
            BlockPos skyAnchor = tag.contains("SkyRiftAnchor")
                    ? BlockPos.of(tag.getLong("SkyRiftAnchor"))
                    : center.relative(forward, 24).above(26);
            BlockPos min = BlockPos.of(tag.getLong("Min"));
            BlockPos max = BlockPos.of(tag.getLong("Max"));
            long spawnTime = tag.getLong("SpawnGameTime");
            boolean ritualComplete = !tag.contains("RitualComplete") || tag.getBoolean("RitualComplete");
            int ritualTicks = tag.contains("RitualTicks") ? tag.getInt("RitualTicks") : RITUAL_DURATION_TICKS;
            UUID activator = tag.hasUUID("ActivatorId") ? tag.getUUID("ActivatorId") : null;
            long[] packed = tag.getLongArray("DissolveQueue");
            List<BlockPos> queue = new ArrayList<>(packed.length);
            for (long l : packed) {
                queue.add(BlockPos.of(l));
            }
            boolean dissolving = tag.getBoolean("Dissolving");
            long ready = tag.getLong("ReadyTick");
            return new ActivePalace(
                    id, dim, rift, center, boss, skyAnchor, min, max, forward,
                    spawnTime, ritualTicks, ritualComplete, activator, queue, dissolving, ready
            );
        }
    }

    private final List<ActivePalace> activePalaces = new ArrayList<>();

    public static VoidPalaceSavedData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(VoidPalaceSavedData::new, VoidPalaceSavedData::load, null),
                DATA_NAME
        );
    }

    public VoidPalaceSavedData() {}

    public static VoidPalaceSavedData load(CompoundTag tag, HolderLookup.Provider registries) {
        VoidPalaceSavedData data = new VoidPalaceSavedData();
        ListTag list = tag.getList("Palaces", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            data.activePalaces.add(ActivePalace.fromNbt(list.getCompound(i)));
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (ActivePalace p : activePalaces) {
            list.add(p.toNbt());
        }
        tag.put("Palaces", list);
        return tag;
    }

    public ActivePalace registerRitualPalace(
            String dimension,
            VoidPalaceBlueprint.PalacePlan plan,
            long spawnGameTime,
            @Nullable UUID activatorPlayerId
    ) {
        ActivePalace palace = new ActivePalace(
                UUID.randomUUID(),
                dimension,
                plan.riftBase(),
                plan.palaceCenter(),
                plan.bossSpawnPos(),
                plan.skyRiftAnchor(),
                plan.palaceMin(),
                plan.palaceMax(),
                plan.forward(),
                spawnGameTime,
                0,
                false,
                activatorPlayerId,
                List.of(),
                false,
                0L
        );
        activePalaces.add(palace);
        setDirty();
        return palace;
    }

    public ActivePalace registerPalace(
            String dimension,
            VoidPalaceBlueprint.PalacePlan plan,
            long spawnGameTime,
            List<BlockPos> sortedDissolvePositions
    ) {
        ActivePalace palace = new ActivePalace(
                UUID.randomUUID(),
                dimension,
                plan.riftBase(),
                plan.palaceCenter(),
                plan.bossSpawnPos(),
                plan.skyRiftAnchor(),
                plan.palaceMin(),
                plan.palaceMax(),
                plan.forward(),
                spawnGameTime,
                RITUAL_DURATION_TICKS,
                true,
                null,
                sortedDissolvePositions,
                false,
                0L
        );
        activePalaces.add(palace);
        setDirty();
        return palace;
    }

    public boolean hasPalaceNear(String dimension, BlockPos pos, int minSpacing) {
        if (dimension == null || pos == null) return false;
        double limitSq = (double) minSpacing * minSpacing;
        for (ActivePalace p : activePalaces) {
            if (!dimension.equals(p.getDimension())) continue;
            double dx = p.getRiftBase().getX() - pos.getX();
            double dz = p.getRiftBase().getZ() - pos.getZ();
            if (dx * dx + dz * dz < limitSq) {
                return true;
            }
            double cx = p.getPalaceCenter().getX() - pos.getX();
            double cz = p.getPalaceCenter().getZ() - pos.getZ();
            if (cx * cx + cz * cz < limitSq) {
                return true;
            }
        }
        return false;
    }

    public boolean scheduleDissolveNear(MinecraftServer server, String dimension, BlockPos pos, long readyTick) {
        boolean any = false;
        for (ActivePalace p : activePalaces) {
            if (!p.isDissolving() && p.isInsideBounds(dimension, pos)) {
                p.startDissolve(readyTick);
                any = true;
            }
        }
        if (any) {
            setDirty();
            broadcastSyncToDimension(server, dimension);
        }
        return any;
    }

    public List<ActivePalace> getActivePalaces() {
        return activePalaces;
    }

    public boolean removeEmptyPalaces() {
        Iterator<ActivePalace> it = activePalaces.iterator();
        boolean removed = false;
        while (it.hasNext()) {
            ActivePalace p = it.next();
            if (p.isRitualComplete() && p.getDissolveQueue().isEmpty()) {
                it.remove();
                removed = true;
            }
        }
        if (removed) {
            setDirty();
        }
        return removed;
    }

    public void syncToPlayer(ServerPlayer player) {
        String dim = player.serverLevel().dimension().location().toString();
        PacketDistributor.sendToPlayer(player, buildSyncPacket(dim));
    }

    public void broadcastSyncToDimension(MinecraftServer server, String dimension) {
        ResourceLocation dimLoc = ResourceLocation.tryParse(dimension);
        if (dimLoc == null) return;
        ResourceKey<Level> key = ResourceKey.create(Registries.DIMENSION, dimLoc);
        ServerLevel sl = server.getLevel(key);
        if (sl == null) return;
        S2CVoidPalaceSyncPacket pkt = buildSyncPacket(dimension);
        for (ServerPlayer sp : sl.players()) {
            PacketDistributor.sendToPlayer(sp, pkt);
        }
    }

    private S2CVoidPalaceSyncPacket buildSyncPacket(String dimension) {
        List<S2CVoidPalaceSyncPacket.Entry> entries = new ArrayList<>();
        for (ActivePalace p : activePalaces) {
            if (dimension.equals(p.getDimension())) {
                entries.add(p.toSyncEntry());
            }
        }
        return new S2CVoidPalaceSyncPacket(entries);
    }
}

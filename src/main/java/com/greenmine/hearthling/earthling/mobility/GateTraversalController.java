package com.greenmine.hearthling.earthling.mobility;

import com.greenmine.hearthling.entity.EarthlingAllianceHelper;
import com.greenmine.hearthling.entity.EarthlingEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * Handles Earthling traversal through FenceGateBlocks and hand-openable DoorBlocks:
 * 1) Opens closed gates/doors along the active path (or directly ahead),
 * 2) Repels nearby Animals and non-ally Mobs away from Earthling-opened doorways so livestock cannot escape,
 * 3) Auto-closes only gates/doors opened by Earthlings once all passing Earthlings have cleared them.
 */
public final class GateTraversalController {
    public static final int SAFETY_TIMEOUT_TICKS = 40;
    public static final double OPEN_REACH_SQ = 2.25 * 2.25;
    public static final double CLEAR_DISTANCE_SQ = 1.35 * 1.35;
    public static final double REPEL_RADIUS = 2.5;
    public static final double REPEL_STRENGTH = 0.18;

    private static final Map<ServerLevel, LevelGateState> LEVEL_STATES = new WeakHashMap<>();

    private final EarthlingEntity earthling;

    public GateTraversalController(EarthlingEntity earthling) {
        this.earthling = earthling;
    }

    public void tick(ServerLevel level) {
        if (level == null || !earthling.isAlive()) return;
        LevelGateState state = LEVEL_STATES.computeIfAbsent(level, ignored -> new LevelGateState());
        long now = level.getGameTime();

        // 1. Open any closed gate/door on the upcoming path or directly ahead
        List<BlockPos> candidates = collectUpcomingDoorways();
        for (BlockPos pos : candidates) {
            if (earthling.distanceToSqr(Vec3.atCenterOf(pos)) > OPEN_REACH_SQ) continue;
            BlockState bs = level.getBlockState(pos);
            if (!isSupportedDoorway(bs)) continue;

            boolean isOpen = isDoorwayOpen(bs);
            if (!isOpen) {
                setDoorwayOpen(level, pos, bs, true);
                state.tracker.markOpened(pos, earthling.getUUID(), now);
            } else if (state.tracker.isTracked(pos)) {
                // Another Earthling opened this gate; join as a passing Earthling so it stays open for us
                state.tracker.addPasser(pos, earthling.getUUID(), now);
            }
        }

        // 2. Release this Earthling from any tracked gates she has cleared
        List<BlockPos> toClose = state.tracker.updateAndCollectClosable(
                earthling.getUUID(),
                now,
                pos -> hasClearedDoorway(pos)
        );
        for (BlockPos pos : toClose) {
            BlockState bs = level.getBlockState(pos);
            if (isSupportedDoorway(bs) && isDoorwayOpen(bs)) {
                setDoorwayOpen(level, pos, bs, false);
            }
        }

        // 3. Once per game tick per level, repel mobs away from any currently Earthling-opened gate/door
        if (state.lastRepelTick != now) {
            state.lastRepelTick = now;
            repelMobsAroundActiveGates(level, state.tracker, earthling);
        }
    }

    private List<BlockPos> collectUpcomingDoorways() {
        List<BlockPos> result = new ArrayList<>(6);
        Path path = earthling.getNavigation().getPath();
        if (path != null && !path.isDone()) {
            int idx = path.getNextNodeIndex();
            int end = Math.min(path.getNodeCount(), idx + 3);
            for (int i = Math.max(0, idx - 1); i < end; i++) {
                Node node = path.getNode(i);
                BlockPos np = new BlockPos(node.x, node.y, node.z);
                addIfNotPresent(result, np);
                addIfNotPresent(result, np.above());
            }
        }

        BlockPos self = earthling.blockPosition();
        Direction facing = earthling.getDirection();
        addIfNotPresent(result, self);
        addIfNotPresent(result, self.relative(facing));
        addIfNotPresent(result, self.relative(facing).above());
        return result;
    }

    private static void addIfNotPresent(List<BlockPos> list, BlockPos pos) {
        if (!list.contains(pos)) {
            list.add(pos);
        }
    }

    private boolean hasClearedDoorway(BlockPos pos) {
        Vec3 center = Vec3.atCenterOf(pos);
        if (earthling.distanceToSqr(center) <= CLEAR_DISTANCE_SQ) {
            return false;
        }
        AABB gateBox = new AABB(pos).inflate(0.15);
        return !earthling.getBoundingBox().intersects(gateBox);
    }

    private static void repelMobsAroundActiveGates(ServerLevel level, ActiveGateTracker tracker, EarthlingEntity earthling) {
        if (tracker.activePositions().isEmpty()) return;
        for (BlockPos gatePos : tracker.activePositions()) {
            Vec3 gateCenter = Vec3.atCenterOf(gatePos);
            AABB searchBox = AABB.ofSize(gateCenter, REPEL_RADIUS * 2.0 + 0.5, 3.0, REPEL_RADIUS * 2.0 + 0.5);
            List<Mob> mobs = level.getEntitiesOfClass(Mob.class, searchBox, mob -> shouldRepelMob(earthling, mob));
            for (Mob mob : mobs) {
                Vec3 push = computeRepelVector(gateCenter, mob.position(), REPEL_RADIUS, REPEL_STRENGTH);
                if (push.lengthSqr() > 1.0E-6) {
                    if (mob.getNavigation().isInProgress()) {
                        mob.getNavigation().stop();
                    }
                    Vec3 cur = mob.getDeltaMovement();
                    mob.setDeltaMovement(cur.x + push.x, cur.y, cur.z + push.z);
                    mob.hasImpulse = true;
                }
            }
        }
    }

    private static boolean shouldRepelMob(EarthlingEntity earthling, Mob mob) {
        if (mob == null || !mob.isAlive()) return false;
        if (mob instanceof EarthlingEntity) return false;
        // Always repel barn livestock (Animals) so cows/sheep/pigs/etc. cannot slip out
        if (mob instanceof Animal) return true;
        // Skip allied/tamed non-animal summons/companions
        return !EarthlingAllianceHelper.isAlliedEntity(earthling, mob);
    }

    public static boolean isSupportedDoorway(BlockState state) {
        if (state == null) return false;
        if (state.getBlock() instanceof FenceGateBlock) return true;
        return state.getBlock() instanceof DoorBlock door && door.type().canOpenByHand();
    }

    private static boolean isDoorwayOpen(BlockState state) {
        if (state.getBlock() instanceof FenceGateBlock) {
            return state.getValue(FenceGateBlock.OPEN);
        }
        if (state.getBlock() instanceof DoorBlock) {
            return state.getValue(DoorBlock.OPEN);
        }
        return false;
    }

    private void setDoorwayOpen(ServerLevel level, BlockPos pos, BlockState state, boolean open) {
        if (state.getBlock() instanceof FenceGateBlock) {
            if (state.getValue(FenceGateBlock.OPEN) != open) {
                level.setBlock(pos, state.setValue(FenceGateBlock.OPEN, open), Block.UPDATE_CLIENTS | Block.UPDATE_NEIGHBORS);
                level.playSound(null, pos, open ? SoundEvents.FENCE_GATE_OPEN : SoundEvents.FENCE_GATE_CLOSE, SoundSource.BLOCKS, 0.8F, 1.0F);
                level.gameEvent(earthling, open ? GameEvent.BLOCK_OPEN : GameEvent.BLOCK_CLOSE, pos);
            }
        } else if (state.getBlock() instanceof DoorBlock door) {
            if (state.getValue(DoorBlock.OPEN) != open) {
                door.setOpen(earthling, level, state, pos, open);
            }
        }
    }

    /**
     * Pure-logic horizontal repel vector pushing a mob away from {@code gateCenter}.
     */
    public static Vec3 computeRepelVector(Vec3 gateCenter, Vec3 mobPos, double radius, double strength) {
        if (gateCenter == null || mobPos == null || radius <= 0.0 || strength <= 0.0) {
            return Vec3.ZERO;
        }
        double dx = mobPos.x - gateCenter.x;
        double dz = mobPos.z - gateCenter.z;
        double distSq = dx * dx + dz * dz;
        if (distSq > radius * radius) {
            return Vec3.ZERO;
        }
        double dist = Math.sqrt(distSq);
        if (dist < 1.0E-4) {
            return new Vec3(strength, 0.0, 0.0);
        }
        double falloff = 1.0 - (dist / radius) * 0.45;
        double scale = (strength * falloff) / dist;
        return new Vec3(dx * scale, 0.0, dz * scale);
    }

    private static final class LevelGateState {
        final ActiveGateTracker tracker = new ActiveGateTracker(SAFETY_TIMEOUT_TICKS);
        long lastRepelTick = Long.MIN_VALUE;
    }

    /**
     * Pure-logic tracker for Earthling-opened gates/doors with multi-Earthling reference counting
     * and a safety timeout so gates never stay stuck open.
     */
    public static final class ActiveGateTracker {
        private final int timeoutTicks;
        private final Map<BlockPos, GateEntry> entries = new HashMap<>();

        public ActiveGateTracker(int timeoutTicks) {
            this.timeoutTicks = Math.max(1, timeoutTicks);
        }

        public void markOpened(BlockPos pos, UUID earthlingId, long gameTime) {
            BlockPos key = pos.immutable();
            GateEntry entry = entries.computeIfAbsent(key, ignored -> new GateEntry(gameTime));
            entry.passingEarthlings.add(earthlingId);
            entry.lastActiveTick = gameTime;
        }

        public void addPasser(BlockPos pos, UUID earthlingId, long gameTime) {
            GateEntry entry = entries.get(pos);
            if (entry != null) {
                entry.passingEarthlings.add(earthlingId);
                entry.lastActiveTick = gameTime;
            }
        }

        public boolean isTracked(BlockPos pos) {
            return entries.containsKey(pos);
        }

        public Set<BlockPos> activePositions() {
            return Set.copyOf(entries.keySet());
        }

        public List<BlockPos> updateAndCollectClosable(
                UUID earthlingId,
                long gameTime,
                java.util.function.Predicate<BlockPos> clearedPredicate
        ) {
            List<BlockPos> closable = new ArrayList<>();
            Iterator<Map.Entry<BlockPos, GateEntry>> it = entries.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<BlockPos, GateEntry> mapEntry = it.next();
                BlockPos pos = mapEntry.getKey();
                GateEntry entry = mapEntry.getValue();
                if (entry.passingEarthlings.contains(earthlingId) && clearedPredicate.test(pos)) {
                    entry.passingEarthlings.remove(earthlingId);
                }
                boolean timedOut = (gameTime - entry.lastActiveTick) >= timeoutTicks;
                if (entry.passingEarthlings.isEmpty() || timedOut) {
                    closable.add(pos);
                    it.remove();
                }
            }
            return closable;
        }

        private static final class GateEntry {
            final Set<UUID> passingEarthlings = new HashSet<>();
            long lastActiveTick;

            GateEntry(long lastActiveTick) {
                this.lastActiveTick = lastActiveTick;
            }
        }
    }
}

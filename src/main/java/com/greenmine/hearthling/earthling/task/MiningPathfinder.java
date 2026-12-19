package com.greenmine.hearthling.earthling.task;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;

/**
 * 3D A* pathfinder tailored for Earthling mining:
 * prefers open cave/air paths, allows safe swimming through water without requiring blocks,
 * carves 1-block walkable stairs when changing elevation, and strictly avoids lava and unbreakable blocks.
 */
public final class MiningPathfinder {
    public static final int DEFAULT_MAX_EXPANSIONS = 2400;
    private static final float HEURISTIC_DIG_WEIGHT = 10.0f;
    private static final double GOAL_REACH_SQ = 7.5;
    private static final float WATER_STEP_PENALTY = 1.4f;
    private static final float BRIDGE_COST = 6.5f;
    private static final float DIG_TURN_PENALTY = 2.5f;
    private static final float DIG_OSCILLATION_PENALTY = 3.0f;

    private static final int[][] CARDINAL_DIRS = {
            {1, 0}, {-1, 0}, {0, 1}, {0, -1}
    };

    private MiningPathfinder() {}

    /**
     * Minimal world abstraction enabling pure-Java unit testing without Minecraft bootstrap.
     */
    public interface WorldView {
        boolean isLoaded(BlockPos pos);

        /**
         * True when the entity can occupy or move through this block without breaking it (air, replaceable, or water).
         */
        boolean isPassable(BlockPos pos);

        /**
         * True when this block provides solid footing to stand on.
         */
        boolean isSolidSupport(BlockPos pos);

        boolean isWater(BlockPos pos);

        boolean isLava(BlockPos pos);

        boolean isUnbreakableOrProtected(BlockPos pos);

        float getBreakCost(BlockPos pos);

        static WorldView fromLevel(Level level, BlockPos linkedChestPos) {
            return new LevelWorldView(level, linkedChestPos, null, null, null, java.util.List.of(), false);
        }

        static WorldView fromLevelForMineGate(
                Level level,
                BlockPos linkedChestPos,
                MineSafetyRules.Context safetyContext,
                com.greenmine.hearthling.settlement.PlayerSettlement settlement,
                String dimension,
                java.util.Collection<com.greenmine.hearthling.settlement.BrightAuraService.MobileAuraSource> mobileAuras
        ) {
            return fromLevelForMineGate(level, linkedChestPos, safetyContext, settlement, dimension, mobileAuras, false);
        }

        static WorldView fromLevelForMineGate(
                Level level,
                BlockPos linkedChestPos,
                MineSafetyRules.Context safetyContext,
                com.greenmine.hearthling.settlement.PlayerSettlement settlement,
                String dimension,
                java.util.Collection<com.greenmine.hearthling.settlement.BrightAuraService.MobileAuraSource> mobileAuras,
                boolean carrierHasMobileTorch
        ) {
            return new LevelWorldView(level, linkedChestPos, safetyContext, settlement, dimension, mobileAuras, carrierHasMobileTorch);
        }
    }

    public record PathResult(List<PlanStep> steps, BlockPos arrivalPos, boolean found) {
        public static PathResult notFound(BlockPos fallback) {
            return new PathResult(List.of(), fallback, false);
        }
    }

    private record Transition(
            BlockPos to,
            float cost,
            List<BlockPos> breaksTopDown,
            BlockPos dryBridgePos
    ) {}

    private static final class SearchNode {
        final BlockPos pos;
        final float g;
        final float f;
        final SearchNode parent;
        final Transition via;
        final int dirX;
        final int dirZ;
        final int lastDy;

        SearchNode(BlockPos pos, float g, float f, SearchNode parent, Transition via, int dirX, int dirZ, int lastDy) {
            this.pos = pos;
            this.g = g;
            this.f = f;
            this.parent = parent;
            this.via = via;
            this.dirX = dirX;
            this.dirZ = dirZ;
            this.lastDy = lastDy;
        }
    }

    public static PathResult findPathSteps(
            WorldView world,
            BlockPos startFeet,
            BlockPos targetOre,
            boolean allowDryBridging,
            int maxExpansions
    ) {
        if (world == null || startFeet == null || targetOre == null) {
            return PathResult.notFound(startFeet);
        }
        if (isGoal(world, startFeet, targetOre)) {
            return new PathResult(List.of(), startFeet.immutable(), true);
        }

        int budget = Math.max(64, maxExpansions);
        int optimalBudget = Math.min(budget, 900);
        PathResult optimal = runAStar(world, startFeet, targetOre, allowDryBridging, optimalBudget, 1.0f);
        if (optimal.found() || budget <= optimalBudget) {
            return optimal;
        }
        return runAStar(world, startFeet, targetOre, allowDryBridging, budget - optimalBudget, HEURISTIC_DIG_WEIGHT);
    }

    private static PathResult runAStar(
            WorldView world,
            BlockPos startFeet,
            BlockPos targetOre,
            boolean allowDryBridging,
            int budget,
            float heuristicWeight
    ) {
        PriorityQueue<SearchNode> open = new PriorityQueue<>(Comparator.comparingDouble(n -> n.f));
        Map<BlockPos, Float> bestG = new HashMap<>();
        Set<BlockPos> closed = new HashSet<>();

        BlockPos start = startFeet.immutable();
        SearchNode root = new SearchNode(start, 0.0f, heuristic(start, targetOre, heuristicWeight), null, null, 0, 0, 0);
        open.add(root);
        bestG.put(start, 0.0f);

        int expansions = 0;
        while (!open.isEmpty() && expansions < budget) {
            SearchNode cur = open.poll();
            if (!closed.add(cur.pos)) {
                continue;
            }
            if (isGoal(world, cur.pos, targetOre)) {
                return reconstruct(cur);
            }
            expansions++;

            for (int[] dir : CARDINAL_DIRS) {
                int dx = dir[0];
                int dz = dir[1];

                tryExpand(world, cur, dx, 0, dz, targetOre, allowDryBridging, heuristicWeight, open, bestG, closed);
                tryExpand(world, cur, dx, 1, dz, targetOre, allowDryBridging, heuristicWeight, open, bestG, closed);
                tryExpand(world, cur, dx, -1, dz, targetOre, allowDryBridging, heuristicWeight, open, bestG, closed);
            }
        }

        return PathResult.notFound(start);
    }

    private static boolean isGoal(WorldView world, BlockPos feetPos, BlockPos targetOre) {
        if (feetPos.equals(targetOre) || feetPos.above().equals(targetOre)) {
            return false;
        }
        if (feetPos.distSqr(targetOre) > GOAL_REACH_SQ) {
            return false;
        }
        return hasClearSightline(world, feetPos.above(), targetOre);
    }

    /**
     * Checks that no solid/unpassable block occludes the direct line between eye position and target block.
     */
    public static boolean hasClearSightline(WorldView world, BlockPos fromEye, BlockPos target) {
        if (world == null || fromEye == null || target == null) {
            return false;
        }
        double x0 = fromEye.getX() + 0.5;
        double y0 = fromEye.getY() + 0.5;
        double z0 = fromEye.getZ() + 0.5;
        double dx = (target.getX() + 0.5) - x0;
        double dy = (target.getY() + 0.5) - y0;
        double dz = (target.getZ() + 0.5) - z0;
        double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
        int samples = Math.max(4, (int) Math.ceil(dist * 3.0));
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int i = 1; i < samples; i++) {
            double t = (double) i / samples;
            int bx = (int) Math.floor(x0 + dx * t);
            int by = (int) Math.floor(y0 + dy * t);
            int bz = (int) Math.floor(z0 + dz * t);
            p.set(bx, by, bz);
            if (p.equals(fromEye) || p.equals(target)) {
                continue;
            }
            if (!world.isLoaded(p) || !world.isPassable(p)) {
                return false;
            }
        }
        return true;
    }

    private static float heuristic(BlockPos from, BlockPos target, float weight) {
        int dx = Math.abs(target.getX() - from.getX());
        int dy = Math.abs(target.getY() - from.getY());
        int dz = Math.abs(target.getZ() - from.getZ());
        return (float) (dx + dz + dy * 1.35) * weight;
    }

    private static void tryExpand(
            WorldView world,
            SearchNode cur,
            int dx,
            int dy,
            int dz,
            BlockPos targetOre,
            boolean allowDryBridging,
            float heuristicWeight,
            PriorityQueue<SearchNode> open,
            Map<BlockPos, Float> bestG,
            Set<BlockPos> closed
    ) {
        Transition tr = evaluateTransition(world, cur.pos, dx, dy, dz, allowDryBridging);
        if (tr == null || closed.contains(tr.to)) {
            return;
        }
        float stepCost = tr.cost;
        if (!tr.breaksTopDown.isEmpty() && cur.parent != null) {
            if (cur.dirX != dx || cur.dirZ != dz) {
                stepCost += DIG_TURN_PENALTY;
            }
            if ((dy == 1 && cur.lastDy == -1) || (dy == -1 && cur.lastDy == 1)) {
                stepCost += DIG_OSCILLATION_PENALTY;
            }
        }
        float nextG = cur.g + stepCost;
        Float prevG = bestG.get(tr.to);
        if (prevG != null && nextG >= prevG) {
            return;
        }
        bestG.put(tr.to, nextG);
        float f = nextG + heuristic(tr.to, targetOre, heuristicWeight);
        open.add(new SearchNode(tr.to, nextG, f, cur, tr, dx, dz, dy));
    }

    private static Transition evaluateTransition(
            WorldView world,
            BlockPos from,
            int dx,
            int dy,
            int dz,
            boolean allowDryBridging
    ) {
        BlockPos to = from.offset(dx, dy, dz).immutable();
        if (!world.isLoaded(to) || !world.isLoaded(to.above()) || !world.isLoaded(to.below())) {
            return null;
        }

        BlockPos c0;
        BlockPos c1;
        BlockPos c2 = null;
        if (dy == 0) {
            // Level step: clear head then feet
            c0 = to.above();
            c1 = to;
        } else if (dy == 1) {
            // Step up: clear headroom above current spot first, then target head, then target feet
            BlockPos curHeadroom = from.above(2);
            if (!world.isLoaded(curHeadroom)) return null;
            c0 = curHeadroom;
            c1 = to.above();
            c2 = to;
        } else if (dy == -1) {
            // Step down: clear upper entry, mid, then target feet (top-down)
            BlockPos entryHead = from.offset(dx, 1, dz);
            BlockPos entryMid = from.offset(dx, 0, dz);
            if (!world.isLoaded(entryHead) || !world.isLoaded(entryMid)) return null;
            c0 = entryHead;
            c1 = entryMid;
            c2 = to;
        } else {
            return null;
        }

        float moveCost = (dy == 0) ? 1.0f : 1.4f;
        boolean touchesWater = world.isWater(to) || world.isWater(to.above()) || world.isWater(to.below());

        List<BlockPos> breaksTopDown = null;
        int cCount = (c2 != null) ? 3 : 2;
        for (int i = 0; i < cCount; i++) {
            BlockPos p = (i == 0) ? c0 : (i == 1 ? c1 : c2);
            if (world.isLava(p)) {
                return null;
            }
            if (!world.isPassable(p)) {
                if (world.isUnbreakableOrProtected(p) || hasAdjacentLava(world, p)) {
                    return null;
                }
                if (breaksTopDown == null) {
                    breaksTopDown = new ArrayList<>(3);
                }
                breaksTopDown.add(p.immutable());
                moveCost += world.getBreakCost(p);
            }
        }

        BlockPos floor = to.below();
        if (world.isLava(floor)) {
            return null;
        }

        BlockPos dryBridgePos = null;
        boolean supported = world.isSolidSupport(floor) || world.isWater(to) || world.isWater(floor);
        if (!supported) {
            if (!allowDryBridging || world.isUnbreakableOrProtected(floor) || hasAdjacentLava(world, floor)) {
                return null;
            }
            dryBridgePos = floor.immutable();
            moveCost += BRIDGE_COST;
        }

        if (touchesWater) {
            moveCost += WATER_STEP_PENALTY;
        }

        return new Transition(to, moveCost, breaksTopDown != null ? breaksTopDown : List.of(), dryBridgePos);
    }

    private static boolean hasAdjacentLava(WorldView world, BlockPos pos) {
        for (Direction d : Direction.values()) {
            if (d == Direction.DOWN) continue;
            BlockPos n = pos.relative(d);
            if (world.isLoaded(n) && world.isLava(n)) {
                return true;
            }
        }
        return false;
    }

    private static PathResult reconstruct(SearchNode goalNode) {
        List<Transition> transitions = new ArrayList<>();
        SearchNode cursor = goalNode;
        while (cursor != null && cursor.via != null) {
            transitions.add(cursor.via);
            cursor = cursor.parent;
        }
        Collections.reverse(transitions);

        Set<PlanStep> ordered = new LinkedHashSet<>();
        for (Transition tr : transitions) {
            for (BlockPos breakPos : tr.breaksTopDown) {
                ordered.add(PlanStep.breakBlock(breakPos));
            }
            if (tr.dryBridgePos != null) {
                ordered.add(PlanStep.placeSolid(tr.dryBridgePos));
            }
        }
        return new PathResult(new ArrayList<>(ordered), goalNode.pos.immutable(), true);
    }

    private static final class LevelWorldView implements WorldView {
        private final Level level;
        private final BlockPos linkedChestPos;
        private final MineSafetyRules.Context safetyContext;
        private final com.greenmine.hearthling.settlement.PlayerSettlement settlement;
        private final String dimension;
        private final java.util.Collection<com.greenmine.hearthling.settlement.BrightAuraService.MobileAuraSource> mobileAuras;
        private final boolean carrierHasMobileTorch;
        private final it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<BlockState> stateCache =
                new it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<>(512);
        private final it.unimi.dsi.fastutil.longs.Long2BooleanOpenHashMap chunkLoadedCache =
                new it.unimi.dsi.fastutil.longs.Long2BooleanOpenHashMap(64);

        LevelWorldView(
                Level level,
                BlockPos linkedChestPos,
                MineSafetyRules.Context safetyContext,
                com.greenmine.hearthling.settlement.PlayerSettlement settlement,
                String dimension,
                java.util.Collection<com.greenmine.hearthling.settlement.BrightAuraService.MobileAuraSource> mobileAuras,
                boolean carrierHasMobileTorch
        ) {
            this.level = level;
            this.linkedChestPos = linkedChestPos;
            this.safetyContext = safetyContext;
            this.settlement = settlement;
            this.dimension = dimension;
            this.mobileAuras = mobileAuras;
            this.carrierHasMobileTorch = carrierHasMobileTorch;
        }

        private BlockState getCachedState(BlockPos pos) {
            long key = pos.asLong();
            BlockState cached = stateCache.get(key);
            if (cached != null) {
                return cached;
            }
            BlockState fetched = level.getBlockState(pos);
            stateCache.put(key, fetched);
            return fetched;
        }

        @Override
        public boolean isLoaded(BlockPos pos) {
            long chunkKey = net.minecraft.world.level.ChunkPos.asLong(pos.getX() >> 4, pos.getZ() >> 4);
            if (chunkLoadedCache.containsKey(chunkKey)) {
                return chunkLoadedCache.get(chunkKey);
            }
            boolean loaded = level.isLoaded(pos);
            chunkLoadedCache.put(chunkKey, loaded);
            return loaded;
        }

        @Override
        public boolean isPassable(BlockPos pos) {
            BlockState state = getCachedState(pos);
            return !state.blocksMotion() && !state.getFluidState().is(FluidTags.LAVA);
        }

        @Override
        public boolean isSolidSupport(BlockPos pos) {
            BlockState state = getCachedState(pos);
            return state.blocksMotion() && !state.getFluidState().is(FluidTags.LAVA);
        }

        @Override
        public boolean isWater(BlockPos pos) {
            return getCachedState(pos).getFluidState().is(FluidTags.WATER);
        }

        @Override
        public boolean isLava(BlockPos pos) {
            return getCachedState(pos).getFluidState().is(FluidTags.LAVA);
        }

        @Override
        public boolean isUnbreakableOrProtected(BlockPos pos) {
            if (linkedChestPos != null && linkedChestPos.equals(pos)) {
                return true;
            }
            BlockState state = getCachedState(pos);
            if (state.getDestroySpeed(level, pos) < 0) {
                return true;
            }
            if (safetyContext != null) {
                if (!MineSafetyRules.isPositionSafeForMining(safetyContext, pos)) {
                    return true;
                }
                if (!state.isAir() && !MineSafetyRules.isSafeBreakableBlock(level, pos, state)) {
                    return true;
                }
                if (!carrierHasMobileTorch && settlement != null && dimension != null) {
                    BlockPos gatePos = safetyContext.getGatePos();
                    BlockPos auraCheckPos = (gatePos != null && pos.getY() >= gatePos.getY())
                            ? new BlockPos(pos.getX(), gatePos.getY(), pos.getZ())
                            : pos;
                    if (!com.greenmine.hearthling.settlement.BrightAuraService.isInsideBrightAura(
                            settlement, dimension, auraCheckPos, mobileAuras)) {
                        return true;
                    }
                }
            }
            return false;
        }

        @Override
        public float getBreakCost(BlockPos pos) {
            BlockState state = getCachedState(pos);
            if (!state.blocksMotion() && !state.getFluidState().is(FluidTags.LAVA)) {
                return 0.0f;
            }
            float speed = Math.max(0.1f, state.getDestroySpeed(level, pos));
            return 4.5f + Math.min(8.0f, speed * 0.45f);
        }
    }
}

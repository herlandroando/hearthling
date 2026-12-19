package com.greenmine.hearthling.earthling.task;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Pure-logic planner that creates a walkable access route (surface approach + 3x3 spiral/switchback
 * staircase with 3-block headroom, gap bridging, and periodic torches) from the Earthling's
 * current position to an underground or remote Mining Work Area's bounding box.
 */
public final class WorkAreaAccessPlanner {
    public static final int DEFAULT_MAX_VERTICAL_STEPS_PER_BATCH = 24;
    public static final int ROPE_HEADROOM_BLOCKS = 4;

    private static final int[][] SPIRAL_RING_3X3 = {
            {-1, -1}, {0, -1}, {1, -1},
            {1, 0}, {1, 1}, {0, 1},
            {-1, 1}, {-1, 0}
    };

    private WorkAreaAccessPlanner() {}

    /**
     * Plans the next batch of a deterministic straight stair-mining descent behind {@code gatePos}
     * along {@code descentDir} (1-3 wide, 3-block headroom, gap bridging, real stair placement,
     * and periodic torches) down to {@code targetY}. Already-carved steps are skipped automatically.
     */
    public static List<PlanStep> planGateStairBatch(
            MiningPathfinder.WorldView world,
            BlockPos gatePos,
            Direction descentDir,
            int stairWidth,
            int targetY,
            boolean placeTorches,
            int maxVerticalSteps
    ) {
        return planGateDescentBatch(world, gatePos, descentDir, stairWidth, targetY, placeTorches, maxVerticalSteps, true);
    }

    /**
     * Plans the next batch of a diagonal Rope Mine Shaft behind {@code gatePos} along {@code descentDir}:
     * keeps natural solid stone floors intact (only bridging cave/air/liquid gaps with solid blocks,
     * placing zero floor stair blocks) and carves 4-block headroom so the ceiling haul-rope hangs cleanly.
     */
    public static List<PlanStep> planGateRopeBatch(
            MiningPathfinder.WorldView world,
            BlockPos gatePos,
            Direction descentDir,
            int shaftWidth,
            int targetY,
            boolean placeTorches,
            int maxVerticalSteps
    ) {
        return planGateDescentBatch(world, gatePos, descentDir, shaftWidth, targetY, placeTorches, maxVerticalSteps, false);
    }

    private static List<PlanStep> planGateDescentBatch(
            MiningPathfinder.WorldView world,
            BlockPos gatePos,
            Direction descentDir,
            int shaftWidth,
            int targetY,
            boolean placeTorches,
            int maxVerticalSteps,
            boolean placeFloorStairs
    ) {
        if (world == null || gatePos == null) {
            return List.of();
        }
        Direction dir = (descentDir != null && descentDir.getAxis().isHorizontal()) ? descentDir : Direction.NORTH;
        Direction right = dir.getClockWise();
        Direction stairFacing = dir.getOpposite();
        int width = Math.max(1, Math.min(3, shaftWidth));
        int minLat = -(width - 1) / 2;
        int maxLat = minLat + width - 1;
        int headroom = placeFloorStairs ? StairTaskPlanner.HEADROOM_BLOCKS : ROPE_HEADROOM_BLOCKS;

        int startY = gatePos.getY();
        int goalY = Math.min(startY - 1, targetY);
        int totalDrop = Math.max(1, startY - goalY);
        int verticalLimit = Math.max(1, maxVerticalSteps);

        List<PlanStep> rawSteps = new ArrayList<>();
        int carvedSteps = 0;

        for (int s = 1; s <= totalDrop && carvedSteps < verticalLimit; s++) {
            BlockPos stepCenter = gatePos.relative(dir, s).below(s);
            if (!isDescentSliceLoaded(world, stepCenter, right, minLat, maxLat, headroom)) {
                break;
            }
            if (!isDescentSliceUncarved(world, stepCenter, right, minLat, maxLat, headroom, placeFloorStairs)) {
                continue;
            }
            if (hasDescentSliceHazard(world, stepCenter, right, minLat, maxLat, headroom)) {
                break;
            }
            if (placeFloorStairs) {
                for (int lat = minLat; lat <= maxLat; lat++) {
                    BlockPos stepPos = stepCenter.relative(right, lat);
                    if (!world.isSolidSupport(stepPos.below()) && !world.isWater(stepPos.below())) {
                        rawSteps.add(PlanStep.placeSolid(stepPos.below()));
                    }
                }
            }
            for (int hy = headroom; hy >= 1; hy--) {
                for (int lat = minLat; lat <= maxLat; lat++) {
                    BlockPos headPos = stepCenter.relative(right, lat).above(hy);
                    if (!world.isPassable(headPos)) {
                        rawSteps.add(PlanStep.breakBlock(headPos));
                    }
                }
            }
            for (int lat = minLat; lat <= maxLat; lat++) {
                BlockPos stepPos = stepCenter.relative(right, lat);
                if (placeFloorStairs) {
                    rawSteps.add(PlanStep.placeStair(stepPos, stairFacing));
                } else if (!world.isSolidSupport(stepPos)) {
                    if (!world.isPassable(stepPos)) {
                        rawSteps.add(PlanStep.breakBlock(stepPos));
                    }
                    rawSteps.add(PlanStep.placeSolid(stepPos));
                }
            }
            if (placeTorches && s % 6 == 2) {
                rawSteps.add(PlanStep.placeTorch(stepCenter.relative(right, maxLat).above(1)));
            }
            carvedSteps++;
        }

        return deduplicateConsecutive(rawSteps);
    }

    public static boolean isGateStairTopCarved(
            MiningPathfinder.WorldView world,
            BlockPos gatePos,
            Direction descentDir,
            int stairWidth
    ) {
        if (world == null || gatePos == null) return false;
        Direction dir = (descentDir != null && descentDir.getAxis().isHorizontal()) ? descentDir : Direction.NORTH;
        Direction right = dir.getClockWise();
        int width = Math.max(1, Math.min(3, stairWidth));
        int minLat = -(width - 1) / 2;
        int maxLat = minLat + width - 1;

        for (int s = 1; s <= 2; s++) {
            BlockPos stepCenter = gatePos.relative(dir, s).below(s);
            if (!isDescentSliceLoaded(world, stepCenter, right, minLat, maxLat, StairTaskPlanner.HEADROOM_BLOCKS)) {
                return false;
            }
            if (isDescentSliceUncarved(world, stepCenter, right, minLat, maxLat, StairTaskPlanner.HEADROOM_BLOCKS, true)) {
                return false;
            }
        }
        return true;
    }

    public static BlockPos findFirstGateStairBlocker(
            MiningPathfinder.WorldView world,
            BlockPos gatePos,
            Direction descentDir,
            int stairWidth,
            int targetY
    ) {
        return findFirstGateDescentBlocker(world, gatePos, descentDir, stairWidth, targetY, true);
    }

    public static BlockPos findFirstGateRopeBlocker(
            MiningPathfinder.WorldView world,
            BlockPos gatePos,
            Direction descentDir,
            int shaftWidth,
            int targetY
    ) {
        return findFirstGateDescentBlocker(world, gatePos, descentDir, shaftWidth, targetY, false);
    }

    private static BlockPos findFirstGateDescentBlocker(
            MiningPathfinder.WorldView world,
            BlockPos gatePos,
            Direction descentDir,
            int shaftWidth,
            int targetY,
            boolean placeFloorStairs
    ) {
        if (world == null || gatePos == null) return null;
        Direction dir = (descentDir != null && descentDir.getAxis().isHorizontal()) ? descentDir : Direction.NORTH;
        Direction right = dir.getClockWise();
        int width = Math.max(1, Math.min(3, shaftWidth));
        int minLat = -(width - 1) / 2;
        int maxLat = minLat + width - 1;
        int headroom = placeFloorStairs ? StairTaskPlanner.HEADROOM_BLOCKS : ROPE_HEADROOM_BLOCKS;

        int startY = gatePos.getY();
        int goalY = Math.min(startY - 1, targetY);
        int totalDrop = Math.max(1, startY - goalY);

        for (int s = 1; s <= totalDrop; s++) {
            BlockPos stepCenter = gatePos.relative(dir, s).below(s);
            if (!isDescentSliceLoaded(world, stepCenter, right, minLat, maxLat, headroom)) {
                return stepCenter;
            }
            if (!isDescentSliceUncarved(world, stepCenter, right, minLat, maxLat, headroom, placeFloorStairs)) {
                continue;
            }
            if (hasDescentSliceHazard(world, stepCenter, right, minLat, maxLat, headroom)) {
                for (int hy = headroom; hy >= 0; hy--) {
                    for (int lat = minLat; lat <= maxLat; lat++) {
                        BlockPos p = stepCenter.relative(right, lat).above(hy);
                        if (!world.isLoaded(p) || world.isLava(p) || (!world.isPassable(p) && world.isUnbreakableOrProtected(p))) {
                            return p;
                        }
                    }
                }
                return stepCenter.below();
            }
        }
        return null;
    }

    /**
     * Returns the deepest already-carved standing position (feet Y) along the straight stair shaft,
     * or {@code gatePos.relative(descentDir, 1)} if no step below the gate has been carved yet.
     */
    public static BlockPos findLastCarvedGateStairPos(
            MiningPathfinder.WorldView world,
            BlockPos gatePos,
            Direction descentDir,
            int stairWidth,
            int targetY
    ) {
        return findLastCarvedGateDescentPos(world, gatePos, descentDir, stairWidth, targetY, true);
    }

    public static BlockPos findLastCarvedGateRopePos(
            MiningPathfinder.WorldView world,
            BlockPos gatePos,
            Direction descentDir,
            int shaftWidth,
            int targetY
    ) {
        return findLastCarvedGateDescentPos(world, gatePos, descentDir, shaftWidth, targetY, false);
    }

    private static BlockPos findLastCarvedGateDescentPos(
            MiningPathfinder.WorldView world,
            BlockPos gatePos,
            Direction descentDir,
            int shaftWidth,
            int targetY,
            boolean placeFloorStairs
    ) {
        if (world == null || gatePos == null) {
            return gatePos;
        }
        Direction dir = (descentDir != null && descentDir.getAxis().isHorizontal()) ? descentDir : Direction.NORTH;
        Direction right = dir.getClockWise();
        int width = Math.max(1, Math.min(3, shaftWidth));
        int minLat = -(width - 1) / 2;
        int maxLat = minLat + width - 1;
        int headroom = placeFloorStairs ? StairTaskPlanner.HEADROOM_BLOCKS : ROPE_HEADROOM_BLOCKS;

        int startY = gatePos.getY();
        int goalY = Math.min(startY - 1, targetY);
        int totalDrop = Math.max(1, startY - goalY);

        BlockPos lastCarved = gatePos.relative(dir, 1);
        for (int s = 1; s <= totalDrop; s++) {
            BlockPos stepCenter = gatePos.relative(dir, s).below(s);
            if (!isDescentSliceLoaded(world, stepCenter, right, minLat, maxLat, headroom)) {
                break;
            }
            if (isDescentSliceUncarved(world, stepCenter, right, minLat, maxLat, headroom, placeFloorStairs)) {
                break;
            }
            lastCarved = stepCenter.above(1);
        }
        return lastCarved;
    }

    /**
     * Finds the carved shaft standing position ({@code stepCenter.above(1)}) along the straight descent
     * whose Y coordinate is closest to {@code desiredY}, or {@code null} if no step is carved yet.
     */
    public static BlockPos findCarvedShaftStandingPosForY(
            MiningPathfinder.WorldView world,
            BlockPos gatePos,
            Direction descentDir,
            int shaftWidth,
            int targetY,
            int desiredY,
            boolean ropeShaft
    ) {
        if (world == null || gatePos == null) {
            return null;
        }
        Direction dir = (descentDir != null && descentDir.getAxis().isHorizontal()) ? descentDir : Direction.NORTH;
        Direction right = dir.getClockWise();
        int width = Math.max(1, Math.min(3, shaftWidth));
        int minLat = -(width - 1) / 2;
        int maxLat = minLat + width - 1;
        boolean placeFloorStairs = !ropeShaft;
        int headroom = placeFloorStairs ? StairTaskPlanner.HEADROOM_BLOCKS : ROPE_HEADROOM_BLOCKS;

        int startY = gatePos.getY();
        int goalY = Math.min(startY - 1, targetY);
        int totalDrop = Math.max(1, startY - goalY);

        BlockPos bestPos = null;
        int bestDiff = Integer.MAX_VALUE;
        for (int s = 1; s <= totalDrop; s++) {
            BlockPos stepCenter = gatePos.relative(dir, s).below(s);
            if (!isDescentSliceLoaded(world, stepCenter, right, minLat, maxLat, headroom)) {
                break;
            }
            if (isDescentSliceUncarved(world, stepCenter, right, minLat, maxLat, headroom, placeFloorStairs)) {
                break;
            }
            BlockPos standing = stepCenter.above(1);
            int diff = Math.abs(standing.getY() - desiredY);
            if (diff < bestDiff) {
                bestDiff = diff;
                bestPos = standing.immutable();
            }
        }
        return bestPos;
    }

    public static BlockPos getGateSurfaceEntryPos(MiningPathfinder.WorldView world, BlockPos gatePos, Direction descentDir) {
        if (gatePos == null) return null;
        Direction dir = (descentDir != null && descentDir.getAxis().isHorizontal()) ? descentDir : Direction.NORTH;
        BlockPos entry = gatePos.relative(dir, 1);
        if (world == null || (world.isLoaded(entry) && !world.isLava(entry))) {
            return entry;
        }
        return gatePos;
    }

    private static boolean isDescentSliceLoaded(
            MiningPathfinder.WorldView world,
            BlockPos stepCenter,
            Direction right,
            int minLat,
            int maxLat,
            int headroom
    ) {
        for (int lat = minLat; lat <= maxLat; lat++) {
            BlockPos p = stepCenter.relative(right, lat);
            if (!world.isLoaded(p) || !world.isLoaded(p.below()) || !world.isLoaded(p.above(headroom))) {
                return false;
            }
        }
        return true;
    }

    private static boolean hasDescentSliceHazard(
            MiningPathfinder.WorldView world,
            BlockPos stepCenter,
            Direction right,
            int minLat,
            int maxLat,
            int headroom
    ) {
        for (int lat = minLat; lat <= maxLat; lat++) {
            BlockPos stepPos = stepCenter.relative(right, lat);
            if (world.isLava(stepPos.below()) || (world.isUnbreakableOrProtected(stepPos.below()) && !world.isSolidSupport(stepPos.below()))) {
                return true;
            }
            if (world.isLava(stepPos) || (!world.isPassable(stepPos) && world.isUnbreakableOrProtected(stepPos))) {
                return true;
            }
            for (int hy = headroom; hy >= 1; hy--) {
                BlockPos headPos = stepPos.above(hy);
                if (!world.isLoaded(headPos) || world.isLava(headPos)) {
                    return true;
                }
                if (!world.isPassable(headPos) && world.isUnbreakableOrProtected(headPos)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean isDescentSliceUncarved(
            MiningPathfinder.WorldView world,
            BlockPos stepCenter,
            Direction right,
            int minLat,
            int maxLat,
            int headroom,
            boolean placeFloorStairs
    ) {
        for (int lat = minLat; lat <= maxLat; lat++) {
            BlockPos stepPos = stepCenter.relative(right, lat);
            if (placeFloorStairs) {
                if (!world.isSolidSupport(stepPos.below()) && !world.isWater(stepPos.below())) {
                    return true;
                }
                if (!world.isSolidSupport(stepPos) && !world.isWater(stepPos)) {
                    return true;
                }
            } else {
                if (!world.isSolidSupport(stepPos)) {
                    return true;
                }
            }
            if (!placeFloorStairs && headroom >= ROPE_HEADROOM_BLOCKS) {
                // Reuse already-carved 3-high Stair slices in Rope mode without re-carving from the top
                boolean stairHeightPassable = true;
                for (int hy = StairTaskPlanner.HEADROOM_BLOCKS; hy >= 1; hy--) {
                    if (!world.isPassable(stepPos.above(hy))) {
                        stairHeightPassable = false;
                        break;
                    }
                }
                if (stairHeightPassable) {
                    continue;
                }
            }
            for (int hy = headroom; hy >= 1; hy--) {
                if (!world.isPassable(stepPos.above(hy))) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Legacy 3x3 spiral planner kept for backward compatibility.
     */
    public static List<PlanStep> planGateSpiralBatch(
            MiningPathfinder.WorldView world,
            BlockPos gatePos,
            int targetY,
            boolean placeTorches,
            int maxVerticalSteps
    ) {
        if (world == null || gatePos == null) {
            return List.of();
        }
        int cx = gatePos.getX();
        int cz = gatePos.getZ();
        int startY = gatePos.getY();
        int goalY = Math.min(startY - 1, targetY);
        int verticalLimit = Math.max(1, maxVerticalSteps);

        // Pick a deterministic starting ring index (0..7) whose surface entry tile isn't blocked/protected
        int baseRingIdx = selectGateBaseRingIndex(world, cx, startY, cz);

        List<PlanStep> rawSteps = new ArrayList<>();
        BlockPos prevPos = new BlockPos(
                cx + SPIRAL_RING_3X3[baseRingIdx][0],
                startY,
                cz + SPIRAL_RING_3X3[baseRingIdx][1]
        );
        int carvedSteps = 0;
        int totalDepth = startY - goalY;

        for (int step = 0; step <= totalDepth && carvedSteps < verticalLimit; step++) {
            int y = startY - step;
            int dy = (step == 0) ? 0 : -1;
            int ringIdx = (baseRingIdx + step) % SPIRAL_RING_3X3.length;
            BlockPos nextPos = new BlockPos(
                    cx + SPIRAL_RING_3X3[ringIdx][0],
                    y,
                    cz + SPIRAL_RING_3X3[ringIdx][1]
            );
            if (!world.isLoaded(nextPos) || !world.isLoaded(nextPos.below()) || !world.isLoaded(nextPos.above(2))) {
                break;
            }
            if (hasStepHazard(world, prevPos, nextPos, dy)) {
                // If protected (e.g. outside Bright Aura or near bedrock/lava), stop spiral here cleanly
                break;
            }

            boolean needsWork = isSpiralStepUncarved(world, prevPos, nextPos, dy);
            if (needsWork) {
                emitWalkStep(world, prevPos, nextPos, dy, rawSteps);
                if (placeTorches && step > 0 && step % 8 == 3) {
                    rawSteps.add(PlanStep.placeTorch(nextPos));
                }
                carvedSteps++;
            }
            prevPos = nextPos;
        }

        return deduplicateConsecutive(rawSteps);
    }

    /**
     * Returns true when the top 2 descent steps around {@code gatePos} are already carved.
     */
    public static boolean isGateSpiralTopCarved(MiningPathfinder.WorldView world, BlockPos gatePos) {
        if (world == null || gatePos == null) return false;
        int cx = gatePos.getX();
        int cz = gatePos.getZ();
        int startY = gatePos.getY();
        int baseRingIdx = selectGateBaseRingIndex(world, cx, startY, cz);
        BlockPos prevPos = new BlockPos(
                cx + SPIRAL_RING_3X3[baseRingIdx][0],
                startY,
                cz + SPIRAL_RING_3X3[baseRingIdx][1]
        );
        for (int step = 0; step <= 2; step++) {
            int y = startY - step;
            int dy = (step == 0) ? 0 : -1;
            int ringIdx = (baseRingIdx + step) % SPIRAL_RING_3X3.length;
            BlockPos nextPos = new BlockPos(
                    cx + SPIRAL_RING_3X3[ringIdx][0],
                    y,
                    cz + SPIRAL_RING_3X3[ringIdx][1]
            );
            if (!world.isLoaded(nextPos) || !world.isLoaded(nextPos.below()) || !world.isLoaded(nextPos.above(2))) {
                return false;
            }
            if (isSpiralStepUncarved(world, prevPos, nextPos, dy)) {
                return false;
            }
            prevPos = nextPos;
        }
        return true;
    }

    /**
     * Returns the first blocking {@link BlockPos} encountered along the 3x3 gate spiral, or {@code null}
     * if no hazard/protection blocks the spiral down to {@code targetY}.
     */
    public static BlockPos findFirstGateSpiralBlocker(MiningPathfinder.WorldView world, BlockPos gatePos, int targetY) {
        if (world == null || gatePos == null) return null;
        int cx = gatePos.getX();
        int cz = gatePos.getZ();
        int startY = gatePos.getY();
        int goalY = Math.min(startY - 1, targetY);
        int baseRingIdx = selectGateBaseRingIndex(world, cx, startY, cz);
        BlockPos prevPos = new BlockPos(
                cx + SPIRAL_RING_3X3[baseRingIdx][0],
                startY,
                cz + SPIRAL_RING_3X3[baseRingIdx][1]
        );
        int totalDepth = startY - goalY;
        for (int step = 0; step <= totalDepth; step++) {
            int y = startY - step;
            int dy = (step == 0) ? 0 : -1;
            int ringIdx = (baseRingIdx + step) % SPIRAL_RING_3X3.length;
            BlockPos nextPos = new BlockPos(
                    cx + SPIRAL_RING_3X3[ringIdx][0],
                    y,
                    cz + SPIRAL_RING_3X3[ringIdx][1]
            );
            if (!world.isLoaded(nextPos) || !world.isLoaded(nextPos.below()) || !world.isLoaded(nextPos.above(2))) {
                return nextPos;
            }
            if (hasStepHazard(world, prevPos, nextPos, dy)) {
                for (int off = 2; off >= 0; off--) {
                    BlockPos p = nextPos.above(off);
                    if (!world.isLoaded(p) || world.isLava(p) || (!world.isPassable(p) && world.isUnbreakableOrProtected(p))) {
                        return p;
                    }
                }
                return nextPos.below();
            }
            prevPos = nextPos;
        }
        return null;
    }

    private static int selectGateBaseRingIndex(MiningPathfinder.WorldView world, int cx, int startY, int cz) {
        for (int candidateIdx = 0; candidateIdx < SPIRAL_RING_3X3.length; candidateIdx++) {
            BlockPos topEntry = new BlockPos(
                    cx + SPIRAL_RING_3X3[candidateIdx][0],
                    startY,
                    cz + SPIRAL_RING_3X3[candidateIdx][1]
            );
            if (world.isLoaded(topEntry) && !hasStepHazard(world, topEntry, topEntry, 0)) {
                return candidateIdx;
            }
        }
        return 0;
    }

    private static boolean isSpiralStepUncarved(MiningPathfinder.WorldView world, BlockPos from, BlockPos to, int dy) {
        if (!world.isSolidSupport(to.below()) && !world.isWater(to.below())) {
            return true;
        }
        for (int y = 2; y >= 0; y--) {
            if (!world.isPassable(to.above(y))) {
                return true;
            }
        }
        return false;
    }

    public static BlockPos getGateSurfaceEntryPos(MiningPathfinder.WorldView world, BlockPos gatePos) {
        if (gatePos == null) return null;
        int cx = gatePos.getX();
        int cz = gatePos.getZ();
        int y = gatePos.getY();
        for (int candidateIdx = 0; candidateIdx < SPIRAL_RING_3X3.length; candidateIdx++) {
            BlockPos topEntry = new BlockPos(
                    cx + SPIRAL_RING_3X3[candidateIdx][0],
                    y,
                    cz + SPIRAL_RING_3X3[candidateIdx][1]
            );
            if (world == null || (world.isLoaded(topEntry) && !world.isUnbreakableOrProtected(topEntry) && !world.isLava(topEntry))) {
                return topEntry;
            }
        }
        return new BlockPos(cx + SPIRAL_RING_3X3[0][0], y, cz + SPIRAL_RING_3X3[0][1]);
    }

    public static List<PlanStep> planAccessWayToBounds(
            MiningPathfinder.WorldView world,
            BlockPos startFeet,
            BlockPos minPos,
            BlockPos maxPos,
            int targetY,
            boolean placeTorches
    ) {
        return planAccessWayToBounds(
                world, startFeet, minPos, maxPos, targetY, placeTorches, DEFAULT_MAX_VERTICAL_STEPS_PER_BATCH);
    }

    public static List<PlanStep> planAccessWayToBounds(
            MiningPathfinder.WorldView world,
            BlockPos startFeet,
            BlockPos minPos,
            BlockPos maxPos,
            int targetY,
            boolean placeTorches,
            int maxVerticalSteps
    ) {
        if (world == null || startFeet == null || minPos == null || maxPos == null) {
            return List.of();
        }
        int minX = Math.min(minPos.getX(), maxPos.getX());
        int maxX = Math.max(minPos.getX(), maxPos.getX());
        int minY = Math.min(minPos.getY(), maxPos.getY());
        int maxY = Math.max(minPos.getY(), maxPos.getY());
        int minZ = Math.min(minPos.getZ(), maxPos.getZ());
        int maxZ = Math.max(minPos.getZ(), maxPos.getZ());
        int goalY = Math.max(minY, Math.min(maxY, targetY));

        // 1. Check if an open cave or previously dug staircase already reaches the Work Area at goalY
        List<BlockPos> entryCandidates = collectEntryCheckCandidates(world, startFeet, minX, maxX, goalY, minZ, maxZ);
        for (BlockPos entryGoal : entryCandidates) {
            if (startFeet.distManhattan(entryGoal) <= 32) {
                MiningPathfinder.PathResult direct = MiningPathfinder.findPathSteps(
                        world, startFeet, entryGoal, false, 900);
                if (direct.found()) {
                    return direct.steps();
                }
            }
        }

        // 2. Pick a clean 3x3 spiral center inside [minX..maxX, minZ..maxZ] (or anchored at center if narrower)
        BlockPos spiralCenter = chooseBestSpiralCenter(world, startFeet, minX, maxX, minZ, maxZ, startFeet.getY(), goalY);
        int cx = spiralCenter.getX();
        int cz = spiralCenter.getZ();

        int startRingIdx = findRingIndex(startFeet.getX() - cx, startFeet.getZ() - cz);
        List<PlanStep> rawSteps = new ArrayList<>();
        BlockPos cursorPos = startFeet.immutable();
        int stepCounter = 0;

        // 3. Horizontal approach if Earthling is not yet standing on the 3x3 spiral ring
        if (startRingIdx < 0) {
            int entryIdx = findClosestRingIndex(startFeet, cx, cz);
            BlockPos ringEntryAtStartY = new BlockPos(
                    cx + SPIRAL_RING_3X3[entryIdx][0],
                    startFeet.getY(),
                    cz + SPIRAL_RING_3X3[entryIdx][1]
            );
            BlockPos surfaceEntry = findSurfaceStandableAt(world, ringEntryAtStartY.getX(), startFeet.getY(), ringEntryAtStartY.getZ());
            if (surfaceEntry != null && startFeet.distManhattan(surfaceEntry) <= 36) {
                MiningPathfinder.PathResult approach = MiningPathfinder.findPathSteps(
                        world, startFeet, surfaceEntry, true, 1200);
                if (approach.found()) {
                    rawSteps.addAll(approach.steps());
                    cursorPos = surfaceEntry.immutable();
                    startRingIdx = findRingIndex(cursorPos.getX() - cx, cursorPos.getZ() - cz);
                    if (startRingIdx < 0 && cursorPos.distManhattan(surfaceEntry) <= 3) {
                        startRingIdx = entryIdx;
                    }
                }
            }
            if (startRingIdx < 0) {
                BlockPos greedyTarget = surfaceEntry != null ? surfaceEntry : ringEntryAtStartY;
                cursorPos = appendGreedyApproach(world, startFeet, greedyTarget, rawSteps, placeTorches, 96);
                startRingIdx = findRingIndex(cursorPos.getX() - cx, cursorPos.getZ() - cz);
                if (startRingIdx < 0) {
                    startRingIdx = entryIdx;
                }
            }
        }

        // 4. Carve the 3x3 spiral staircase vertically from cursorPos.getY() toward goalY
        int verticalLimit = Math.max(1, maxVerticalSteps);
        int curY = cursorPos.getY();
        int ringIdx = startRingIdx;
        int verticalDone = 0;
        int maxIterations = verticalLimit * 2 + 16;
        int iter = 0;

        while (curY != goalY && verticalDone < verticalLimit && iter++ < maxIterations) {
            int dy = curY > goalY ? -1 : 1;
            int nextRingIdx = (ringIdx + 1) % SPIRAL_RING_3X3.length;
            int nx = cx + SPIRAL_RING_3X3[nextRingIdx][0];
            int nz = cz + SPIRAL_RING_3X3[nextRingIdx][1];
            int ny = curY + dy;

            BlockPos nextPos = new BlockPos(nx, ny, nz);
            if (!world.isLoaded(nextPos) || !world.isLoaded(nextPos.below()) || !world.isLoaded(nextPos.above(2))) {
                break;
            }
            if (hasStepHazard(world, cursorPos, nextPos, dy)) {
                // Try holding elevation on one flat landing step to skip past a single-block hazard
                BlockPos flatPos = new BlockPos(nx, curY, nz);
                if (!hasStepHazard(world, cursorPos, flatPos, 0)) {
                    emitWalkStep(world, cursorPos, flatPos, 0, rawSteps);
                    cursorPos = flatPos;
                    ringIdx = nextRingIdx;
                    continue;
                }
                break;
            }

            emitWalkStep(world, cursorPos, nextPos, dy, rawSteps);
            stepCounter++;
            if (placeTorches && stepCounter % 8 == 3) {
                rawSteps.add(PlanStep.placeTorch(nextPos));
            }
            cursorPos = nextPos;
            curY = ny;
            ringIdx = nextRingIdx;
            verticalDone++;
        }

        return deduplicateConsecutive(rawSteps);
    }

    private static List<BlockPos> collectEntryCheckCandidates(
            MiningPathfinder.WorldView world,
            BlockPos from,
            int minX,
            int maxX,
            int y,
            int minZ,
            int maxZ
    ) {
        List<BlockPos> standable = new ArrayList<>();
        int stepX = Math.max(1, (maxX - minX + 1) / 8);
        int stepZ = Math.max(1, (maxZ - minZ + 1) / 8);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = minX; x <= maxX; x += stepX) {
            for (int z = minZ; z <= maxZ; z += stepZ) {
                p.set(x, y, z);
                if (world.isLoaded(p) && world.isLoaded(p.above()) && world.isLoaded(p.below())
                        && world.isPassable(p) && world.isPassable(p.above())
                        && !world.isLava(p) && world.isSolidSupport(p.below())) {
                    standable.add(p.immutable());
                }
            }
        }
        if (!standable.isEmpty()) {
            standable.sort((a, b) -> Double.compare(a.distSqr(from), b.distSqr(from)));
            return standable.size() > 3 ? standable.subList(0, 3) : standable;
        }
        return List.of();
    }

    private static BlockPos chooseBestSpiralCenter(
            MiningPathfinder.WorldView world,
            BlockPos startFeet,
            int minX,
            int maxX,
            int minZ,
            int maxZ,
            int startY,
            int goalY
    ) {
        int spanX = maxX - minX + 1;
        int spanZ = maxZ - minZ + 1;
        if (spanX < 3 || spanZ < 3) {
            return new BlockPos((minX + maxX) / 2, startY, (minZ + maxZ) / 2);
        }

        int cMinX = minX + 1;
        int cMaxX = maxX - 1;
        int cMinZ = minZ + 1;
        int cMaxZ = maxZ - 1;

        int preferredX = Math.max(cMinX, Math.min(cMaxX, startFeet.getX()));
        int preferredZ = Math.max(cMinZ, Math.min(cMaxZ, startFeet.getZ()));

        // Sample candidate centers nearest to startFeet first, preferring columns free of lava/bedrock
        List<BlockPos> candidates = new ArrayList<>();
        candidates.add(new BlockPos(preferredX, startY, preferredZ));
        int stepX = Math.max(1, (cMaxX - cMinX) / 3);
        int stepZ = Math.max(1, (cMaxZ - cMinZ) / 3);
        for (int x = cMinX; x <= cMaxX; x += stepX) {
            for (int z = cMinZ; z <= cMaxZ; z += stepZ) {
                if (x != preferredX || z != preferredZ) {
                    candidates.add(new BlockPos(x, startY, z));
                }
            }
        }

        int lowY = Math.min(startY, goalY);
        int highY = Math.max(startY, goalY);
        BlockPos best = candidates.get(0);
        int bestHazards = Integer.MAX_VALUE;
        for (BlockPos c : candidates) {
            int hazards = countRingColumnHazards(world, c.getX(), c.getZ(), lowY, highY);
            if (hazards == 0) {
                return c;
            }
            if (hazards < bestHazards) {
                bestHazards = hazards;
                best = c;
            }
        }
        return best;
    }

    private static int countRingColumnHazards(
            MiningPathfinder.WorldView world,
            int cx,
            int cz,
            int lowY,
            int highY
    ) {
        int hazards = 0;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int[] off : SPIRAL_RING_3X3) {
            int rx = cx + off[0];
            int rz = cz + off[1];
            for (int y = lowY - 1; y <= highY + 3; y += 2) {
                p.set(rx, y, rz);
                if (!world.isLoaded(p)) continue;
                if (world.isLava(p) || world.isUnbreakableOrProtected(p)) {
                    hazards++;
                }
            }
        }
        return hazards;
    }

    private static int findRingIndex(int dx, int dz) {
        for (int i = 0; i < SPIRAL_RING_3X3.length; i++) {
            if (SPIRAL_RING_3X3[i][0] == dx && SPIRAL_RING_3X3[i][1] == dz) {
                return i;
            }
        }
        return -1;
    }

    private static int findClosestRingIndex(BlockPos pos, int cx, int cz) {
        int bestIdx = 0;
        double bestDist = Double.MAX_VALUE;
        for (int i = 0; i < SPIRAL_RING_3X3.length; i++) {
            int rx = cx + SPIRAL_RING_3X3[i][0];
            int rz = cz + SPIRAL_RING_3X3[i][1];
            double d = pos.distSqr(new BlockPos(rx, pos.getY(), rz));
            if (d < bestDist) {
                bestDist = d;
                bestIdx = i;
            }
        }
        return bestIdx;
    }

    private static BlockPos findSurfaceStandableAt(MiningPathfinder.WorldView world, int x, int hintY, int z) {
        BlockPos.MutableBlockPos feet = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos head = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos below = new BlockPos.MutableBlockPos();
        for (int offset = 0; offset <= 12; offset++) {
            for (int sign = 0; sign < (offset == 0 ? 1 : 2); sign++) {
                int y = hintY + (sign == 0 ? offset : -offset);
                feet.set(x, y, z);
                head.set(x, y + 1, z);
                below.set(x, y - 1, z);
                if (world.isLoaded(feet) && world.isLoaded(head) && world.isLoaded(below)
                        && world.isPassable(feet) && world.isPassable(head)
                        && !world.isLava(feet) && !world.isLava(head) && !world.isLava(below)
                        && world.isSolidSupport(below)) {
                    return feet.immutable();
                }
            }
        }
        return null;
    }

    /**
     * Plans a bounded hazard-checked 1x2 tunnel segment toward {@code targetPos} as a fallback
     * when returning toward a Mine Shaft Gate if 3D A* cannot complete the full hop.
     */
    public static List<PlanStep> planReturnTunnelSegment(
            MiningPathfinder.WorldView world,
            BlockPos startFeet,
            BlockPos targetPos,
            int maxSteps
    ) {
        if (world == null || startFeet == null || targetPos == null || maxSteps <= 0) {
            return List.of();
        }
        List<PlanStep> raw = new ArrayList<>();
        appendGreedyApproach(world, startFeet, targetPos, raw, false, maxSteps);
        return deduplicateConsecutive(raw);
    }

    private static BlockPos appendGreedyApproach(
            MiningPathfinder.WorldView world,
            BlockPos start,
            BlockPos target,
            List<PlanStep> out,
            boolean placeTorches,
            int maxStepsCap
    ) {
        BlockPos cur = start.immutable();
        int maxSteps = Math.min(Math.max(1, maxStepsCap), start.distManhattan(target) + 16);
        for (int i = 0; i < maxSteps && (cur.getX() != target.getX() || cur.getZ() != target.getZ()); i++) {
            int dx = Integer.compare(target.getX(), cur.getX());
            int dz = Integer.compare(target.getZ(), cur.getZ());
            int stepX;
            int stepZ;
            if (Math.abs(target.getX() - cur.getX()) >= Math.abs(target.getZ() - cur.getZ())) {
                stepX = dx;
                stepZ = 0;
            } else {
                stepX = 0;
                stepZ = dz;
            }
            int dy = Integer.compare(target.getY(), cur.getY());
            BlockPos next = cur.offset(stepX, dy, stepZ);
            if (!world.isLoaded(next) || hasStepHazard(world, cur, next, dy)) {
                // Try flat step before giving up
                next = cur.offset(stepX, 0, stepZ);
                if (!world.isLoaded(next) || hasStepHazard(world, cur, next, 0)) {
                    break;
                }
                dy = 0;
            }
            emitWalkStep(world, cur, next, dy, out);
            if (placeTorches && i % 8 == 3) {
                out.add(PlanStep.placeTorch(next));
            }
            cur = next;
        }
        return cur;
    }

    private static boolean hasStepHazard(MiningPathfinder.WorldView world, BlockPos from, BlockPos to, int dy) {
        if (world.isLava(to.below()) || world.isUnbreakableOrProtected(to.below()) && !world.isSolidSupport(to.below())) {
            return true;
        }
        if (dy == 1 && (!world.isLoaded(from.above(2)) || world.isLava(from.above(2))
                || (!world.isPassable(from.above(2)) && world.isUnbreakableOrProtected(from.above(2))))) {
            return true;
        }
        for (int y = 2; y >= 0; y--) {
            BlockPos p = to.above(y);
            if (!world.isLoaded(p) || world.isLava(p)) {
                return true;
            }
            if (!world.isPassable(p) && world.isUnbreakableOrProtected(p)) {
                return true;
            }
        }
        return false;
    }

    private static void emitWalkStep(
            MiningPathfinder.WorldView world,
            BlockPos from,
            BlockPos to,
            int dy,
            List<PlanStep> out
    ) {
        BlockPos floor = to.below();
        if (!world.isSolidSupport(floor) && !world.isWater(floor)) {
            out.add(PlanStep.placeSolid(floor));
        }
        if (dy == 1) {
            BlockPos curHead = from.above(2);
            if (!world.isPassable(curHead)) {
                out.add(PlanStep.breakBlock(curHead));
            }
        }
        for (int y = 2; y >= 0; y--) {
            BlockPos p = to.above(y);
            if (!world.isPassable(p)) {
                out.add(PlanStep.breakBlock(p));
            }
        }
    }

    private static List<PlanStep> deduplicateConsecutive(List<PlanStep> steps) {
        if (steps.isEmpty()) return List.of();
        Set<PlanStep> seen = new LinkedHashSet<>(steps);
        return new ArrayList<>(seen);
    }
}

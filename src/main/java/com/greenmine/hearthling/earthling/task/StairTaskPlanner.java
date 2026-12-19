package com.greenmine.hearthling.earthling.task;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure-logic planner for "Make a Stair" tasks:
 * builds Up or Down staircases (1-3 wide) with 3-block headroom, gap bridging, and real stair placement.
 */
public final class StairTaskPlanner {
    public static final int HEADROOM_BLOCKS = 3;

    private static final int[][] SPIRAL_RING_3X3 = {
            {-1, -1}, {0, -1}, {1, -1},
            {1, 0}, {1, 1}, {0, 1},
            {-1, 1}, {-1, 0}
    };

    private static final Direction[] SPIRAL_STEP_DIR = {
            Direction.EAST, Direction.EAST,
            Direction.SOUTH, Direction.SOUTH,
            Direction.WEST, Direction.WEST,
            Direction.NORTH, Direction.NORTH
    };

    private StairTaskPlanner() {}

    public static int computeStepCount(BlockPos origin, TaskSettings settings) {
        if (settings == null) return 1;
        if (settings.isUseTargetY() && origin != null) {
            int diff = settings.getStairDirection() == TaskSettings.StairDirection.UP
                    ? settings.getStairTargetY() - origin.getY()
                    : origin.getY() - settings.getStairTargetY();
            return Math.max(1, Math.min(128, diff + 1));
        }
        return Math.max(1, Math.min(128, settings.getStairSteps()));
    }

    public static List<PlanStep> plan(BlockPos origin, Direction forward, TaskSettings settings) {
        if (origin == null || settings == null) return List.of();
        Direction dir = (forward != null && forward.getAxis().isHorizontal()) ? forward : Direction.NORTH;
        Direction right = dir.getClockWise();
        boolean goingUp = settings.getStairDirection() == TaskSettings.StairDirection.UP;
        int width = Math.max(1, Math.min(3, settings.getStairWidth()));
        int stepCount = computeStepCount(origin, settings);
        boolean placeTorches = settings.isPlaceTorches();

        int minLat = -(width - 1) / 2;
        int maxLat = minLat + width - 1;
        Direction stairFacing = goingUp ? dir : dir.getOpposite();

        List<PlanStep> steps = new ArrayList<>(stepCount * width * (HEADROOM_BLOCKS + 3));
        for (int s = 0; s < stepCount; s++) {
            int dy = goingUp ? s : -s;
            BlockPos stepCenter = origin.relative(dir, s).above(dy);

            // 1. Solid support under the stair step so caves/lava don't break the staircase
            for (int lat = minLat; lat <= maxLat; lat++) {
                steps.add(PlanStep.placeSolid(stepCenter.relative(right, lat).below()));
            }

            // 2. Carve headroom top-down (y = HEADROOM_BLOCKS down to 1)
            for (int y = HEADROOM_BLOCKS; y >= 1; y--) {
                for (int lat = minLat; lat <= maxLat; lat++) {
                    steps.add(PlanStep.breakBlock(stepCenter.relative(right, lat).above(y)));
                }
            }

            // 3. Clear step block if occupied and place stair facing climb direction
            for (int lat = minLat; lat <= maxLat; lat++) {
                BlockPos stepPos = stepCenter.relative(right, lat);
                steps.add(PlanStep.placeStair(stepPos, stairFacing));
            }

            // 4. Periodic torch on side headroom
            if (placeTorches && s % 6 == 2) {
                steps.add(PlanStep.placeTorch(stepCenter.relative(right, maxLat).above(1)));
            }
        }
        return steps;
    }

    /**
     * Plans a descending staircase strictly inside [minPos..maxPos] spanning from maxY down to minY.
     * Uses a straight staircase when horizontal span permits, otherwise a 3x3 spiral or switchback.
     */
    public static List<PlanStep> planInBounds(BlockPos minPos, BlockPos maxPos, TaskSettings settings) {
        if (minPos == null || maxPos == null) return List.of();
        int minX = Math.min(minPos.getX(), maxPos.getX());
        int maxX = Math.max(minPos.getX(), maxPos.getX());
        int minY = Math.min(minPos.getY(), maxPos.getY());
        int maxY = Math.max(minPos.getY(), maxPos.getY());
        int minZ = Math.min(minPos.getZ(), maxPos.getZ());
        int maxZ = Math.max(minPos.getZ(), maxPos.getZ());

        int spanX = maxX - minX + 1;
        int spanZ = maxZ - minZ + 1;
        int verticalSteps = (maxY - minY) + 1;
        boolean placeTorches = settings == null || settings.isPlaceTorches();
        int requestedWidth = settings != null ? Math.max(1, Math.min(3, settings.getStairWidth())) : 1;

        Direction longDir = spanX >= spanZ ? Direction.EAST : Direction.SOUTH;
        int longSpan = Math.max(spanX, spanZ);
        int shortSpan = Math.min(spanX, spanZ);

        if (longSpan >= verticalSteps) {
            int width = Math.min(requestedWidth, shortSpan);
            Direction right = longDir.getClockWise();
            int minLat = -(width - 1) / 2;
            int latStart = (longDir == Direction.EAST ? minZ : minX) + (shortSpan - width) / 2 - minLat;
            BlockPos start = (longDir == Direction.EAST)
                    ? new BlockPos(minX, maxY, latStart)
                    : new BlockPos(latStart, maxY, minZ);
            Direction stairFacing = longDir.getOpposite();
            int maxLat = minLat + width - 1;

            List<PlanStep> steps = new ArrayList<>(verticalSteps * width * (HEADROOM_BLOCKS + 2));
            for (int s = 0; s < verticalSteps; s++) {
                BlockPos stepCenter = start.relative(longDir, s).below(s);
                for (int lat = minLat; lat <= maxLat; lat++) {
                    steps.add(PlanStep.placeSolid(stepCenter.relative(right, lat).below()));
                }
                for (int y = HEADROOM_BLOCKS; y >= 1; y--) {
                    for (int lat = minLat; lat <= maxLat; lat++) {
                        steps.add(PlanStep.breakBlock(stepCenter.relative(right, lat).above(y)));
                    }
                }
                for (int lat = minLat; lat <= maxLat; lat++) {
                    steps.add(PlanStep.placeStair(stepCenter.relative(right, lat), stairFacing));
                }
                if (placeTorches && s % 6 == 2) {
                    steps.add(PlanStep.placeTorch(stepCenter.relative(right, maxLat).above(1)));
                }
            }
            return steps;
        }

        if (spanX >= 3 && spanZ >= 3) {
            int cx = (minX + maxX) / 2;
            int cz = (minZ + maxZ) / 2;
            List<PlanStep> steps = new ArrayList<>(verticalSteps * (HEADROOM_BLOCKS + 2));
            for (int s = 0; s < verticalSteps; s++) {
                int ringIdx = s % SPIRAL_RING_3X3.length;
                int x = cx + SPIRAL_RING_3X3[ringIdx][0];
                int z = cz + SPIRAL_RING_3X3[ringIdx][1];
                int y = maxY - s;
                BlockPos stepPos = new BlockPos(x, y, z);
                Direction travelDir = SPIRAL_STEP_DIR[ringIdx];
                Direction stairFacing = travelDir.getOpposite();

                steps.add(PlanStep.placeSolid(stepPos.below()));
                for (int hy = HEADROOM_BLOCKS; hy >= 1; hy--) {
                    steps.add(PlanStep.breakBlock(stepPos.above(hy)));
                }
                steps.add(PlanStep.placeStair(stepPos, stairFacing));
                if (placeTorches && s % 8 == 3) {
                    steps.add(PlanStep.placeTorch(stepPos.above(1)));
                }
            }
            return steps;
        }

        // Narrow switchback along the longer horizontal axis
        List<PlanStep> steps = new ArrayList<>(verticalSteps * (HEADROOM_BLOCKS + 2));
        int curLong = 0;
        int dirSign = 1;
        for (int s = 0; s < verticalSteps; s++) {
            int x = (longDir == Direction.EAST) ? (minX + curLong) : minX;
            int z = (longDir == Direction.SOUTH) ? (minZ + curLong) : minZ;
            int y = maxY - s;
            BlockPos stepPos = new BlockPos(x, y, z);
            Direction travel = (longDir == Direction.EAST)
                    ? (dirSign > 0 ? Direction.EAST : Direction.WEST)
                    : (dirSign > 0 ? Direction.SOUTH : Direction.NORTH);

            steps.add(PlanStep.placeSolid(stepPos.below()));
            for (int hy = HEADROOM_BLOCKS; hy >= 1; hy--) {
                steps.add(PlanStep.breakBlock(stepPos.above(hy)));
            }
            steps.add(PlanStep.placeStair(stepPos, travel.getOpposite()));
            if (placeTorches && s % 6 == 2) {
                steps.add(PlanStep.placeTorch(stepPos.above(1)));
            }
            if (longSpan > 1) {
                int nextLong = curLong + dirSign;
                if (nextLong >= longSpan || nextLong < 0) {
                    dirSign = -dirSign;
                    nextLong = curLong + dirSign;
                }
                curLong = Math.max(0, Math.min(longSpan - 1, nextLong));
            }
        }
        return steps;
    }
}

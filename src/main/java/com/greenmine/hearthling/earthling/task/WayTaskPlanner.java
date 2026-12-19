package com.greenmine.hearthling.earthling.task;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Pure-logic planner for "Make a Way" tasks:
 * directional corridors (WxH) and point-to-point paths with automatic floor bridging and optional torches.
 */
public final class WayTaskPlanner {
    private WayTaskPlanner() {}

    public static List<PlanStep> plan(BlockPos origin, Direction forward, TaskSettings settings) {
        if (origin == null || settings == null) return List.of();
        Direction dir = (forward != null && forward.getAxis().isHorizontal()) ? forward : Direction.NORTH;

        if (settings.getWayMode() == TaskSettings.WayMode.POINT_TO_POINT && settings.hasSecondaryPoint()) {
            BlockPos end = new BlockPos(settings.getSecondaryX(), settings.getSecondaryY(), settings.getSecondaryZ());
            return planPointToPoint(origin, end, settings.getWayWidth(), settings.getWayHeight(), settings.isPlaceTorches());
        }
        return planCorridor(origin, dir, settings.getWayWidth(), settings.getWayHeight(), settings.getWayLength(), settings.isPlaceTorches());
    }

    public static List<PlanStep> planCorridor(
            BlockPos origin,
            Direction forward,
            int width,
            int height,
            int length,
            boolean placeTorches
    ) {
        int w = Math.max(1, Math.min(5, width));
        int h = Math.max(2, Math.min(5, height));
        int len = Math.max(1, Math.min(128, length));
        Direction right = forward.getClockWise();
        int minLat = -(w - 1) / 2;
        int maxLat = minLat + w - 1;

        List<PlanStep> steps = new ArrayList<>(len * w * (h + 1));
        for (int d = 0; d < len; d++) {
            BlockPos sliceBase = origin.relative(forward, d);

            // 1. Bridge gaps underneath floor first so Earthling has safe footing
            for (int lat = minLat; lat <= maxLat; lat++) {
                BlockPos floorSupport = sliceBase.relative(right, lat).below();
                steps.add(PlanStep.placeSolid(floorSupport));
            }

            // 2. Carve cross-section top-down
            for (int y = h - 1; y >= 0; y--) {
                for (int lat = minLat; lat <= maxLat; lat++) {
                    BlockPos carvePos = sliceBase.relative(right, lat).above(y);
                    steps.add(PlanStep.breakBlock(carvePos));
                }
            }

            // 3. Optional periodic torch on floor/side edge
            if (placeTorches && d % 8 == 2) {
                BlockPos torchPos = sliceBase.relative(right, maxLat);
                steps.add(PlanStep.placeTorch(torchPos));
            }
        }
        return steps;
    }

    public static List<PlanStep> planPointToPoint(
            BlockPos start,
            BlockPos end,
            int width,
            int height,
            boolean placeTorches
    ) {
        int w = Math.max(1, Math.min(5, width));
        int h = Math.max(2, Math.min(5, height));

        int dx = end.getX() - start.getX();
        int dy = end.getY() - start.getY();
        int dz = end.getZ() - start.getZ();
        int maxAxis = Math.max(Math.abs(dx), Math.max(Math.abs(dy), Math.abs(dz)));
        if (maxAxis == 0) {
            return planCorridor(start, Direction.NORTH, w, h, 1, placeTorches);
        }

        // Determine dominant horizontal lateral axis perpendicular to travel
        Direction approxDir = Math.abs(dx) >= Math.abs(dz)
                ? (dx >= 0 ? Direction.EAST : Direction.WEST)
                : (dz >= 0 ? Direction.SOUTH : Direction.NORTH);
        Direction right = approxDir.getClockWise();
        int minLat = -(w - 1) / 2;
        int maxLat = minLat + w - 1;

        List<BlockPos> spine = new ArrayList<>(maxAxis + 1);
        Set<BlockPos> seenSpine = new LinkedHashSet<>();
        for (int i = 0; i <= maxAxis; i++) {
            double t = (double) i / maxAxis;
            int px = (int) Math.round(start.getX() + dx * t);
            int py = (int) Math.round(start.getY() + dy * t);
            int pz = (int) Math.round(start.getZ() + dz * t);
            BlockPos p = new BlockPos(px, py, pz);
            if (seenSpine.add(p)) {
                spine.add(p);
            }
        }

        List<PlanStep> steps = new ArrayList<>();
        int prevY = spine.get(0).getY();
        for (int i = 0; i < spine.size(); i++) {
            BlockPos center = spine.get(i);
            int stepH = (center.getY() != prevY && h < 3) ? 3 : h;
            prevY = center.getY();
            for (int lat = minLat; lat <= maxLat; lat++) {
                steps.add(PlanStep.placeSolid(center.relative(right, lat).below()));
            }
            for (int y = stepH - 1; y >= 0; y--) {
                for (int lat = minLat; lat <= maxLat; lat++) {
                    steps.add(PlanStep.breakBlock(center.relative(right, lat).above(y)));
                }
            }
            if (placeTorches && i % 8 == 2) {
                steps.add(PlanStep.placeTorch(center.relative(right, maxLat)));
            }
        }
        return steps;
    }

    /**
     * Plans a walkable tunnel across the longer horizontal axis of [minPos..maxPos] at floor Y = minY.
     */
    public static List<PlanStep> planTunnelInBounds(BlockPos minPos, BlockPos maxPos, TaskSettings settings) {
        if (minPos == null || maxPos == null) return List.of();
        int minX = Math.min(minPos.getX(), maxPos.getX());
        int maxX = Math.max(minPos.getX(), maxPos.getX());
        int minY = Math.min(minPos.getY(), maxPos.getY());
        int maxY = Math.max(minPos.getY(), maxPos.getY());
        int minZ = Math.min(minPos.getZ(), maxPos.getZ());
        int maxZ = Math.max(minPos.getZ(), maxPos.getZ());

        int spanX = maxX - minX + 1;
        int spanZ = maxZ - minZ + 1;
        int spanY = maxY - minY + 1;
        Direction forward = spanX >= spanZ ? Direction.EAST : Direction.SOUTH;
        int length = Math.min(128, Math.max(spanX, spanZ));
        int crossSpan = Math.min(spanX, spanZ);

        int reqW = settings != null ? Math.max(1, Math.min(5, settings.getWayWidth())) : 2;
        int width = Math.max(1, Math.min(crossSpan, reqW));
        int reqH = settings != null ? Math.max(2, Math.min(5, settings.getWayHeight())) : 3;
        int height = Math.max(2, Math.min(Math.max(2, spanY), reqH));
        boolean placeTorches = settings == null || settings.isPlaceTorches();

        int minLat = -(width - 1) / 2;
        int latOffset = (crossSpan - width) / 2 - minLat;
        BlockPos origin = (forward == Direction.EAST)
                ? new BlockPos(minX, minY, minZ + latOffset)
                : new BlockPos(minX + latOffset, minY, minZ);
        return planCorridor(origin, forward, width, height, length, placeTorches);
    }
}

package com.greenmine.hearthling.earthling.task;

import com.greenmine.hearthling.settlement.MineShaftGateRecord;
import net.minecraft.core.BlockPos;

import java.util.List;

/**
 * Pure geometry and bounding helpers for roaming local mining, hop-based navigation,
 * and return-to-gate tracking when an Earthling miner is outside her Mine Shaft Gate zone.
 */
public final class RoamingMinePlanner {
    public static final int ZONE_MARGIN = 4;
    public static final int MAX_HOP = 24;
    public static final int MAX_DIG_HOP = 12;
    public static final int SCAN_CAP_H = 32;
    public static final int SCAN_CAP_V = 16;

    public record Box(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {}

    private RoamingMinePlanner() {}

    /**
     * Returns true when {@code self} lies outside the Mine Shaft Gate's horizontal radius
     * plus {@link #ZONE_MARGIN} hysteresis.
     */
    public static boolean isOutsideGateZone(BlockPos self, BlockPos gatePos, int horizontalRadius) {
        if (self == null || gatePos == null) {
            return false;
        }
        int limit = Math.max(4, horizontalRadius) + ZONE_MARGIN;
        return Math.abs(self.getX() - gatePos.getX()) > limit
                || Math.abs(self.getZ() - gatePos.getZ()) > limit;
    }

    /**
     * Returns true when {@code self} lies outside the Mine Shaft Gate's straight stair shaft corridor
     * plus {@link #ZONE_MARGIN} hysteresis.
     */
    public static boolean isOutsideGateCorridor(BlockPos self, MineShaftGateRecord gate) {
        if (self == null || gate == null) {
            return false;
        }
        return !gate.isWithinShaftCorridorXZ(self, ZONE_MARGIN);
    }

    /**
     * Returns a waypoint at most {@code maxHop} blocks from {@code self} along the vector to {@code goal},
     * staying well within vanilla PathNavigation's FOLLOW_RANGE.
     */
    public static BlockPos hopWaypoint(BlockPos self, BlockPos goal, int maxHop) {
        if (self == null || goal == null) {
            return goal;
        }
        int limit = Math.max(1, maxHop);
        double dx = goal.getX() - self.getX();
        double dy = goal.getY() - self.getY();
        double dz = goal.getZ() - self.getZ();
        double horizDist = Math.hypot(dx, dz);
        double totalDist = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (totalDist <= limit && horizDist <= limit) {
            return goal.immutable();
        }
        double scale = Math.min(1.0, limit / Math.max(1.0e-6, Math.max(totalDist, horizDist)));
        int hx = self.getX() + (int) Math.round(dx * scale);
        int hy = self.getY() + (int) Math.round(dy * scale);
        int hz = self.getZ() + (int) Math.round(dz * scale);
        return new BlockPos(hx, hy, hz);
    }

    /**
     * Computes the clamped union of active Bright Aura boxes that overlap the local scan window
     * around {@code self}, returning {@code null} when no Bright Aura covers the area.
     */
    public static Box computeScanBounds(BlockPos self, List<Box> auraBoxes) {
        if (self == null || auraBoxes == null || auraBoxes.isEmpty()) {
            return null;
        }
        int capMinX = self.getX() - SCAN_CAP_H;
        int capMaxX = self.getX() + SCAN_CAP_H;
        int capMinY = self.getY() - SCAN_CAP_V;
        int capMaxY = self.getY() + SCAN_CAP_V;
        int capMinZ = self.getZ() - SCAN_CAP_H;
        int capMaxZ = self.getZ() + SCAN_CAP_H;

        int uMinX = Integer.MAX_VALUE;
        int uMinY = Integer.MAX_VALUE;
        int uMinZ = Integer.MAX_VALUE;
        int uMaxX = Integer.MIN_VALUE;
        int uMaxY = Integer.MIN_VALUE;
        int uMaxZ = Integer.MIN_VALUE;
        boolean found = false;

        for (Box box : auraBoxes) {
            if (box == null) continue;
            int minX = Math.max(capMinX, Math.min(box.minX(), box.maxX()));
            int maxX = Math.min(capMaxX, Math.max(box.minX(), box.maxX()));
            int minY = Math.max(capMinY, Math.min(box.minY(), box.maxY()));
            int maxY = Math.min(capMaxY, Math.max(box.minY(), box.maxY()));
            int minZ = Math.max(capMinZ, Math.min(box.minZ(), box.maxZ()));
            int maxZ = Math.min(capMaxZ, Math.max(box.minZ(), box.maxZ()));
            if (minX > maxX || minY > maxY || minZ > maxZ) {
                continue;
            }
            uMinX = Math.min(uMinX, minX);
            uMinY = Math.min(uMinY, minY);
            uMinZ = Math.min(uMinZ, minZ);
            uMaxX = Math.max(uMaxX, maxX);
            uMaxY = Math.max(uMaxY, maxY);
            uMaxZ = Math.max(uMaxZ, maxZ);
            found = true;
        }
        return found ? new Box(uMinX, uMinY, uMinZ, uMaxX, uMaxY, uMaxZ) : null;
    }
}

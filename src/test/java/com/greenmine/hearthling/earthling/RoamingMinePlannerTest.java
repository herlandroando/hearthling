package com.greenmine.hearthling.earthling;

import com.greenmine.hearthling.earthling.task.RoamingMinePlanner;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RoamingMinePlannerTest {

    @Test
    void detectsOutsideGateZoneWithMargin() {
        BlockPos gate = new BlockPos(100, 64, 100);
        // Radius 16 + ZONE_MARGIN 4 => limit 20
        assertFalse(RoamingMinePlanner.isOutsideGateZone(new BlockPos(100, 30, 100), gate, 16));
        assertFalse(RoamingMinePlanner.isOutsideGateZone(new BlockPos(120, 64, 120), gate, 16));
        assertTrue(RoamingMinePlanner.isOutsideGateZone(new BlockPos(121, 64, 100), gate, 16));
        assertTrue(RoamingMinePlanner.isOutsideGateZone(new BlockPos(100, 64, 79), gate, 16));
    }

    @Test
    void hopWaypointClampsDistanceWithinFollowRange() {
        BlockPos self = new BlockPos(0, 64, 0);
        BlockPos closeGoal = new BlockPos(10, 60, -12);
        assertEquals(closeGoal, RoamingMinePlanner.hopWaypoint(self, closeGoal, RoamingMinePlanner.MAX_HOP));

        BlockPos farGoal = new BlockPos(100, 40, 60);
        BlockPos hop = RoamingMinePlanner.hopWaypoint(self, farGoal, RoamingMinePlanner.MAX_HOP);
        double horizDist = Math.hypot(hop.getX() - self.getX(), hop.getZ() - self.getZ());
        double dist3D = Math.sqrt(hop.distSqr(self));
        assertTrue(horizDist <= RoamingMinePlanner.MAX_HOP + 1.0);
        assertTrue(dist3D <= RoamingMinePlanner.MAX_HOP + 1.5);
        assertTrue(hop.getX() > self.getX() && hop.getZ() > self.getZ() && hop.getY() < self.getY());
    }

    @Test
    void computeScanBoundsClampsToCapsAndIgnoresFarAuras() {
        BlockPos self = new BlockPos(200, 32, -150);
        assertNull(RoamingMinePlanner.computeScanBounds(self, List.of()));

        RoamingMinePlanner.Box farAura = new RoamingMinePlanner.Box(0, 0, 0, 40, 40, 40);
        assertNull(RoamingMinePlanner.computeScanBounds(self, List.of(farAura)));

        RoamingMinePlanner.Box mobileTorch = new RoamingMinePlanner.Box(
                200 - 14, 32 - 12, -150 - 14,
                200 + 14, 32 + 12, -150 + 14);
        RoamingMinePlanner.Box hugeTotem = new RoamingMinePlanner.Box(
                210 - 64, 32 - 24, -150 - 64,
                210 + 64, 32 + 24, -150 + 64);

        RoamingMinePlanner.Box bounds = RoamingMinePlanner.computeScanBounds(self, List.of(farAura, mobileTorch, hugeTotem));
        assertNotNull(bounds);
        assertEquals(self.getX() - RoamingMinePlanner.SCAN_CAP_H, bounds.minX());
        assertEquals(self.getX() + RoamingMinePlanner.SCAN_CAP_H, bounds.maxX());
        assertEquals(self.getY() - RoamingMinePlanner.SCAN_CAP_V, bounds.minY());
        assertEquals(self.getY() + RoamingMinePlanner.SCAN_CAP_V, bounds.maxY());
        assertEquals(self.getZ() - RoamingMinePlanner.SCAN_CAP_H, bounds.minZ());
        assertEquals(self.getZ() + RoamingMinePlanner.SCAN_CAP_H, bounds.maxZ());
    }
}

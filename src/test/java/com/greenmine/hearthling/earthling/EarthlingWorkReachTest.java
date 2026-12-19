package com.greenmine.hearthling.earthling;

import com.greenmine.hearthling.earthling.task.EarthlingWorkGoal;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class EarthlingWorkReachTest {
    private static final double EYE_H = EarthlingWorkGoal.DEFAULT_EYE_HEIGHT;

    @Test
    void reachesFiveHighCorridorAndBuildTopBlocksFromAdjacentFloor() {
        // Standing 1 block back from a 5-high wall/corridor (block at y+4, center y+4.5)
        Vec3 feet = new Vec3(0.5, 64.0, 0.5);
        Vec3 topWallCenter = Vec3.atCenterOf(new BlockPos(1, 68, 2)); // dx=1, dz=2, y+4.5
        assertTrue(EarthlingWorkGoal.isWithinWorkReach(feet, EYE_H, topWallCenter));

        // Even standing at block center (0, 64, 0), target at (1, 68, 1) is inside stand reach
        assertTrue(EarthlingWorkGoal.isWithinStandReach(new BlockPos(0, 64, 0), EYE_H, new BlockPos(1, 68, 1)));
    }

    @Test
    void reachesAscendingThreeWideStairTopHeadroomCorner() {
        // Standing at step s-1 (y=64), breaking headroom corner for step s at (1, 68, 1)
        BlockPos standPos = new BlockPos(0, 64, 0);
        BlockPos headroomCorner = new BlockPos(1, 68, 1);
        assertTrue(EarthlingWorkGoal.isWithinStandReach(standPos, EYE_H, headroomCorner));

        // Even if navigation stops slightly short on the back edge of standPos
        Vec3 backEdgeFeet = new Vec3(0.15, 64.0, 0.15);
        assertTrue(EarthlingWorkGoal.isWithinWorkReach(backEdgeFeet, EYE_H, Vec3.atCenterOf(headroomCorner)));
    }

    @Test
    void reachesThreeBlocksBelowStandingFloor() {
        BlockPos standPos = new BlockPos(5, 65, 5);
        BlockPos belowTarget = new BlockPos(6, 62, 5); // dy = -3 from feet
        assertTrue(EarthlingWorkGoal.isWithinStandReach(standPos, EYE_H, belowTarget));
        assertTrue(EarthlingWorkGoal.isWithinWorkReach(
                new Vec3(5.5, 65.0, 5.5), EYE_H, Vec3.atCenterOf(belowTarget)));
    }

    @Test
    void miningPathfinderGoalRadiusAlwaysFitsWithinWorkReachWithSubBlockOffset() {
        // Any blockPos within MiningPathfinder GOAL_REACH_SQ (<= 7.5) must still be reachable
        // even when the entity stands off-center inside that block.
        BlockPos target = new BlockPos(10, 64, 10);
        Vec3 targetCenter = Vec3.atCenterOf(target);

        for (int dx = -2; dx <= 2; dx++) {
            for (int dy = -2; dy <= 2; dy++) {
                for (int dz = -2; dz <= 2; dz++) {
                    BlockPos arrival = target.offset(dx, dy, dz);
                    if (arrival.equals(target) || arrival.above().equals(target)) continue;
                    if (arrival.distSqr(target) <= 7.5) {
                        Vec3 worstCornerFeet = new Vec3(
                                arrival.getX() + (dx >= 0 ? 0.85 : 0.15),
                                arrival.getY(),
                                arrival.getZ() + (dz >= 0 ? 0.85 : 0.15)
                        );
                        assertTrue(
                                EarthlingWorkGoal.isWithinWorkReach(worstCornerFeet, EYE_H, targetCenter),
                                "Expected arrival " + arrival + " to fit in WORK_REACH from " + worstCornerFeet
                        );
                    }
                }
            }
        }
    }
}

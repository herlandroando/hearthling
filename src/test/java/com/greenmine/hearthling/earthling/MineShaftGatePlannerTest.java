package com.greenmine.hearthling.earthling;

import com.greenmine.hearthling.earthling.task.MiningPathfinder;
import com.greenmine.hearthling.earthling.task.PlanStep;
import com.greenmine.hearthling.earthling.task.WorkAreaAccessPlanner;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class MineShaftGatePlannerTest {

    @Test
    void gateStairCarvesStraightDescendingStaircaseWithoutBreakingGate() {
        BlockPos gatePos = new BlockPos(0, 64, 0);
        MockStoneWorld world = new MockStoneWorld(gatePos);

        List<PlanStep> steps = WorkAreaAccessPlanner.planGateStairBatch(
                world, gatePos, Direction.EAST, 2, 48, true, 16);
        assertFalse(steps.isEmpty(), "Expected straight stair descent steps behind Mine Shaft Gate");

        for (PlanStep step : steps) {
            BlockPos p = step.pos();
            assertNotEquals(gatePos, p, "Stair planner must NEVER touch Mine Shaft Gate block");
            assertNotEquals(gatePos.below(), p, "Stair planner must NEVER touch gate support block");
            if (step.action() == PlanStep.ActionType.BREAK) {
                assertTrue(p.getX() > gatePos.getX(), "Breaks must advance forward in descent direction EAST: " + p);
                assertTrue(p.getZ() >= 0 && p.getZ() <= 1, "Width 2 along EAST stays in Z=[0..1]: " + p);
            }
        }
        assertTrue(steps.stream().anyMatch(s -> s.action() == PlanStep.ActionType.PLACE_STAIR));
        assertTrue(steps.stream().anyMatch(s -> s.action() == PlanStep.ActionType.PLACE_TORCH));
    }

    @Test
    void gateStairStopsAtProtectedDarknessBoundaryAndReportsBlocker() {
        BlockPos gatePos = new BlockPos(0, 64, 0);
        MockStoneWorld world = new MockStoneWorld(gatePos);
        world.darkBelowY = 58;

        List<PlanStep> steps = WorkAreaAccessPlanner.planGateStairBatch(
                world, gatePos, Direction.SOUTH, 1, 40, false, 24);
        assertFalse(steps.isEmpty());
        int minStepY = steps.stream()
                .filter(s -> s.action() == PlanStep.ActionType.PLACE_STAIR)
                .mapToInt(s -> s.pos().getY())
                .min()
                .orElse(64);
        assertTrue(minStepY >= 58, "Stair descent must stop cleanly at darkness boundary (minStepY=" + minStepY + ")");

        BlockPos blocker = WorkAreaAccessPlanner.findFirstGateStairBlocker(
                world, gatePos, Direction.SOUTH, 1, 40);
        assertNotNull(blocker, "Blocker should be reported where darkness blocks deeper stairs");
        assertTrue(blocker.getY() < 58);
    }

    @Test
    void gateSpiralCarvesAroundGateWithoutBreakingGateOrCenterPillar() {
        BlockPos gatePos = new BlockPos(0, 64, 0);
        MockStoneWorld world = new MockStoneWorld(gatePos);

        List<PlanStep> steps = WorkAreaAccessPlanner.planGateSpiralBatch(world, gatePos, 48, true, 16);
        assertFalse(steps.isEmpty(), "Expected spiral descent steps around Mine Shaft Gate");

        for (PlanStep step : steps) {
            if (step.action() == PlanStep.ActionType.BREAK) {
                BlockPos p = step.pos();
                assertFalse(p.getX() == gatePos.getX() && p.getZ() == gatePos.getZ(),
                        "Spiral must NEVER break the center pillar or Mine Shaft Gate block itself: " + p);
                assertTrue(Math.abs(p.getX() - gatePos.getX()) <= 1 && Math.abs(p.getZ() - gatePos.getZ()) <= 1,
                        "Spiral must stay strictly inside the 3x3 ring: " + p);
            }
        }
    }

    @Test
    void gateSpiralStopsAtProtectedDarknessBoundary() {
        BlockPos gatePos = new BlockPos(0, 64, 0);
        MockStoneWorld world = new MockStoneWorld(gatePos);
        // Simulate unlit darkness below Y = 56
        world.darkBelowY = 56;

        List<PlanStep> steps = WorkAreaAccessPlanner.planGateSpiralBatch(world, gatePos, 30, false, 24);
        assertFalse(steps.isEmpty());
        int minBreakY = steps.stream()
                .filter(s -> s.action() == PlanStep.ActionType.BREAK)
                .mapToInt(s -> s.pos().getY())
                .min()
                .orElse(64);
        assertTrue(minBreakY >= 56, "Spiral must stop cleanly at Bright Aura boundary (minBreakY=" + minBreakY + ")");
    }

    @Test
    void gateSpiralDoesNotStallAtTopWhenProtectedBlockSitsTwoAboveGate() {
        BlockPos gatePos = new BlockPos(0, 64, 0);
        MockStoneWorld world = new MockStoneWorld(gatePos);
        // Simulate overhanging protected roof/branch 2 blocks above gate elevation on the ring
        world.extraProtected.add(new BlockPos(0, 66, -1));
        world.extraProtected.add(new BlockPos(1, 65, -1));

        List<PlanStep> steps = WorkAreaAccessPlanner.planGateSpiralBatch(world, gatePos, 48, false, 16);
        assertFalse(steps.isEmpty(), "Overhanging blocks above 2-block headroom must not stall spiral at top of gate");
        int minBreakY = steps.stream()
                .filter(s -> s.action() == PlanStep.ActionType.BREAK)
                .mapToInt(s -> s.pos().getY())
                .min()
                .orElse(64);
        assertTrue(minBreakY <= 52, "Spiral should descend well below the gate top (minBreakY=" + minBreakY + ")");
    }

    @Test
    void spiralDiagnosticsReportTopCarvedStateAndFirstBlocker() {
        BlockPos gatePos = new BlockPos(0, 64, 0);
        MockStoneWorld world = new MockStoneWorld(gatePos);
        assertFalse(WorkAreaAccessPlanner.isGateSpiralTopCarved(world, gatePos));

        // Block step 1 on the 3x3 ring (0, 63, -1)
        BlockPos blocked = new BlockPos(0, 63, -1);
        world.extraProtected.add(blocked);

        assertTrue(WorkAreaAccessPlanner.planGateSpiralBatch(world, gatePos, 48, false, 16).isEmpty());
        assertEquals(blocked, WorkAreaAccessPlanner.findFirstGateSpiralBlocker(world, gatePos, 48));
    }

    @Test
    void gateStairSkipsAlreadyCarvedUpperSlicesInDarknessOrWithPlacedStairs() {
        BlockPos gatePos = new BlockPos(0, 64, 0);
        MockStoneWorld world = new MockStoneWorld(gatePos);
        // Carve steps s = 1..6 along SOUTH, placing non-natural stair blocks (extraProtected) on stepPos
        // AND simulate upper steps (Y > 59) falling outside the miner's mobile Bright Torch Y-radius
        for (int s = 1; s <= 6; s++) {
            BlockPos step = gatePos.relative(Direction.SOUTH, s).below(s);
            world.carvedAir.add(step.above(1));
            world.carvedAir.add(step.above(2));
            world.carvedAir.add(step.above(3));
            // Simulate a placed StairBlock or cobblestone step that is NOT a natural mineable block
            world.extraProtected.add(step);
        }
        world.darkAboveY = 60;

        List<PlanStep> steps = WorkAreaAccessPlanner.planGateStairBatch(
                world, gatePos, Direction.SOUTH, 1, 48, false, 16);
        assertFalse(steps.isEmpty(), "Already-carved upper slices with placed stairs or outside mobile Y-aura must not block deeper stair carving");
        int minStepY = steps.stream().mapToInt(st -> st.pos().getY()).min().orElse(64);
        assertTrue(minStepY <= 57, "Stair planner must advance past s=6 down toward targetY=48 (minStepY=" + minStepY + ")");
        assertNull(WorkAreaAccessPlanner.findFirstGateStairBlocker(world, gatePos, Direction.SOUTH, 1, 48));
        assertEquals(new BlockPos(0, 59, 6),
                WorkAreaAccessPlanner.findLastCarvedGateStairPos(world, gatePos, Direction.SOUTH, 1, 48));
    }

    @Test
    void gateRopeCarvesDiagonalTunnelWithoutFloorStairsAndBridgesCaveGaps() {
        BlockPos gatePos = new BlockPos(0, 64, 0);
        MockStoneWorld world = new MockStoneWorld(gatePos);
        // Simulate an open cave air gap at step s = 3 floor (0, 61, 3)
        world.carvedAir.add(new BlockPos(0, 61, 3));

        List<PlanStep> steps = WorkAreaAccessPlanner.planGateRopeBatch(
                world, gatePos, Direction.SOUTH, 1, 56, true, 16);
        assertFalse(steps.isEmpty(), "Expected diagonal rope tunnel steps behind Mine Shaft Gate");

        assertTrue(steps.stream().noneMatch(s -> s.action() == PlanStep.ActionType.PLACE_STAIR),
                "Rope shaft must NEVER place floor stair blocks");
        assertTrue(steps.stream().anyMatch(s -> s.action() == PlanStep.ActionType.PLACE_SOLID
                        && s.pos().equals(new BlockPos(0, 61, 3))),
                "Rope shaft must bridge cave/air floor gaps with solid blocks");
        assertTrue(steps.stream().noneMatch(s -> s.action() == PlanStep.ActionType.PLACE_SOLID
                        && s.pos().equals(new BlockPos(0, 63, 1))),
                "Rope shaft must keep natural solid stone floor at s=1 intact without replacing");
        assertTrue(steps.stream().anyMatch(s -> s.action() == PlanStep.ActionType.BREAK
                        && s.pos().equals(new BlockPos(0, 63, 5))),
                "Rope shaft must carve 4-block headroom (hy=4 at s=5 -> Y=63) for overhead ceiling rope");
        assertTrue(steps.stream().anyMatch(s -> s.action() == PlanStep.ActionType.PLACE_TORCH));
        assertNull(WorkAreaAccessPlanner.findFirstGateRopeBlocker(world, gatePos, Direction.SOUTH, 1, 56));
    }

    @Test
    void gateRopeStopsAtProtectedDarknessBoundaryAndReportsBlocker() {
        BlockPos gatePos = new BlockPos(0, 64, 0);
        MockStoneWorld world = new MockStoneWorld(gatePos);
        world.darkBelowY = 58;

        List<PlanStep> steps = WorkAreaAccessPlanner.planGateRopeBatch(
                world, gatePos, Direction.EAST, 2, 40, false, 24);
        assertFalse(steps.isEmpty());
        int minBreakY = steps.stream()
                .filter(s -> s.action() == PlanStep.ActionType.BREAK)
                .mapToInt(s -> s.pos().getY())
                .min()
                .orElse(64);
        assertTrue(minBreakY >= 58, "Rope tunnel must stop cleanly at darkness boundary (minBreakY=" + minBreakY + ")");
        assertNotNull(WorkAreaAccessPlanner.findFirstGateRopeBlocker(world, gatePos, Direction.EAST, 2, 40));
    }

    @Test
    void returnTunnelSegmentCarvesTowardGateWhileRespectingProtectedBlocks() {
        BlockPos gatePos = new BlockPos(0, 64, 0);
        MockStoneWorld world = new MockStoneWorld(gatePos);
        BlockPos start = new BlockPos(20, 50, 0);
        BlockPos target = new BlockPos(8, 56, 0);

        List<PlanStep> steps = WorkAreaAccessPlanner.planReturnTunnelSegment(world, start, target, 10);
        assertFalse(steps.isEmpty(), "Expected return tunnel steps toward the gate");
        assertTrue(steps.stream().anyMatch(s -> s.action() == PlanStep.ActionType.BREAK));
        for (PlanStep step : steps) {
            assertNotEquals(gatePos, step.pos());
            assertNotEquals(gatePos.below(), step.pos());
            assertTrue(step.pos().getX() <= start.getX(), "Tunnel must head toward gate X: " + step.pos());
        }
    }

    @Test
    void ropeModeReusesAlreadyCarvedStairShaftWithoutReDiggingFromTopAndFindsTargetY() {
        BlockPos gatePos = new BlockPos(0, 64, 0);
        MockStoneWorld world = new MockStoneWorld(gatePos);
        // Simulate an already-carved 3-high Stair shaft down to targetY = 44 (s = 1..20)
        // with placed Stair blocks (extraProtected solid support) on stepPos
        for (int s = 1; s <= 20; s++) {
            BlockPos step = gatePos.relative(Direction.SOUTH, s).below(s);
            world.carvedAir.add(step.above(1));
            world.carvedAir.add(step.above(2));
            world.carvedAir.add(step.above(3));
            world.extraProtected.add(step);
        }

        // Switching to Rope mode must NOT re-carve the existing 3-high Stair shaft or report a blocker
        List<PlanStep> ropeSteps = WorkAreaAccessPlanner.planGateRopeBatch(
                world, gatePos, Direction.SOUTH, 1, 44, false, 20);
        assertTrue(ropeSteps.isEmpty(), "Rope planner must reuse already-carved 3-high Stair slices without re-carving from top");
        assertNull(WorkAreaAccessPlanner.findFirstGateRopeBlocker(world, gatePos, Direction.SOUTH, 1, 44));

        // Shaft standing lookup must find the exact carved shaft step matching desired Mine Y (e.g. Y = 52)
        BlockPos shaftPosAt52 = WorkAreaAccessPlanner.findCarvedShaftStandingPosForY(
                world, gatePos, Direction.SOUTH, 1, 44, 52, true);
        assertEquals(new BlockPos(0, 52, 13), shaftPosAt52);
    }

    private static final class MockStoneWorld implements MiningPathfinder.WorldView {
        private final BlockPos gatePos;
        private final Set<BlockPos> carvedAir = new HashSet<>();
        final Set<BlockPos> extraProtected = new HashSet<>();
        int darkBelowY = Integer.MIN_VALUE;
        int darkAboveY = Integer.MAX_VALUE;

        MockStoneWorld(BlockPos gatePos) {
            this.gatePos = gatePos;
        }

        @Override
        public boolean isLoaded(BlockPos pos) {
            return true;
        }

        @Override
        public boolean isPassable(BlockPos pos) {
            if (extraProtected.contains(pos)) {
                return false;
            }
            if (pos.getY() >= gatePos.getY() && !pos.equals(gatePos)) {
                return true;
            }
            return carvedAir.contains(pos);
        }

        @Override
        public boolean isSolidSupport(BlockPos pos) {
            return !isPassable(pos);
        }

        @Override
        public boolean isWater(BlockPos pos) {
            return false;
        }

        @Override
        public boolean isLava(BlockPos pos) {
            return false;
        }

        @Override
        public boolean isUnbreakableOrProtected(BlockPos pos) {
            if (pos.equals(gatePos) || pos.equals(gatePos.below())) return true;
            if (extraProtected.contains(pos)) return true;
            return pos.getY() < darkBelowY || pos.getY() > darkAboveY;
        }

        @Override
        public float getBreakCost(BlockPos pos) {
            return 5.0f;
        }
    }
}

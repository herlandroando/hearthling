package com.greenmine.hearthling.earthling;

import com.greenmine.hearthling.earthling.task.PlanStep;
import com.greenmine.hearthling.earthling.task.TaskSettings;
import com.greenmine.hearthling.earthling.task.WayTaskPlanner;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class WayTaskPlannerTest {
    @Test
    void corridorPlansFloorBridgesCarvesAndPeriodicTorches() {
        BlockPos origin = new BlockPos(0, 64, 0);
        List<PlanStep> steps = WayTaskPlanner.planCorridor(origin, Direction.NORTH, 2, 3, 12, true);

        long bridges = steps.stream().filter(s -> s.action() == PlanStep.ActionType.PLACE_SOLID).count();
        long carves = steps.stream().filter(s -> s.action() == PlanStep.ActionType.BREAK).count();
        long torches = steps.stream().filter(s -> s.action() == PlanStep.ActionType.PLACE_TORCH).count();

        // 12 slices * 2 wide = 24 bridge checks; 12 * 2 * 3 = 72 carve blocks; torches at d=2 and d=10 = 2
        assertEquals(24, bridges);
        assertEquals(72, carves);
        assertEquals(2, torches);

        // First slice floor support is at y=63, before any y>=64 carve
        assertEquals(PlanStep.ActionType.PLACE_SOLID, steps.get(0).action());
        assertEquals(63, steps.get(0).pos().getY());
    }

    @Test
    void pointToPointCoversStartAndEndEndpoints() {
        BlockPos start = new BlockPos(0, 64, 0);
        BlockPos end = new BlockPos(6, 67, 4);
        List<PlanStep> steps = WayTaskPlanner.planPointToPoint(start, end, 1, 2, false);

        assertTrue(steps.stream().anyMatch(s -> s.action() == PlanStep.ActionType.BREAK && s.pos().equals(start)));
        assertTrue(steps.stream().anyMatch(s -> s.action() == PlanStep.ActionType.BREAK && s.pos().equals(end)));
        // Sloped step transitions carve 3 blocks high (y+2) so entities do not hit stone overhangs
        assertTrue(steps.stream().anyMatch(s -> s.action() == PlanStep.ActionType.BREAK && s.pos().getY() == 67 + 2));
    }

    @Test
    void corridorOneByThreeSlicesStayAtConstantFloorY() {
        BlockPos origin = new BlockPos(0, 64, 0);
        List<PlanStep> steps = WayTaskPlanner.planCorridor(origin, Direction.SOUTH, 1, 3, 10, false);
        assertEquals(10 * 4, steps.size());
        long floorPlacements = steps.stream().filter(s -> s.action() == PlanStep.ActionType.PLACE_SOLID).count();
        long carves = steps.stream().filter(s -> s.action() == PlanStep.ActionType.BREAK).count();
        assertEquals(10, floorPlacements);
        assertEquals(30, carves);
        assertTrue(steps.stream().filter(s -> s.action() == PlanStep.ActionType.BREAK)
                .allMatch(s -> s.pos().getY() >= 64 && s.pos().getY() <= 66));
    }

    @Test
    void planTunnelInBoundsCarvesAlongLongerAxisInsideBoxAtMinY() {
        TaskSettings s = new TaskSettings();
        s.setWayWidth(2);
        s.setWayHeight(3);
        s.setPlaceTorches(false);

        BlockPos minPos = new BlockPos(0, -40, 10);
        BlockPos maxPos = new BlockPos(9, 0, 13);

        List<PlanStep> steps = WayTaskPlanner.planTunnelInBounds(minPos, maxPos, s);
        List<PlanStep> breaks = steps.stream()
                .filter(st -> st.action() == PlanStep.ActionType.BREAK)
                .toList();

        // Length 10 along X, width 2, height 3 => 60 break blocks
        assertEquals(60, breaks.size());
        assertTrue(breaks.stream().allMatch(st ->
                st.pos().getX() >= 0 && st.pos().getX() <= 9
                && st.pos().getZ() >= 10 && st.pos().getZ() <= 13
                && st.pos().getY() >= -40 && st.pos().getY() <= -38));
    }
}

package com.greenmine.hearthling.earthling;

import com.greenmine.hearthling.earthling.task.PlanStep;
import com.greenmine.hearthling.earthling.task.StairTaskPlanner;
import com.greenmine.hearthling.earthling.task.TaskSettings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class StairTaskPlannerTest {
    @Test
    void downStaircaseComputesTargetYStepsAndCorrectFacing() {
        TaskSettings s = new TaskSettings();
        s.setStairDirection(TaskSettings.StairDirection.DOWN);
        s.setStairWidth(2);
        s.setUseTargetY(true);
        s.setStairTargetY(55);
        s.setPlaceTorches(false);

        BlockPos origin = new BlockPos(0, 60, 0);
        // 60 -> 55 inclusive = 6 steps
        assertEquals(6, StairTaskPlanner.computeStepCount(origin, s));

        List<PlanStep> steps = StairTaskPlanner.plan(origin, Direction.EAST, s);
        List<PlanStep> stairs = steps.stream().filter(st -> st.action() == PlanStep.ActionType.PLACE_STAIR).toList();

        // 6 steps * 2 wide = 12 stair blocks
        assertEquals(12, stairs.size());
        // Descending EAST means stair ascends WEST (opposite)
        assertEquals(Direction.WEST, stairs.get(0).facing());
        assertEquals(55, stairs.get(stairs.size() - 1).pos().getY());

        // Headroom (3 blocks above each step)
        long carves = steps.stream().filter(st -> st.action() == PlanStep.ActionType.BREAK).count();
        assertEquals(6 * 2 * StairTaskPlanner.HEADROOM_BLOCKS, carves);
    }

    @Test
    void upStaircaseOrientsStairsForward() {
        TaskSettings s = new TaskSettings();
        s.setStairDirection(TaskSettings.StairDirection.UP);
        s.setStairWidth(1);
        s.setUseTargetY(false);
        s.setStairSteps(4);

        List<PlanStep> steps = StairTaskPlanner.plan(new BlockPos(0, 64, 0), Direction.SOUTH, s);
        List<PlanStep> stairs = steps.stream().filter(st -> st.action() == PlanStep.ActionType.PLACE_STAIR).toList();

        assertEquals(4, stairs.size());
        assertEquals(Direction.SOUTH, stairs.get(0).facing());
        assertEquals(67, stairs.get(3).pos().getY());
    }

    @Test
    void planInBoundsBuildsDeepSpiralStaircaseFromZeroToMinusFortyInsideBox() {
        TaskSettings s = new TaskSettings();
        s.setPlaceTorches(true);
        BlockPos minPos = new BlockPos(10, -40, 10);
        BlockPos maxPos = new BlockPos(18, 0, 18);

        List<PlanStep> steps = StairTaskPlanner.planInBounds(minPos, maxPos, s);
        List<PlanStep> stairs = steps.stream()
                .filter(st -> st.action() == PlanStep.ActionType.PLACE_STAIR)
                .toList();

        assertEquals(41, stairs.size(), "Should span every Y level from 0 down to -40 inclusive");
        assertEquals(0, stairs.get(0).pos().getY());
        assertEquals(-40, stairs.get(stairs.size() - 1).pos().getY());
        assertTrue(stairs.stream().allMatch(st ->
                st.pos().getX() >= 10 && st.pos().getX() <= 18
                && st.pos().getZ() >= 10 && st.pos().getZ() <= 18),
                "All stair steps must remain inside [minPos..maxPos] XZ bounds");
    }
}

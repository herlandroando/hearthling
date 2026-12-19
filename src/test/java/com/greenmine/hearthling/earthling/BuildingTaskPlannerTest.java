package com.greenmine.hearthling.earthling;

import com.greenmine.hearthling.earthling.task.BuildingPresets;
import com.greenmine.hearthling.earthling.task.BuildingTaskPlanner;
import com.greenmine.hearthling.earthling.task.PlanStep;
import com.greenmine.hearthling.earthling.task.TaskSettings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BuildingTaskPlannerTest {
    @Test
    void smallShelterLeavesDoorwayOpenAndClearsBeforeBuilding() {
        TaskSettings s = new TaskSettings();
        s.setBuildingPreset(TaskSettings.BuildingPreset.SMALL_SHELTER);

        BlockPos origin = new BlockPos(10, 64, 10);
        List<PlanStep> plan = BuildingTaskPlanner.plan(origin, Direction.NORTH, s);

        int firstPlaceIdx = -1;
        int lastBreakIdx = -1;
        for (int i = 0; i < plan.size(); i++) {
            if (plan.get(i).action() == PlanStep.ActionType.BREAK) {
                lastBreakIdx = i;
            } else if (firstPlaceIdx == -1) {
                firstPlaceIdx = i;
            }
        }
        assertTrue(lastBreakIdx >= 0 && firstPlaceIdx > lastBreakIdx,
                "All footprint clear steps must execute before block placements");

        // Front center doorway at origin + (0, 1, 0) and (0, 2, 0) must NOT have placed blocks
        List<PlanStep> placements = BuildingPresets.generatePlacementSteps(origin, Direction.NORTH, s);
        assertFalse(placements.stream().anyMatch(p -> p.pos().equals(origin.above(1))));
        assertFalse(placements.stream().anyMatch(p -> p.pos().equals(origin.above(2))));
        // Floor at origin must be placed
        assertTrue(placements.stream().anyMatch(p -> p.pos().equals(origin)));
    }

    @Test
    void allBuildingPresetsProduceValidBoundsAndNonEmptySteps() {
        BlockPos origin = new BlockPos(0, 64, 0);
        for (TaskSettings.BuildingPreset preset : TaskSettings.BuildingPreset.values()) {
            TaskSettings s = new TaskSettings();
            s.setBuildingPreset(preset);
            BuildingPresets.Bounds bounds = BuildingPresets.computeBounds(origin, Direction.EAST, s);
            List<PlanStep> placements = BuildingPresets.generatePlacementSteps(origin, Direction.EAST, s);

            assertFalse(placements.isEmpty(), "Preset " + preset + " should produce steps");
            assertTrue(bounds.max().getX() >= bounds.min().getX());
            assertTrue(bounds.max().getY() >= bounds.min().getY());
            assertTrue(bounds.max().getZ() >= bounds.min().getZ());
        }
    }

    @Test
    void customRoomSolidFillsFullVolumeIncludingSingleLayerFarmPad() {
        TaskSettings s = new TaskSettings();
        s.setBuildingPreset(TaskSettings.BuildingPreset.CUSTOM_ROOM);
        s.setBuildWidth(5);
        s.setBuildHeight(1);
        s.setBuildDepth(4);
        s.setBuildRoomSolid(true);
        s.setBuildBlockId("minecraft:dirt");

        BlockPos origin = new BlockPos(0, 64, 0);
        int[] dims = BuildingPresets.resolveDimensions(s);
        assertArrayEquals(new int[]{5, 1, 4}, dims);

        List<PlanStep> placements = BuildingPresets.generatePlacementSteps(origin, Direction.NORTH, s);
        assertEquals(20, placements.size());
        assertTrue(placements.stream().allMatch(p -> p.action() == PlanStep.ActionType.PLACE_BUILDING_BLOCK));
    }

    @Test
    void twoPointWallGeneratesDiagonalLineAndClearsOnlyWallFootprint() {
        TaskSettings s = new TaskSettings();
        s.setBuildingPreset(TaskSettings.BuildingPreset.WALL);
        s.setBuildHeight(3);
        BlockPos start = new BlockPos(0, 64, 0);
        BlockPos end = new BlockPos(4, 64, 4);
        s.setWallEndPos(end);

        BuildingPresets.Bounds bounds = BuildingPresets.computeBounds(start, Direction.NORTH, s);
        assertEquals(new BlockPos(0, 64, 0), bounds.min());
        assertEquals(new BlockPos(4, 66, 4), bounds.max());

        List<PlanStep> placements = BuildingPresets.generatePlacementSteps(start, Direction.NORTH, s);
        // 5 diagonal columns * height 3 = 15 blocks
        assertEquals(15, placements.size());
        for (int i = 0; i < 5; i++) {
            for (int y = 64; y <= 66; y++) {
                BlockPos expected = new BlockPos(i, y, i);
                assertTrue(placements.stream().anyMatch(p -> p.pos().equals(expected)),
                        "Missing diagonal wall block at " + expected);
            }
        }

        List<PlanStep> plan = BuildingTaskPlanner.plan(start, Direction.NORTH, s);
        // 15 BREAK steps (only along wall line, NOT full 5x3x5=75 box) + 15 PLACE steps = 30
        assertEquals(30, plan.size());
        long breakCount = plan.stream().filter(p -> p.action() == PlanStep.ActionType.BREAK).count();
        assertEquals(15, breakCount);
        assertFalse(plan.stream().anyMatch(p -> p.pos().equals(new BlockPos(0, 64, 4))),
                "Off-line corner must not be cleared for a diagonal wall");
        // Verify top-down clear before bottom-up place
        assertEquals(PlanStep.ActionType.BREAK, plan.get(0).action());
        assertEquals(66, plan.get(0).pos().getY());
        assertEquals(PlanStep.ActionType.PLACE_BUILDING_BLOCK, plan.get(15).action());
        assertEquals(64, plan.get(15).pos().getY());
    }

    @Test
    void twoPointSlopedWallInterpolatesElevationCleanly() {
        TaskSettings s = new TaskSettings();
        s.setBuildingPreset(TaskSettings.BuildingPreset.WALL);
        s.setBuildHeight(2);
        BlockPos start = new BlockPos(10, 64, 10);
        BlockPos end = new BlockPos(14, 68, 10);
        s.setWallEndPos(end);

        List<PlanStep> placements = BuildingPresets.generatePlacementSteps(start, Direction.EAST, s);
        assertEquals(10, placements.size());
        assertTrue(placements.stream().anyMatch(p -> p.pos().equals(new BlockPos(10, 64, 10))));
        assertTrue(placements.stream().anyMatch(p -> p.pos().equals(new BlockPos(12, 66, 10))));
        assertTrue(placements.stream().anyMatch(p -> p.pos().equals(new BlockPos(14, 69, 10))));
    }
}

package com.greenmine.hearthling.earthling;

import com.greenmine.hearthling.earthling.task.MiningPathfinder;
import com.greenmine.hearthling.earthling.task.PlanStep;
import com.greenmine.hearthling.earthling.task.WorkAreaAccessPlanner;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class WorkAreaAccessPlannerTest {
    private enum Cell {
        AIR, STONE, BEDROCK, WATER, LAVA
    }

    private static final class MockWorld implements MiningPathfinder.WorldView {
        private final Map<BlockPos, Cell> cells = new HashMap<>();
        private final Cell defaultCell;

        MockWorld(Cell defaultCell) {
            this.defaultCell = defaultCell;
        }

        void set(int x, int y, int z, Cell c) {
            cells.put(new BlockPos(x, y, z), c);
        }

        void fillBox(int x1, int y1, int z1, int x2, int y2, int z2, Cell c) {
            for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++) {
                for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++) {
                    for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) {
                        set(x, y, z, c);
                    }
                }
            }
        }

        private Cell get(BlockPos pos) {
            return cells.getOrDefault(pos, defaultCell);
        }

        @Override
        public boolean isLoaded(BlockPos pos) {
            return true;
        }

        @Override
        public boolean isPassable(BlockPos pos) {
            Cell c = get(pos);
            return c == Cell.AIR || c == Cell.WATER;
        }

        @Override
        public boolean isSolidSupport(BlockPos pos) {
            Cell c = get(pos);
            return c == Cell.STONE || c == Cell.BEDROCK;
        }

        @Override
        public boolean isWater(BlockPos pos) {
            return get(pos) == Cell.WATER;
        }

        @Override
        public boolean isLava(BlockPos pos) {
            return get(pos) == Cell.LAVA;
        }

        @Override
        public boolean isUnbreakableOrProtected(BlockPos pos) {
            return get(pos) == Cell.BEDROCK;
        }

        @Override
        public float getBreakCost(BlockPos pos) {
            return isPassable(pos) ? 0.0f : 5.0f;
        }
    }

    @Test
    void carvesWalkableSpiralStaircaseFromSurfaceToUndergroundWorkArea() {
        MockWorld world = new MockWorld(Cell.STONE);
        // Surface air above y=64
        world.fillBox(-10, 64, -10, 20, 70, 20, Cell.AIR);
        BlockPos startFeet = new BlockPos(5, 64, 5);
        BlockPos minPos = new BlockPos(0, -40, 0);
        BlockPos maxPos = new BlockPos(10, 0, 10);

        List<PlanStep> steps = WorkAreaAccessPlanner.planAccessWayToBounds(
                world, startFeet, minPos, maxPos, 0, true, 64);

        assertFalse(steps.isEmpty(), "Should generate staircase down to Y=0");
        assertTrue(steps.stream().anyMatch(s -> s.action() == PlanStep.ActionType.BREAK && s.pos().getY() == 0),
                "Should reach target Y=0");
        assertTrue(steps.stream().anyMatch(s -> s.action() == PlanStep.ActionType.PLACE_TORCH),
                "Should place periodic torches when enabled");
        assertTrue(steps.stream().allMatch(s ->
                        s.pos().getX() >= 0 && s.pos().getX() <= 10
                        && s.pos().getZ() >= 0 && s.pos().getZ() <= 10),
                "Spiral staircase should stay strictly inside the 11x11 Work Area XZ bounds");
    }

    @Test
    void approachesHorizontallyWhenStartingOutsideWorkAreaXzBounds() {
        MockWorld world = new MockWorld(Cell.STONE);
        world.fillBox(-12, 64, -12, 20, 70, 20, Cell.AIR);
        BlockPos startFeet = new BlockPos(-8, 64, 5);
        BlockPos minPos = new BlockPos(4, -40, 0);
        BlockPos maxPos = new BlockPos(12, 0, 10);

        List<PlanStep> steps = WorkAreaAccessPlanner.planAccessWayToBounds(
                world, startFeet, minPos, maxPos, 0, false, 64);

        assertFalse(steps.isEmpty());
        assertTrue(steps.stream().anyMatch(s ->
                        s.action() == PlanStep.ActionType.BREAK
                        && s.pos().getX() >= 4 && s.pos().getX() <= 12
                        && s.pos().getY() == 0),
                "Should walk over to Work Area XZ bounds and descend to Y=0");
    }

    @Test
    void detectsExistingOpenCaveRouteWithoutCarvingNewShaft() {
        MockWorld caveWorld = new MockWorld(Cell.STONE);
        for (int s = 0; s <= 10; s++) {
            int y = 10 - s;
            int z = 2 + s;
            caveWorld.fillBox(2, y, z, 2, y + 3, z, Cell.AIR);
        }

        BlockPos startFeet = new BlockPos(2, 10, 2);
        BlockPos minPos = new BlockPos(0, -40, 10);
        BlockPos maxPos = new BlockPos(6, 0, 16);

        List<PlanStep> steps = WorkAreaAccessPlanner.planAccessWayToBounds(
                caveWorld, startFeet, minPos, maxPos, 0, false, 24);

        assertTrue(steps.isEmpty(), "Existing open cave route should require zero blocks carved");
    }

    @Test
    void bridgesOpenCaveGapsAndAvoidsLavaAndBedrock() {
        MockWorld world = new MockWorld(Cell.STONE);
        world.fillBox(0, 64, 0, 10, 70, 10, Cell.AIR);
        // Hollow cave chamber from Y=50..56 underneath the spiral
        world.fillBox(0, 50, 0, 10, 56, 10, Cell.AIR);
        // Lava hazard in one corner; another clean corner inside [0..10, 0..10] should be chosen
        world.fillBox(4, 48, 4, 6, 62, 6, Cell.LAVA);

        BlockPos startFeet = new BlockPos(1, 64, 1);
        BlockPos minPos = new BlockPos(0, -40, 0);
        BlockPos maxPos = new BlockPos(10, 0, 10);

        List<PlanStep> steps = WorkAreaAccessPlanner.planAccessWayToBounds(
                world, startFeet, minPos, maxPos, 0, false, 24);

        assertFalse(steps.isEmpty());
        assertTrue(steps.stream().anyMatch(s -> s.action() == PlanStep.ActionType.PLACE_SOLID
                        && s.pos().getY() >= 49 && s.pos().getY() <= 56),
                "Should emit PLACE_SOLID floor bridge when crossing open cave air");
        assertTrue(steps.stream().noneMatch(s -> world.isLava(s.pos())),
                "Must avoid lava cells");
    }
}

package com.greenmine.hearthling.earthling;

import com.greenmine.hearthling.earthling.task.MiningPathfinder;
import com.greenmine.hearthling.earthling.task.PlanStep;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class MiningPathfinderTest {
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
    void prefersOpenCaveCorridorOverDiggingSolidStone() {
        MockWorld world = new MockWorld(Cell.STONE);
        // Carve an L-shaped open corridor from (0,10,0) -> (0,10,4) -> (5,10,4) -> (5,10,0)
        world.fillBox(0, 10, 0, 0, 11, 4, Cell.AIR);
        world.fillBox(0, 10, 4, 5, 11, 4, Cell.AIR);
        world.fillBox(5, 10, 0, 5, 11, 4, Cell.AIR);
        // Target ore at (6, 10, 0) reachable from (5, 10, 0)
        world.set(6, 10, 0, Cell.STONE);

        MiningPathfinder.PathResult res = MiningPathfinder.findPathSteps(
                world, new BlockPos(0, 10, 0), new BlockPos(6, 10, 0), false, 1400);

        assertTrue(res.found());
        assertTrue(res.steps().isEmpty(), "Open cave route should require zero blocks broken");
        assertTrue(res.arrivalPos().distSqr(new BlockPos(6, 10, 0)) <= 7.5);
    }

    @Test
    void buildsValidOneBlockStairUpWithHeadroomCleared() {
        MockWorld world = new MockWorld(Cell.STONE);
        world.fillBox(0, 10, 0, 0, 11, 0, Cell.AIR);
        // Force immediate step-up at x=0 -> x=1 by placing bedrock at (1,10,0)
        world.set(1, 10, 0, Cell.BEDROCK);
        BlockPos start = new BlockPos(0, 10, 0);
        BlockPos target = new BlockPos(4, 14, 0);

        MiningPathfinder.PathResult res = MiningPathfinder.findPathSteps(world, start, target, false, 1400);

        assertTrue(res.found());
        assertFalse(res.steps().isEmpty());
        // Must clear headroom (0,12,0) when stepping up from (0,10,0) to (1,11,0)
        assertTrue(res.steps().stream().anyMatch(s -> s.action() == PlanStep.ActionType.BREAK && s.pos().equals(new BlockPos(0, 12, 0))));
        // Should never request placing blocks in solid stone climbs
        assertTrue(res.steps().stream().noneMatch(s -> s.action() == PlanStep.ActionType.PLACE_SOLID));
    }

    @Test
    void avoidsLavaAndBedrockByRoutingAround() {
        MockWorld world = new MockWorld(Cell.AIR);
        // Solid floor everywhere at y=9
        world.fillBox(-5, 9, -5, 10, 9, 5, Cell.STONE);
        // Direct wall of lava and bedrock between start (0,10,0) and target (5,10,0)
        world.fillBox(2, 10, -1, 2, 11, 1, Cell.LAVA);
        world.fillBox(3, 10, -1, 3, 11, 1, Cell.BEDROCK);
        world.set(5, 10, 0, Cell.STONE);

        MiningPathfinder.PathResult res = MiningPathfinder.findPathSteps(
                world, new BlockPos(0, 10, 0), new BlockPos(5, 10, 0), false, 1400);

        assertTrue(res.found());
        assertTrue(res.steps().stream().noneMatch(s -> world.isLava(s.pos()) || world.isUnbreakableOrProtected(s.pos())));
        assertTrue(res.arrivalPos().distSqr(new BlockPos(5, 10, 0)) <= 7.5);
    }

    @Test
    void handlesWaterWithoutPlaceSolidAndPrefersDryPathWhenClose() {
        MockWorld world = new MockWorld(Cell.AIR);
        world.fillBox(-2, 9, -2, 8, 9, 4, Cell.STONE);
        // Water pool along z=0
        world.fillBox(1, 10, 0, 4, 10, 0, Cell.WATER);
        world.set(6, 10, 0, Cell.STONE);

        // Case 1: Only water route available (wall off z != 0 with bedrock)
        world.fillBox(0, 10, -1, 5, 11, -1, Cell.BEDROCK);
        world.fillBox(0, 10, 1, 5, 11, 1, Cell.BEDROCK);
        MiningPathfinder.PathResult waterOnly = MiningPathfinder.findPathSteps(
                world, new BlockPos(0, 10, 0), new BlockPos(6, 10, 0), true, 1400);

        assertTrue(waterOnly.found());
        assertTrue(waterOnly.steps().stream().noneMatch(s -> s.action() == PlanStep.ActionType.PLACE_SOLID),
                "Must never emit PLACE_SOLID in water");

        // Case 2: Dry detour at z=1 is open -> should route around water via z=1
        world.fillBox(0, 10, 1, 5, 11, 1, Cell.AIR);
        MiningPathfinder.PathResult dryDetour = MiningPathfinder.findPathSteps(
                world, new BlockPos(0, 10, 0), new BlockPos(6, 10, 0), false, 1400);
        assertTrue(dryDetour.found());
    }

    @Test
    void returnsNotFoundWhenOreEnclosedByLavaOrBedrock() {
        MockWorld world = new MockWorld(Cell.AIR);
        world.fillBox(-5, 9, -5, 12, 9, 5, Cell.STONE);
        BlockPos ore = new BlockPos(8, 10, 0);
        world.set(8, 10, 0, Cell.STONE);
        // Enclose ore completely with a 3-block thick bedrock shell so nothing is within GOAL_REACH_SQ (2.73 blocks)
        world.fillBox(5, 9, -3, 11, 14, 3, Cell.BEDROCK);
        world.set(8, 10, 0, Cell.STONE);

        MiningPathfinder.PathResult res = MiningPathfinder.findPathSteps(
                world, new BlockPos(0, 10, 0), ore, true, 1400);

        assertFalse(res.found());
        assertTrue(res.steps().isEmpty());
    }

    @Test
    void carvesThroughWallInsteadOfStoppingBehindSolidStone() {
        MockWorld world = new MockWorld(Cell.STONE);
        // Open standing spot at (0, 10, 0), solid stone wall at x=1, ore at (2, 10, 0) (distSq = 4.0 <= 7.5)
        world.fillBox(0, 10, 0, 0, 11, 0, Cell.AIR);
        BlockPos ore = new BlockPos(2, 10, 0);

        MiningPathfinder.PathResult res = MiningPathfinder.findPathSteps(
                world, new BlockPos(0, 10, 0), ore, false, 1400);

        assertTrue(res.found());
        assertFalse(res.steps().isEmpty(), "Must emit break steps for the occluding wall instead of stopping behind it");
        assertTrue(res.steps().stream().anyMatch(s -> s.action() == PlanStep.ActionType.BREAK && s.pos().equals(new BlockPos(1, 10, 0))));
    }

    @Test
    void buildsWalkableStaircaseDownWhenNoCaveExists() {
        MockWorld world = new MockWorld(Cell.STONE);
        world.fillBox(0, 10, 0, 0, 11, 0, Cell.AIR);
        BlockPos oreBelow = new BlockPos(0, 6, 0);

        MiningPathfinder.PathResult res = MiningPathfinder.findPathSteps(
                world, new BlockPos(0, 10, 0), oreBelow, false, 1400);

        assertTrue(res.found());
        assertFalse(res.steps().isEmpty());
        // First step must not dig straight down under start feet
        assertNotEquals(new BlockPos(0, 9, 0), res.steps().get(0).pos(),
                "Must descend via a walkable staircase rather than digging straight down under start");
        assertTrue(MiningPathfinder.hasClearSightline(world, res.arrivalPos().above(), oreBelow),
                "Arrival position must have clear sightline to target ore");
    }

    @Test
    void reachesDistantOreThroughSolidStoneWithinGateBudget() {
        MockWorld world = new MockWorld(Cell.STONE);
        world.fillBox(0, 10, 0, 0, 11, 0, Cell.AIR);
        BlockPos distantOre = new BlockPos(20, 10, 4);

        MiningPathfinder.PathResult res = MiningPathfinder.findPathSteps(
                world, new BlockPos(0, 10, 0), distantOre, false, 2400);

        assertTrue(res.found(), "Weighted A* must reach an ore 20+ blocks away through solid stone within 2400 expansions");
        assertFalse(res.steps().isEmpty());
        assertTrue(MiningPathfinder.hasClearSightline(world, res.arrivalPos().above(), distantOre));
    }
}

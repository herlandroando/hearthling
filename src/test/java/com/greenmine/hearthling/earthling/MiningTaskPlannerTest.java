package com.greenmine.hearthling.earthling;

import com.greenmine.hearthling.earthling.task.EarthlingTaskMode;
import com.greenmine.hearthling.earthling.task.MiningTaskPlanner;
import com.greenmine.hearthling.earthling.task.PlanStep;
import com.greenmine.hearthling.earthling.task.TaskSettings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MiningTaskPlannerTest {
    @Test
    void quarryPlansTopDownWithExactDimensions() {
        List<PlanStep> steps = MiningTaskPlanner.planQuarry(new BlockPos(0, 60, 0), Direction.NORTH, 3, 2, 4);
        assertEquals(24, steps.size());
        // Top layer y=61 comes before bottom layer y=60
        assertEquals(61, steps.get(0).pos().getY());
        assertEquals(60, steps.get(steps.size() - 1).pos().getY());

        // Consecutive steps within the same Y layer are adjacent (serpentine traversal)
        for (int i = 1; i < steps.size(); i++) {
            BlockPos prev = steps.get(i - 1).pos();
            BlockPos cur = steps.get(i).pos();
            if (prev.getY() == cur.getY()) {
                int manhattan = Math.abs(prev.getX() - cur.getX()) + Math.abs(prev.getZ() - cur.getZ());
                assertEquals(1, manhattan, "Quarry steps within a layer should be adjacent");
            }
        }
    }

    @Test
    void taskSettingsNbtRoundTripPreservesAllFields() {
        TaskSettings original = new TaskSettings();
        original.setMode(EarthlingTaskMode.MAKE_STAIR);
        original.setTaskRunning(true);
        original.setStairDirection(TaskSettings.StairDirection.UP);
        original.setStairWidth(2);
        original.setUseTargetY(true);
        original.setStairTargetY(120);
        original.setXrayTargetRules(List.of("block:minecraft:diamond_ore", "tag:forge:ores"));
        original.setDropIfNoChest(true);
        original.setHarvestFilterEnabled(true);
        original.setHarvestFilterRules(List.of("block:minecraft:iron_ore", "item:minecraft:raw_iron", "tag:forge:ores"));
        original.setBuildBlockId("minecraft:dirt");
        original.setBuildRoomSolid(true);

        CompoundTag tag = original.toTag();
        TaskSettings restored = new TaskSettings();
        restored.fromTag(tag);

        assertEquals(EarthlingTaskMode.MAKE_STAIR, restored.getMode());
        assertTrue(restored.isTaskRunning());
        assertEquals(TaskSettings.StairDirection.UP, restored.getStairDirection());
        assertEquals(2, restored.getStairWidth());
        assertTrue(restored.isUseTargetY());
        assertEquals(120, restored.getStairTargetY());
        assertEquals(List.of("block:minecraft:diamond_ore", "tag:forge:ores"), restored.getXrayTargetRules());
        assertTrue(restored.isDropIfNoChest());
        assertTrue(restored.isHarvestFilterEnabled());
        assertEquals(List.of("block:minecraft:iron_ore", "item:minecraft:raw_iron", "tag:forge:ores"), restored.getHarvestFilterRules());
        assertEquals("minecraft:dirt", restored.getBuildBlockId());
        assertTrue(restored.isBuildRoomSolid());
    }

    @Test
    void resolvesEquivalentDeepslateOrePairsForTargetVein() {
        List<String> fromIron = MiningTaskPlanner.getEquivalentVeinBlockIds("minecraft:iron_ore");
        assertTrue(fromIron.contains("minecraft:iron_ore"));
        assertTrue(fromIron.contains("minecraft:deepslate_iron_ore"));

        List<String> fromDeepslate = MiningTaskPlanner.getEquivalentVeinBlockIds("minecraft:deepslate_gold_ore");
        assertTrue(fromDeepslate.contains("minecraft:deepslate_gold_ore"));
        assertTrue(fromDeepslate.contains("minecraft:gold_ore"));

        List<String> nonOre = MiningTaskPlanner.getEquivalentVeinBlockIds("minecraft:stone");
        assertEquals(List.of("minecraft:stone"), nonOre);
    }

    @Test
    void detectsExposedCaveCeilingOresForGolemLift() {
        BlockPos entityPos = new BlockPos(10, 40, 10);
        BlockPos ceilingOre = new BlockPos(13, 46, 11);
        assertTrue(MiningTaskPlanner.isOpenAirCaveCandidate(entityPos, ceilingOre, true, true));
    }

    @Test
    void rejectsSolidBuriedOrTooDistantOresFromOpenAirShortcut() {
        BlockPos entityPos = new BlockPos(10, 40, 10);
        BlockPos buriedOre = new BlockPos(13, 46, 11);
        assertFalse(MiningTaskPlanner.isOpenAirCaveCandidate(entityPos, buriedOre, false, false));

        BlockPos farOre = new BlockPos(25, 45, 10);
        assertFalse(MiningTaskPlanner.isOpenAirCaveCandidate(entityPos, farOre, true, true));
    }

    @Test
    void planBoxNextBatchCoversFullHeightWithoutTruncatingAt24Blocks() {
        BlockPos minPos = new BlockPos(0, -40, 0);
        BlockPos maxPos = new BlockPos(2, 0, 2);
        List<PlanStep> batch = MiningTaskPlanner.planBoxNextBatch(null, minPos, maxPos);

        // Null-level fallback starts at maxY=0 down to -23 (24 layers * 3 * 3 = 216)
        assertEquals(24 * 3 * 3, batch.size());
        assertEquals(0, batch.get(0).pos().getY());
        assertEquals(-23, batch.get(batch.size() - 1).pos().getY());
    }
}

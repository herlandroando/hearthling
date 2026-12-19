package com.greenmine.hearthling.earthling;

import com.greenmine.hearthling.earthling.sim.FishingPlanner;
import com.greenmine.hearthling.settlement.FishingLootFilter;
import com.greenmine.hearthling.settlement.FishingLootFilter.CatchCategory;
import com.greenmine.hearthling.settlement.WorkArea;
import com.greenmine.hearthling.settlement.WorkAreaType;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class FishingPlannerTest {
    @Test
    void openWaterRequiresFull5x4x5ClearVolume() {
        BlockPos bobber = new BlockPos(10, 62, 10);
        Set<BlockPos> blocked = new HashSet<>();

        // All clear 5x4x5 lake
        assertTrue(FishingPlanner.isOpenWaterVolume(
                bobber,
                p -> p.getY() <= 62,
                p -> !blocked.contains(p)
        ));

        // Shallow 1-block-deep pond fails open-water check
        assertFalse(FishingPlanner.isOpenWaterVolume(
                bobber,
                p -> p.getY() == 62,
                p -> !blocked.contains(p)
        ));

        // Overhanging block 2 above surface fails open-water check
        blocked.add(new BlockPos(12, 64, 12));
        assertFalse(FishingPlanner.isOpenWaterVolume(
                bobber,
                p -> p.getY() <= 62,
                p -> !blocked.contains(p)
        ));
    }

    @Test
    void spotScoringPrefersOpenWaterAndInsideZone() {
        double openInside = FishingPlanner.scoreFishingSpot(9.0, true, true, 8);
        double openOutside = FishingPlanner.scoreFishingSpot(9.0, false, true, 8);
        double closedInside = FishingPlanner.scoreFishingSpot(1.0, true, false, 3);

        assertTrue(openInside > openOutside);
        assertTrue(openOutside > closedInside);
    }

    @Test
    void biteTimerScalesWithLureHasteRainAndSky() {
        int base = FishingPlanner.computeBiteTicks(0, 1.0F, false, true, 0.5);
        int withLure3 = FishingPlanner.computeBiteTicks(3, 1.0F, false, true, 0.5);
        int withHaste = FishingPlanner.computeBiteTicks(0, 1.8F, false, true, 0.5);
        int withRain = FishingPlanner.computeBiteTicks(0, 1.0F, true, true, 0.5);
        int covered = FishingPlanner.computeBiteTicks(0, 1.0F, false, false, 0.5);

        assertTrue(withLure3 < base);
        assertTrue(withHaste < base);
        assertTrue(withRain < base);
        assertTrue(covered > base);
        assertTrue(FishingPlanner.computeBiteTicks(5, 3.0F, true, true, 0.0) >= 35);
    }

    @Test
    void luckAndLootPoolGateTreasureToOpenWater() {
        float baseLuck = FishingPlanner.computeFishingLuck(0, 0.0, false);
        float buffedLuck = FishingPlanner.computeFishingLuck(3, 1.0, true);
        assertEquals(0.0F, baseLuck);
        assertEquals(4.0F, buffedLuck);

        // Enclosed water never selects TREASURE even at roll 0.0
        assertNotEquals(CatchCategory.TREASURE, FishingPlanner.selectLootPool(false, buffedLuck, 0.0));
        // Open water at roll 0.0 selects TREASURE
        assertEquals(CatchCategory.TREASURE, FishingPlanner.selectLootPool(true, buffedLuck, 0.0));
    }

    @Test
    void fishingLootFilterClassifiesAndFiltersCatches() {
        assertEquals(CatchCategory.FISH, FishingLootFilter.classifyCatchByFacts("minecraft:cod", false, true));
        assertEquals(CatchCategory.FISH, FishingLootFilter.classifyCatchByFacts("minecraft:pufferfish", false, true));
        assertEquals(CatchCategory.TREASURE, FishingLootFilter.classifyCatchByFacts("minecraft:nautilus_shell", false, false));
        assertEquals(CatchCategory.TREASURE, FishingLootFilter.classifyCatchByFacts("minecraft:enchanted_book", true, false));
        assertEquals(CatchCategory.JUNK, FishingLootFilter.classifyCatchByFacts("minecraft:lily_pad", false, false));
        assertEquals(CatchCategory.JUNK, FishingLootFilter.classifyCatchByFacts("minecraft:rotten_flesh", false, true));

        assertTrue(FishingLootFilter.ALL.allowsCategory(CatchCategory.JUNK));
        assertFalse(FishingLootFilter.FISH_AND_TREASURE.allowsCategory(CatchCategory.JUNK));
        assertTrue(FishingLootFilter.FISH_AND_TREASURE.allowsCategory(CatchCategory.TREASURE));
        assertFalse(FishingLootFilter.FISH_ONLY.allowsCategory(CatchCategory.TREASURE));
        assertTrue(FishingLootFilter.FISH_ONLY.allowsCategory(CatchCategory.FISH));
    }

    @Test
    void workAreaRoundTripsFishingTypeAndFilter() {
        WorkArea area = new WorkArea(
                UUID.randomUUID(),
                "Fishing Zone",
                WorkAreaType.FISHING,
                "minecraft:overworld",
                new BlockPos(0, 62, 0),
                new BlockPos(12, 65, 12)
        );
        area.setFishingLootFilter(FishingLootFilter.FISH_AND_TREASURE);

        WorkArea loaded = WorkArea.fromNbt(area.toNbt());
        assertEquals(WorkAreaType.FISHING, loaded.getType());
        assertEquals(FishingLootFilter.FISH_AND_TREASURE, loaded.getFishingLootFilter());
    }
}

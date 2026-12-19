package com.greenmine.hearthling.earthling;

import com.greenmine.hearthling.earthling.sim.StoragePlanner;
import com.greenmine.hearthling.earthling.sim.StoragePlanner.ChestDescriptor;
import com.greenmine.hearthling.earthling.sim.StoragePlanner.ChestRole;
import com.greenmine.hearthling.earthling.sim.StoragePlanner.ConsolidationMove;
import com.greenmine.hearthling.earthling.sim.StoragePlanner.StorageCategory;
import com.greenmine.hearthling.settlement.WorkAreaType;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class StoragePlannerTest {

    @Test
    void categorizesCommonItemsByFactsAndId() {
        assertEquals(StorageCategory.ORES_MINERALS,
                StoragePlanner.categorizeByItemId("minecraft:raw_iron", false, false, false));
        assertEquals(StorageCategory.ORES_MINERALS,
                StoragePlanner.categorizeByItemId("minecraft:diamond", false, false, false));
        assertEquals(StorageCategory.CROPS_FOOD,
                StoragePlanner.categorizeByItemId("minecraft:wheat_seeds", false, false, false));
        assertEquals(StorageCategory.CROPS_FOOD,
                StoragePlanner.categorizeByItemId("minecraft:cooked_beef", true, false, false));
        assertEquals(StorageCategory.WOOD_NATURE,
                StoragePlanner.categorizeByItemId("minecraft:oak_log", false, false, true));
        assertEquals(StorageCategory.STONE_BLOCKS,
                StoragePlanner.categorizeByItemId("minecraft:cobblestone", false, false, true));
        assertEquals(StorageCategory.MOB_LOOT,
                StoragePlanner.categorizeByItemId("minecraft:bone", false, false, false));
        assertEquals(StorageCategory.REDSTONE_UTILITY,
                StoragePlanner.categorizeByItemId("minecraft:redstone", false, false, false));
        assertEquals(StorageCategory.TOOLS_GEAR,
                StoragePlanner.categorizeByItemId("minecraft:iron_pickaxe", false, true, false));
    }

    @Test
    void classifiesInputAndOverflowChestNames() {
        assertTrue(StoragePlanner.isInputChestName("Input Chest"));
        assertTrue(StoragePlanner.isInputChestName("Drop-Off"));
        assertTrue(StoragePlanner.isInputChestName("Mining Dump"));
        assertFalse(StoragePlanner.isInputChestName("Ore Storage"));

        assertTrue(StoragePlanner.isOverflowChestName("Overflow"));
        assertTrue(StoragePlanner.isOverflowChestName("Misc Bin"));

        assertEquals(ChestRole.INPUT, StoragePlanner.classifyChestRole(true, false, "Stone"));
        assertEquals(ChestRole.INPUT, StoragePlanner.classifyChestRole(false, true, "Farm Chest"));
        assertEquals(ChestRole.INPUT, StoragePlanner.classifyChestRole(false, false, "Inbox"));
        assertEquals(ChestRole.OVERFLOW, StoragePlanner.classifyChestRole(false, false, "Overflow"));
        assertEquals(ChestRole.STORAGE, StoragePlanner.classifyChestRole(false, false, "Ores"));
    }

    @Test
    void protectsEssentialSuppliesPerWorkArea() {
        assertTrue(StoragePlanner.isProtectedSupplyByFacts(
                WorkAreaType.FARM, "minecraft:wheat_seeds", false, true, false, false, false, false, false));
        assertFalse(StoragePlanner.isProtectedSupplyByFacts(
                WorkAreaType.FARM, "minecraft:wheat", false, false, false, false, false, false, false));

        assertTrue(StoragePlanner.isProtectedSupplyByFacts(
                WorkAreaType.FORESTRY, "minecraft:oak_sapling", false, false, true, false, false, false, false));
        assertFalse(StoragePlanner.isProtectedSupplyByFacts(
                WorkAreaType.FORESTRY, "minecraft:oak_log", false, false, false, false, false, false, true));

        assertTrue(StoragePlanner.isProtectedSupplyByFacts(
                WorkAreaType.COOK, "minecraft:coal", false, false, false, true, false, false, false));
        assertTrue(StoragePlanner.isProtectedSupplyByFacts(
                WorkAreaType.COOK, "minecraft:beef", false, false, false, false, true, false, false));
        assertFalse(StoragePlanner.isProtectedSupplyByFacts(
                WorkAreaType.COOK, "minecraft:raw_iron", false, false, false, false, false, false, false));
        assertFalse(StoragePlanner.isProtectedSupplyByFacts(
                WorkAreaType.COOK, "minecraft:cooked_beef", false, false, false, false, true, false, false));

        assertTrue(StoragePlanner.isProtectedSupplyByFacts(
                WorkAreaType.BLACKSMITH, "minecraft:raw_iron", false, false, false, false, false, false, false));
        assertTrue(StoragePlanner.isProtectedSupplyByFacts(
                WorkAreaType.BLACKSMITH, "minecraft:coal", false, false, false, true, false, false, false));
        assertFalse(StoragePlanner.isProtectedSupplyByFacts(
                WorkAreaType.BLACKSMITH, "minecraft:beef", false, false, false, false, true, false, false));

        assertTrue(StoragePlanner.isProtectedSupplyByFacts(
                WorkAreaType.BARN, "minecraft:bucket", false, false, false, false, false, false, false));
        assertFalse(StoragePlanner.isProtectedSupplyByFacts(
                WorkAreaType.BARN, "minecraft:leather", false, false, false, false, false, false, false));

        assertTrue(StoragePlanner.isProtectedSupplyByFacts(
                WorkAreaType.BUILDING, "minecraft:torch", false, false, false, false, false, true, false));
        assertTrue(StoragePlanner.isProtectedSupplyByFacts(
                WorkAreaType.BUILDING, "minecraft:cobblestone", false, false, false, false, false, false, true));

        assertTrue(StoragePlanner.isProtectedSupplyByFacts(
                WorkAreaType.SHRINE, "minecraft:copper_ingot", false, false, false, false, false, false, false));
        assertTrue(StoragePlanner.isProtectedSupplyByFacts(
                WorkAreaType.SHRINE, "minecraft:amethyst_shard", false, false, false, false, false, false, false));
        assertFalse(StoragePlanner.isProtectedSupplyByFacts(
                WorkAreaType.SHRINE, "minecraft:rotten_flesh", false, false, false, false, false, false, false));
    }

    @Test
    void destinationCascadeFollowsExactPriorityOrder() {
        BlockPos inputPos = new BlockPos(0, 64, 0);
        BlockPos overflowPos = new BlockPos(1, 64, 0);
        BlockPos emptyPos = new BlockPos(2, 64, 0);
        BlockPos nonEmptyOtherPos = new BlockPos(3, 64, 0);
        BlockPos categoryPos = new BlockPos(4, 64, 0);
        BlockPos sameItemPos = new BlockPos(5, 64, 0);
        BlockPos framedPos = new BlockPos(6, 64, 0);

        ChestDescriptor input = new ChestDescriptor(inputPos, ChestRole.INPUT, Set.of(), Set.of(), Map.of(), Map.of(), Set.of(), 20, 1.0);
        ChestDescriptor overflow = new ChestDescriptor(overflowPos, ChestRole.OVERFLOW, Set.of(), Set.of(), Map.of(), Map.of(), Set.of(), 20, 2.0);
        ChestDescriptor empty = new ChestDescriptor(emptyPos, ChestRole.STORAGE, Set.of(), Set.of(), Map.of(), Map.of(), Set.of(), 27, 3.0);
        ChestDescriptor otherNonEmpty = new ChestDescriptor(nonEmptyOtherPos, ChestRole.STORAGE, Set.of(), Set.of(),
                Map.of("minecraft:bone", 5), Map.of(), Set.of(StorageCategory.MOB_LOOT), 20, 4.0);
        ChestDescriptor category = new ChestDescriptor(categoryPos, ChestRole.STORAGE, Set.of(), Set.of(),
                Map.of("minecraft:gold_ingot", 12), Map.of(), Set.of(StorageCategory.ORES_MINERALS), 20, 5.0);
        ChestDescriptor sameItem = new ChestDescriptor(sameItemPos, ChestRole.STORAGE, Set.of(), Set.of(),
                Map.of("minecraft:iron_ingot", 8), Map.of("minecraft:iron_ingot", 1), Set.of(StorageCategory.ORES_MINERALS), 20, 6.0);
        ChestDescriptor framed = new ChestDescriptor(framedPos, ChestRole.STORAGE, Set.of("minecraft:iron_ingot"), Set.of(StorageCategory.ORES_MINERALS),
                Map.of(), Map.of(), Set.of(), 27, 7.0);

        // Framed wins over everything
        ChestDescriptor best1 = StoragePlanner.selectBestDestinationChest(
                List.of(input, overflow, empty, otherNonEmpty, category, sameItem, framed),
                "minecraft:iron_ingot", StorageCategory.ORES_MINERALS, null);
        assertEquals(framedPos, best1.pos());

        // Without framed, sameItem wins
        ChestDescriptor best2 = StoragePlanner.selectBestDestinationChest(
                List.of(input, overflow, empty, otherNonEmpty, category, sameItem),
                "minecraft:iron_ingot", StorageCategory.ORES_MINERALS, null);
        assertEquals(sameItemPos, best2.pos());

        // Without sameItem, category match wins
        ChestDescriptor best3 = StoragePlanner.selectBestDestinationChest(
                List.of(input, overflow, empty, otherNonEmpty, category),
                "minecraft:iron_ingot", StorageCategory.ORES_MINERALS, null);
        assertEquals(categoryPos, best3.pos());

        // Without category match, non-empty beats empty, and empty beats overflow
        ChestDescriptor best4 = StoragePlanner.selectBestDestinationChest(
                List.of(input, overflow, empty, otherNonEmpty),
                "minecraft:iron_ingot", StorageCategory.ORES_MINERALS, null);
        assertEquals(nonEmptyOtherPos, best4.pos());

        ChestDescriptor best5 = StoragePlanner.selectBestDestinationChest(
                List.of(input, overflow, empty),
                "minecraft:iron_ingot", StorageCategory.ORES_MINERALS, null);
        assertEquals(emptyPos, best5.pos());

        ChestDescriptor best6 = StoragePlanner.selectBestDestinationChest(
                List.of(input, overflow),
                "minecraft:iron_ingot", StorageCategory.ORES_MINERALS, null);
        assertEquals(overflowPos, best6.pos());
    }

    @Test
    void consolidationMergesSplitStacksAndNeverPingPongs() {
        BlockPos chestA = new BlockPos(0, 64, 0);
        BlockPos chestB = new BlockPos(2, 64, 0);

        // Chest A has 40 cobblestone (partial), Chest B has 12 cobblestone (partial)
        ChestDescriptor a = new ChestDescriptor(chestA, ChestRole.STORAGE, Set.of(), Set.of(),
                Map.of("minecraft:cobblestone", 40), Map.of("minecraft:cobblestone", 1), Set.of(StorageCategory.STONE_BLOCKS), 10, 1.0);
        ChestDescriptor b = new ChestDescriptor(chestB, ChestRole.STORAGE, Set.of(), Set.of(),
                Map.of("minecraft:cobblestone", 12), Map.of("minecraft:cobblestone", 1), Set.of(StorageCategory.STONE_BLOCKS), 10, 4.0);

        ConsolidationMove move = StoragePlanner.findConsolidationMove(
                List.of(a, b),
                Map.of("minecraft:cobblestone", StorageCategory.STONE_BLOCKS));
        assertNotNull(move);
        assertEquals(chestB, move.sourcePos());
        assertEquals(chestA, move.targetPos());

        // Once merged into chestA (full/single partial), no more move is produced
        ChestDescriptor mergedA = new ChestDescriptor(chestA, ChestRole.STORAGE, Set.of(), Set.of(),
                Map.of("minecraft:cobblestone", 52), Map.of("minecraft:cobblestone", 1), Set.of(StorageCategory.STONE_BLOCKS), 10, 1.0);
        ChestDescriptor emptyB = new ChestDescriptor(chestB, ChestRole.STORAGE, Set.of(), Set.of(),
                Map.of(), Map.of(), Set.of(), 27, 4.0);

        assertNull(StoragePlanner.findConsolidationMove(
                List.of(mergedA, emptyB),
                Map.of("minecraft:cobblestone", StorageCategory.STONE_BLOCKS)));
    }

    @Test
    void fishingAreaProtectsRodsWhileReleasingCaughtFish() {
        assertTrue(StoragePlanner.isProtectedSupplyByFacts(
                com.greenmine.hearthling.settlement.WorkAreaType.FISHING,
                "minecraft:fishing_rod", false, false, false, false, false, false, false));
        assertFalse(StoragePlanner.isProtectedSupplyByFacts(
                com.greenmine.hearthling.settlement.WorkAreaType.FISHING,
                "minecraft:cod", true, false, false, false, true, false, false));
        assertTrue(StoragePlanner.isProtectedSupplyByFacts(
                com.greenmine.hearthling.settlement.WorkAreaType.COOK,
                "minecraft:cod", true, false, false, false, true, false, false));
    }
}

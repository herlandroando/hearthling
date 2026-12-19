package com.greenmine.hearthling.earthling;

import com.greenmine.hearthling.earthling.sim.StoragePlanner;
import com.greenmine.hearthling.entity.EarthlingInventory;
import com.greenmine.hearthling.settlement.WorkAreaType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class StorageContainerAndOverflowTest {

    @Test
    void acceptsChestsBarrelsAndShulkerBoxesOnly() {
        assertTrue(EarthlingInventory.isEligibleStorageBlock(
                "minecraft:chest", "ChestBlockEntity", true, true, true));
        assertTrue(EarthlingInventory.isEligibleStorageBlock(
                "minecraft:trapped_chest", "TrappedChestBlockEntity", true, true, true));
        assertTrue(EarthlingInventory.isEligibleStorageBlock(
                "minecraft:barrel", "BarrelBlockEntity", true, true, true));
        assertTrue(EarthlingInventory.isEligibleStorageBlock(
                "minecraft:shulker_box", "ShulkerBoxBlockEntity", true, true, true));
        assertTrue(EarthlingInventory.isEligibleStorageBlock(
                "ironchest:gold_chest", "GenericIronChestBlockEntity", false, true, true));
        assertTrue(EarthlingInventory.isEligibleStorageBlock(
                "sophisticatedstorage:oak_barrel", "StorageBarrelBlockEntity", false, true, true));
    }

    @Test
    void rejectsCuttingBoardsCraftingStationsAndWorkstations() {
        // Modded Cutting Board with IItemHandler
        assertFalse(EarthlingInventory.isEligibleStorageBlock(
                "farmersdelight:cutting_board", "CuttingBoardBlockEntity", false, false, true));
        assertFalse(EarthlingInventory.isEligibleStorageBlock(
                "farmersdelight:cutting_board", "CuttingBoardBlockEntity", false, true, true));

        // Crafting stations & vanilla crafter
        assertFalse(EarthlingInventory.isEligibleStorageBlock(
                "minecraft:crafter", "CrafterBlockEntity", false, false, true));
        assertFalse(EarthlingInventory.isEligibleStorageBlock(
                "tconstruct:crafting_station", "CraftingStationBlockEntity", false, true, true));
        assertFalse(EarthlingInventory.isEligibleStorageBlock(
                "some_mod:oak_workbench", "WorkbenchBlockEntity", false, true, true));

        // Cooking & processing blocks
        assertFalse(EarthlingInventory.isEligibleStorageBlock(
                "farmersdelight:cooking_pot", "CookingPotBlockEntity", false, false, true));
        assertFalse(EarthlingInventory.isEligibleStorageBlock(
                "farmersdelight:skillet", "SkilletBlockEntity", false, false, true));
        assertFalse(EarthlingInventory.isEligibleStorageBlock(
                "farmersdelight:stove", "StoveBlockEntity", false, false, true));
        assertFalse(EarthlingInventory.isEligibleStorageBlock(
                "create:depot", "DepotBlockEntity", false, false, true));
        assertFalse(EarthlingInventory.isEligibleStorageBlock(
                "create:basin", "BasinBlockEntity", false, false, true));

        // Blocks without Container or IItemHandler
        assertFalse(EarthlingInventory.isEligibleStorageBlock(
                "minecraft:ender_chest", "EnderChestBlockEntity", false, true, false));
        assertFalse(EarthlingInventory.isEligibleStorageBlock(
                "minecraft:crafting_table", "", false, false, false));
    }

    @Test
    void storageZoneInteriorLinkedChestIsNotForcedToInput() {
        assertFalse(StoragePlanner.shouldTreatLinkedChestAsInput(WorkAreaType.STORAGE, true, true));
        assertTrue(StoragePlanner.shouldTreatLinkedChestAsInput(WorkAreaType.STORAGE, false, true));
        assertTrue(StoragePlanner.shouldTreatLinkedChestAsInput(null, false, true));
        assertFalse(StoragePlanner.shouldTreatLinkedChestAsInput(WorkAreaType.STORAGE, false, false));
    }
}

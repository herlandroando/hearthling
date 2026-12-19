package com.greenmine.hearthling.settlement;

import com.greenmine.hearthling.block.WorkStationBlock;
import com.greenmine.hearthling.client.render.WorkStationRenderer;
import com.greenmine.hearthling.earthling.sim.BlacksmithTemperingLogic;
import com.greenmine.hearthling.earthling.sim.FarmerCompostLogic;
import com.greenmine.hearthling.earthling.sim.LivestockController;
import com.greenmine.hearthling.earthling.sim.StoragePlanner;
import com.greenmine.hearthling.earthling.task.ToolSaverMode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class WorkStationReworkTest {

    @Test
    void stationAnchoredWorkAreaPersistsAndDropsLegacyUnanchoredAreas() {
        UUID owner = UUID.randomUUID();
        PlayerSettlement settlement = new PlayerSettlement(owner);

        // Register a station-anchored Farmer Tool Block outside Bright Aura (allowed!)
        BlockPos stationPos = new BlockPos(500, 64, -300);
        WorkArea farm = settlement.registerStationWorkArea(
                WorkAreaType.FARM, "minecraft:overworld", stationPos, "Farmer Tool Block");
        farm.setBounds(new BlockPos(490, 63, -310), new BlockPos(510, 68, -290));
        farm.setAreaConfigured(true);
        farm.setCompostExcessSeeds(true);
        farm.setMaxSeedReservePerType(128);
        farm.setCompostExcessCrops(true);
        farm.setSmartHydrationEnabled(true);
        farm.setSmartHarvestCapEnabled(true);

        // Also register an Earthling Anvil with tempering config
        BlockPos anvilPos = new BlockPos(520, 64, -300);
        WorkArea smith = settlement.registerStationWorkArea(
                WorkAreaType.BLACKSMITH, "minecraft:overworld", anvilPos, "Earthling Anvil");
        smith.setTemperingEnabled(true);
        smith.setTemperingCatalyst(TemperingCatalyst.AMETHYST);

        // Also register an Inventory Shelf with chest category override
        BlockPos shelfPos = new BlockPos(540, 64, -300);
        WorkArea storage = settlement.registerStationWorkArea(
                WorkAreaType.STORAGE, "minecraft:overworld", shelfPos, "Inventory Shelf");
        storage.setChestCategoryOverride(new BlockPos(541, 64, -300), StoragePlanner.StorageCategory.ORES_MINERALS);

        // Serialize & reload
        CompoundTag saved = settlement.toNbt();
        PlayerSettlement loaded = PlayerSettlement.fromNbt(saved);

        WorkArea loadedFarm = loaded.findWorkAreaByStationPos("minecraft:overworld", stationPos);
        assertNotNull(loadedFarm);
        assertTrue(loadedFarm.isAreaConfigured());
        assertEquals(128, loadedFarm.getMaxSeedReservePerType());
        assertTrue(loadedFarm.isCompostExcessCrops());
        assertTrue(loadedFarm.isSmartHarvestCapEnabled());

        WorkArea loadedSmith = loaded.findWorkAreaByStationPos("minecraft:overworld", anvilPos);
        assertNotNull(loadedSmith);
        assertTrue(loadedSmith.isTemperingEnabled());
        assertEquals(TemperingCatalyst.AMETHYST, loadedSmith.getTemperingCatalyst());

        WorkArea loadedStorage = loaded.findWorkAreaByStationPos("minecraft:overworld", shelfPos);
        assertNotNull(loadedStorage);
        assertEquals(StoragePlanner.StorageCategory.ORES_MINERALS,
                loadedStorage.getChestCategoryOverrides().get(new BlockPos(541, 64, -300)));

        // Delete station removes its 1 bound WorkArea cleanly
        assertTrue(loaded.deleteWorkAreaByStationPos("minecraft:overworld", stationPos));
        assertNull(loaded.findWorkAreaByStationPos("minecraft:overworld", stationPos));
    }

    @Test
    void legacyUnanchoredMapAreasAreDroppedOnReload() {
        UUID owner = UUID.randomUUID();
        PlayerSettlement settlement = new PlayerSettlement(owner);
        settlement.tryPlaceTotem("minecraft:overworld", new BlockPos(0, 64, 0));

        WorkArea legacy = new WorkArea(UUID.randomUUID(), "Old Map Farm", WorkAreaType.FARM,
                "minecraft:overworld", new BlockPos(-5, 63, -5), new BlockPos(5, 67, 5));
        assertTrue(settlement.upsertWorkArea(legacy));

        PlayerSettlement reloaded = PlayerSettlement.fromNbt(settlement.toNbt());
        assertNull(reloaded.getWorkArea(legacy.getId()),
                "Legacy map-created WorkAreas without stationPos must be dropped for a clean reset");
    }

    @Test
    void farmerCompostAndHarvestCapMath() {
        assertEquals(0, FarmerCompostLogic.computeExcessCount(64, 64));
        assertEquals(36, FarmerCompostLogic.computeExcessCount(100, 64));
        assertEquals(0, FarmerCompostLogic.computeExcessCount(20, 64));
        assertTrue(FarmerCompostLogic.shouldPauseHarvestForCap(true, 256, 256));
        assertFalse(FarmerCompostLogic.shouldPauseHarvestForCap(false, 500, 256));
        assertFalse(FarmerCompostLogic.shouldPauseHarvestForCap(true, 100, 256));

        // Empty or at-reserve inventories must not report compost overflow
        assertNull(FarmerCompostLogic.findOverflowCandidate(List.of(), true, 64, true, 256));
        assertNull(FarmerCompostLogic.findOverflowCandidate(
                List.of(new ItemStack(Items.WHEAT_SEEDS, 64), new ItemStack(Items.WHEAT, 64)),
                true, 64, false, 256));

        // Seed overflow above reserve returns candidate; crop overflow respects cap toggle
        FarmerCompostLogic.OverflowCandidate seedExcess = FarmerCompostLogic.findOverflowCandidate(
                List.of(new ItemStack(Items.WHEAT_SEEDS, 50), new ItemStack(Items.WHEAT_SEEDS, 24)),
                true, 64, false, 256);
        assertNotNull(seedExcess);
        assertEquals("minecraft:wheat_seeds", seedExcess.itemId());
        assertEquals(10, seedExcess.excessCount());

        assertNull(FarmerCompostLogic.findOverflowCandidate(
                List.of(new ItemStack(Items.CARROT, 300)),
                true, 64, false, 256));
        FarmerCompostLogic.OverflowCandidate cropExcess = FarmerCompostLogic.findOverflowCandidate(
                List.of(new ItemStack(Items.CARROT, 300)),
                true, 64, true, 256);
        assertNotNull(cropExcess);
        assertEquals("minecraft:carrot", cropExcess.itemId());
        assertEquals(44, cropExcess.excessCount());
    }

    @Test
    void temperingCatalystCyclingAndNames() {
        assertEquals(TemperingCatalyst.COPPER, TemperingCatalyst.byNameOrDefault("copper", TemperingCatalyst.AUTO));
        assertEquals(TemperingCatalyst.REDSTONE, TemperingCatalyst.byNameOrDefault("REDSTONE", TemperingCatalyst.AUTO));
        assertEquals(TemperingCatalyst.AMETHYST, TemperingCatalyst.byNameOrDefault("amethyst", TemperingCatalyst.AUTO));
        assertEquals(TemperingCatalyst.LAPIS, TemperingCatalyst.byNameOrDefault("lapis", TemperingCatalyst.AUTO));
        assertEquals(TemperingCatalyst.COPPER, TemperingCatalyst.AUTO.next());
        assertEquals(TemperingCatalyst.AUTO, TemperingCatalyst.LAPIS.next());
    }

    @Test
    void barnTroughBeehiveAndCullingInvariants() {
        assertTrue(LivestockController.isBeehiveReadyForHarvest(5));
        assertFalse(LivestockController.isBeehiveReadyForHarvest(4));
        assertTrue(LivestockController.isEligibleForCulling(false, false, false));
        assertFalse(LivestockController.isEligibleForCulling(true, false, false));
        assertFalse(LivestockController.isEligibleForCulling(false, true, false));
        assertFalse(LivestockController.isEligibleForCulling(false, false, true));
    }

    @Test
    void movedStationAndMineGateJobRulesPersistRoundTrip() {
        UUID escortId = UUID.randomUUID();
        WorkArea guardPost = new WorkArea(UUID.randomUUID(), "North Watch", WorkAreaType.GUARD,
                "minecraft:overworld", BlockPos.ZERO, new BlockPos(4, 4, 4));
        guardPost.setStationPos(BlockPos.ZERO);
        guardPost.setToolSaverMode(ToolSaverMode.ENCHANTED_ONLY);
        guardPost.setDropIfNoChest(true);
        guardPost.setHarvestFilterEnabled(true);
        guardPost.setHarvestFilterRules(List.of("tag:c:ores", "item:minecraft:diamond"));
        guardPost.setGuardDutyMode(GuardDutyMode.ESCORT_EARTHLING);
        guardPost.setGuardEscortTargetId(escortId);
        guardPost.setSupportDutyMode(SupportDutyMode.ESCORT_EARTHLING);
        guardPost.setSupportEscortTargetId(escortId);

        WorkArea loadedArea = WorkArea.fromNbt(guardPost.toNbt());
        assertEquals(ToolSaverMode.ENCHANTED_ONLY, loadedArea.getToolSaverMode());
        assertTrue(loadedArea.isDropIfNoChest());
        assertTrue(loadedArea.isHarvestFilterEnabled());
        assertEquals(List.of("tag:c:ores", "item:minecraft:diamond"), loadedArea.getHarvestFilterRules());
        assertEquals(GuardDutyMode.ESCORT_EARTHLING, loadedArea.getGuardDutyMode());
        assertEquals(escortId, loadedArea.getGuardEscortTargetId());
        assertEquals(SupportDutyMode.ESCORT_EARTHLING, loadedArea.getSupportDutyMode());
        assertEquals(escortId, loadedArea.getSupportEscortTargetId());

        MineShaftGateRecord gate = MineShaftGateRecord.createNew("Deep Vein", "minecraft:overworld", new BlockPos(10, 64, 10));
        gate.setCopperDrillEnabled(true);
        gate.setToolSaverMode(ToolSaverMode.OFF);
        gate.setDropIfNoChest(true);
        gate.setHarvestFilterEnabled(true);
        gate.setHarvestFilterRules(List.of("tag:c:ores"));

        MineShaftGateRecord loadedGate = MineShaftGateRecord.fromNbt(gate.toNbt());
        assertTrue(loadedGate.isCopperDrillEnabled());
        assertEquals(ToolSaverMode.OFF, loadedGate.getToolSaverMode());
        assertTrue(loadedGate.isDropIfNoChest());
        assertTrue(loadedGate.isHarvestFilterEnabled());
        assertEquals(List.of("tag:c:ores"), loadedGate.getHarvestFilterRules());
    }

    @Test
    void workstationShapesAndNameplateHeightsCoverAllStationsAndFacings() {
        for (WorkAreaType type : WorkAreaType.values()) {
            double maxNorthY = 0.0;
            for (Direction dir : Direction.Plane.HORIZONTAL) {
                VoxelShape shape = WorkStationBlock.shapeFor(type, dir);
                assertFalse(shape.isEmpty(), "Shape must not be empty for " + type + " " + dir);
                AABB bounds = shape.bounds();
                assertTrue(bounds.minX >= 0.0 && bounds.maxX <= 1.0,
                        "X bounds out of block range for " + type + " " + dir + ": " + bounds);
                assertTrue(bounds.minZ >= 0.0 && bounds.maxZ <= 1.0,
                        "Z bounds out of block range for " + type + " " + dir + ": " + bounds);
                assertTrue(bounds.minY >= 0.0 && bounds.maxY <= 1.5,
                        "Y bounds out of 24px range for " + type + " " + dir + ": " + bounds);
                if (dir == Direction.NORTH) {
                    maxNorthY = bounds.maxY;
                }
            }
            double yOffset = WorkStationRenderer.nameplateYOffset(type);
            assertTrue(yOffset >= maxNorthY,
                    "Nameplate yOffset (" + yOffset + ") should clear model height (" + maxNorthY + ") for " + type);
        }
    }

    @Test
    void perEarthlingGuardAndShrineDispatchPersistsAndResolvesByPriority() {
        PlayerSettlement settlement = new PlayerSettlement(UUID.randomUUID());
        EarthlingRecord alice = settlement.createNamedEarthling("Alice", 10);
        EarthlingRecord bob = settlement.createNamedEarthling("Bob", 10);
        EarthlingRecord carol = settlement.createNamedEarthling("Carol", 10);
        assertNotNull(alice);
        assertNotNull(bob);
        assertNotNull(carol);

        WorkArea guardNorth = settlement.registerStationWorkArea(
                WorkAreaType.GUARD, "minecraft:overworld", new BlockPos(10, 64, 10), "North Post");
        WorkArea guardSouth = settlement.registerStationWorkArea(
                WorkAreaType.GUARD, "minecraft:overworld", new BlockPos(20, 64, 20), "South Post");
        WorkArea shrine = settlement.registerStationWorkArea(
                WorkAreaType.SHRINE, "minecraft:overworld", new BlockPos(30, 64, 30), "Mystic Shrine");

        // Same Guard Post dispatches Alice as Follow, Bob as Areas, Carol as Escort(Bob)
        guardNorth.setGuardDutyFor(alice.getEarthlingId(), GuardDutyMode.FOLLOW_PLAYER);
        guardNorth.setGuardDutyFor(bob.getEarthlingId(), GuardDutyMode.GUARD_AREAS);
        guardNorth.setGuardDutyFor(carol.getEarthlingId(), GuardDutyMode.ESCORT_EARTHLING);
        guardNorth.setGuardEscortTargetFor(carol.getEarthlingId(), bob.getEarthlingId());

        // Second Guard Post has Alice set to Areas
        guardSouth.setGuardDutyFor(alice.getEarthlingId(), GuardDutyMode.GUARD_AREAS);

        // Same Mystic Shrine dispatches Alice as Follow and Bob as Areas
        shrine.setSupportDutyFor(alice.getEarthlingId(), SupportDutyMode.FOLLOW_PLAYER);
        shrine.setSupportDutyFor(bob.getEarthlingId(), SupportDutyMode.COVER_AREAS);

        settlement.setEarthlingWorkAreas(alice.getEarthlingId(), List.of(guardNorth.getId(), guardSouth.getId(), shrine.getId()));
        settlement.setEarthlingWorkAreas(bob.getEarthlingId(), List.of(guardNorth.getId(), shrine.getId()));
        settlement.setEarthlingWorkAreas(carol.getEarthlingId(), List.of(guardNorth.getId()));

        assertEquals(GuardDutyMode.FOLLOW_PLAYER, alice.getGuardDutyMode());
        assertEquals(SupportDutyMode.FOLLOW_PLAYER, alice.getSupportDutyMode());
        assertEquals(GuardDutyMode.GUARD_AREAS, bob.getGuardDutyMode());
        assertEquals(SupportDutyMode.COVER_AREAS, bob.getSupportDutyMode());
        assertEquals(GuardDutyMode.ESCORT_EARTHLING, carol.getGuardDutyMode());
        assertEquals(bob.getEarthlingId(), carol.getGuardEscortTargetId());

        // Reordering Alice's priority to put guardSouth first switches Alice to GUARD_AREAS
        settlement.setEarthlingWorkAreas(alice.getEarthlingId(), List.of(guardSouth.getId(), guardNorth.getId(), shrine.getId()));
        assertEquals(GuardDutyMode.GUARD_AREAS, alice.getGuardDutyMode());

        // NBT round-trip preserves per-Earthling Guard & Shrine assignments
        PlayerSettlement reloaded = PlayerSettlement.fromNbt(settlement.toNbt());
        WorkArea reloadedNorth = reloaded.getWorkArea(guardNorth.getId());
        WorkArea reloadedShrine = reloaded.getWorkArea(shrine.getId());
        assertNotNull(reloadedNorth);
        assertNotNull(reloadedShrine);
        assertEquals(GuardDutyMode.FOLLOW_PLAYER, reloadedNorth.getGuardDutyFor(alice.getEarthlingId()));
        assertEquals(GuardDutyMode.GUARD_AREAS, reloadedNorth.getGuardDutyFor(bob.getEarthlingId()));
        assertEquals(GuardDutyMode.ESCORT_EARTHLING, reloadedNorth.getGuardDutyFor(carol.getEarthlingId()));
        assertEquals(bob.getEarthlingId(), reloadedNorth.getGuardEscortTargetFor(carol.getEarthlingId()));
        assertEquals(SupportDutyMode.FOLLOW_PLAYER, reloadedShrine.getSupportDutyFor(alice.getEarthlingId()));
        assertEquals(SupportDutyMode.COVER_AREAS, reloadedShrine.getSupportDutyFor(bob.getEarthlingId()));

        // Deleting guardNorth clears Carol's guard duty back to NONE
        assertTrue(reloaded.deleteWorkArea(guardNorth.getId()));
        EarthlingRecord reloadedCarol = reloaded.getEarthling(carol.getEarthlingId());
        assertNotNull(reloadedCarol);
        assertEquals(GuardDutyMode.NONE, reloadedCarol.getGuardDutyMode());
        assertNull(reloadedCarol.getGuardEscortTargetId());
    }

    @Test
    void barnHarvestMasterAndPerSpeciesRulesPersistAndGateCorrectly() {
        WorkArea barn = new WorkArea(UUID.randomUUID(), "Main Barn", WorkAreaType.BARN,
                "minecraft:overworld", new BlockPos(0, 64, 0), new BlockPos(8, 68, 8));
        barn.setStationPos(new BlockPos(1, 64, 1));
        assertTrue(barn.isHarvestMobsEnabled());
        assertEquals(BarnLivestockRules.BarnMobRule.DEFAULT, barn.getBarnMobRule("minecraft:sheep"));

        // Gating checks
        BarnLivestockRules.BarnMobRule defaultRule = BarnLivestockRules.BarnMobRule.DEFAULT;
        BarnLivestockRules.BarnMobRule noHarvest = new BarnLivestockRules.BarnMobRule(false, true, true, 12);
        BarnLivestockRules.BarnMobRule noBreedOrCull = new BarnLivestockRules.BarnMobRule(true, false, false, 4);

        assertTrue(BarnLivestockRules.canHarvestSpecies(true, defaultRule));
        assertFalse(BarnLivestockRules.canHarvestSpecies(false, defaultRule));
        assertFalse(BarnLivestockRules.canHarvestSpecies(true, noHarvest));

        assertTrue(BarnLivestockRules.canBreedSpeciesRule(defaultRule));
        assertTrue(BarnLivestockRules.canBreedSpeciesRule(noHarvest));
        assertFalse(BarnLivestockRules.canBreedSpeciesRule(noBreedOrCull));

        assertFalse(BarnLivestockRules.canCullSpecies(true, false, defaultRule));
        assertFalse(BarnLivestockRules.canCullSpecies(false, true, defaultRule));
        assertTrue(BarnLivestockRules.canCullSpecies(true, true, defaultRule));
        assertFalse(BarnLivestockRules.canCullSpecies(true, true, noBreedOrCull));

        assertEquals(8, defaultRule.effectiveCap(8));
        assertEquals(12, noHarvest.effectiveCap(8));
        assertEquals(4, noBreedOrCull.effectiveCap(8));

        // Persistence round-trip
        barn.setHarvestMobsEnabled(false);
        barn.setAutoCullExcess(true);
        barn.setLivestockMaxPerSpecies(16);
        barn.setBarnMobRule("minecraft:sheep", noHarvest);
        barn.setBarnMobRule("MINECRAFT:COW", noBreedOrCull);
        barn.setBarnMobRule("minecraft:pig", BarnLivestockRules.BarnMobRule.DEFAULT); // omitted as default
        assertEquals(2, barn.getBarnMobRules().size());

        WorkArea reloaded = WorkArea.fromNbt(barn.toNbt());
        assertFalse(reloaded.isHarvestMobsEnabled());
        assertTrue(reloaded.isAutoCullExcess());
        assertEquals(16, reloaded.getLivestockMaxPerSpecies());
        assertEquals(noHarvest, reloaded.getBarnMobRule("minecraft:sheep"));
        assertEquals(noBreedOrCull, reloaded.getBarnMobRule("minecraft:cow"));
        assertEquals(BarnLivestockRules.BarnMobRule.DEFAULT, reloaded.getBarnMobRule("minecraft:pig"));

        // Legacy NBT without HarvestMobs defaults to true
        CompoundTag legacyTag = barn.toNbt();
        legacyTag.remove("HarvestMobs");
        legacyTag.remove("BarnMobRules");
        WorkArea legacyLoaded = WorkArea.fromNbt(legacyTag);
        assertTrue(legacyLoaded.isHarvestMobsEnabled());
        assertTrue(legacyLoaded.getBarnMobRules().isEmpty());
    }

    @Test
    void barnPenStatsAndActionClassificationRoundTrip() {
        BarnLivestockRules.BarnSpeciesSummary cowSummary = new BarnLivestockRules.BarnSpeciesSummary(
                "MINECRAFT:COW", "Cow", 5, 4, 1, 4, 2, 1);
        BarnLivestockRules.BarnSpeciesSummary sheepSummary = new BarnLivestockRules.BarnSpeciesSummary(
                "minecraft:sheep", "Sheep", 3, 2, 1, 1, 0, 0);

        CompoundTag summaryTag = new CompoundTag();
        summaryTag.putBoolean("PenAreaConfigured", true);
        summaryTag.putInt("PenTotalAnimals", 8);
        summaryTag.putInt("PenTotalAdults", 6);
        summaryTag.putInt("PenTotalBabies", 2);
        summaryTag.putInt("PenReadyHarvest", 5);
        summaryTag.putInt("PenInjured", 1);
        ListTag list = new ListTag();
        list.add(cowSummary.toNbt());
        list.add(sheepSummary.toNbt());
        summaryTag.put("PenSpecies", list);

        BarnLivestockRules.BarnPenStats parsed = BarnLivestockRules.BarnPenStats.fromSummaryTag(summaryTag);
        assertTrue(parsed.areaConfigured());
        assertEquals(8, parsed.totalAnimals());
        assertEquals(6, parsed.totalAdults());
        assertEquals(2, parsed.totalBabies());
        assertEquals(5, parsed.totalReadyHarvest());
        assertEquals(1, parsed.totalInjured());
        assertEquals(2, parsed.species().size());
        assertEquals("minecraft:cow", parsed.species().get(0).entityId());
        assertEquals(4, parsed.species().get(0).readyHarvestCount());

        // Scan AABB switches cleanly between configured 3D bounds and unconfigured radius
        WorkArea unconfigured = new WorkArea(UUID.randomUUID(), "Barn", WorkAreaType.BARN,
                "minecraft:overworld", BlockPos.ZERO, new BlockPos(2, 2, 2));
        AABB unconfBox = BarnLivestockRules.computeScanAabb(unconfigured, new BlockPos(10, 64, 10), 12);
        assertEquals(-2.0, unconfBox.minX);
        assertEquals(23.0, unconfBox.maxX);

        unconfigured.setBounds(new BlockPos(20, 64, 20), new BlockPos(26, 68, 26));
        unconfigured.setAreaConfigured(true);
        AABB confBox = BarnLivestockRules.computeScanAabb(unconfigured, new BlockPos(10, 64, 10), 12);
        assertEquals(18.5, confBox.minX);
        assertEquals(28.5, confBox.maxX);

        assertTrue(LivestockController.LivestockActionType.SHEAR.isHarvestAction());
        assertTrue(LivestockController.LivestockActionType.MILK_GOAT.isHarvestAction());
        assertTrue(LivestockController.LivestockActionType.STEW_MOOSHROOM.isHarvestAction());
        assertTrue(LivestockController.LivestockActionType.BRUSH_ARMADILLO.isHarvestAction());
        assertTrue(LivestockController.LivestockActionType.COLLECT_MOB_DROPS.isHarvestAction());
        assertTrue(LivestockController.LivestockActionType.CULL_EXCESS.isHarvestAction());
        assertFalse(LivestockController.LivestockActionType.BREED.isHarvestAction());
        assertFalse(LivestockController.LivestockActionType.FEED_BABY.isHarvestAction());
        assertFalse(LivestockController.LivestockActionType.HEAL_ANIMAL.isHarvestAction());
    }
}

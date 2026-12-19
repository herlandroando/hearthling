package com.greenmine.hearthling.settlement;

import com.greenmine.hearthling.earthling.task.EarthlingWorkState;
import com.greenmine.hearthling.earthling.task.TaskSettings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class SettlementLogicTest {

    @Test
    void enforcesSingleTotemPerPlayerAndSafeRelocation() {
        PlayerSettlement s = new PlayerSettlement(UUID.randomUUID());
        assertTrue(s.tryPlaceTotem("minecraft:overworld", new BlockPos(10, 64, 10)));
        assertFalse(s.tryPlaceTotem("minecraft:overworld", new BlockPos(50, 64, 50)));

        EarthlingRecord rec = s.createNamedEarthling("Mossy", 8);
        assertNotNull(rec);
        rec.setStatus(EarthlingRecord.Status.ACTIVE);
        rec.setActiveEntityId(UUID.randomUUID());

        s.removeTotemForRelocation();
        assertFalse(s.hasPlacedTotem());
        assertEquals(EarthlingRecord.Status.STORED, rec.getStatus());
        assertNull(rec.getActiveEntityId());

        assertTrue(s.tryPlaceTotem("minecraft:overworld", new BlockPos(100, 64, 100)));
    }

    @Test
    void enforcesMandatoryNameAndAmethystRespawnWithHpTierPersistence() {
        PlayerSettlement s = new PlayerSettlement(UUID.randomUUID());
        assertThrows(IllegalArgumentException.class, () -> s.createNamedEarthling("   ", 8));

        EarthlingRecord rec = s.createNamedEarthling("Bramble", 8);
        assertEquals(30.0D, rec.getMaxHealth());

        // Upgrade through all 4 HP Crystal Infusion tiers
        assertTrue(s.upgradeHpTier(rec.getEarthlingId()));
        assertEquals(40.0D, rec.getMaxHealth());
        assertTrue(s.upgradeHpTier(rec.getEarthlingId()));
        assertEquals(50.0D, rec.getMaxHealth());
        assertTrue(s.upgradeHpTier(rec.getEarthlingId()));
        assertEquals(65.0D, rec.getMaxHealth());
        assertTrue(s.upgradeHpTier(rec.getEarthlingId()));
        assertEquals(80.0D, rec.getMaxHealth());
        assertFalse(s.upgradeHpTier(rec.getEarthlingId())); // Max tier

        // Fall and respawn preserves name & HP tier
        assertTrue(s.markFallen(rec.getEarthlingId(), new CompoundTag()));
        assertEquals(EarthlingRecord.Status.FALLEN, rec.getStatus());

        UUID newEntId = UUID.randomUUID();
        assertTrue(s.markRespawned(rec.getEarthlingId(), newEntId, "minecraft:overworld", BlockPos.ZERO));
        assertEquals(EarthlingRecord.Status.ACTIVE, rec.getStatus());
        assertEquals("Bramble", rec.getName());
        assertEquals(80.0D, rec.getMaxHealth());
    }

    @Test
    void farmCropFilterMatchesConfiguredSeedOnly() {
        assertTrue(FarmCropFilter.ANY.matchesSeedItemId("minecraft:wheat_seeds"));
        assertTrue(FarmCropFilter.WHEAT.matchesSeedItemId("minecraft:wheat_seeds"));
        assertFalse(FarmCropFilter.WHEAT.matchesSeedItemId("minecraft:carrot"));
        assertTrue(FarmCropFilter.CARROTS.matchesSeedItemId("minecraft:carrot"));
        assertTrue(FarmCropFilter.POTATOES.matchesSeedItemId("minecraft:potato"));
    }

    @Test
    void renameAndWorkStateAndForestryAreaPersistThroughNbt() {
        PlayerSettlement s = new PlayerSettlement(UUID.randomUUID());
        s.tryPlaceTotem("minecraft:overworld", new BlockPos(0, 64, 0));

        EarthlingRecord rec = s.createNamedEarthling("Oakley", 8);
        assertTrue(s.renameEarthling(rec.getEarthlingId(), "Timber"));
        rec.setLastWorkState(EarthlingWorkState.PAUSED_NO_TOOL);

        WorkArea forestry = new WorkArea(UUID.randomUUID(), "Pine Woods", WorkAreaType.FORESTRY,
                "minecraft:overworld", new BlockPos(-10, 60, -10), new BlockPos(10, 80, 10));
        forestry.setStationPos(new BlockPos(0, 64, 0));
        forestry.setLinkedChestPos(new BlockPos(2, 64, 3));
        assertTrue(s.upsertWorkArea(forestry));
        s.setPickedChest("minecraft:overworld", new BlockPos(5, 65, 6));

        PlayerSettlement loaded = PlayerSettlement.fromNbt(s.toNbt());
        EarthlingRecord loadedRec = loaded.getEarthling(rec.getEarthlingId());
        assertNotNull(loadedRec);
        assertEquals("Timber", loadedRec.getName());
        assertEquals(EarthlingWorkState.PAUSED_NO_TOOL, loadedRec.getLastWorkState());
        assertEquals(WorkAreaType.FORESTRY, loaded.getWorkArea(forestry.getId()).getType());
        assertEquals(new BlockPos(2, 64, 3), loaded.getWorkArea(forestry.getId()).getLinkedChestPos());
        assertEquals("minecraft:overworld", loaded.getPickedChestDim());
        assertEquals(new BlockPos(5, 65, 6), loaded.getPickedChestPos());
    }

    @Test
    void chestGroupsMultiChestAndDynamicModdedSeedsPersistAndMigrateThroughNbt() {
        PlayerSettlement s = new PlayerSettlement(UUID.randomUUID());
        s.tryPlaceTotem("minecraft:overworld", new BlockPos(0, 64, 0));

        ChestGroup group = new ChestGroup(UUID.randomUUID(), "Mod Farm Vault", "minecraft:overworld");
        BlockPos p1 = new BlockPos(4, 64, 4);
        BlockPos p2 = new BlockPos(5, 64, 4);
        group.addChest(p1);
        group.addChest(p2);
        s.upsertChestGroup(group);

        WorkArea farm = new WorkArea(UUID.randomUUID(), "Mod Farm", WorkAreaType.FARM,
                "minecraft:overworld", new BlockPos(-6, 62, -6), new BlockPos(6, 68, 6));
        farm.setStationPos(new BlockPos(0, 64, 0));
        farm.addLinkedChestPos(new BlockPos(1, 64, 1));
        farm.addLinkedChestPos(new BlockPos(2, 64, 1));
        farm.addLinkedChestGroup(group.getId());
        farm.setFarmCropFilter(FarmCropFilter.ofSeedIds(java.util.List.of(
                "farmersdelight:cabbage_seeds", "croptopia:corn_seed"
        )));
        assertTrue(s.upsertWorkArea(farm));

        PlayerSettlement loaded = PlayerSettlement.fromNbt(s.toNbt());
        ChestGroup loadedGrp = loaded.getChestGroup(group.getId());
        assertNotNull(loadedGrp);
        assertEquals("Mod Farm Vault", loadedGrp.getName());
        assertEquals(java.util.List.of(p1, p2), loadedGrp.getChestPositions());

        WorkArea loadedFarm = loaded.getWorkArea(farm.getId());
        assertNotNull(loadedFarm);
        assertEquals(2, loadedFarm.getLinkedChestPositions().size());
        assertEquals(java.util.List.of(group.getId()), loadedFarm.getLinkedChestGroupIds());
        assertTrue(loadedFarm.getFarmCropFilter().matchesSeedItemId("farmersdelight:cabbage_seeds"));
        assertTrue(loadedFarm.getFarmCropFilter().matchesSeedItemId("croptopia:corn_seed"));
        assertFalse(loadedFarm.getFarmCropFilter().matchesSeedItemId("minecraft:wheat_seeds"));

        // Deleting group cleans up references on WorkAreas
        assertTrue(loaded.deleteChestGroup(group.getId()));
        assertTrue(loaded.getWorkArea(farm.getId()).getLinkedChestGroupIds().isEmpty());

        // Legacy NBT ("FarmCrop" string + "ChestX") migration check
        CompoundTag legacyTag = farm.toNbt();
        legacyTag.remove("FarmSeeds");
        legacyTag.remove("LinkedChests");
        legacyTag.putString("FarmCrop", "CARROTS");
        WorkArea migrated = WorkArea.fromNbt(legacyTag);
        assertEquals(FarmCropFilter.CARROTS, migrated.getFarmCropFilter());
        assertTrue(migrated.getFarmCropFilter().matchesSeedItemId("minecraft:carrot"));
        assertEquals(new BlockPos(1, 64, 1), migrated.getLinkedChestPos());
    }

    @Test
    void builderBlueprintFieldsPersistThroughNbtAndPopulateTaskSettings() {
        WorkArea builder = new WorkArea(UUID.randomUUID(), "Drafting Table", WorkAreaType.BUILDING,
                "minecraft:overworld", new BlockPos(0, 64, 0), new BlockPos(8, 67, 8));
        builder.setStationPos(new BlockPos(-100, 64, -100));
        builder.setBuildingPresetIndex(TaskSettings.BuildingPreset.WALL.ordinal());
        builder.setBlueprintConfigured(true);
        builder.setBlueprintCompleted(false);
        builder.setBlueprintOrigin(new BlockPos(2, 64, 3));
        builder.setBlueprintEndPos(new BlockPos(10, 64, 7));
        builder.setBlueprintFacing(Direction.EAST);
        builder.setBuildWidth(7);
        builder.setBuildHeight(4);
        builder.setBuildDepth(9);
        builder.setBuildRoomSolid(true);
        builder.setBuildBlockId("minecraft:stone_bricks");

        WorkArea loaded = WorkArea.fromNbt(builder.toNbt());
        assertTrue(loaded.isBlueprintConfigured());
        assertFalse(loaded.isBlueprintCompleted());
        assertEquals(new BlockPos(2, 64, 3), loaded.getBlueprintOrigin());
        assertEquals(new BlockPos(10, 64, 7), loaded.getBlueprintEndPos());
        assertEquals(Direction.EAST, loaded.getBlueprintFacing());
        assertEquals(7, loaded.getBuildWidth());
        assertEquals(4, loaded.getBuildHeight());
        assertEquals(9, loaded.getBuildDepth());
        assertTrue(loaded.isBuildRoomSolid());
        assertEquals("minecraft:stone_bricks", loaded.getBuildBlockId());

        TaskSettings ts = loaded.createBlueprintTaskSettings();
        assertEquals(TaskSettings.BuildingPreset.WALL, ts.getBuildingPreset());
        assertTrue(ts.hasWallEnd());
        assertEquals(new BlockPos(10, 64, 7), ts.getWallEndPos());
        assertEquals(4, ts.getBuildHeight());
        assertEquals("minecraft:stone_bricks", ts.getBuildBlockId());
    }

    @Test
    void darkThreatActivationAndActiveCountPersistAndMigrateSafely() {
        PlayerSettlement fresh = new PlayerSettlement(UUID.randomUUID());
        fresh.tryPlaceTotem("minecraft:overworld", new BlockPos(0, 64, 0));
        assertFalse(fresh.isDarkThreatActivated());
        assertEquals(0, fresh.countActiveEarthlings());

        fresh.setDarkThreatActivated(true);
        fresh.setLastNightRaidGameTime(12345L);
        EarthlingRecord e1 = fresh.createNamedEarthling("Aria", 8);
        e1.setStatus(EarthlingRecord.Status.ACTIVE);
        EarthlingRecord e2 = fresh.createNamedEarthling("Sprout", 8);
        e2.setStatus(EarthlingRecord.Status.STORED);
        assertEquals(1, fresh.countActiveEarthlings());

        PlayerSettlement reloaded = PlayerSettlement.fromNbt(fresh.toNbt());
        assertTrue(reloaded.isDarkThreatActivated());
        assertEquals(12345L, reloaded.getLastNightRaidGameTime());
        assertEquals(1, reloaded.countActiveEarthlings());

        // Legacy NBT without DarkThreatActivated defaults true if Earthlings exist
        CompoundTag legacyTag = fresh.toNbt();
        legacyTag.remove("DarkThreatActivated");
        PlayerSettlement migratedWithEarthling = PlayerSettlement.fromNbt(legacyTag);
        assertTrue(migratedWithEarthling.isDarkThreatActivated());
    }

    @Test
    void progressiveRaidStateAndActiveWavePersistAndRespectCapAndFloor() {
        PlayerSettlement settlement = new PlayerSettlement(UUID.randomUUID());
        assertEquals(1, settlement.getRaidLevel());
        assertEquals(0, settlement.getRaidsWon());
        assertFalse(settlement.hasActiveRaid());

        // Advance up to Chronicle Ch1 cap (3)
        assertTrue(settlement.advanceRaidLevelOnVictory(3));
        assertEquals(2, settlement.getRaidLevel());
        assertTrue(settlement.advanceRaidLevelOnVictory(3));
        assertEquals(3, settlement.getRaidLevel());
        assertFalse(settlement.advanceRaidLevelOnVictory(3));
        assertEquals(3, settlement.getRaidLevel());
        assertEquals(3, settlement.getRaidsWon());

        // Defeat steps down but floors at 1
        assertTrue(settlement.stepDownRaidLevelOnDefeat());
        assertEquals(2, settlement.getRaidLevel());
        assertTrue(settlement.stepDownRaidLevelOnDefeat());
        assertEquals(1, settlement.getRaidLevel());
        assertFalse(settlement.stepDownRaidLevelOnDefeat());
        assertEquals(1, settlement.getRaidLevel());

        // Active raid UUID persistence + incense time restore state
        UUID mobA = UUID.randomUUID();
        UUID mobB = UUID.randomUUID();
        settlement.startActiveRaid(2, "minecraft:overworld", List.of(mobA, mobB));
        settlement.markRaidTimeShift(24000L * 3 + 5120L);
        assertTrue(settlement.hasActiveRaid());
        assertTrue(settlement.isRaidTimeRestorePending());
        assertEquals(24000L * 3 + 5120L, settlement.getRaidSavedDayTime());

        PlayerSettlement reloaded = PlayerSettlement.fromNbt(settlement.toNbt());
        assertEquals(1, reloaded.getRaidLevel());
        assertEquals(3, reloaded.getRaidsWon());
        assertTrue(reloaded.hasActiveRaid());
        assertEquals(2, reloaded.getActiveRaidLevel());
        assertEquals("minecraft:overworld", reloaded.getActiveRaidDimension());
        assertEquals(List.of(mobA, mobB), reloaded.getActiveRaidMobIds());
        assertTrue(reloaded.isRaidTimeRestorePending());
        assertEquals(24000L * 3 + 5120L, reloaded.getRaidSavedDayTime());

        assertTrue(reloaded.retainLivingActiveRaidMobs(List.of(mobB)));
        assertEquals(List.of(mobB), reloaded.getActiveRaidMobIds());
        reloaded.clearActiveRaid();
        reloaded.clearRaidTimeRestore();
        assertFalse(reloaded.hasActiveRaid());
        assertFalse(reloaded.isRaidTimeRestorePending());
    }
}

package com.greenmine.hearthling.earthling;

import com.greenmine.hearthling.earthling.task.DietMode;
import com.greenmine.hearthling.earthling.task.EarthlingTaskMode;
import com.greenmine.hearthling.earthling.task.EarthlingWorkState;
import com.greenmine.hearthling.earthling.task.TaskSettings;
import com.greenmine.hearthling.settlement.CookItemFilter;
import com.greenmine.hearthling.settlement.EarthlingRecord;
import com.greenmine.hearthling.settlement.MysticSpellFocus;
import com.greenmine.hearthling.settlement.SupportDutyMode;
import com.greenmine.hearthling.settlement.WorkArea;
import com.greenmine.hearthling.settlement.WorkAreaType;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class TaskSettingsSimSerializationTest {
    @Test
    void simSettingsRoundTripAndClamp() {
        TaskSettings s = new TaskSettings();
        s.setMode(EarthlingTaskMode.BASE_SIM);
        s.setBaseRadius(99);
        s.setSimEnableFarm(false);
        s.setSimEnableCook(true);
        s.setSimEnableLivestock(false);
        s.setSimEnableCapture(true);
        s.setFarmAutoTill(true);
        s.setFarmUseBoneMeal(false);
        s.setCookAllowNonFood(true);
        s.setCookItemFilter(CookItemFilter.ofBlacklist(List.of("minecraft:dried_kelp", "farmersdelight:dog_food")));
        s.setLivestockMaxPerSpecies(1);
        s.setLivestockCullExcess(true);
        s.setLivestockCullAbove(1);
        s.setCaptureReleaseAtPen(false);
        s.setCapturePassive(false);
        s.setCaptureNeutral(true);
        s.setCaptureHostile(true);
        s.setCaptureEntityFilter(List.of("minecraft:villager", "minecraft:iron_golem"));
        s.setSimEnableStorage(false);
        s.setStorageConsolidate(false);
        s.setStorageCollectWorkChests(false);
        s.setStoragePickUpDrops(false);
        s.setDietMode(DietMode.PREFER_COOKED);
        s.setMysticSpellFocus(MysticSpellFocus.HARVEST_FLOCK);
        s.setAllowMysticCatalysts(true);

        CompoundTag tag = s.toTag();
        TaskSettings loaded = new TaskSettings();
        loaded.fromTag(tag);

        assertEquals(EarthlingTaskMode.BASE_SIM, loaded.getMode());
        assertEquals(32, loaded.getBaseRadius());
        assertFalse(loaded.isSimEnableFarm());
        assertTrue(loaded.isSimEnableCook());
        assertFalse(loaded.isSimEnableLivestock());
        assertTrue(loaded.isSimEnableCapture());
        assertTrue(loaded.isFarmAutoTill());
        assertFalse(loaded.isFarmUseBoneMeal());
        assertTrue(loaded.isCookAllowNonFood());
        assertTrue(loaded.getCookItemFilter().isBlacklist());
        assertFalse(loaded.getCookItemFilter().matchesOutputItemId("farmersdelight:dog_food"));
        assertTrue(loaded.getCookItemFilter().matchesOutputItemId("farmersdelight:beef_stew"));
        assertEquals(2, loaded.getLivestockMaxPerSpecies());
        assertTrue(loaded.isLivestockCullExcess());
        assertEquals(2, loaded.getLivestockCullAbove());
        assertFalse(loaded.isCaptureReleaseAtPen());
        assertFalse(loaded.isCapturePassive());
        assertTrue(loaded.isCaptureNeutral());
        assertTrue(loaded.isCaptureHostile());
        assertEquals(List.of("minecraft:villager", "minecraft:iron_golem"), loaded.getCaptureEntityFilter());
        assertFalse(loaded.isSimEnableStorage());
        assertFalse(loaded.isStorageConsolidate());
        assertFalse(loaded.isStorageCollectWorkChests());
        assertFalse(loaded.isStoragePickUpDrops());
        assertEquals(DietMode.PREFER_COOKED, loaded.getDietMode());
        assertEquals(MysticSpellFocus.HARVEST_FLOCK, loaded.getMysticSpellFocus());
        assertTrue(loaded.isAllowMysticCatalysts());
    }

    @Test
    void legacyTagsPreserveSimDefaults() {
        CompoundTag legacy = new CompoundTag();
        legacy.putInt("Mode", EarthlingTaskMode.MINE.ordinal());
        legacy.putBoolean("Running", true);

        TaskSettings loaded = new TaskSettings();
        loaded.fromTag(legacy);

        assertEquals(EarthlingTaskMode.MINE, loaded.getMode());
        assertEquals(16, loaded.getBaseRadius());
        assertTrue(loaded.isSimEnableFarm());
        assertTrue(loaded.isSimEnableCook());
        assertTrue(loaded.isSimEnableLivestock());
        assertEquals(4, loaded.getLivestockCullAbove());
        assertFalse(loaded.isSimEnableCapture());
        assertTrue(loaded.isFarmUseBoneMeal());
        assertTrue(loaded.isCaptureReleaseAtPen());
        assertTrue(loaded.isCapturePassive());
        assertTrue(loaded.isSimEnableStorage());
        assertTrue(loaded.isStorageConsolidate());
        assertTrue(loaded.isStorageCollectWorkChests());
        assertTrue(loaded.isStoragePickUpDrops());
        assertEquals(DietMode.COOKED_ONLY, loaded.getDietMode());
    }

    @Test
    void existingEnumOrdinalsRemainBackwardsCompatible() {
        assertEquals(0, EarthlingTaskMode.IDLE_FOLLOW.ordinal());
        assertEquals(1, EarthlingTaskMode.MINE.ordinal());
        assertEquals(2, EarthlingTaskMode.MAKE_WAY.ordinal());
        assertEquals(3, EarthlingTaskMode.MAKE_STAIR.ordinal());
        assertEquals(4, EarthlingTaskMode.BUILD.ordinal());
        assertFalse(EarthlingTaskMode.BUILD.isBaseAutomationMode());
        assertTrue(EarthlingTaskMode.BASE_SIM.isBaseAutomationMode());
        assertTrue(EarthlingTaskMode.MANAGE_STORAGE.isBaseAutomationMode());

        assertEquals(0, EarthlingWorkState.IDLE.ordinal());
        assertEquals(1, EarthlingWorkState.WORKING.ordinal());
        assertEquals(7, EarthlingWorkState.COMPLETED.ordinal());
        assertTrue(EarthlingWorkState.PAUSED_NO_ORB.isPausedError());
        assertFalse(EarthlingWorkState.RESTING.isPausedError());
    }

    @Test
    void shrineWorkAreaAndSupportDutyRoundTripWithSafeDefaults() {
        WorkArea shrine = new WorkArea(UUID.randomUUID(), "Arcane Shrine", WorkAreaType.SHRINE,
                "minecraft:overworld", BlockPos.ZERO, new BlockPos(4, 66, 4));
        assertEquals(MysticSpellFocus.AUTO, shrine.getMysticSpellFocus());
        assertFalse(shrine.isAllowSpecialtyCatalysts());

        shrine.setMysticSpellFocus(MysticSpellFocus.FORTUNE_HASTE);
        shrine.setAllowSpecialtyCatalysts(true);
        WorkArea reloadedArea = WorkArea.fromNbt(shrine.toNbt());
        assertEquals(WorkAreaType.SHRINE, reloadedArea.getType());
        assertEquals(MysticSpellFocus.FORTUNE_HASTE, reloadedArea.getMysticSpellFocus());
        assertTrue(reloadedArea.isAllowSpecialtyCatalysts());

        EarthlingRecord rec = new EarthlingRecord(UUID.randomUUID(), "Lumina");
        UUID escortId = UUID.randomUUID();
        rec.setSupportDutyMode(SupportDutyMode.ESCORT_EARTHLING);
        rec.setSupportEscortTargetId(escortId);
        rec.setLastArcaneCharge(75);
        EarthlingRecord reloadedRec = EarthlingRecord.fromNbt(rec.toNbt());
        assertEquals(SupportDutyMode.ESCORT_EARTHLING, reloadedRec.getSupportDutyMode());
        assertEquals(escortId, reloadedRec.getSupportEscortTargetId());
        assertEquals(75, reloadedRec.getLastArcaneCharge());
    }
}

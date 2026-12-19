package com.greenmine.hearthling.settlement;

import com.greenmine.hearthling.entity.enemy.UmbralEnemyLogic.SurgeMobType;
import com.greenmine.hearthling.settlement.ChronicleProgress.Chapter;
import com.greenmine.hearthling.settlement.NightRaidPlanner.IncenseUseGateResult;
import com.greenmine.hearthling.settlement.NightRaidPlanner.RaidOutcome;
import com.greenmine.hearthling.settlement.TotemRitualService.ActivationGateResult;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class NightRaidPlannerTest {

    @Test
    void isNightTimeMatchesStandardMonsterNightWindow() {
        assertFalse(NightRaidPlanner.isNightTime(0L));
        assertFalse(NightRaidPlanner.isNightTime(6000L));
        assertFalse(NightRaidPlanner.isNightTime(12999L));
        assertTrue(NightRaidPlanner.isNightTime(13000L));
        assertTrue(NightRaidPlanner.isNightTime(18000L));
        assertTrue(NightRaidPlanner.isNightTime(22999L));
        assertFalse(NightRaidPlanner.isNightTime(23000L));
        assertTrue(NightRaidPlanner.isNightTime(24000L + 15000L));
    }

    @Test
    void shouldTriggerNightRaidEnforcesActivationNightActiveEarthlingsAndCooldown() {
        int cooldown = 4200;
        long night = 15000L;

        // Happy path
        assertTrue(NightRaidPlanner.shouldTriggerNightRaid(
                true, true, true, false, 1, night, 10000L, NightRaidPlanner.NO_PREVIOUS_RAID, cooldown));

        // Requires activation, totem, active earthlings, night, and unawakened totem
        assertFalse(NightRaidPlanner.shouldTriggerNightRaid(
                false, true, true, false, 1, night, 10000L, NightRaidPlanner.NO_PREVIOUS_RAID, cooldown));
        assertFalse(NightRaidPlanner.shouldTriggerNightRaid(
                true, false, true, false, 1, night, 10000L, NightRaidPlanner.NO_PREVIOUS_RAID, cooldown));
        assertFalse(NightRaidPlanner.shouldTriggerNightRaid(
                true, true, false, false, 1, night, 10000L, NightRaidPlanner.NO_PREVIOUS_RAID, cooldown));
        assertFalse(NightRaidPlanner.shouldTriggerNightRaid(
                true, true, true, true, 1, night, 10000L, NightRaidPlanner.NO_PREVIOUS_RAID, cooldown));
        assertFalse(NightRaidPlanner.shouldTriggerNightRaid(
                true, true, true, false, 0, night, 10000L, NightRaidPlanner.NO_PREVIOUS_RAID, cooldown));
        assertFalse(NightRaidPlanner.shouldTriggerNightRaid(
                true, true, true, false, 2, 6000L, 10000L, NightRaidPlanner.NO_PREVIOUS_RAID, cooldown));

        // Cooldown respected
        assertFalse(NightRaidPlanner.shouldTriggerNightRaid(
                true, true, true, false, 2, night, 10000L, 6000L, cooldown));
        assertTrue(NightRaidPlanner.shouldTriggerNightRaid(
                true, true, true, false, 2, night, 10200L, 6000L, cooldown));

        // Blocks overlapping active raids & supports allowAfterAwakening toggle
        assertFalse(NightRaidPlanner.shouldTriggerNightRaid(
                true, true, true, false, false, true, 2, night, 10200L, 6000L, cooldown));
        assertTrue(NightRaidPlanner.shouldTriggerNightRaid(
                true, true, true, true, true, false, 1, night, 10200L, 6000L, cooldown));
    }

    @Test
    void initialGraceDelaySchedulesFirstRaidAfterDelay() {
        int cooldown = 4200;
        int firstDelay = 600;
        long seeded = NightRaidPlanner.computeInitialGraceLastRaidTick(1000L, cooldown, firstDelay);

        assertFalse(NightRaidPlanner.shouldTriggerNightRaid(
                true, true, true, false, 1, 15000L, 1599L, seeded, cooldown));
        assertTrue(NightRaidPlanner.shouldTriggerNightRaid(
                true, true, true, false, 1, 15000L, 1600L, seeded, cooldown));
    }

    @Test
    void planWaveForLevelScalesProgressivelyUpToMaxWaveSize() {
        List<SurgeMobType> lv1 = NightRaidPlanner.planWaveForLevel(1, 12);
        assertEquals(List.of(SurgeMobType.UMBRAL_WISP, SurgeMobType.HOLLOW_HUSK), lv1);

        List<SurgeMobType> lv4 = NightRaidPlanner.planWaveForLevel(4, 12);
        assertEquals(5, lv4.size());
        assertTrue(lv4.contains(SurgeMobType.HOLLOW_MYSTIC));
        assertFalse(lv4.contains(SurgeMobType.ECLIPSE_WARDEN));

        List<SurgeMobType> lv5 = NightRaidPlanner.planWaveForLevel(5, 12);
        assertEquals(6, lv5.size());
        assertEquals(2, lv5.stream().filter(t -> t == SurgeMobType.UMBRAL_WISP).count());
        assertEquals(2, lv5.stream().filter(t -> t == SurgeMobType.HOLLOW_HUSK).count());
        assertEquals(1, lv5.stream().filter(t -> t == SurgeMobType.HOLLOW_MYSTIC).count());
        assertEquals(1, lv5.stream().filter(t -> t == SurgeMobType.ECLIPSE_WARDEN).count());

        List<SurgeMobType> lv6 = NightRaidPlanner.planWaveForLevel(6, 12);
        assertEquals(7, lv6.size());
        assertEquals(2, lv6.stream().filter(t -> t == SurgeMobType.UMBRAL_WISP).count());
        assertEquals(3, lv6.stream().filter(t -> t == SurgeMobType.HOLLOW_HUSK).count());
        assertEquals(1, lv6.stream().filter(t -> t == SurgeMobType.HOLLOW_MYSTIC).count());
        assertEquals(1, lv6.stream().filter(t -> t == SurgeMobType.ECLIPSE_WARDEN).count());

        List<SurgeMobType> lv7 = NightRaidPlanner.planWaveForLevel(7, 12);
        assertEquals(8, lv7.size());
        assertTrue(lv7.contains(SurgeMobType.ECLIPSE_WARDEN));

        List<SurgeMobType> lv10 = NightRaidPlanner.planWaveForLevel(10, 12);
        assertEquals(11, lv10.size());
        assertEquals(4, lv10.stream().filter(t -> t == SurgeMobType.UMBRAL_WISP).count());
        assertEquals(4, lv10.stream().filter(t -> t == SurgeMobType.HOLLOW_HUSK).count());
        assertEquals(2, lv10.stream().filter(t -> t == SurgeMobType.HOLLOW_MYSTIC).count());
        assertEquals(1, lv10.stream().filter(t -> t == SurgeMobType.ECLIPSE_WARDEN).count());

        // Caps strictly at maxWaveSize even for higher configured levels
        List<SurgeMobType> lv15CappedAt8 = NightRaidPlanner.planWaveForLevel(15, 8);
        assertEquals(8, lv15CappedAt8.size());

        List<SurgeMobType> lv15CappedAt15 = NightRaidPlanner.planWaveForLevel(15, 15);
        assertEquals(15, lv15CappedAt15.size());
    }

    @Test
    void chronicleProgressRaisesAllowedRaidLevelCap() {
        ChronicleProgress progress = new ChronicleProgress();
        assertEquals(3, NightRaidPlanner.computeMaxAllowedRaidLevel(progress, 10));

        progress.unlockChapter(Chapter.CH2_ASHES_OF_LIGHT);
        assertEquals(5, NightRaidPlanner.computeMaxAllowedRaidLevel(progress, 10));

        progress.unlockChapter(Chapter.CH4_THE_ECLIPSE_VEIL);
        assertEquals(7, NightRaidPlanner.computeMaxAllowedRaidLevel(progress, 10));

        progress.unlockChapter(Chapter.CH5_SKY_TORN_OPEN);
        assertEquals(10, NightRaidPlanner.computeMaxAllowedRaidLevel(progress, 10));
        assertEquals(6, NightRaidPlanner.computeMaxAllowedRaidLevel(progress, 6));
    }

    @Test
    void resolveActiveRaidOutcomeCoversVictoryRetreatDefeatAndOngoing() {
        assertEquals(RaidOutcome.VICTORY, NightRaidPlanner.resolveActiveRaidOutcome(true, 1, 0));
        assertEquals(RaidOutcome.VICTORY, NightRaidPlanner.resolveActiveRaidOutcome(false, 0, 0));
        assertEquals(RaidOutcome.DEFEAT, NightRaidPlanner.resolveActiveRaidOutcome(true, 0, 2));
        assertEquals(RaidOutcome.DAWN_RETREAT, NightRaidPlanner.resolveActiveRaidOutcome(false, 2, 2));
        assertEquals(RaidOutcome.ONGOING, NightRaidPlanner.resolveActiveRaidOutcome(true, 2, 2));
    }

    @Test
    void activationGateRequiresRuneStoneAndConfirmationUntilActivated() {
        assertEquals(ActivationGateResult.NEED_RUNE_STONE,
                TotemRitualService.checkActivationGate(false, false, false, false));
        assertEquals(ActivationGateResult.NEED_RUNE_STONE,
                TotemRitualService.checkActivationGate(false, false, false, true));
        assertEquals(ActivationGateResult.NEED_CONFIRMATION,
                TotemRitualService.checkActivationGate(false, false, true, false));
        assertEquals(ActivationGateResult.NEED_CONFIRMATION,
                TotemRitualService.checkActivationGate(false, true, false, false));
        assertEquals(ActivationGateResult.ALLOWED,
                TotemRitualService.checkActivationGate(false, false, true, true));
        assertEquals(ActivationGateResult.ALLOWED,
                TotemRitualService.checkActivationGate(false, true, false, true));
        assertEquals(ActivationGateResult.ALLOWED,
                TotemRitualService.checkActivationGate(true, false, false, false));
    }

    @Test
    void evaluateIncenseTriggerPreventsStackingAndChecksPrerequisites() {
        assertEquals(IncenseUseGateResult.ALLOWED,
                NightRaidPlanner.evaluateIncenseTrigger(true, true, true, true, true, false, true, false, 1));
        assertEquals(IncenseUseGateResult.ALLOWED,
                NightRaidPlanner.evaluateIncenseTrigger(true, true, true, true, true, true, true, false, 2));

        assertEquals(IncenseUseGateResult.RAIDS_DISABLED,
                NightRaidPlanner.evaluateIncenseTrigger(false, true, true, true, true, false, true, false, 1));
        assertEquals(IncenseUseGateResult.NO_TOTEM,
                NightRaidPlanner.evaluateIncenseTrigger(true, false, true, true, true, false, true, false, 1));
        assertEquals(IncenseUseGateResult.WRONG_DIMENSION,
                NightRaidPlanner.evaluateIncenseTrigger(true, true, false, true, true, false, true, false, 1));
        assertEquals(IncenseUseGateResult.TOTEM_UNLOADED,
                NightRaidPlanner.evaluateIncenseTrigger(true, true, true, false, true, false, true, false, 1));
        assertEquals(IncenseUseGateResult.THREAT_NOT_ACTIVATED,
                NightRaidPlanner.evaluateIncenseTrigger(true, true, true, true, false, false, true, false, 1));
        assertEquals(IncenseUseGateResult.TOTEM_AWAKENED,
                NightRaidPlanner.evaluateIncenseTrigger(true, true, true, true, true, true, false, false, 1));
        assertEquals(IncenseUseGateResult.RAID_ALREADY_ACTIVE,
                NightRaidPlanner.evaluateIncenseTrigger(true, true, true, true, true, false, true, true, 1));
        assertEquals(IncenseUseGateResult.NO_ACTIVE_EARTHLINGS,
                NightRaidPlanner.evaluateIncenseTrigger(true, true, true, true, true, false, true, false, 0));
    }

    @Test
    void incenseTimeShiftHandlesDayEarlyNightNearDawnAndMultiDay() {
        assertTrue(NightRaidPlanner.shouldShiftTimeForIncense(0L));
        assertTrue(NightRaidPlanner.shouldShiftTimeForIncense(6000L));
        assertTrue(NightRaidPlanner.shouldShiftTimeForIncense(12999L));
        assertFalse(NightRaidPlanner.shouldShiftTimeForIncense(13000L));
        assertFalse(NightRaidPlanner.shouldShiftTimeForIncense(14000L));
        assertFalse(NightRaidPlanner.shouldShiftTimeForIncense(20999L));
        assertTrue(NightRaidPlanner.shouldShiftTimeForIncense(21000L));
        assertTrue(NightRaidPlanner.shouldShiftTimeForIncense(23000L));
        assertTrue(NightRaidPlanner.shouldShiftTimeForIncense(24000L * 5 + 4500L));
        assertFalse(NightRaidPlanner.shouldShiftTimeForIncense(24000L * 5 + 16000L));

        assertEquals(14000L, NightRaidPlanner.computeIncenseNightDayTime(6000L));
        assertEquals(24000L * 5 + 14000L, NightRaidPlanner.computeIncenseNightDayTime(24000L * 5 + 4500L));
        assertEquals(24000L * 5 + 14000L, NightRaidPlanner.computeIncenseNightDayTime(24000L * 5 + 22000L));
    }

    @Test
    void cappedVictoryAlertIdentifiesNextChronicleRequirement() {
        ChronicleProgress progress = new ChronicleProgress();
        assertEquals("alert.hearthling.night_raid_won_capped_ch2",
                NightRaidPlanner.resolveCappedVictoryTranslationKey(progress, 3, 10));

        progress.unlockChapter(Chapter.CH2_ASHES_OF_LIGHT);
        assertEquals("alert.hearthling.night_raid_won_capped_ch4",
                NightRaidPlanner.resolveCappedVictoryTranslationKey(progress, 5, 10));

        progress.unlockChapter(Chapter.CH4_THE_ECLIPSE_VEIL);
        assertEquals("alert.hearthling.night_raid_won_capped_ch5",
                NightRaidPlanner.resolveCappedVictoryTranslationKey(progress, 7, 10));

        progress.unlockChapter(Chapter.CH5_SKY_TORN_OPEN);
        assertEquals("alert.hearthling.night_raid_won_max",
                NightRaidPlanner.resolveCappedVictoryTranslationKey(progress, 10, 10));
        assertEquals("alert.hearthling.night_raid_won_max",
                NightRaidPlanner.resolveCappedVictoryTranslationKey(progress, 6, 6));
    }
}

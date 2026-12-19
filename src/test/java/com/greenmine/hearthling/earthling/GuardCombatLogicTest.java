package com.greenmine.hearthling.earthling;

import com.greenmine.hearthling.earthling.task.GuardCombatLogic;
import com.greenmine.hearthling.entity.EarthlingMood;
import com.greenmine.hearthling.settlement.GuardDutyMode;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class GuardCombatLogicTest {

    @Test
    void selectsBowAtRangeSwordInMeleeAndFallbackWhenUnarmed() {
        assertEquals(GuardCombatLogic.WeaponChoice.RANGED_BOW,
                GuardCombatLogic.selectBestWeapon(true, 7.0f, 100.0D)); // 10 blocks
        assertEquals(GuardCombatLogic.WeaponChoice.MELEE_WEAPON,
                GuardCombatLogic.selectBestWeapon(true, 7.0f, 9.0D));   // 3 blocks -> melee
        assertEquals(GuardCombatLogic.WeaponChoice.UNARMED_SLAM,
                GuardCombatLogic.selectBestWeapon(false, 4.0f, 4.0D));
    }

    @Test
    void prioritizesMobsAttackingBrightTorchOverOtherTargets() {
        double torchScore = GuardCombatLogic.scoreTargetPriority(true, false, 100.0D);
        double allyScore = GuardCombatLogic.scoreTargetPriority(false, true, 16.0D);
        double roamScore = GuardCombatLogic.scoreTargetPriority(false, false, 4.0D);

        assertTrue(torchScore > allyScore);
        assertTrue(allyScore > roamScore);
    }

    @Test
    void darknessFearDrainsMoodDrastically() {
        float afterFiveSeconds = EarthlingMood.applyDarknessFearDrain(100.0f, 4.0f, 100);
        assertEquals(80.0f, afterFiveSeconds, 0.01f);
        float clampedZero = EarthlingMood.applyDarknessFearDrain(10.0f, 4.0f, 100);
        assertEquals(0.0f, clampedZero, 0.01f);
    }

    @Test
    void hybridGuardModeGrantsGuardCapabilityWithoutGuardWorkArea() {
        assertFalse(GuardCombatLogic.isGuardCapable(GuardDutyMode.NONE, false));
        assertTrue(GuardCombatLogic.isGuardCapable(GuardDutyMode.NONE, true));
        assertTrue(GuardCombatLogic.isGuardCapable(GuardDutyMode.GUARD_AREAS, false));
        assertTrue(GuardCombatLogic.isGuardCapable(GuardDutyMode.ESCORT_EARTHLING, false));
        assertTrue(GuardCombatLogic.isGuardCapable(GuardDutyMode.FOLLOW_PLAYER, false));
    }

    @Test
    void matchesEntityRulesSupportsExactNamespaceWildcardAndTags() {
        List<String> rules = List.of("modid:bandit", "badmobs:*", "#c:bosses", "tag:hearthling:custom_threat");

        assertTrue(GuardCombatLogic.matchesEntityRule(rules, "modid:bandit", Set.of()));
        assertTrue(GuardCombatLogic.matchesEntityRule(rules, "badmobs:shadow_stalker", Set.of()));
        assertTrue(GuardCombatLogic.matchesEntityRule(rules, "other:dragon", Set.of("c:bosses")));
        assertTrue(GuardCombatLogic.matchesEntityRule(rules, "other:cultist", Set.of("hearthling:custom_threat")));
        assertFalse(GuardCombatLogic.matchesEntityRule(rules, "minecraft:cow", Set.of("c:passive")));
    }

    @Test
    void classifyGuardTargetSupportsModdedHostilesActiveAttackersAndExclusions() {
        // Modded Enemy / MobCategory.MONSTER (even if not vanilla Monster subclass) is targeted
        assertTrue(GuardCombatLogic.classifyGuardTarget(true, false, false, false, false, true, false, false, false));
        assertTrue(GuardCombatLogic.classifyGuardTarget(true, false, false, false, false, false, true, false, false));

        // Idle neutral/passive modded mob is ignored, but actively attacking/chasing ally is targeted
        assertFalse(GuardCombatLogic.classifyGuardTarget(true, false, false, false, false, false, false, false, false));
        assertTrue(GuardCombatLogic.classifyGuardTarget(true, false, false, false, false, false, false, false, true));

        // Tamed/owned mobs are ignored when idle, even if MONSTER category, unless actively attacking non-ally
        assertFalse(GuardCombatLogic.classifyGuardTarget(true, false, false, false, false, false, true, true, false));
        assertTrue(GuardCombatLogic.classifyGuardTarget(true, false, false, false, false, false, false, true, true));

        // Players, allied entities, and blacklisted entities are never targeted even if active or whitelisted
        assertFalse(GuardCombatLogic.classifyGuardTarget(true, true, false, false, true, true, true, false, true));
        assertFalse(GuardCombatLogic.classifyGuardTarget(true, false, true, false, true, true, true, false, true));
        assertFalse(GuardCombatLogic.classifyGuardTarget(true, false, false, true, true, true, true, false, true));

        // Whitelisted entity is targeted unless excluded
        assertTrue(GuardCombatLogic.classifyGuardTarget(true, false, false, false, true, false, false, false, false));
    }

    @Test
    void canDetectTargetRejectsUnseenMonstersInOtherCaves() {
        // Visible enemy is always detected
        assertTrue(GuardCombatLogic.canDetectTarget(true, false, 400.0D));
        // Enemy behind a cave wall (no LOS) and not actively threatening allies is NOT detected
        assertFalse(GuardCombatLogic.canDetectTarget(false, false, 25.0D));
        // Enemy without LOS that is actively attacking allies far away (>16 blocks) is NOT detected
        assertFalse(GuardCombatLogic.canDetectTarget(false, true, 20.0D * 20.0D));
        // Close active threat to allies (<=16 blocks) IS detected even if momentarily out of LOS
        assertTrue(GuardCombatLogic.canDetectTarget(false, true, 10.0D * 10.0D));
    }

    @Test
    void shouldRetainTargetDropsUnseenNonUrgentTargetsAfterGraceWindow() {
        assertTrue(GuardCombatLogic.shouldRetainTarget(true, false, 100));
        assertTrue(GuardCombatLogic.shouldRetainTarget(false, true, 100));
        assertTrue(GuardCombatLogic.shouldRetainTarget(false, false, 0));
        assertTrue(GuardCombatLogic.shouldRetainTarget(false, false, GuardCombatLogic.MAX_LOST_SIGHT_TICKS - 1));
        assertFalse(GuardCombatLogic.shouldRetainTarget(false, false, GuardCombatLogic.MAX_LOST_SIGHT_TICKS));
    }
}

package com.greenmine.hearthling.entity.enemy;

import com.greenmine.hearthling.entity.enemy.UmbralWallSiegeLogic.SiegeAlertCooldownTracker;
import com.greenmine.hearthling.entity.enemy.UmbralWallSiegeLogic.SiegeMode;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class UmbralWallSiegeLogicTest {

    @Test
    void choosesStairsForOpenTopWallsUpToFiveBlocksAndBreakOtherwise() {
        assertEquals(SiegeMode.NONE,
                UmbralWallSiegeLogic.chooseSiegeMode(false, 3, true, false));

        assertEquals(SiegeMode.BUILD_STAIR,
                UmbralWallSiegeLogic.chooseSiegeMode(true, 3, true, false));
        assertEquals(SiegeMode.BUILD_STAIR,
                UmbralWallSiegeLogic.chooseSiegeMode(true, 5, true, false));

        // Too tall (> 5 blocks), roofed/no headroom, or enclosed room -> break through
        assertEquals(SiegeMode.BREAK_WALL,
                UmbralWallSiegeLogic.chooseSiegeMode(true, 6, true, false));
        assertEquals(SiegeMode.BREAK_WALL,
                UmbralWallSiegeLogic.chooseSiegeMode(true, 3, false, false));
        assertEquals(SiegeMode.BREAK_WALL,
                UmbralWallSiegeLogic.chooseSiegeMode(true, 3, true, true));
    }

    @Test
    void scalesBreakTicksByMaterialHardnessWardenSpeedAndHaste() {
        int planks = UmbralWallSiegeLogic.computeBreakTicks(2.0F, false, 1.0F, 0, 1.0F);
        int cobble = UmbralWallSiegeLogic.computeBreakTicks(2.0F, true, 1.0F, 0, 1.0F);
        int deepslate = UmbralWallSiegeLogic.computeBreakTicks(3.5F, true, 1.0F, 0, 1.0F);

        assertEquals(40, planks);      // 2.0s
        assertEquals(100, cobble);     // 5.0s
        assertEquals(175, deepslate);  // 8.75s

        int wardenCobble = UmbralWallSiegeLogic.computeBreakTicks(2.0F, true, 2.0F, 0, 1.0F);
        assertEquals(50, wardenCobble);

        int hasteCobble = UmbralWallSiegeLogic.computeBreakTicks(2.0F, true, 1.0F, 5, 1.0F);
        assertTrue(hasteCobble < cobble);

        int minimumClamp = UmbralWallSiegeLogic.computeBreakTicks(0.1F, false, 4.0F, 5, 4.0F);
        assertEquals(UmbralWallSiegeLogic.MIN_BREAK_TICKS, minimumClamp);
    }

    @Test
    void computesBoundedCrackStagesAndHurtProgressPenalty() {
        assertEquals(0, UmbralWallSiegeLogic.computeCrackStage(0, 100));
        assertEquals(4, UmbralWallSiegeLogic.computeCrackStage(45, 100));
        assertEquals(9, UmbralWallSiegeLogic.computeCrackStage(99, 100));
        assertEquals(9, UmbralWallSiegeLogic.computeCrackStage(120, 100));

        assertEquals(0, UmbralWallSiegeLogic.applyHurtProgressPenalty(0));
        assertEquals(55, UmbralWallSiegeLogic.applyHurtProgressPenalty(100));
    }

    @Test
    void enforcesNonSpammableAlertCooldownPerPlayer() {
        SiegeAlertCooldownTracker tracker = new SiegeAlertCooldownTracker();
        UUID playerA = UUID.randomUUID();
        UUID playerB = UUID.randomUUID();

        assertTrue(tracker.tryConsumeAlert(playerA, 1000L, 400L));
        // Suppressed within 20s (400 ticks) even if another mob calls it
        assertFalse(tracker.tryConsumeAlert(playerA, 1005L, 400L));
        assertFalse(tracker.tryConsumeAlert(playerA, 1399L, 400L));
        // Separate player has independent cooldown
        assertTrue(tracker.tryConsumeAlert(playerB, 1010L, 400L));
        // Allowed again once cooldown expires
        assertTrue(tracker.tryConsumeAlert(playerA, 1400L, 400L));
    }
}

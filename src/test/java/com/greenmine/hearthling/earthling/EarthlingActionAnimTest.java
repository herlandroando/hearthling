package com.greenmine.hearthling.earthling;

import com.greenmine.hearthling.earthling.sim.SimActivity;
import com.greenmine.hearthling.earthling.task.EarthlingWorkState;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class EarthlingActionAnimTest {
    @Test
    void poseResolutionRespectsPriorityOrder() {
        // Grapple overrides everything
        assertEquals(
                EarthlingActionAnim.EffectivePose.GRAPPLE,
                EarthlingActionAnim.resolvePose(true, EarthlingActionAnim.EAT, EarthlingWorkState.PAUSED_LOW_MOOD, SimActivity.RESTING)
        );

        // Eat overrides idle/paused/happy/resting when not grappling
        assertEquals(
                EarthlingActionAnim.EffectivePose.EAT,
                EarthlingActionAnim.resolvePose(false, EarthlingActionAnim.EAT, EarthlingWorkState.PAUSED_NO_TOOL, SimActivity.FARMING)
        );

        // Low mood uses exhausted droop rather than confused
        assertEquals(
                EarthlingActionAnim.EffectivePose.EXHAUSTED,
                EarthlingActionAnim.resolvePose(false, EarthlingActionAnim.CONFUSED, EarthlingWorkState.PAUSED_LOW_MOOD, SimActivity.NONE)
        );

        // Other paused errors resolve to CONFUSED
        assertEquals(
                EarthlingActionAnim.EffectivePose.CONFUSED,
                EarthlingActionAnim.resolvePose(false, EarthlingActionAnim.NONE, EarthlingWorkState.PAUSED_CHEST_FULL, SimActivity.NONE)
        );
        assertEquals(
                EarthlingActionAnim.EffectivePose.CONFUSED,
                EarthlingActionAnim.resolvePose(false, EarthlingActionAnim.NONE, EarthlingWorkState.PAUSED_NO_TOOL, SimActivity.NONE)
        );
        assertEquals(
                EarthlingActionAnim.EffectivePose.CONFUSED,
                EarthlingActionAnim.resolvePose(false, EarthlingActionAnim.CONFUSED, EarthlingWorkState.WORKING, SimActivity.NONE)
        );

        // Happy reaction
        assertEquals(
                EarthlingActionAnim.EffectivePose.HAPPY,
                EarthlingActionAnim.resolvePose(false, EarthlingActionAnim.HAPPY, EarthlingWorkState.COMPLETED, SimActivity.NONE)
        );

        // Mystic staff casting
        assertEquals(
                EarthlingActionAnim.EffectivePose.CAST,
                EarthlingActionAnim.resolvePose(false, EarthlingActionAnim.CAST, EarthlingWorkState.WORKING, SimActivity.NONE)
        );

        // Cozy resting
        assertEquals(
                EarthlingActionAnim.EffectivePose.RESTING,
                EarthlingActionAnim.resolvePose(false, EarthlingActionAnim.NONE, EarthlingWorkState.RESTING, SimActivity.RESTING)
        );

        // Carrying mob capture orb
        assertEquals(
                EarthlingActionAnim.EffectivePose.CARRY_ORB,
                EarthlingActionAnim.resolvePose(false, EarthlingActionAnim.NONE, EarthlingWorkState.WORKING, SimActivity.TRANSPORTING_MOB)
        );

        // Sim tending chore
        assertEquals(
                EarthlingActionAnim.EffectivePose.TENDING,
                EarthlingActionAnim.resolvePose(false, EarthlingActionAnim.NONE, EarthlingWorkState.WORKING, SimActivity.FARMING)
        );

        // Default idle/working
        assertEquals(
                EarthlingActionAnim.EffectivePose.NONE,
                EarthlingActionAnim.resolvePose(false, EarthlingActionAnim.NONE, EarthlingWorkState.IDLE, SimActivity.NONE)
        );
    }

    @Test
    void actionAnimDurationsAndLookupAreValid() {
        assertEquals(0, EarthlingActionAnim.NONE.getDurationTicks());
        assertTrue(EarthlingActionAnim.EAT.getDurationTicks() >= 20);
        assertTrue(EarthlingActionAnim.CONFUSED.getDurationTicks() >= 20);
        assertTrue(EarthlingActionAnim.HAPPY.getDurationTicks() >= 20);
        assertTrue(EarthlingActionAnim.CAST.getDurationTicks() >= 20);
        assertEquals(EarthlingActionAnim.NONE, EarthlingActionAnim.byIndex(-1));
        assertEquals(EarthlingActionAnim.NONE, EarthlingActionAnim.byIndex(999));
        assertEquals(EarthlingActionAnim.EAT, EarthlingActionAnim.byIndex(EarthlingActionAnim.EAT.ordinal()));
    }
}

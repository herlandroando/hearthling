package com.greenmine.hearthling.earthling;

import com.greenmine.hearthling.earthling.sim.SimActivity;
import com.greenmine.hearthling.earthling.task.EarthlingWorkState;

/**
 * Transient event-triggered Earthling animations and pure-logic pose priority resolver.
 */
public enum EarthlingActionAnim {
    NONE(0),
    EAT(28),
    CONFUSED(40),
    HAPPY(30),
    CAST(26);

    private final int durationTicks;

    EarthlingActionAnim(int durationTicks) {
        this.durationTicks = durationTicks;
    }

    public int getDurationTicks() {
        return durationTicks;
    }

    public static EarthlingActionAnim byIndex(int idx) {
        EarthlingActionAnim[] vals = values();
        if (idx < 0 || idx >= vals.length) return NONE;
        return vals[idx];
    }

    /**
     * Resolved continuous + transient animation pose used by client animation weights.
     */
    public enum EffectivePose {
        NONE,
        GRAPPLE,
        EAT,
        EXHAUSTED,
        CONFUSED,
        HAPPY,
        RESTING,
        CARRY_ORB,
        TENDING,
        CAST
    }

    /**
     * Resolves the highest-priority pose from synced entity state.
     */
    public static EffectivePose resolvePose(boolean grappleActive,
                                            EarthlingActionAnim actionAnim,
                                            EarthlingWorkState workState,
                                            SimActivity simActivity) {
        if (grappleActive) {
            return EffectivePose.GRAPPLE;
        }
        if (actionAnim == EAT) {
            return EffectivePose.EAT;
        }
        if (workState == EarthlingWorkState.PAUSED_LOW_MOOD) {
            return EffectivePose.EXHAUSTED;
        }
        if (actionAnim == CONFUSED || (workState != null && workState.isPausedError())) {
            return EffectivePose.CONFUSED;
        }
        if (actionAnim == HAPPY) {
            return EffectivePose.HAPPY;
        }
        if (actionAnim == CAST) {
            return EffectivePose.CAST;
        }
        if (workState == EarthlingWorkState.RESTING || simActivity == SimActivity.RESTING) {
            return EffectivePose.RESTING;
        }
        if (simActivity == SimActivity.TRANSPORTING_MOB) {
            return EffectivePose.CARRY_ORB;
        }
        if (isTendingActivity(simActivity)) {
            return EffectivePose.TENDING;
        }
        return EffectivePose.NONE;
    }

    public static boolean isTendingActivity(SimActivity activity) {
        return activity == SimActivity.FARMING
                || activity == SimActivity.COOKING
                || activity == SimActivity.FEEDING_LIVESTOCK
                || activity == SimActivity.HARVESTING_LIVESTOCK
                || activity == SimActivity.CAPTURING_MOB
                || activity == SimActivity.MANAGING_STORAGE;
    }
}

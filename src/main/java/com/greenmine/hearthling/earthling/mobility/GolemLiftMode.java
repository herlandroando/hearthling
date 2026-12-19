package com.greenmine.hearthling.earthling.mobility;

/**
 * Synchronized vertical mobility states for the Earthling's "Golem Lift" abilities.
 */
public enum GolemLiftMode {
    NONE,
    SPRING_COIL,
    SPRING_BOUNCE,
    PILLAR_HOP,
    VINE_GRAPPLE_PULL,
    VINE_GRAPPLE_HOLD,
    SAFE_LANDING,
    ROPE_ZIP;

    public static GolemLiftMode byIndex(int idx) {
        GolemLiftMode[] vals = values();
        if (idx < 0 || idx >= vals.length) return NONE;
        return vals[idx];
    }

    public boolean isGrapple() {
        return this == VINE_GRAPPLE_PULL || this == VINE_GRAPPLE_HOLD;
    }
}

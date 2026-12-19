package com.greenmine.hearthling.earthling.task;

/**
 * Current execution status of an Earthling, synced to clients for GUI and overhead badges.
 */
public enum EarthlingWorkState {
    IDLE("state.hearthling.idle", false),
    WORKING("state.hearthling.working", false),
    PAUSED_NO_TOOL("state.hearthling.paused_no_tool", true),
    PAUSED_LOW_MOOD("state.hearthling.paused_low_mood", true),
    PAUSED_NO_CHEST("state.hearthling.paused_no_chest", true),
    PAUSED_CHEST_FULL("state.hearthling.paused_chest_full", true),
    PAUSED_NO_BLOCKS("state.hearthling.paused_no_blocks", true),
    COMPLETED("state.hearthling.completed", false),
    RESTING("state.hearthling.resting", false),
    PAUSED_NO_ORB("state.hearthling.paused_no_orb", true),
    PAUSED_WAIT_MINE_Y("state.hearthling.paused_wait_mine_y", true),
    PAUSED_PROTECTED_ZONE("state.hearthling.paused_protected_zone", true);

    private final String translationKey;
    private final boolean pausedError;

    EarthlingWorkState(String translationKey, boolean pausedError) {
        this.translationKey = translationKey;
        this.pausedError = pausedError;
    }

    public String getTranslationKey() {
        return translationKey;
    }

    public boolean isPausedError() {
        return pausedError;
    }

    public static EarthlingWorkState byIndex(int idx) {
        EarthlingWorkState[] vals = values();
        if (idx < 0 || idx >= vals.length) return IDLE;
        return vals[idx];
    }
}

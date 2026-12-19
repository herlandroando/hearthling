package com.greenmine.hearthling.earthling.sim;

/**
 * Live sub-activity reported by an Earthling while running Base Sim or specialist base modes.
 */
public enum SimActivity {
    NONE("activity.hearthling.none"),
    FARMING("activity.hearthling.farming"),
    COOKING("activity.hearthling.cooking"),
    FEEDING_LIVESTOCK("activity.hearthling.feeding_livestock"),
    HARVESTING_LIVESTOCK("activity.hearthling.harvesting_livestock"),
    CAPTURING_MOB("activity.hearthling.capturing_mob"),
    TRANSPORTING_MOB("activity.hearthling.transporting_mob"),
    RESTING("activity.hearthling.resting"),
    CHOPPING("activity.hearthling.chopping"),
    MANAGING_STORAGE("activity.hearthling.managing_storage"),
    SMITHING("activity.hearthling.smithing"),
    FISHING("activity.hearthling.fishing");

    private final String translationKey;

    SimActivity(String translationKey) {
        this.translationKey = translationKey;
    }

    public String getTranslationKey() {
        return translationKey;
    }

    public static SimActivity byIndex(int idx) {
        SimActivity[] vals = values();
        if (idx < 0 || idx >= vals.length) return NONE;
        return vals[idx];
    }
}

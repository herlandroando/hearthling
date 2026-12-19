package com.greenmine.hearthling.earthling.task;

/**
 * Top-level task mode for an Earthling companion.
 */
public enum EarthlingTaskMode {
    IDLE_FOLLOW("task.hearthling.idle_follow"),
    MINE("task.hearthling.mine"),
    MAKE_WAY("task.hearthling.make_way"),
    MAKE_STAIR("task.hearthling.make_stair"),
    BUILD("task.hearthling.build"),
    FARM("task.hearthling.farm"),
    COOK("task.hearthling.cook"),
    LIVESTOCK("task.hearthling.livestock"),
    CAPTURE("task.hearthling.capture"),
    BASE_SIM("task.hearthling.base_sim"),
    FORESTRY("task.hearthling.forestry"),
    MANAGE_STORAGE("task.hearthling.manage_storage"),
    MYSTIC("task.hearthling.mystic"),
    BLACKSMITH("task.hearthling.blacksmith"),
    FISH("task.hearthling.fish");

    private final String translationKey;

    EarthlingTaskMode(String translationKey) {
        this.translationKey = translationKey;
    }

    public String getTranslationKey() {
        return translationKey;
    }

    public boolean isBaseAutomationMode() {
        return this == FARM || this == COOK || this == BLACKSMITH || this == LIVESTOCK
                || this == CAPTURE || this == BASE_SIM || this == FORESTRY || this == MANAGE_STORAGE
                || this == FISH;
    }

    public static EarthlingTaskMode byIndex(int idx) {
        EarthlingTaskMode[] vals = values();
        if (idx < 0 || idx >= vals.length) return IDLE_FOLLOW;
        return vals[idx];
    }
}

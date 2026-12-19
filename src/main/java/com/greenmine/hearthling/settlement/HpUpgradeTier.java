package com.greenmine.hearthling.settlement;

/**
 * Per-Earthling 4-tier HP Crystal Infusion progression (persists permanently across death & respawn).
 */
public enum HpUpgradeTier {
    TIER_0(0, 30.0D, null, 0, 0, "Base (30 HP)"),
    TIER_1(1, 40.0D, "minecraft:iron_ingot", 4, 2, "Iron Infusion (40 HP)"),
    TIER_2(2, 50.0D, "minecraft:gold_ingot", 4, 4, "Gold Infusion (50 HP)"),
    TIER_3(3, 65.0D, "minecraft:diamond", 2, 6, "Diamond Infusion (65 HP)"),
    TIER_4(4, 80.0D, "minecraft:netherite_scrap", 1, 8, "Netherite Infusion (80 HP)"),
    TIER_5(5, 100.0D, "hearthling:hearth_core", 1, 12, "Heart of Hearth (100 HP)");

    public static final int MAX_TIER = 4;
    public static final int AWAKENED_MAX_TIER = 5;

    private final int tier;
    private final double maxHealth;
    private final String catalystItemId;
    private final int catalystCount;
    private final int amethystCount;
    private final String displayName;

    HpUpgradeTier(int tier, double maxHealth, String catalystItemId, int catalystCount, int amethystCount, String displayName) {
        this.tier = tier;
        this.maxHealth = maxHealth;
        this.catalystItemId = catalystItemId;
        this.catalystCount = catalystCount;
        this.amethystCount = amethystCount;
        this.displayName = displayName;
    }

    public int getTier() {
        return tier;
    }

    public double getMaxHealth() {
        return maxHealth;
    }

    public String getCatalystItemId() {
        return catalystItemId;
    }

    public int getCatalystCount() {
        return catalystCount;
    }

    public int getAmethystCount() {
        return amethystCount;
    }

    public String getDisplayName() {
        return displayName;
    }

    public HpUpgradeTier next() {
        return tier >= MAX_TIER ? null : byTier(tier + 1);
    }

    public static HpUpgradeTier byTier(int tier) {
        if (tier <= 0) return TIER_0;
        if (tier >= AWAKENED_MAX_TIER) return TIER_5;
        return values()[tier];
    }
}

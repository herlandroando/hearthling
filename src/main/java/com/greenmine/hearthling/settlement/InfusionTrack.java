package com.greenmine.hearthling.settlement;

/**
 * 3 permanent per-Earthling Crystal Infusion tracks (persisting across death & respawn):
 * - VITALITY: Max Health (30 -> 80 HP)
 * - HASTE: Work & Movement Speed bonus
 * - AEGIS: Armor & Knockback Resistance
 */
public enum InfusionTrack {
    VITALITY("Vitality", "Max Health"),
    HASTE("Haste", "Work & Move Speed"),
    AEGIS("Aegis", "Armor & Stability");

    public static final int MAX_TIER = 4;
    public static final int AWAKENED_MAX_TIER = 5;

    public record TierSpec(
            int tier,
            String catalystItemId,
            int catalystCount,
            int amethystCount,
            String displayName,
            double primaryValue,
            double secondaryValue
    ) {}

    private static final TierSpec[] HASTE_TIERS = {
            new TierSpec(0, null, 0, 0, "Base (1.00x Work)", 1.00D, 0.000D),
            new TierSpec(1, "minecraft:copper_ingot", 4, 2, "Copper Tempo (1.15x)", 1.15D, 0.015D),
            new TierSpec(2, "minecraft:redstone", 8, 4, "Redstone Surge (1.30x)", 1.30D, 0.030D),
            new TierSpec(3, "minecraft:emerald", 2, 6, "Emerald Flow (1.50x)", 1.50D, 0.045D),
            new TierSpec(4, "minecraft:diamond", 1, 8, "Diamond Overdrive (1.75x)", 1.75D, 0.060D),
            new TierSpec(5, "hearthling:hearth_core", 1, 12, "Sunlit Tempo (2.00x)", 2.00D, 0.075D)
    };

    private static final TierSpec[] AEGIS_TIERS = {
            new TierSpec(0, null, 0, 0, "Base (0 Armor)", 0.0D, 0.00D),
            new TierSpec(1, "minecraft:iron_ingot", 4, 2, "Iron Ward (4 Armor)", 4.0D, 0.10D),
            new TierSpec(2, "minecraft:iron_ingot", 8, 4, "Steel Bastion (8 Armor)", 8.0D, 0.25D),
            new TierSpec(3, "minecraft:diamond", 2, 6, "Diamond Bulwark (12 Armor)", 12.0D, 0.45D),
            new TierSpec(4, "minecraft:netherite_scrap", 1, 8, "Netherite Aegis (16 Armor)", 16.0D, 0.65D),
            new TierSpec(5, "hearthling:hearth_core", 1, 12, "Ancient Bastion (20 Armor)", 20.0D, 0.80D)
    };

    private final String label;
    private final String subtitle;

    InfusionTrack(String label, String subtitle) {
        this.label = label;
        this.subtitle = subtitle;
    }

    public String getLabel() {
        return label;
    }

    public String getSubtitle() {
        return subtitle;
    }

    public static TierSpec getSpec(InfusionTrack track, int tier) {
        int clamped = Math.max(0, Math.min(AWAKENED_MAX_TIER, tier));
        return switch (track) {
            case VITALITY -> {
                HpUpgradeTier hp = HpUpgradeTier.byTier(clamped);
                yield new TierSpec(hp.getTier(), hp.getCatalystItemId(), hp.getCatalystCount(),
                        hp.getAmethystCount(), hp.getDisplayName(), hp.getMaxHealth(), 0.0D);
            }
            case HASTE -> HASTE_TIERS[clamped];
            case AEGIS -> AEGIS_TIERS[clamped];
        };
    }

    public static TierSpec getNextSpec(InfusionTrack track, int currentTier) {
        return getNextSpec(track, currentTier, false);
    }

    public static TierSpec getNextSpec(InfusionTrack track, int currentTier, boolean totemAwakened) {
        int cap = totemAwakened ? AWAKENED_MAX_TIER : MAX_TIER;
        if (currentTier >= cap) return null;
        return getSpec(track, currentTier + 1);
    }

    public static float getWorkSpeedMultiplier(int hasteTier) {
        return (float) getSpec(HASTE, hasteTier).primaryValue();
    }

    public static double getMoveSpeedBonus(int hasteTier) {
        return getSpec(HASTE, hasteTier).secondaryValue();
    }

    public static double getArmorBonus(int aegisTier) {
        return getSpec(AEGIS, aegisTier).primaryValue();
    }

    public static double getKnockbackResistance(int aegisTier) {
        return getSpec(AEGIS, aegisTier).secondaryValue();
    }
}

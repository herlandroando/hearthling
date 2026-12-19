package com.greenmine.hearthling.entity.enemy;

import com.greenmine.hearthling.settlement.InfusionTrack;

/**
 * Pure, unit-testable rules for Hollow Husk & Hollow Mystic combat loadouts,
 * decoupled Vitality/Haste/Aegis enemy tier scaling, Raid level tier mapping,
 * tactical Earthen Pillar & Shadow-Vine Rope skills, and enemy drop rolls.
 */
public final class HuskCombatAndUpgradeLogic {
    public static final double HUSK_BASE_MAX_HEALTH = 22.0D;
    public static final double HUSK_BASE_ATTACK_DAMAGE = 2.0D;
    public static final float HUSK_UNARMED_DAMAGE = 3.5F;
    public static final double MYSTIC_BONUS_HEALTH = 20.0D;

    private static final double[] HUSK_HP_BY_TIER = {22.0D, 28.0D, 34.0D, 42.0D, 52.0D, 64.0D};
    private static final double[] HUSK_ARMOR_BY_TIER = {0.0D, 2.0D, 4.0D, 6.0D, 8.0D, 10.0D};
    private static final double[] HUSK_MOVE_SPEED_BONUS_BY_TIER = {0.000D, 0.008D, 0.016D, 0.024D, 0.032D, 0.040D};
    private static final float[] HUSK_ATTACK_SPEED_MULT_BY_TIER = {1.00F, 1.08F, 1.16F, 1.25F, 1.35F, 1.45F};
    private static final double[] HUSK_KB_RES_BY_TIER = {0.00D, 0.05D, 0.12D, 0.22D, 0.35D, 0.45D};

    public static final double RANGED_SWITCH_DIST_SQ = 4.5D * 4.5D;
    public static final double RANGED_NO_MELEE_MIN_DIST_SQ = 3.0D * 3.0D;
    public static final double RANGED_MAX_DIST_SQ = 18.0D * 18.0D;
    public static final double MELEE_REACH_SQ = 2.65D * 2.65D;

    public static final double VINE_YANK_MIN_DIST_SQ = 4.5D * 4.5D;
    public static final double VINE_YANK_MAX_DIST_SQ = 13.0D * 13.0D;
    public static final int VINE_YANK_COOLDOWN_TICKS = 160;
    public static final int PILLAR_HIGH_GROUND_COOLDOWN_TICKS = 140;

    public static final float MYSTIC_BOLT_BASE_DAMAGE = 3.0F;
    public static final float MYSTIC_BOLT_TIER_DAMAGE = 0.24F;
    public static final int MYSTIC_BOLT_WINDUP_TICKS = 16;
    public static final int MYSTIC_BOLT_BASE_COOLDOWN_TICKS = 70;
    public static final int MYSTIC_BOLT_MIN_COOLDOWN_TICKS = 55;
    public static final float MYSTIC_BOLT_SPEED = 0.95F;
    public static final float MYSTIC_BOLT_INACCURACY = 2.5F;
    public static final double MYSTIC_BOLT_MAX_RANGE_SQ = 18.0D * 18.0D;
    public static final int MYSTIC_BOLT_DARKNESS_TICKS = 20;
    public static final float MYSTIC_BOLT_MOOD_DRAIN = 4.0F;

    public static final double MYSTIC_STAFF_DROP_CHANCE = 0.15D;
    public static final double HUSK_EQUIPMENT_BASE_DROP_CHANCE = 0.20D;
    public static final double WISP_COAL_DROP_CHANCE = 0.45D;
    public static final double WISP_DUST_DROP_CHANCE = 0.20D;

    public enum HuskArchetype {
        MELEE_FIGHTER,
        RANGED_SKIRMISHER,
        STAFF_WALKER
    }

    public enum HuskWeaponMode {
        RANGED_BOW,
        MELEE_WEAPON,
        UNARMED_SLAM
    }

    public record UpgradeTiers(int vitalityTier, int hasteTier, int aegisTier) {
        public UpgradeTiers {
            vitalityTier = clampTier(vitalityTier);
            hasteTier = clampTier(hasteTier);
            aegisTier = clampTier(aegisTier);
        }

        public double maxHealth() {
            return HUSK_HP_BY_TIER[vitalityTier];
        }

        public double moveSpeedBonus() {
            return HUSK_MOVE_SPEED_BONUS_BY_TIER[hasteTier];
        }

        public float attackSpeedMultiplier() {
            return HUSK_ATTACK_SPEED_MULT_BY_TIER[hasteTier];
        }

        public double armorBonus() {
            return HUSK_ARMOR_BY_TIER[aegisTier];
        }

        public double knockbackResistance() {
            return HUSK_KB_RES_BY_TIER[aegisTier];
        }

        public int maxTier() {
            return Math.max(vitalityTier, Math.max(hasteTier, aegisTier));
        }
    }

    private HuskCombatAndUpgradeLogic() {}

    public static int clampTier(int tier) {
        return Math.max(0, Math.min(InfusionTrack.AWAKENED_MAX_TIER, tier));
    }

    /**
     * Rolls Earthling-equivalent Vitality/Haste/Aegis tiers (0..5) from world depth,
     * extinguished Bright Torches, local difficulty, Void Palace context, and mini-boss status.
     */
    public static UpgradeTiers rollSpawnTiers(
            int yLevel,
            int darkTorchCount,
            float localDifficulty,
            boolean isVoidPalace,
            boolean isMiniBoss,
            double rollA,
            double rollB,
            double rollC
    ) {
        int base = 0;
        if (yLevel < 40) base += 1;
        if (yLevel < 0) base += 1;
        if (darkTorchCount >= 2) base += 1;
        if (darkTorchCount >= 4) base += 1;
        if (localDifficulty >= 2.5F) base += 1;
        if (isVoidPalace) base = Math.max(base, 3);
        if (isMiniBoss) base = Math.max(base, 3);

        int cap = (isVoidPalace || isMiniBoss || darkTorchCount >= 4)
                ? InfusionTrack.AWAKENED_MAX_TIER
                : InfusionTrack.MAX_TIER;

        int vit = Math.min(cap, base + bonusFromRoll(rollA, isMiniBoss));
        int haste = Math.min(cap, Math.max(0, base - (rollB < 0.35D ? 1 : 0) + bonusFromRoll(rollB, isMiniBoss)));
        int aegis = Math.min(cap, Math.max(0, base - (rollC < 0.35D ? 1 : 0) + bonusFromRoll(rollC, isMiniBoss)));
        return new UpgradeTiers(vit, haste, aegis);
    }

    private static int bonusFromRoll(double roll01, boolean isMiniBoss) {
        if (roll01 >= 0.85D) return isMiniBoss ? 2 : 1;
        if (isMiniBoss && roll01 >= 0.45D) return 1;
        return 0;
    }

    /**
     * Maps progressive Night Raid Level (1..10+) directly to Hollow Husk tiers so early raids
     * never spike into high-tier Husks from regional difficulty or extinguished torches.
     */
    public static UpgradeTiers rollRaidSpawnTiers(
            int raidLevel,
            double rollA,
            double rollB,
            double rollC
    ) {
        int lvl = Math.max(1, raidLevel);
        if (lvl <= 2) {
            return new UpgradeTiers(0, 0, 0);
        }
        int base;
        int cap;
        if (lvl <= 4) {
            base = 0;
            cap = 1;
        } else if (lvl <= 6) {
            base = 1;
            cap = 2;
        } else if (lvl <= 8) {
            base = 2;
            cap = 3;
        } else {
            base = 3;
            cap = 4;
        }
        int vit = Math.min(cap, base + (rollA >= 0.50D ? 1 : 0));
        int haste = Math.min(cap, base + (rollB >= 0.55D ? 1 : 0));
        int aegis = Math.min(cap, base + (rollC >= 0.55D ? 1 : 0));
        return new UpgradeTiers(vit, haste, aegis);
    }

    public static HuskArchetype rollSpawnArchetype(double roll01) {
        if (roll01 < 0.40D) return HuskArchetype.MELEE_FIGHTER;
        if (roll01 < 0.75D) return HuskArchetype.RANGED_SKIRMISHER;
        return HuskArchetype.STAFF_WALKER;
    }

    /**
     * Selects ranged Bow, melee weapon, or unarmed slam based on held equipment,
     * target distance, and line of sight.
     */
    public static HuskWeaponMode selectAttackMode(
            boolean hasBow,
            boolean hasMeleeWeapon,
            double targetDistSq,
            boolean hasLineOfSight
    ) {
        if (hasBow && hasLineOfSight && targetDistSq <= RANGED_MAX_DIST_SQ) {
            double minSq = hasMeleeWeapon ? RANGED_SWITCH_DIST_SQ : RANGED_NO_MELEE_MIN_DIST_SQ;
            if (targetDistSq >= minSq) {
                return HuskWeaponMode.RANGED_BOW;
            }
        }
        if (hasMeleeWeapon) {
            return HuskWeaponMode.MELEE_WEAPON;
        }
        return HuskWeaponMode.UNARMED_SLAM;
    }

    public static int computeAttackCooldownTicks(int baseTicks, int hasteTier) {
        float mult = Math.max(1.0F, HUSK_ATTACK_SPEED_MULT_BY_TIER[clampTier(hasteTier)]);
        return Math.max(12, Math.round(baseTicks / mult));
    }

    /**
     * Computes balanced Amethyst Bolt damage for Hollow Mystic mini-bosses (3.0..4.2 across tiers 0..5).
     */
    public static float computeMysticBoltDamage(int maxUpgradeTier) {
        return MYSTIC_BOLT_BASE_DAMAGE + clampTier(maxUpgradeTier) * MYSTIC_BOLT_TIER_DAMAGE;
    }

    /**
     * Computes post-cast cooldown for Hollow Mystic's Amethyst Bolt with a 55-tick floor
     * so high Haste tiers cannot turn bolts into rapid-fire spam.
     */
    public static int computeMysticBoltCooldownTicks(int hasteTier) {
        return Math.max(MYSTIC_BOLT_MIN_COOLDOWN_TICKS,
                MYSTIC_BOLT_BASE_COOLDOWN_TICKS - clampTier(hasteTier) * 3);
    }

    public static boolean shouldAttemptVineYank(
            int yankCooldownTicks,
            double targetDistSq,
            boolean targetAlive,
            boolean hasLineOfSight,
            HuskWeaponMode activeMode
    ) {
        return yankCooldownTicks <= 0
                && targetAlive
                && hasLineOfSight
                && activeMode != HuskWeaponMode.RANGED_BOW
                && targetDistSq >= VINE_YANK_MIN_DIST_SQ
                && targetDistSq <= VINE_YANK_MAX_DIST_SQ;
    }

    /**
     * Computes pull velocity applied to a target yanked by a Husk's Shadow-Vine Rope.
     */
    public static double[] computeVineYankVelocity(
            double targetX, double targetY, double targetZ,
            double huskX, double huskY, double huskZ
    ) {
        double dx = huskX - targetX;
        double dy = huskY - targetY;
        double dz = huskZ - targetZ;
        double horiz = Math.sqrt(dx * dx + dz * dz);
        if (horiz < 1.0E-4D) {
            return new double[]{0.0D, 0.25D, 0.0D};
        }
        double pullScale = Math.min(1.25D, Math.max(0.75D, horiz * 0.14D));
        double vx = (dx / horiz) * pullScale;
        double vz = (dz / horiz) * pullScale;
        double vy = Math.max(0.28D, Math.min(0.55D, 0.34D + Math.max(0.0D, dy) * 0.08D));
        return new double[]{vx, vy, vz};
    }

    public static boolean shouldUseHighGroundPillar(
            boolean wantsRangedVantage,
            boolean hasLineOfSight,
            int pillarCooldownTicks,
            boolean onGround,
            boolean hasHeadroom
    ) {
        return wantsRangedVantage
                && !hasLineOfSight
                && pillarCooldownTicks <= 0
                && onGround
                && hasHeadroom;
    }

    public static boolean shouldDropMysticStaff(double roll01) {
        return roll01 >= 0.0D && roll01 < MYSTIC_STAFF_DROP_CHANCE;
    }

    public static int computeMysticStaffDropCharge(double roll01) {
        double clamped = Math.max(0.0D, Math.min(1.0D, roll01));
        return 40 + (int) Math.round(clamped * 60.0D);
    }

    public static int computeWispAmethystCount(double roll01) {
        return roll01 < 0.50D ? 2 : 1;
    }

    public static int computeWispCoalCount(double roll01) {
        if (roll01 >= WISP_COAL_DROP_CHANCE) return 0;
        return roll01 < 0.18D ? 2 : 1;
    }

    public static boolean shouldWispDropDust(double roll01) {
        return roll01 < WISP_DUST_DROP_CHANCE;
    }

    public static int computeHuskAmethystCount(int maxInfusionTier, double roll01) {
        int base = roll01 < 0.50D ? 2 : 1;
        return maxInfusionTier >= 3 ? base + 1 : base;
    }

    public static int computeHuskCopperCount(double roll01) {
        return roll01 < 0.45D ? 2 : 1;
    }

    public static boolean shouldHuskDropEquipment(double roll01, int lootingLevel) {
        double chance = Math.min(0.60D, HUSK_EQUIPMENT_BASE_DROP_CHANCE + Math.max(0, lootingLevel) * 0.08D);
        return roll01 < chance;
    }
}

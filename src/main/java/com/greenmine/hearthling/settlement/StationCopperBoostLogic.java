package com.greenmine.hearthling.settlement;

import com.greenmine.hearthling.earthling.task.CopperDrillLogic;
import net.minecraft.world.item.ItemStack;

/**
 * Pure, unit-testable balance and rule definitions for Copper Boost across all 10 Job Tool Blocks.
 * Reuses CopperDrillLogic's fuel classification (Copper Ingot = 32 charges, Copper Block = 288 charges)
 * and 50% tool durability preservation roll.
 */
public final class StationCopperBoostLogic {
    public static final int INGOT_CHARGE = CopperDrillLogic.INGOT_CHARGE;
    public static final int BLOCK_CHARGE = CopperDrillLogic.BLOCK_CHARGE;
    public static final int MAX_STATION_CHARGE = CopperDrillLogic.MAX_DRILL_CHARGE;

    public static final float WORK_SPEED_MULTIPLIER = 1.85F;
    public static final double MOVE_SPEED_BONUS = 0.045D;

    public static final double FARM_BONUS_DROP_CHANCE = 0.25D;
    public static final int FORESTRY_VEIN_EXTRA_LOGS = 2;
    public static final int COOK_FURNACE_PROGRESS_BOOST = 40;
    public static final double COOK_BONUS_OUTPUT_CHANCE = 0.25D;
    public static final int BLACKSMITH_FURNACE_PROGRESS_BOOST = 45;
    public static final double BLACKSMITH_FLUX_REFUND_CHANCE = 0.35D;
    public static final double BLACKSMITH_BONUS_OUTPUT_CHANCE = 0.25D;
    public static final double FURNACE_BURN_TIME_MULTIPLIER = 1.25D;
    public static final float BARN_BONUS_HEAL = 2.0F;
    public static final int BARN_BABY_AGE_UP_TICKS = 60;
    public static final double BARN_BONUS_HARVEST_CHANCE = 0.30D;
    public static final float FISHING_BONUS_LUCK = 1.5F;
    public static final int FISHING_BOOSTED_RECAST_TICKS = 4;
    public static final double FISHING_DOUBLE_CATCH_CHANCE = 0.25D;
    public static final float GUARD_BONUS_MELEE_DAMAGE = 2.5F;
    public static final double GUARD_BONUS_ARROW_DAMAGE = 2.0D;
    public static final double GUARD_COOLDOWN_MULTIPLIER = 0.68D;
    public static final double MYSTIC_COST_MULTIPLIER = 0.75D;
    public static final double MYSTIC_DURATION_MULTIPLIER = 1.25D;
    public static final double BUILDING_BLOCK_SAVE_CHANCE = 0.20D;
    public static final int STORAGE_BOOSTED_HAUL_STACKS = 12;

    private StationCopperBoostLogic() {}

    public static int clampCharge(int charge) {
        return Math.max(0, Math.min(MAX_STATION_CHARGE, charge));
    }

    public static CopperDrillLogic.DrillFuelKind classifyFuel(ItemStack stack) {
        return CopperDrillLogic.classifyFuel(stack);
    }

    public static boolean shouldPreserveDurability(double randomRoll) {
        return CopperDrillLogic.shouldPreserveDurability(randomRoll);
    }

    public static int computeMaxForestryExtras(int remainingCharge) {
        if (remainingCharge <= 0) return 0;
        return Math.min(FORESTRY_VEIN_EXTRA_LOGS, remainingCharge);
    }

    public static int computeStretchedBurnTime(int baseBurnTicks) {
        if (baseBurnTicks <= 0) return 0;
        return Math.max(baseBurnTicks + 1, (int) Math.round(baseBurnTicks * FURNACE_BURN_TIME_MULTIPLIER));
    }

    public static int computeBoostedFurnaceProgress(int currentProgress, int totalTime, int progressBoost) {
        if (totalTime <= 1 || progressBoost <= 0) return currentProgress;
        return Math.min(totalTime - 1, Math.max(0, currentProgress) + progressBoost);
    }

    public static int computeBoostedGuardCooldown(int baseCooldown) {
        if (baseCooldown <= 1) return Math.max(1, baseCooldown);
        return Math.max(4, (int) Math.round(baseCooldown * GUARD_COOLDOWN_MULTIPLIER));
    }

    public static int computeReducedMysticCost(int baseCost) {
        if (baseCost <= 1) return Math.max(0, baseCost);
        return Math.max(1, (int) Math.round(baseCost * MYSTIC_COST_MULTIPLIER));
    }

    public static int computeBoostedMysticDuration(int baseDurationTicks) {
        if (baseDurationTicks <= 0) return 0;
        return Math.max(baseDurationTicks, (int) Math.round(baseDurationTicks * MYSTIC_DURATION_MULTIPLIER));
    }

    public static boolean rollChance(double chance, double randomRoll) {
        return chance > 0.0D && randomRoll >= 0.0D && randomRoll < chance;
    }

    public static String getPerkTooltipSummary(WorkAreaType type) {
        if (type == null) {
            return "1.85x work speed, faster movement & 50% tool durability save";
        }
        return switch (type) {
            case FARM -> "1.85x speed, growth spark & +25% bonus crop drops";
            case COOK -> "1.85x speed, +40 cook surge, +25% burn time & +25% bonus dish";
            case BLACKSMITH -> "1.85x speed, +45 smelt surge, +35% flux save & +25% bonus output";
            case BARN -> "1.85x speed, +2 HP heal, baby growth pulse & +30% bonus harvest";
            case FORESTRY -> "1.85x speed, 50% axe save & +2 connected log vein-cleave";
            case FISHING -> "1.85x bite speed, +1.5 luck, 4t recast & +25% double catch";
            case GUARD -> "32% faster attacks, +2.5 melee/+2.0 bow arc dmg & 50% gear save";
            case SHRINE -> "25% faster cast cadence, -25% staff cost & +25% buff duration";
            case BUILDING -> "1.85x clear/move speed, 50% tool save & 20% block matter-save";
            case STORAGE -> "1.85x sort/haul cadence & 12-stack carry capacity";
        };
    }
}

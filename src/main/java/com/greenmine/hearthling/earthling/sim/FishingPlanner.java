package com.greenmine.hearthling.earthling.sim;

import com.greenmine.hearthling.settlement.FishingLootFilter.CatchCategory;
import net.minecraft.core.BlockPos;

import java.util.function.Predicate;

/**
 * Pure planning, timing, open-water geometry, and loot-pool math for Fisherman Earthlings.
 */
public final class FishingPlanner {
    private static final int BASE_BITE_MIN_TICKS = 160;
    private static final int BASE_BITE_MAX_TICKS = 320;
    private static final int MIN_BITE_TICKS = 35;

    private FishingPlanner() {}

    /**
     * Evaluates vanilla's 5x4x5 open-water condition around {@code bobberWaterPos}:
     * all blocks in [-2..+2, -1..0, -2..+2] must be water (or air/lily-pad above surface at +1),
     * and [-2..+2, +1..+2, -2..+2] above water surface must be open air/non-solid.
     */
    public static boolean isOpenWaterVolume(
            BlockPos bobberWaterPos,
            Predicate<BlockPos> isWater,
            Predicate<BlockPos> isOpenAboveWater
    ) {
        if (bobberWaterPos == null || isWater == null || isOpenAboveWater == null) {
            return false;
        }
        int bx = bobberWaterPos.getX();
        int by = bobberWaterPos.getY();
        int bz = bobberWaterPos.getZ();
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                // Surface water & 1 block below surface must be water
                if (!isWater.test(new BlockPos(bx + dx, by, bz + dz))) {
                    return false;
                }
                if (!isWater.test(new BlockPos(bx + dx, by - 1, bz + dz))) {
                    return false;
                }
                // 2 blocks above water surface must be clear air (no overhanging blocks / lily-pad roofs)
                if (!isOpenAboveWater.test(new BlockPos(bx + dx, by + 1, bz + dz))) {
                    return false;
                }
                if (!isOpenAboveWater.test(new BlockPos(bx + dx, by + 2, bz + dz))) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * Scores a candidate (standPos, waterPos) fishing pair; higher is better.
     */
    public static double scoreFishingSpot(
            double standDistSq,
            boolean standInsideZone,
            boolean openWater,
            int adjacentWaterCount
    ) {
        double score = 0.0D;
        if (openWater) score += 1000.0D;
        if (standInsideZone) score += 250.0D;
        score += Math.min(8, Math.max(0, adjacentWaterCount)) * 12.0D;
        score -= Math.sqrt(Math.max(0.0D, standDistSq)) * 4.0D;
        return score;
    }

    /**
     * Computes randomized bite wait duration in ticks scaled by Lure, Infusion Haste, rain, and sky access.
     */
    public static int computeBiteTicks(
            int lureLevel,
            float workSpeedMultiplier,
            boolean isRainingOnBobber,
            boolean skyExposed,
            double random01
    ) {
        double r = Math.max(0.0D, Math.min(0.9999D, random01));
        int base = BASE_BITE_MIN_TICKS + (int) Math.round(r * (BASE_BITE_MAX_TICKS - BASE_BITE_MIN_TICKS));
        int lureReduction = Math.max(0, lureLevel) * 40;
        double ticks = Math.max(40, base - lureReduction);

        if (isRainingOnBobber) {
            ticks *= 0.80D;
        }
        if (!skyExposed) {
            ticks *= 1.85D;
        }
        float speed = Math.max(1.0F, workSpeedMultiplier);
        ticks /= speed;
        return Math.max(MIN_BITE_TICKS, (int) Math.round(ticks));
    }

    /**
     * Computes effective fishing luck combining Luck of the Sea enchantment and entity/Mystic Luck bonuses.
     */
    public static float computeFishingLuck(
            int luckOfTheSeaLevel,
            double entityLuckAttribute,
            boolean hasMysticFortuneHaste
    ) {
        float luck = Math.max(0, luckOfTheSeaLevel) + (float) Math.max(0.0D, entityLuckAttribute);
        if (hasMysticFortuneHaste && entityLuckAttribute < 1.0D) {
            luck += 1.0F;
        }
        return Math.max(0.0F, luck);
    }

    /**
     * Selects Fish / Treasure / Junk pool matching vanilla fishing weights & open-water treasure gating.
     */
    public static CatchCategory selectLootPool(boolean openWater, float luck, double random01) {
        double wFish = Math.max(10.0D, 85.0D - luck);
        double wJunk = Math.max(0.0D, 10.0D - 2.0D * luck);
        double wTreasure = openWater ? Math.max(0.0D, 5.0D + 2.0D * luck) : 0.0D;
        double total = wFish + wJunk + wTreasure;
        if (total <= 0.0D) return CatchCategory.FISH;

        double roll = Math.max(0.0D, Math.min(0.999999D, random01)) * total;
        if (roll < wTreasure) {
            return CatchCategory.TREASURE;
        }
        if (roll < wTreasure + wJunk) {
            return CatchCategory.JUNK;
        }
        return CatchCategory.FISH;
    }
}

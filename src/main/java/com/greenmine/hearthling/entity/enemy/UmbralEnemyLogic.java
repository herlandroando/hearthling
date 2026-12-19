package com.greenmine.hearthling.entity.enemy;

import com.greenmine.hearthling.settlement.BrightTorchRecord;
import net.minecraft.core.BlockPos;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Pure-logic combat rules, torch targeting, Shadow Veil geometry, and Shadow Surge spawn planning
 * for Hearthling's three-tier Umbral enemy roster.
 */
public final class UmbralEnemyLogic {
    public static final double WISP_MAX_HEALTH = 12.0D;
    public static final double WISP_MELEE_DAMAGE = 2.5D;
    public static final double WISP_TORCH_SCAN_RADIUS = 24.0D;
    public static final double WISP_DRAIN_REACH_SQ = 3.2D * 3.2D;
    public static final float WISP_TORCH_DRAIN_HP = 1.75F;
    public static final float WISP_MOOD_SHOCK = 3.0F;
    public static final float WISP_RUSH_MOOD_SHOCK = 5.0F;
    public static final float HUSK_HIT_MOOD_PENALTY = 5.0F;

    public static final double WISP_RUSH_MIN_DIST_SQ = 3.2D * 3.2D;
    public static final double WISP_RUSH_MAX_DIST_SQ = 14.0D * 14.0D;
    public static final double WISP_COMBAT_PRIORITY_DIST_SQ = 12.0D * 12.0D;
    public static final int WISP_RUSH_COOLDOWN_TICKS = 160;
    public static final int WISP_RUSH_WINDUP_TICKS = 18;
    public static final int WISP_RUSH_DASH_TICKS = 14;
    public static final int WISP_RUSH_RECOVER_TICKS = 8;
    public static final double WISP_RUSH_SPEED = 1.05D;
    public static final float WISP_RUSH_DAMAGE = 4.0F;
    public static final double WISP_RUSH_KNOCKBACK_STRENGTH = 1.15D;
    public static final double WISP_RUSH_KNOCKBACK_UPWARD = 0.28D;

    public static final int WARDEN_VEIL_COOLDOWN_TICKS = 240;
    public static final int WARDEN_VEIL_DURATION_TICKS = 120;
    public static final double WARDEN_VEIL_RADIUS = 12.0D;

    public enum RushState {
        IDLE,
        WINDUP,
        DASHING,
        RECOVERING
    }

    public enum SurgeMobType {
        UMBRAL_WISP,
        HOLLOW_HUSK,
        HOLLOW_MYSTIC,
        ECLIPSE_WARDEN
    }

    private UmbralEnemyLogic() {}

    /**
     * Finds the nearest active (non-destroyed) Bright Torch in the given dimension within {@code maxRange}.
     */
    public static BrightTorchRecord findNearestLitTorch(
            Collection<BrightTorchRecord> torches,
            String dimension,
            BlockPos origin,
            double maxRange
    ) {
        if (torches == null || torches.isEmpty() || dimension == null || origin == null || maxRange <= 0.0D) {
            return null;
        }
        double maxDistSq = maxRange * maxRange;
        BrightTorchRecord best = null;
        double bestDistSq = Double.MAX_VALUE;
        for (BrightTorchRecord rec : torches) {
            if (rec == null || rec.isDestroyed() || !dimension.equals(rec.getDimension())) {
                continue;
            }
            BlockPos pos = rec.getPos();
            if (pos == null) continue;
            double dSq = pos.distSqr(origin);
            if (dSq <= maxDistSq && dSq < bestDistSq) {
                bestDistSq = dSq;
                best = rec;
            }
        }
        return best;
    }

    public static boolean isInsideShadowVeil(BlockPos veilCenter, BlockPos pos, double radius) {
        if (veilCenter == null || pos == null || radius <= 0.0D) {
            return false;
        }
        return veilCenter.distSqr(pos) <= radius * radius;
    }

    public static boolean shouldCastShadowVeil(int cooldownRemaining, boolean veilActive, double nearestTargetDistSq) {
        return cooldownRemaining <= 0
                && !veilActive
                && nearestTargetDistSq >= 0.0D
                && nearestTargetDistSq <= WARDEN_VEIL_RADIUS * WARDEN_VEIL_RADIUS;
    }

    /**
     * Evaluates whether an Umbral Wisp should initiate its Rush telegraph skill.
     */
    public static boolean shouldStartWispRush(
            int cooldownRemaining,
            boolean hasTarget,
            boolean targetAlive,
            double targetDistSq,
            boolean hasLineOfSight
    ) {
        return cooldownRemaining <= 0
                && hasTarget
                && targetAlive
                && hasLineOfSight
                && targetDistSq >= WISP_RUSH_MIN_DIST_SQ
                && targetDistSq <= WISP_RUSH_MAX_DIST_SQ;
    }

    /**
     * Computes a normalized 3D dash velocity vector scaled to {@code speed},
     * clamping vertical climb/dive slope so flying dashes stay fast and controlled.
     */
    public static double[] computeRushDashVelocity(double dx, double dy, double dz, double speed) {
        if (speed <= 0.0D) {
            return new double[]{0.0D, 0.0D, 0.0D};
        }
        double horizLen = Math.sqrt(dx * dx + dz * dz);
        double clampedDy = horizLen > 1.0E-5D
                ? Math.max(-horizLen * 0.65D, Math.min(horizLen * 0.65D, dy))
                : dy;
        double len = Math.sqrt(dx * dx + clampedDy * clampedDy + dz * dz);
        if (len < 1.0E-6D) {
            return new double[]{0.0D, 0.0D, speed};
        }
        double inv = speed / len;
        return new double[]{dx * inv, clampedDy * inv, dz * inv};
    }

    /**
     * Computes directional + upward knockback velocity on Rush collision,
     * falling back to entity separation vector if dash velocity is near zero.
     */
    public static double[] computeRushKnockbackVector(
            double rushVx,
            double rushVz,
            double fallbackDx,
            double fallbackDz,
            double horizontalStrength,
            double upwardBoost
    ) {
        double dirX = rushVx;
        double dirZ = rushVz;
        double len = Math.sqrt(dirX * dirX + dirZ * dirZ);
        if (len < 1.0E-5D) {
            dirX = fallbackDx;
            dirZ = fallbackDz;
            len = Math.sqrt(dirX * dirX + dirZ * dirZ);
        }
        if (len < 1.0E-5D) {
            return new double[]{0.0D, Math.max(0.0D, upwardBoost), Math.max(0.0D, horizontalStrength)};
        }
        double inv = Math.max(0.0D, horizontalStrength) / len;
        return new double[]{dirX * inv, Math.max(0.0D, upwardBoost), dirZ * inv};
    }

    /**
     * Plans Shadow Surge attackers when an unguarded Bright Torch extinguishes:
     * - Always spawns at least 1 Umbral Wisp.
     * - Underground (y < 40) or >= 2 dark torches escalates the second slot to a Hollow Husk.
     * - >= 4 dark torches escalates a rare Eclipse Warden lieutenant (capped at 1).
     */
    public static List<SurgeMobType> planShadowSurgeSpawns(
            int extinguishedTorchCount,
            int yLevel,
            boolean includeSecondMob
    ) {
        List<SurgeMobType> spawns = new ArrayList<>(3);
        spawns.add(SurgeMobType.UMBRAL_WISP);

        boolean escalateHusk = yLevel < 40 || extinguishedTorchCount >= 2;
        if (includeSecondMob || escalateHusk) {
            spawns.add(escalateHusk ? SurgeMobType.HOLLOW_HUSK : SurgeMobType.UMBRAL_WISP);
        }

        if (extinguishedTorchCount >= 4) {
            spawns.add(SurgeMobType.ECLIPSE_WARDEN);
        }
        return spawns;
    }

    /**
     * Determines whether an escalated Shadow Surge should also spawn a Hollow Mystic mini-boss
     * (35% chance when >= 3 torches are dark, or >= 2 dark torches deep underground).
     */
    public static boolean shouldEscalateSurgeToHollowMystic(int extinguishedTorchCount, int yLevel, double roll01) {
        boolean severeContext = extinguishedTorchCount >= 3 || (extinguishedTorchCount >= 2 && yLevel < 20);
        return severeContext && roll01 >= 0.0D && roll01 < 0.35D;
    }
}

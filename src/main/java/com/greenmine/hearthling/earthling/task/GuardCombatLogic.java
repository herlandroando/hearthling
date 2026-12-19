package com.greenmine.hearthling.earthling.task;

import com.greenmine.hearthling.settlement.GuardDutyMode;

import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Pure, unit-testable combat decision logic for Guard Earthlings.
 */
public final class GuardCombatLogic {
    public enum WeaponChoice {
        RANGED_BOW,
        MELEE_WEAPON,
        UNARMED_SLAM
    }

    public static final double RANGED_MIN_DIST_SQ = 5.0D * 5.0D;
    public static final double RANGED_MAX_DIST_SQ = 18.0D * 18.0D;
    public static final double MELEE_REACH_SQ = 2.8D * 2.8D;
    public static final float UNARMED_SLAM_DAMAGE = 4.5F;
    public static final long ALERT_SIGNAL_COOLDOWN_TICKS = 300L; // 15 seconds
    public static final double URGENT_NON_LOS_RANGE_SQ = 16.0D * 16.0D;
    public static final int MAX_LOST_SIGHT_TICKS = 40;

    private GuardCombatLogic() {}

    public static WeaponChoice selectBestWeapon(boolean hasBowAndArrows, float bestMeleeDamage, double targetDistSq) {
        if (hasBowAndArrows && targetDistSq >= RANGED_MIN_DIST_SQ && targetDistSq <= RANGED_MAX_DIST_SQ) {
            return WeaponChoice.RANGED_BOW;
        }
        if (bestMeleeDamage > UNARMED_SLAM_DAMAGE) {
            return WeaponChoice.MELEE_WEAPON;
        }
        return WeaponChoice.UNARMED_SLAM;
    }

    public static boolean shouldTriggerAlertSignal(long currentTick, long lastAlertTick, long cooldownTicks) {
        return currentTick - lastAlertTick >= Math.max(20L, cooldownTicks);
    }

    /**
     * Higher score = higher priority target for a Guard Earthling.
     */
    public static double scoreTargetPriority(boolean attackingBrightTorch, boolean attackingAlly, double distSq) {
        double score = 100.0D - Math.min(90.0D, Math.sqrt(Math.max(0.0D, distSq)) * 2.5D);
        if (attackingBrightTorch) score += 200.0D;
        if (attackingAlly) score += 120.0D;
        return score;
    }

    public static boolean isGuardCapable(GuardDutyMode mode, boolean hasGuardWorkArea) {
        return (mode != null && mode.isGuardActive()) || hasGuardWorkArea;
    }

    /**
     * Pure entity-rule matcher supporting exact entity IDs ({@code mod:mob}),
     * namespace wildcards ({@code mod:*}), and entity type tags ({@code #tag} or {@code tag:...}).
     */
    public static boolean matchesEntityRule(List<String> rules, String entityTypeId, Set<String> entityTagIds) {
        if (rules == null || rules.isEmpty()) return false;
        String normId = entityTypeId == null ? "" : entityTypeId.trim().toLowerCase(Locale.ROOT);
        if (normId.isEmpty()) return false;

        for (String raw : rules) {
            if (raw == null || raw.isBlank()) continue;
            String entry = raw.trim().toLowerCase(Locale.ROOT);
            if (entry.startsWith("#") || entry.startsWith("tag:")) {
                String tagName = entry.startsWith("#") ? entry.substring(1) : entry.substring(4);
                if (!tagName.isEmpty() && entityTagIds != null && entityTagIds.contains(tagName)) {
                    return true;
                }
            } else if (entry.endsWith(":*")) {
                String prefix = entry.substring(0, entry.length() - 1);
                if (normId.startsWith(prefix)) {
                    return true;
                }
            } else if (entry.equals(normId)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Pure target classification predicate shared across unit tests and runtime hostile filtering.
     */
    public static boolean classifyGuardTarget(
            boolean isAlive,
            boolean isPlayer,
            boolean isAllied,
            boolean isBlacklisted,
            boolean isWhitelisted,
            boolean isEnemyInterface,
            boolean isMonsterCategory,
            boolean isTamedOrOwned,
            boolean isActivelyThreateningAlly
    ) {
        if (!isAlive || isPlayer || isAllied || isBlacklisted) {
            return false;
        }
        if (isActivelyThreateningAlly) {
            return true;
        }
        if (isTamedOrOwned) {
            return false;
        }
        return isWhitelisted || isEnemyInterface || isMonsterCategory;
    }

    /**
     * Prevents Guards from detecting or alerting on enemies in sealed/separate caves
     * unless the Guard has line of sight or the enemy is an active close-range threat to allies.
     */
    public static boolean canDetectTarget(boolean hasLineOfSight, boolean isActivelyThreateningAlly, double distSq) {
        return hasLineOfSight || (isActivelyThreateningAlly && distSq <= URGENT_NON_LOS_RANGE_SQ);
    }

    /**
     * Retains an existing target while visible, actively threatening allies, or within a brief
     * line-of-sight grace window (e.g., ducking behind a pillar during combat).
     */
    public static boolean shouldRetainTarget(boolean hasLineOfSight, boolean isActivelyThreateningAlly, int lostSightTicks) {
        return hasLineOfSight || isActivelyThreateningAlly || lostSightTicks < MAX_LOST_SIGHT_TICKS;
    }
}

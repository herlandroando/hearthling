package com.greenmine.hearthling.entity.enemy;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Pure, unit-testable rules for Umbral ground enemy wall siege behavior:
 * - Deciding between building temporary siege stairs (open-top walls up to 5 blocks)
 *   vs. mining through blocking walls with effort.
 * - Hardness-scaled mining duration (wood ~2s, cobble ~5s, deepslate ~9s) and hurt reset.
 * - Per-player non-spammable alert cooldown tracking.
 */
public final class UmbralWallSiegeLogic {
    public static final int MAX_STAIR_WALL_HEIGHT = 5;
    public static final int STALL_TICKS_THRESHOLD = 14;
    public static final int STAIR_PLACE_COOLDOWN_TICKS = 10;
    public static final int MAX_OWNED_STAIRS_PER_MOB = 12;

    public static final int MIN_BREAK_TICKS = 16;
    public static final float HARD_MATERIAL_FACTOR = 2.5F;
    public static final float HURT_PROGRESS_LOSS_RATIO = 0.45F;
    public static final int HURT_RESUME_DELAY_TICKS = 12;

    public static final long DEFAULT_ALERT_COOLDOWN_TICKS = 400L; // 20 seconds

    public enum SiegeMode {
        NONE,
        BUILD_STAIR,
        BREAK_WALL
    }

    private UmbralWallSiegeLogic() {}

    /**
     * Chooses whether an obstructed Umbral ground mob should build temporary siege stairs
     * over an open-top wall or break through the wall blocks directly.
     */
    public static SiegeMode chooseSiegeMode(
            boolean wallDetected,
            int wallHeight,
            boolean openTopWithHeadroom,
            boolean targetInsideEnclosedRoom
    ) {
        if (!wallDetected) {
            return SiegeMode.NONE;
        }
        if (wallHeight >= 2
                && wallHeight <= MAX_STAIR_WALL_HEIGHT
                && openTopWithHeadroom
                && !targetInsideEnclosedRoom) {
            return SiegeMode.BUILD_STAIR;
        }
        return SiegeMode.BREAK_WALL;
    }

    /**
     * Computes mining ticks scaled by block hardness ({@code destroySpeed}) and whether
     * the material requires tough breaking (stone/brick/metal vs. wood/dirt).
     * At default multipliers: wood planks (~2.0) ≈ 40 ticks (2s), cobblestone (2.0, hard) ≈ 100 ticks (5s),
     * cobbled deepslate (3.5, hard) ≈ 175 ticks (8.75s).
     */
    public static int computeBreakTicks(
            float destroySpeed,
            boolean hardMaterial,
            float mobSpeedMultiplier,
            int hasteTier,
            float configSpeedMultiplier
    ) {
        float clampedHardness = Math.max(0.2F, destroySpeed);
        double baseSeconds = Math.max(0.8D, clampedHardness * (hardMaterial ? HARD_MATERIAL_FACTOR : 1.0F));
        double hasteMult = 1.0D + Math.max(0, hasteTier) * 0.10D;
        double mobMult = Math.max(0.25D, mobSpeedMultiplier);
        double cfgMult = Math.max(0.25D, configSpeedMultiplier);
        int ticks = (int) Math.round((baseSeconds * 20.0D) / (mobMult * hasteMult * cfgMult));
        return Math.max(MIN_BREAK_TICKS, ticks);
    }

    /**
     * Maps current mining progress ticks to Minecraft's 0..9 block crack overlay stage.
     */
    public static int computeCrackStage(int elapsedTicks, int totalTicks) {
        if (elapsedTicks <= 0 || totalTicks <= 0) {
            return 0;
        }
        int stage = (elapsedTicks * 10) / totalTicks;
        return Math.max(0, Math.min(9, stage));
    }

    /**
     * Reduces accumulated break progress when the mining mob takes damage or stagger.
     */
    public static int applyHurtProgressPenalty(int currentProgressTicks) {
        if (currentProgressTicks <= 0) {
            return 0;
        }
        return Math.max(0, Math.round(currentProgressTicks * (1.0F - HURT_PROGRESS_LOSS_RATIO)));
    }

    /**
     * Tracks per-player alert timestamps so simultaneous raiders never spam notifications.
     */
    public static final class SiegeAlertCooldownTracker {
        private final Map<UUID, Long> lastAlertGameTimeByPlayer = new HashMap<>();

        public boolean tryConsumeAlert(UUID playerId, long gameTime, long cooldownTicks) {
            if (playerId == null) {
                return false;
            }
            long effectiveCooldown = Math.max(20L, cooldownTicks);
            Long prev = lastAlertGameTimeByPlayer.get(playerId);
            if (prev != null && gameTime >= prev && (gameTime - prev) < effectiveCooldown) {
                return false;
            }
            if (lastAlertGameTimeByPlayer.size() > 128) {
                lastAlertGameTimeByPlayer.entrySet().removeIf(e -> (gameTime - e.getValue()) >= effectiveCooldown);
            }
            lastAlertGameTimeByPlayer.put(playerId, gameTime);
            return true;
        }

        public void clear() {
            lastAlertGameTimeByPlayer.clear();
        }
    }
}

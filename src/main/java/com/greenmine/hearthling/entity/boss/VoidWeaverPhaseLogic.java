package com.greenmine.hearthling.entity.boss;

/**
 * Pure-logic phase state machine, 15%-HP Crack Portal triggers, Weave Bind math,
 * Dark Sight mitigation, and Mood Siphon mitigation for The Void Weaver boss encounter.
 */
public final class VoidWeaverPhaseLogic {
    public enum Phase {
        WAITING,
        PHASE_1_THREADS_OF_DUSK,
        PHASE_2_LIGHT_SNUFF,
        PHASE_3_ECLIPSE_ABYSS
    }

    public enum ActionState {
        IDLE,
        WEAVE_CAST,
        SILK_LANCE,
        VOID_STEP,
        HIDDEN_IN_CRACKS,
        CRYSTAL_NOVA,
        AWAKENING,
        PHASE_TRANSITION,
        DYING
    }

    public static final int AWAKENING_DURATION_TICKS = 60;
    public static final int PHASE_TRANSITION_DURATION_TICKS = 40;
    public static final int DEATH_SEQUENCE_DURATION_TICKS = 80;
    public static final double DRAMA_EFFECT_MAX_RANGE = 48.0D;

    public static final double VOID_WEAVER_MAX_HEALTH = 320.0D;
    public static final double VOID_WEAVER_ARMOR = 8.0D;
    public static final double VOID_WEAVER_MELEE_DAMAGE = 10.0D;

    public static final float PHASE_2_THRESHOLD = 0.65F;
    public static final float PHASE_3_THRESHOLD = 0.30F;

    /** Boss hides and opens Crack Portals every 15% HP lost. */
    public static final float[] CRACK_THRESHOLDS = {0.85F, 0.70F, 0.55F, 0.40F, 0.25F, 0.10F};

    public static final int WEAVE_BIND_REQUIRED_SWINGS = 6;
    public static final int WEAVE_BIND_PROGRESS_MAX = 100;
    public static final int WEAVE_BIND_MIN_PROGRESS_PER_SWING = 10;
    public static final int WEAVE_BIND_MAX_PROGRESS_PER_SWING = 50;
    public static final double WEAVE_BIND_NETHERITE_BASE_DAMAGE = 8.0D;
    public static final int WEAVE_BIND_NETHERITE_PROGRESS_PER_SWING = 17;
    public static final float WEAVE_BIND_VOID_STRING_DROP_CHANCE = 0.15F;
    public static final int WEAVE_BIND_TELEGRAPH_TICKS = 25;
    public static final int WEAVE_BIND_DURATION_TICKS = 100;
    public static final int WEAVE_PULL_DURATION_TICKS = 20;
    public static final int WEAVE_SLAM_WINDUP_TICKS = 8;
    public static final float WEAVE_SLAM_DAMAGE = 22.0F;
    public static final double WEAVE_BIND_RADIUS = 4.2D;

    public static final float SILK_LANCE_DAMAGE_NORMAL = 5.5F;
    public static final float SILK_LANCE_DAMAGE_PHASE3 = 7.0F;
    public static final float CRYSTAL_NOVA_DAMAGE = 8.0F;
    public static final float CRYSTAL_NOVA_SHARD_DAMAGE = 6.0F;

    public static final int CRACK_PORTAL_SPAWN_INTERVAL_TICKS = 130;
    public static final int CRACK_PORTAL_MAX_LIVE_HUSKS = 4;
    public static final int CRACK_PORTAL_SEAL_COUNT = 3;
    public static final int CRACK_PORTAL_INITIAL_SEAL_MASK = (1 << CRACK_PORTAL_SEAL_COUNT) - 1;
    public static final int CRACK_PORTAL_OPEN_TICKS = 14;
    public static final int CRACK_PORTAL_IMPLODE_TICKS = 16;
    public static final int CRACK_PORTAL_RECOIL_TICKS = 8;
    public static final double CRACK_PORTAL_SEAL_ORBIT_RADIUS = 1.45D;
    public static final double CRACK_PORTAL_IMPLOSION_KNOCKBACK_RADIUS = 7.5D;
    /** Kept for compatibility with legacy references; portals are now collapsed via 3 Seal Anchors. */
    public static final double CRACK_PORTAL_MAX_HEALTH = 35.0D;

    private VoidWeaverPhaseLogic() {}

    public static Phase resolvePhase(boolean activated, float hpRatio) {
        if (!activated) {
            return Phase.WAITING;
        }
        if (hpRatio <= PHASE_3_THRESHOLD) {
            return Phase.PHASE_3_ECLIPSE_ABYSS;
        }
        if (hpRatio <= PHASE_2_THRESHOLD) {
            return Phase.PHASE_2_LIGHT_SNUFF;
        }
        return Phase.PHASE_1_THREADS_OF_DUSK;
    }

    public static float computeMoodSiphonAmount(Phase phase, boolean insideBrightAura, boolean hasMysticBuff) {
        if (phase == null || phase == Phase.WAITING) {
            return 0.0F;
        }
        float base = switch (phase) {
            case WAITING -> 0.0F;
            case PHASE_1_THREADS_OF_DUSK -> 5.0F;
            case PHASE_2_LIGHT_SNUFF -> 8.0F;
            case PHASE_3_ECLIPSE_ABYSS -> 12.0F;
        };
        if (insideBrightAura) {
            base *= 0.35F;
        }
        if (hasMysticBuff) {
            base *= 0.50F;
        }
        return base;
    }

    /**
     * Returns 1 if the 65%-HP wave should trigger, 2 if the 30%-HP wave should trigger, or 0 otherwise.
     */
    public static int selectWaveToTrigger(Phase phase, boolean wave65Done, boolean wave30Done) {
        if (phase == null) return 0;
        if ((phase == Phase.PHASE_2_LIGHT_SNUFF || phase == Phase.PHASE_3_ECLIPSE_ABYSS) && !wave65Done) {
            return 1;
        }
        if (phase == Phase.PHASE_3_ECLIPSE_ABYSS && !wave30Done) {
            return 2;
        }
        return 0;
    }

    /**
     * Finds the highest crossed 15%-HP crack threshold index (0..5) not yet marked in {@code completedMask},
     * or -1 if none triggered.
     */
    public static int findTriggeredCrackStage(float hpRatio, int completedMask) {
        if (hpRatio <= 0.0F) {
            return -1;
        }
        int highestCrossed = -1;
        for (int i = 0; i < CRACK_THRESHOLDS.length; i++) {
            if (hpRatio <= CRACK_THRESHOLDS[i] && (completedMask & (1 << i)) == 0) {
                highestCrossed = i;
            }
        }
        return highestCrossed;
    }

    /**
     * Marks all thresholds up through {@code stageIndex} as completed in the bitmask.
     */
    public static int markCrackStagesCompletedUpTo(int completedMask, int stageIndex) {
        if (stageIndex < 0) return completedMask;
        int clamped = Math.min(CRACK_THRESHOLDS.length - 1, stageIndex);
        int mask = completedMask;
        for (int i = 0; i <= clamped; i++) {
            mask |= (1 << i);
        }
        return mask;
    }

    /**
     * Returns 2 portals for early thresholds (85%/70%/55%) and 3 portals for deeper thresholds (40%/25%/10%).
     */
    public static int computeCrackPortalCount(int stageIndex) {
        return stageIndex >= 3 ? 3 : 2;
    }

    /**
     * Returns Dark Sight Darkness duration in ticks; Bright Aura softens the pulse duration.
     */
    public static int computeDarkSightDurationTicks(boolean insideBrightAura) {
        return insideBrightAura ? 55 : 100;
    }

    /**
     * Scales skill cooldowns down as Void Weaver enters deeper phases.
     */
    public static float computeSkillCooldownMultiplier(Phase phase) {
        if (phase == null) return 1.0F;
        return switch (phase) {
            case WAITING, PHASE_1_THREADS_OF_DUSK -> 1.0F;
            case PHASE_2_LIGHT_SNUFF -> 0.85F;
            case PHASE_3_ECLIPSE_ABYSS -> 0.65F;
        };
    }

    public static int computeSilkLanceCount(Phase phase) {
        if (phase == null) return 3;
        return switch (phase) {
            case WAITING, PHASE_1_THREADS_OF_DUSK -> 3;
            case PHASE_2_LIGHT_SNUFF -> 4;
            case PHASE_3_ECLIPSE_ABYSS -> 5;
        };
    }

    /**
     * Computes pull velocity vector reeling a bound target toward a point 1.8 blocks in front of the boss.
     */
    public static double[] computeBindPullVelocity(
            double targetX, double targetY, double targetZ,
            double bossX, double bossY, double bossZ
    ) {
        double dx = bossX - targetX;
        double dy = (bossY + 0.5D) - targetY;
        double dz = bossZ - targetZ;
        double horiz = Math.sqrt(dx * dx + dz * dz);
        if (horiz < 1.8D) {
            return new double[]{0.0D, Math.max(-0.15D, Math.min(0.25D, dy * 0.2D)), 0.0D};
        }
        double speed = Math.min(1.10D, Math.max(0.45D, horiz * 0.16D));
        double vy = Math.max(-0.10D, Math.min(0.32D, dy * 0.18D + 0.08D));
        return new double[]{(dx / horiz) * speed, vy, (dz / horiz) * speed};
    }

    /**
     * Computes massive horizontal knockback velocity away from Void Weaver, capping vertical lift
     * so targets slam against Palace walls instead of launching out the open sky-rift roof.
     */
    public static double[] computeBindKnockbackVelocity(
            double targetX, double targetZ,
            double bossX, double bossZ
    ) {
        double dx = targetX - bossX;
        double dz = targetZ - bossZ;
        double horiz = Math.sqrt(dx * dx + dz * dz);
        if (horiz < 1.0E-4D) {
            return new double[]{1.85D, 0.36D, 0.0D};
        }
        double kbSpeed = 1.85D;
        return new double[]{(dx / horiz) * kbSpeed, 0.36D, (dz / horiz) * kbSpeed};
    }

    /**
     * Computes Weave Bind sever progress (out of {@link #WEAVE_BIND_PROGRESS_MAX}) for a single sword swing
     * based on the wielder's total attack damage (base + weapon + Sharpness/modifiers).
     * Clamped to [10, 50] so weak swords take at most 10 swings and ultra-strong modded swords take at least 2.
     */
    public static int computeWeaveSeverProgressPerSwing(double totalAttackDamage) {
        if (!Double.isFinite(totalAttackDamage) || totalAttackDamage <= 0.0D) {
            return WEAVE_BIND_MIN_PROGRESS_PER_SWING;
        }
        int raw = (int) Math.round(
                (totalAttackDamage / WEAVE_BIND_NETHERITE_BASE_DAMAGE) * WEAVE_BIND_NETHERITE_PROGRESS_PER_SWING);
        return Math.max(WEAVE_BIND_MIN_PROGRESS_PER_SWING, Math.min(WEAVE_BIND_MAX_PROGRESS_PER_SWING, raw));
    }

    /**
     * Counts how many Void Seal Anchors remain intact in {@code sealMask}.
     */
    public static int countRemainingSeals(int sealMask) {
        int count = 0;
        for (int i = 0; i < CRACK_PORTAL_SEAL_COUNT; i++) {
            if ((sealMask & (1 << i)) != 0) {
                count++;
            }
        }
        return count;
    }

    /**
     * Clears the bit corresponding to {@code sealIndex} if it is in range [0, CRACK_PORTAL_SEAL_COUNT).
     */
    public static int breakSealBit(int sealMask, int sealIndex) {
        if (sealIndex < 0 || sealIndex >= CRACK_PORTAL_SEAL_COUNT) {
            return sealMask & CRACK_PORTAL_INITIAL_SEAL_MASK;
        }
        return (sealMask & CRACK_PORTAL_INITIAL_SEAL_MASK) & ~(1 << sealIndex);
    }

    /**
     * Returns true when the given seal anchor bit is still intact.
     */
    public static boolean isSealIntact(int sealMask, int sealIndex) {
        if (sealIndex < 0 || sealIndex >= CRACK_PORTAL_SEAL_COUNT) {
            return false;
        }
        return (sealMask & (1 << sealIndex)) != 0;
    }

    /**
     * Maps remaining seal count (3 -> 0.0, 2 -> 0.5, 1/0 -> 1.0) to a visual/orbit instability factor.
     */
    public static float computePortalInstability(int sealsRemaining) {
        if (sealsRemaining >= CRACK_PORTAL_SEAL_COUNT) return 0.0F;
        if (sealsRemaining <= 1) return 1.0F;
        return 1.0F - ((sealsRemaining - 1) / (float) (CRACK_PORTAL_SEAL_COUNT - 1));
    }

    /**
     * Deterministic orbiting position offset [dx, dy, dz] for a Void Seal Anchor relative to the portal base.
     * Shared between server {@code PartEntity} hitboxes and client crystal rendering so hits always match visuals.
     */
    public static double[] computeSealAnchorOffset(int sealIndex, float ageInTicks, float openProgress, float instability) {
        double safeOpen = Double.isFinite(openProgress) ? Math.max(0.0D, Math.min(1.0D, openProgress)) : 1.0D;
        double safeInstab = Double.isFinite(instability) ? Math.max(0.0D, Math.min(1.0D, instability)) : 0.0D;
        double safeAge = Double.isFinite(ageInTicks) ? ageInTicks : 0.0D;

        double baseAngle = (Math.PI * 2.0D * sealIndex) / CRACK_PORTAL_SEAL_COUNT;
        double orbitSpeed = 0.045D + safeInstab * 0.055D;
        double angle = baseAngle + safeAge * orbitSpeed;
        double radius = CRACK_PORTAL_SEAL_ORBIT_RADIUS * (0.18D + 0.82D * safeOpen)
                + Math.sin(safeAge * 0.12D + sealIndex * 2.1D) * 0.08D;
        double y = 1.48D + Math.sin(safeAge * (0.09D + safeInstab * 0.06D) + sealIndex * 2.094D) * 0.36D;
        return new double[]{Math.cos(angle) * radius, y, Math.sin(angle) * radius};
    }

    /**
     * Normalized 0..1 progress for a countdown timer of {@code totalTicks} duration.
     */
    public static float computeSequenceProgress(int ticksRemaining, int totalTicks) {
        if (totalTicks <= 0) {
            return 1.0F;
        }
        float done = totalTicks - Math.max(0, Math.min(totalTicks, ticksRemaining));
        return Math.max(0.0F, Math.min(1.0F, done / (float) totalTicks));
    }

    /**
     * Normalized 0..1 progress through the Wither/Warden-style Awakening charge sequence.
     */
    public static float computeAwakeningProgress(int ticksRemaining) {
        return computeSequenceProgress(ticksRemaining, AWAKENING_DURATION_TICKS);
    }

    /**
     * Normalized 0..1 progress through the Ender-Dragon-style death disintegration sequence.
     */
    public static float computeDeathProgress(int elapsedDeathTicks) {
        if (DEATH_SEQUENCE_DURATION_TICKS <= 0) {
            return 1.0F;
        }
        return Math.max(0.0F, Math.min(1.0F, Math.max(0, elapsedDeathTicks) / (float) DEATH_SEQUENCE_DURATION_TICKS));
    }

    /**
     * Ease-out expanding ring radius for awakening, phase transition, and crystal nova shockwaves.
     */
    public static float computeShockwaveRadius(float progress, float maxRadius) {
        if (!Float.isFinite(progress) || !Float.isFinite(maxRadius) || maxRadius <= 0.0F) {
            return 0.0F;
        }
        float p = Math.max(0.0F, Math.min(1.0F, progress));
        float eased = 1.0F - (1.0F - p) * (1.0F - p);
        return eased * maxRadius;
    }

    /**
     * Distance-attenuated camera shake intensity for nearby players.
     */
    public static float computeCameraShakeIntensity(float baseIntensity, double distanceSq, double maxRange) {
        if (!Float.isFinite(baseIntensity) || baseIntensity <= 0.0F
                || !Double.isFinite(distanceSq) || !Double.isFinite(maxRange) || maxRange <= 0.0D) {
            return 0.0F;
        }
        double maxSq = maxRange * maxRange;
        if (distanceSq >= maxSq) {
            return 0.0F;
        }
        double dist = Math.sqrt(Math.max(0.0D, distanceSq));
        float falloff = (float) (1.0D - (dist / maxRange));
        return baseIntensity * falloff * falloff;
    }

    /**
     * Returns true when combat enters a higher active phase that deserves a transition roar & shockwave.
     */
    public static boolean isPhaseEscalation(Phase previous, Phase next) {
        if (next == null || next == Phase.WAITING || next == Phase.PHASE_1_THREADS_OF_DUSK) {
            return false;
        }
        if (previous == null) {
            return true;
        }
        return next.ordinal() > previous.ordinal();
    }

    /**
     * Returns true during dramatic invulnerable sequences (awakening, phase roar, or crack hide).
     */
    public static boolean isDramaticInvulnerableState(ActionState state) {
        return state == ActionState.AWAKENING
                || state == ActionState.PHASE_TRANSITION
                || state == ActionState.HIDDEN_IN_CRACKS
                || state == ActionState.DYING;
    }
}

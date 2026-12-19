package com.greenmine.hearthling.client.render;

/**
 * Pure-logic procedural animation curves for tool/weapon-specific swings, bow aiming,
 * hurt/flinch recoil, and subtle idle player-greeting motion.
 * Zero Minecraft or OpenGL dependencies so every curve is directly unit-testable.
 */
public final class ChibiAnimCurves {
    private static final float PI = (float) Math.PI;

    private ChibiAnimCurves() {}

    /** Tool/weapon swing archetype driving anticipation, strike arc, forearm snap, and torso twist. */
    public enum ToolSwingStyle {
        PICKAXE_OVERHEAD,
        AXE_CHOP,
        SWORD_SLASH,
        HOE_TILL,
        SHOVEL_SCOOP,
        STAFF_PULSE,
        FISHING_CAST,
        UNARMED_SLAM
    }

    /** Additive/target pose deltas returned by {@link #evaluateSwing}. */
    public record SwingPose(
            float armXRot,
            float armYRot,
            float armZRot,
            float forearmXRot,
            float forearmZRot,
            float torsoYRot,
            float torsoXRot,
            float bodyDropY
    ) {
        public static final SwingPose ZERO = new SwingPose(0, 0, 0, 0, 0, 0, 0, 0);
    }

    /** Two-handed bow aiming + release recoil pose. */
    public record BowAimPose(
            float rightArmXRot,
            float rightArmYRot,
            float rightArmZRot,
            float rightForearmXRot,
            float leftArmXRot,
            float leftArmYRot,
            float leftArmZRot,
            float leftForearmXRot,
            float torsoYRot
    ) {}

    /** Hurt/flinch recoil deltas driven by normalized remaining hurt progress in [0, 1]. */
    public record HurtFlinchPose(
            float torsoXRot,
            float headXRot,
            float armXRot,
            float armZRot,
            float bodyDropY
    ) {
        public static final HurtFlinchPose ZERO = new HurtFlinchPose(0, 0, 0, 0, 0);
    }

    /** Subtle idle greeting reaction when a player approaches a calm Earthling. */
    public record GreetingWavePose(
            float headZRot,
            float headXRot,
            float armZRot,
            float forearmZRot
    ) {}

    /**
     * Evaluates a 3-phase weapon/tool swing over {@code attackTime} in {@code [0, 1]}:
     * <ul>
     *   <li>Wind-up / anticipation ({@code 0.00..0.22}): raises/pulls back arm and counter-twists torso.</li>
     *   <li>Strike / snap ({@code 0.22..0.58}): crisp eased swing forward/across with forearm extension.</li>
     *   <li>Follow-through / recover ({@code 0.58..1.00}): soft overshoot settling back to zero.</li>
     * </ul>
     */
    public static SwingPose evaluateSwing(ToolSwingStyle style, float attackTime, float aimPitchRad) {
        float t = clamp01(attackTime);
        if (t <= 0.0001F || t >= 0.9999F) {
            return SwingPose.ZERO;
        }
        float upBias = Math.max(0.0F, -aimPitchRad) * 0.45F;

        // Smooth signed strike envelope: negative during wind-up, strong positive peak at strike, decays to 0
        float windup = smoothBell(t, 0.0F, 0.22F); // peak 1 at ~0.11
        float strike = smoothPulse(t, 0.16F, 0.44F, 1.0F); // rises fast 0.16->0.44, recovers 0.44->1.0
        float settle = smoothBell(t, 0.45F, 1.0F);

        return switch (style) {
            case PICKAXE_OVERHEAD -> new SwingPose(
                    -windup * 1.15F - strike * 1.48F - upBias * strike,
                    -0.16F * strike,
                    0.12F * windup + 0.08F * strike,
                    -0.55F * windup - 0.18F * strike + 0.12F * settle,
                    0.0F,
                    -0.22F * windup + 0.26F * strike,
                    -0.10F * windup + 0.18F * strike,
                    1.2F * strike
            );
            case AXE_CHOP -> new SwingPose(
                    -windup * 1.05F - strike * 1.32F - upBias * strike * 0.7F,
                    -0.38F * windup + 0.42F * strike,
                    0.34F * windup - 0.16F * strike,
                    -0.50F * windup - 0.12F * strike,
                    0.0F,
                    -0.36F * windup + 0.44F * strike,
                    -0.08F * windup + 0.16F * strike,
                    1.0F * strike
            );
            case SWORD_SLASH -> new SwingPose(
                    -windup * 0.55F - strike * 1.18F - upBias * strike * 0.4F,
                    -0.78F * windup + 0.92F * strike,
                    0.56F * windup - 0.42F * strike,
                    -0.42F * windup - 0.14F * strike,
                    -0.22F * strike,
                    -0.46F * windup + 0.54F * strike,
                    0.04F * strike,
                    0.7F * strike
            );
            case HOE_TILL -> new SwingPose(
                    -windup * 0.72F - strike * 1.05F,
                    -0.10F * strike,
                    0.08F * windup,
                    -0.46F * windup - 0.24F * strike,
                    0.0F,
                    -0.14F * windup + 0.18F * strike,
                    0.24F * strike,
                    1.4F * strike
            );
            case SHOVEL_SCOOP -> new SwingPose(
                    -windup * 0.40F - strike * 1.10F,
                    0.12F * windup - 0.18F * strike,
                    0.14F * strike,
                    -0.62F * windup - 0.20F * strike,
                    0.0F,
                    0.14F * windup - 0.20F * strike,
                    0.16F * strike,
                    0.9F * strike
            );
            case STAFF_PULSE -> new SwingPose(
                    -windup * 0.45F - strike * 0.85F - upBias * 0.5F,
                    -0.12F * strike,
                    0.16F * strike,
                    -0.28F * strike,
                    0.0F,
                    -0.10F * windup + 0.18F * strike,
                    -0.08F * windup + 0.08F * strike,
                    0.4F * strike
            );
            case FISHING_CAST -> new SwingPose(
                    -windup * 1.25F - strike * 1.35F,
                    0.0F,
                    0.06F * windup,
                    -0.65F * windup - 0.10F * strike,
                    0.0F,
                    -0.18F * windup + 0.24F * strike,
                    -0.12F * windup + 0.12F * strike,
                    0.5F * strike
            );
            case UNARMED_SLAM -> new SwingPose(
                    -windup * 0.85F - strike * 1.42F - upBias * strike * 0.5F,
                    -0.24F * strike,
                    0.20F * windup,
                    -0.44F * windup - 0.22F * strike,
                    0.0F,
                    -0.28F * windup + 0.34F * strike,
                    -0.06F * windup + 0.14F * strike,
                    0.9F * strike
            );
        };
    }

    /**
     * Evaluates a crisp two-handed bow aim pose with draw tension and release recoil.
     *
     * @param drawProgress   0..1 pull progress (higher pulls drawing hand slightly closer)
     * @param releaseRecoil  0..1 snap-back impulse right after firing an arrow
     */
    public static BowAimPose evaluateBowAim(
            float drawProgress,
            float releaseRecoil,
            float headXRotRad,
            float headYRotRad
    ) {
        float draw = clamp01(drawProgress);
        float recoil = clamp01(releaseRecoil);

        float rightArmX = -1.46F + headXRotRad * 0.55F - recoil * 0.24F;
        float rightArmY = -0.10F + headYRotRad * 0.45F - draw * 0.08F;
        float rightArmZ = 0.06F + recoil * 0.08F;
        float rightForearmX = -0.14F - draw * 0.08F - recoil * 0.18F;

        float leftArmX = -1.48F + headXRotRad * 0.55F - draw * 0.10F;
        float leftArmY = 0.46F + headYRotRad * 0.45F + draw * 0.18F;
        float leftArmZ = -0.06F;
        float leftForearmX = -0.18F - draw * 0.52F + recoil * 0.32F;

        float torsoY = 0.18F + draw * 0.10F;

        return new BowAimPose(
                rightArmX, rightArmY, rightArmZ, rightForearmX,
                leftArmX, leftArmY, leftArmZ, leftForearmX,
                torsoY
        );
    }

    /**
     * Evaluates a snappy backward hurt/flinch recoil.
     *
     * @param hurtProgress 0 (no recoil) to 1 (peak impact frame)
     */
    public static HurtFlinchPose evaluateHurtFlinch(float hurtProgress) {
        float h = clamp01(hurtProgress);
        if (h <= 0.0001F) {
            return HurtFlinchPose.ZERO;
        }
        float eased = h * h;
        return new HurtFlinchPose(
                -0.22F * eased,
                -0.18F * eased,
                -0.38F * eased,
                0.28F * eased,
                1.1F * eased
        );
    }

    /**
     * Evaluates a subtle playful greeting tilt & wrist wave when a player looks near an idle Earthling.
     */
    public static GreetingWavePose evaluateGreetingWave(float phase) {
        float p = Math.max(0.0F, phase);
        float wave = (float) Math.sin(p * 14.0F);
        float tilt = (float) Math.sin(p * 6.0F);
        return new GreetingWavePose(
                0.10F + tilt * 0.05F,
                -0.05F,
                -2.08F + wave * 0.18F,
                -0.24F + wave * 0.28F
        );
    }

    /** Smooth bell curve over {@code [start, end]} peaking at 1.0 in the midpoint. */
    private static float smoothBell(float t, float start, float end) {
        if (t <= start || t >= end) {
            return 0.0F;
        }
        float u = (t - start) / (end - start);
        float s = (float) Math.sin(u * PI);
        return s * s;
    }

    /** Asymmetric fast-rise / smooth-settle pulse peaking at 1.0 at {@code peak}. */
    private static float smoothPulse(float t, float start, float peak, float end) {
        if (t <= start || t >= end) {
            return 0.0F;
        }
        if (t < peak) {
            float u = (t - start) / Math.max(1e-4F, peak - start);
            // Fast ease-out quad for crisp strike snap
            return 1.0F - (1.0F - u) * (1.0F - u);
        }
        float u = (t - peak) / Math.max(1e-4F, end - peak);
        float cos = (float) Math.cos(u * PI * 0.5F);
        return cos * cos;
    }

    private static float clamp01(float v) {
        if (Float.isNaN(v) || v <= 0.0F) return 0.0F;
        return Math.min(1.0F, v);
    }
}

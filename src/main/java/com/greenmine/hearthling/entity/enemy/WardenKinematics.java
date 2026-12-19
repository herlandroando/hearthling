package com.greenmine.hearthling.entity.enemy;

import com.greenmine.hearthling.entity.enemy.EclipseWardenLogic.ActionState;

/**
 * Pure-Java easing, blending, and analytical 2-bone arm IK helpers for the Eclipse Warden.
 * Coordinate convention matches Minecraft ModelPart space: +X = entity left, +Y = down, -Z = forward.
 * Rotations match ModelPart's ZYX Euler composition (R = Rz * Ry * Rx).
 */
public final class WardenKinematics {
    public static final float UPPER_ARM_LENGTH = 22.0F;
    public static final float FOREARM_GRIP_LENGTH = 23.0F;

    /** Solved left-arm joint rotations matching ModelPart.xRot/yRot/zRot and forearm xRot. */
    public record ArmIkResult(float shoulderXRot, float shoulderYRot, float shoulderZRot, float elbowXRot) {}

    private WardenKinematics() {}

    public static float clamp(float value, float min, float max) {
        return value < min ? min : Math.min(value, max);
    }

    public static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    public static float lerpAngle(float a, float b, float t) {
        float diff = wrapRadians(b - a);
        return a + diff * t;
    }

    public static float wrapRadians(float angle) {
        float twoPi = (float) (Math.PI * 2.0D);
        float res = angle % twoPi;
        if (res >= Math.PI) res -= twoPi;
        if (res < -Math.PI) res += twoPi;
        return res;
    }

    public static float easeInCubic(float t) {
        float c = clamp(t, 0.0F, 1.0F);
        return c * c * c;
    }

    public static float easeOutCubic(float t) {
        float c = clamp(t, 0.0F, 1.0F);
        float inv = 1.0F - c;
        return 1.0F - inv * inv * inv;
    }

    public static float easeInOutSine(float t) {
        float c = clamp(t, 0.0F, 1.0F);
        return (float) (0.5D * (1.0D - Math.cos(Math.PI * c)));
    }

    public static float easeOutExpo(float t) {
        float c = clamp(t, 0.0F, 1.0F);
        if (c >= 1.0F) return 1.0F;
        return (float) (1.0D - Math.pow(2.0D, -10.0D * c));
    }

    public static float easeOutBack(float t) {
        float c = clamp(t, 0.0F, 1.0F);
        float c1 = 1.70158F;
        float c3 = c1 + 1.0F;
        float m = c - 1.0F;
        return 1.0F + c3 * m * m * m + c1 * m * m;
    }

    /**
     * Smoothly determines how tightly the left gauntlet tracks the halberd shaft (0 = free arm, 1 = locked on shaft).
     */
    public static float twoHandGripStrength(ActionState state, float progress) {
        float p = clamp(progress, 0.0F, 1.0F);
        return switch (state) {
            case VOLLEY_WINDUP -> 1.0F - easeOutCubic(clamp(p * 2.5F, 0.0F, 1.0F));
            case VOLLEY_RECOVERY -> easeInOutSine(p);
            case STAGGERED -> 0.0F;
            default -> 1.0F;
        };
    }

    /**
     * Computes slash ribbon trail opacity envelope across active strike and early follow-through.
     */
    public static float computeTrailIntensity(ActionState state, float progress) {
        float p = clamp(progress, 0.0F, 1.0F);
        return switch (state) {
            case CLEAVE_STRIKE, MELEE_SWEEP_STRIKE, MELEE_BACKHAND_STRIKE -> {
                if (p < 0.12F) yield p / 0.12F;
                if (p > 0.85F) yield lerp(1.0F, 0.65F, (p - 0.85F) / 0.15F);
                yield 1.0F;
            }
            case RIFT_SLAM_STRIKE -> {
                if (p < 0.10F) yield p / 0.10F;
                yield 1.0F;
            }
            case MELEE_THRUST_STRIKE -> {
                if (p < 0.15F) yield p / 0.15F;
                yield lerp(0.95F, 0.45F, p);
            }
            case CLEAVE_RECOVERY, MELEE_SWEEP_RECOVERY, MELEE_BACKHAND_RECOVERY ->
                    p < 0.35F ? lerp(0.65F, 0.0F, p / 0.35F) : 0.0F;
            case RIFT_SLAM_RECOVERY ->
                    p < 0.25F ? lerp(0.85F, 0.0F, p / 0.25F) : 0.0F;
            case MELEE_THRUST_RECOVERY ->
                    p < 0.25F ? lerp(0.45F, 0.0F, p / 0.25F) : 0.0F;
            default -> 0.0F;
        };
    }

    /**
     * Analytical 2-bone IK solver for the Warden's left arm in torso-local space.
     * Upper arm local +Y points down shoulder->elbow; negative elbow xRot bends forearm toward local -Z.
     */
    public static ArmIkResult solveLeftArmToTarget(
            float shoulderX, float shoulderY, float shoulderZ,
            float targetX, float targetY, float targetZ,
            float upperLen, float lowerLen
    ) {
        return solveArmToTarget(shoulderX, shoulderY, shoulderZ, targetX, targetY, targetZ,
                upperLen, lowerLen, 0.72F, 0.42F, 0.55F);
    }

    /**
     * Generalized analytical 2-bone IK solver with configurable elbow pole vector.
     */
    public static ArmIkResult solveArmToTarget(
            float shoulderX, float shoulderY, float shoulderZ,
            float targetX, float targetY, float targetZ,
            float upperLen, float lowerLen,
            float poleX, float poleY, float poleZ
    ) {
        float dx = targetX - shoulderX;
        float dy = targetY - shoulderY;
        float dz = targetZ - shoulderZ;
        float rawDist = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);

        float minReach = Math.abs(upperLen - lowerLen) + 0.5F;
        float maxReach = (upperLen + lowerLen) * 0.995F;

        float tx, ty, tz;
        if (rawDist < 1.0E-4F) {
            tx = 0.0F;
            ty = 1.0F;
            tz = 0.0F;
        } else {
            tx = dx / rawDist;
            ty = dy / rawDist;
            tz = dz / rawDist;
        }

        float d = clamp(rawDist, minReach, maxReach);

        // Law of cosines for elbow flexion (0 = straight, PI = folded)
        float cosElbowInt = clamp((upperLen * upperLen + lowerLen * lowerLen - d * d) / (2.0F * upperLen * lowerLen), -1.0F, 1.0F);
        float elbowFlex = (float) Math.PI - (float) Math.acos(cosElbowInt);
        float elbowXRot = -elbowFlex; // negative xRot bends forearm toward local -Z

        // Law of cosines for shoulder angle away from target axis
        float cosGamma = clamp((upperLen * upperLen + d * d - lowerLen * lowerLen) / (2.0F * upperLen * d), -1.0F, 1.0F);
        float gamma = (float) Math.acos(cosGamma);
        float sinGamma = (float) Math.sin(gamma);

        // Project pole vector perpendicular to target direction
        float pDotT = poleX * tx + poleY * ty + poleZ * tz;
        float px = poleX - pDotT * tx;
        float py = poleY - pDotT * ty;
        float pz = poleZ - pDotT * tz;
        float pLen = (float) Math.sqrt(px * px + py * py + pz * pz);
        if (pLen < 1.0E-4F) {
            // Fallback orthogonal vector
            float fx = Math.abs(tx) < 0.9F ? 1.0F : 0.0F;
            float fy = Math.abs(tx) < 0.9F ? 0.0F : 1.0F;
            float fDotT = fx * tx + fy * ty;
            px = fx - fDotT * tx;
            py = fy - fDotT * ty;
            pz = -fDotT * tz;
            pLen = (float) Math.sqrt(px * px + py * py + pz * pz);
        }
        px /= pLen;
        py /= pLen;
        pz /= pLen;

        // Upper arm local +Y axis (shoulder -> elbow)
        float ux = tx * cosGamma + px * sinGamma;
        float uy = ty * cosGamma + py * sinGamma;
        float uz = tz * cosGamma + pz * sinGamma;
        float uLen = (float) Math.sqrt(ux * ux + uy * uy + uz * uz);
        if (uLen > 1.0E-5F) {
            ux /= uLen;
            uy /= uLen;
            uz /= uLen;
        } else {
            ux = 0.0F;
            uy = 1.0F;
            uz = 0.0F;
        }

        // Upper arm local -Z points toward the target side of u (so negative elbowXRot folds back toward target)
        float tDotU = tx * ux + ty * uy + tz * uz;
        float nzx = tx - tDotU * ux;
        float nzy = ty - tDotU * uy;
        float nzz = tz - tDotU * uz;
        float nzLen = (float) Math.sqrt(nzx * nzx + nzy * nzy + nzz * nzz);
        float zx, zy, zz;
        if (nzLen < 1.0E-4F) {
            // Nearly straight arm: use negative pole direction for +Z
            zx = -px;
            zy = -py;
            zz = -pz;
        } else {
            zx = -nzx / nzLen;
            zy = -nzy / nzLen;
            zz = -nzz / nzLen;
        }

        // Right-handed local +X = +Y x +Z
        float xx = uy * zz - uz * zy;
        float xy = uz * zx - ux * zz;
        float xz = ux * zy - uy * zx;
        float xLen = (float) Math.sqrt(xx * xx + xy * xy + xz * xz);
        if (xLen > 1.0E-5F) {
            xx /= xLen;
            xy /= xLen;
            xz /= xLen;
        }

        // Rotation matrix R = [colX | colY | colZ] = Rz(z) * Ry(y) * Rx(x)
        // Row 2 = [-sin(y), cos(y)*sin(x), cos(y)*cos(x)]
        // Row 0..1 col 0 = [cos(z)*cos(y), sin(z)*cos(y)]
        float r20 = clamp(-xz, -1.0F, 1.0F);
        float r21 = uz;
        float r22 = zz;
        float r10 = xy;
        float r00 = xx;

        float yRot = (float) Math.asin(r20);
        float cosY = (float) Math.cos(yRot);
        float xRot;
        float zRot;
        if (Math.abs(cosY) > 1.0E-4F) {
            xRot = (float) Math.atan2(r21, r22);
            zRot = (float) Math.atan2(r10, r00);
        } else {
            // Gimbal lock
            zRot = 0.0F;
            float r12 = zy;
            float r11 = uy;
            xRot = (float) Math.atan2(-r12, r11);
        }

        if (!Float.isFinite(xRot) || !Float.isFinite(yRot) || !Float.isFinite(zRot) || !Float.isFinite(elbowXRot)) {
            return new ArmIkResult(0.0F, 0.0F, 0.0F, -0.25F);
        }
        return new ArmIkResult(xRot, yRot, zRot, elbowXRot);
    }

    /**
     * Computes forward kinematics hand position in torso-local space for testing & validation.
     * Matches ModelPart's ZYX rotation order (Rz * Ry * Rx).
     */
    public static float[] forwardKinematicsHand(
            float shoulderX, float shoulderY, float shoulderZ,
            ArmIkResult ik, float upperLen, float lowerLen
    ) {
        // Forearm tip in upper-arm local space
        float ly = upperLen + lowerLen * (float) Math.cos(ik.elbowXRot());
        float lz = lowerLen * (float) Math.sin(ik.elbowXRot());
        float lx = 0.0F;

        // Rotate by Rx(xRot)
        float cx = (float) Math.cos(ik.shoulderXRot());
        float sx = (float) Math.sin(ik.shoulderXRot());
        float y1 = ly * cx - lz * sx;
        float z1 = ly * sx + lz * cx;
        float x1 = lx;

        // Rotate by Ry(yRot)
        float cy = (float) Math.cos(ik.shoulderYRot());
        float sy = (float) Math.sin(ik.shoulderYRot());
        float x2 = x1 * cy + z1 * sy;
        float z2 = -x1 * sy + z1 * cy;
        float y2 = y1;

        // Rotate by Rz(zRot)
        float cz = (float) Math.cos(ik.shoulderZRot());
        float sz = (float) Math.sin(ik.shoulderZRot());
        float x3 = x2 * cz - y2 * sz;
        float y3 = x2 * sz + y2 * cz;
        float z3 = z2;

        return new float[]{shoulderX + x3, shoulderY + y3, shoulderZ + z3};
    }
}

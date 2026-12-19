package com.greenmine.hearthling.client.render;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Pure-logic hand attachment, grip transform, and bone-space anchoring math shared by
 * both sculpted chibi rigs ({@link EarthlingModel} and {@link HollowHuskModel}).
 *
 * <p>Both rigs define their forearm stone fist mesh from y = 7.8 to 12.2 model units (1/16 block),
 * centered at {@code (0.0, 10.0, 0.0)} model units = {@code (0.0F, 0.625F, 0.0F)} in forearm bone space.
 * Keeping {@code translateToHand} unscaled at the exact fist center prevents vanilla
 * {@code ItemInHandLayer}'s hardcoded {@code translate(±1/16, 0.125F, -0.625F)} from being multiplied
 * by the item scale factor and floating the weapon down by the boots.</p>
 */
public final class ChibiHandGripMath {
    /** Model units per block (16 model units = 1 block before entity scale). */
    public static final float MODEL_UNITS_PER_BLOCK = 16.0F;

    /** Exact center of the sculpted stone fist in forearm bone space (1/16 block units). */
    public static final float FIST_CENTER_X = 0.0F;
    public static final float FIST_CENTER_Y = 10.0F / MODEL_UNITS_PER_BLOCK; // 0.625F
    public static final float FIST_CENTER_Z = 0.0F;

    /** Sculpted stone fist Y bounds in forearm bone space (for verification tests). */
    public static final float FIST_MIN_Y = 7.8F / MODEL_UNITS_PER_BLOCK;
    public static final float FIST_MAX_Y = 12.2F / MODEL_UNITS_PER_BLOCK;

    /** Default readable chibi held-item scale (~0.59x vanilla world size at 0.25x entity scale). */
    public static final float DEFAULT_ITEM_SCALE = 2.35F;

    /** Vanilla LivingEntityRenderer vertical anchor offset before entity scale. */
    public static final float ENTITY_BASE_Y_OFFSET = 1.501F;

    private ChibiHandGripMath() {}

    /** Item display category determining wrist angle, grip offset, and scale inside the fist. */
    public enum ItemGripStyle {
        HANDHELD_TOOL,
        SWORD,
        BOW,
        STAFF,
        FISHING_ROD,
        ORB_OR_ITEM,
        BLOCK
    }

    /**
     * Local transform applied after {@code translateToHand} + vanilla's base
     * {@code XP(-90°)} and {@code YP(180°)} hand-orientation alignment.
     *
     * <p>Translation is applied in post-rotation item space BEFORE scaling so the grip handle
     * stays welded squarely inside the stone fist regardless of {@code scale}.</p>
     */
    public record GripTransform(
            float tx,
            float ty,
            float tz,
            float rotXDeg,
            float rotYDeg,
            float rotZDeg,
            float scale
    ) {}

    /**
     * Bone transform snapshot mirroring Minecraft's {@code ModelPart} fields (pos in model units,
     * Euler rotations in radians applied in {@code ZYX} order matching {@code ModelPart.translateAndRotate}).
     */
    public record BonePose(float x, float y, float z, float xRot, float yRot, float zRot) {
        public void applyTo(Matrix4f mat) {
            mat.translate(x / MODEL_UNITS_PER_BLOCK, y / MODEL_UNITS_PER_BLOCK, z / MODEL_UNITS_PER_BLOCK);
            if (xRot != 0.0F || yRot != 0.0F || zRot != 0.0F) {
                mat.rotateZYX(zRot, yRot, xRot);
            }
        }
    }

    /**
     * Computes the exact grip transform for an item held inside the chibi stone fist.
     * Unlike vanilla {@code ItemInHandLayer}, this never injects the {@code -0.625F} Z-shift.
     */
    public static GripTransform computeGrip(ItemGripStyle style, boolean isLeftHand) {
        float sideSign = isLeftHand ? -1.0F : 1.0F;
        return switch (style) {
            case SWORD -> new GripTransform(
                    0.0F, 0.05F, -0.02F,
                    0.0F, 0.0F, sideSign * 2.0F,
                    DEFAULT_ITEM_SCALE
            );
            case HANDHELD_TOOL -> new GripTransform(
                    0.0F, 0.04F, -0.02F,
                    0.0F, 0.0F, 0.0F,
                    DEFAULT_ITEM_SCALE
            );
            case STAFF -> new GripTransform(
                    0.0F, 0.03F, -0.01F,
                    0.0F, 0.0F, 0.0F,
                    2.45F
            );
            case BOW -> new GripTransform(
                    sideSign * 0.01F, 0.04F, 0.0F,
                    0.0F, 0.0F, 0.0F,
                    2.35F
            );
            case FISHING_ROD -> new GripTransform(
                    0.0F, 0.05F, -0.02F,
                    -6.0F, 0.0F, 0.0F,
                    2.35F
            );
            case BLOCK -> new GripTransform(
                    0.0F, 0.02F, -0.06F,
                    0.0F, 0.0F, 0.0F,
                    2.20F
            );
            case ORB_OR_ITEM -> new GripTransform(
                    0.0F, 0.03F, -0.04F,
                    0.0F, 0.0F, 0.0F,
                    2.25F
            );
        };
    }

    /**
     * Composes a chain of {@link BonePose}s and transforms a local bone point (in 1/16 block units)
     * into pre-scale model space (matching {@code bodyRoot -> arm -> forearm -> point}).
     */
    public static Vector3f transformBonePoint(float localX, float localY, float localZ, BonePose... chain) {
        Matrix4f mat = new Matrix4f();
        for (BonePose bone : chain) {
            if (bone != null) {
                bone.applyTo(mat);
            }
        }
        return mat.transformPosition(new Vector3f(localX, localY, localZ));
    }

    /**
     * Converts a point in unscaled model space (1/16 block units, +Y down, -Z forward) into
     * entity-local world coordinates (blocks relative to entity origin, +Y up, facing yaw).
     * Mirrors Minecraft's {@code LivingEntityRenderer} transform order:
     * {@code rotateY(180° - bodyYaw) * scale(-sxz, -sy, sxz) * translate(0, -1.501F, 0)}.
     */
    public static Vector3f modelPointToEntityLocal(
            Vector3f modelPoint,
            float scaleXZ,
            float scaleY,
            float bodyYawDeg
    ) {
        float px = -scaleXZ * modelPoint.x;
        float py = scaleY * (ENTITY_BASE_Y_OFFSET - modelPoint.y);
        float pz = scaleXZ * modelPoint.z;

        float rad = (180.0F - bodyYawDeg) * ((float) Math.PI / 180.0F);
        float cos = (float) Math.cos(rad);
        float sin = (float) Math.sin(rad);

        // Rotate around +Y by rad: x' = x*cos + z*sin, z' = -x*sin + z*cos
        float wx = px * cos + pz * sin;
        float wz = -px * sin + pz * cos;
        return new Vector3f(wx, py, wz);
    }

    /**
     * Computes a local point attached to the fist center with an extra offset in fist-local
     * model units (useful for fishing rod tips or handheld emitters).
     */
    public static Vector3f computeHandPointInEntitySpace(
            float scaleXZ,
            float scaleY,
            float bodyYawDeg,
            float extraLocalX,
            float extraLocalY,
            float extraLocalZ,
            BonePose bodyRoot,
            BonePose upperArm,
            BonePose forearm
    ) {
        Vector3f modelPos = transformBonePoint(
                FIST_CENTER_X + extraLocalX,
                FIST_CENTER_Y + extraLocalY,
                FIST_CENTER_Z + extraLocalZ,
                bodyRoot, upperArm, forearm
        );
        return modelPointToEntityLocal(modelPos, scaleXZ, scaleY, bodyYawDeg);
    }
}

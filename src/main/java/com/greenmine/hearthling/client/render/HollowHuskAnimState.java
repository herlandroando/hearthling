package com.greenmine.hearthling.client.render;

import com.greenmine.hearthling.client.render.ChibiAnimCurves.ToolSwingStyle;
import com.greenmine.hearthling.entity.enemy.HollowHuskEntity;
import net.minecraft.util.Mth;

/**
 * Pure client-side per-entity procedural animation accumulator for {@link HollowHuskModel}
 * (and {@link HollowMysticRenderer}). Stored in a {@code WeakHashMap} inside
 * {@link HollowHuskRenderer} and cleared on logout to preserve strict client/server separation.
 */
public final class HollowHuskAnimState {
    private int lastTickCount = Integer.MIN_VALUE;
    private boolean prevSwinging = false;
    private ToolSwingStyle activeSwingStyle = ToolSwingStyle.UNARMED_SLAM;

    public float prevBowAimWeight;
    public float bowAimWeight;

    public float prevBowDrawProgress;
    public float bowDrawProgress;

    public float prevBowReleaseRecoil;
    public float bowReleaseRecoil;

    public float prevCastWeight;
    public float castWeight;

    public float prevGrappleWeight;
    public float grappleWeight;

    public float prevChaseLean;
    public float chaseLean;

    public float prevHurtRecoil;
    public float hurtRecoil;

    public float prevSkirtFlare;
    public float skirtFlare;

    /**
     * Advances state deterministically at most once per entity tick regardless of frame rate.
     */
    public void updateIfNewTick(HollowHuskEntity entity) {
        if (entity.tickCount == lastTickCount) {
            return;
        }
        lastTickCount = entity.tickCount;

        prevBowAimWeight = bowAimWeight;
        prevBowDrawProgress = bowDrawProgress;
        prevBowReleaseRecoil = bowReleaseRecoil;
        prevCastWeight = castWeight;
        prevGrappleWeight = grappleWeight;
        prevChaseLean = chaseLean;
        prevHurtRecoil = hurtRecoil;
        prevSkirtFlare = skirtFlare;

        boolean aimingBow = entity.isAimingBow();
        bowAimWeight = Mth.lerp(0.28F, bowAimWeight, aimingBow ? 1.0F : 0.0F);
        if (aimingBow) {
            bowDrawProgress = Math.min(1.0F, bowDrawProgress + 0.045F);
        } else {
            bowDrawProgress = Mth.lerp(0.35F, bowDrawProgress, 0.0F);
        }

        // Detect swing start for bow release recoil & caching swing style
        boolean swinging = entity.swinging && entity.swingTime <= 1;
        if (swinging && !prevSwinging) {
            activeSwingStyle = ChibiItemInHandLayer.classifySwingStyle(entity.getMainHandItem());
            if (aimingBow || ChibiItemInHandLayer.classifyGripStyle(entity.getMainHandItem()) == ChibiHandGripMath.ItemGripStyle.BOW) {
                bowReleaseRecoil = 1.0F;
                bowDrawProgress = 0.0F;
            }
        }
        prevSwinging = swinging;
        bowReleaseRecoil = Mth.lerp(0.32F, bowReleaseRecoil, 0.0F);

        boolean casting = entity.getCastingTicks() > 0;
        castWeight = Mth.lerp(0.30F, castWeight, casting ? 1.0F : 0.0F);

        boolean grappling = entity.isGrappleActive();
        grappleWeight = Mth.lerp(0.34F, grappleWeight, grappling ? 1.0F : 0.0F);

        double horizSpeed = Math.hypot(entity.getDeltaMovement().x, entity.getDeltaMovement().z);
        float targetLean = (entity.isAggressive() && !aimingBow && !casting)
                ? Mth.clamp((float) (horizSpeed * 3.6D), 0.0F, 1.0F)
                : 0.0F;
        chaseLean = Mth.lerp(0.20F, chaseLean, targetLean);

        float targetHurt = entity.hurtTime > 0 ? Mth.clamp(entity.hurtTime / 10.0F, 0.0F, 1.0F) : 0.0F;
        hurtRecoil = Mth.lerp(0.55F, hurtRecoil, targetHurt);

        float targetFlare = Mth.clamp((float) (horizSpeed * 0.75D + (grappling ? 0.16D : 0.0D) + (casting ? 0.12D : 0.0D)), 0.0F, 0.48F);
        skirtFlare = Mth.lerp(0.25F, skirtFlare, targetFlare);
    }

    public ToolSwingStyle getActiveSwingStyle(HollowHuskEntity entity) {
        if (!entity.swinging) {
            return ChibiItemInHandLayer.classifySwingStyle(entity.getMainHandItem());
        }
        return activeSwingStyle;
    }

    public float getBowAimWeight(float pt) { return Mth.lerp(pt, prevBowAimWeight, bowAimWeight); }
    public float getBowDrawProgress(float pt) { return Mth.lerp(pt, prevBowDrawProgress, bowDrawProgress); }
    public float getBowReleaseRecoil(float pt) { return Mth.lerp(pt, prevBowReleaseRecoil, bowReleaseRecoil); }
    public float getCastWeight(float pt) { return Mth.lerp(pt, prevCastWeight, castWeight); }
    public float getGrappleWeight(float pt) { return Mth.lerp(pt, prevGrappleWeight, grappleWeight); }
    public float getChaseLean(float pt) { return Mth.lerp(pt, prevChaseLean, chaseLean); }
    public float getHurtRecoil(float pt) { return Mth.lerp(pt, prevHurtRecoil, hurtRecoil); }
    public float getSkirtFlare(float pt) { return Mth.lerp(pt, prevSkirtFlare, skirtFlare); }
}

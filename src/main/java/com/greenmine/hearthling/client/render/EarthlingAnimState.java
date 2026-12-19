package com.greenmine.hearthling.client.render;

import com.greenmine.hearthling.client.render.ChibiAnimCurves.ToolSwingStyle;
import com.greenmine.hearthling.earthling.EarthlingActionAnim;
import com.greenmine.hearthling.earthling.mobility.GolemLiftMode;
import com.greenmine.hearthling.entity.EarthlingEntity;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.phys.Vec3;

/**
 * Client-side per-entity procedural animation accumulator for smooth partialTick interpolation
 * (eye blinking, hair/ahoge & skirt inertia, expressive idle stance blending, spring coil squash,
 * landing cushion, vine grapple, eating, confused, cozy resting, happy wave, orb carry, and movement lean).
 */
public final class EarthlingAnimState {
    public float prevGrappleWeight;
    public float grappleWeight;

    public float prevSpringCoilWeight;
    public float springCoilWeight;

    public float prevAirborneWeight;
    public float airborneWeight;

    public float prevLandingSquash;
    public float landingSquash;

    public float prevBlinkProgress;
    public float blinkProgress;

    public float prevHairSwayX;
    public float hairSwayX;

    public float prevHairSwayZ;
    public float hairSwayZ;

    public float prevAhogeBounce;
    public float ahogeBounce;

    public float prevSkirtFlare;
    public float skirtFlare;

    public float prevEatWeight;
    public float eatWeight;
    public float prevEatPhase;
    public float eatPhase;

    public float prevConfusedWeight;
    public float confusedWeight;

    public float prevHappyWeight;
    public float happyWeight;
    public float prevHappyPhase;
    public float happyPhase;

    public float prevRestingWeight;
    public float restingWeight;

    public float prevCarryWeight;
    public float carryWeight;

    public float prevTendWeight;
    public float tendWeight;

    public float prevCastWeight;
    public float castWeight;
    public float prevCastPhase;
    public float castPhase;

    public float prevMoveLean;
    public float moveLean;

    public float prevIdlePoseWeight;
    public float idlePoseWeight;

    public float prevHurtRecoilWeight;
    public float hurtRecoilWeight;

    public float prevGuardAlertWeight;
    public float guardAlertWeight;

    public float prevScaredWeight;
    public float scaredWeight;

    public float prevBowAimWeight;
    public float bowAimWeight;
    public float prevBowDrawProgress;
    public float bowDrawProgress;
    public float prevBowReleaseRecoil;
    public float bowReleaseRecoil;

    public float prevGreetingWeight;
    public float greetingWeight;
    public float prevGreetingPhase;
    public float greetingPhase;

    public float prevFishingTugWeight;
    public float fishingTugWeight;

    private int blinkCooldown = 50;
    private int blinkTicksRemaining = 0;
    private int lastActionAnimId = 0;
    private boolean prevSwinging = false;
    private ToolSwingStyle activeSwingStyle = ToolSwingStyle.UNARMED_SLAM;
    private int greetingTicksRemaining = 0;
    private int greetingCooldown = 40;
    private int fishingTugTicks = 0;

    public void tick(EarthlingEntity entity) {
        prevGrappleWeight = grappleWeight;
        prevSpringCoilWeight = springCoilWeight;
        prevAirborneWeight = airborneWeight;
        prevLandingSquash = landingSquash;
        prevBlinkProgress = blinkProgress;
        prevHairSwayX = hairSwayX;
        prevHairSwayZ = hairSwayZ;
        prevAhogeBounce = ahogeBounce;
        prevSkirtFlare = skirtFlare;

        prevEatWeight = eatWeight;
        prevEatPhase = eatPhase;
        prevConfusedWeight = confusedWeight;
        prevHappyWeight = happyWeight;
        prevHappyPhase = happyPhase;
        prevRestingWeight = restingWeight;
        prevCarryWeight = carryWeight;
        prevTendWeight = tendWeight;
        prevCastWeight = castWeight;
        prevCastPhase = castPhase;
        prevMoveLean = moveLean;
        prevIdlePoseWeight = idlePoseWeight;
        prevHurtRecoilWeight = hurtRecoilWeight;
        prevGuardAlertWeight = guardAlertWeight;
        prevScaredWeight = scaredWeight;
        prevBowAimWeight = bowAimWeight;
        prevBowDrawProgress = bowDrawProgress;
        prevBowReleaseRecoil = bowReleaseRecoil;
        prevGreetingWeight = greetingWeight;
        prevGreetingPhase = greetingPhase;
        prevFishingTugWeight = fishingTugWeight;

        GolemLiftMode mode = entity.getLiftMode();

        float targetGrapple = mode.isGrapple() ? 1.0F : 0.0F;
        grappleWeight = Mth.lerp(0.32F, grappleWeight, targetGrapple);

        float targetCoil = (mode == GolemLiftMode.SPRING_COIL) ? 1.0F : 0.0F;
        springCoilWeight = Mth.lerp(0.45F, springCoilWeight, targetCoil);

        boolean airborne = !entity.onGround() && !mode.isGrapple();
        airborneWeight = Mth.lerp(0.28F, airborneWeight, airborne ? 1.0F : 0.0F);

        float targetSquash = (mode == GolemLiftMode.SAFE_LANDING) ? 1.0F : 0.0F;
        landingSquash = Mth.lerp(0.40F, landingSquash, targetSquash);

        // Restart transient phase when server bumps actionAnimId
        int animId = entity.getActionAnimId();
        EarthlingActionAnim actionAnim = entity.getActionAnim();
        if (animId != lastActionAnimId) {
            lastActionAnimId = animId;
            if (actionAnim == EarthlingActionAnim.EAT) {
                eatPhase = 0.0F;
                prevEatPhase = 0.0F;
            } else if (actionAnim == EarthlingActionAnim.HAPPY) {
                happyPhase = 0.0F;
                prevHappyPhase = 0.0F;
            } else if (actionAnim == EarthlingActionAnim.CAST) {
                castPhase = 0.0F;
                prevCastPhase = 0.0F;
            }
        }

        EarthlingActionAnim.EffectivePose pose = EarthlingActionAnim.resolvePose(
                entity.isGrappleActive() || mode.isGrapple(),
                actionAnim,
                entity.getWorkState(),
                entity.getSimActivity()
        );

        eatWeight = Mth.lerp(0.38F, eatWeight, pose == EarthlingActionAnim.EffectivePose.EAT ? 1.0F : 0.0F);
        if (pose == EarthlingActionAnim.EffectivePose.EAT || eatWeight > 0.05F) {
            eatPhase += 1.0F / Math.max(1, EarthlingActionAnim.EAT.getDurationTicks());
        }

        confusedWeight = Mth.lerp(0.24F, confusedWeight, pose == EarthlingActionAnim.EffectivePose.CONFUSED ? 1.0F : 0.0F);

        happyWeight = Mth.lerp(0.34F, happyWeight, pose == EarthlingActionAnim.EffectivePose.HAPPY ? 1.0F : 0.0F);
        if (pose == EarthlingActionAnim.EffectivePose.HAPPY || happyWeight > 0.05F) {
            happyPhase += 1.0F / Math.max(1, EarthlingActionAnim.HAPPY.getDurationTicks());
        }

        restingWeight = Mth.lerp(0.18F, restingWeight, pose == EarthlingActionAnim.EffectivePose.RESTING ? 1.0F : 0.0F);
        carryWeight = Mth.lerp(0.28F, carryWeight, pose == EarthlingActionAnim.EffectivePose.CARRY_ORB ? 1.0F : 0.0F);
        tendWeight = Mth.lerp(0.22F, tendWeight, pose == EarthlingActionAnim.EffectivePose.TENDING ? 1.0F : 0.0F);
        castWeight = Mth.lerp(0.35F, castWeight, pose == EarthlingActionAnim.EffectivePose.CAST ? 1.0F : 0.0F);
        if (pose == EarthlingActionAnim.EffectivePose.CAST || castWeight > 0.05F) {
            castPhase += 1.0F / Math.max(1, EarthlingActionAnim.CAST.getDurationTicks());
        }

        // Natural periodic blink (~every 2.5 to 4.5 seconds, slower when resting)
        if (blinkTicksRemaining > 0) {
            blinkTicksRemaining--;
            blinkProgress = blinkTicksRemaining == 1 ? 1.0F : 0.65F;
        } else {
            blinkProgress = Mth.lerp(0.5F, blinkProgress, 0.0F);
            if (--blinkCooldown <= 0) {
                blinkTicksRemaining = 3;
                blinkCooldown = (pose == EarthlingActionAnim.EffectivePose.RESTING ? 75 : 55)
                        + entity.getRandom().nextInt(45);
            }
        }

        // Hair, ahoge, skirt & movement lean from velocity
        Vec3 vel = entity.getDeltaMovement();
        double horizSpeed = Math.hypot(vel.x, vel.z);
        float targetLean = Mth.clamp((float) (horizSpeed * 3.8), 0.0F, 1.0F) * (1.0F - grappleWeight);
        moveLean = Mth.lerp(0.22F, moveLean, targetLean);

        float targetHairX = Mth.clamp((float) (-vel.y * 0.55 + horizSpeed * 0.85), -0.45F, 0.55F);
        float targetHairZ = Mth.clamp((float) (vel.y * 0.25), -0.25F, 0.25F);
        hairSwayX = Mth.lerp(0.24F, hairSwayX, targetHairX);
        hairSwayZ = Mth.lerp(0.24F, hairSwayZ, targetHairZ);

        float targetAhoge = Mth.clamp((float) (-vel.y * 0.85 + horizSpeed * 0.65 + landingSquash * 0.45F), -0.55F, 0.65F);
        ahogeBounce = Mth.lerp(0.28F, ahogeBounce, targetAhoge);

        float targetFlare = Mth.clamp((float) (Math.max(0.0, -vel.y) * 0.6 + horizSpeed * 0.7 + grappleWeight * 0.16), 0.0F, 0.52F);
        skirtFlare = Mth.lerp(0.25F, skirtFlare, targetFlare);

        // Smooth expressive hands-on-hips idle weight when calm and standing still
        boolean calmIdle = pose == EarthlingActionAnim.EffectivePose.NONE
                && horizSpeed < 0.035
                && entity.onGround()
                && !entity.swinging
                && !entity.isGuardAlertActive()
                && !entity.isScared()
                && !entity.isFishingBobberActive();
        idlePoseWeight = Mth.lerp(0.16F, idlePoseWeight, calmIdle ? 1.0F : 0.0F);

        // Hurt/flinch recoil
        float targetHurt = entity.hurtTime > 0 ? Mth.clamp(entity.hurtTime / 10.0F, 0.0F, 1.0F) : 0.0F;
        hurtRecoilWeight = Mth.lerp(0.55F, hurtRecoilWeight, targetHurt);

        // Guard alert & scared stances
        boolean guardAlert = entity.isGuardAlertActive();
        guardAlertWeight = Mth.lerp(0.28F, guardAlertWeight, guardAlert ? 1.0F : 0.0F);
        boolean scared = entity.isScared();
        scaredWeight = Mth.lerp(0.26F, scaredWeight, scared ? 1.0F : 0.0F);

        // Bow aiming & draw/release recoil
        boolean holdingBow = entity.getMainHandItem().getItem() instanceof BowItem;
        boolean aimingBow = holdingBow && (guardAlert || entity.isUsingItem());
        bowAimWeight = Mth.lerp(0.30F, bowAimWeight, aimingBow ? 1.0F : 0.0F);
        if (aimingBow) {
            bowDrawProgress = Math.min(1.0F, bowDrawProgress + 0.045F);
        } else {
            bowDrawProgress = Mth.lerp(0.35F, bowDrawProgress, 0.0F);
        }

        // Capture tool/weapon swing style cleanly at swing start & fire bow release recoil
        boolean swinging = entity.swinging && entity.swingTime <= 1;
        if (swinging && !prevSwinging) {
            activeSwingStyle = ChibiItemInHandLayer.classifySwingStyle(entity.getMainHandItem());
            if (holdingBow) {
                bowReleaseRecoil = 1.0F;
                bowDrawProgress = 0.0F;
            }
        }
        prevSwinging = swinging;
        bowReleaseRecoil = Mth.lerp(0.32F, bowReleaseRecoil, 0.0F);

        // Subtle player-greeting tilt/wave when calm & idle and a player approaches closely
        if (greetingCooldown > 0) {
            greetingCooldown--;
        }
        if (greetingTicksRemaining > 0) {
            greetingTicksRemaining--;
            greetingPhase += 1.0F / 28.0F;
            if (!calmIdle || greetingTicksRemaining == 0) {
                greetingTicksRemaining = 0;
            }
        } else if (calmIdle && greetingCooldown <= 0 && entity.getMainHandItem().isEmpty()) {
            Player near = entity.level().getNearestPlayer(entity, 4.5D);
            if (near != null && near.isAlive()) {
                Vec3 toEarthling = entity.getEyePosition().subtract(near.getEyePosition()).normalize();
                if (near.getViewVector(1.0F).dot(toEarthling) > 0.80D) {
                    greetingTicksRemaining = 28;
                    greetingCooldown = 140 + entity.getRandom().nextInt(60);
                    greetingPhase = 0.0F;
                    prevGreetingPhase = 0.0F;
                }
            }
        }
        greetingWeight = Mth.lerp(0.24F, greetingWeight, greetingTicksRemaining > 0 ? 1.0F : 0.0F);

        // Gentle fishing bobber-tug pulse while fishing line is active
        if (entity.isFishingBobberActive()) {
            fishingTugTicks = (fishingTugTicks + 1) % 68;
            float targetTug = (fishingTugTicks >= 52 && fishingTugTicks <= 60) ? 1.0F : 0.0F;
            fishingTugWeight = Mth.lerp(0.35F, fishingTugWeight, targetTug);
        } else {
            fishingTugTicks = 0;
            fishingTugWeight = Mth.lerp(0.30F, fishingTugWeight, 0.0F);
        }
    }

    public ToolSwingStyle getActiveSwingStyle(EarthlingEntity entity) {
        if (!entity.swinging) {
            return ChibiItemInHandLayer.classifySwingStyle(entity.getMainHandItem());
        }
        return activeSwingStyle;
    }

    public float getGrappleWeight(float partialTick) {
        return Mth.lerp(partialTick, prevGrappleWeight, grappleWeight);
    }

    public float getSpringCoilWeight(float partialTick) {
        return Mth.lerp(partialTick, prevSpringCoilWeight, springCoilWeight);
    }

    public float getAirborneWeight(float partialTick) {
        return Mth.lerp(partialTick, prevAirborneWeight, airborneWeight);
    }

    public float getLandingSquash(float partialTick) {
        return Mth.lerp(partialTick, prevLandingSquash, landingSquash);
    }

    public float getBlinkProgress(float partialTick) {
        return Mth.lerp(partialTick, prevBlinkProgress, blinkProgress);
    }

    public float getHairSwayX(float partialTick) {
        return Mth.lerp(partialTick, prevHairSwayX, hairSwayX);
    }

    public float getHairSwayZ(float partialTick) {
        return Mth.lerp(partialTick, prevHairSwayZ, hairSwayZ);
    }

    public float getAhogeBounce(float partialTick) {
        return Mth.lerp(partialTick, prevAhogeBounce, ahogeBounce);
    }

    public float getSkirtFlare(float partialTick) {
        return Mth.lerp(partialTick, prevSkirtFlare, skirtFlare);
    }

    public float getEatWeight(float partialTick) {
        return Mth.lerp(partialTick, prevEatWeight, eatWeight);
    }

    public float getEatPhase(float partialTick) {
        return Mth.lerp(partialTick, prevEatPhase, eatPhase);
    }

    public float getConfusedWeight(float partialTick) {
        return Mth.lerp(partialTick, prevConfusedWeight, confusedWeight);
    }

    public float getHappyWeight(float partialTick) {
        return Mth.lerp(partialTick, prevHappyWeight, happyWeight);
    }

    public float getHappyPhase(float partialTick) {
        return Mth.lerp(partialTick, prevHappyPhase, happyPhase);
    }

    public float getRestingWeight(float partialTick) {
        return Mth.lerp(partialTick, prevRestingWeight, restingWeight);
    }

    public float getCarryWeight(float partialTick) {
        return Mth.lerp(partialTick, prevCarryWeight, carryWeight);
    }

    public float getTendWeight(float partialTick) {
        return Mth.lerp(partialTick, prevTendWeight, tendWeight);
    }

    public float getCastWeight(float partialTick) {
        return Mth.lerp(partialTick, prevCastWeight, castWeight);
    }

    public float getCastPhase(float partialTick) {
        return Mth.lerp(partialTick, prevCastPhase, castPhase);
    }

    public float getMoveLean(float partialTick) {
        return Mth.lerp(partialTick, prevMoveLean, moveLean);
    }

    public float getIdlePoseWeight(float partialTick) {
        return Mth.lerp(partialTick, prevIdlePoseWeight, idlePoseWeight);
    }

    public float getHurtRecoilWeight(float partialTick) {
        return Mth.lerp(partialTick, prevHurtRecoilWeight, hurtRecoilWeight);
    }

    public float getGuardAlertWeight(float partialTick) {
        return Mth.lerp(partialTick, prevGuardAlertWeight, guardAlertWeight);
    }

    public float getScaredWeight(float partialTick) {
        return Mth.lerp(partialTick, prevScaredWeight, scaredWeight);
    }

    public float getBowAimWeight(float partialTick) {
        return Mth.lerp(partialTick, prevBowAimWeight, bowAimWeight);
    }

    public float getBowDrawProgress(float partialTick) {
        return Mth.lerp(partialTick, prevBowDrawProgress, bowDrawProgress);
    }

    public float getBowReleaseRecoil(float partialTick) {
        return Mth.lerp(partialTick, prevBowReleaseRecoil, bowReleaseRecoil);
    }

    public float getGreetingWeight(float partialTick) {
        return Mth.lerp(partialTick, prevGreetingWeight, greetingWeight);
    }

    public float getGreetingPhase(float partialTick) {
        return Mth.lerp(partialTick, prevGreetingPhase, greetingPhase);
    }

    public float getFishingTugWeight(float partialTick) {
        return Mth.lerp(partialTick, prevFishingTugWeight, fishingTugWeight);
    }
}

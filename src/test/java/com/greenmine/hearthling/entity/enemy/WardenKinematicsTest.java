package com.greenmine.hearthling.entity.enemy;

import com.greenmine.hearthling.entity.enemy.EclipseWardenLogic.ActionState;
import com.greenmine.hearthling.entity.enemy.WardenKinematics.ArmIkResult;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class WardenKinematicsTest {

    @Test
    void easingCurvesHitExactBoundariesAndStayFinite() {
        assertEquals(0.0F, WardenKinematics.easeInCubic(0.0F), 1.0E-5F);
        assertEquals(1.0F, WardenKinematics.easeInCubic(1.0F), 1.0E-5F);
        assertEquals(0.0F, WardenKinematics.easeOutCubic(0.0F), 1.0E-5F);
        assertEquals(1.0F, WardenKinematics.easeOutCubic(1.0F), 1.0E-5F);
        assertEquals(0.0F, WardenKinematics.easeInOutSine(0.0F), 1.0E-5F);
        assertEquals(1.0F, WardenKinematics.easeInOutSine(1.0F), 1.0E-5F);
        assertEquals(0.0F, WardenKinematics.easeOutExpo(0.0F), 1.0E-5F);
        assertEquals(1.0F, WardenKinematics.easeOutExpo(1.0F), 1.0E-5F);

        assertTrue(WardenKinematics.easeOutCubic(0.5F) > 0.5F);
        assertTrue(WardenKinematics.easeInCubic(0.5F) < 0.5F);
        assertTrue(WardenKinematics.easeOutExpo(0.3F) > WardenKinematics.easeOutCubic(0.3F));
    }

    @Test
    void leftArmIkReachesReachableTargetsViaForwardKinematics() {
        float sx = 21.5F;
        float sy = -44.0F;
        float sz = 0.0F;
        float u = WardenKinematics.UPPER_ARM_LENGTH;
        float l = WardenKinematics.FOREARM_GRIP_LENGTH;

        float[][] targets = {
                {4.0F, -20.0F, -24.0F},   // combat ready lower-shaft grip
                {0.0F, -58.0F, -18.0F},   // high overhead slam grip
                {-2.0F, -32.0F, -30.0F},  // mid-chest cleave sweep grip
                {10.0F, -28.0F, -32.0F},  // spear thrust forward grip
                {21.5F, -10.0F, -15.0F},  // straight ahead/down neutral
        };

        for (float[] target : targets) {
            ArmIkResult ik = WardenKinematics.solveLeftArmToTarget(sx, sy, sz, target[0], target[1], target[2], u, l);
            assertTrue(Float.isFinite(ik.shoulderXRot()));
            assertTrue(Float.isFinite(ik.shoulderYRot()));
            assertTrue(Float.isFinite(ik.shoulderZRot()));
            assertTrue(Float.isFinite(ik.elbowXRot()));
            assertTrue(ik.elbowXRot() <= 0.0F, "Elbow flexion must bend forward (-Z)");

            float[] fk = WardenKinematics.forwardKinematicsHand(sx, sy, sz, ik, u, l);
            float err = (float) Math.sqrt(
                    Math.pow(fk[0] - target[0], 2)
                            + Math.pow(fk[1] - target[1], 2)
                            + Math.pow(fk[2] - target[2], 2)
            );
            assertTrue(err < 0.08F, "IK error too large (" + err + ") for target "
                    + target[0] + "," + target[1] + "," + target[2]);
        }
    }

    @Test
    void leftArmIkClampsUnreachableAndDegenerateTargetsSafely() {
        ArmIkResult far = WardenKinematics.solveLeftArmToTarget(
                21.5F, -44.0F, 0.0F, -120.0F, -44.0F, -120.0F,
                WardenKinematics.UPPER_ARM_LENGTH, WardenKinematics.FOREARM_GRIP_LENGTH);
        assertTrue(Float.isFinite(far.shoulderXRot()) && Float.isFinite(far.elbowXRot()));

        ArmIkResult samePoint = WardenKinematics.solveLeftArmToTarget(
                21.5F, -44.0F, 0.0F, 21.5F, -44.0F, 0.0F,
                WardenKinematics.UPPER_ARM_LENGTH, WardenKinematics.FOREARM_GRIP_LENGTH);
        assertTrue(Float.isFinite(samePoint.shoulderXRot()) && Float.isFinite(samePoint.elbowXRot()));
    }

    @Test
    void actionStatePhasesHitFramesAndComboCycleAreConsistent() {
        assertEquals(ActionState.MELEE_SWEEP_WINDUP, EclipseWardenLogic.getNextMeleeWindup(0));
        assertEquals(ActionState.MELEE_BACKHAND_WINDUP, EclipseWardenLogic.getNextMeleeWindup(1));
        assertEquals(ActionState.MELEE_THRUST_WINDUP, EclipseWardenLogic.getNextMeleeWindup(2));
        assertEquals(ActionState.MELEE_SWEEP_WINDUP, EclipseWardenLogic.getNextMeleeWindup(3));

        for (ActionState state : ActionState.values()) {
            int normal = EclipseWardenLogic.getStateDurationTicks(state, false);
            int overdrive = EclipseWardenLogic.getStateDurationTicks(state, true);
            assertTrue(normal >= 0);
            assertTrue(overdrive >= 0);
            assertTrue(overdrive <= normal, "Overdrive cadence must not be slower than normal for " + state);

            if (EclipseWardenLogic.isStrikeTrailState(state)) {
                int hitNorm = EclipseWardenLogic.getHitFrameTick(state, false);
                int hitOd = EclipseWardenLogic.getHitFrameTick(state, true);
                assertTrue(hitNorm >= 1 && hitNorm <= normal);
                assertTrue(hitOd >= 1 && hitOd <= overdrive);
            }
        }

        // Verify base windup constants stay unchanged
        assertEquals(18, EclipseWardenLogic.getStateDurationTicks(ActionState.CLEAVE_WINDUP, false));
        assertEquals(18, EclipseWardenLogic.getStateDurationTicks(ActionState.RIFT_SLAM_WINDUP, false));
        assertEquals(12, EclipseWardenLogic.getStateDurationTicks(ActionState.VOLLEY_WINDUP, false));

        // Verify complete state chains terminate cleanly at IDLE
        assertEquals(ActionState.CLEAVE_STRIKE, EclipseWardenLogic.getNextPhase(ActionState.CLEAVE_WINDUP));
        assertEquals(ActionState.CLEAVE_RECOVERY, EclipseWardenLogic.getNextPhase(ActionState.CLEAVE_STRIKE));
        assertEquals(ActionState.IDLE, EclipseWardenLogic.getNextPhase(ActionState.CLEAVE_RECOVERY));
        assertEquals(ActionState.RIFT_SLAM_STRIKE, EclipseWardenLogic.getNextPhase(ActionState.RIFT_SLAM_WINDUP));
        assertEquals(ActionState.RIFT_SLAM_RECOVERY, EclipseWardenLogic.getNextPhase(ActionState.RIFT_SLAM_STRIKE));
        assertEquals(ActionState.IDLE, EclipseWardenLogic.getNextPhase(ActionState.RIFT_SLAM_RECOVERY));
        assertEquals(ActionState.VOLLEY_RECOVERY, EclipseWardenLogic.getNextPhase(ActionState.VOLLEY_WINDUP));
        assertEquals(ActionState.IDLE, EclipseWardenLogic.getNextPhase(ActionState.VOLLEY_RECOVERY));
    }

    @Test
    void gripStrengthAndTrailEnvelopeBehaveProperly() {
        assertEquals(1.0F, WardenKinematics.twoHandGripStrength(ActionState.IDLE, 0.0F), 1.0E-5F);
        assertEquals(1.0F, WardenKinematics.twoHandGripStrength(ActionState.CLEAVE_STRIKE, 0.5F), 1.0E-5F);
        assertEquals(0.0F, WardenKinematics.twoHandGripStrength(ActionState.STAGGERED, 0.5F), 1.0E-5F);
        assertTrue(WardenKinematics.twoHandGripStrength(ActionState.VOLLEY_WINDUP, 1.0F) < 0.01F);

        assertEquals(0.0F, WardenKinematics.computeTrailIntensity(ActionState.IDLE, 0.5F), 1.0E-5F);
        assertEquals(0.0F, WardenKinematics.computeTrailIntensity(ActionState.CLEAVE_WINDUP, 0.8F), 1.0E-5F);
        assertTrue(WardenKinematics.computeTrailIntensity(ActionState.CLEAVE_STRIKE, 0.5F) > 0.9F);
        assertTrue(WardenKinematics.computeTrailIntensity(ActionState.RIFT_SLAM_STRIKE, 0.8F) > 0.9F);
    }
}

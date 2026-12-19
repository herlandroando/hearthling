package com.greenmine.hearthling.client.render;

import com.greenmine.hearthling.client.render.ChibiAnimCurves.BowAimPose;
import com.greenmine.hearthling.client.render.ChibiAnimCurves.GreetingWavePose;
import com.greenmine.hearthling.client.render.ChibiAnimCurves.HurtFlinchPose;
import com.greenmine.hearthling.client.render.ChibiAnimCurves.SwingPose;
import com.greenmine.hearthling.client.render.ChibiAnimCurves.ToolSwingStyle;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ChibiAnimCurvesTest {

    @Test
    void allSwingStylesStartAndSettleCleanlyAndStayFinite() {
        for (ToolSwingStyle style : ToolSwingStyle.values()) {
            assertEquals(SwingPose.ZERO, ChibiAnimCurves.evaluateSwing(style, 0.0F, 0.0F));
            assertEquals(SwingPose.ZERO, ChibiAnimCurves.evaluateSwing(style, 1.0F, 0.0F));

            float maxArmX = 0.0F;
            for (int i = 1; i < 20; i++) {
                float t = i / 20.0F;
                SwingPose p = ChibiAnimCurves.evaluateSwing(style, t, -0.3F);
                assertTrue(Float.isFinite(p.armXRot()) && Float.isFinite(p.armYRot()) && Float.isFinite(p.armZRot()));
                assertTrue(Float.isFinite(p.forearmXRot()) && Float.isFinite(p.forearmZRot()));
                assertTrue(Float.isFinite(p.torsoYRot()) && Float.isFinite(p.torsoXRot()) && Float.isFinite(p.bodyDropY()));
                maxArmX = Math.max(maxArmX, Math.abs(p.armXRot()));
            }
            assertTrue(maxArmX > 0.5F, "Swing style " + style + " should produce noticeable arm arc");
        }
    }

    @Test
    void swordSlashTwistsMoreHorizontallyThanPickaxeOverhead() {
        SwingPose sword = ChibiAnimCurves.evaluateSwing(ToolSwingStyle.SWORD_SLASH, 0.44F, 0.0F);
        SwingPose pickaxe = ChibiAnimCurves.evaluateSwing(ToolSwingStyle.PICKAXE_OVERHEAD, 0.44F, 0.0F);

        assertTrue(Math.abs(sword.armYRot()) > Math.abs(pickaxe.armYRot()) * 2.0F);
        assertTrue(Math.abs(sword.torsoYRot()) > Math.abs(pickaxe.torsoYRot()));
        assertTrue(Math.abs(pickaxe.armXRot()) > Math.abs(sword.armXRot()));
    }

    @Test
    void bowAimHurtFlinchAndGreetingClampSafely() {
        BowAimPose idleBow = ChibiAnimCurves.evaluateBowAim(0.0F, 0.0F, 0.0F, 0.0F);
        BowAimPose drawnBow = ChibiAnimCurves.evaluateBowAim(1.5F, 0.0F, 0.0F, 0.0F);
        BowAimPose recoilBow = ChibiAnimCurves.evaluateBowAim(0.0F, 1.5F, 0.0F, 0.0F);

        assertTrue(drawnBow.leftForearmXRot() < idleBow.leftForearmXRot(), "Drawing bow should pull left forearm tighter");
        assertTrue(recoilBow.rightArmXRot() < idleBow.rightArmXRot(), "Release recoil should snap right arm up/back");

        assertEquals(HurtFlinchPose.ZERO, ChibiAnimCurves.evaluateHurtFlinch(-0.5F));
        HurtFlinchPose peakHurt = ChibiAnimCurves.evaluateHurtFlinch(1.0F);
        assertTrue(peakHurt.torsoXRot() < 0.0F);
        assertTrue(peakHurt.bodyDropY() > 0.0F);

        GreetingWavePose waveA = ChibiAnimCurves.evaluateGreetingWave(0.05F);
        GreetingWavePose waveB = ChibiAnimCurves.evaluateGreetingWave(0.16F);
        assertNotEquals(waveA.armZRot(), waveB.armZRot());
    }
}

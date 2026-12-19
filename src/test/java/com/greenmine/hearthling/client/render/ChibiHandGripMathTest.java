package com.greenmine.hearthling.client.render;

import com.greenmine.hearthling.client.render.ChibiHandGripMath.BonePose;
import com.greenmine.hearthling.client.render.ChibiHandGripMath.GripTransform;
import com.greenmine.hearthling.client.render.ChibiHandGripMath.ItemGripStyle;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ChibiHandGripMathTest {

    @Test
    void fistCenterLiesInsideSculptedStoneHandBounds() {
        assertEquals(0.0F, ChibiHandGripMath.FIST_CENTER_X, 1e-5F);
        assertEquals(0.625F, ChibiHandGripMath.FIST_CENTER_Y, 1e-5F);
        assertEquals(0.0F, ChibiHandGripMath.FIST_CENTER_Z, 1e-5F);
        assertTrue(ChibiHandGripMath.FIST_CENTER_Y > ChibiHandGripMath.FIST_MIN_Y);
        assertTrue(ChibiHandGripMath.FIST_CENTER_Y < ChibiHandGripMath.FIST_MAX_Y);
    }

    @Test
    void allGripStylesStayWeldedInsideFistAtReadableScale() {
        for (ItemGripStyle style : ItemGripStyle.values()) {
            for (boolean isLeft : new boolean[]{false, true}) {
                GripTransform grip = ChibiHandGripMath.computeGrip(style, isLeft);
                assertTrue(Float.isFinite(grip.tx()) && Float.isFinite(grip.ty()) && Float.isFinite(grip.tz()));
                assertTrue(Float.isFinite(grip.scale()));
                assertTrue(grip.scale() >= 2.20F && grip.scale() <= 2.50F,
                        "Expected readable chibi scale for " + style + ", got " + grip.scale());
                // Must NEVER contain vanilla's -0.625F arm-pivot shift
                assertTrue(Math.abs(grip.tx()) <= 0.10F, "tx too large for " + style);
                assertTrue(Math.abs(grip.ty()) <= 0.10F, "ty too large for " + style);
                assertTrue(Math.abs(grip.tz()) <= 0.10F, "tz too large for " + style);
            }
        }
    }

    @Test
    void modelPointToEntityLocalMapsFeetAndFacingAxesAccurately() {
        // Feet at y = +24 model units (1.5F) sit right on the ground
        Vector3f feet = ChibiHandGripMath.modelPointToEntityLocal(new Vector3f(0.0F, 1.501F, 0.0F), 0.25F, 0.25F, 0.0F);
        assertEquals(0.0F, feet.x, 1e-4F);
        assertEquals(0.0F, feet.y, 1e-4F);
        assertEquals(0.0F, feet.z, 1e-4F);

        // Facing South (bodyYaw = 0°): model front (-Z) maps to world +Z, right (-X) maps to world -X
        Vector3f frontSouth = ChibiHandGripMath.modelPointToEntityLocal(new Vector3f(0.0F, 0.0F, -1.0F), 0.25F, 0.25F, 0.0F);
        assertEquals(0.0F, frontSouth.x, 1e-4F);
        assertEquals(0.25F, frontSouth.z, 1e-4F);

        Vector3f rightSouth = ChibiHandGripMath.modelPointToEntityLocal(new Vector3f(-1.0F, 0.0F, 0.0F), 0.25F, 0.25F, 0.0F);
        assertEquals(-0.25F, rightSouth.x, 1e-4F);
        assertEquals(0.0F, rightSouth.z, 1e-4F);

        // Facing North (bodyYaw = 180°): model front (-Z) maps to world -Z, right (-X) maps to world +X
        Vector3f frontNorth = ChibiHandGripMath.modelPointToEntityLocal(new Vector3f(0.0F, 0.0F, -1.0F), 0.25F, 0.25F, 180.0F);
        assertEquals(0.0F, frontNorth.x, 1e-4F);
        assertEquals(-0.25F, frontNorth.z, 1e-4F);

        Vector3f rightNorth = ChibiHandGripMath.modelPointToEntityLocal(new Vector3f(-1.0F, 0.0F, 0.0F), 0.25F, 0.25F, 180.0F);
        assertEquals(0.25F, rightNorth.x, 1e-4F);
        assertEquals(0.0F, rightNorth.z, 1e-4F);
    }

    @Test
    void handPointTracksBoneChainRotationCorrectly() {
        BonePose body = new BonePose(0, 0, 0, 0, 0, 0);
        BonePose rightArmRest = new BonePose(-10.2F, -29.2F, 0, 0, 0, 0);
        BonePose rightArmRaised = new BonePose(-10.2F, -29.2F, 0, -1.5707964F, 0, 0);
        BonePose forearm = new BonePose(0, 10.2F, 0, 0, 0, 0);

        Vector3f restHand = ChibiHandGripMath.computeHandPointInEntitySpace(0.25F, 0.25F, 0.0F, 0, 0, 0, body, rightArmRest, forearm);
        Vector3f raisedHand = ChibiHandGripMath.computeHandPointInEntitySpace(0.25F, 0.25F, 0.0F, 0, 0, 0, body, rightArmRaised, forearm);

        // Raising arm straight forward lifts Y above rest and pushes Z forward (+Z at yaw 0°)
        assertTrue(raisedHand.y > restHand.y + 0.2F, "Raised hand should be higher than resting hand");
        assertTrue(raisedHand.z > restHand.z + 0.2F, "Raised hand should reach forward along +Z");
        assertEquals(restHand.x, raisedHand.x, 1e-4F);
    }
}

package com.greenmine.hearthling.earthling;

import com.greenmine.hearthling.earthling.mobility.GolemLiftPlanner;
import com.greenmine.hearthling.earthling.mobility.GolemLiftPlanner.LiftChoice;
import com.greenmine.hearthling.earthling.mobility.GolemLiftPlanner.LiftRequest;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GolemLiftPlannerTest {
    @Test
    void selectsCopperSpringBounceForQuickLedgeOrFloatingDrop() {
        LiftChoice choice = GolemLiftPlanner.chooseAbility(new LiftRequest(
                1.5, 2.4, 0.5,
                true, false, true, true, false, 9
        ));
        assertEquals(LiftChoice.COPPER_SPRING_BOUNCE, choice);
    }

    @Test
    void selectsEarthenPillarForSustainedMidHeightWorkWithHeadroom() {
        LiftChoice choice = GolemLiftPlanner.chooseAbility(new LiftRequest(
                1.2, 2.5, 0.0,
                true, true, true, true, false, 9
        ));
        assertEquals(LiftChoice.EARTHEN_PILLAR, choice);
    }

    @Test
    void selectsVineGrappleForHighCeilingOre() {
        LiftChoice choice = GolemLiftPlanner.chooseAbility(new LiftRequest(
                2.0, 5.5, 1.5,
                true, true, true, true, false, 9
        ));
        assertEquals(LiftChoice.VINE_GRAPPLE, choice);
    }

    @Test
    void selectsVineGrappleForCaveGapCrossing() {
        LiftChoice choice = GolemLiftPlanner.chooseAbility(new LiftRequest(
                3.5, 0.5, 0.0,
                true, false, true, true, true, 9
        ));
        assertEquals(LiftChoice.VINE_GRAPPLE, choice);
    }

    @Test
    void fallsBackToVineGrappleWhenPillarHeadroomIsBlocked() {
        LiftChoice choice = GolemLiftPlanner.chooseAbility(new LiftRequest(
                1.5, 2.6, 0.0,
                false, true, false, true, false, 9
        ));
        assertEquals(LiftChoice.VINE_GRAPPLE, choice);
    }

    @Test
    void selectsEarthenPillarForHighOpenAirBuildWhenNoCeilingAnchor() {
        LiftChoice choice = GolemLiftPlanner.chooseAbility(new LiftRequest(
                2.0, 5.5, 1.5,
                true, true, true, false, false, 9
        ));
        assertEquals(LiftChoice.EARTHEN_PILLAR, choice);
    }

    @Test
    void returnsNoneWhenOutOfRangeAndNoGround() {
        LiftChoice choice = GolemLiftPlanner.chooseAbility(new LiftRequest(
                12.0, 12.0, 0.0,
                false, true, false, false, false, 9
        ));
        assertEquals(LiftChoice.NONE, choice);
    }

    @Test
    void computesBoundedBallisticSpringVelocity() {
        Vec3 vel = GolemLiftPlanner.computeSpringVelocity(new Vec3(0, 64, 0), new Vec3(2.5, 67.0, 1.0));
        assertTrue(Double.isFinite(vel.x) && Double.isFinite(vel.y) && Double.isFinite(vel.z));
        assertTrue(vel.y >= 0.56 && vel.y <= 0.84);
        assertTrue(Math.hypot(vel.x, vel.z) <= 0.421);
    }

    @Test
    void computesCorrectPillarStackHeight() {
        assertEquals(1, GolemLiftPlanner.computePillarStackHeight(1.8));
        assertEquals(1, GolemLiftPlanner.computePillarStackHeight(2.4));
        assertEquals(2, GolemLiftPlanner.computePillarStackHeight(2.9));
    }

    @Test
    void shouldVaultFenceOnlyWhenStuckOnGroundWithFenceAndSafeLanding() {
        assertTrue(GolemLiftPlanner.shouldVaultFence(true, true, true, true, true));
        assertFalse(GolemLiftPlanner.shouldVaultFence(false, true, true, true, true));
        assertFalse(GolemLiftPlanner.shouldVaultFence(true, false, true, true, true));
        assertFalse(GolemLiftPlanner.shouldVaultFence(true, true, false, true, true));
        assertFalse(GolemLiftPlanner.shouldVaultFence(true, true, true, false, true));
        assertFalse(GolemLiftPlanner.shouldVaultFence(true, true, true, true, false));
    }
}

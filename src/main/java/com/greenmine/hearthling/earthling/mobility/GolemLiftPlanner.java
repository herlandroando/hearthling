package com.greenmine.hearthling.earthling.mobility;

import net.minecraft.world.phys.Vec3;

/**
 * Pure-logic selector and ballistic helper for the Earthling's 3 "Golem Lift" mobility options:
 * 1) Moss & Vine Grappling Tendrils (high ceilings, overhangs, and cave gaps),
 * 2) Temporary Earthen Pillar Stepping-Stone Hop (mid-height sustained work),
 * 3) Copper-Spring Resonance Bounce (quick 2-3 block ledges & floating drops).
 */
public final class GolemLiftPlanner {
    public enum LiftChoice {
        NONE,
        COPPER_SPRING_BOUNCE,
        EARTHEN_PILLAR,
        VINE_GRAPPLE
    }

    public record LiftRequest(
            double dx,
            double dy,
            double dz,
            boolean onGround,
            boolean sustainedWorkTarget,
            boolean hasPillarHeadroom,
            boolean hasCeilingAnchor,
            boolean gapBelowMidpoint,
            int maxGrappleRange
    ) {}

    private GolemLiftPlanner() {}

    public static LiftChoice chooseAbility(LiftRequest req) {
        if (req == null) return LiftChoice.NONE;
        double horizDist = Math.hypot(req.dx(), req.dz());
        double maxRange = Math.max(4.0, req.maxGrappleRange());

        // 1. Gap / chasm crossing via mossy vine swing
        if (req.gapBelowMidpoint() && horizDist >= 1.8 && horizDist <= maxRange && req.hasCeilingAnchor()) {
            return LiftChoice.VINE_GRAPPLE;
        }

        // 2. High ceiling or overhang (3.2..maxRange blocks up)
        if (req.dy() >= 3.2 && req.dy() <= maxRange && horizDist <= maxRange && req.hasCeilingAnchor()) {
            return LiftChoice.VINE_GRAPPLE;
        }

        // 3. Sustained mid-height mining/building (or open-air high building with no ceiling anchor):
        //    pop up 1-2 temporary mossy cobble steps
        boolean openAirHighWork = !req.hasCeilingAnchor() && req.dy() > 4.2 && req.dy() <= 8.5 && horizDist <= 5.0;
        if (req.sustainedWorkTarget() && req.hasPillarHeadroom()
                && ((req.dy() >= 1.6 && req.dy() <= 4.2 && horizDist <= 3.8) || openAirHighWork)) {
            return LiftChoice.EARTHEN_PILLAR;
        }

        // 4. Quick 2-3.6 block ledge, shelf, or floating drop: Copper-Spring Resonance Bounce
        if (req.dy() >= 1.0 && req.dy() <= 3.6 && horizDist <= 4.8 && req.onGround()) {
            return LiftChoice.COPPER_SPRING_BOUNCE;
        }

        // 5. Graceful fallbacks
        if (req.dy() >= 1.6 && req.dy() <= maxRange && horizDist <= maxRange && req.hasCeilingAnchor()) {
            return LiftChoice.VINE_GRAPPLE;
        }
        if (req.dy() >= 1.0 && req.dy() <= 3.6 && req.onGround()) {
            return LiftChoice.COPPER_SPRING_BOUNCE;
        }
        return LiftChoice.NONE;
    }

    /**
     * Computes a bounded ballistic launch velocity for the Copper-Spring Resonance Bounce.
     */
    public static Vec3 computeSpringVelocity(Vec3 from, Vec3 to) {
        double dx = to.x - from.x;
        double dy = Math.max(0.8, Math.min(3.8, to.y - from.y));
        double dz = to.z - from.z;
        double horizDist = Math.hypot(dx, dz);

        // Gravity ~0.08/tick; vy ~ sqrt(2 * g * h) with slight extra clearance margin
        double vy = Math.max(0.56, Math.min(0.84, Math.sqrt(2.0 * 0.082 * (dy + 0.75))));
        double flightTicks = Math.max(8.0, (vy / 0.08) * 1.45);
        double vx = horizDist > 0.1 ? (dx / flightTicks) * 1.15 : 0.0;
        double vz = horizDist > 0.1 ? (dz / flightTicks) * 1.15 : 0.0;

        double hSpeed = Math.hypot(vx, vz);
        if (hSpeed > 0.42) {
            double scale = 0.42 / hSpeed;
            vx *= scale;
            vz *= scale;
        }
        return new Vec3(vx, vy, vz);
    }

    /**
     * Returns 1 or 2 stepping blocks depending on vertical height required.
     */
    public static int computePillarStackHeight(double dy) {
        return dy > 2.4 ? 2 : 1;
    }

    /**
     * Pure-logic predicate for Copper-Spring Bounce fence-vaulting when no reachable gate path exists.
     */
    public static boolean shouldVaultFence(
            boolean onGround,
            boolean navigationStuck,
            boolean hasFenceAhead,
            boolean hasSafeLandingAcross,
            boolean liftEnabled
    ) {
        return liftEnabled && onGround && navigationStuck && hasFenceAhead && hasSafeLandingAcross;
    }
}

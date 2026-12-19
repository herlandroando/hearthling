package com.greenmine.hearthling.earthling.sim;

import net.minecraft.core.BlockPos;

import java.util.HashMap;
import java.util.Map;

/**
 * Pure, unit-testable cooldown and navigation-stall tracker for {@link BaseSimGoal}.
 * Prevents failed or unreachable sim chore targets from triggering rapid 2-tick retry loops.
 */
public final class SimTargetCooldownTracker {
    private final Map<BlockPos, Long> cooldownUntilTick = new HashMap<>();
    private BlockPos trackedTarget;
    private double bestDistSq = Double.MAX_VALUE;
    private int stallTicks = 0;

    public void markFailed(BlockPos pos, long nowTick, long durationTicks) {
        if (pos == null || durationTicks <= 0L) return;
        cooldownUntilTick.put(pos.immutable(), nowTick + durationTicks);
    }

    public boolean isCoolingDown(BlockPos pos, long nowTick) {
        if (pos == null) return false;
        Long until = cooldownUntilTick.get(pos);
        if (until == null) return false;
        if (nowTick >= until) {
            cooldownUntilTick.remove(pos);
            return false;
        }
        return true;
    }

    public void pruneExpired(long nowTick) {
        cooldownUntilTick.entrySet().removeIf(entry -> nowTick >= entry.getValue());
    }

    public void resetNavigationTracking() {
        trackedTarget = null;
        bestDistSq = Double.MAX_VALUE;
        stallTicks = 0;
    }

    /**
     * Tracks distance progress toward {@code target}. Returns {@code true} once {@code stallThresholdTicks}
     * elapse without meaningful progress while movement is not controlled by Golem Lift.
     */
    public boolean recordNavigationProgress(
            BlockPos target,
            double distSq,
            boolean movementControlledByLift,
            int stallThresholdTicks
    ) {
        if (target == null) {
            resetNavigationTracking();
            return false;
        }
        if (!target.equals(trackedTarget)) {
            trackedTarget = target.immutable();
            bestDistSq = distSq;
            stallTicks = 0;
            return false;
        }
        if (distSq < bestDistSq - 0.15D) {
            bestDistSq = distSq;
            stallTicks = 0;
            return false;
        }
        if (movementControlledByLift) {
            return false;
        }
        stallTicks++;
        return stallTicks >= Math.max(1, stallThresholdTicks);
    }

    public void clear() {
        cooldownUntilTick.clear();
        resetNavigationTracking();
    }
}

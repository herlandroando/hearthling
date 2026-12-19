package com.greenmine.hearthling.earthling.sim;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SimTargetCooldownTrackerTest {

    @Test
    void failedTargetsCoolDownAndExpireCleanly() {
        SimTargetCooldownTracker tracker = new SimTargetCooldownTracker();
        BlockPos farmPos = new BlockPos(10, 64, -5);

        assertFalse(tracker.isCoolingDown(farmPos, 100L));
        tracker.markFailed(farmPos, 100L, 100L);
        assertTrue(tracker.isCoolingDown(farmPos, 100L));
        assertTrue(tracker.isCoolingDown(farmPos, 199L));
        assertFalse(tracker.isCoolingDown(farmPos, 200L));

        tracker.markFailed(farmPos, 200L, 50L);
        tracker.pruneExpired(250L);
        assertFalse(tracker.isCoolingDown(farmPos, 250L));

        tracker.markFailed(farmPos, 300L, 100L);
        tracker.clear();
        assertFalse(tracker.isCoolingDown(farmPos, 301L));
    }

    @Test
    void navigationStallDetectsNoProgressAndResetsOnAdvanceOrLift() {
        SimTargetCooldownTracker tracker = new SimTargetCooldownTracker();
        BlockPos target = new BlockPos(20, 65, 20);

        assertFalse(tracker.recordNavigationProgress(target, 25.0, false, 3));
        assertFalse(tracker.recordNavigationProgress(target, 25.0, false, 3));
        assertFalse(tracker.recordNavigationProgress(target, 25.0, false, 3));
        // 3 stalled ticks without improvement triggers stall
        assertTrue(tracker.recordNavigationProgress(target, 25.0, false, 3));

        // Making meaningful progress resets stall counter
        assertFalse(tracker.recordNavigationProgress(target, 20.0, false, 3));
        assertFalse(tracker.recordNavigationProgress(target, 20.0, false, 3));

        // While lift controller is active, stall counter does not advance
        assertFalse(tracker.recordNavigationProgress(target, 20.0, true, 3));
        assertFalse(tracker.recordNavigationProgress(target, 20.0, true, 3));

        // Switching to a new target resets tracking
        BlockPos other = new BlockPos(22, 65, 20);
        assertFalse(tracker.recordNavigationProgress(other, 30.0, false, 3));
    }
}

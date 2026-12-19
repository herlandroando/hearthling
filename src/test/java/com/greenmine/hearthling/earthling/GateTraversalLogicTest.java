package com.greenmine.hearthling.earthling;

import com.greenmine.hearthling.earthling.mobility.GateTraversalController;
import com.greenmine.hearthling.earthling.mobility.GateTraversalController.ActiveGateTracker;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class GateTraversalLogicTest {
    @Test
    void keepsGateOpenUntilAllPassingEarthlingsClear() {
        ActiveGateTracker tracker = new ActiveGateTracker(40);
        BlockPos gate = new BlockPos(10, 64, 10);
        UUID e1 = UUID.randomUUID();
        UUID e2 = UUID.randomUUID();

        tracker.markOpened(gate, e1, 100L);
        tracker.addPasser(gate, e2, 102L);
        assertTrue(tracker.isTracked(gate));

        // e1 clears the gate, but e2 is still passing through
        List<BlockPos> closed1 = tracker.updateAndCollectClosable(e1, 105L, pos -> true);
        assertTrue(closed1.isEmpty());
        assertTrue(tracker.isTracked(gate));

        // e2 clears the gate -> now it closes
        List<BlockPos> closed2 = tracker.updateAndCollectClosable(e2, 108L, pos -> true);
        assertEquals(List.of(gate), closed2);
        assertFalse(tracker.isTracked(gate));
    }

    @Test
    void closesGateAfterSafetyTimeoutEvenIfNotCleared() {
        ActiveGateTracker tracker = new ActiveGateTracker(40);
        BlockPos gate = new BlockPos(4, 64, -3);
        UUID e1 = UUID.randomUUID();

        tracker.markOpened(gate, e1, 200L);
        assertTrue(tracker.updateAndCollectClosable(e1, 239L, pos -> false).isEmpty());

        List<BlockPos> closed = tracker.updateAndCollectClosable(e1, 240L, pos -> false);
        assertEquals(List.of(gate), closed);
        assertFalse(tracker.isTracked(gate));
    }

    @Test
    void computeRepelVectorPushesMobsAwayFromGateWithinRadius() {
        Vec3 gateCenter = new Vec3(0.5, 64.0, 0.5);
        Vec3 insideAnimal = new Vec3(0.5, 64.0, 1.5); // +Z side
        Vec3 push = GateTraversalController.computeRepelVector(gateCenter, insideAnimal, 2.5, 0.18);
        assertTrue(push.z > 0.0, "Expected push away from gate along +Z");
        assertEquals(0.0, push.y, 1.0E-6);

        Vec3 farAnimal = new Vec3(5.0, 64.0, 5.0);
        Vec3 noPush = GateTraversalController.computeRepelVector(gateCenter, farAnimal, 2.5, 0.18);
        assertEquals(Vec3.ZERO, noPush);
    }
}

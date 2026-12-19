package com.greenmine.hearthling.earthling.mobility;

import com.greenmine.hearthling.settlement.MineShaftGateRecord;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MineRopeRailMathTest {

    @Test
    void ropePosMatchesGateAnchorAndDiagonalCeilingSteps() {
        BlockPos gate = new BlockPos(10, 64, 20);
        assertEquals(new BlockPos(10, 66, 20), MineRopeRailMath.getRopePosForStep(gate, Direction.SOUTH, 0));
        assertEquals(new BlockPos(10, 66, 21), MineRopeRailMath.getRopePosForStep(gate, Direction.SOUTH, 1));
        assertEquals(new BlockPos(10, 65, 22), MineRopeRailMath.getRopePosForStep(gate, Direction.SOUTH, 2));
        assertEquals(new BlockPos(15, 62, 20), MineRopeRailMath.getRopePosForStep(gate, Direction.EAST, 5));
    }

    @Test
    void rideFeetPositionClearsStepFloorCornersAlongSlope() {
        BlockPos gate = new BlockPos(0, 64, 0);
        Vec3 atGate = MineRopeRailMath.computeRideFeetPosition(gate, Direction.NORTH, 0.0);
        assertEquals(0.5, atGate.x, 1e-6);
        assertEquals(64.35, atGate.y, 1e-6);
        assertEquals(0.5, atGate.z, 1e-6);

        // At step corner s = 1.5, step 1 floor top is Y=64.0 and step 2 ceiling rock (4-headroom) is Y=67.0
        Vec3 corner = MineRopeRailMath.computeRideFeetPosition(gate, Direction.NORTH, 1.5);
        assertTrue(corner.y > 64.0, "Rider feet must stay above step 1 floor top");
        assertTrue(corner.y + 1.80 < 67.0, "Rider head must stay cleanly below step 2 rock ceiling");
        assertEquals(1.5, MineRopeRailMath.projectStepS(gate, Direction.NORTH, corner), 1e-6);
    }

    @Test
    void initialTravelDirUsesPositionPitchAndLookVector() {
        // From Gate or near top -> always descend (+1)
        assertEquals(1, MineRopeRailMath.chooseInitialTravelDir(0.0, 40.0, -45.0F, new Vec3(0, 0, 1), Direction.NORTH, true));
        assertEquals(1, MineRopeRailMath.chooseInitialTravelDir(2.0, 40.0, -30.0F, new Vec3(0, 0, 1), Direction.NORTH, false));

        // Near bottom -> ascend (-1)
        assertEquals(-1, MineRopeRailMath.chooseInitialTravelDir(38.0, 40.0, 20.0F, new Vec3(0, 0, -1), Direction.NORTH, false));

        // Mid-shaft pitch controls direction
        assertEquals(1, MineRopeRailMath.chooseInitialTravelDir(20.0, 40.0, 25.0F, new Vec3(0, 0, 1), Direction.NORTH, false));
        assertEquals(-1, MineRopeRailMath.chooseInitialTravelDir(20.0, 40.0, -25.0F, new Vec3(0, 0, -1), Direction.NORTH, false));

        // Mid-shaft level look uses dot product against descentDir
        assertEquals(1, MineRopeRailMath.chooseInitialTravelDir(20.0, 40.0, 0.0F, new Vec3(0, 0, -1), Direction.NORTH, false));
        assertEquals(-1, MineRopeRailMath.chooseInitialTravelDir(20.0, 40.0, 0.0F, new Vec3(0, 0, 1), Direction.NORTH, false));
    }

    @Test
    void gateShaftTypeDefaultsToRopeAndUpgradesLegacyStairNbt() {
        MineShaftGateRecord gate = MineShaftGateRecord.createNew("Fast Shaft", "minecraft:overworld", new BlockPos(0, 64, 0));
        assertEquals(MineShaftGateRecord.GateShaftType.ROPE, gate.getShaftType());
        assertTrue(gate.isRopeShaft());

        net.minecraft.nbt.CompoundTag legacyTag = gate.toNbt();
        legacyTag.putString("ShaftType", "STAIR");
        gate.setDescentDirection(Direction.SOUTH);
        MineShaftGateRecord reloaded = MineShaftGateRecord.fromNbt(legacyTag);
        assertEquals(MineShaftGateRecord.GateShaftType.ROPE, reloaded.getShaftType());
        assertTrue(reloaded.isRopeShaft());

        assertTrue(MineRopeRailMath.shouldEarthlingUseRope(new BlockPos(0, 64, 1), new BlockPos(0, 20, 44), gate));
        assertFalse(MineRopeRailMath.shouldEarthlingUseRope(new BlockPos(0, 64, 1), new BlockPos(0, 61, 4), gate),
                "Short vertical delta (<5) should walk rather than latch onto rope");
    }

    @Test
    void computesExactShaftStepsAndAxisWaypointsForTargetY() {
        MineShaftGateRecord gate = MineShaftGateRecord.createNew("Deep Rope", "minecraft:overworld", new BlockPos(10, 64, 20));
        gate.setShaftType(MineShaftGateRecord.GateShaftType.ROPE);
        gate.setDescentDirection(Direction.NORTH);
        gate.setTargetY(-58);

        // Standing feet at step s = gateY - desiredY + 1 (s=45 -> Y=20, s=85 -> Y=-20)
        assertEquals(45, MineRopeRailMath.computeTargetStepForY(gate, 20, 122));
        assertEquals(85, MineRopeRailMath.computeTargetStepForY(gate, -20, 122));
        assertEquals(0, MineRopeRailMath.computeTargetStepForY(gate, 64, 122));

        BlockPos at20 = MineRopeRailMath.getShaftAxisWaypointAtY(gate, 20, 122);
        assertEquals(new BlockPos(10, 20, 20 - 45), at20);
        assertTrue(MineRopeRailMath.isNearRopeAxis(at20, gate, 2));

        BlockPos atSurface = MineRopeRailMath.getShaftAxisWaypointAtY(gate, 64, 122);
        assertEquals(new BlockPos(10, 64, 19), atSurface);
        assertTrue(MineRopeRailMath.isNearRopeAxis(atSurface, gate, 2));
    }
}

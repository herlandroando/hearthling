package com.greenmine.hearthling.earthling;

import com.greenmine.hearthling.earthling.task.MineSafetyRules;
import com.greenmine.hearthling.settlement.MineShaftGateRecord;
import com.greenmine.hearthling.settlement.PlayerSettlement;
import com.greenmine.hearthling.settlement.WorkArea;
import com.greenmine.hearthling.settlement.WorkAreaType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class MineSafetyRulesTest {

    @Test
    void confinesMiningStrictlyToGateStairCorridorAndMouth() {
        BlockPos gatePos = new BlockPos(100, 64, 100);
        MineShaftGateRecord gate = MineShaftGateRecord.createNew("Main Gate", "minecraft:overworld", gatePos);
        gate.setHorizontalRadius(16);
        gate.setTargetY(-58);
        gate.setDescentDirection(Direction.SOUTH);
        gate.setStairWidth(2);

        MineSafetyRules.Context ctx = MineSafetyRules.Context.fromSettlement(null, "minecraft:overworld", gate, null);

        // Gate block itself & its immediate support block are always protected
        assertFalse(MineSafetyRules.isPositionSafeForMining(ctx, gatePos));
        assertFalse(MineSafetyRules.isPositionSafeForMining(ctx, gatePos.below()));

        // Surface blocks outside the stair mouth are NEVER safe to break
        assertFalse(MineSafetyRules.isPositionSafeForMining(ctx, new BlockPos(105, 64, 100)));
        assertFalse(MineSafetyRules.isPositionSafeForMining(ctx, new BlockPos(100, 64, 98)));
        assertFalse(MineSafetyRules.isPositionSafeForMining(ctx, new BlockPos(100, 64, 110)));

        // Stair mouth headroom right behind gate (SOUTH, width 2 -> clockwise WEST: X in [99..100], Z=101..103) IS allowed
        assertTrue(MineSafetyRules.isPositionSafeForMining(ctx, new BlockPos(100, 64, 101)));
        assertTrue(MineSafetyRules.isPositionSafeForMining(ctx, new BlockPos(99, 66, 101)));
        assertFalse(MineSafetyRules.isPositionSafeForMining(ctx, new BlockPos(101, 64, 101)));

        // Underground blocks along the straight stair corridor (all the way to bottom Z = 100 + 122) are allowed
        assertTrue(MineSafetyRules.isPositionSafeForMining(ctx, new BlockPos(110, 40, 125)));
        assertTrue(MineSafetyRules.isPositionSafeForMining(ctx, new BlockPos(85, -58, 222)));

        // Beyond lateral horizontalRadius is blocked
        assertFalse(MineSafetyRules.isPositionSafeForMining(ctx, new BlockPos(120, 40, 120)));
    }

    @Test
    void protectsFarmBarnBuildingTotemAndSafetyBuffer() {
        PlayerSettlement settlement = new PlayerSettlement(UUID.randomUUID());
        settlement.tryPlaceTotem("minecraft:overworld", new BlockPos(0, 64, 0));

        WorkArea farm = new WorkArea(UUID.randomUUID(), "Farm", WorkAreaType.FARM,
                "minecraft:overworld", new BlockPos(10, 62, 10), new BlockPos(20, 66, 20));
        assertTrue(settlement.upsertWorkArea(farm));

        WorkArea barn = new WorkArea(UUID.randomUUID(), "Barn", WorkAreaType.BARN,
                "minecraft:overworld", new BlockPos(-20, 62, -20), new BlockPos(-10, 66, -10));
        assertTrue(settlement.upsertWorkArea(barn));

        BlockPos gatePos = new BlockPos(30, 64, 0);
        MineShaftGateRecord gate = MineShaftGateRecord.createNew("South Gate", "minecraft:overworld", gatePos);
        gate.setHorizontalRadius(32);
        assertTrue(settlement.upsertMineShaftGate(gate));

        // Bright Torch inside mine at (30, 40, 0) protects ONLY itself and its support, not a 4-block aura
        BlockPos shaftTorch = new BlockPos(30, 40, 0);
        settlement.registerBrightTorch("minecraft:overworld", shaftTorch);

        MineSafetyRules.Context ctx = MineSafetyRules.Context.fromSettlement(
                settlement, "minecraft:overworld", gate, new BlockPos(32, 64, 0));

        // Farm interior & 4-block buffer underneath farm (Y=58..66) are strictly protected!
        assertFalse(MineSafetyRules.isPositionSafeForMining(ctx, new BlockPos(15, 62, 15)));
        assertFalse(MineSafetyRules.isPositionSafeForMining(ctx, new BlockPos(15, 59, 15)));

        // Barn 4-block buffer is protected
        assertFalse(MineSafetyRules.isPositionSafeForMining(ctx, new BlockPos(-8, 60, -8)));

        // Totem 4-block buffer is protected
        assertFalse(MineSafetyRules.isPositionSafeForMining(ctx, new BlockPos(3, 61, 3)));

        // Linked chest and its support block are protected, while the gate stair mouth & underground remain mineable
        assertFalse(MineSafetyRules.isPositionSafeForMining(ctx, new BlockPos(32, 64, 0)));
        assertFalse(MineSafetyRules.isPositionSafeForMining(ctx, new BlockPos(32, 63, 0)));
        assertTrue(MineSafetyRules.isPositionSafeForMining(ctx, new BlockPos(30, 64, -1)));
        assertTrue(MineSafetyRules.isPositionSafeForMining(ctx, new BlockPos(31, 63, 0)));

        // Bright Torch exact pos & below are protected, while adjacent ore 2 blocks away IS allowed
        assertFalse(MineSafetyRules.isPositionSafeForMining(ctx, shaftTorch));
        assertFalse(MineSafetyRules.isPositionSafeForMining(ctx, shaftTorch.below()));
        assertTrue(MineSafetyRules.isPositionSafeForMining(ctx, new BlockPos(32, 40, 0)));
    }

    @Test
    void gateLessContextAllowsRoamingOutsideGateWhileKeepingZoneAndAnchorProtections() {
        PlayerSettlement settlement = new PlayerSettlement(UUID.randomUUID());
        settlement.tryPlaceTotem("minecraft:overworld", new BlockPos(0, 64, 0));

        WorkArea farm = new WorkArea(UUID.randomUUID(), "Farm", WorkAreaType.FARM,
                "minecraft:overworld", new BlockPos(10, 62, 10), new BlockPos(20, 66, 20));
        assertTrue(settlement.upsertWorkArea(farm));

        BlockPos gatePos = new BlockPos(30, 64, 0);
        MineShaftGateRecord gate = MineShaftGateRecord.createNew("South Gate", "minecraft:overworld", gatePos);
        gate.setHorizontalRadius(16);
        assertTrue(settlement.upsertMineShaftGate(gate));

        BlockPos chestPos = new BlockPos(120, 40, 120);
        MineSafetyRules.Context gateLess = MineSafetyRules.Context.fromSettlement(
                settlement, "minecraft:overworld", null, chestPos);

        // Far away outside any gate cylinder is allowed
        assertTrue(MineSafetyRules.isPositionSafeForMining(gateLess, new BlockPos(200, 20, 200)));

        // Settlement work areas (+4 buffer), totem, gates, and chests remain strictly protected
        assertFalse(MineSafetyRules.isPositionSafeForMining(gateLess, new BlockPos(15, 60, 15)));
        assertFalse(MineSafetyRules.isPositionSafeForMining(gateLess, new BlockPos(3, 61, 3)));
        assertFalse(MineSafetyRules.isPositionSafeForMining(gateLess, gatePos));
        assertFalse(MineSafetyRules.isPositionSafeForMining(gateLess, chestPos));
    }

    @Test
    void gateMineYRangeAndNbtRoundTrip() {
        BlockPos gatePos = new BlockPos(10, 64, 20);
        MineShaftGateRecord gate = MineShaftGateRecord.createNew("Deep Shaft", "minecraft:overworld", gatePos);
        assertFalse(gate.isMineYConfirmed(), "New gate should require Mine Y confirmation before ore expedition");
        assertEquals(MineShaftGateRecord.DEFAULT_TARGET_Y, gate.getEffectiveMineMinY());
        assertEquals(63, gate.getEffectiveMineMaxY());

        gate.setTargetY(-58);
        gate.setMineYRange(-58, -24);
        gate.setMineYConfirmed(true);
        gate.setProtectedZonePendingApproval(true);

        assertEquals(-58, gate.getOreScanMinPos().getY());
        assertEquals(-24, gate.getOreScanMaxPos().getY());
        assertFalse(gate.isAllowProtectedZones());
        assertTrue(gate.isProtectedZonePendingApproval());

        MineShaftGateRecord restored = MineShaftGateRecord.fromNbt(gate.toNbt());
        assertEquals(-58, restored.getTargetY());
        assertEquals(-58, restored.getEffectiveMineMinY());
        assertEquals(-24, restored.getEffectiveMineMaxY());
        assertTrue(restored.isMineYConfirmed());
        assertFalse(restored.isAllowProtectedZones());
        assertTrue(restored.isProtectedZonePendingApproval());

        restored.setAllowProtectedZones(true);
        assertTrue(restored.isAllowProtectedZones());
        assertFalse(restored.isProtectedZonePendingApproval());
    }

    @Test
    void approvingProtectedZonesUnlocksBuffersWhileKeepingAnchorsProtected() {
        PlayerSettlement settlement = new PlayerSettlement(UUID.randomUUID());
        BlockPos totemPos = new BlockPos(0, 64, 0);
        settlement.tryPlaceTotem("minecraft:overworld", totemPos);

        WorkArea farm = new WorkArea(UUID.randomUUID(), "Farm", WorkAreaType.FARM,
                "minecraft:overworld", new BlockPos(10, 62, 10), new BlockPos(20, 66, 20));
        BlockPos stationPos = new BlockPos(12, 64, 12);
        farm.setStationPos(stationPos);
        assertTrue(settlement.upsertWorkArea(farm));

        BlockPos gatePos = new BlockPos(30, 64, 0);
        MineShaftGateRecord gate = MineShaftGateRecord.createNew("South Gate", "minecraft:overworld", gatePos);
        gate.setHorizontalRadius(32);
        gate.setDescentDirection(Direction.SOUTH);
        assertTrue(settlement.upsertMineShaftGate(gate));

        BlockPos torchPos = new BlockPos(25, 40, 15);
        settlement.registerBrightTorch("minecraft:overworld", torchPos);

        BlockPos chestPos = new BlockPos(28, 64, 0);
        BlockPos farmZoneBlock = new BlockPos(15, 59, 15);
        BlockPos totemBufferBlock = new BlockPos(3, 61, 3);

        // Before approval: farm/totem buffers are blocked and flagged as protected-zone blockers
        MineSafetyRules.Context blockedCtx = MineSafetyRules.Context.fromSettlement(
                settlement, "minecraft:overworld", gate, chestPos);
        assertFalse(MineSafetyRules.isPositionSafeForMining(blockedCtx, farmZoneBlock));
        assertTrue(MineSafetyRules.isBlockedOnlyByProtectedZone(blockedCtx, farmZoneBlock));
        assertFalse(MineSafetyRules.isPositionSafeForMining(blockedCtx, totemBufferBlock));
        assertTrue(MineSafetyRules.isBlockedOnlyByProtectedZone(blockedCtx, totemBufferBlock));
        // Anchors are NOT "only protected zone"
        assertFalse(MineSafetyRules.isBlockedOnlyByProtectedZone(blockedCtx, gatePos));
        assertFalse(MineSafetyRules.isBlockedOnlyByProtectedZone(blockedCtx, stationPos));
        assertFalse(MineSafetyRules.isBlockedOnlyByProtectedZone(blockedCtx, totemPos));

        // After approval on the Mine Shaft Gate: buffers unlock, anchors stay protected
        gate.setAllowProtectedZones(true);
        MineSafetyRules.Context approvedCtx = MineSafetyRules.Context.fromSettlement(
                settlement, "minecraft:overworld", gate, chestPos);
        assertTrue(MineSafetyRules.isPositionSafeForMining(approvedCtx, farmZoneBlock));
        assertTrue(MineSafetyRules.isPositionSafeForMining(approvedCtx, totemBufferBlock));
        assertFalse(MineSafetyRules.isBlockedOnlyByProtectedZone(approvedCtx, farmZoneBlock));

        // Structural anchors and their support blocks remain strictly protected
        assertFalse(MineSafetyRules.isPositionSafeForMining(approvedCtx, gatePos));
        assertFalse(MineSafetyRules.isPositionSafeForMining(approvedCtx, gatePos.below()));
        assertFalse(MineSafetyRules.isPositionSafeForMining(approvedCtx, torchPos));
        assertFalse(MineSafetyRules.isPositionSafeForMining(approvedCtx, torchPos.below()));
        assertFalse(MineSafetyRules.isPositionSafeForMining(approvedCtx, chestPos));
        assertFalse(MineSafetyRules.isPositionSafeForMining(approvedCtx, chestPos.below()));
        assertFalse(MineSafetyRules.isPositionSafeForMining(approvedCtx, totemPos));
        assertFalse(MineSafetyRules.isPositionSafeForMining(approvedCtx, totemPos.below()));
        assertFalse(MineSafetyRules.isPositionSafeForMining(approvedCtx, stationPos));
        assertFalse(MineSafetyRules.isPositionSafeForMining(approvedCtx, stationPos.below()));
    }

    @Test
    void ropeShaftAllowsFourBlockHeadroomAtGateMouth() {
        BlockPos gatePos = new BlockPos(100, 64, 100);
        MineShaftGateRecord gate = MineShaftGateRecord.createNew("Rope Gate", "minecraft:overworld", gatePos);
        gate.setDescentDirection(Direction.SOUTH);
        gate.setStairWidth(1);
        gate.setShaftType(MineShaftGateRecord.GateShaftType.ROPE);

        MineSafetyRules.Context ropeCtx = MineSafetyRules.Context.fromSettlement(null, "minecraft:overworld", gate, null);
        // At fwd=1 (Z=101), stepCenter is Y=63; 4-block headroom reaches Y=67
        assertTrue(MineSafetyRules.isPositionSafeForMining(ropeCtx, new BlockPos(100, 67, 101)));
        assertFalse(MineSafetyRules.isPositionSafeForMining(ropeCtx, new BlockPos(100, 68, 101)));
        // At fwd=4 (Z=104), stepCenter is Y=60; 4-block headroom reaches Y=64
        assertTrue(MineSafetyRules.isPositionSafeForMining(ropeCtx, new BlockPos(100, 64, 104)));
        assertFalse(MineSafetyRules.isPositionSafeForMining(ropeCtx, new BlockPos(100, 65, 104)));

        // Non-rope Context keeps 3-block headroom limit
        MineSafetyRules.Context stairCtx = new MineSafetyRules.Context(
                gatePos, gate.getTargetY(), gate.getHorizontalRadius(), Direction.SOUTH, 1, false,
                List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), false);
        assertFalse(MineSafetyRules.isPositionSafeForMining(stairCtx, new BlockPos(100, 67, 101)));
        assertFalse(MineSafetyRules.isPositionSafeForMining(stairCtx, new BlockPos(100, 64, 104)));
    }
}

package com.greenmine.hearthling.client;

import com.greenmine.hearthling.settlement.BrightAuraService;
import com.greenmine.hearthling.settlement.PlayerSettlement;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class GhostAreaSelectionMathTest {

    @Test
    void ghostMovementFollowsYawAndVerticalInputs() {
        Vec3 start = new Vec3(0.5, 70.0, 0.5);

        // Facing South (yaw = 0): forward moves +Z, left moves +X
        Vec3 south = GhostAreaSelectionMath.stepGhostPosition(
                start, 0.0F, 1.0F, 0.0F, false, false, false, -64, 320, null);
        assertEquals(0.5, south.x, 1e-4);
        assertTrue(south.z > start.z);

        // Facing West (yaw = 90): forward moves -X
        Vec3 west = GhostAreaSelectionMath.stepGhostPosition(
                start, 90.0F, 1.0F, 0.0F, true, false, true, -64, 320, null);
        assertTrue(west.x < start.x);
        assertTrue(west.y > start.y);
        assertEquals(GhostAreaSelectionMath.GHOST_SPRINT_SPEED, west.y - start.y, 1e-4);
    }

    @Test
    void ghostMovementSlidesAlongBrightAuraBoundary() {
        PlayerSettlement settlement = new PlayerSettlement(UUID.randomUUID());
        assertTrue(settlement.tryPlaceTotem("minecraft:overworld", new BlockPos(0, 64, 0)));

        // Near the +X Totem boundary (margin=6 -> r=70): (69,64,5) is inside (4786<=4900),
        // (70,64,5) is outside (4925>4900), and (69,64,6) is inside (4797<=4900), so diagonal (+X,+Z) slides along +Z
        Vec3 edge = new Vec3(69.9, 64.0, 5.8);
        Vec3 stepped = GhostAreaSelectionMath.stepGhostPosition(
                edge, 0.0F, 1.0F, 1.0F, false, false, false, -64, 320,
                pos -> GhostAreaSelectionMath.isNearBrightAura(settlement, "minecraft:overworld", pos, 6));

        assertEquals(edge.x, stepped.x, 1e-4, "Blocked X step should not cross Bright Aura margin");
        assertTrue(stepped.z > edge.z, "Unblocked Z step should slide along perimeter");
    }

    @Test
    void airTargetFollowsGhostYAndDownwardAimPlane() {
        int planeYLow = GhostAreaSelectionMath.computeAirTargetPlaneY(70.62);
        int planeYHigh = GhostAreaSelectionMath.computeAirTargetPlaneY(76.62);
        assertEquals(69, planeYLow);
        assertEquals(75, planeYHigh);

        // Looking down at ~26 degrees toward +Z intersects plane y = 69.5 around 6 blocks ahead
        Vec3 eye = new Vec3(0.5, 72.5, 0.5);
        Vec3 lookDown = new Vec3(0.0, -0.5, 0.8660254).normalize();
        BlockPos hit = GhostAreaSelectionMath.resolveAirTarget(eye, lookDown, 69, 8.0, 24.0);
        assertEquals(69, hit.getY());
        assertTrue(hit.getZ() >= 4 && hit.getZ() <= 7);

        // Looking horizontally projects DEFAULT_AIR_REACH blocks ahead at the moved Y
        Vec3 lookLevel = new Vec3(1.0, 0.0, 0.0);
        BlockPos levelTarget = GhostAreaSelectionMath.resolveAirTarget(eye, lookLevel, planeYHigh, 8.0, 24.0);
        assertEquals(planeYHigh, levelTarget.getY());
        assertEquals(8, levelTarget.getX());
    }

    @Test
    void brightAuraDetectionMatchesSettlementSources() {
        PlayerSettlement settlement = new PlayerSettlement(UUID.randomUUID());
        assertFalse(GhostAreaSelectionMath.hasAnyBrightAura(settlement, "minecraft:overworld"));

        settlement.registerBrightTorch("minecraft:overworld", new BlockPos(100, 64, 100));
        assertTrue(GhostAreaSelectionMath.hasAnyBrightAura(settlement, "minecraft:overworld"));
        assertFalse(GhostAreaSelectionMath.hasAnyBrightAura(settlement, "minecraft:the_nether"));

        assertTrue(BrightAuraService.isInsideBrightAura(settlement, "minecraft:overworld", new BlockPos(124, 64, 100)));
        assertFalse(BrightAuraService.isInsideBrightAura(settlement, "minecraft:overworld", new BlockPos(125, 64, 100)));
        assertTrue(GhostAreaSelectionMath.isNearBrightAura(settlement, "minecraft:overworld", new BlockPos(128, 64, 100), 6));
    }
}

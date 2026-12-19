package com.greenmine.hearthling.settlement;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MapSliceSamplerAndOptimizationTest {
    private static final String OVERWORLD = "minecraft:overworld";
    private static final String NETHER = "minecraft:the_nether";

    @Test
    void auraSliceIndexMatchesBrightAuraServiceExactly() {
        PlayerSettlement settlement = new PlayerSettlement(UUID.randomUUID());
        settlement.tryPlaceTotem(OVERWORLD, new BlockPos(0, 64, 0));
        settlement.registerBrightTorch(OVERWORLD, new BlockPos(80, 64, 0));
        // Out-of-viewport torch & different-dimension torch should be culled by the slice index
        settlement.registerBrightTorch(OVERWORLD, new BlockPos(500, 64, 500));
        settlement.registerBrightTorch(NETHER, new BlockPos(10, 64, 10));

        List<BrightAuraService.MobileAuraSource> mobile = List.of(
                new BrightAuraService.MobileAuraSource(OVERWORLD, new BlockPos(-75, 64, 12), 24),
                new BrightAuraService.MobileAuraSource(NETHER, new BlockPos(0, 64, 0), 24)
        );

        int minX = -100, maxX = 110, minZ = -80, maxZ = 80;
        MapSliceSampler.AuraSliceIndex index = MapSliceSampler.buildAuraSliceIndex(
                settlement, OVERWORLD, mobile, minX, maxX, minZ, maxZ);

        // Only 3 anchors intersect the overworld viewport (Totem + near torch + overworld mobile)
        assertEquals(3, index.size());
        assertFalse(index.isEmpty());

        for (int z = minZ; z <= maxZ; z += 4) {
            for (int x = minX; x <= maxX; x += 4) {
                boolean expected = BrightAuraService.isInsideBrightAuraXZ(settlement, OVERWORLD, x, z, mobile);
                boolean actual = index.containsXZ(x, z);
                assertEquals(expected, actual, "Mismatch at (" + x + ", " + z + ")");
            }
        }
    }

    @Test
    void auraSliceIndexEmptyWhenViewportOutsideAllAuras() {
        PlayerSettlement settlement = new PlayerSettlement(UUID.randomUUID());
        settlement.tryPlaceTotem(OVERWORLD, new BlockPos(0, 64, 0));

        MapSliceSampler.AuraSliceIndex index = MapSliceSampler.buildAuraSliceIndex(
                settlement, OVERWORLD, List.of(), 300, 460, 300, 460);

        assertTrue(index.isEmpty());
        assertFalse(index.containsXZ(350, 350));
    }

    @Test
    void auraSliceIndexRespectsVerticalYLimits() {
        PlayerSettlement settlement = new PlayerSettlement(UUID.randomUUID());
        settlement.tryPlaceTotem(OVERWORLD, new BlockPos(0, 64, 0));
        settlement.registerBrightTorch(OVERWORLD, new BlockPos(80, 30, 0));

        MapSliceSampler.AuraSliceIndex index = MapSliceSampler.buildAuraSliceIndex(
                settlement, OVERWORLD, List.of(), -100, 120, -100, 100);

        assertTrue(index.containsXYZ(0, 88, 0));
        assertFalse(index.containsXYZ(0, 89, 0));
        assertTrue(index.containsXYZ(80, 42, 0));
        assertFalse(index.containsXYZ(80, 43, 0));
    }
}

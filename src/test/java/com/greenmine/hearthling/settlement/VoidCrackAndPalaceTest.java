package com.greenmine.hearthling.settlement;

import com.greenmine.hearthling.settlement.VoidCrackValidator.ResultKind;
import com.greenmine.hearthling.settlement.VoidCrackValidator.ValidationResult;
import com.greenmine.hearthling.settlement.VoidPalaceBlueprint.BlockRole;
import com.greenmine.hearthling.settlement.VoidPalaceBlueprint.PalacePlan;
import com.greenmine.hearthling.settlement.VoidPalaceBlueprint.Placement;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class VoidCrackAndPalaceTest {

    @Test
    void rejectsCavesInsufficientHeadroomAndCloseSettlements() {
        PlayerSettlement settlement = new PlayerSettlement(UUID.randomUUID());
        settlement.tryPlaceTotem("minecraft:overworld", new BlockPos(0, 64, 0));
        settlement.registerBrightTorch("minecraft:overworld", new BlockPos(180, 64, 0));
        assertTrue(settlement.upsertWorkArea(new WorkArea(
                UUID.randomUUID(), "Farm", WorkAreaType.FARM, "minecraft:overworld",
                new BlockPos(195, 64, -5), new BlockPos(203, 68, 5)
        )));

        // Cave / blocked sky
        ValidationResult cave = VoidCrackValidator.validatePlacement(
                false, 30, 320, settlement, "minecraft:overworld", new BlockPos(500, 30, 500));
        assertFalse(cave.isAllowed());
        assertEquals(ResultKind.NOT_OPEN_SKY, cave.kind());

        // Insufficient vertical headroom
        ValidationResult tooHigh = VoidCrackValidator.validatePlacement(
                true, 280, 320, settlement, "minecraft:overworld", new BlockPos(500, 280, 500));
        assertFalse(tooHigh.isAllowed());
        assertEquals(ResultKind.INSUFFICIENT_HEADROOM, tooHigh.kind());

        // Hard-blocked < 128 blocks from Totem
        ValidationResult nearTotem = VoidCrackValidator.validatePlacement(
                true, 64, 320, settlement, "minecraft:overworld", new BlockPos(100, 64, 0));
        assertFalse(nearTotem.isAllowed());
        assertEquals(ResultKind.TOO_CLOSE_TO_TOTEM, nearTotem.kind());

        // Hard-blocked < 64 blocks from Bright Torch
        ValidationResult nearTorch = VoidCrackValidator.validatePlacement(
                true, 64, 320, settlement, "minecraft:overworld", new BlockPos(210, 64, 0));
        assertFalse(nearTorch.isAllowed());
        assertEquals(ResultKind.TOO_CLOSE_TO_OUTPOST, nearTorch.kind());

        // Hard-blocked < 64 blocks from Work Area (80 blocks from torch, 61 blocks from Work Area center at x=199)
        ValidationResult nearArea = VoidCrackValidator.validatePlacement(
                true, 64, 320, settlement, "minecraft:overworld", new BlockPos(260, 64, 0));
        assertFalse(nearArea.isAllowed());
        assertEquals(ResultKind.TOO_CLOSE_TO_OUTPOST, nearArea.kind());

        // Allowed well outside all home bounds
        ValidationResult farAway = VoidCrackValidator.validatePlacement(
                true, 64, 320, settlement, "minecraft:overworld", new BlockPos(500, 64, 500));
        assertTrue(farAway.isAllowed());
        assertEquals(ResultKind.OK, farAway.kind());
    }

    @Test
    void validatesTwoStepConfirmationWindow() {
        BlockPos p1 = new BlockPos(400, 64, 400);
        assertTrue(VoidCrackValidator.isConfirmationValid(100L, 250L, p1, new BlockPos(401, 64, 401)));
        assertFalse(VoidCrackValidator.isConfirmationValid(100L, 301L, p1, p1)); // Expired (>200t)
        assertFalse(VoidCrackValidator.isConfirmationValid(100L, 150L, p1, new BlockPos(410, 64, 400))); // Too far
    }

    @Test
    void generatesDeterministicUniquePalaceAndAscendingStaircase() {
        BlockPos riftBase = new BlockPos(400, 64, 400);
        PalacePlan plan = VoidPalaceBlueprint.generate(riftBase, Direction.NORTH);

        assertEquals(riftBase, plan.riftBase());
        assertTrue(plan.bossSpawnPos().getY() > riftBase.getY() + VoidPalaceBlueprint.STAIR_RISE);
        assertTrue(plan.skyRiftAnchor().getY() > plan.bossSpawnPos().getY() + 18);
        assertTrue(plan.palaceMax().getY() >= riftBase.getY() + VoidPalaceBlueprint.STAIR_RISE
                + VoidPalaceBlueprint.CENTRAL_SPIRE_HEIGHT);
        assertFalse(plan.placements().isEmpty());

        Set<BlockPos> unique = new HashSet<>();
        int stairCount = 0;
        int lanternCount = 0;
        int amethystBlockCount = 0;
        int runePillarCount = 0;
        int riftVeinCount = 0;
        for (Placement p : plan.placements()) {
            assertTrue(unique.add(p.pos()), "Duplicate blueprint block position at " + p.pos());
            if (p.role() == BlockRole.DEEPSLATE_BRICK_STAIRS
                    || p.role() == BlockRole.POLISHED_BLACKSTONE_BRICK_STAIRS) {
                stairCount++;
            }
            if (p.role() == BlockRole.SOUL_LANTERN) lanternCount++;
            if (p.role() == BlockRole.AMETHYST_BLOCK) amethystBlockCount++;
            if (p.role() == BlockRole.VOID_RUNE_PILLAR) runePillarCount++;
            if (p.role() == BlockRole.RIFT_VEIN_STONE) riftVeinCount++;
        }
        assertEquals(6 * VoidPalaceBlueprint.STAIR_RISE, stairCount);
        assertTrue(lanternCount >= 4);
        assertTrue(amethystBlockCount >= 4);
        assertTrue(runePillarCount >= 16);
        assertTrue(riftVeinCount >= 20);
    }
}

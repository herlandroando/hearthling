package com.greenmine.hearthling.settlement;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class BrightAuraServiceTest {

    @Test
    void totemProjects64BlockBrightAuraAndBlocksDarkness() {
        PlayerSettlement s = new PlayerSettlement(UUID.randomUUID());
        assertTrue(s.tryPlaceTotem("minecraft:overworld", new BlockPos(0, 64, 0)));

        assertTrue(BrightAuraService.isInsideBrightAura(s, "minecraft:overworld", new BlockPos(64, 64, 0)));
        assertFalse(BrightAuraService.isInsideBrightAura(s, "minecraft:overworld", new BlockPos(65, 64, 0)));
        // Capped vertical Y-radius for Totem (±24 blocks)
        assertTrue(BrightAuraService.isInsideBrightAura(s, "minecraft:overworld", new BlockPos(0, 88, 0)));
        assertTrue(BrightAuraService.isInsideBrightAura(s, "minecraft:overworld", new BlockPos(0, 40, 0)));
        assertFalse(BrightAuraService.isInsideBrightAura(s, "minecraft:overworld", new BlockPos(0, 89, 0)));
        assertFalse(BrightAuraService.isInsideBrightAura(s, "minecraft:overworld", new BlockPos(0, 39, 0)));
        assertFalse(BrightAuraService.isInsideBrightAura(s, "minecraft:the_nether", new BlockPos(0, 64, 0)));
    }

    @Test
    void brightTorchExtendsAuraBy24BlocksUntilDestroyed() {
        PlayerSettlement s = new PlayerSettlement(UUID.randomUUID());
        BrightTorchRecord torch = s.registerBrightTorch("minecraft:overworld", new BlockPos(200, 64, 200));

        assertTrue(BrightAuraService.isInsideBrightAura(s, "minecraft:overworld", new BlockPos(224, 64, 200)));
        assertFalse(BrightAuraService.isInsideBrightAura(s, "minecraft:overworld", new BlockPos(225, 64, 200)));
        // Capped vertical Y-radius for Bright Torch (±12 blocks)
        assertTrue(BrightAuraService.isInsideBrightAura(s, "minecraft:overworld", new BlockPos(200, 76, 200)));
        assertTrue(BrightAuraService.isInsideBrightAura(s, "minecraft:overworld", new BlockPos(200, 52, 200)));
        assertFalse(BrightAuraService.isInsideBrightAura(s, "minecraft:overworld", new BlockPos(200, 77, 200)));
        assertFalse(BrightAuraService.isInsideBrightAura(s, "minecraft:overworld", new BlockPos(200, 51, 200)));

        // Effective radius shrinks as HP drops below 50% and 25%
        torch.damage(21.0f); // 19/40 HP -> 16m
        assertEquals(16, torch.getEffectiveRadius());
        assertTrue(BrightAuraService.isInsideBrightAura(s, "minecraft:overworld", new BlockPos(216, 64, 200)));
        assertFalse(BrightAuraService.isInsideBrightAura(s, "minecraft:overworld", new BlockPos(217, 64, 200)));

        torch.damage(10.0f); // 9/40 HP -> 12m
        assertEquals(12, torch.getEffectiveRadius());
        assertTrue(BrightAuraService.isInsideBrightAura(s, "minecraft:overworld", new BlockPos(212, 64, 200)));
        assertFalse(BrightAuraService.isInsideBrightAura(s, "minecraft:overworld", new BlockPos(213, 64, 200)));

        assertTrue(torch.damage(9.0f)); // 0 HP -> extinguished
        assertTrue(torch.isDestroyed());
        assertEquals(0, torch.getEffectiveRadius());
        assertFalse(BrightAuraService.isInsideBrightAura(s, "minecraft:overworld", new BlockPos(200, 64, 200)));

        // Relighting restores aura coverage
        torch.heal(20.0f);
        assertFalse(torch.isDestroyed());
        assertEquals(16, torch.getEffectiveRadius());
        assertTrue(BrightAuraService.isInsideBrightAura(s, "minecraft:overworld", new BlockPos(216, 64, 200)));
    }

    @Test
    void workAreaValidationRequiresBrightAuraCoverage() {
        PlayerSettlement s = new PlayerSettlement(UUID.randomUUID());
        s.tryPlaceTotem("minecraft:overworld", new BlockPos(0, 64, 0));

        WorkArea valid = new WorkArea(UUID.randomUUID(), "Wheat Field", WorkAreaType.FARM,
                "minecraft:overworld", new BlockPos(-10, 63, -10), new BlockPos(10, 66, 10));
        assertTrue(s.upsertWorkArea(valid));

        WorkArea dark = new WorkArea(UUID.randomUUID(), "Dark Outpost", WorkAreaType.BUILDING,
                "minecraft:overworld", new BlockPos(120, 40, 120), new BlockPos(130, 50, 130));
        assertFalse(s.upsertWorkArea(dark));

        // Placing a Bright Torch makes the outpost area valid
        s.registerBrightTorch("minecraft:overworld", new BlockPos(125, 45, 125));
        assertTrue(s.upsertWorkArea(dark));

        // Mine Shaft Gates are NOT restricted by Bright Aura (remote gates allowed; miners carry Bright Torch)
        MineShaftGateRecord remoteGate = MineShaftGateRecord.createNew(
                "Deep Gate", "minecraft:overworld", new BlockPos(0, 25, 0));
        remoteGate.setDescentDirection(net.minecraft.core.Direction.EAST);
        remoteGate.setStairWidth(2);
        assertTrue(s.upsertMineShaftGate(remoteGate));

        // Serialization round-trip preserves MineShaftGateRecord stair settings
        MineShaftGateRecord loadedGate = PlayerSettlement.fromNbt(s.toNbt()).getMineShaftGate(remoteGate.getId());
        assertNotNull(loadedGate);
        assertEquals("Deep Gate", loadedGate.getName());
        assertEquals(-58, loadedGate.getTargetY());
        assertEquals(net.minecraft.core.Direction.EAST, loadedGate.getDescentDirection());
        assertEquals(2, loadedGate.getStairWidth());
    }

    @Test
    void earthlingRecordSerializesHybridGuardDutyAndEscortTarget() {
        EarthlingRecord rec = new EarthlingRecord(UUID.randomUUID(), "Aria");
        UUID escortId = UUID.randomUUID();
        rec.setGuardDutyMode(GuardDutyMode.ESCORT_EARTHLING);
        rec.setGuardEscortTargetId(escortId);

        EarthlingRecord loaded = EarthlingRecord.fromNbt(rec.toNbt());
        assertEquals(GuardDutyMode.ESCORT_EARTHLING, loaded.getGuardDutyMode());
        assertEquals(escortId, loaded.getGuardEscortTargetId());
    }

    @Test
    void mobileBrightTorchProjects24BlockAuraAndSafePoint() {
        PlayerSettlement s = new PlayerSettlement(UUID.randomUUID());
        s.tryPlaceTotem("minecraft:overworld", new BlockPos(0, 64, 0));

        BlockPos carrierPos = new BlockPos(300, 64, 300);
        List<BrightAuraService.MobileAuraSource> mobile = List.of(
                new BrightAuraService.MobileAuraSource("minecraft:overworld", carrierPos, BrightAuraService.MOBILE_BRIGHT_TORCH_RADIUS)
        );

        assertFalse(BrightAuraService.isInsideBrightAura(s, "minecraft:overworld", new BlockPos(314, 64, 300)));
        assertTrue(BrightAuraService.isInsideBrightAura(s, "minecraft:overworld", new BlockPos(314, 64, 300), mobile));
        assertFalse(BrightAuraService.isInsideBrightAura(s, "minecraft:overworld", new BlockPos(315, 64, 300), mobile));
        assertFalse(BrightAuraService.isInsideBrightAura(s, "minecraft:overworld", new BlockPos(300, 77, 300), mobile));
        assertFalse(BrightAuraService.isInsideBrightAura(s, "minecraft:the_nether", carrierPos, mobile));

        BlockPos nearest = BrightAuraService.findNearestSafePoint(s, "minecraft:overworld", new BlockPos(310, 64, 300), mobile);
        assertEquals(carrierPos, nearest);
    }
}

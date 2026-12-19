package com.greenmine.hearthling.settlement;

import com.greenmine.hearthling.earthling.task.CopperDrillLogic;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class StationCopperBoostLogicTest {

    @Test
    void fuelClassificationMatchesCopperDrillRules() {
        assertEquals(CopperDrillLogic.DrillFuelKind.COPPER_INGOT,
                StationCopperBoostLogic.classifyFuel(new ItemStack(Items.COPPER_INGOT)));
        assertEquals(CopperDrillLogic.DrillFuelKind.COPPER_BLOCK,
                StationCopperBoostLogic.classifyFuel(new ItemStack(Items.COPPER_BLOCK)));
        assertEquals(CopperDrillLogic.DrillFuelKind.NONE,
                StationCopperBoostLogic.classifyFuel(new ItemStack(Items.RAW_COPPER)));
        assertEquals(CopperDrillLogic.DrillFuelKind.NONE,
                StationCopperBoostLogic.classifyFuel(ItemStack.EMPTY));
        assertEquals(32, StationCopperBoostLogic.INGOT_CHARGE);
        assertEquals(288, StationCopperBoostLogic.BLOCK_CHARGE);
    }

    @Test
    void chargeClampingAndConsumptionStayBounded() {
        assertEquals(0, StationCopperBoostLogic.clampCharge(-15));
        assertEquals(32, StationCopperBoostLogic.clampCharge(32));
        assertEquals(StationCopperBoostLogic.MAX_STATION_CHARGE, StationCopperBoostLogic.clampCharge(999));

        WorkArea area = new WorkArea(UUID.randomUUID(), "Test Farm", WorkAreaType.FARM,
                "minecraft:overworld", BlockPos.ZERO, BlockPos.ZERO);
        assertFalse(area.isCopperBoostEnabled());
        assertFalse(area.isCopperBoostActive());

        area.setCopperBoostEnabled(true);
        area.setCopperCharge(500);
        assertEquals(StationCopperBoostLogic.MAX_STATION_CHARGE, area.getCopperCharge());
        assertTrue(area.isCopperBoostActive());

        area.consumeCopperCharge(288);
        assertEquals(0, area.getCopperCharge());
        assertFalse(area.isCopperBoostActive());
    }

    @Test
    void workAreaCopperBoostRoundTripsThroughNbt() {
        WorkArea original = new WorkArea(UUID.randomUUID(), "Copper Forge", WorkAreaType.BLACKSMITH,
                "minecraft:overworld", new BlockPos(10, 64, 10), new BlockPos(20, 70, 20));
        original.setCopperBoostEnabled(true);
        original.setCopperCharge(144);

        CompoundTag tag = original.toNbt();
        WorkArea reloaded = WorkArea.fromNbt(tag);

        assertTrue(reloaded.isCopperBoostEnabled());
        assertEquals(144, reloaded.getCopperCharge());
        assertTrue(reloaded.isCopperBoostActive());
    }

    @Test
    void roleScalingHelpersProduceExpectedValues() {
        assertEquals(12, StationCopperBoostLogic.computeBoostedGuardCooldown(18));
        assertEquals(19, StationCopperBoostLogic.computeBoostedGuardCooldown(28));
        assertEquals(10, StationCopperBoostLogic.computeBoostedGuardCooldown(14));

        assertEquals(15, StationCopperBoostLogic.computeReducedMysticCost(20));
        assertEquals(9, StationCopperBoostLogic.computeReducedMysticCost(12));
        assertEquals(1, StationCopperBoostLogic.computeReducedMysticCost(1));

        assertEquals(750, StationCopperBoostLogic.computeBoostedMysticDuration(600));
        assertEquals(2000, StationCopperBoostLogic.computeStretchedBurnTime(1600));
        assertEquals(199, StationCopperBoostLogic.computeBoostedFurnaceProgress(180, 200, 45));
        assertEquals(2, StationCopperBoostLogic.computeMaxForestryExtras(10));
        assertEquals(1, StationCopperBoostLogic.computeMaxForestryExtras(1));
        assertEquals(0, StationCopperBoostLogic.computeMaxForestryExtras(0));
    }

    @Test
    void everyWorkAreaTypeHasNonEmptyPerkSummary() {
        for (WorkAreaType type : WorkAreaType.values()) {
            String summary = StationCopperBoostLogic.getPerkTooltipSummary(type);
            assertNotNull(summary, "Missing perk summary for " + type);
            assertFalse(summary.isBlank(), "Blank perk summary for " + type);
        }
    }
}

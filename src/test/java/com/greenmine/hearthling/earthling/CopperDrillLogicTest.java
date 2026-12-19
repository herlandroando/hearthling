package com.greenmine.hearthling.earthling;

import com.greenmine.hearthling.earthling.task.CopperDrillLogic;
import com.greenmine.hearthling.earthling.task.TaskSettings;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CopperDrillLogicTest {

    @Test
    void classifiesRefinedCopperIngotsAndBlocksOnly() {
        assertEquals(CopperDrillLogic.DrillFuelKind.COPPER_INGOT,
                CopperDrillLogic.classifyFuelById("minecraft:copper_ingot"));
        assertEquals(32, CopperDrillLogic.classifyFuelById("minecraft:copper_ingot").getChargeValue());

        assertEquals(CopperDrillLogic.DrillFuelKind.COPPER_BLOCK,
                CopperDrillLogic.classifyFuelById("minecraft:copper_block"));
        assertEquals(288, CopperDrillLogic.classifyFuelById("minecraft:copper_block").getChargeValue());

        // Modded copper ingots & blocks supported; raw copper & nuggets excluded for smelting balance
        assertEquals(CopperDrillLogic.DrillFuelKind.COPPER_INGOT,
                CopperDrillLogic.classifyFuelById("thermal:copper_ingot"));
        assertEquals(CopperDrillLogic.DrillFuelKind.NONE,
                CopperDrillLogic.classifyFuelById("minecraft:raw_copper"));
        assertEquals(CopperDrillLogic.DrillFuelKind.NONE,
                CopperDrillLogic.classifyFuelById("create:copper_nugget"));
    }

    @Test
    void durabilitySaveChanceAndOreBurstCapAreBalanced() {
        assertTrue(CopperDrillLogic.shouldPreserveDurability(0.0));
        assertTrue(CopperDrillLogic.shouldPreserveDurability(0.499));
        assertFalse(CopperDrillLogic.shouldPreserveDurability(0.50));
        assertFalse(CopperDrillLogic.shouldPreserveDurability(0.95));

        assertEquals(0, CopperDrillLogic.computeMaxOreBurstExtras(0));
        assertEquals(1, CopperDrillLogic.computeMaxOreBurstExtras(1));
        assertEquals(2, CopperDrillLogic.computeMaxOreBurstExtras(2));
        assertEquals(2, CopperDrillLogic.computeMaxOreBurstExtras(32));
    }

    @Test
    void taskSettingsSerializesCopperDrillToggle() {
        TaskSettings s = new TaskSettings();
        assertFalse(s.isCopperDrillEnabled());
        s.setCopperDrillEnabled(true);

        TaskSettings loaded = new TaskSettings();
        loaded.fromTag(s.toTag());
        assertTrue(loaded.isCopperDrillEnabled());
    }
}

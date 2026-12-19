package com.greenmine.hearthling.earthling.sim;

import com.greenmine.hearthling.earthling.task.ToolSaverMode;
import com.greenmine.hearthling.settlement.BlacksmithMaterialFilter;
import com.greenmine.hearthling.settlement.BlacksmithMaterialFilter.MaterialTier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class BlacksmithRepairPlannerTest {

    @Test
    void repairThresholdTriggersAt25PercentDamageOrToolSaverProtection() {
        // 250 max durability -> step is 62 (250 / 4)
        assertEquals(62, BlacksmithRepairPlanner.computeRepairStep(250));
        assertFalse(BlacksmithRepairPlanner.needsRepair(250, 0, false));
        assertFalse(BlacksmithRepairPlanner.needsRepair(250, 61, false));
        assertTrue(BlacksmithRepairPlanner.needsRepair(250, 62, false));
        assertTrue(BlacksmithRepairPlanner.needsRepair(250, 248, false));

        // Tool-Saver protection overrides threshold even on high-durability items
        assertTrue(BlacksmithRepairPlanner.needsRepair(250, 249, true));

        // Low-max-damage items still trigger at <= 2 remaining
        assertTrue(BlacksmithRepairPlanner.needsRepair(10, 8, false));
    }

    @Test
    void computeMaxRepairUnitsCapsAtFourVanillaUnits() {
        assertEquals(0, BlacksmithRepairPlanner.computeMaxRepairUnits(250, 0));
        assertEquals(1, BlacksmithRepairPlanner.computeMaxRepairUnits(250, 62));
        assertEquals(2, BlacksmithRepairPlanner.computeMaxRepairUnits(250, 63));
        assertEquals(4, BlacksmithRepairPlanner.computeMaxRepairUnits(250, 249));
    }

    @Test
    void validRepairMaterialsSupportVanillaAndRoleToolFallbacks() {
        ItemStack ironPick = new ItemStack(Items.IRON_PICKAXE);
        assertTrue(BlacksmithRepairPlanner.isValidRepairMaterial(ironPick, new ItemStack(Items.IRON_INGOT)));
        assertFalse(BlacksmithRepairPlanner.isValidRepairMaterial(ironPick, new ItemStack(Items.DIAMOND)));

        ItemStack shears = new ItemStack(Items.SHEARS);
        assertTrue(BlacksmithRepairPlanner.isValidRepairMaterial(shears, new ItemStack(Items.IRON_INGOT)));
        assertFalse(BlacksmithRepairPlanner.isValidRepairMaterial(shears, new ItemStack(Items.STRING)));

        ItemStack bow = new ItemStack(Items.BOW);
        ItemStack crossbow = new ItemStack(Items.CROSSBOW);
        ItemStack rod = new ItemStack(Items.FISHING_ROD);
        ItemStack string = new ItemStack(Items.STRING);
        assertTrue(BlacksmithRepairPlanner.isValidRepairMaterial(bow, string));
        assertTrue(BlacksmithRepairPlanner.isValidRepairMaterial(crossbow, string));
        assertTrue(BlacksmithRepairPlanner.isValidRepairMaterial(rod, string));
        assertFalse(BlacksmithRepairPlanner.isValidRepairMaterial(bow, new ItemStack(Items.IRON_INGOT)));
    }

    @Test
    void stackNeedsRepairRespectsToolSaverMode() {
        ItemStack ironPick = new ItemStack(Items.IRON_PICKAXE);
        ironPick.setDamageValue(10);
        assertFalse(BlacksmithRepairPlanner.needsRepair(ironPick, ToolSaverMode.VALUABLE));

        ironPick.setDamageValue(ironPick.getMaxDamage() - 1);
        assertTrue(BlacksmithRepairPlanner.needsRepair(ironPick, ToolSaverMode.VALUABLE));

        ironPick.setDamageValue(62);
        assertTrue(BlacksmithRepairPlanner.needsRepair(ironPick, ToolSaverMode.OFF));
    }

    @Test
    void isTierAllowedHonorsBlacksmithMaterialFilter() {
        ItemStack ironPick = new ItemStack(Items.IRON_PICKAXE);
        ItemStack diamondPick = new ItemStack(Items.DIAMOND_PICKAXE);
        ItemStack bow = new ItemStack(Items.BOW);

        assertTrue(BlacksmithRepairPlanner.isTierAllowed(ironPick, BlacksmithMaterialFilter.DEFAULT));
        assertFalse(BlacksmithRepairPlanner.isTierAllowed(diamondPick, BlacksmithMaterialFilter.DEFAULT));
        assertFalse(BlacksmithRepairPlanner.isTierAllowed(bow, BlacksmithMaterialFilter.DEFAULT));

        BlacksmithMaterialFilter woodAndDiamond = BlacksmithMaterialFilter.of(
                Set.of(MaterialTier.WOOD, MaterialTier.DIAMOND));
        assertTrue(BlacksmithRepairPlanner.isTierAllowed(diamondPick, woodAndDiamond));
        assertTrue(BlacksmithRepairPlanner.isTierAllowed(bow, woodAndDiamond));
        assertFalse(BlacksmithRepairPlanner.isTierAllowed(ironPick, woodAndDiamond));
        assertFalse(BlacksmithRepairPlanner.isTierAllowed(ironPick, BlacksmithMaterialFilter.NONE));
    }
}

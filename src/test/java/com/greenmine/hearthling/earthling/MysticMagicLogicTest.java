package com.greenmine.hearthling.earthling;

import com.greenmine.hearthling.earthling.task.MysticMagicLogic;
import com.greenmine.hearthling.earthling.task.MysticMagicLogic.ReagentKind;
import com.greenmine.hearthling.settlement.MysticSpellFocus;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MysticMagicLogicTest {

    @Test
    void copperAndBronzeAreAlwaysEnabledAndTwoIngotsEqualFullBar() {
        ReagentKind copper = MysticMagicLogic.classifyReagentById("minecraft:copper_ingot");
        ReagentKind bronze = MysticMagicLogic.classifyReagentById("mekanism:bronze_ingot");
        ReagentKind rawCopper = MysticMagicLogic.classifyReagentById("minecraft:raw_copper");
        ReagentKind copperBlock = MysticMagicLogic.classifyReagentById("minecraft:copper_block");

        assertEquals(ReagentKind.COPPER_INGOT, copper);
        assertEquals(ReagentKind.COPPER_INGOT, bronze);
        assertEquals(50, copper.getChargeValue());
        assertEquals(100, copper.getChargeValue() * 2);
        assertEquals(35, rawCopper.getChargeValue());
        assertEquals(450, copperBlock.getChargeValue());

        assertTrue(MysticMagicLogic.isAllowedReagent(copper, false));
        assertTrue(MysticMagicLogic.isAllowedReagent(bronze, false));
        assertTrue(MysticMagicLogic.isAllowedReagent(rawCopper, false));
        assertTrue(MysticMagicLogic.isAllowedReagent(copperBlock, false));
    }

    @Test
    void specialtyCatalystsRequireExplicitOptInConsent() {
        ReagentKind amethyst = MysticMagicLogic.classifyReagentById("minecraft:amethyst_shard");
        ReagentKind redstone = MysticMagicLogic.classifyReagentById("minecraft:redstone");
        ReagentKind lapis = MysticMagicLogic.classifyReagentById("minecraft:lapis_lazuli");
        ReagentKind gold = MysticMagicLogic.classifyReagentById("minecraft:gold_ingot");

        assertTrue(amethyst.isSpecialtyCatalyst());
        assertTrue(redstone.isSpecialtyCatalyst());
        assertTrue(lapis.isSpecialtyCatalyst());
        assertTrue(gold.isSpecialtyCatalyst());

        // Blocked by default when allowSpecialtyCatalysts == false
        assertFalse(MysticMagicLogic.isAllowedReagent(amethyst, false));
        assertFalse(MysticMagicLogic.isAllowedReagent(redstone, false));
        assertFalse(MysticMagicLogic.isAllowedReagent(lapis, false));
        assertFalse(MysticMagicLogic.isAllowedReagent(gold, false));

        // Allowed only when user explicitly toggles Catalysts ON
        assertTrue(MysticMagicLogic.isAllowedReagent(amethyst, true));
        assertTrue(MysticMagicLogic.isAllowedReagent(redstone, true));
        assertTrue(MysticMagicLogic.isAllowedReagent(lapis, true));
        assertTrue(MysticMagicLogic.isAllowedReagent(gold, true));
    }

    @Test
    void autoFocusPrioritizesHealThenCombatThenFarmBarnThenWorkers() {
        assertEquals(MysticSpellFocus.VITALITY_HEAL,
                MysticMagicLogic.chooseAutoFocus(true, true, true, true));
        assertEquals(MysticSpellFocus.VALOR_WARD,
                MysticMagicLogic.chooseAutoFocus(false, true, true, true));
        assertEquals(MysticSpellFocus.HARVEST_FLOCK,
                MysticMagicLogic.chooseAutoFocus(false, false, true, true));
        assertEquals(MysticSpellFocus.FORTUNE_HASTE,
                MysticMagicLogic.chooseAutoFocus(false, false, false, true));
    }

    @Test
    void singleTargetVsAoeAndRefreshThresholds() {
        assertTrue(MysticMagicLogic.shouldUseSingleTarget(true, 1, false));
        assertTrue(MysticMagicLogic.shouldUseSingleTarget(false, 1, false));
        assertFalse(MysticMagicLogic.shouldUseSingleTarget(false, 2, false));
        assertFalse(MysticMagicLogic.shouldUseSingleTarget(false, 1, true));

        assertEquals(15, MysticMagicLogic.getCastCost(true));
        assertEquals(25, MysticMagicLogic.getCastCost(false));

        assertTrue(MysticMagicLogic.needsBuffRefresh(0, 900));
        assertTrue(MysticMagicLogic.needsBuffRefresh(120, 900));
        assertFalse(MysticMagicLogic.needsBuffRefresh(400, 900));

        assertEquals(1200, MysticMagicLogic.computeEffectiveDuration(false, true, 900, 1200));
        assertEquals(1500, MysticMagicLogic.computeEffectiveDuration(true, true, 900, 1200));
    }

    @Test
    void bonusDropAndBuildBlockSaveRollsAreBounded() {
        assertEquals(0, MysticMagicLogic.rollBonusDropCount(0.35, 1, 0.50));
        assertEquals(1, MysticMagicLogic.rollBonusDropCount(0.35, 1, 0.10));
        assertEquals(2, MysticMagicLogic.rollBonusDropCount(0.85, 2, 0.10));
        assertEquals(1, MysticMagicLogic.rollBonusDropCount(0.85, 2, 0.60));

        assertTrue(MysticMagicLogic.shouldPreserveBuildBlock(true, 0.10));
        assertFalse(MysticMagicLogic.shouldPreserveBuildBlock(true, 0.25));
        assertFalse(MysticMagicLogic.shouldPreserveBuildBlock(false, 0.01));
    }
}

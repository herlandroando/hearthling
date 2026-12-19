package com.greenmine.hearthling.earthling;

import com.greenmine.hearthling.earthling.sim.BlacksmithSmeltPlanner;
import com.greenmine.hearthling.settlement.CookItemFilter;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class BlacksmithSmeltPlannerTest {
    @Test
    void rejectsFoodRecipesUnconditionally() {
        assertFalse(BlacksmithSmeltPlanner.shouldSmelt(
                CookItemFilter.ANY, "minecraft:beef", "minecraft:cooked_beef",
                Set.of(), Set.of(), true, true));
        assertFalse(BlacksmithSmeltPlanner.shouldSmelt(
                CookItemFilter.ofWhitelist(List.of("minecraft:baked_potato")),
                "minecraft:potato", "minecraft:baked_potato",
                Set.of(), Set.of(), true, true));
    }

    @Test
    void defaultAnySmeltsOresAndSkipsLogsAndBuildingBlocks() {
        assertTrue(BlacksmithSmeltPlanner.shouldSmelt(
                CookItemFilter.ANY, "minecraft:raw_iron", "minecraft:iron_ingot",
                Set.of("c:raw_materials"), Set.of("c:ingots"), false, false));
        assertTrue(BlacksmithSmeltPlanner.shouldSmelt(
                CookItemFilter.ANY, "minecraft:deepslate_gold_ore", "minecraft:gold_ingot",
                Set.of(), Set.of(), false, false));
        assertTrue(BlacksmithSmeltPlanner.shouldSmelt(
                CookItemFilter.ANY, "minecraft:ancient_debris", "minecraft:netherite_scrap",
                Set.of(), Set.of(), false, false));
        assertTrue(BlacksmithSmeltPlanner.shouldSmelt(
                CookItemFilter.ANY, "create:crushed_raw_zinc", "create:zinc_ingot",
                Set.of(), Set.of("c:ingots"), false, false));

        assertFalse(BlacksmithSmeltPlanner.shouldSmelt(
                CookItemFilter.ANY, "minecraft:oak_log", "minecraft:charcoal",
                Set.of("minecraft:logs_that_burn"), Set.of("minecraft:coals"), false, false));
        assertFalse(BlacksmithSmeltPlanner.shouldSmelt(
                CookItemFilter.ANY, "minecraft:cobblestone", "minecraft:stone",
                Set.of(), Set.of(), false, false));
        assertFalse(BlacksmithSmeltPlanner.shouldSmelt(
                CookItemFilter.ANY, "minecraft:sand", "minecraft:glass",
                Set.of(), Set.of(), false, false));
    }

    @Test
    void explicitWhitelistCanOptInLogsAndCobbleAndBlacklistExcludesOres() {
        CookItemFilter allowCharcoalAndGlass = CookItemFilter.ofWhitelist(List.of(
                "minecraft:charcoal", "minecraft:glass"
        ));
        assertTrue(BlacksmithSmeltPlanner.shouldSmelt(
                allowCharcoalAndGlass, "minecraft:oak_log", "minecraft:charcoal",
                Set.of(), Set.of(), false, false));
        assertTrue(BlacksmithSmeltPlanner.shouldSmelt(
                allowCharcoalAndGlass, "minecraft:sand", "minecraft:glass",
                Set.of(), Set.of(), false, false));
        assertFalse(BlacksmithSmeltPlanner.shouldSmelt(
                allowCharcoalAndGlass, "minecraft:raw_iron", "minecraft:iron_ingot",
                Set.of(), Set.of(), false, false));

        CookItemFilter denyCopper = CookItemFilter.ofBlacklist(List.of("minecraft:copper_ingot"));
        assertFalse(BlacksmithSmeltPlanner.shouldSmelt(
                denyCopper, "minecraft:raw_copper", "minecraft:copper_ingot",
                Set.of("c:raw_materials"), Set.of("c:ingots"), false, false));
        assertTrue(BlacksmithSmeltPlanner.shouldSmelt(
                denyCopper, "minecraft:raw_iron", "minecraft:iron_ingot",
                Set.of("c:raw_materials"), Set.of("c:ingots"), false, false));
        assertFalse(BlacksmithSmeltPlanner.shouldSmelt(
                denyCopper, "minecraft:cobblestone", "minecraft:stone",
                Set.of(), Set.of(), false, false));
    }
}

package com.greenmine.hearthling.earthling;

import com.greenmine.hearthling.earthling.task.HarvestFilterMatcher;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class HarvestFilterMatcherTest {
    @Test
    void matchesBlockItemAndTagRules() {
        List<String> rules = List.of(
                "block:minecraft:iron_ore",
                "item:minecraft:raw_gold",
                "tag:forge:ores/diamond"
        );

        assertTrue(HarvestFilterMatcher.matchesIdRules(rules, "minecraft:iron_ore", "minecraft:raw_iron", Set.of()));
        assertTrue(HarvestFilterMatcher.matchesIdRules(rules, "minecraft:deepslate_iron_ore", "minecraft:raw_iron", Set.of()));
        assertTrue(HarvestFilterMatcher.matchesIdRules(rules, "minecraft:deepslate_gold_ore", "minecraft:raw_gold", Set.of()));
        assertTrue(HarvestFilterMatcher.matchesIdRules(rules, "minecraft:deepslate_diamond_ore", "minecraft:diamond", Set.of("forge:ores/diamond")));

        assertFalse(HarvestFilterMatcher.matchesIdRules(rules, "minecraft:stone", "minecraft:cobblestone", Set.of("minecraft:stone_ore_replaceables")));
        assertFalse(HarvestFilterMatcher.matchesIdRules(List.of(), "minecraft:diamond_ore", "minecraft:diamond", Set.of()));
    }
}

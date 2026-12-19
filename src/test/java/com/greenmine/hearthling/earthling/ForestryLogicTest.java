package com.greenmine.hearthling.earthling;

import com.greenmine.hearthling.earthling.sim.ForestryController;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ForestryLogicTest {
    @Test
    void naturalTreeRequiresAtLeastTwoNonPersistentLeaves() {
        assertFalse(ForestryController.isNaturalTree(0));
        assertFalse(ForestryController.isNaturalTree(1));
        assertTrue(ForestryController.isNaturalTree(2));
        assertTrue(ForestryController.isNaturalTree(12));
    }

    @Test
    void mapsLogsToMatchingSaplings() {
        assertEquals("minecraft:oak_sapling", ForestryController.resolveSaplingIdForLog("minecraft:oak_log"));
        assertEquals("minecraft:spruce_sapling", ForestryController.resolveSaplingIdForLog("minecraft:spruce_log"));
        assertEquals("minecraft:mangrove_propagule", ForestryController.resolveSaplingIdForLog("minecraft:mangrove_log"));
        assertEquals("minecraft:cherry_sapling", ForestryController.resolveSaplingIdForLog("minecraft:cherry_log"));
        assertEquals("modded:pine_sapling", ForestryController.resolveSaplingIdForLog("modded:pine_log"));
        assertNull(ForestryController.resolveSaplingIdForLog(""));
    }
}

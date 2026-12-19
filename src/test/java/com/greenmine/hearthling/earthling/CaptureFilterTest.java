package com.greenmine.hearthling.earthling;

import com.greenmine.hearthling.earthling.sim.CaptureFilter;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CaptureFilterTest {
    @Test
    void categoryTogglesAndHostileServerOverrideWork() {
        assertTrue(CaptureFilter.matchesRules("minecraft:cow", true, false, false,
                true, false, false, true, List.of()));
        assertFalse(CaptureFilter.matchesRules("minecraft:villager", false, true, false,
                true, false, false, true, List.of()));
        assertTrue(CaptureFilter.matchesRules("minecraft:villager", false, true, false,
                true, true, false, true, List.of()));

        assertTrue(CaptureFilter.matchesRules("minecraft:zombie", false, false, true,
                true, false, true, true, List.of()));
        assertFalse(CaptureFilter.matchesRules("minecraft:zombie", false, false, true,
                true, false, true, false, List.of()));
    }

    @Test
    void entityWhitelistSupportsExactAndNamespaceWildcard() {
        List<String> filter = List.of("minecraft:cow", "alexsmobs:*");

        assertTrue(CaptureFilter.matchesRules("minecraft:cow", true, false, false,
                true, false, false, true, filter));
        assertFalse(CaptureFilter.matchesRules("minecraft:sheep", true, false, false,
                true, false, false, true, filter));
        assertTrue(CaptureFilter.matchesRules("alexsmobs:grizzly_bear", false, true, false,
                false, true, false, true, filter));
    }

    @Test
    void penSafeZoneProtectsMobsAlreadyInsidePen() {
        BlockPos pen = new BlockPos(100, 64, -20);
        assertTrue(CaptureFilter.isInsidePenSafeZone(102.0, 64.0, -18.0, pen, 5.0));
        assertFalse(CaptureFilter.isInsidePenSafeZone(112.0, 64.0, -20.0, pen, 5.0));
        assertFalse(CaptureFilter.isInsidePenSafeZone(100.5, 72.0, -19.5, pen, 5.0));
    }
}

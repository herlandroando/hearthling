package com.greenmine.hearthling.earthling;

import com.greenmine.hearthling.earthling.sim.LivestockController;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LivestockLogicTest {
    @Test
    void cullingProtectsBabiesNamedMobsAndTamedPets() {
        assertTrue(LivestockController.isEligibleForCulling(false, false, false));
        assertFalse(LivestockController.isEligibleForCulling(true, false, false));
        assertFalse(LivestockController.isEligibleForCulling(false, true, false));
        assertFalse(LivestockController.isEligibleForCulling(false, false, true));
    }

    @Test
    void capAndBreedingCalculationsWorkCorrectly() {
        assertEquals(0, LivestockController.computeExcessAdultCount(8, 10));
        assertEquals(0, LivestockController.computeExcessAdultCount(10, 10));
        assertEquals(3, LivestockController.computeExcessAdultCount(13, 10));

        assertTrue(LivestockController.canBreedSpecies(6, 10, 2));
        assertFalse(LivestockController.canBreedSpecies(10, 10, 4));
        assertFalse(LivestockController.canBreedSpecies(4, 10, 1));
    }

    @Test
    void cullAboveDecoupledFromMaxPerSpecies() {
        int maxPerSpecies = 8;
        int cullAbove = 4;

        // Under Max/Type (4 adults, 2 babies = 6 total): breeding allowed, culling not triggered
        assertTrue(LivestockController.canBreedSpecies(6, maxPerSpecies, 4));
        assertEquals(0, LivestockController.computeExcessAdultCount(4, cullAbove));

        // Babies grow up (6 adults, 2 babies = 8 total): breeding capped, 2 adults over Cull Above
        assertFalse(LivestockController.canBreedSpecies(8, maxPerSpecies, 6));
        assertEquals(2, LivestockController.computeExcessAdultCount(6, cullAbove));
    }
}

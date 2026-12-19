package com.greenmine.hearthling.item;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MysticStaffHelperTest {

    @Test
    void twoCopperIngotsFillFullHundredChargeBarAndReserveOverflowsCleanly() {
        int[] afterOne = MysticStaffHelper.computeAddToPool(0, 0, 50);
        assertEquals(50, afterOne[0]);
        assertEquals(0, afterOne[1]);
        assertEquals(50, afterOne[2]);

        int[] afterTwo = MysticStaffHelper.computeAddToPool(afterOne[0], afterOne[1], 50);
        assertEquals(100, afterTwo[0]);
        assertEquals(0, afterTwo[1]);
        assertEquals(50, afterTwo[2]);

        // Copper block (+450) overflows into reserve without wasting value
        int[] afterBlock = MysticStaffHelper.computeAddToPool(0, 0, 450);
        assertEquals(100, afterBlock[0]);
        assertEquals(350, afterBlock[1]);
        assertEquals(450, afterBlock[2]);
    }

    @Test
    void consumeChargePromotesReserveBackIntoActiveBar() {
        int[] afterCast = MysticStaffHelper.computeConsumeFromPool(100, 350, 25);
        assertNotNull(afterCast);
        assertEquals(100, afterCast[0]);
        assertEquals(325, afterCast[1]);

        int[] emptyAttempt = MysticStaffHelper.computeConsumeFromPool(10, 0, 15);
        assertNull(emptyAttempt);

        int[] singleCast = MysticStaffHelper.computeConsumeFromPool(50, 0, 15);
        assertNotNull(singleCast);
        assertEquals(35, singleCast[0]);
        assertEquals(0, singleCast[1]);
    }
}

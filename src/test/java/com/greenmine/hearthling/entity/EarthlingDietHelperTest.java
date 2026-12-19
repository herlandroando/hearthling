package com.greenmine.hearthling.entity;

import com.greenmine.hearthling.earthling.task.DietMode;
import com.greenmine.hearthling.entity.EarthlingDietHelper.FoodCategory;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class EarthlingDietHelperTest {
    @Test
    void cookedOnlyAllowsOnlyReadyToEat() {
        assertTrue(EarthlingDietHelper.canEat(DietMode.COOKED_ONLY, FoodCategory.READY_TO_EAT));
        assertFalse(EarthlingDietHelper.canEat(DietMode.COOKED_ONLY, FoodCategory.RAW_COOKABLE));
        assertFalse(EarthlingDietHelper.canEat(DietMode.COOKED_ONLY, FoodCategory.HARMFUL));
        assertFalse(EarthlingDietHelper.canEat(DietMode.COOKED_ONLY, FoodCategory.NOT_FOOD));
    }

    @Test
    void preferCookedPrioritizesReadyToEatOverRawAndRejectsHarmful() {
        int readyPrio = EarthlingDietHelper.priorityFor(DietMode.PREFER_COOKED, FoodCategory.READY_TO_EAT);
        int rawPrio = EarthlingDietHelper.priorityFor(DietMode.PREFER_COOKED, FoodCategory.RAW_COOKABLE);
        int harmfulPrio = EarthlingDietHelper.priorityFor(DietMode.PREFER_COOKED, FoodCategory.HARMFUL);

        assertEquals(0, readyPrio);
        assertEquals(1, rawPrio);
        assertTrue(readyPrio < rawPrio);
        assertEquals(-1, harmfulPrio);
    }

    @Test
    void anyFoodAllowsAllFoodWithCookedPreferenceOrder() {
        assertEquals(0, EarthlingDietHelper.priorityFor(DietMode.ANY_FOOD, FoodCategory.READY_TO_EAT));
        assertEquals(1, EarthlingDietHelper.priorityFor(DietMode.ANY_FOOD, FoodCategory.RAW_COOKABLE));
        assertEquals(2, EarthlingDietHelper.priorityFor(DietMode.ANY_FOOD, FoodCategory.HARMFUL));
        assertEquals(-1, EarthlingDietHelper.priorityFor(DietMode.ANY_FOOD, FoodCategory.NOT_FOOD));
    }

    @Test
    void dietModeCyclesAndHandlesInvalidIndex() {
        assertEquals(DietMode.PREFER_COOKED, DietMode.COOKED_ONLY.next());
        assertEquals(DietMode.ANY_FOOD, DietMode.PREFER_COOKED.next());
        assertEquals(DietMode.COOKED_ONLY, DietMode.ANY_FOOD.next());

        assertEquals(DietMode.COOKED_ONLY, DietMode.byIndex(-1));
        assertEquals(DietMode.COOKED_ONLY, DietMode.byIndex(99));
        assertEquals(DietMode.PREFER_COOKED, DietMode.byIndex(1));
    }
}

package com.greenmine.hearthling.earthling;

import com.greenmine.hearthling.entity.EarthlingMood;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class EarthlingMoodTest {
    @Test
    void moodWorkSpeedBracketsWorkCorrectly() {
        assertEquals(0.0f, EarthlingMood.getWorkSpeedMultiplier(0.0f), 0.001f);
        assertTrue(EarthlingMood.isExhausted(0.0f));

        assertEquals(0.65f, EarthlingMood.getWorkSpeedMultiplier(15.0f), 0.001f);
        assertTrue(EarthlingMood.shouldAutoEat(15.0f));

        assertEquals(1.0f, EarthlingMood.getWorkSpeedMultiplier(50.0f), 0.001f);
        assertFalse(EarthlingMood.shouldAutoEat(50.0f));

        assertEquals(1.15f, EarthlingMood.getWorkSpeedMultiplier(85.0f), 0.001f);
    }

    @Test
    void foodRestorationAndDrainClampWithinZeroToHundred() {
        float gain = EarthlingMood.computeFoodMoodGain(8, 0.8f); // steak-tier food
        assertEquals(56.0f, gain, 0.001f);

        assertEquals(100.0f, EarthlingMood.applyFoodGain(80.0f, gain, false), 0.001f);
        assertEquals(0.0f, EarthlingMood.applyActionDrain(0.2f, 0.5f), 0.001f);
        assertEquals(75.0f, EarthlingMood.applyDamagePenalty(80.0f, 2.0f), 0.001f);
    }

    @Test
    void buffedFoodOverchargesMoodUpToOneFiftyAndBoostsWorkSpeed() {
        float buffedGain = EarthlingMood.computeFoodMoodGain(8, 0.8f, 2);
        assertEquals(86.0f, buffedGain, 0.001f);

        assertEquals(150.0f, EarthlingMood.applyFoodGain(90.0f, buffedGain, true), 0.001f);
        assertEquals(135.0f, EarthlingMood.applyFoodGain(135.0f, 20.0f, false), 0.001f);
        assertEquals(1.25f, EarthlingMood.getWorkSpeedMultiplier(135.0f), 0.001f);
    }

    @Test
    void swimDrainScalesByTicksAndClamps() {
        assertEquals(99.0f, EarthlingMood.applySwimDrain(100.0f, 1.0f, 20), 0.001f);
        assertEquals(99.95f, EarthlingMood.applySwimDrain(100.0f, 1.0f, 1), 0.001f);
        assertEquals(0.0f, EarthlingMood.applySwimDrain(0.5f, 1.0f, 20), 0.001f);
        assertEquals(50.0f, EarthlingMood.applySwimDrain(50.0f, 0.0f, 20), 0.001f);
        assertEquals(50.0f, EarthlingMood.applySwimDrain(50.0f, 1.0f, 0), 0.001f);
    }
}

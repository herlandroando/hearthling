package com.greenmine.hearthling.entity;

/**
 * Pure-logic Mood mechanics (0..100, up to 150 with buffed food) governing Earthling work speed and food restoration.
 */
public final class EarthlingMood {
    public static final float MIN_MOOD = 0.0f;
    public static final float MAX_MOOD = 100.0f;
    public static final float BUFFED_MAX_MOOD = 150.0f;
    public static final float AUTO_EAT_THRESHOLD = 35.0f;

    private EarthlingMood() {}

    public static float clamp(float mood) {
        if (Float.isNaN(mood)) return 50.0f;
        return Math.max(MIN_MOOD, Math.min(BUFFED_MAX_MOOD, mood));
    }

    /**
     * Returns work speed multiplier based on current mood:
     * 101..150 -> 1.25x, 70..100 -> 1.15x, 30..69 -> 1.0x, 1..29 -> 0.65x, 0 -> 0.0x (paused).
     */
    public static float getWorkSpeedMultiplier(float mood) {
        if (mood <= 0.0f) return 0.0f;
        if (mood < 30.0f) return 0.65f;
        if (mood < 70.0f) return 1.0f;
        if (mood <= MAX_MOOD) return 1.15f;
        return 1.25f;
    }

    public static boolean isExhausted(float mood) {
        return mood <= 0.0f;
    }

    public static boolean shouldAutoEat(float mood) {
        return mood < AUTO_EAT_THRESHOLD;
    }

    /**
     * Computes Mood gained from consuming one food item.
     */
    public static float computeFoodMoodGain(int nutrition, float saturationModifier) {
        return computeFoodMoodGain(nutrition, saturationModifier, 0);
    }

    /**
     * Computes Mood gained from consuming one food item, including a bonus for beneficial food buffs.
     */
    public static float computeFoodMoodGain(int nutrition, float saturationModifier, int beneficialEffectCount) {
        float baseGain = Math.max(4.0f, nutrition * 6.0f + saturationModifier * 10.0f);
        float buffBonus = Math.min(30.0f, Math.max(0, beneficialEffectCount) * 15.0f);
        return Math.min(BUFFED_MAX_MOOD, baseGain + buffBonus);
    }

    /**
     * Applies food mood gain. Buffed foods can overcharge mood up to {@link #BUFFED_MAX_MOOD} (150%),
     * while normal foods cap at {@link #MAX_MOOD} (100%) without stripping existing overcharge.
     */
    public static float applyFoodGain(float currentMood, float moodGain, boolean allowOvercharge) {
        float base = clamp(currentMood);
        float target = clamp(base + Math.max(0.0f, moodGain));
        if (allowOvercharge) {
            return target;
        }
        if (base >= MAX_MOOD) {
            return base;
        }
        return Math.min(MAX_MOOD, target);
    }

    public static float applyActionDrain(float currentMood, float drainAmount) {
        return clamp(currentMood - Math.max(0.0f, drainAmount));
    }

    /**
     * Drains mood over {@code ticks} of swimming at {@code drainPerSecond} (20 ticks = 1 second).
     */
    public static float applySwimDrain(float currentMood, float drainPerSecond, int ticks) {
        if (ticks <= 0 || drainPerSecond <= 0.0f) {
            return clamp(currentMood);
        }
        float drainAmount = (drainPerSecond / 20.0f) * ticks;
        return clamp(currentMood - drainAmount);
    }

    /**
     * Drains mood drastically while an Earthling is outside Bright Aura (Scared).
     */
    public static float applyDarknessFearDrain(float currentMood, float drainPerSecond, int ticks) {
        return applyDarknessFearDrain(currentMood, drainPerSecond, ticks, false);
    }

    /**
     * Drains mood outside Bright Aura, reduced by 90% once the settlement has awakened Inner Hearth.
     */
    public static float applyDarknessFearDrain(float currentMood, float drainPerSecond, int ticks, boolean hasInnerHearth) {
        if (ticks <= 0 || drainPerSecond <= 0.0f) {
            return clamp(currentMood);
        }
        float multiplier = hasInnerHearth ? 0.10f : 1.0f;
        float drainAmount = ((drainPerSecond * multiplier) / 20.0f) * ticks;
        return clamp(currentMood - drainAmount);
    }

    public static float applyDamagePenalty(float currentMood, float damage) {
        return clamp(currentMood - Math.max(0.0f, damage * 2.5f));
    }
}

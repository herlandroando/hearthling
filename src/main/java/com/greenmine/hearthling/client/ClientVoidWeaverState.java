package com.greenmine.hearthling.client;

import com.greenmine.hearthling.entity.boss.VoidWeaverPhaseLogic;

/**
 * Client-side cache of active Void Weaver Dark Sight, Weave Bind progress, and Crack Portal state.
 */
public final class ClientVoidWeaverState {
    private static boolean darkSightActive = false;
    private static boolean insideBrightAura = false;
    private static boolean boundActive = false;
    private static int swingsDone = 0;
    private static int swingsRequired = 10;
    private static int bindTicksRemaining = 0;
    private static int bindTotalTicks = VoidWeaverPhaseLogic.WEAVE_BIND_DURATION_TICKS;
    private static int openCrackCount = 0;
    private static long lastUpdateMs = 0L;
    private static float shakeIntensity = 0.0F;
    private static int shakeTicksRemaining = 0;
    private static int shakeTotalTicks = 1;
    private static int flashColorArgb = 0;
    private static int flashTicksRemaining = 0;
    private static int flashTotalTicks = 1;
    private static int clientDramaClock = 0;

    private ClientVoidWeaverState() {}

    public static void update(
            boolean darkSight,
            boolean brightAura,
            boolean bound,
            int swings,
            int reqSwings,
            int ticksRem,
            int totalTicks,
            int cracks
    ) {
        darkSightActive = darkSight;
        insideBrightAura = brightAura;
        boundActive = bound;
        swingsDone = Math.max(0, swings);
        swingsRequired = Math.max(1, reqSwings);
        bindTicksRemaining = Math.max(0, ticksRem);
        bindTotalTicks = Math.max(1, totalTicks);
        openCrackCount = Math.max(0, cracks);
        lastUpdateMs = System.currentTimeMillis();
    }

    public static void clear() {
        darkSightActive = false;
        insideBrightAura = false;
        boundActive = false;
        swingsDone = 0;
        swingsRequired = 10;
        bindTicksRemaining = 0;
        bindTotalTicks = VoidWeaverPhaseLogic.WEAVE_BIND_DURATION_TICKS;
        openCrackCount = 0;
        lastUpdateMs = 0L;
        shakeIntensity = 0.0F;
        shakeTicksRemaining = 0;
        shakeTotalTicks = 1;
        flashColorArgb = 0;
        flashTicksRemaining = 0;
        flashTotalTicks = 1;
    }

    public static void triggerDrama(float intensity, int shakeTicks, int flashArgb, int flashTicks) {
        if (intensity > 0.0F && shakeTicks > 0) {
            float currentRemaining = shakeTotalTicks > 0
                    ? shakeIntensity * (shakeTicksRemaining / (float) shakeTotalTicks)
                    : 0.0F;
            if (intensity >= currentRemaining) {
                shakeIntensity = Math.min(3.0F, intensity);
                shakeTotalTicks = Math.max(1, shakeTicks);
                shakeTicksRemaining = shakeTotalTicks;
            }
        }
        if (flashTicks > 0 && ((flashArgb >>> 24) & 0xFF) > 0) {
            flashColorArgb = flashArgb;
            flashTotalTicks = Math.max(1, flashTicks);
            flashTicksRemaining = flashTotalTicks;
        }
    }

    public static void tickClient() {
        clientDramaClock++;
        if (shakeTicksRemaining > 0) {
            shakeTicksRemaining--;
            if (shakeTicksRemaining == 0) {
                shakeIntensity = 0.0F;
            }
        }
        if (flashTicksRemaining > 0) {
            flashTicksRemaining--;
            if (flashTicksRemaining == 0) {
                flashColorArgb = 0;
            }
        }
    }

    /**
     * Returns [deltaYaw, deltaPitch] camera shake offset during dramatic Void Weaver pulses.
     */
    public static float[] computeCameraShake(float partialTick) {
        if (shakeTicksRemaining <= 0 || shakeIntensity <= 0.001F) {
            return new float[]{0.0F, 0.0F};
        }
        float ratio = Math.max(0.0F, (shakeTicksRemaining - partialTick) / (float) Math.max(1, shakeTotalTicks));
        float amp = shakeIntensity * ratio * ratio;
        float t = (clientDramaClock + partialTick) * 2.1F;
        return new float[]{
                (float) Math.sin(t * 2.7F) * amp * 1.15F,
                (float) Math.cos(t * 3.4F) * amp * 0.85F
        };
    }

    /**
     * Returns ARGB tint color for the fading dramatic screen flash, or 0 when inactive.
     */
    public static int getScreenFlashArgb(float partialTick) {
        if (flashTicksRemaining <= 0 || flashColorArgb == 0) {
            return 0;
        }
        float ratio = Math.max(0.0F, (flashTicksRemaining - partialTick) / (float) Math.max(1, flashTotalTicks));
        int baseAlpha = (flashColorArgb >>> 24) & 0xFF;
        int alpha = Math.min(115, Math.round(baseAlpha * ratio * ratio));
        if (alpha <= 0) {
            return 0;
        }
        return (alpha << 24) | (flashColorArgb & 0x00FFFFFF);
    }

    public static boolean isStale() {
        return lastUpdateMs == 0L || (System.currentTimeMillis() - lastUpdateMs) > 4000L;
    }

    public static boolean isDarkSightActive() {
        return darkSightActive && !isStale();
    }

    public static boolean isInsideBrightAura() {
        return insideBrightAura;
    }

    public static boolean isBoundActive() {
        return boundActive && !isStale();
    }

    public static int getSwingsDone() {
        return swingsDone;
    }

    public static int getSwingsRequired() {
        return swingsRequired;
    }

    public static int getBindTicksRemaining() {
        return bindTicksRemaining;
    }

    public static int getBindTotalTicks() {
        return bindTotalTicks;
    }

    public static int getOpenCrackCount() {
        return openCrackCount;
    }
}

package com.greenmine.hearthling.client;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Client-side cache of active/cracking Void Palaces in the current dimension,
 * providing smooth 10s cracking, collapse, camera tremor, and ambient proximity curves
 * for {@code VoidRiftSkyRenderer}.
 */
public final class ClientVoidPalaceState {
    public record PalaceVisualEntry(
            UUID id,
            BlockPos riftBase,
            BlockPos palaceCenter,
            BlockPos skyRiftAnchor,
            Direction forward,
            long spawnGameTime,
            int ritualTicks,
            int ritualTotalTicks,
            boolean ritualComplete,
            boolean dissolving,
            long dissolveReadyTick,
            long clientReceivedGameTime
    ) {}

    private static final List<PalaceVisualEntry> ACTIVE_PALACES = new ArrayList<>();

    private ClientVoidPalaceState() {}

    public static void update(List<PalaceVisualEntry> entries, long clientGameTime) {
        ACTIVE_PALACES.clear();
        for (PalaceVisualEntry e : entries) {
            ACTIVE_PALACES.add(new PalaceVisualEntry(
                    e.id(),
                    e.riftBase(),
                    e.palaceCenter(),
                    e.skyRiftAnchor(),
                    e.forward(),
                    e.spawnGameTime(),
                    e.ritualTicks(),
                    Math.max(1, e.ritualTotalTicks()),
                    e.ritualComplete(),
                    e.dissolving(),
                    e.dissolveReadyTick(),
                    clientGameTime
            ));
        }
    }

    public static void clear() {
        ACTIVE_PALACES.clear();
    }

    public static List<PalaceVisualEntry> getActivePalaces() {
        return ACTIVE_PALACES;
    }

    /**
     * Smooth 0..1 expansion factor over the 10-second (200-tick) sky-cracking ritual.
     */
    public static float computeOpenProgress(PalaceVisualEntry entry, long levelGameTime, float partialTick) {
        if (entry.ritualComplete()) {
            return 1.0F;
        }
        float elapsedSinceSync = Math.max(0.0F, (levelGameTime - entry.clientReceivedGameTime()) + partialTick);
        float effectiveTicks = Math.min(entry.ritualTotalTicks(), entry.ritualTicks() + elapsedSinceSync);
        return Mth.clamp(effectiveTicks / (float) entry.ritualTotalTicks(), 0.0F, 1.0F);
    }

    /**
     * Smooth 1..0 fade/collapse factor once post-victory dissolution starts.
     */
    public static float computeCollapseMultiplier(PalaceVisualEntry entry, long levelGameTime, float partialTick) {
        if (!entry.dissolving()) {
            return 1.0F;
        }
        if (levelGameTime < entry.dissolveReadyTick()) {
            return 1.0F;
        }
        float elapsed = (levelGameTime - entry.dissolveReadyTick()) + partialTick;
        // Fade gently over ~12 seconds (240 ticks) as the citadel dissolves
        return Mth.clamp(1.0F - (elapsed / 240.0F), 0.12F, 1.0F);
    }

    /**
     * Returns subtle camera pitch/yaw tremor [deltaYaw, deltaPitch] during the 6s-10s cracking climax.
     */
    public static float[] computeCameraShake(Vec3 playerPos, long levelGameTime, float partialTick) {
        float maxAmp = 0.0F;
        for (PalaceVisualEntry entry : ACTIVE_PALACES) {
            if (entry.ritualComplete()) continue;
            float open = computeOpenProgress(entry, levelGameTime, partialTick);
            if (open < 0.45F || open >= 0.995F) continue;
            double distSq = playerPos.distanceToSqr(
                    entry.riftBase().getX() + 0.5,
                    entry.riftBase().getY() + 8.0,
                    entry.riftBase().getZ() + 0.5
            );
            if (distSq > 72.0 * 72.0) continue;
            float distFade = (float) Math.max(0.0, 1.0 - Math.sqrt(distSq) / 72.0);
            float ramp = Mth.clamp((open - 0.45F) / 0.50F, 0.0F, 1.0F);
            maxAmp = Math.max(maxAmp, distFade * ramp * 0.42F);
        }
        if (maxAmp <= 0.001F) {
            return new float[]{0.0F, 0.0F};
        }
        float t = (levelGameTime + partialTick) * 1.45F;
        float dYaw = Mth.sin(t * 2.3F) * maxAmp;
        float dPitch = Mth.cos(t * 3.1F) * maxAmp * 0.75F;
        return new float[]{dYaw, dPitch};
    }

    @Nullable
    public static PalaceVisualEntry findNearestPalace(Vec3 pos, double maxRange) {
        PalaceVisualEntry best = null;
        double bestDistSq = maxRange * maxRange;
        for (PalaceVisualEntry entry : ACTIVE_PALACES) {
            double d = pos.distanceToSqr(
                    entry.palaceCenter().getX() + 0.5,
                    entry.palaceCenter().getY() + 8.0,
                    entry.palaceCenter().getZ() + 0.5
            );
            if (d <= bestDistSq) {
                bestDistSq = d;
                best = entry;
            }
        }
        return best;
    }
}

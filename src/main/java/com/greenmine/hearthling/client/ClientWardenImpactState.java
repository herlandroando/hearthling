package com.greenmine.hearthling.client;

import com.greenmine.hearthling.entity.enemy.EclipseWardenEntity;
import com.greenmine.hearthling.entity.enemy.EclipseWardenLogic;
import com.greenmine.hearthling.entity.enemy.EclipseWardenLogic.ActionState;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Client-only cache for Eclipse Warden halberd slash ribbon trails and distance-attenuated camera shake.
 * Zero new network packets required; cleared on logout in ClientInit.onLoggingOut.
 */
public final class ClientWardenImpactState {
    private static final int MAX_TRAIL_SAMPLES = 14;
    private static final float MAX_TRAIL_AGE_TICKS = 7.5F;
    private static final float MIN_SAMPLE_DT = 0.06F;
    private static final float SHAKE_RADIUS = 14.0F;

    public static final class TrailSample {
        public final float bx, by, bz;
        public final float tx, ty, tz;
        public final float age;
        public final boolean overdrive;

        TrailSample(float bx, float by, float bz, float tx, float ty, float tz, float age, boolean overdrive) {
            this.bx = bx;
            this.by = by;
            this.bz = bz;
            this.tx = tx;
            this.ty = ty;
            this.tz = tz;
            this.age = age;
            this.overdrive = overdrive;
        }
    }

    public static final class WardenVisualTrack {
        public ActionState lastAction = ActionState.IDLE;
        public float lastSeenAge = 0.0F;
        public int lastTickSeen = 0;
        public float lastSampleAge = -999.0F;
        public final Deque<TrailSample> samples = new ArrayDeque<>(MAX_TRAIL_SAMPLES);
    }

    private record CameraShake(Vec3 origin, float strength, int totalTicks, int ticksLeft) {}

    private static final Map<Integer, WardenVisualTrack> TRACKS = new HashMap<>();
    private static final List<CameraShake> SHAKES = new ArrayList<>();
    private static int clientTicks = 0;

    private ClientWardenImpactState() {}

    public static WardenVisualTrack observeEntity(EclipseWardenEntity entity, float ageInTicks) {
        int id = entity.getId();
        WardenVisualTrack track = TRACKS.computeIfAbsent(id, k -> new WardenVisualTrack());
        ActionState current = entity.getActionState();

        if (track.lastAction != current) {
            onStateTransition(entity, track, track.lastAction, current, ageInTicks);
            track.lastAction = current;
        }

        track.lastSeenAge = ageInTicks;
        track.lastTickSeen = clientTicks;
        return track;
    }

    private static void onStateTransition(EclipseWardenEntity entity, WardenVisualTrack track,
                                          ActionState prev, ActionState next, float ageInTicks) {
        if (next == ActionState.RIFT_SLAM_RECOVERY) {
            // Heavy ground impact punch!
            triggerShake(entity.position(), entity.isOverdriveActive() ? 2.4F : 1.85F, 12);
        } else if (next == ActionState.CLEAVE_STRIKE) {
            triggerShake(entity.position(), entity.isOverdriveActive() ? 1.45F : 1.05F, 8);
        } else if (next == ActionState.MELEE_THRUST_STRIKE) {
            triggerShake(entity.position(), 0.55F, 5);
        } else if (next == ActionState.IDLE || next == ActionState.STAGGERED) {
            // Clear stale trail if abruptly interrupted
            if (prev == ActionState.STAGGERED || next == ActionState.STAGGERED) {
                track.samples.clear();
            }
        } else if (EclipseWardenLogic.getNextPhase(prev) != next) {
            // Clear samples when jumping to an unrelated attack so ribbons never stretch between distinct swings
            track.samples.clear();
        }
    }

    public static void recordBladeSample(WardenVisualTrack track,
                                         Vector3f worldBase, Vector3f worldTip,
                                         float ageInTicks, boolean overdrive, boolean emit) {
        // Prune expired samples first
        while (!track.samples.isEmpty() && ageInTicks - track.samples.peekFirst().age > MAX_TRAIL_AGE_TICKS) {
            track.samples.pollFirst();
        }
        if (!emit) return;

        if (ageInTicks - track.lastSampleAge < MIN_SAMPLE_DT && !track.samples.isEmpty()) {
            // Replace tail with fresher sub-frame point for silky curves without flooding ring buffer
            track.samples.pollLast();
        }
        if (track.samples.size() >= MAX_TRAIL_SAMPLES) {
            track.samples.pollFirst();
        }
        track.samples.addLast(new TrailSample(
                worldBase.x, worldBase.y, worldBase.z,
                worldTip.x, worldTip.y, worldTip.z,
                ageInTicks, overdrive
        ));
        track.lastSampleAge = ageInTicks;
    }

    public static void triggerShake(Vec3 origin, float strength, int durationTicks) {
        if (durationTicks <= 0 || strength <= 0.0F) return;
        SHAKES.add(new CameraShake(origin, strength, durationTicks, durationTicks));
    }

    public static void tickClient() {
        clientTicks++;

        // Decay camera shakes
        Iterator<CameraShake> sit = SHAKES.iterator();
        while (sit.hasNext()) {
            CameraShake s = sit.next();
            if (s.ticksLeft <= 1) {
                sit.remove();
            }
        }
        for (int i = 0; i < SHAKES.size(); i++) {
            CameraShake s = SHAKES.get(i);
            SHAKES.set(i, new CameraShake(s.origin, s.strength, s.totalTicks, s.ticksLeft - 1));
        }

        // Expire unseen entity tracks every 40 ticks
        if (clientTicks % 40 == 0) {
            TRACKS.entrySet().removeIf(e -> clientTicks - e.getValue().lastTickSeen > 80);
        }
    }

    /**
     * Computes additive [yawOffsetDeg, pitchOffsetDeg] camera shake for the local player.
     */
    public static float[] computeCameraShake(Vec3 playerPos, float partialTick) {
        if (SHAKES.isEmpty() || playerPos == null) {
            return new float[]{0.0F, 0.0F};
        }
        float yaw = 0.0F;
        float pitch = 0.0F;
        float t = clientTicks + partialTick;

        for (CameraShake s : SHAKES) {
            double dist = playerPos.distanceTo(s.origin);
            if (dist >= SHAKE_RADIUS) continue;
            float distFade = 1.0F - (float) (dist / SHAKE_RADIUS);
            float timeFade = Math.max(0.0F, (s.ticksLeft - partialTick) / Math.max(1.0F, s.totalTicks));
            float amp = s.strength * distFade * distFade * timeFade * timeFade;
            yaw += Mth.sin(t * 2.8F) * amp * 0.65F;
            pitch += Mth.cos(t * 3.4F + 0.7F) * amp;
        }
        return new float[]{yaw, pitch};
    }

    public static float getMaxTrailAgeTicks() {
        return MAX_TRAIL_AGE_TICKS;
    }

    public static void clear() {
        TRACKS.clear();
        SHAKES.clear();
        clientTicks = 0;
    }
}

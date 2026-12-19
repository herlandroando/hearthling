package com.greenmine.hearthling.client;

import com.greenmine.hearthling.network.C2SPingEarthlingPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Client-side state for temporary Earthling location pings ("Earthling is here!" beacons & HUD markers).
 */
public final class EarthlingPingManager {
    public record PingEntry(
            int entityId,
            String name,
            double fallbackX,
            double fallbackY,
            double fallbackZ,
            long startMs,
            long durationMs
    ) {
        public float computeAlpha(long nowMs) {
            long remaining = (startMs + durationMs) - nowMs;
            if (remaining <= 0L) return 0.0f;
            if (remaining < 1500L) {
                return Math.max(0.0f, remaining / 1500.0f);
            }
            return 1.0f;
        }
    }

    private static final Map<Integer, PingEntry> ACTIVE_PINGS = new LinkedHashMap<>();
    private static final Matrix4f LAST_MODEL_VIEW = new Matrix4f();
    private static final Matrix4f LAST_PROJECTION = new Matrix4f();
    private static Vec3 lastCamPos = Vec3.ZERO;
    private static boolean hasCameraMatrices = false;

    private EarthlingPingManager() {}

    public static void onPingReceived(int entityId, String name, double x, double y, double z, int durationTicks) {
        long now = System.currentTimeMillis();
        long durationMs = Math.max(1000L, durationTicks * 50L);
        ACTIVE_PINGS.put(entityId, new PingEntry(entityId, name, x, y, z, now, durationMs));

        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            mc.player.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 0.9f, 1.35f);
            mc.player.playSound(SoundEvents.NOTE_BLOCK_BELL.value(), 0.7f, 1.2f);
            mc.player.displayClientMessage(
                    Component.translatable("msg.hearthling.ping_found",
                                    name, Math.round(x), Math.round(y), Math.round(z))
                            .withStyle(ChatFormatting.AQUA),
                    true
            );
        }
    }

    public static void sendPingAll() {
        net.neoforged.neoforge.network.PacketDistributor.sendToServer(new C2SPingEarthlingPacket(-1));
    }

    public static List<PingEntry> getActivePings() {
        pruneExpired();
        return new ArrayList<>(ACTIVE_PINGS.values());
    }

    public static boolean hasActivePings() {
        pruneExpired();
        return !ACTIVE_PINGS.isEmpty();
    }

    public static Vec3 resolveWorldPos(ClientLevel level, PingEntry entry, float partialTick) {
        if (level != null) {
            Entity entity = level.getEntity(entry.entityId());
            if (entity != null && entity.isAlive()) {
                return entity.getPosition(partialTick);
            }
        }
        return new Vec3(entry.fallbackX(), entry.fallbackY(), entry.fallbackZ());
    }

    public static void updateCameraMatrices(Matrix4f modelView, Matrix4f projection, Vec3 camPos) {
        if (modelView != null && projection != null && camPos != null) {
            LAST_MODEL_VIEW.set(modelView);
            LAST_PROJECTION.set(projection);
            lastCamPos = camPos;
            hasCameraMatrices = true;
        }
    }

    public static boolean hasCameraMatrices() {
        return hasCameraMatrices;
    }

    public static Matrix4f getLastModelView() {
        return LAST_MODEL_VIEW;
    }

    public static Matrix4f getLastProjection() {
        return LAST_PROJECTION;
    }

    public static Vec3 getLastCamPos() {
        return lastCamPos;
    }

    public static void clear() {
        ACTIVE_PINGS.clear();
        hasCameraMatrices = false;
    }

    private static void pruneExpired() {
        if (ACTIVE_PINGS.isEmpty()) return;
        long now = System.currentTimeMillis();
        Iterator<Map.Entry<Integer, PingEntry>> it = ACTIVE_PINGS.entrySet().iterator();
        while (it.hasNext()) {
            PingEntry e = it.next().getValue();
            if (now >= e.startMs() + e.durationMs()) {
                it.remove();
            }
        }
    }
}

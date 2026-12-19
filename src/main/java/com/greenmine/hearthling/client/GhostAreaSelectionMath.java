package com.greenmine.hearthling.client;

import com.greenmine.hearthling.settlement.BrightAuraService;
import com.greenmine.hearthling.settlement.BrightTorchRecord;
import com.greenmine.hearthling.settlement.PlayerSettlement;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.function.Predicate;

/**
 * Pure geometry and Bright-Aura boundary helpers for Ghost Freecam 3D area selection.
 * Decoupled from live ClientLevel instances so movement and air-target math can be unit-tested directly.
 */
public final class GhostAreaSelectionMath {
    public static final double GHOST_NORMAL_SPEED = 0.45D;
    public static final double GHOST_SPRINT_SPEED = 0.95D;
    public static final int GHOST_VIEW_MARGIN = 6;
    public static final double DEFAULT_AIR_REACH = 8.0D;
    public static final double MAX_AIR_PLANE_REACH = 24.0D;
    public static final double RAYCAST_REACH = 32.0D;

    private GhostAreaSelectionMath() {}

    /**
     * Computes the starting ghost eye position slightly above and behind the station.
     */
    public static Vec3 computeInitialGhostPos(BlockPos stationPos, float playerYawDeg, int minWorldY, int maxWorldY) {
        BlockPos anchor = stationPos != null ? stationPos : BlockPos.ZERO;
        double rad = Math.toRadians(playerYawDeg);
        double forwardX = -Math.sin(rad);
        double forwardZ = Math.cos(rad);
        double gx = anchor.getX() + 0.5D - forwardX * 6.0D;
        double gz = anchor.getZ() + 0.5D - forwardZ * 6.0D;
        double gy = Mth.clamp(anchor.getY() + 6.5D, minWorldY + 1.0D, maxWorldY - 1.0D);
        return new Vec3(gx, gy, gz);
    }

    /**
     * Advances the ghost position by one tick using Minecraft's horizontal yaw movement convention
     * and slides smoothly along the {@code canOccupy} boundary predicate.
     */
    public static Vec3 stepGhostPosition(
            Vec3 currentPos,
            float yawDeg,
            float forwardInput,
            float leftInput,
            boolean upInput,
            boolean downInput,
            boolean sprint,
            int minWorldY,
            int maxWorldY,
            Predicate<BlockPos> canOccupy
    ) {
        if (currentPos == null) return Vec3.ZERO;

        double hMag = Math.hypot(forwardInput, leftInput);
        double normFwd = hMag > 1.0D ? forwardInput / hMag : forwardInput;
        double normLeft = hMag > 1.0D ? leftInput / hMag : leftInput;

        double rad = Math.toRadians(yawDeg);
        double sin = Math.sin(rad);
        double cos = Math.cos(rad);
        double speed = sprint ? GHOST_SPRINT_SPEED : GHOST_NORMAL_SPEED;

        double dx = (normLeft * cos - normFwd * sin) * speed;
        double dz = (normFwd * cos + normLeft * sin) * speed;
        double dy = ((upInput ? 1.0D : 0.0D) - (downInput ? 1.0D : 0.0D)) * speed;

        double targetX = currentPos.x + dx;
        double targetY = Mth.clamp(currentPos.y + dy, minWorldY + 1.0D, maxWorldY - 1.0D);
        double targetZ = currentPos.z + dz;

        if (canOccupy == null) {
            return new Vec3(targetX, targetY, targetZ);
        }

        if (canOccupy.test(BlockPos.containing(targetX, targetY, targetZ))) {
            return new Vec3(targetX, targetY, targetZ);
        }

        // Slide per-axis so the ghost glides cleanly along curved Bright Aura borders
        double curX = currentPos.x;
        double curY = currentPos.y;
        double curZ = currentPos.z;
        boolean currentlyInside = canOccupy.test(BlockPos.containing(curX, curY, curZ));

        if (!currentlyInside) {
            // Never trap the ghost if an aura source was lost while hovering; allow free movement to re-enter
            return new Vec3(targetX, targetY, targetZ);
        }

        if (canOccupy.test(BlockPos.containing(targetX, curY, curZ))) {
            curX = targetX;
        }
        if (canOccupy.test(BlockPos.containing(curX, curY, targetZ))) {
            curZ = targetZ;
        }
        if (canOccupy.test(BlockPos.containing(curX, targetY, curZ))) {
            curY = targetY;
        }
        return new Vec3(curX, curY, curZ);
    }

    /**
     * Converts the ghost camera eye Y coordinate to the corresponding foot-level air plane Y.
     */
    public static int computeAirTargetPlaneY(double ghostEyeY) {
        return Mth.floor(ghostEyeY - 1.62D);
    }

    /**
     * Resolves an in-air target block at {@code airTargetY} by intersecting downward rays with the
     * {@code airTargetY + 0.5} horizontal plane, or projecting horizontally when looking level/upward.
     */
    public static BlockPos resolveAirTarget(
            Vec3 eyePos,
            Vec3 lookDir,
            int airTargetY,
            double defaultReach,
            double maxPlaneReach
    ) {
        if (eyePos == null || lookDir == null) {
            return new BlockPos(0, airTargetY, 0);
        }

        double planeY = airTargetY + 0.5D;
        if (lookDir.y < -0.05D && eyePos.y > planeY) {
            double t = (planeY - eyePos.y) / lookDir.y;
            if (t >= 1.5D) {
                double clampedT = Math.min(t, maxPlaneReach);
                Vec3 hit = eyePos.add(lookDir.scale(clampedT));
                return new BlockPos(Mth.floor(hit.x), airTargetY, Mth.floor(hit.z));
            }
        }

        double hLen = Math.hypot(lookDir.x, lookDir.z);
        if (hLen < 1.0E-4D) {
            return new BlockPos(Mth.floor(eyePos.x), airTargetY, Mth.floor(eyePos.z));
        }
        double reach = Math.max(1.0D, defaultReach);
        double tx = eyePos.x + (lookDir.x / hLen) * reach;
        double tz = eyePos.z + (lookDir.z / hLen) * reach;
        return new BlockPos(Mth.floor(tx), airTargetY, Mth.floor(tz));
    }

    /**
     * Returns true if the settlement has at least one active Bright Aura anchor in the given dimension.
     */
    public static boolean hasAnyBrightAura(PlayerSettlement settlement, String dimension) {
        if (settlement == null || dimension == null) return false;
        if (settlement.hasPlacedTotem() && dimension.equals(settlement.getTotemDimension())) {
            return true;
        }
        for (BrightTorchRecord torch : settlement.getBrightTorches()) {
            if (!torch.isDestroyed() && dimension.equals(torch.getDimension())) {
                return true;
            }
        }
        return false;
    }

    /**
     * Checks whether {@code pos} is within {@code margin} blocks of any active settlement Bright Aura cylinder.
     * Used to give the ghost camera a small viewing cushion while keeping actual targets strictly inside Bright Aura.
     */
    public static boolean isNearBrightAura(PlayerSettlement settlement, String dimension, BlockPos pos, int margin) {
        if (settlement == null || dimension == null || pos == null) return false;
        int m = Math.max(0, margin);
        if (m == 0) {
            return BrightAuraService.isInsideBrightAura(settlement, dimension, pos);
        }

        int x = pos.getX();
        int y = pos.getY();
        int z = pos.getZ();

        if (settlement.hasPlacedTotem() && dimension.equals(settlement.getTotemDimension())) {
            BlockPos tp = settlement.getTotemPos();
            if (Math.abs(y - tp.getY()) <= BrightAuraService.TOTEM_AURA_Y_RADIUS + m) {
                long dx = (long) x - tp.getX();
                long dz = (long) z - tp.getZ();
                long r = BrightAuraService.TOTEM_AURA_RADIUS + m;
                if (dx * dx + dz * dz <= r * r) {
                    return true;
                }
            }
        }

        for (BrightTorchRecord torch : settlement.getBrightTorches()) {
            if (torch.isDestroyed() || !dimension.equals(torch.getDimension())) continue;
            BlockPos bp = torch.getPos();
            if (Math.abs(y - bp.getY()) > torch.getEffectiveYRadius() + m) continue;
            long dx = (long) x - bp.getX();
            long dz = (long) z - bp.getZ();
            long r = torch.getEffectiveRadius() + m;
            if (dx * dx + dz * dz <= r * r) {
                return true;
            }
        }
        return false;
    }
}

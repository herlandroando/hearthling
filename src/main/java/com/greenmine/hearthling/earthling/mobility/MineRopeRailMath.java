package com.greenmine.hearthling.earthling.mobility;

import com.greenmine.hearthling.settlement.MineShaftGateRecord;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/**
 * Pure-logic rail geometry and travel decision math for diagonal Mine Shaft Rope fast travel.
 * Shared by both player riding ({@code MineRopeRideEntity}) and Earthling rope zipping.
 */
public final class MineRopeRailMath {
    public static final double BASE_SPEED_S_PER_TICK = 0.90;
    public static final double TURBO_MULTIPLIER = 1.35;
    public static final double EARTHLING_SPEED_S_PER_TICK = 0.85;
    public static final int MIN_EARTHLING_ROPE_DELTA_Y = 5;

    private MineRopeRailMath() {}

    /**
     * Computes the world-space rope block coordinate for diagonal shaft step {@code step} ({@code >= 0}).
     * Step 0 anchors inside the Mine Shaft Gate header beam ({@code gatePos.above(2)});
     * step {@code s >= 1} runs diagonally along the tunnel ceiling at {@code stepCenter.above(3)}.
     */
    public static BlockPos getRopePosForStep(BlockPos gatePos, Direction descentDir, int step) {
        if (gatePos == null) return BlockPos.ZERO;
        Direction dir = (descentDir != null && descentDir.getAxis().isHorizontal()) ? descentDir : Direction.NORTH;
        if (step <= 0) {
            return gatePos.above(2);
        }
        return gatePos.relative(dir, step).above(3 - step);
    }

    /**
     * Computes smooth world-space feet coordinates along the diagonal rope rail for continuous step {@code s}.
     * Clears both the step floor corners beneath and the 4-block-headroom rock ceiling above.
     */
    public static Vec3 computeRideFeetPosition(BlockPos gatePos, Direction descentDir, double s) {
        if (gatePos == null) return Vec3.ZERO;
        Direction dir = (descentDir != null && descentDir.getAxis().isHorizontal()) ? descentDir : Direction.NORTH;
        double clampedS = Math.max(0.0, s);
        double x = gatePos.getX() + 0.5 + dir.getStepX() * clampedS;
        double z = gatePos.getZ() + 0.5 + dir.getStepZ() * clampedS;
        double y;
        if (clampedS < 1.0) {
            y = gatePos.getY() + 0.35 + 0.40 * clampedS;
        } else {
            y = gatePos.getY() + 1.75 - clampedS;
        }
        return new Vec3(x, y, z);
    }

    /**
     * Projects a world-space position onto continuous step {@code s} along the gate's descent axis.
     */
    public static double projectStepS(BlockPos gatePos, Direction descentDir, Vec3 pos) {
        if (gatePos == null || pos == null) return 0.0;
        Direction dir = (descentDir != null && descentDir.getAxis().isHorizontal()) ? descentDir : Direction.NORTH;
        double dx = pos.x - (gatePos.getX() + 0.5);
        double dz = pos.z - (gatePos.getZ() + 0.5);
        return dx * dir.getStepX() + dz * dir.getStepZ();
    }

    /**
     * Chooses initial travel direction along the diagonal rope ({@code +1} = down toward targetY,
     * {@code -1} = up toward Gate mouth) based on position, camera pitch, and horizontal look vector.
     */
    public static int chooseInitialTravelDir(
            double currentS,
            double maxCarvedS,
            float playerPitchDeg,
            Vec3 lookHoriz,
            Direction descentDir,
            boolean fromGateBlock
    ) {
        if (fromGateBlock || currentS <= 3.0) {
            return 1;
        }
        if (maxCarvedS > 4.0 && currentS >= maxCarvedS - 3.0) {
            return -1;
        }
        if (playerPitchDeg > 15.0F) {
            return 1;
        }
        if (playerPitchDeg < -15.0F) {
            return -1;
        }
        Direction dir = (descentDir != null && descentDir.getAxis().isHorizontal()) ? descentDir : Direction.NORTH;
        if (lookHoriz != null) {
            double dot = lookHoriz.x * dir.getStepX() + lookHoriz.z * dir.getStepZ();
            if (dot < -0.1) {
                return -1;
            }
        }
        return 1;
    }

    /**
     * Returns true when an Earthling assigned to a Rope-mode Mine Shaft Gate should use the diagonal rope
     * for fast vertical travel instead of walking/climbing manually.
     */
    public static boolean shouldEarthlingUseRope(BlockPos selfPos, BlockPos targetPos, MineShaftGateRecord gate) {
        if (selfPos == null || targetPos == null || gate == null || !gate.isRopeShaft()) {
            return false;
        }
        if (Math.abs(targetPos.getY() - selfPos.getY()) < MIN_EARTHLING_ROPE_DELTA_Y) {
            return false;
        }
        return gate.isWithinShaftCorridorXZ(selfPos, 6);
    }

    /**
     * Checks whether {@code pos} lies near the center rope line (within lateral distance {@code maxLateral})
     * and step range {@code [0..maxStep]}.
     */
    public static boolean isNearRopeAxis(BlockPos pos, MineShaftGateRecord gate, int maxLateral) {
        if (pos == null || gate == null) return false;
        int fwd = gate.getForwardOffset(pos);
        int lat = Math.abs(gate.getLateralOffset(pos));
        return fwd >= 0 && fwd <= gate.getTotalDrop() + 1 && lat <= Math.max(0, maxLateral);
    }

    /**
     * Computes the diagonal shaft step index {@code [0 .. maxCarvedStep]} whose standing floor
     * ({@code stepCenter.above(1)}) is closest to {@code desiredY}.
     */
    public static int computeTargetStepForY(MineShaftGateRecord gate, int desiredY, int maxCarvedStep) {
        if (gate == null || maxCarvedStep <= 0) {
            return 0;
        }
        int gateY = gate.getGatePos().getY();
        if (desiredY >= gateY) {
            return 0;
        }
        int rawStep = (gateY - desiredY) + 1;
        return Math.max(1, Math.min(maxCarvedStep, rawStep));
    }

    /**
     * Returns the standing block position on the center shaft axis closest to {@code currentY}.
     */
    public static BlockPos getShaftAxisWaypointAtY(MineShaftGateRecord gate, int currentY, int maxCarvedStep) {
        if (gate == null) return BlockPos.ZERO;
        BlockPos gatePos = gate.getGatePos();
        Direction dir = gate.getDescentDirection();
        int step = computeTargetStepForY(gate, currentY, maxCarvedStep);
        if (step <= 0) {
            return gatePos.relative(dir, 1);
        }
        return gatePos.relative(dir, step).below(step).above(1);
    }
}

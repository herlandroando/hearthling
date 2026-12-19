package com.greenmine.hearthling.settlement;

import net.minecraft.core.BlockPos;

/**
 * Pure-logic placement validation and 2-step confirmation checks for opening a Void Crack:
 * - Rejects caves / enclosed roofs (!canSeeSky) and insufficient sky headroom.
 * - Hard-blocks activation within 128 blocks of a Hearthling Totem or 64 blocks of a Bright Torch / Work Area.
 */
public final class VoidCrackValidator {
    public static final int MIN_TOTEM_DISTANCE = 128;
    public static final int MIN_OUTPOST_DISTANCE = 64;
    public static final int MIN_PALACE_SPACING = 64;
    public static final int MIN_SKY_HEADROOM = 80;
    public static final long CONFIRMATION_WINDOW_TICKS = 200L;

    public enum ResultKind {
        OK,
        NOT_OPEN_SKY,
        INSUFFICIENT_HEADROOM,
        TOO_CLOSE_TO_TOTEM,
        TOO_CLOSE_TO_OUTPOST,
        TOO_CLOSE_TO_ACTIVE_PALACE
    }

    public record ValidationResult(ResultKind kind, int actualDistance, int requiredDistance) {
        public boolean isAllowed() {
            return kind == ResultKind.OK;
        }
    }

    private VoidCrackValidator() {}

    public static ValidationResult validatePlacement(
            boolean canSeeSky,
            int targetY,
            int maxBuildHeight,
            PlayerSettlement settlement,
            String dimension,
            BlockPos targetPos
    ) {
        if (!canSeeSky) {
            return new ValidationResult(ResultKind.NOT_OPEN_SKY, 0, 0);
        }
        if (targetY + MIN_SKY_HEADROOM > maxBuildHeight) {
            return new ValidationResult(ResultKind.INSUFFICIENT_HEADROOM, maxBuildHeight - targetY, MIN_SKY_HEADROOM);
        }
        if (settlement == null || dimension == null || targetPos == null) {
            return new ValidationResult(ResultKind.OK, 0, 0);
        }

        if (settlement.hasPlacedTotem() && dimension.equals(settlement.getTotemDimension())) {
            int dist = horizontalDistance(targetPos, settlement.getTotemPos());
            if (dist < MIN_TOTEM_DISTANCE) {
                return new ValidationResult(ResultKind.TOO_CLOSE_TO_TOTEM, dist, MIN_TOTEM_DISTANCE);
            }
        }

        for (BrightTorchRecord torch : settlement.getBrightTorches()) {
            if (torch == null || !dimension.equals(torch.getDimension()) || torch.getPos() == null) {
                continue;
            }
            int dist = horizontalDistance(targetPos, torch.getPos());
            if (dist < MIN_OUTPOST_DISTANCE) {
                return new ValidationResult(ResultKind.TOO_CLOSE_TO_OUTPOST, dist, MIN_OUTPOST_DISTANCE);
            }
        }

        for (WorkArea area : settlement.getWorkAreas()) {
            if (area == null || !dimension.equals(area.getDimension())) {
                continue;
            }
            int cx = (area.getMinPos().getX() + area.getMaxPos().getX()) / 2;
            int cz = (area.getMinPos().getZ() + area.getMaxPos().getZ()) / 2;
            int dist = horizontalDistance(targetPos.getX(), targetPos.getZ(), cx, cz);
            if (dist < MIN_OUTPOST_DISTANCE) {
                return new ValidationResult(ResultKind.TOO_CLOSE_TO_OUTPOST, dist, MIN_OUTPOST_DISTANCE);
            }
        }

        return new ValidationResult(ResultKind.OK, 0, 0);
    }

    public static boolean isConfirmationValid(
            long pendingTick,
            long currentTick,
            BlockPos pendingPos,
            BlockPos currentPos
    ) {
        if (pendingPos == null || currentPos == null) {
            return false;
        }
        if (currentTick < pendingTick || (currentTick - pendingTick) > CONFIRMATION_WINDOW_TICKS) {
            return false;
        }
        return pendingPos.distSqr(currentPos) <= 9.0D;
    }

    private static int horizontalDistance(BlockPos a, BlockPos b) {
        return horizontalDistance(a.getX(), a.getZ(), b.getX(), b.getZ());
    }

    private static int horizontalDistance(int x1, int z1, int x2, int z2) {
        double dx = x1 - x2;
        double dz = z1 - z2;
        return (int) Math.floor(Math.sqrt(dx * dx + dz * dz));
    }
}

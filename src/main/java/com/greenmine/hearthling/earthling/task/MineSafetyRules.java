package com.greenmine.hearthling.earthling.task;

import com.greenmine.hearthling.settlement.BrightAuraService;
import com.greenmine.hearthling.settlement.BrightTorchRecord;
import com.greenmine.hearthling.settlement.MineShaftGateRecord;
import com.greenmine.hearthling.settlement.PlayerSettlement;
import com.greenmine.hearthling.settlement.WorkArea;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.Tags;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Spatial and anchor safety rules for Mine Shaft Gate mining:
 * 1) Confines mining strictly below the Mine Shaft Gate (plus the stair mouth)
 *    within its horizontal radius.
 * 2) Always protects structural anchors (Mine Shaft Gates, Bright Torches, linked chests,
 *    the Hearthling Totem, and WorkStation blocks plus their immediate support block),
 *    unbreakable blocks (bedrock), and block-entity containers/machines.
 * 3) Enforces a 4-block safety buffer around all settlement Work Areas and the Totem
 *    by default, pausing and prompting for approval on the Mine Shaft Gate unless
 *    {@code allowProtectedZones} is enabled for that gate.
 */
public final class MineSafetyRules {
    public static final int ZONE_SAFETY_BUFFER = 4;

    public record ProtectedBox(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        public static ProtectedBox fromWorkArea(WorkArea area, int buffer) {
            BlockPos min = area.getMinPos();
            BlockPos max = area.getMaxPos();
            return new ProtectedBox(
                    min.getX() - buffer, min.getY() - buffer, min.getZ() - buffer,
                    max.getX() + buffer, max.getY() + buffer, max.getZ() + buffer
            );
        }

        public static ProtectedBox aroundPoint(BlockPos pos, int buffer) {
            return new ProtectedBox(
                    pos.getX() - buffer, pos.getY() - buffer, pos.getZ() - buffer,
                    pos.getX() + buffer, pos.getY() + buffer, pos.getZ() + buffer
            );
        }

        public boolean contains(BlockPos pos) {
            return pos.getX() >= minX && pos.getX() <= maxX
                    && pos.getY() >= minY && pos.getY() <= maxY
                    && pos.getZ() >= minZ && pos.getZ() <= maxZ;
        }
    }

    public static final class Context {
        private final BlockPos gatePos;
        private final int targetY;
        private final int horizontalRadius;
        private final Direction descentDirection;
        private final int stairWidth;
        private final boolean ropeShaft;
        private final int totalDrop;
        private final List<ProtectedBox> bufferedBoxes;
        private final List<BlockPos> torchAnchors;
        private final List<BlockPos> gateAnchors;
        private final List<BlockPos> chestAnchors;
        private final List<BlockPos> totemAnchors;
        private final List<BlockPos> stationAnchors;
        private final boolean allowProtectedZones;

        public Context(
                BlockPos gatePos,
                int targetY,
                int horizontalRadius,
                List<ProtectedBox> bufferedBoxes,
                List<BlockPos> torchAnchors,
                List<BlockPos> gateAnchors,
                List<BlockPos> chestAnchors
        ) {
            this(gatePos, targetY, horizontalRadius, Direction.NORTH, 1,
                    bufferedBoxes, torchAnchors, gateAnchors, chestAnchors,
                    List.of(), List.of(), false);
        }

        public Context(
                BlockPos gatePos,
                int targetY,
                int horizontalRadius,
                Direction descentDirection,
                int stairWidth,
                List<ProtectedBox> bufferedBoxes,
                List<BlockPos> torchAnchors,
                List<BlockPos> gateAnchors,
                List<BlockPos> chestAnchors
        ) {
            this(gatePos, targetY, horizontalRadius, descentDirection, stairWidth,
                    bufferedBoxes, torchAnchors, gateAnchors, chestAnchors,
                    List.of(), List.of(), false);
        }

        public Context(
                BlockPos gatePos,
                int targetY,
                int horizontalRadius,
                Direction descentDirection,
                int stairWidth,
                List<ProtectedBox> bufferedBoxes,
                List<BlockPos> torchAnchors,
                List<BlockPos> gateAnchors,
                List<BlockPos> chestAnchors,
                List<BlockPos> totemAnchors,
                List<BlockPos> stationAnchors,
                boolean allowProtectedZones
        ) {
            this(gatePos, targetY, horizontalRadius, descentDirection, stairWidth, false,
                    bufferedBoxes, torchAnchors, gateAnchors, chestAnchors,
                    totemAnchors, stationAnchors, allowProtectedZones);
        }

        public Context(
                BlockPos gatePos,
                int targetY,
                int horizontalRadius,
                Direction descentDirection,
                int stairWidth,
                boolean ropeShaft,
                List<ProtectedBox> bufferedBoxes,
                List<BlockPos> torchAnchors,
                List<BlockPos> gateAnchors,
                List<BlockPos> chestAnchors,
                List<BlockPos> totemAnchors,
                List<BlockPos> stationAnchors,
                boolean allowProtectedZones
        ) {
            this.gatePos = gatePos != null ? gatePos.immutable() : null;
            this.targetY = targetY;
            this.horizontalRadius = Math.max(4, horizontalRadius);
            this.descentDirection = (descentDirection != null && descentDirection.getAxis().isHorizontal())
                    ? descentDirection
                    : Direction.NORTH;
            this.stairWidth = Math.max(1, Math.min(3, stairWidth));
            this.ropeShaft = ropeShaft;
            int effectiveGoalY = this.gatePos != null ? Math.min(targetY, this.gatePos.getY() - 1) : targetY;
            this.totalDrop = this.gatePos != null ? Math.max(1, this.gatePos.getY() - effectiveGoalY) : 64;
            this.bufferedBoxes = bufferedBoxes != null ? List.copyOf(bufferedBoxes) : List.of();
            this.torchAnchors = torchAnchors != null ? List.copyOf(torchAnchors) : List.of();
            this.gateAnchors = gateAnchors != null ? List.copyOf(gateAnchors) : List.of();
            this.chestAnchors = chestAnchors != null ? List.copyOf(chestAnchors) : List.of();
            this.totemAnchors = totemAnchors != null ? List.copyOf(totemAnchors) : List.of();
            this.stationAnchors = stationAnchors != null ? List.copyOf(stationAnchors) : List.of();
            this.allowProtectedZones = allowProtectedZones;
        }

        public static Context fromSettlement(
                PlayerSettlement settlement,
                String dimension,
                MineShaftGateRecord gate,
                BlockPos activeLinkedChest
        ) {
            return fromSettlement(settlement, dimension, gate, activeLinkedChest, false);
        }

        public static Context fromSettlement(
                PlayerSettlement settlement,
                String dimension,
                MineShaftGateRecord gate,
                BlockPos activeLinkedChest,
                boolean gateLessBounds
        ) {
            List<ProtectedBox> boxes = new ArrayList<>();
            List<BlockPos> torches = new ArrayList<>();
            List<BlockPos> gates = new ArrayList<>();
            List<BlockPos> chests = new ArrayList<>();
            List<BlockPos> totems = new ArrayList<>();
            List<BlockPos> stations = new ArrayList<>();

            if (activeLinkedChest != null) {
                chests.add(activeLinkedChest.immutable());
            }
            if (settlement != null && dimension != null) {
                if (settlement.hasPlacedTotem() && dimension.equals(settlement.getTotemDimension())) {
                    BlockPos totemPos = settlement.getTotemPos().immutable();
                    totems.add(totemPos);
                    boxes.add(ProtectedBox.aroundPoint(totemPos, ZONE_SAFETY_BUFFER));
                }
                for (WorkArea area : settlement.getWorkAreas()) {
                    if (!dimension.equals(area.getDimension())) continue;
                    boxes.add(ProtectedBox.fromWorkArea(area, ZONE_SAFETY_BUFFER));
                    if (area.hasStationPos()) {
                        stations.add(area.getStationPos().immutable());
                    }
                    for (BlockPos cp : area.getLinkedChestPositions()) {
                        chests.add(cp.immutable());
                    }
                }
                for (BrightTorchRecord t : settlement.getBrightTorches()) {
                    if (!t.isDestroyed() && dimension.equals(t.getDimension())) {
                        torches.add(t.getPos().immutable());
                    }
                }
                for (MineShaftGateRecord g : settlement.getMineShaftGates()) {
                    if (dimension.equals(g.getDimension())) {
                        gates.add(g.getGatePos().immutable());
                        for (BlockPos cp : g.getLinkedChestPositions()) {
                            chests.add(cp.immutable());
                        }
                    }
                }
            }
            boolean allowZones = gate != null && gate.isAllowProtectedZones();
            if (gate != null && !gateLessBounds) {
                int lowestGateY = Math.min(gate.getTargetY(), gate.getEffectiveMineMinY());
                return new Context(
                        gate.getGatePos(),
                        lowestGateY,
                        gate.getHorizontalRadius(),
                        gate.getDescentDirection(),
                        gate.getStairWidth(),
                        gate.isRopeShaft(),
                        boxes,
                        torches,
                        gates,
                        chests,
                        totems,
                        stations,
                        allowZones
                );
            }
            return new Context(null, -58, 24, Direction.NORTH, 1, false,
                    boxes, torches, gates, chests, totems, stations, allowZones);
        }

        public BlockPos getGatePos() { return gatePos; }
        public int getTargetY() { return targetY; }
        public int getHorizontalRadius() { return horizontalRadius; }
        public Direction getDescentDirection() { return descentDirection; }
        public int getStairWidth() { return stairWidth; }
        public boolean isRopeShaft() { return ropeShaft; }
        public boolean isAllowProtectedZones() { return allowProtectedZones; }

        /**
         * Layer 1: Spatial confinement to the active Mine Shaft Gate straight stair corridor/mouth.
         */
        public boolean isWithinGateMiningBounds(BlockPos pos) {
            if (pos == null) return false;
            if (gatePos == null) return true;

            Direction right = descentDirection.getClockWise();
            int fwd = (pos.getX() - gatePos.getX()) * descentDirection.getStepX()
                    + (pos.getZ() - gatePos.getZ()) * descentDirection.getStepZ();
            int lat = (pos.getX() - gatePos.getX()) * right.getStepX()
                    + (pos.getZ() - gatePos.getZ()) * right.getStepZ();

            if (Math.abs(lat) > horizontalRadius || fwd < -horizontalRadius || fwd > totalDrop + horizontalRadius) {
                return false;
            }

            int minAllowedY = Math.min(targetY, gatePos.getY() - 1) - 4;
            if (pos.getY() < minAllowedY) {
                return false;
            }

            if (pos.getY() >= gatePos.getY()) {
                int minLat = -(stairWidth - 1) / 2;
                int maxLat = minLat + stairWidth - 1;
                int headroom = ropeShaft ? WorkAreaAccessPlanner.ROPE_HEADROOM_BLOCKS : StairTaskPlanner.HEADROOM_BLOCKS;
                if (lat < minLat || lat > maxLat || fwd < 1 || fwd > headroom) {
                    return false;
                }
                int maxHeadY = (gatePos.getY() - fwd) + headroom;
                return pos.getY() <= maxHeadY;
            }
            return true;
        }

        /**
         * Always protects placed structural anchors (Gates, Bright Torches, Chests, Totem, WorkStations)
         * and the single block supporting them.
         */
        public boolean isProtectedAnchor(BlockPos pos) {
            if (pos == null) return false;
            if (gatePos != null && (pos.equals(gatePos) || pos.equals(gatePos.below()))) {
                return true;
            }
            return matchesAnchorList(gateAnchors, pos)
                    || matchesAnchorList(torchAnchors, pos)
                    || matchesAnchorList(chestAnchors, pos)
                    || matchesAnchorList(totemAnchors, pos)
                    || matchesAnchorList(stationAnchors, pos);
        }

        private static boolean matchesAnchorList(List<BlockPos> anchors, BlockPos pos) {
            for (BlockPos anchor : anchors) {
                if (pos.equals(anchor) || pos.equals(anchor.below())) {
                    return true;
                }
            }
            return false;
        }

        /**
         * Checks whether {@code pos} lies inside any settlement Work Area or Totem 4-block safety buffer.
         */
        public boolean isInProtectedZone(BlockPos pos) {
            if (pos == null) return false;
            for (ProtectedBox box : bufferedBoxes) {
                if (box.contains(pos)) {
                    return true;
                }
            }
            return false;
        }

        /**
         * Layer 2: Protects anchors always, and Work Area / Totem 4-block safety zones unless approved on the gate.
         */
        public boolean isProtectedStructureOrZone(BlockPos pos) {
            if (pos == null) return false;
            return isProtectedAnchor(pos) || (!allowProtectedZones && isInProtectedZone(pos));
        }
    }

    private MineSafetyRules() {}

    public static boolean isPositionSafeForMining(Context ctx, BlockPos pos) {
        if (pos == null) return false;
        if (ctx == null) return true;
        return ctx.isWithinGateMiningBounds(pos) && !ctx.isProtectedStructureOrZone(pos);
    }

    public static boolean isBlockedOnlyByProtectedZone(Context ctx, BlockPos pos) {
        if (ctx == null || pos == null) return false;
        return ctx.isWithinGateMiningBounds(pos)
                && !ctx.isProtectedAnchor(pos)
                && !ctx.isAllowProtectedZones()
                && ctx.isInProtectedZone(pos);
    }

    public static boolean isPositionSafeAndLit(
            Context ctx,
            PlayerSettlement settlement,
            String dimension,
            BlockPos pos,
            Collection<BrightAuraService.MobileAuraSource> mobileAuras
    ) {
        if (!isPositionSafeForMining(ctx, pos)) {
            return false;
        }
        if (settlement == null || dimension == null) {
            return true;
        }
        return BrightAuraService.isInsideBrightAura(settlement, dimension, pos, mobileAuras);
    }

    /**
     * Allows breaking any breakable block during mining while strictly protecting unbreakable blocks
     * (e.g. bedrock) and block-entity containers/machines (chests, barrels, furnaces, spawners, etc.)
     * unless tagged as ores.
     */
    public static boolean isSafeBreakableBlock(Level level, BlockPos pos, BlockState state) {
        if (state == null || state.isAir()) return true;
        if (level != null && pos != null && state.getDestroySpeed(level, pos) < 0) {
            return false;
        }
        if (state.hasBlockEntity() && !state.is(Tags.Blocks.ORES)) {
            return false;
        }
        return true;
    }
}

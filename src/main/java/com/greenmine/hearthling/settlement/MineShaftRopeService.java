package com.greenmine.hearthling.settlement;

import com.greenmine.hearthling.block.MineShaftGateBlock;
import com.greenmine.hearthling.block.MineShaftRopeBlock;
import com.greenmine.hearthling.earthling.mobility.MineRopeRailMath;
import com.greenmine.hearthling.entity.MineRopeRideEntity;
import com.greenmine.hearthling.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Manages automatic spawning, regeneration, cleanup, lookup, and player mounting
 * for diagonal Mineshaft Ropes anchored to Rope-mode {@link MineShaftGateRecord}s.
 */
public final class MineShaftRopeService {
    private MineShaftRopeService() {}

    /**
     * Spawns and regenerates missing {@link MineShaftRopeBlock} segments along all carved slices
     * of a Rope-mode Mine Shaft Gate.
     */
    public static void syncShaftRopes(ServerLevel level, MineShaftGateRecord gate) {
        if (level == null || gate == null || !gate.isRopeShaft()) {
            return;
        }
        BlockPos gatePos = gate.getGatePos();
        if (level.isLoaded(gatePos) && !(level.getBlockState(gatePos).getBlock() instanceof MineShaftGateBlock)) {
            return;
        }

        Direction dir = gate.getDescentDirection();
        int totalDrop = gate.getTotalDrop();
        int lastCarved = -1;

        for (int s = 0; s <= totalDrop; s++) {
            BlockPos ropePos = MineRopeRailMath.getRopePosForStep(gatePos, dir, s);
            if (!level.isLoaded(ropePos)) {
                break;
            }
            if (s >= 1 && !isStepCarvedForRope(level, gatePos, dir, s)) {
                break;
            }
            BlockState atRope = level.getBlockState(ropePos);
            if (!(atRope.getBlock() instanceof MineShaftRopeBlock)
                    && !atRope.isAir()
                    && !atRope.canBeReplaced()) {
                break;
            }
            lastCarved = s;
        }

        if (lastCarved < 1) {
            return;
        }

        Block ropeBlock = ModBlocks.MINE_SHAFT_ROPE.get();
        for (int s = 0; s <= lastCarved; s++) {
            BlockPos ropePos = MineRopeRailMath.getRopePosForStep(gatePos, dir, s);
            MineShaftRopeBlock.RopeSegment seg = (s == 0)
                    ? MineShaftRopeBlock.RopeSegment.TOP_ANCHOR
                    : (s == lastCarved
                        ? MineShaftRopeBlock.RopeSegment.BOTTOM_END
                        : MineShaftRopeBlock.RopeSegment.SLOPE);
            BlockState desired = ropeBlock.defaultBlockState()
                    .setValue(MineShaftRopeBlock.FACING, dir)
                    .setValue(MineShaftRopeBlock.SEGMENT, seg);
            BlockState current = level.getBlockState(ropePos);
            if (!current.equals(desired)
                    && (current.getBlock() instanceof MineShaftRopeBlock || current.isAir() || current.canBeReplaced())) {
                level.setBlock(ropePos, desired, Block.UPDATE_ALL);
            }
        }
    }

    /**
     * Dissolves all {@link MineShaftRopeBlock} segments belonging to {@code gate} (e.g. when Gate is broken or switched to Stair).
     */
    public static void clearShaftRopes(ServerLevel level, MineShaftGateRecord gate) {
        if (level == null || gate == null) {
            return;
        }
        BlockPos gatePos = gate.getGatePos();
        Direction dir = gate.getDescentDirection();
        int totalDrop = gate.getTotalDrop();
        for (int s = 0; s <= totalDrop; s++) {
            BlockPos ropePos = MineRopeRailMath.getRopePosForStep(gatePos, dir, s);
            if (level.isLoaded(ropePos) && level.getBlockState(ropePos).getBlock() instanceof MineShaftRopeBlock) {
                level.removeBlock(ropePos, false);
            }
        }
    }

    /**
     * Finds the Rope-mode {@link MineShaftGateRecord} owning {@code ropePos} in O(1) geometric math per gate.
     */
    public static MineShaftGateRecord findGateForRope(ServerLevel level, BlockPos ropePos) {
        if (level == null || ropePos == null) {
            return null;
        }
        String dim = level.dimension().location().toString();
        SettlementSavedData data = SettlementSavedData.get(level.getServer());
        for (PlayerSettlement ps : data.getAllSettlements()) {
            for (MineShaftGateRecord gate : ps.getMineShaftGates()) {
                if (!gate.isRopeShaft() || !dim.equals(gate.getDimension())) {
                    continue;
                }
                BlockPos gp = gate.getGatePos();
                if (ropePos.equals(gp.above(2))) {
                    return gate;
                }
                int fwd = gate.getForwardOffset(ropePos);
                if (fwd >= 1 && fwd <= gate.getTotalDrop()
                        && gate.getLateralOffset(ropePos) == 0
                        && ropePos.getY() == gp.getY() + 3 - fwd) {
                    return gate;
                }
            }
        }
        return null;
    }

    /**
     * Returns the deepest contiguous step index {@code s} that currently has an intact rope block.
     */
    public static int computeMaxContiguousRopeStep(ServerLevel level, MineShaftGateRecord gate) {
        if (level == null || gate == null) {
            return 0;
        }
        BlockPos gatePos = gate.getGatePos();
        Direction dir = gate.getDescentDirection();
        int totalDrop = gate.getTotalDrop();
        int maxStep = 0;
        for (int s = 0; s <= totalDrop; s++) {
            BlockPos ropePos = MineRopeRailMath.getRopePosForStep(gatePos, dir, s);
            if (!level.isLoaded(ropePos)) {
                break;
            }
            if (!(level.getBlockState(ropePos).getBlock() instanceof MineShaftRopeBlock)) {
                if (s == 0) continue;
                break;
            }
            maxStep = s;
        }
        return maxStep;
    }

    /**
     * Latches a player onto a {@link MineRopeRideEntity} along {@code gate}'s diagonal rope.
     */
    public static boolean startPlayerRopeRide(
            ServerLevel level,
            ServerPlayer player,
            MineShaftGateRecord gate,
            BlockPos clickedPos,
            boolean fromGateBlock
    ) {
        if (level == null || player == null || gate == null || !gate.isRopeShaft()) {
            return false;
        }
        if (player.getVehicle() instanceof MineRopeRideEntity) {
            return false;
        }
        syncShaftRopes(level, gate);
        int maxCarved = computeMaxContiguousRopeStep(level, gate);
        if (maxCarved < 1) {
            player.displayClientMessage(Component.translatable("msg.hearthling.rope_not_carved"), true);
            return false;
        }

        BlockPos gatePos = gate.getGatePos();
        Direction dir = gate.getDescentDirection();
        double rawS = fromGateBlock
                ? 0.0
                : MineRopeRailMath.projectStepS(gatePos, dir, player.position());
        double startS = Math.max(0.0, Math.min(maxCarved, rawS));
        int travelDir = MineRopeRailMath.chooseInitialTravelDir(
                startS,
                maxCarved,
                player.getXRot(),
                player.getLookAngle(),
                dir,
                fromGateBlock
        );

        MineRopeRideEntity ride = new MineRopeRideEntity(level, gatePos, dir, startS, maxCarved, travelDir);
        if (!level.addFreshEntity(ride)) {
            return false;
        }
        player.fallDistance = 0.0F;
        if (!player.startRiding(ride, true)) {
            ride.discard();
            return false;
        }
        level.playSound(null, clickedPos != null ? clickedPos : gatePos,
                SoundEvents.LEASH_KNOT_PLACE, SoundSource.PLAYERS, 0.75F, 1.15F);
        return true;
    }

    private static boolean isStepCarvedForRope(ServerLevel level, BlockPos gatePos, Direction dir, int step) {
        BlockPos stepCenter = gatePos.relative(dir, step).below(step);
        if (!level.isLoaded(stepCenter) || !level.isLoaded(stepCenter.above(4))) {
            return false;
        }
        BlockState floor = level.getBlockState(stepCenter);
        if (!floor.blocksMotion() && floor.getFluidState().isEmpty()) {
            return false;
        }
        for (int hy = 1; hy <= 3; hy++) {
            BlockPos check = stepCenter.above(hy);
            BlockState bs = level.getBlockState(check);
            if (bs.blocksMotion() && !(bs.getBlock() instanceof MineShaftRopeBlock)) {
                return false;
            }
        }
        return true;
    }
}

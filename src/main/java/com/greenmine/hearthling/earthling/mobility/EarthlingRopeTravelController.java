package com.greenmine.hearthling.earthling.mobility;

import com.greenmine.hearthling.block.MineShaftRopeBlock;
import com.greenmine.hearthling.entity.EarthlingEntity;
import com.greenmine.hearthling.settlement.MineShaftGateRecord;
import com.greenmine.hearthling.settlement.MineShaftRopeService;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Server-side controller allowing Earthling miners to latch onto and zip rapidly
 * up and down a Rope-mode {@link MineShaftGateRecord}'s diagonal haul-rope.
 */
public final class EarthlingRopeTravelController {
    private final EarthlingEntity earthling;

    private boolean active = false;
    private BlockPos gatePos = BlockPos.ZERO;
    private Direction descentDir = Direction.NORTH;
    private double currentS = 0.0;
    private double targetS = 0.0;
    private int travelDir = 1;
    private int cooldownTicks = 0;

    public EarthlingRopeTravelController(EarthlingEntity earthling) {
        this.earthling = earthling;
    }

    public boolean isControllingMovement() {
        return active;
    }

    /**
     * Attempts to latch onto {@code gate}'s diagonal rope and zip directly to the shaft step matching {@code desiredY}.
     */
    public boolean tryStartRopeTravelToY(ServerLevel level, MineShaftGateRecord gate, int desiredY) {
        if (level == null || gate == null) {
            return false;
        }
        int maxCarved = MineShaftRopeService.computeMaxContiguousRopeStep(level, gate);
        if (maxCarved < 3) {
            MineShaftRopeService.syncShaftRopes(level, gate);
            maxCarved = MineShaftRopeService.computeMaxContiguousRopeStep(level, gate);
        }
        if (maxCarved < 3) {
            return false;
        }
        BlockPos targetOnShaft = MineRopeRailMath.getShaftAxisWaypointAtY(gate, desiredY, maxCarved);
        return tryStartRopeTravel(level, gate, targetOnShaft);
    }

    /**
     * Attempts to latch onto {@code gate}'s diagonal rope when the Earthling is near the shaft axis
     * and needs to travel vertically by at least {@link MineRopeRailMath#MIN_EARTHLING_ROPE_DELTA_Y}.
     */
    public boolean tryStartRopeTravel(ServerLevel level, MineShaftGateRecord gate, BlockPos destination) {
        if (active || cooldownTicks > 0 || level == null || gate == null || destination == null) {
            return false;
        }
        if (earthling.getLiftController().isControllingMovement()) {
            return false;
        }
        BlockPos selfPos = earthling.blockPosition();
        if (!MineRopeRailMath.shouldEarthlingUseRope(selfPos, destination, gate)) {
            return false;
        }
        if (!MineRopeRailMath.isNearRopeAxis(selfPos, gate, 2)) {
            return false;
        }

        MineShaftRopeService.syncShaftRopes(level, gate);
        int maxCarved = MineShaftRopeService.computeMaxContiguousRopeStep(level, gate);
        if (maxCarved < 3) {
            return false;
        }

        BlockPos gp = gate.getGatePos();
        Direction dir = gate.getDescentDirection();
        double startS = Mth.clamp(MineRopeRailMath.projectStepS(gp, dir, earthling.position()), 0.0, maxCarved);
        double destS = MineRopeRailMath.isNearRopeAxis(destination, gate, 2)
                ? Mth.clamp(MineRopeRailMath.projectStepS(gp, dir, Vec3.atCenterOf(destination)), 0.0, maxCarved)
                : MineRopeRailMath.computeTargetStepForY(gate, destination.getY(), maxCarved);
        if (Math.abs(destS - startS) < 4.0) {
            return false;
        }

        int startCheck = Mth.clamp((int) Math.round(startS), 0, maxCarved);
        BlockPos ropeAtStart = MineRopeRailMath.getRopePosForStep(gp, dir, startCheck);
        if (!level.isLoaded(ropeAtStart) || !(level.getBlockState(ropeAtStart).getBlock() instanceof MineShaftRopeBlock)) {
            return false;
        }

        this.active = true;
        this.gatePos = gp.immutable();
        this.descentDir = dir;
        this.currentS = startS;
        this.targetS = destS;
        this.travelDir = destS >= startS ? 1 : -1;

        earthling.getNavigation().stop();
        earthling.setNoGravity(true);
        earthling.noPhysics = true;
        earthling.fallDistance = 0.0F;
        earthling.setLiftMode(GolemLiftMode.ROPE_ZIP);

        Vec3 startPos = MineRopeRailMath.computeRideFeetPosition(this.gatePos, this.descentDir, this.currentS);
        earthling.setPos(startPos.x, startPos.y, startPos.z);
        earthling.setDeltaMovement(Vec3.ZERO);
        level.playSound(null, selfPos, SoundEvents.LEASH_KNOT_PLACE, SoundSource.NEUTRAL, 0.55F, 1.25F);
        return true;
    }

    public void tick(ServerLevel level) {
        if (cooldownTicks > 0) {
            cooldownTicks--;
        }
        if (!active || level == null) {
            return;
        }
        if (!earthling.isAlive()) {
            releaseAndCleanup(level);
            return;
        }

        earthling.getNavigation().stop();
        earthling.setNoGravity(true);
        earthling.noPhysics = true;
        earthling.fallDistance = 0.0F;
        if (earthling.getLiftMode() != GolemLiftMode.ROPE_ZIP) {
            earthling.setLiftMode(GolemLiftMode.ROPE_ZIP);
        }

        double speed = MineRopeRailMath.EARTHLING_SPEED_S_PER_TICK;
        double nextS = currentS + travelDir * speed;
        boolean arrived = (travelDir > 0 && nextS >= targetS) || (travelDir < 0 && nextS <= targetS);
        if (arrived) {
            nextS = targetS;
        }

        int checkStep = Math.max(0, (int) Math.round(nextS));
        BlockPos ropePos = MineRopeRailMath.getRopePosForStep(gatePos, descentDir, checkStep);
        if (level.isLoaded(ropePos) && !(level.getBlockState(ropePos).getBlock() instanceof MineShaftRopeBlock)) {
            dismountOnStepFloor(level, currentS);
            return;
        }

        currentS = nextS;
        Vec3 pos = MineRopeRailMath.computeRideFeetPosition(gatePos, descentDir, currentS);
        earthling.setPos(pos.x, pos.y, pos.z);
        earthling.setDeltaMovement(Vec3.ZERO);
        float targetYaw = (travelDir > 0 ? descentDir : descentDir.getOpposite()).toYRot();
        earthling.setYRot(targetYaw);
        earthling.yHeadRot = targetYaw;

        if (earthling.tickCount % 4 == 0) {
            level.sendParticles(ParticleTypes.END_ROD, pos.x, pos.y + 1.5, pos.z, 1, 0.04, 0.04, 0.04, 0.01);
        }

        if (arrived) {
            dismountOnStepFloor(level, targetS);
        }
    }

    public void releaseAndCleanup(ServerLevel level) {
        if (!active) {
            return;
        }
        active = false;
        cooldownTicks = 12;
        earthling.setNoGravity(false);
        earthling.noPhysics = false;
        earthling.fallDistance = 0.0F;
        earthling.setDeltaMovement(Vec3.ZERO);
        if (earthling.getLiftMode() == GolemLiftMode.ROPE_ZIP) {
            earthling.setLiftMode(GolemLiftMode.NONE);
        }
    }

    private void dismountOnStepFloor(ServerLevel level, double s) {
        int step = Math.max(0, (int) Math.round(s));
        BlockPos floorFeet = findStandableStepFloor(level, gatePos, descentDir, step);
        releaseAndCleanup(level);
        if (floorFeet != null) {
            double ty = floorFeet.equals(gatePos) ? (gatePos.getY() + 0.28) : floorFeet.getY();
            earthling.setPos(floorFeet.getX() + 0.5, ty, floorFeet.getZ() + 0.5);
        }
    }

    private static BlockPos findStandableStepFloor(ServerLevel level, BlockPos gatePos, Direction dir, int step) {
        int[] offsets = {0, -1, 1, -2, 2};
        for (int off : offsets) {
            int cand = Math.max(0, step + off);
            BlockPos feet = cand == 0
                    ? gatePos
                    : gatePos.relative(dir, cand).below(cand).above(1);
            if (!level.isLoaded(feet)) continue;
            BlockState below = level.getBlockState(feet.below());
            BlockState atFeet = level.getBlockState(feet);
            BlockState atHead = level.getBlockState(feet.above());
            if ((below.blocksMotion() || cand == 0)
                    && !atFeet.blocksMotion()
                    && !atHead.blocksMotion()) {
                return feet;
            }
        }
        return null;
    }
}

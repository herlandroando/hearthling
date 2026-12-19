package com.greenmine.hearthling.earthling.mobility;

import com.greenmine.hearthling.block.EarthenPillarBlock;
import com.greenmine.hearthling.config.EarthlingServerConfig;
import com.greenmine.hearthling.entity.EarthlingEntity;
import com.greenmine.hearthling.entity.EarthlingVoiceController;
import com.greenmine.hearthling.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Server-side physics and lifecycle manager for the Earthling's Golem Lift abilities:
 * Copper-Spring Resonance Bounce, Temporary Earthen Pillar, and Moss & Vine Grappling Tendrils.
 */
public final class GolemLiftController {
    private static final int SPRING_COIL_TICKS = 4;
    private static final int MAX_SPRING_AIR_TICKS = 28;
    private static final int MAX_GRAPPLE_PULL_TICKS = 36;
    private static final int MAX_GRAPPLE_HOLD_TICKS = 110;
    private static final int PILLAR_MAX_LIFETIME_TICKS = 140;
    private static final double VINE_WORK_REACH_SQ = 4.35 * 4.35;
    private static final double VINE_HOLD_MAX_REACH_SQ = 4.55 * 4.55;

    private final EarthlingEntity earthling;
    private final List<BlockPos> ownedPillars = new ArrayList<>();

    private Vec3 pendingTarget = Vec3.ZERO;
    private Vec3 grappleAnchor = Vec3.ZERO;
    private Vec3 grappleVantage = Vec3.ZERO;
    private Vec3 lastPullPos = Vec3.ZERO;
    private BlockPos lastFailedGrappleTarget = null;
    private int modeTicks = 0;
    private int cooldownTicks = 0;
    private int pullStallTicks = 0;
    private int failedGrappleCooldownTicks = 0;
    private int pillarAgeTicks = 0;
    private int safeLandingTicks = 0;

    public GolemLiftController(EarthlingEntity earthling) {
        this.earthling = earthling;
    }

    public boolean isControllingMovement() {
        GolemLiftMode mode = earthling.getLiftMode();
        return mode == GolemLiftMode.SPRING_COIL
                || mode == GolemLiftMode.SPRING_BOUNCE
                || mode == GolemLiftMode.VINE_GRAPPLE_PULL
                || mode == GolemLiftMode.VINE_GRAPPLE_HOLD;
    }

    public boolean isHangingOnVine() {
        return earthling.getLiftMode() == GolemLiftMode.VINE_GRAPPLE_HOLD;
    }

    public void updateHoldTarget(Vec3 newTargetCenter) {
        if (newTargetCenter != null && isHangingOnVine()) {
            this.pendingTarget = newTargetCenter;
        }
    }

    private double computeTargetDistSq(Vec3 targetCenter) {
        double feetSq = earthling.position().distanceToSqr(targetCenter);
        double eyeSq = earthling.getEyePosition().distanceToSqr(targetCenter);
        return Math.min(feetSq, eyeSq);
    }

    public void tick(ServerLevel level) {
        if (cooldownTicks > 0) cooldownTicks--;
        if (failedGrappleCooldownTicks > 0) {
            failedGrappleCooldownTicks--;
            if (failedGrappleCooldownTicks == 0) {
                lastFailedGrappleTarget = null;
            }
        }
        if (safeLandingTicks > 0) {
            safeLandingTicks--;
            if (safeLandingTicks == 0 && earthling.getLiftMode() == GolemLiftMode.SAFE_LANDING) {
                earthling.setLiftMode(GolemLiftMode.NONE);
            }
        }

        tickOwnedPillars(level);

        GolemLiftMode mode = earthling.getLiftMode();
        modeTicks++;

        switch (mode) {
            case SPRING_COIL -> tickSpringCoil(level);
            case SPRING_BOUNCE -> tickSpringBounce(level);
            case PILLAR_HOP -> {
                if (modeTicks >= 12) {
                    earthling.setLiftMode(GolemLiftMode.NONE);
                }
            }
            case VINE_GRAPPLE_PULL -> tickVinePull(level);
            case VINE_GRAPPLE_HOLD -> tickVineHold(level);
            default -> {}
        }
    }

    /**
     * Evaluates terrain around {@code targetCenter} and activates the best Golem Lift ability if appropriate.
     */
    public boolean tryLiftToward(ServerLevel level, Vec3 targetCenter, boolean sustainedWorkTarget) {
        if (!EarthlingServerConfig.ENABLE_GOLEM_LIFT.get()) return false;
        if (cooldownTicks > 0 || isControllingMovement()) return false;

        Vec3 from = earthling.position();
        double dx = targetCenter.x - from.x;
        double dy = targetCenter.y - from.y;
        double dz = targetCenter.z - from.z;

        int maxRange = EarthlingServerConfig.GOLEM_LIFT_MAX_GRAPPLE_RANGE.get();
        BlockPos targetBlock = BlockPos.containing(targetCenter);
        boolean grappleCoolingDown = failedGrappleCooldownTicks > 0 && targetBlock.equals(lastFailedGrappleTarget);
        Vec3 anchor = grappleCoolingDown ? null : findGrappleAnchor(level, targetBlock, maxRange);
        Vec3 validatedVantage = null;
        if (anchor != null) {
            validatedVantage = computeReachableGrappleVantage(level, targetCenter, anchor, sustainedWorkTarget);
            if (validatedVantage == null) {
                anchor = null;
            }
        }
        boolean hasPillarHeadroom = canPlacePillarStack(level, earthling.blockPosition(), GolemLiftPlanner.computePillarStackHeight(dy));
        boolean gapBelowMidpoint = hasGapBetween(level, from, targetCenter);

        GolemLiftPlanner.LiftChoice choice = GolemLiftPlanner.chooseAbility(new GolemLiftPlanner.LiftRequest(
                dx, dy, dz,
                earthling.onGround(),
                sustainedWorkTarget,
                hasPillarHeadroom,
                anchor != null,
                gapBelowMidpoint,
                maxRange
        ));

        return switch (choice) {
            case COPPER_SPRING_BOUNCE -> hasSpringHeadroom(level, earthling.blockPosition()) && startSpringBounce(level, targetCenter);
            case EARTHEN_PILLAR -> startEarthenPillar(level, targetCenter, dy);
            case VINE_GRAPPLE -> startVineGrapple(level, targetCenter, anchor, validatedVantage);
            case NONE -> false;
        };
    }

    /**
     * Attempts a Copper-Spring Resonance Bounce over a fence/wall barrier when stuck at the same elevation
     * with no reachable gate path. Never places an Earthen Pillar so livestock cannot use it as a step-stool.
     */
    public boolean tryVaultFenceToward(ServerLevel level, Vec3 targetCenter) {
        if (!EarthlingServerConfig.ENABLE_GOLEM_LIFT.get()) return false;
        if (cooldownTicks > 0 || isControllingMovement() || !earthling.onGround()) return false;
        if (targetCenter == null) return false;

        Vec3 from = earthling.position();
        double dx = targetCenter.x - from.x;
        double dz = targetCenter.z - from.z;
        double horizDist = Math.hypot(dx, dz);
        if (horizDist < 0.8) return false;

        double dirX = dx / horizDist;
        double dirZ = dz / horizDist;

        boolean hasFenceAhead = false;
        for (double step : new double[]{0.9, 1.5}) {
            BlockPos check = BlockPos.containing(from.x + dirX * step, from.y + 0.35, from.z + dirZ * step);
            if (isFenceOrWall(level.getBlockState(check)) || isFenceOrWall(level.getBlockState(check.above()))) {
                hasFenceAhead = true;
                break;
            }
        }
        if (!hasFenceAhead) return false;
        if (!hasSpringHeadroom(level, earthling.blockPosition())) return false;

        BlockPos landing = findFenceVaultLanding(level, from, dirX, dirZ);
        if (!GolemLiftPlanner.shouldVaultFence(
                earthling.onGround(),
                true,
                true,
                landing != null,
                EarthlingServerConfig.ENABLE_GOLEM_LIFT.get()
        )) {
            return false;
        }

        // Aim 1.0 block above the landing floor so computeSpringVelocity clears the 1.5-block fence
        return startSpringBounce(level, Vec3.atBottomCenterOf(landing).add(0.0, 1.0, 0.0));
    }

    private static boolean isFenceOrWall(BlockState state) {
        Block b = state.getBlock();
        return b instanceof FenceBlock || b instanceof WallBlock || b instanceof FenceGateBlock;
    }

    private static BlockPos findFenceVaultLanding(ServerLevel level, Vec3 from, double dirX, double dirZ) {
        int baseY = BlockPos.containing(from).getY();
        for (double dist : new double[]{2.2, 2.8, 3.4}) {
            int lx = Mth.floor(from.x + dirX * dist);
            int lz = Mth.floor(from.z + dirZ * dist);
            for (int dy = 1; dy >= -1; dy--) {
                BlockPos feet = new BlockPos(lx, baseY + dy, lz);
                BlockPos floor = feet.below();
                BlockPos head = feet.above();
                if (!level.getBlockState(floor).getCollisionShape(level, floor).isEmpty()
                        && !isFenceOrWall(level.getBlockState(floor))
                        && level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
                        && level.getBlockState(head).getCollisionShape(level, head).isEmpty()) {
                    return feet;
                }
            }
        }
        return null;
    }

    private boolean startSpringBounce(ServerLevel level, Vec3 targetCenter) {
        this.pendingTarget = targetCenter;
        this.modeTicks = 0;
        earthling.getNavigation().stop();
        earthling.setLiftMode(GolemLiftMode.SPRING_COIL);
        level.sendParticles(
                ParticleTypes.ELECTRIC_SPARK,
                earthling.getX(), earthling.getY() + 0.15, earthling.getZ(),
                6, 0.2, 0.05, 0.2, 0.02
        );
        return true;
    }

    private void tickSpringCoil(ServerLevel level) {
        earthling.setDeltaMovement(0.0, earthling.getDeltaMovement().y, 0.0);
        if (modeTicks < SPRING_COIL_TICKS) return;

        Vec3 vel = GolemLiftPlanner.computeSpringVelocity(earthling.position(), pendingTarget);
        earthling.setDeltaMovement(vel);
        earthling.hasImpulse = true;
        earthling.setOnGround(false);
        earthling.setLiftMode(GolemLiftMode.SPRING_BOUNCE);
        modeTicks = 0;

        level.playSound(null, earthling.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.NEUTRAL, 0.75F, 1.35F);
        level.playSound(null, earthling.blockPosition(), SoundEvents.PISTON_EXTEND, SoundSource.NEUTRAL, 0.22F, 1.85F);
        earthling.trySpeak(EarthlingVoiceController.VoiceCategory.GOLEM_LIFT);
        level.sendParticles(
                ParticleTypes.END_ROD,
                earthling.getX(), earthling.getY() + 0.2, earthling.getZ(),
                8, 0.2, 0.1, 0.2, 0.05
        );
    }

    private void tickSpringBounce(ServerLevel level) {
        if (modeTicks % 3 == 0) {
            level.sendParticles(
                    ParticleTypes.ELECTRIC_SPARK,
                    earthling.getX(), earthling.getY() + 0.2, earthling.getZ(),
                    2, 0.12, 0.1, 0.12, 0.01
            );
        }
        if ((modeTicks > 5 && earthling.onGround()) || modeTicks >= MAX_SPRING_AIR_TICKS) {
            earthling.setLiftMode(GolemLiftMode.NONE);
            cooldownTicks = 12;
        }
    }

    private boolean startEarthenPillar(ServerLevel level, Vec3 targetCenter, double dy) {
        int height = GolemLiftPlanner.computePillarStackHeight(dy);
        BlockPos base = earthling.blockPosition();
        if (!canPlacePillarStack(level, base, height)) {
            return false;
        }

        Iterator<BlockPos> oldIt = ownedPillars.iterator();
        while (oldIt.hasNext()) {
            BlockPos old = oldIt.next();
            if (!old.equals(base.below())) {
                EarthenPillarBlock.crumble(level, old);
                oldIt.remove();
            }
        }
        earthling.getNavigation().stop();

        for (int i = 0; i < height; i++) {
            BlockPos p = base.above(i);
            level.setBlock(p, ModBlocks.EARTHEN_PILLAR.get().defaultBlockState(), Block.UPDATE_ALL);
            ownedPillars.add(p.immutable());
            level.sendParticles(
                    new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MOSSY_COBBLESTONE.defaultBlockState()),
                    p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5,
                    8, 0.25, 0.2, 0.25, 0.04
            );
        }

        pillarAgeTicks = 0;
        modeTicks = 0;
        earthling.setPos(base.getX() + 0.5, base.getY() + height + 0.05, base.getZ() + 0.5);
        earthling.setDeltaMovement(0.0, 0.16, 0.0);
        earthling.setLiftMode(GolemLiftMode.PILLAR_HOP);
        cooldownTicks = 14;

        level.playSound(null, base, SoundEvents.MOSS_PLACE, SoundSource.BLOCKS, 0.75F, 1.05F);
        level.playSound(null, base, SoundEvents.STONE_PLACE, SoundSource.BLOCKS, 0.45F, 1.15F);
        earthling.trySpeak(EarthlingVoiceController.VoiceCategory.GOLEM_LIFT);
        earthling.getLookControl().setLookAt(targetCenter.x, targetCenter.y, targetCenter.z);
        return true;
    }

    private boolean startVineGrapple(ServerLevel level, Vec3 targetCenter, Vec3 anchor, Vec3 vantage) {
        if (anchor == null || vantage == null) return false;
        this.pendingTarget = targetCenter;
        this.grappleAnchor = anchor;
        this.grappleVantage = vantage;
        this.lastPullPos = earthling.position();
        this.pullStallTicks = 0;
        this.modeTicks = 0;

        earthling.getNavigation().stop();
        earthling.setNoGravity(true);
        earthling.setGrappleVisual(true, anchor);
        earthling.setLiftMode(GolemLiftMode.VINE_GRAPPLE_PULL);

        level.playSound(null, earthling.blockPosition(), SoundEvents.VINE_PLACE, SoundSource.NEUTRAL, 0.85F, 1.15F);
        level.playSound(null, earthling.blockPosition(), SoundEvents.FISHING_BOBBER_THROW, SoundSource.NEUTRAL, 0.45F, 1.35F);
        earthling.trySpeak(EarthlingVoiceController.VoiceCategory.GOLEM_LIFT);
        level.sendParticles(
                ParticleTypes.SPORE_BLOSSOM_AIR,
                anchor.x, anchor.y - 0.2, anchor.z,
                8, 0.2, 0.2, 0.2, 0.02
        );
        return true;
    }

    private void tickVinePull(ServerLevel level) {
        if (!isAnchorStillValid(level)) {
            recordFailedGrapple(pendingTarget);
            releaseGrapple(level);
            return;
        }
        Vec3 pos = earthling.position();
        if (pos.distanceToSqr(lastPullPos) < 0.0025) {
            pullStallTicks++;
        } else {
            pullStallTicks = 0;
            lastPullPos = pos;
        }
        if (pullStallTicks >= 12) {
            recordFailedGrapple(pendingTarget);
            releaseGrapple(level);
            return;
        }

        Vec3 toVantage = grappleVantage.subtract(pos);
        double dist = toVantage.length();

        if (dist <= 0.75 || modeTicks >= MAX_GRAPPLE_PULL_TICKS) {
            // Do not hang in mid-air if we timed out far away or out of mining reach
            if (computeTargetDistSq(pendingTarget) > VINE_HOLD_MAX_REACH_SQ) {
                recordFailedGrapple(pendingTarget);
                releaseGrapple(level);
                return;
            }
            earthling.setDeltaMovement(Vec3.ZERO);
            earthling.setLiftMode(GolemLiftMode.VINE_GRAPPLE_HOLD);
            modeTicks = 0;
            return;
        }

        // Smooth swing curve toward vantage point below/beside ceiling target
        double speed = Math.min(0.46, Math.max(0.24, dist * 0.22));
        Vec3 step = toVantage.normalize().scale(speed);
        // Gentle pendulum lift curve
        if (dist > 1.6 && pos.y < grappleVantage.y) {
            step = step.add(0.0, 0.06, 0.0);
        }
        earthling.setDeltaMovement(step);
        earthling.hasImpulse = true;
        earthling.fallDistance = 0.0F;

        if (modeTicks % 4 == 0) {
            level.sendParticles(
                    ParticleTypes.HAPPY_VILLAGER,
                    earthling.getX(), earthling.getY() + 0.9, earthling.getZ(),
                    2, 0.18, 0.18, 0.18, 0.01
            );
        }
    }

    private void tickVineHold(ServerLevel level) {
        if (!isAnchorStillValid(level)
                || modeTicks >= MAX_GRAPPLE_HOLD_TICKS
                || computeTargetDistSq(pendingTarget) > VINE_HOLD_MAX_REACH_SQ) {
            if (modeTicks >= MAX_GRAPPLE_HOLD_TICKS) {
                recordFailedGrapple(pendingTarget);
            }
            releaseGrapple(level);
            return;
        }
        // Subtle gentle vine sway while picking/mining aloft
        double swayY = Mth.sin(modeTicks * 0.16F) * 0.018;
        Vec3 corr = grappleVantage.subtract(earthling.position()).scale(0.18);
        earthling.setDeltaMovement(corr.x, corr.y + swayY, corr.z);
        earthling.fallDistance = 0.0F;
    }

    public void releaseGrapple(ServerLevel level) {
        if (earthling.getLiftMode().isGrapple()) {
            earthling.setNoGravity(false);
            earthling.setGrappleVisual(false, Vec3.ZERO);
            earthling.setLiftMode(GolemLiftMode.NONE);
            cooldownTicks = 14;
            if (level != null) {
                level.playSound(null, earthling.blockPosition(), SoundEvents.VINE_BREAK, SoundSource.NEUTRAL, 0.45F, 1.2F);
            }
        }
    }

    public void notifySafeLanding(ServerLevel level, float fallDistance) {
        if (earthling.getLiftMode().isGrapple()) {
            releaseGrapple(level);
        }
        earthling.setLiftMode(GolemLiftMode.SAFE_LANDING);
        safeLandingTicks = 6;
        if (fallDistance > 1.8F) {
            level.playSound(null, earthling.blockPosition(), SoundEvents.MOSS_STEP, SoundSource.NEUTRAL, 0.65F, 1.1F);
            level.playSound(null, earthling.blockPosition(), SoundEvents.AMETHYST_BLOCK_STEP, SoundSource.NEUTRAL, 0.45F, 1.4F);
            level.sendParticles(
                    new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MOSS_BLOCK.defaultBlockState()),
                    earthling.getX(), earthling.getY() + 0.05, earthling.getZ(),
                    10, 0.28, 0.05, 0.28, 0.04
            );
        }
    }

    public void crumbleOwnedPillars(ServerLevel level) {
        if (ownedPillars.isEmpty()) return;
        for (BlockPos pos : ownedPillars) {
            EarthenPillarBlock.crumble(level, pos);
        }
        ownedPillars.clear();
        pillarAgeTicks = 0;
    }

    public void releaseAndCleanup(ServerLevel level) {
        earthling.setNoGravity(false);
        earthling.setGrappleVisual(false, Vec3.ZERO);
        earthling.setLiftMode(GolemLiftMode.NONE);
        if (level != null) {
            crumbleOwnedPillars(level);
        } else {
            ownedPillars.clear();
        }
    }

    private void tickOwnedPillars(ServerLevel level) {
        if (ownedPillars.isEmpty()) return;
        pillarAgeTicks++;
        BlockPos top = ownedPillars.get(ownedPillars.size() - 1);
        double horizDistSq = earthling.distanceToSqr(top.getX() + 0.5, earthling.getY(), top.getZ() + 0.5);
        boolean movedAway = horizDistSq > 2.6 * 2.6 || earthling.getY() < ownedPillars.get(0).getY() - 0.5;

        if (movedAway || pillarAgeTicks >= PILLAR_MAX_LIFETIME_TICKS) {
            crumbleOwnedPillars(level);
            return;
        }

        // Prune any pillar block that already crumbled via block tick
        Iterator<BlockPos> it = ownedPillars.iterator();
        while (it.hasNext()) {
            BlockPos p = it.next();
            if (!level.isLoaded(p) || !level.getBlockState(p).is(ModBlocks.EARTHEN_PILLAR.get())) {
                it.remove();
            }
        }
    }

    private boolean hasSpringHeadroom(ServerLevel level, BlockPos base) {
        for (int i = 1; i <= 3; i++) {
            BlockPos check = base.above(i);
            if (!level.isLoaded(check) || level.getBlockState(check).blocksMotion()) {
                return false;
            }
        }
        return true;
    }

    private boolean canPlacePillarStack(ServerLevel level, BlockPos base, int height) {
        int h = Math.max(1, Math.min(2, height));
        for (int i = 0; i < h + 3; i++) {
            BlockPos check = base.above(i);
            if (!level.isLoaded(check)) return false;
            BlockState st = level.getBlockState(check);
            if (i < h) {
                if (!st.isAir() && !st.canBeReplaced() && !st.is(ModBlocks.EARTHEN_PILLAR.get())) {
                    return false;
                }
            } else {
                // Headroom space above the pillar so she doesn't suffocate
                if (!st.isAir() && !st.canBeReplaced()) {
                    return false;
                }
            }
        }
        return true;
    }

    private Vec3 findGrappleAnchor(ServerLevel level, BlockPos targetPos, int maxRange) {
        // Prefer solid anchor right above or on the target block itself
        BlockPos[] candidates = {
                targetPos.above(),
                targetPos,
                targetPos.above(2),
                targetPos.north(),
                targetPos.south(),
                targetPos.east(),
                targetPos.west()
        };
        for (BlockPos cand : candidates) {
            if (!level.isLoaded(cand)) continue;
            BlockState st = level.getBlockState(cand);
            if (!st.isAir() && st.getFluidState().isEmpty() && st.blocksMotion()) {
                if (earthling.position().distanceToSqr(Vec3.atCenterOf(cand)) <= (double) (maxRange + 2) * (maxRange + 2)) {
                    return new Vec3(cand.getX() + 0.5, cand.getY() + 0.05, cand.getZ() + 0.5);
                }
            }
        }
        // Fallback: search small 2-block shell above target for any cave ceiling overhang
        for (int dy = 1; dy <= 3; dy++) {
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    BlockPos cand = targetPos.offset(dx, dy, dz);
                    if (!level.isLoaded(cand)) continue;
                    BlockState st = level.getBlockState(cand);
                    if (!st.isAir() && st.getFluidState().isEmpty() && st.blocksMotion()) {
                        return new Vec3(cand.getX() + 0.5, cand.getY() + 0.05, cand.getZ() + 0.5);
                    }
                }
            }
        }
        return null;
    }

    private void recordFailedGrapple(Vec3 targetCenter) {
        if (targetCenter != null && targetCenter.lengthSqr() > 0.0) {
            lastFailedGrappleTarget = BlockPos.containing(targetCenter).immutable();
            failedGrappleCooldownTicks = 60;
        }
    }

    private Vec3 computeReachableGrappleVantage(
            ServerLevel level,
            Vec3 targetCenter,
            Vec3 anchor,
            boolean sustainedWorkTarget
    ) {
        Vec3 eye = earthling.getEyePosition();
        List<Vec3> candidates = new ArrayList<>(4);

        // 1. Directly below target for ceiling work
        candidates.add(new Vec3(targetCenter.x, targetCenter.y - 1.55, targetCenter.z));

        // 2. Beside target toward the earthling for wall/ledge work
        Vec3 dir = earthling.position().subtract(targetCenter);
        Vec3 horiz = new Vec3(dir.x, 0.0, dir.z);
        if (horiz.lengthSqr() > 0.05) {
            Vec3 norm = horiz.normalize();
            candidates.add(targetCenter.add(norm.scale(1.35)).add(0.0, -0.7, 0.0));
            candidates.add(targetCenter.add(norm.scale(1.85)).add(0.0, -0.4, 0.0));
        }

        // 3. Drop-snatch / loose fallback below anchor when not strictly mining a solid wall
        if (!sustainedWorkTarget) {
            candidates.add(new Vec3(anchor.x, Math.max(earthling.getY() + 0.8, anchor.y - 1.8), anchor.z));
        }

        for (Vec3 cand : candidates) {
            BlockPos feet = BlockPos.containing(cand);
            BlockPos headTop = BlockPos.containing(cand.x, cand.y + 1.70, cand.z);
            if (!level.isLoaded(feet) || !level.isLoaded(headTop)
                    || !isStandableAir(level, feet) || level.getBlockState(headTop).blocksMotion()) {
                continue;
            }
            double candFeetSq = cand.distanceToSqr(targetCenter);
            double candEyeSq = cand.add(0.0, earthling.getEyeHeight(), 0.0).distanceToSqr(targetCenter);
            if (sustainedWorkTarget && Math.min(candFeetSq, candEyeSq) > VINE_WORK_REACH_SQ) {
                continue;
            }
            if (!hasClearSightline(level, eye, cand.add(0.0, 0.5, 0.0))) {
                continue;
            }
            return cand;
        }
        return null;
    }

    private boolean hasClearSightline(ServerLevel level, Vec3 from, Vec3 to) {
        HitResult hit = level.clip(new ClipContext(
                from, to,
                ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE,
                earthling
        ));
        if (hit.getType() == HitResult.Type.MISS) {
            return true;
        }
        return hit.getLocation().distanceToSqr(to) <= 1.2 * 1.2;
    }

    private boolean isStandableAir(ServerLevel level, BlockPos feet) {
        return !level.getBlockState(feet).blocksMotion() && !level.getBlockState(feet.above()).blocksMotion();
    }

    private boolean hasGapBetween(ServerLevel level, Vec3 from, Vec3 to) {
        Vec3 mid = from.lerp(to, 0.5);
        BlockPos midFloor = BlockPos.containing(mid.x, from.y - 1.0, mid.z);
        if (!level.isLoaded(midFloor)) return false;
        return !level.getBlockState(midFloor).blocksMotion()
                && !level.getBlockState(midFloor.below()).blocksMotion();
    }

    private boolean isAnchorStillValid(ServerLevel level) {
        BlockPos anchorPos = BlockPos.containing(grappleAnchor);
        if (level.isLoaded(anchorPos) && level.getBlockState(anchorPos).blocksMotion()) {
            return true;
        }
        // Also allow if adjacent face is still solid (e.g. just broke the target ore block, check block above it)
        BlockPos above = anchorPos.above();
        return level.isLoaded(above) && level.getBlockState(above).blocksMotion();
    }
}

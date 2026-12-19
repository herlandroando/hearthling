package com.greenmine.hearthling.entity.enemy;

import com.greenmine.hearthling.block.EarthenPillarBlock;
import com.greenmine.hearthling.config.EarthlingServerConfig;
import com.greenmine.hearthling.earthling.mobility.GolemLiftMode;
import com.greenmine.hearthling.earthling.mobility.GolemLiftPlanner;
import com.greenmine.hearthling.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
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
 * Mobility & tactical skill controller for Hollow Husks and Hollow Mystics:
 * - Temporary Earthen Pillars (wall climb & ranged high-ground vantage)
 * - Shadow-Vine Rope (gap/ledge grapple AND tactical target yank)
 * - Copper-Spring Fence Vaulting
 */
public final class HuskLiftController {
    private static final int SPRING_COIL_TICKS = 4;
    private static final int MAX_SPRING_AIR_TICKS = 28;
    private static final int MAX_GRAPPLE_PULL_TICKS = 34;
    private static final int PILLAR_MAX_LIFETIME_TICKS = 130;

    private final HollowHuskEntity husk;
    private final List<BlockPos> ownedPillars = new ArrayList<>();

    private Vec3 pendingTarget = Vec3.ZERO;
    private Vec3 grappleAnchor = Vec3.ZERO;
    private Vec3 grappleVantage = Vec3.ZERO;
    private Vec3 lastPullPos = Vec3.ZERO;
    private int modeTicks = 0;
    private int cooldownTicks = 0;
    private int yankVisualTicks = 0;
    private int yankCooldownTicks = 60;
    private int highGroundCooldownTicks = 40;
    private int pullStallTicks = 0;
    private int pillarAgeTicks = 0;

    public HuskLiftController(HollowHuskEntity husk) {
        this.husk = husk;
    }

    public boolean isControllingMovement() {
        GolemLiftMode mode = husk.getLiftMode();
        return mode == GolemLiftMode.SPRING_COIL
                || mode == GolemLiftMode.SPRING_BOUNCE
                || mode == GolemLiftMode.VINE_GRAPPLE_PULL;
    }

    public int getYankCooldownTicks() {
        return yankCooldownTicks;
    }

    public int getHighGroundCooldownTicks() {
        return highGroundCooldownTicks;
    }

    public void tick(ServerLevel level) {
        if (cooldownTicks > 0) cooldownTicks--;
        if (yankCooldownTicks > 0) yankCooldownTicks--;
        if (highGroundCooldownTicks > 0) highGroundCooldownTicks--;

        if (yankVisualTicks > 0) {
            yankVisualTicks--;
            if (yankVisualTicks == 0 && !isControllingMovement()) {
                husk.setGrappleVisual(false, Vec3.ZERO);
            }
        }

        tickOwnedPillars(level);

        GolemLiftMode mode = husk.getLiftMode();
        modeTicks++;

        switch (mode) {
            case SPRING_COIL -> tickSpringCoil(level);
            case SPRING_BOUNCE -> tickSpringBounce(level);
            case PILLAR_HOP -> {
                if (modeTicks >= 12) {
                    husk.setLiftMode(GolemLiftMode.NONE);
                }
            }
            case VINE_GRAPPLE_PULL -> tickVinePull(level);
            default -> {}
        }
    }

    public boolean tryLiftToward(ServerLevel level, Vec3 targetCenter) {
        if (!EarthlingServerConfig.ENABLE_GOLEM_LIFT.get()) return false;
        if (cooldownTicks > 0 || isControllingMovement()) return false;

        Vec3 from = husk.position();
        double dx = targetCenter.x - from.x;
        double dy = targetCenter.y - from.y;
        double dz = targetCenter.z - from.z;

        int maxRange = EarthlingServerConfig.GOLEM_LIFT_MAX_GRAPPLE_RANGE.get();
        BlockPos targetBlock = BlockPos.containing(targetCenter);
        Vec3 anchor = findGrappleAnchor(level, targetBlock, maxRange);
        Vec3 vantage = anchor != null ? computeGrappleVantage(level, targetCenter, anchor) : null;
        if (vantage == null) anchor = null;

        boolean hasPillarHeadroom = canPlacePillarStack(level, husk.blockPosition(), GolemLiftPlanner.computePillarStackHeight(dy));
        boolean gapBelowMidpoint = hasGapBetween(level, from, targetCenter);

        GolemLiftPlanner.LiftChoice choice = GolemLiftPlanner.chooseAbility(new GolemLiftPlanner.LiftRequest(
                dx, dy, dz,
                husk.onGround(),
                false,
                hasPillarHeadroom,
                anchor != null,
                gapBelowMidpoint,
                maxRange
        ));

        return switch (choice) {
            case COPPER_SPRING_BOUNCE -> hasSpringHeadroom(level, husk.blockPosition()) && startSpringBounce(level, targetCenter);
            case EARTHEN_PILLAR -> startEarthenPillar(level, targetCenter, GolemLiftPlanner.computePillarStackHeight(dy));
            case VINE_GRAPPLE -> startVineGrapple(level, targetCenter, anchor, vantage);
            case NONE -> false;
        };
    }

    public boolean tryVaultFenceToward(ServerLevel level, Vec3 targetCenter) {
        if (!EarthlingServerConfig.ENABLE_GOLEM_LIFT.get()) return false;
        if (cooldownTicks > 0 || isControllingMovement() || !husk.onGround() || targetCenter == null) return false;

        Vec3 from = husk.position();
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
        if (!hasFenceAhead || !hasSpringHeadroom(level, husk.blockPosition())) return false;

        BlockPos landing = findFenceVaultLanding(level, from, dirX, dirZ);
        if (!GolemLiftPlanner.shouldVaultFence(husk.onGround(), true, true, landing != null, true)) {
            return false;
        }
        return startSpringBounce(level, Vec3.atBottomCenterOf(landing).add(0.0, 1.0, 0.0));
    }

    /**
     * Elevates ranged Bow Husks / Hollow Mystics on a temporary Earthen Pillar for clear high-ground shots.
     */
    public boolean tryElevateForHighGround(ServerLevel level, LivingEntity target) {
        if (!EarthlingServerConfig.ENABLE_GOLEM_LIFT.get() || target == null) return false;
        if (cooldownTicks > 0 || isControllingMovement()) return false;
        int height = 2;
        if (!canPlacePillarStack(level, husk.blockPosition(), height)) {
            height = 1;
        }
        boolean hasHeadroom = canPlacePillarStack(level, husk.blockPosition(), height);
        if (!HuskCombatAndUpgradeLogic.shouldUseHighGroundPillar(true, husk.hasLineOfSight(target),
                highGroundCooldownTicks, husk.onGround(), hasHeadroom)) {
            return false;
        }
        highGroundCooldownTicks = HuskCombatAndUpgradeLogic.PILLAR_HIGH_GROUND_COOLDOWN_TICKS;
        return startEarthenPillar(level, target.position(), height);
    }

    /**
     * Fires a Shadow-Vine Rope onto a fleeing target and yanks them toward the Husk.
     */
    public boolean tryVineYankTarget(ServerLevel level, LivingEntity target, HuskCombatAndUpgradeLogic.HuskWeaponMode mode) {
        if (target == null || isControllingMovement()) return false;
        double distSq = husk.distanceToSqr(target);
        if (!HuskCombatAndUpgradeLogic.shouldAttemptVineYank(
                yankCooldownTicks, distSq, target.isAlive(), husk.hasLineOfSight(target), mode)) {
            return false;
        }

        yankCooldownTicks = HuskCombatAndUpgradeLogic.VINE_YANK_COOLDOWN_TICKS;
        yankVisualTicks = 10;
        Vec3 targetMid = target.position().add(0.0, target.getBbHeight() * 0.55, 0.0);
        husk.setGrappleVisual(true, targetMid);

        double[] pull = HuskCombatAndUpgradeLogic.computeVineYankVelocity(
                target.getX(), target.getY(), target.getZ(),
                husk.getX(), husk.getY(), husk.getZ()
        );
        target.push(pull[0], pull[1], pull[2]);
        target.hurtMarked = true;

        level.playSound(null, husk.blockPosition(), SoundEvents.FISHING_BOBBER_THROW, SoundSource.HOSTILE, 0.75F, 0.85F);
        level.playSound(null, target.blockPosition(), SoundEvents.VINE_BREAK, SoundSource.HOSTILE, 0.85F, 0.90F);
        level.sendParticles(ParticleTypes.WITCH, targetMid.x, targetMid.y, targetMid.z, 10, 0.25, 0.25, 0.25, 0.05);
        level.sendParticles(ParticleTypes.COMPOSTER, targetMid.x, targetMid.y, targetMid.z, 6, 0.25, 0.2, 0.25, 0.02);
        return true;
    }

    private boolean startSpringBounce(ServerLevel level, Vec3 targetCenter) {
        this.pendingTarget = targetCenter;
        this.modeTicks = 0;
        husk.getNavigation().stop();
        husk.setLiftMode(GolemLiftMode.SPRING_COIL);
        level.sendParticles(ParticleTypes.WITCH, husk.getX(), husk.getY() + 0.15, husk.getZ(), 6, 0.2, 0.05, 0.2, 0.02);
        return true;
    }

    private void tickSpringCoil(ServerLevel level) {
        husk.setDeltaMovement(0.0, husk.getDeltaMovement().y, 0.0);
        if (modeTicks < SPRING_COIL_TICKS) return;
        Vec3 vel = GolemLiftPlanner.computeSpringVelocity(husk.position(), pendingTarget);
        husk.setDeltaMovement(vel);
        husk.hasImpulse = true;
        husk.setOnGround(false);
        husk.setLiftMode(GolemLiftMode.SPRING_BOUNCE);
        modeTicks = 0;
        level.playSound(null, husk.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.HOSTILE, 0.7F, 0.75F);
    }

    private void tickSpringBounce(ServerLevel level) {
        if ((modeTicks > 5 && husk.onGround()) || modeTicks >= MAX_SPRING_AIR_TICKS) {
            husk.setLiftMode(GolemLiftMode.NONE);
            cooldownTicks = 16;
        }
    }

    private boolean startEarthenPillar(ServerLevel level, Vec3 targetCenter, int height) {
        int clampedH = Math.max(1, Math.min(2, height));
        BlockPos base = husk.blockPosition();
        if (!canPlacePillarStack(level, base, clampedH)) return false;

        Iterator<BlockPos> oldIt = ownedPillars.iterator();
        while (oldIt.hasNext()) {
            BlockPos old = oldIt.next();
            if (!old.equals(base.below())) {
                EarthenPillarBlock.crumble(level, old);
                oldIt.remove();
            }
        }
        husk.getNavigation().stop();

        for (int i = 0; i < clampedH; i++) {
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
        husk.setPos(base.getX() + 0.5, base.getY() + clampedH + 0.05, base.getZ() + 0.5);
        husk.setDeltaMovement(0.0, 0.16, 0.0);
        husk.setLiftMode(GolemLiftMode.PILLAR_HOP);
        cooldownTicks = 18;
        level.playSound(null, base, SoundEvents.MOSS_PLACE, SoundSource.BLOCKS, 0.75F, 0.9F);
        husk.getLookControl().setLookAt(targetCenter.x, targetCenter.y, targetCenter.z);
        return true;
    }

    private boolean startVineGrapple(ServerLevel level, Vec3 targetCenter, Vec3 anchor, Vec3 vantage) {
        if (anchor == null || vantage == null) return false;
        this.pendingTarget = targetCenter;
        this.grappleAnchor = anchor;
        this.grappleVantage = vantage;
        this.lastPullPos = husk.position();
        this.pullStallTicks = 0;
        this.modeTicks = 0;
        this.yankVisualTicks = 0;

        husk.getNavigation().stop();
        husk.setNoGravity(true);
        husk.setGrappleVisual(true, anchor);
        husk.setLiftMode(GolemLiftMode.VINE_GRAPPLE_PULL);

        level.playSound(null, husk.blockPosition(), SoundEvents.VINE_PLACE, SoundSource.HOSTILE, 0.85F, 0.9F);
        level.sendParticles(ParticleTypes.WITCH, anchor.x, anchor.y - 0.2, anchor.z, 6, 0.2, 0.2, 0.2, 0.02);
        return true;
    }

    private void tickVinePull(ServerLevel level) {
        if (!isAnchorStillValid(level)) {
            releaseGrapple(level);
            return;
        }
        Vec3 pos = husk.position();
        if (pos.distanceToSqr(lastPullPos) < 0.0025) {
            pullStallTicks++;
        } else {
            pullStallTicks = 0;
            lastPullPos = pos;
        }
        if (pullStallTicks >= 12 || modeTicks >= MAX_GRAPPLE_PULL_TICKS) {
            releaseGrapple(level);
            return;
        }

        Vec3 toVantage = grappleVantage.subtract(pos);
        double dist = toVantage.length();
        if (dist <= 0.85) {
            husk.setDeltaMovement(0.0, 0.08, 0.0);
            releaseGrapple(level);
            return;
        }

        double speed = Math.min(0.44, Math.max(0.24, dist * 0.22));
        Vec3 step = toVantage.normalize().scale(speed);
        if (dist > 1.5 && pos.y < grappleVantage.y) {
            step = step.add(0.0, 0.06, 0.0);
        }
        husk.setDeltaMovement(step);
        husk.hasImpulse = true;
        husk.fallDistance = 0.0F;
    }

    public void releaseGrapple(ServerLevel level) {
        if (husk.getLiftMode().isGrapple()) {
            husk.setNoGravity(false);
            husk.setGrappleVisual(false, Vec3.ZERO);
            husk.setLiftMode(GolemLiftMode.NONE);
            cooldownTicks = 18;
            if (level != null) {
                level.playSound(null, husk.blockPosition(), SoundEvents.VINE_BREAK, SoundSource.HOSTILE, 0.45F, 1.0F);
            }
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
        husk.setNoGravity(false);
        husk.setGrappleVisual(false, Vec3.ZERO);
        husk.setLiftMode(GolemLiftMode.NONE);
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
        double horizDistSq = husk.distanceToSqr(top.getX() + 0.5, husk.getY(), top.getZ() + 0.5);
        boolean movedAway = horizDistSq > 2.6 * 2.6 || husk.getY() < ownedPillars.get(0).getY() - 0.5;
        if (movedAway || pillarAgeTicks >= PILLAR_MAX_LIFETIME_TICKS) {
            crumbleOwnedPillars(level);
            return;
        }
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
            if (!level.isLoaded(check) || level.getBlockState(check).blocksMotion()) return false;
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
                if (!st.isAir() && !st.canBeReplaced() && !st.is(ModBlocks.EARTHEN_PILLAR.get())) return false;
            } else if (!st.isAir() && !st.canBeReplaced()) {
                return false;
            }
        }
        return true;
    }

    private Vec3 findGrappleAnchor(ServerLevel level, BlockPos targetPos, int maxRange) {
        BlockPos[] candidates = {
                targetPos.above(), targetPos, targetPos.above(2),
                targetPos.north(), targetPos.south(), targetPos.east(), targetPos.west()
        };
        for (BlockPos cand : candidates) {
            if (!level.isLoaded(cand)) continue;
            BlockState st = level.getBlockState(cand);
            if (!st.isAir() && st.getFluidState().isEmpty() && st.blocksMotion()) {
                if (husk.position().distanceToSqr(Vec3.atCenterOf(cand)) <= (double) (maxRange + 2) * (maxRange + 2)) {
                    return new Vec3(cand.getX() + 0.5, cand.getY() + 0.05, cand.getZ() + 0.5);
                }
            }
        }
        return null;
    }

    private Vec3 computeGrappleVantage(ServerLevel level, Vec3 targetCenter, Vec3 anchor) {
        Vec3 eye = husk.getEyePosition();
        Vec3 dir = husk.position().subtract(targetCenter);
        Vec3 horiz = new Vec3(dir.x, 0.0, dir.z);
        List<Vec3> candidates = new ArrayList<>(3);
        if (horiz.lengthSqr() > 0.05) {
            Vec3 norm = horiz.normalize();
            candidates.add(targetCenter.add(norm.scale(1.4)).add(0.0, 0.2, 0.0));
            candidates.add(targetCenter.add(norm.scale(2.0)).add(0.0, 0.4, 0.0));
        }
        candidates.add(new Vec3(anchor.x, Math.max(husk.getY() + 0.5, anchor.y - 1.5), anchor.z));

        for (Vec3 cand : candidates) {
            BlockPos feet = BlockPos.containing(cand);
            BlockPos headTop = BlockPos.containing(cand.x, cand.y + 1.65, cand.z);
            if (!level.isLoaded(feet) || !level.isLoaded(headTop)) continue;
            if (level.getBlockState(feet).blocksMotion() || level.getBlockState(feet.above()).blocksMotion()
                    || level.getBlockState(headTop).blocksMotion()) {
                continue;
            }
            HitResult hit = level.clip(new ClipContext(eye, cand.add(0.0, 0.5, 0.0),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, husk));
            if (hit.getType() == HitResult.Type.MISS || hit.getLocation().distanceToSqr(cand) <= 1.5) {
                return cand;
            }
        }
        return null;
    }

    private boolean isAnchorStillValid(ServerLevel level) {
        BlockPos anchorPos = BlockPos.containing(grappleAnchor);
        return (level.isLoaded(anchorPos) && level.getBlockState(anchorPos).blocksMotion())
                || (level.isLoaded(anchorPos.above()) && level.getBlockState(anchorPos.above()).blocksMotion());
    }

    private boolean hasGapBetween(ServerLevel level, Vec3 from, Vec3 to) {
        Vec3 mid = from.lerp(to, 0.5);
        BlockPos midFloor = BlockPos.containing(mid.x, from.y - 1.0, mid.z);
        return level.isLoaded(midFloor)
                && !level.getBlockState(midFloor).blocksMotion()
                && !level.getBlockState(midFloor.below()).blocksMotion();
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
}

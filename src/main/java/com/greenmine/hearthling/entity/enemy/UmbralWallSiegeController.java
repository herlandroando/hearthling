package com.greenmine.hearthling.entity.enemy;

import com.greenmine.hearthling.block.UmbralSiegeStairBlock;
import com.greenmine.hearthling.config.EarthlingServerConfig;
import com.greenmine.hearthling.entity.EarthlingEntity;
import com.greenmine.hearthling.entity.enemy.UmbralWallSiegeLogic.SiegeAlertCooldownTracker;
import com.greenmine.hearthling.entity.enemy.UmbralWallSiegeLogic.SiegeMode;
import com.greenmine.hearthling.network.S2CEarthlingAlertPacket;
import com.greenmine.hearthling.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Server-side controller giving Hearthling Umbral ground enemies ({@link HollowHuskEntity},
 * {@link HollowMysticEntity}, and {@link EclipseWardenEntity}) the ability to scale open-top
 * player walls with temporary {@link UmbralSiegeStairBlock} steps or mine through blocking walls
 * with hardness-scaled effort while dispatching non-spammable player alerts.
 */
public final class UmbralWallSiegeController {
    private static final SiegeAlertCooldownTracker ALERT_TRACKER = new SiegeAlertCooldownTracker();

    private record StairStep(BlockPos pos, Direction facing) {}

    private record WallProbe(
            BlockPos wallBasePos,
            Direction towardWall,
            int height,
            boolean openTopWithHeadroom,
            boolean targetEnclosed
    ) {}

    private final Mob mob;
    private final int clearanceHeight;
    private final float mobBreakSpeedMultiplier;
    private final List<BlockPos> ownedStairs = new ArrayList<>();

    private Vec3 lastProgressPos = Vec3.ZERO;
    private int stallTicks = 0;
    private int hurtDelayTicks = 0;
    private int stairPlaceCooldownTicks = 0;
    private int probeCooldownTicks = 0;

    // Active stair-ramp plan
    private List<StairStep> plannedStairs = List.of();
    private int stairBuildCursor = 0;
    @Nullable
    private BlockPos stairLandingPos = null;

    // Active mining state
    @Nullable
    private BlockPos miningPos = null;
    private int miningProgressTicks = 0;
    private int miningTotalTicks = 0;
    private int lastCrackStage = -1;

    public UmbralWallSiegeController(Mob mob, int clearanceHeight, float mobBreakSpeedMultiplier) {
        this.mob = mob;
        this.clearanceHeight = Math.max(2, clearanceHeight);
        this.mobBreakSpeedMultiplier = Math.max(0.5F, mobBreakSpeedMultiplier);
        this.lastProgressPos = mob.position();
    }

    public boolean isActivelyMining() {
        return miningPos != null;
    }

    public boolean isBuildingStairs() {
        return !plannedStairs.isEmpty();
    }

    /**
     * Ticks passive timers and prunes crumbled stair references.
     */
    public void tick(ServerLevel sl) {
        if (hurtDelayTicks > 0) hurtDelayTicks--;
        if (stairPlaceCooldownTicks > 0) stairPlaceCooldownTicks--;
        if (probeCooldownTicks > 0) probeCooldownTicks--;

        if (!ownedStairs.isEmpty()) {
            Iterator<BlockPos> it = ownedStairs.iterator();
            while (it.hasNext()) {
                BlockPos p = it.next();
                if (!sl.isLoaded(p) || !sl.getBlockState(p).is(ModBlocks.UMBRAL_SIEGE_STAIR.get())) {
                    it.remove();
                }
            }
        }
    }

    /**
     * Reduces current wall-mining progress and applies a brief stagger delay when damaged.
     */
    public void onHurt(ServerLevel sl) {
        if (miningPos != null) {
            miningProgressTicks = UmbralWallSiegeLogic.applyHurtProgressPenalty(miningProgressTicks);
            hurtDelayTicks = UmbralWallSiegeLogic.HURT_RESUME_DELAY_TICKS;
            int newStage = UmbralWallSiegeLogic.computeCrackStage(miningProgressTicks, miningTotalTicks);
            if (newStage != lastCrackStage) {
                lastCrackStage = newStage;
                sl.destroyBlockProgress(mob.getId(), miningPos, newStage);
            }
        }
    }

    /**
     * Clears any active crack overlays and crumbles owned siege stairs on death or cleanup.
     */
    public void releaseAndCleanup(@Nullable ServerLevel sl) {
        clearActivePlan(sl);
        if (sl != null && !ownedStairs.isEmpty()) {
            for (BlockPos p : ownedStairs) {
                UmbralSiegeStairBlock.crumble(sl, p);
            }
        }
        ownedStairs.clear();
    }

    public void clearActivePlan(@Nullable ServerLevel sl) {
        resetMining(sl);
        plannedStairs = List.of();
        stairBuildCursor = 0;
        stairLandingPos = null;
        stallTicks = 0;
    }

    /**
     * Evaluates or advances wall-scaling / wall-breaching when the mob is obstructed chasing {@code target}.
     * Returns {@code true} if the siege controller is actively controlling movement/mining this tick.
     */
    public boolean trySiegeStep(ServerLevel sl, @Nullable LivingEntity target, int hasteTier) {
        if (!EarthlingServerConfig.isUmbralWallSiegeEnabled() || target == null || !target.isAlive()) {
            clearActivePlan(sl);
            return false;
        }
        if (hurtDelayTicks > 0) {
            if (miningPos != null) {
                mob.getNavigation().stop();
                return true;
            }
            return false;
        }

        // 1. Continue active block mining if already committed to a block
        if (miningPos != null) {
            return tickMining(sl, target, hasteTier);
        }

        // 2. Continue climbing/building an active siege staircase
        if (!plannedStairs.isEmpty()) {
            return tickStairRamp(sl, target);
        }

        // 3. Track movement progress to detect when a player wall is obstructing the mob
        Vec3 pos = mob.position();
        if (pos.distanceToSqr(lastProgressPos) >= 0.04D) {
            lastProgressPos = pos;
            stallTicks = 0;
        } else {
            stallTicks++;
        }

        boolean stuck = (mob.horizontalCollision && stallTicks >= 8)
                || stallTicks >= UmbralWallSiegeLogic.STALL_TICKS_THRESHOLD
                || (mob.getNavigation().isDone() && mob.distanceToSqr(target) > 4.5D && !mob.hasLineOfSight(target) && stallTicks >= 8);

        if (!stuck || probeCooldownTicks > 0) {
            return false;
        }
        probeCooldownTicks = 10;

        WallProbe probe = probeWallAhead(sl, target);
        if (probe == null) {
            return false;
        }

        SiegeMode mode = UmbralWallSiegeLogic.chooseSiegeMode(
                true,
                probe.height(),
                probe.openTopWithHeadroom(),
                probe.targetEnclosed()
        );

        if (mode == SiegeMode.BUILD_STAIR && tryPlanStairRamp(sl, probe)) {
            dispatchNonSpammableAlert(sl, target, SiegeMode.BUILD_STAIR, probe.wallBasePos());
            return tickStairRamp(sl, target);
        }

        BlockPos breachTarget = findBreakableColumnBlock(sl, probe.wallBasePos(), probe.towardWall());
        if (breachTarget != null) {
            startMining(sl, breachTarget, hasteTier);
            dispatchNonSpammableAlert(sl, target, SiegeMode.BREAK_WALL, breachTarget);
            return true;
        }

        return false;
    }

    @Nullable
    private WallProbe probeWallAhead(ServerLevel sl, LivingEntity target) {
        double dx = target.getX() - mob.getX();
        double dz = target.getZ() - mob.getZ();
        if (dx * dx + dz * dz < 0.04D) {
            return null;
        }

        Direction toward = Direction.getNearest(dx, 0.0D, dz);
        if (!toward.getAxis().isHorizontal()) {
            return null;
        }

        BlockPos mobFeet = mob.blockPosition();
        BlockPos wallBase = null;
        for (int dist = 1; dist <= 2; dist++) {
            BlockPos candidate = mobFeet.relative(toward, dist);
            if (isBlockingColumn(sl, candidate)) {
                wallBase = candidate;
                break;
            }
        }
        if (wallBase == null) {
            return null;
        }

        int wallHeight = measureWallHeight(sl, wallBase);
        BlockPos topLanding = wallBase.above(wallHeight);
        boolean openTop = wallHeight >= 2
                && wallHeight <= UmbralWallSiegeLogic.MAX_STAIR_WALL_HEIGHT
                && hasVerticalClearance(sl, topLanding, clearanceHeight);
        boolean targetEnclosed = isTargetEnclosedOrRoofed(sl, target);

        return new WallProbe(wallBase, toward, wallHeight, openTop, targetEnclosed);
    }

    private boolean isBlockingColumn(ServerLevel sl, BlockPos base) {
        for (int dy = 0; dy < clearanceHeight; dy++) {
            BlockPos check = base.above(dy);
            if (!sl.isLoaded(check)) continue;
            BlockState st = sl.getBlockState(check);
            if (st.blocksMotion() && !st.is(ModBlocks.UMBRAL_SIEGE_STAIR.get())) {
                return true;
            }
        }
        return false;
    }

    private int measureWallHeight(ServerLevel sl, BlockPos base) {
        int height = 0;
        for (int dy = 0; dy <= UmbralWallSiegeLogic.MAX_STAIR_WALL_HEIGHT + 1; dy++) {
            BlockPos check = base.above(dy);
            if (!sl.isLoaded(check)) break;
            BlockState st = sl.getBlockState(check);
            if (st.blocksMotion()) {
                height++;
            } else if (dy > 0) {
                break;
            }
        }
        return Math.max(1, height);
    }

    private boolean hasVerticalClearance(ServerLevel sl, BlockPos feetPos, int height) {
        for (int dy = 0; dy < height; dy++) {
            BlockPos check = feetPos.above(dy);
            if (!sl.isLoaded(check) || sl.getBlockState(check).blocksMotion()) {
                return false;
            }
        }
        return true;
    }

    private static boolean isTargetEnclosedOrRoofed(ServerLevel sl, LivingEntity target) {
        BlockPos targetFeet = target.blockPosition();
        for (int dy = 2; dy <= 5; dy++) {
            BlockPos above = targetFeet.above(dy);
            if (sl.isLoaded(above) && sl.getBlockState(above).blocksMotion()) {
                return true;
            }
        }
        return false;
    }

    private boolean tryPlanStairRamp(ServerLevel sl, WallProbe probe) {
        Direction toward = probe.towardWall();
        Direction[] lateralDirs = {toward.getClockWise(), toward.getCounterClockWise()};
        int h = probe.height();

        // Prefer lateral staircases hugging the near side of the wall so the mob climbs right up
        for (Direction climbDir : lateralDirs) {
            List<StairStep> steps = buildStepSequence(sl, mob.blockPosition(), climbDir, h);
            if (steps != null) {
                BlockPos topStep = steps.get(steps.size() - 1).pos();
                BlockPos landing = topStep.relative(toward).above();
                if (hasVerticalClearance(sl, landing, clearanceHeight)
                        && sl.getBlockState(landing.below()).blocksMotion()) {
                    this.plannedStairs = steps;
                    this.stairBuildCursor = 0;
                    this.stairLandingPos = landing;
                    return true;
                }
            }
        }

        // Fallback: straight ramp backed away from the wall face
        BlockPos baseStart = probe.wallBasePos().relative(toward.getOpposite(), h);
        List<StairStep> straight = buildStepSequence(sl, baseStart, toward, h);
        if (straight != null) {
            BlockPos landing = probe.wallBasePos().above(h);
            if (hasVerticalClearance(sl, landing, clearanceHeight)) {
                this.plannedStairs = straight;
                this.stairBuildCursor = 0;
                this.stairLandingPos = landing;
                return true;
            }
        }
        return false;
    }

    @Nullable
    private List<StairStep> buildStepSequence(ServerLevel sl, BlockPos start, Direction climbDir, int height) {
        List<StairStep> steps = new ArrayList<>(height);
        for (int i = 0; i < height; i++) {
            BlockPos stepPos = start.relative(climbDir, i).above(i);
            if (!sl.isLoaded(stepPos)) {
                return null;
            }
            BlockState st = sl.getBlockState(stepPos);
            boolean canOccupy = st.isAir()
                    || st.canBeReplaced()
                    || st.is(ModBlocks.UMBRAL_SIEGE_STAIR.get());
            if (!canOccupy || !hasVerticalClearance(sl, stepPos.above(), clearanceHeight)) {
                return null;
            }
            steps.add(new StairStep(stepPos, climbDir));
        }
        return steps;
    }

    private boolean tickStairRamp(ServerLevel sl, LivingEntity target) {
        if (stairLandingPos == null || plannedStairs.isEmpty()) {
            clearActivePlan(sl);
            return false;
        }
        if (mob.blockPosition().getY() >= stairLandingPos.getY()
                && mob.distanceToSqr(Vec3.atCenterOf(stairLandingPos)) <= 2.25D) {
            plannedStairs = List.of();
            stairBuildCursor = 0;
            stairLandingPos = null;
            stallTicks = 0;
            return false;
        }

        if (stairBuildCursor < plannedStairs.size() && stairPlaceCooldownTicks <= 0) {
            StairStep next = plannedStairs.get(stairBuildCursor);
            BlockState existing = sl.getBlockState(next.pos());
            if (existing.isAir() || existing.canBeReplaced()) {
                placeSiegeStair(sl, next);
                stairPlaceCooldownTicks = UmbralWallSiegeLogic.STAIR_PLACE_COOLDOWN_TICKS;
            } else if (!existing.is(ModBlocks.UMBRAL_SIEGE_STAIR.get())) {
                // Path obstructed mid-build; abort stair plan so mob can mine through instead
                clearActivePlan(sl);
                return false;
            }
            stairBuildCursor++;
        }

        int focusIdx = Math.min(stairBuildCursor, plannedStairs.size() - 1);
        BlockPos moveTarget = (stairBuildCursor >= plannedStairs.size())
                ? stairLandingPos
                : plannedStairs.get(focusIdx).pos();

        Vec3 dest = Vec3.atBottomCenterOf(moveTarget).add(0.0D, 0.5D, 0.0D);
        mob.getLookControl().setLookAt(dest.x, dest.y, dest.z);
        mob.getNavigation().moveTo(dest.x, dest.y, dest.z, 1.15D);

        // Nudge onto the placed step when directly below it so wide/tall mobs climb smoothly
        double horizDistSq = Math.pow(mob.getX() - dest.x, 2) + Math.pow(mob.getZ() - dest.z, 2);
        if (horizDistSq <= 2.0D && mob.getY() < moveTarget.getY() + 0.35D && mob.onGround()) {
            mob.getJumpControl().jump();
        }
        return true;
    }

    private void placeSiegeStair(ServerLevel sl, StairStep step) {
        BlockState stairState = ModBlocks.UMBRAL_SIEGE_STAIR.get().defaultBlockState()
                .setValue(StairBlock.FACING, step.facing());
        sl.setBlock(step.pos(), stairState, Block.UPDATE_ALL);
        if (step.pos().equals(mob.blockPosition())) {
            mob.setPos(mob.getX(), Math.max(mob.getY(), step.pos().getY() + 0.55D), mob.getZ());
        }
        ownedStairs.add(step.pos().immutable());
        while (ownedStairs.size() > UmbralWallSiegeLogic.MAX_OWNED_STAIRS_PER_MOB) {
            BlockPos oldest = ownedStairs.remove(0);
            if (!oldest.equals(mob.blockPosition()) && !oldest.equals(mob.blockPosition().below())) {
                UmbralSiegeStairBlock.crumble(sl, oldest);
            }
        }
        mob.swing(InteractionHand.MAIN_HAND);
        sl.playSound(null, step.pos(), SoundEvents.DEEPSLATE_PLACE, SoundSource.BLOCKS, 0.75F, 0.9F);
        sl.sendParticles(
                new BlockParticleOption(ParticleTypes.BLOCK, Blocks.COBBLED_DEEPSLATE.defaultBlockState()),
                step.pos().getX() + 0.5D, step.pos().getY() + 0.5D, step.pos().getZ() + 0.5D,
                6, 0.22D, 0.2D, 0.22D, 0.04D
        );
    }

    @Nullable
    private BlockPos findBreakableColumnBlock(ServerLevel sl, BlockPos wallBase, Direction toward) {
        // Prioritize torso/feet level so the mob creates a walkable breach cleanly
        for (int dy = 1; dy < clearanceHeight; dy++) {
            BlockPos check = wallBase.above(dy);
            if (isBreakableSiegeBlock(sl, check)) {
                return check;
            }
        }
        if (isBreakableSiegeBlock(sl, wallBase)) {
            return wallBase;
        }
        // Check adjacent lateral block in case a wide mob (e.g. Eclipse Warden) is wedged on a corner
        for (Direction side : new Direction[]{toward.getClockWise(), toward.getCounterClockWise()}) {
            BlockPos sideBase = wallBase.relative(side);
            for (int dy = 1; dy >= 0; dy--) {
                BlockPos check = sideBase.above(dy);
                if (isBreakableSiegeBlock(sl, check)) {
                    return check;
                }
            }
        }
        return null;
    }

    private void startMining(ServerLevel sl, BlockPos pos, int hasteTier) {
        resetMining(sl);
        BlockState state = sl.getBlockState(pos);
        float destroySpeed = state.getDestroySpeed(sl, pos);
        boolean hardMaterial = state.requiresCorrectToolForDrops() || state.is(BlockTags.MINEABLE_WITH_PICKAXE);
        this.miningPos = pos.immutable();
        this.miningProgressTicks = 0;
        this.miningTotalTicks = UmbralWallSiegeLogic.computeBreakTicks(
                destroySpeed,
                hardMaterial,
                mobBreakSpeedMultiplier,
                hasteTier,
                EarthlingServerConfig.getUmbralWallBreachSpeedMultiplier()
        );
        this.lastCrackStage = 0;
        sl.destroyBlockProgress(mob.getId(), this.miningPos, 0);
    }

    private boolean tickMining(ServerLevel sl, LivingEntity target, int hasteTier) {
        if (miningPos == null || !sl.isLoaded(miningPos)) {
            resetMining(sl);
            return false;
        }
        BlockState state = sl.getBlockState(miningPos);
        if (!isBreakableSiegeBlock(sl, miningPos)
                || mob.distanceToSqr(Vec3.atCenterOf(miningPos)) > 3.6D * 3.6D) {
            resetMining(sl);
            return false;
        }

        // Abort mining if target became directly reachable without breaking
        if (mob.hasLineOfSight(target) && mob.distanceToSqr(target) <= 2.8D * 2.8D) {
            resetMining(sl);
            return false;
        }

        mob.getNavigation().stop();
        mob.getLookControl().setLookAt(
                miningPos.getX() + 0.5D,
                miningPos.getY() + 0.5D,
                miningPos.getZ() + 0.5D
        );

        miningProgressTicks++;
        if (miningProgressTicks % 10 == 1) {
            mob.swing(InteractionHand.MAIN_HAND);
            SoundType soundType = state.getSoundType(sl, miningPos, mob);
            sl.playSound(null, miningPos, soundType.getHitSound(), SoundSource.BLOCKS, 0.7F, 0.85F);
            sl.sendParticles(
                    new BlockParticleOption(ParticleTypes.BLOCK, state),
                    miningPos.getX() + 0.5D, miningPos.getY() + 0.5D, miningPos.getZ() + 0.5D,
                    4, 0.25D, 0.25D, 0.25D, 0.03D
            );
        }

        int stage = UmbralWallSiegeLogic.computeCrackStage(miningProgressTicks, miningTotalTicks);
        if (stage != lastCrackStage) {
            lastCrackStage = stage;
            sl.destroyBlockProgress(mob.getId(), miningPos, stage);
        }

        if (miningProgressTicks >= miningTotalTicks) {
            BlockPos broken = miningPos;
            resetMining(sl);
            sl.destroyBlock(broken, true, mob);
            mob.swing(InteractionHand.MAIN_HAND);
            stallTicks = 0;

            // Chain immediately to the remaining block in the same column if still blocked
            BlockPos nextInCol = findNextColumnBlock(sl, broken);
            if (nextInCol != null) {
                startMining(sl, nextInCol, hasteTier);
            }
        }
        return true;
    }

    @Nullable
    private BlockPos findNextColumnBlock(ServerLevel sl, BlockPos justBroken) {
        BlockPos below = justBroken.below();
        if (below.getY() >= mob.blockPosition().getY() && isBreakableSiegeBlock(sl, below)) {
            return below;
        }
        BlockPos above = justBroken.above();
        if (above.getY() < mob.blockPosition().getY() + clearanceHeight && isBreakableSiegeBlock(sl, above)) {
            return above;
        }
        return null;
    }

    private void resetMining(@Nullable ServerLevel sl) {
        if (sl != null && miningPos != null) {
            sl.destroyBlockProgress(mob.getId(), miningPos, -1);
        }
        miningPos = null;
        miningProgressTicks = 0;
        miningTotalTicks = 0;
        lastCrackStage = -1;
    }

    /**
     * Returns true if the block may be mined through with effort during a wall siege,
     * protecting Totems, Bright Torches, containers/workstations, unbreakables, and obsidian.
     */
    public static boolean isBreakableSiegeBlock(ServerLevel sl, BlockPos pos) {
        if (sl == null || pos == null || !sl.isLoaded(pos)) return false;
        BlockState state = sl.getBlockState(pos);
        if (state.isAir() || state.canBeReplaced() || !state.blocksMotion()) return false;
        return !isProtectedFromSiege(sl, pos, state);
    }

    public static boolean isProtectedFromSiege(ServerLevel sl, BlockPos pos, BlockState state) {
        if (state.getDestroySpeed(sl, pos) < 0.0F) return true;
        if (!state.getFluidState().isEmpty()) return true;
        if (state.hasBlockEntity() || sl.getBlockEntity(pos) != null) return true;
        if (state.is(Blocks.OBSIDIAN)
                || state.is(Blocks.CRYING_OBSIDIAN)
                || state.is(Blocks.REINFORCED_DEEPSLATE)
                || state.is(Blocks.ANCIENT_DEBRIS)) {
            return true;
        }
        return state.is(ModBlocks.UMBRAL_SIEGE_STAIR.get())
                || state.is(ModBlocks.EARTHEN_PILLAR.get());
    }

    private void dispatchNonSpammableAlert(ServerLevel sl, LivingEntity target, SiegeMode mode, BlockPos atPos) {
        ServerPlayer recipient = resolveAlertRecipient(sl, target);
        if (recipient == null) return;

        long cooldown = EarthlingServerConfig.getUmbralWallSiegeAlertCooldownTicks();
        if (!ALERT_TRACKER.tryConsumeAlert(recipient.getUUID(), sl.getGameTime(), cooldown)) {
            return;
        }

        String mobName = mob.getDisplayName().getString();
        String key = (mode == SiegeMode.BUILD_STAIR)
                ? "alert.hearthling.umbral_stair_siege"
                : "alert.hearthling.umbral_wall_breach";
        Component msg = Component.translatable(key, mobName, atPos.getX(), atPos.getY(), atPos.getZ());
        PacketDistributor.sendToPlayer(recipient, new S2CEarthlingAlertPacket(msg, true));
        sl.playSound(null, recipient.blockPosition(), SoundEvents.NOTE_BLOCK_BASS.value(), SoundSource.HOSTILE, 0.55F, 0.7F);
    }

    @Nullable
    private ServerPlayer resolveAlertRecipient(ServerLevel sl, LivingEntity target) {
        if (target instanceof ServerPlayer sp && !sp.isSpectator()) {
            return sp;
        }
        if (target instanceof EarthlingEntity earthling && earthling.getOwnerUuid() != null) {
            ServerPlayer owner = sl.getServer().getPlayerList().getPlayer(earthling.getOwnerUuid());
            if (owner != null && owner.level() == sl) {
                return owner;
            }
        }
        if (sl.getNearestPlayer(mob, 48.0D) instanceof ServerPlayer nearest && !nearest.isSpectator()) {
            return nearest;
        }
        return null;
    }
}

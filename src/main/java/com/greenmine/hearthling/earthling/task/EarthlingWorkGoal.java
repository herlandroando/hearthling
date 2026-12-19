package com.greenmine.hearthling.earthling.task;

import com.greenmine.hearthling.block.MineShaftGateBlock;
import com.greenmine.hearthling.block.entity.WorkStationBlockEntity;
import com.greenmine.hearthling.config.EarthlingServerConfig;
import com.greenmine.hearthling.earthling.EarthlingActionAnim;
import com.greenmine.hearthling.earthling.mobility.MineRopeRailMath;
import com.greenmine.hearthling.earthling.sim.StationCopperBoostService;
import com.greenmine.hearthling.entity.EarthlingEntity;
import com.greenmine.hearthling.entity.EarthlingInventory;
import com.greenmine.hearthling.entity.EarthlingMood;
import com.greenmine.hearthling.entity.EarthlingVoiceController;
import com.greenmine.hearthling.item.RuneStoneItem;
import com.greenmine.hearthling.settlement.BrightAuraService;
import com.greenmine.hearthling.settlement.MineShaftGateRecord;
import com.greenmine.hearthling.settlement.MineShaftRopeService;
import com.greenmine.hearthling.settlement.PlayerSettlement;
import com.greenmine.hearthling.settlement.SettlementSavedData;
import com.greenmine.hearthling.settlement.StationCopperBoostLogic;
import com.greenmine.hearthling.settlement.WorkArea;
import com.greenmine.hearthling.settlement.WorkAreaType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * AI Goal executing Mine, Make a Way, Make a Stair, and Build plans step-by-step.
 */
public final class EarthlingWorkGoal extends Goal {
    public static final double WORK_REACH = 4.25;
    public static final double WORK_REACH_SQ = WORK_REACH * WORK_REACH;
    public static final double STAND_REACH = 3.75;
    public static final double STAND_REACH_SQ = STAND_REACH * STAND_REACH;
    public static final double GRAPPLE_REACH = 4.5;
    public static final double GRAPPLE_REACH_SQ = GRAPPLE_REACH * GRAPPLE_REACH;
    public static final double DEFAULT_EYE_HEIGHT = 1.462;

    private final EarthlingEntity earthling;
    private final List<PlanStep> planQueue = new ArrayList<>();
    private int planCursor = 0;
    private int activeBlockId = -1;
    private float breakProgress = 0.0f;
    private BlockPos breakingPos = null;
    private int swingTick = 0;
    private int scanCooldown = 0;
    private int emptyScanStreak = 0;
    private int areaScanCenterCursor = 0;
    private int repathCooldown = 0;
    private int liftProbeCooldown = 0;
    private int lastQuarryPrioritizedCursor = -1;
    private int lastQuarryPrioritizedSize = -1;
    private BlockPos verifiedDestPos = null;
    private int verifiedDestAge = 0;
    private Set<Block> cachedXrayMatcher = null;
    private List<String> cachedXrayRules = List.of();
    private HarvestFilterMatcher cachedHarvestMatcher = null;
    private List<String> cachedHarvestRules = List.of();
    private final Map<BlockPos, Long> blacklistedPositions = new HashMap<>();
    private final Map<BlockPos, Integer> deferredStepCounts = new HashMap<>();
    private BlockPos trackedStepPos = null;
    private double trackedBestDistSq = Double.MAX_VALUE;
    private int stepStallTicks = 0;
    private BlockPos lastRecoveredStepPos = null;
    private BlockPos cachedNavTarget = null;
    private BlockPos cachedNavForStepPos = null;
    private boolean executingAccessWay = false;
    private boolean roamingAwayFromGate = false;
    private boolean returningToGate = false;
    private boolean fallbackFollowOwner = false;
    private int gateUnreachableStreak = 0;
    private BlockPos returnProgressPos = null;
    private int returnStallTicks = 0;
    private int fallbackRetryCooldown = 0;
    private int fallbackFollowCycles = 0;
    private int shaftApproachStallCount = 0;
    private long lastDrillEmptyBubbleTick = -400L;

    public EarthlingWorkGoal(EarthlingEntity earthling) {
        this.earthling = earthling;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    public void invalidatePlan() {
        clearQueueForReplan();
        roamingAwayFromGate = false;
        returningToGate = false;
        fallbackFollowOwner = false;
        gateUnreachableStreak = 0;
        returnProgressPos = null;
        returnStallTicks = 0;
        fallbackRetryCooldown = 0;
        fallbackFollowCycles = 0;
        shaftApproachStallCount = 0;
        emptyScanStreak = 0;
        areaScanCenterCursor = 0;
        liftProbeCooldown = 0;
    }

    private void clearQueueForReplan() {
        planQueue.clear();
        planCursor = 0;
        executingAccessWay = false;
        lastRecoveredStepPos = null;
        deferredStepCounts.clear();
        resetBreaking();
        resetStallTracking();
        scanCooldown = 0;
        lastQuarryPrioritizedCursor = -1;
        lastQuarryPrioritizedSize = -1;
    }

    private void resetStallTracking() {
        trackedStepPos = null;
        trackedBestDistSq = Double.MAX_VALUE;
        stepStallTicks = 0;
        cachedNavTarget = null;
        cachedNavForStepPos = null;
    }

    @Override
    public boolean canUse() {
        TaskSettings settings = earthling.getTaskSettings();
        return settings.isTaskRunning()
                && settings.getMode() != EarthlingTaskMode.IDLE_FOLLOW
                && !settings.getMode().isBaseAutomationMode();
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public void stop() {
        resetBreaking();
        earthling.getNavigation().stop();
        if (earthling.level() instanceof ServerLevel sl) {
            earthling.getLiftController().releaseAndCleanup(sl);
            earthling.getRopeTravelController().releaseAndCleanup(sl);
        }
    }

    @Override
    public void tick() {
        if (!(earthling.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        TaskSettings settings = earthling.getTaskSettings();
        if (!settings.isTaskRunning() || settings.getMode() == EarthlingTaskMode.IDLE_FOLLOW) {
            earthling.setWorkState(EarthlingWorkState.IDLE);
            return;
        }
        if (earthling.getRopeTravelController().isControllingMovement()) {
            setWorkingOrScaredState();
            return;
        }

        // 1. Pause if exhausted (mood == 0)
        if (EarthlingMood.isExhausted(earthling.getMood())) {
            earthling.setWorkState(EarthlingWorkState.PAUSED_LOW_MOOD);
            earthling.notifyOwnerThrottled("msg.hearthling.alert.low_mood", EarthlingWorkState.PAUSED_LOW_MOOD);
            earthling.trySpeak(EarthlingVoiceController.VoiceCategory.LOW_MOOD);
            earthling.getNavigation().stop();
            return;
        }

        MineShaftGateRecord activeGate = earthling.resolveCurrentMineGate(serverLevel);
        if (activeGate != null) {
            if ((returningToGate || fallbackFollowOwner)
                    && !isOutsideActiveGateZone(activeGate)
                    && !earthling.isScared()) {
                returningToGate = false;
                fallbackFollowOwner = false;
                roamingAwayFromGate = false;
                gateUnreachableStreak = 0;
                returnProgressPos = null;
                returnStallTicks = 0;
                clearQueueForReplan();
            }
            if (earthling.isScared()) {
                earthling.setWorkState(EarthlingWorkState.PAUSED_LOW_MOOD);
                earthling.notifyOwnerThrottled("msg.hearthling.alert.scared", EarthlingWorkState.PAUSED_LOW_MOOD);
                if (!returningToGate && !fallbackFollowOwner) {
                    roamingAwayFromGate = false;
                    returningToGate = true;
                    returnProgressPos = null;
                    returnStallTicks = 0;
                    clearQueueForReplan();
                }
            }
            if (fallbackFollowOwner) {
                tickFallbackFollowOwner(serverLevel, settings, activeGate);
                return;
            }
            if (returningToGate && planQueue.isEmpty()) {
                tickReturningToGate(serverLevel, settings, activeGate);
                return;
            }
        }

        // 3. Populate plan if empty, or complete once the active batch finishes
        if (planQueue.isEmpty()) {
            if (!buildNextPlanBatch(serverLevel, settings)) {
                return;
            }
        } else if (planCursor >= planQueue.size()) {
            handleBatchCompleted(serverLevel, settings);
            return;
        }

        // Skip steps that are already satisfied in the world
        while (planCursor < planQueue.size()) {
            PlanStep step = planQueue.get(planCursor);
            if (!isStepAlreadySatisfied(serverLevel, step)) {
                break;
            }
            planCursor++;
        }

        if (planCursor >= planQueue.size()) {
            handleBatchCompleted(serverLevel, settings);
            return;
        }

        if (isQuarryBox(settings) && !executingAccessWay && breakingPos == null
                && (planCursor != lastQuarryPrioritizedCursor || planQueue.size() != lastQuarryPrioritizedSize)) {
            prioritizeNearestQuarryStep(serverLevel);
            lastQuarryPrioritizedCursor = planCursor;
            lastQuarryPrioritizedSize = planQueue.size();
        }

        PlanStep step = planQueue.get(planCursor);
        BlockPos target = step.pos();

        // 4. Move within reach of the target block (walk first, use Golem Lift only for open-air ledges or stuck paths)
        Vec3 targetCenter = Vec3.atCenterOf(target);
        earthling.getLookControl().setLookAt(targetCenter.x, targetCenter.y, targetCenter.z);
        if (earthling.getLiftController().isHangingOnVine()) {
            earthling.getLiftController().updateHoldTarget(targetCenter);
        }
        double distSq = computeWorkDistSq(targetCenter);
        double activeReachSq = earthling.getLiftController().isHangingOnVine() ? GRAPPLE_REACH_SQ : WORK_REACH_SQ;
        if (distSq > activeReachSq) {
            setWorkingOrScaredState();
            if (!target.equals(trackedStepPos)) {
                trackedStepPos = target.immutable();
                trackedBestDistSq = distSq;
                stepStallTicks = 0;
                repathCooldown = 0;
                liftProbeCooldown = 0;
            } else if (distSq < trackedBestDistSq - 0.15) {
                trackedBestDistSq = distSq;
                stepStallTicks = 0;
            } else if (!earthling.getLiftController().isControllingMovement()) {
                stepStallTicks++;
                if (earthling.getNavigation().isDone() && stepStallTicks < 20 && repathCooldown > 6) {
                    repathCooldown = 6;
                }
                int liftTriggerTick = (settings.getMode() == EarthlingTaskMode.BUILD && targetCenter.y - earthling.getY() >= 1.8)
                        ? 15 : 22;
                if (stepStallTicks == liftTriggerTick) {
                    repathCooldown = 0;
                    if (shouldAllowLiftForStep(settings, targetCenter)) {
                        earthling.getLiftController().tryLiftToward(serverLevel, targetCenter, true);
                    }
                } else if (stepStallTicks >= 45) {
                    if (settings.getMode() == EarthlingTaskMode.BUILD) {
                        if (shouldAllowLiftForStep(settings, targetCenter)
                                && earthling.getLiftController().tryLiftToward(serverLevel, targetCenter, true)) {
                            resetStallTracking();
                            return;
                        }
                        if (!target.equals(lastRecoveredStepPos)) {
                            lastRecoveredStepPos = target.immutable();
                            MiningPathfinder.WorldView worldView = MiningPathfinder.WorldView.fromLevel(serverLevel, earthling.getLinkedChestPos());
                            MiningPathfinder.PathResult buildPath = MiningPathfinder.findPathSteps(
                                    worldView, earthling.blockPosition(), target, false, 700);
                            if (buildPath.found() && buildPath.steps().isEmpty()
                                    && buildPath.arrivalPos() != null && !buildPath.arrivalPos().equals(earthling.blockPosition())) {
                                earthling.getNavigation().moveTo(
                                        buildPath.arrivalPos().getX() + 0.5,
                                        buildPath.arrivalPos().getY(),
                                        buildPath.arrivalPos().getZ() + 0.5,
                                        1.05);
                                cachedNavTarget = buildPath.arrivalPos().immutable();
                                cachedNavForStepPos = target.immutable();
                                stepStallTicks = 0;
                                repathCooldown = 10;
                                return;
                            }
                        }
                        int deferCount = deferredStepCounts.getOrDefault(target, 0);
                        if (deferCount < 3) {
                            deferredStepCounts.put(target.immutable(), deferCount + 1);
                            PlanStep deferred = planQueue.remove(planCursor);
                            planQueue.add(deferred);
                            lastRecoveredStepPos = null;
                            resetStallTracking();
                            return;
                        }
                        planCursor++;
                        resetStallTracking();
                        return;
                    }
                    if (!target.equals(lastRecoveredStepPos)) {
                        lastRecoveredStepPos = target.immutable();
                        MiningPathfinder.WorldView worldView = buildWorldViewForGoal(serverLevel);
                        MiningPathfinder.PathResult recovery = MiningPathfinder.findPathSteps(
                                worldView,
                                earthling.blockPosition(),
                                target,
                                false,
                                900
                        );
                        if (!recovery.found() && (!isQuarryBox(settings) || deferredStepCounts.containsKey(target))) {
                            recovery = MiningPathfinder.findPathSteps(
                                    worldView,
                                    earthling.blockPosition(),
                                    target,
                                    true,
                                    900
                            );
                        }
                        if (recovery.found()) {
                            if (!recovery.steps().isEmpty()) {
                                planQueue.addAll(planCursor, recovery.steps());
                                resetStallTracking();
                                return;
                            }
                            if (recovery.arrivalPos() != null && !recovery.arrivalPos().equals(earthling.blockPosition())) {
                                earthling.getNavigation().moveTo(
                                        recovery.arrivalPos().getX() + 0.5,
                                        recovery.arrivalPos().getY(),
                                        recovery.arrivalPos().getZ() + 0.5,
                                        1.05
                                );
                                cachedNavTarget = recovery.arrivalPos().immutable();
                                cachedNavForStepPos = target.immutable();
                                stepStallTicks = 0;
                                repathCooldown = 10;
                                return;
                            }
                        }
                    }
                    if (isContinuousAreaMine(settings) || earthling.resolveCurrentMineGate(serverLevel) != null) {
                        earthling.triggerActionAnim(EarthlingActionAnim.CONFUSED, ItemStack.EMPTY);
                        blacklistCurrentTarget(serverLevel, target);
                        if (returningToGate) {
                            enterFallbackFollowOwner(serverLevel);
                            return;
                        }
                        if (!roamingAwayFromGate
                                && isOutsideActiveGateZone(earthling.resolveCurrentMineGate(serverLevel))) {
                            gateUnreachableStreak++;
                        }
                        clearQueueForReplan();
                        return;
                    }
                    earthling.triggerActionAnim(EarthlingActionAnim.CONFUSED, ItemStack.EMPTY);
                    planCursor++;
                    resetStallTracking();
                    return;
                }
            }

            if (earthling.getLiftController().isControllingMovement()) {
                return;
            }
            boolean needsNavTargetRefresh = cachedNavTarget == null
                    || !target.equals(cachedNavForStepPos)
                    || (repathCooldown <= 0 && (!isStandableSpot(serverLevel, cachedNavTarget)
                            || earthling.getNavigation().isStuck()
                            || (earthling.getNavigation().isDone() && stepStallTicks >= 10)));
            if (needsNavTargetRefresh) {
                cachedNavTarget = findBestStandingPosNear(serverLevel, target, step.action() == PlanStep.ActionType.BREAK);
                cachedNavForStepPos = target.immutable();
            }
            BlockPos navTarget = cachedNavTarget;
            if (liftProbeCooldown > 0) {
                liftProbeCooldown--;
            }
            double dy = targetCenter.y - earthling.getY();
            if (dy >= 2.0
                    && liftProbeCooldown <= 0
                    && shouldAllowLiftForStep(settings, targetCenter)
                    && (MiningTaskPlanner.isReachableViaOpenCaveAir(serverLevel, earthling.blockPosition(), target)
                        || (settings.getMode() == EarthlingTaskMode.BUILD && dy >= 3.2))) {
                if (earthling.getLiftController().tryLiftToward(serverLevel, targetCenter, true)) {
                    return;
                }
                liftProbeCooldown = 8;
            }
            if (earthling.isInWater()) {
                Vec3 swimTarget = Vec3.atCenterOf(navTarget);
                Vec3 delta = swimTarget.subtract(earthling.position());
                double horiz = Math.hypot(delta.x, delta.z);
                if (horiz > 0.2 && earthling.getDeltaMovement().horizontalDistanceSqr() < 0.015) {
                    double vy = Math.max(-0.08, Math.min(0.14, delta.y * 0.12));
                    earthling.setDeltaMovement(earthling.getDeltaMovement().add(
                            (delta.x / horiz) * 0.06,
                            vy,
                            (delta.z / horiz) * 0.06
                    ));
                    earthling.hasImpulse = true;
                }
            }
            if (--repathCooldown <= 0) {
                repathCooldown = 10;
                MineShaftGateRecord ropeGate = earthling.resolveCurrentMineGate(serverLevel);
                if (ropeGate != null && ropeGate.isRopeShaft()
                        && earthling.getRopeTravelController().tryStartRopeTravel(serverLevel, ropeGate, navTarget)) {
                    return;
                }
                BlockPos moveGoal = navTarget;
                BlockPos curSelf = earthling.blockPosition();
                if (navTarget.distSqr(curSelf) > 20.0 * 20.0) {
                    BlockPos hopRaw = RoamingMinePlanner.hopWaypoint(curSelf, navTarget, 20);
                    moveGoal = findBestStandingPosNear(serverLevel, hopRaw, true);
                }
                boolean moved = earthling.getNavigation().moveTo(moveGoal.getX() + 0.5, moveGoal.getY(), moveGoal.getZ() + 0.5, 1.05);
                Path navPath = earthling.getNavigation().getPath();
                boolean blocked = !moved
                        || earthling.getNavigation().isStuck()
                        || (navPath != null && !navPath.canReach() && earthling.getNavigation().isDone());
                if (blocked) {
                    if (shouldAllowLiftForStep(settings, targetCenter)) {
                        earthling.getLiftController().tryLiftToward(serverLevel, targetCenter, true);
                    } else {
                        earthling.getLiftController().tryVaultFenceToward(serverLevel, targetCenter);
                    }
                }
            }
            if (earthling.getNavigation().isDone() && !navTarget.equals(selfPosIfAtCenter(navTarget))) {
                double dxNav = (navTarget.getX() + 0.5) - earthling.getX();
                double dzNav = (navTarget.getZ() + 0.5) - earthling.getZ();
                double dyNav = Math.abs(navTarget.getY() - earthling.getY());
                double hDistNavSq = dxNav * dxNav + dzNav * dzNav;
                if (hDistNavSq > 0.06 && hDistNavSq <= 1.6 * 1.6 && dyNav <= 0.65 && isStandableSpot(serverLevel, navTarget)) {
                    earthling.getMoveControl().setWantedPosition(navTarget.getX() + 0.5, navTarget.getY(), navTarget.getZ() + 0.5, 1.05);
                }
            }
            return;
        }
        resetStallTracking();
        if (!earthling.getLiftController().isControllingMovement()) {
            earthling.getNavigation().stop();
        }

        // 5. Execute step
        switch (step.action()) {
            case BREAK -> {
                if ((settings.getMode() == EarthlingTaskMode.MINE || executingAccessWay)
                        && (!isQuarryBox(settings) || executingAccessWay)) {
                    BlockPos occluding = resolveOccludingBlock(serverLevel, target);
                    if (occluding != null) {
                        planQueue.add(planCursor, PlanStep.breakBlock(occluding));
                        resetBreaking();
                        resetStallTracking();
                        return;
                    }
                }
                executeBreakStep(serverLevel, settings, target, true);
            }
            case PLACE_SOLID -> executePlaceSolid(serverLevel, settings, target);
            case PLACE_TORCH -> executePlaceTorch(serverLevel, target);
            case PLACE_STAIR -> executePlaceStair(serverLevel, settings, step);
            case PLACE_BUILDING_BLOCK -> executePlaceBuilding(serverLevel, settings, step);
        }
    }

    private boolean buildNextPlanBatch(ServerLevel level, TaskSettings settings) {
        MineShaftGateRecord activeGate = earthling.resolveCurrentMineGate(level);
        if (scanCooldown > 0) {
            scanCooldown--;
            return false;
        }
        pruneBlacklist(level.getGameTime());
        deferredStepCounts.clear();
        planQueue.clear();
        planCursor = 0;
        executingAccessWay = false;
        resetStallTracking();
        BlockPos origin = earthling.getWorkOrigin();
        Direction dir = earthling.getWorkDirection();

        if (activeGate != null) {
            return buildMineGatePlanBatch(level, settings, activeGate);
        }

        switch (settings.getMode()) {
            case MAKE_WAY -> planQueue.addAll(WayTaskPlanner.plan(origin, dir, settings));
            case MAKE_STAIR -> planQueue.addAll(StairTaskPlanner.plan(origin, dir, settings));
            case BUILD -> planQueue.addAll(BuildingTaskPlanner.plan(origin, dir, settings));
            case MINE -> {
                // Mining strictly requires a placed and assigned Mine Shaft Gate (prevents random cracks in bases/farms/barns)
                settings.setTaskRunning(false);
                earthling.syncTaskSettings();
                earthling.setWorkState(EarthlingWorkState.IDLE);
                earthling.notifyOwnerThrottled("msg.hearthling.alert.need_mine_gate", EarthlingWorkState.IDLE);
                return false;
            }
            case IDLE_FOLLOW -> {
                return false;
            }
        }
        return !planQueue.isEmpty();
    }

    private MiningPathfinder.WorldView buildWorldViewForGoal(ServerLevel level) {
        MineShaftGateRecord gate = earthling.resolveCurrentMineGate(level);
        if (gate == null) {
            return MiningPathfinder.WorldView.fromLevel(level, earthling.getLinkedChestPos());
        }
        PlayerSettlement settlement = earthling.resolveOwnerSettlement(level);
        String dim = level.dimension().location().toString();
        boolean gateLess = roamingAwayFromGate || returningToGate || isOutsideActiveGateZone(gate);
        MineSafetyRules.Context ctx = MineSafetyRules.Context.fromSettlement(
                settlement, dim, gate, earthling.getLinkedChestPos(), gateLess);
        if (returningToGate) {
            return MiningPathfinder.WorldView.fromLevelForMineGate(
                    level, earthling.getLinkedChestPos(), ctx, null, null, List.of());
        }
        java.util.List<BrightAuraService.MobileAuraSource> mobileAuras =
                BrightAuraService.collectMobileAuraSources(level.getServer(), earthling.getOwnerUuid());
        boolean hasMobileTorch = earthling.getEarthlingInventory().hasLitBrightTorch();
        return MiningPathfinder.WorldView.fromLevelForMineGate(
                level, earthling.getLinkedChestPos(), ctx, settlement, dim, mobileAuras, hasMobileTorch);
    }

    private boolean buildMineGatePlanBatch(ServerLevel level, TaskSettings settings, MineShaftGateRecord gate) {
        BlockPos gatePos = gate.getGatePos();
        if (level.isLoaded(gatePos) && !(level.getBlockState(gatePos).getBlock() instanceof MineShaftGateBlock)) {
            settings.setTaskRunning(false);
            earthling.syncTaskSettings();
            earthling.setWorkState(EarthlingWorkState.IDLE);
            earthling.notifyOwnerThrottled("msg.hearthling.alert.need_mine_gate", EarthlingWorkState.IDLE);
            return false;
        }

        BlockPos selfPos = earthling.blockPosition();
        boolean outsideZone = isOutsideActiveGateZone(gate);
        if (roamingAwayFromGate || outsideZone || gateUnreachableStreak >= 2) {
            if (gate.getMineMode() == MineShaftGateRecord.GateMineMode.ORE_TO_BOTTOM && !earthling.isScared()) {
                roamingAwayFromGate = true;
                if (buildRoamingPlanBatch(level, settings, gate)) {
                    return true;
                }
                if (!outsideZone) {
                    roamingAwayFromGate = false;
                    returningToGate = false;
                    gateUnreachableStreak = 0;
                    scanCooldown = 40;
                    return false;
                }
                return !planQueue.isEmpty();
            }
            if (!outsideZone && !earthling.isScared()) {
                roamingAwayFromGate = false;
                returningToGate = false;
                gateUnreachableStreak = 0;
                scanCooldown = 40;
                return false;
            }
            roamingAwayFromGate = false;
            returningToGate = true;
            returnProgressPos = null;
            returnStallTicks = 0;
            tickReturningToGate(level, settings, gate);
            return !planQueue.isEmpty();
        }

        PlayerSettlement settlement = earthling.resolveOwnerSettlement(level);
        String dim = level.dimension().location().toString();
        java.util.List<BrightAuraService.MobileAuraSource> mobileAuras =
                BrightAuraService.collectMobileAuraSources(level.getServer(), earthling.getOwnerUuid());

        // Miners assigned to a Mine Shaft Gate must carry a lit Bright Torch (or pull/recharge one from chest)
        ServerLevel chestLevel = earthling.resolveLinkedChestLevel(level.getServer());
        BlockPos chestPos = earthling.getLinkedChestPos();
        if (!earthling.getEarthlingInventory().ensureLitBrightTorch(chestLevel, chestPos)) {
            earthling.getNavigation().stop();
            if (earthling.isScared()) {
                boolean gateLit = settlement != null
                        && BrightAuraService.isInsideBrightAura(settlement, dim, gatePos, mobileAuras);
                if (!gateLit || !isOutsideActiveGateZone(gate)) {
                    enterFallbackFollowOwner(level);
                } else {
                    roamingAwayFromGate = false;
                    returningToGate = true;
                    returnProgressPos = null;
                    returnStallTicks = 0;
                    tickReturningToGate(level, settings, gate);
                }
                return !planQueue.isEmpty();
            }
            earthling.setWorkState(EarthlingWorkState.PAUSED_NO_TOOL);
            earthling.notifyOwnerThrottled("msg.hearthling.alert.need_bright_torch", EarthlingWorkState.PAUSED_NO_TOOL);
            if (!earthling.hasActiveSpeechBubble()) {
                earthling.showSpeechBubble("Need Bright Torch!", EarthlingEntity.SpeechStyle.SCARED_BLUE, 60);
            }
            scanCooldown = 40;
            return false;
        }

        MineSafetyRules.Context safetyContext = MineSafetyRules.Context.fromSettlement(
                settlement, dim, gate, chestPos);
        boolean hasMobileTorch = true; // ensureLitBrightTorch succeeded above
        MiningPathfinder.WorldView worldView = MiningPathfinder.WorldView.fromLevelForMineGate(
                level, chestPos, safetyContext, settlement, dim, mobileAuras, hasMobileTorch);

        // Surface approach first: walk cleanly to the Mine Shaft Gate entrance without breaking any surface blocks
        if (selfPos.getY() >= gatePos.getY() && !gate.isInGateMouthXZ(selfPos) && selfPos.distSqr(gatePos) > 9.0) {
            BlockPos entryPos = WorkAreaAccessPlanner.getGateSurfaceEntryPos(worldView, gatePos, gate.getDescentDirection());
            if (entryPos != null) {
                setWorkingOrScaredState();
                BlockPos hopPos = RoamingMinePlanner.hopWaypoint(selfPos, entryPos, RoamingMinePlanner.MAX_HOP);
                earthling.getLookControl().setLookAt(hopPos.getX() + 0.5, hopPos.getY() + 0.5, hopPos.getZ() + 0.5);
                boolean moved = earthling.getNavigation().moveTo(hopPos.getX() + 0.5, hopPos.getY(), hopPos.getZ() + 0.5, 1.05);
                if (updateReturnProgress(selfPos, gatePos, moved)) {
                    if (gate.getMineMode() == MineShaftGateRecord.GateMineMode.ORE_TO_BOTTOM && !earthling.isScared()) {
                        roamingAwayFromGate = true;
                        return buildRoamingPlanBatch(level, settings, gate);
                    }
                    returningToGate = true;
                    returnProgressPos = null;
                    returnStallTicks = 0;
                    tickReturningToGate(level, settings, gate);
                    return !planQueue.isEmpty();
                }
                scanCooldown = 8;
                return false;
            }
        }
        returnProgressPos = null;
        returnStallTicks = 0;

        // 1. Always finish carving the straight 1-3 wide descent (Stair or Rope) down to targetY FIRST
        boolean isRope = gate.isRopeShaft();
        if (isRope) {
            MineShaftRopeService.syncShaftRopes(level, gate);
        }
        List<PlanStep> stairSteps = isRope
                ? WorkAreaAccessPlanner.planGateRopeBatch(
                        worldView, gatePos, gate.getDescentDirection(), gate.getStairWidth(),
                        gate.getTargetY(), settings.isPlaceTorches(), 20)
                : WorkAreaAccessPlanner.planGateStairBatch(
                        worldView, gatePos, gate.getDescentDirection(), gate.getStairWidth(),
                        gate.getTargetY(), settings.isPlaceTorches(), 20);
        if (!stairSteps.isEmpty()) {
            List<PlanStep> filteredStair = new ArrayList<>(stairSteps.size());
            for (PlanStep step : stairSteps) {
                if (blacklistedPositions.containsKey(step.pos())) {
                    break;
                }
                filteredStair.add(step);
            }
            if (!filteredStair.isEmpty()) {
                emptyScanStreak = 0;
                executingAccessWay = true;
                planQueue.addAll(filteredStair);
                return true;
            }
            earthling.setWorkState(EarthlingWorkState.WORKING);
            scanCooldown = Math.min(80, 20 << Math.min(2, emptyScanStreak));
            emptyScanStreak++;
            return false;
        }

        // Check if descent is blocked by a real hazard (lava, protected zone/anchor, or unloaded chunk)
        BlockPos blocker = isRope
                ? WorkAreaAccessPlanner.findFirstGateRopeBlocker(
                        worldView, gatePos, gate.getDescentDirection(), gate.getStairWidth(), gate.getTargetY())
                : WorkAreaAccessPlanner.findFirstGateStairBlocker(
                        worldView, gatePos, gate.getDescentDirection(), gate.getStairWidth(), gate.getTargetY());
        if (blocker != null) {
            if (!worldView.isLava(blocker)
                    && MineSafetyRules.isSafeBreakableBlock(level, blocker, level.getBlockState(blocker))
                    && MineSafetyRules.isBlockedOnlyByProtectedZone(safetyContext, blocker)) {
                pauseForProtectedZone(level, gate);
                scanCooldown = 40;
                return false;
            }
            earthling.setWorkState(EarthlingWorkState.PAUSED_NO_BLOCKS);
            earthling.notifyOwnerThrottled("msg.hearthling.alert.gate_stair_blocked", EarthlingWorkState.PAUSED_NO_BLOCKS);
            if (!earthling.hasActiveSpeechBubble()) {
                earthling.showSpeechBubble(isRope ? "Gate shaft blocked!" : "Gate stair blocked!", EarthlingEntity.SpeechStyle.SCARED_BLUE, 60);
            }
            scanCooldown = Math.min(80, 20 << Math.min(2, emptyScanStreak));
            emptyScanStreak++;
            return false;
        }

        // 2. Staircase is complete down to targetY!
        if (gate.getMineMode() == MineShaftGateRecord.GateMineMode.ORE_TO_BOTTOM) {
            if (!gate.isMineYConfirmed()) {
                earthling.getNavigation().stop();
                earthling.setWorkState(EarthlingWorkState.PAUSED_WAIT_MINE_Y);
                earthling.notifyOwnerThrottled("msg.hearthling.alert.confirm_mine_y", EarthlingWorkState.PAUSED_WAIT_MINE_Y);
                if (!earthling.hasActiveSpeechBubble()) {
                    earthling.showSpeechBubble("Confirm Mine Y range!", EarthlingEntity.SpeechStyle.NORMAL, 60);
                }
                scanCooldown = 40;
                return false;
            }

            Set<Block> matcher = getXrayOreTargets(settings);
            MiningTaskPlanner.BoundedOrePlanResult peek = MiningTaskPlanner.peekNextMineGateOreTarget(
                    level, selfPos, gate, settlement, dim, mobileAuras, safetyContext,
                    matcher, blacklistedPositions.keySet(), chestPos, hasMobileTorch);
            if (!peek.anyOreFound()) {
                if (peek.blockedByProtectedZone() && !gate.isAllowProtectedZones()) {
                    pauseForProtectedZone(level, gate);
                    scanCooldown = 40;
                    return false;
                }
                gateUnreachableStreak = 0;
                shaftApproachStallCount = 0;
                handleMineGateCompleted(settings, gate);
                return false;
            }

            BlockPos peekOre = peek.nearestUnreachableOre();
            if (peekOre != null && shaftApproachStallCount < 8) {
                BlockPos shaftTarget = WorkAreaAccessPlanner.findCarvedShaftStandingPosForY(
                        worldView, gatePos, gate.getDescentDirection(), gate.getStairWidth(),
                        gate.getTargetY(), peekOre.getY(), isRope);
                if (shaftTarget != null) {
                    boolean needShaftTravel = Math.abs(selfPos.getY() - shaftTarget.getY()) >= MineRopeRailMath.MIN_EARTHLING_ROPE_DELTA_Y
                            || (selfPos.getY() >= gatePos.getY() - 1 && shaftTarget.getY() <= gatePos.getY() - 3);
                    if (needShaftTravel) {
                        if (tryTravelAlongCarvedShaft(level, worldView, gate, selfPos, shaftTarget, isRope)) {
                            return !planQueue.isEmpty();
                        }
                    } else {
                        shaftApproachStallCount = 0;
                    }
                }
            }

            MiningTaskPlanner.BoundedOrePlanResult orePlan = MiningTaskPlanner.planNextMineGateOreVein(
                    level, selfPos, gate, settlement, dim, mobileAuras, safetyContext,
                    matcher, blacklistedPositions.keySet(), this::isWalkablePath,
                    chestPos, -1, hasMobileTorch);
            if (!orePlan.steps().isEmpty()) {
                emptyScanStreak = 0;
                shaftApproachStallCount = 0;
                earthling.trySpeak(EarthlingVoiceController.VoiceCategory.ORE_FOUND);
                planQueue.addAll(orePlan.steps());
                return true;
            }
            if (orePlan.anyOreFound() && orePlan.nearestUnreachableOre() != null && emptyScanStreak < 8) {
                long expire = level.getGameTime() + 240L;
                blacklistedPositions.put(orePlan.nearestUnreachableOre().immutable(), expire);
                emptyScanStreak++;
                scanCooldown = 5;
                return false;
            }
            if (orePlan.blockedByProtectedZone() && !gate.isAllowProtectedZones()) {
                pauseForProtectedZone(level, gate);
                scanCooldown = 40;
                return false;
            }
        }

        gateUnreachableStreak = 0;
        handleMineGateCompleted(settings, gate);
        return false;
    }

    private boolean tryTravelAlongCarvedShaft(
            ServerLevel level,
            MiningPathfinder.WorldView worldView,
            MineShaftGateRecord gate,
            BlockPos selfPos,
            BlockPos shaftTarget,
            boolean isRope
    ) {
        BlockPos gatePos = gate.getGatePos();
        if (isRope) {
            MineShaftRopeService.syncShaftRopes(level, gate);
            int maxCarved = MineShaftRopeService.computeMaxContiguousRopeStep(level, gate);
            if (maxCarved < 3) {
                return false;
            }
            if (MineRopeRailMath.isNearRopeAxis(selfPos, gate, 2)) {
                if (earthling.getRopeTravelController().tryStartRopeTravelToY(level, gate, shaftTarget.getY())) {
                    setWorkingOrScaredState();
                    shaftApproachStallCount = 0;
                    scanCooldown = 2;
                    return true;
                }
                setWorkingOrScaredState();
                shaftApproachStallCount++;
                scanCooldown = 4;
                return true;
            }
            BlockPos axisEntry = MineRopeRailMath.getShaftAxisWaypointAtY(gate, selfPos.getY(), maxCarved);
            return moveTowardShaftWaypoint(worldView, selfPos, axisEntry, gatePos);
        }

        if (!MineRopeRailMath.isNearRopeAxis(selfPos, gate, 2)) {
            BlockPos axisEntry = MineRopeRailMath.getShaftAxisWaypointAtY(gate, selfPos.getY(), gate.getTotalDrop());
            return moveTowardShaftWaypoint(worldView, selfPos, axisEntry, gatePos);
        }

        int curStep = MineRopeRailMath.computeTargetStepForY(gate, selfPos.getY(), gate.getTotalDrop());
        int targetStep = MineRopeRailMath.computeTargetStepForY(gate, shaftTarget.getY(), gate.getTotalDrop());
        if (curStep == targetStep) {
            shaftApproachStallCount = 0;
            return false;
        }
        int nextStep = curStep < targetStep
                ? Math.min(targetStep, curStep + 10)
                : Math.max(targetStep, curStep - 10);
        BlockPos hopStepPos = nextStep <= 0
                ? gatePos.relative(gate.getDescentDirection(), 1)
                : gatePos.relative(gate.getDescentDirection(), nextStep).below(nextStep).above(1);
        setWorkingOrScaredState();
        earthling.getLookControl().setLookAt(hopStepPos.getX() + 0.5, hopStepPos.getY() + 0.5, hopStepPos.getZ() + 0.5);
        earthling.getNavigation().moveTo(hopStepPos.getX() + 0.5, hopStepPos.getY(), hopStepPos.getZ() + 0.5, 1.05);
        shaftApproachStallCount++;
        scanCooldown = 10;
        return true;
    }

    private boolean moveTowardShaftWaypoint(
            MiningPathfinder.WorldView worldView,
            BlockPos selfPos,
            BlockPos axisEntry,
            BlockPos gatePos
    ) {
        if (selfPos.distSqr(axisEntry) <= 2.25) {
            shaftApproachStallCount++;
            scanCooldown = 4;
            return true;
        }
        setWorkingOrScaredState();
        if (selfPos.getY() >= gatePos.getY() - 1 || isWalkablePath(axisEntry)) {
            earthling.getLookControl().setLookAt(axisEntry.getX() + 0.5, axisEntry.getY() + 0.5, axisEntry.getZ() + 0.5);
            earthling.getNavigation().moveTo(axisEntry.getX() + 0.5, axisEntry.getY(), axisEntry.getZ() + 0.5, 1.05);
            shaftApproachStallCount++;
            scanCooldown = 8;
            return true;
        }
        MiningPathfinder.PathResult path = MiningPathfinder.findPathSteps(worldView, selfPos, axisEntry, true, 1000);
        if (path.found() && !path.steps().isEmpty()) {
            executingAccessWay = true;
            shaftApproachStallCount = 0;
            planQueue.addAll(path.steps());
            return true;
        }
        earthling.getLookControl().setLookAt(axisEntry.getX() + 0.5, axisEntry.getY() + 0.5, axisEntry.getZ() + 0.5);
        earthling.getNavigation().moveTo(axisEntry.getX() + 0.5, axisEntry.getY(), axisEntry.getZ() + 0.5, 1.05);
        shaftApproachStallCount++;
        scanCooldown = 8;
        return true;
    }

    private boolean isOutsideActiveGateZone(MineShaftGateRecord gate) {
        return gate != null && RoamingMinePlanner.isOutsideGateCorridor(earthling.blockPosition(), gate);
    }

    private void setWorkingOrScaredState() {
        earthling.setWorkState(earthling.isScared()
                ? EarthlingWorkState.PAUSED_LOW_MOOD
                : EarthlingWorkState.WORKING);
    }

    private boolean updateReturnProgress(BlockPos selfPos, BlockPos goalPos, boolean moved) {
        if (returnProgressPos == null) {
            returnProgressPos = selfPos.immutable();
            returnStallTicks = 0;
            return false;
        }
        if (selfPos.distSqr(goalPos) <= returnProgressPos.distSqr(goalPos) - 2.25) {
            returnProgressPos = selfPos.immutable();
            returnStallTicks = 0;
            return false;
        }
        returnStallTicks += moved ? 1 : 2;
        return returnStallTicks >= 12;
    }

    private boolean buildRoamingPlanBatch(ServerLevel level, TaskSettings settings, MineShaftGateRecord gate) {
        BlockPos selfPos = earthling.blockPosition();
        PlayerSettlement settlement = earthling.resolveOwnerSettlement(level);
        String dim = level.dimension().location().toString();
        List<BrightAuraService.MobileAuraSource> mobileAuras =
                BrightAuraService.collectMobileAuraSources(level.getServer(), earthling.getOwnerUuid());
        List<RoamingMinePlanner.Box> auraBoxes = BrightAuraService.collectAuraBoxesNear(
                settlement, dim, selfPos, mobileAuras, 48);
        RoamingMinePlanner.Box scanBounds = RoamingMinePlanner.computeScanBounds(selfPos, auraBoxes);
        if (scanBounds == null) {
            roamingAwayFromGate = false;
            returningToGate = true;
            returnProgressPos = null;
            returnStallTicks = 0;
            if (!earthling.hasActiveSpeechBubble()) {
                earthling.showSpeechBubble("Need Bright Torch!", EarthlingEntity.SpeechStyle.SCARED_BLUE, 60);
            }
            if (earthling.isScared()) {
                earthling.setWorkState(EarthlingWorkState.PAUSED_LOW_MOOD);
                earthling.notifyOwnerThrottled("msg.hearthling.alert.scared", EarthlingWorkState.PAUSED_LOW_MOOD);
            }
            tickReturningToGate(level, settings, gate);
            return !planQueue.isEmpty();
        }

        MineSafetyRules.Context gateLessCtx = MineSafetyRules.Context.fromSettlement(
                settlement, dim, gate, earthling.getLinkedChestPos(), true);
        Set<Block> matcher = getXrayOreTargets(settings);
        MiningTaskPlanner.BoundedOrePlanResult roamingOre = MiningTaskPlanner.planNextRoamingOreVein(
                level, selfPos, scanBounds, settlement, dim, mobileAuras, gateLessCtx,
                matcher, blacklistedPositions.keySet(), this::isWalkablePath, earthling.getLinkedChestPos());
        if (!roamingOre.steps().isEmpty()) {
            emptyScanStreak = 0;
            gateUnreachableStreak = 0;
            executingAccessWay = false;
            earthling.trySpeak(EarthlingVoiceController.VoiceCategory.ORE_FOUND);
            planQueue.addAll(roamingOre.steps());
            return true;
        }
        if (roamingOre.blockedByProtectedZone() && !gate.isAllowProtectedZones()) {
            pauseForProtectedZone(level, gate);
            scanCooldown = 40;
            return false;
        }

        // Keep Earthling underground while ores still remain inside Mine Y instead of returning to surface
        BlockPos gatePos = gate.getGatePos();
        if (!earthling.isScared()
                && selfPos.getY() < gatePos.getY() - 2
                && gate.getMineMode() == MineShaftGateRecord.GateMineMode.ORE_TO_BOTTOM
                && gate.isMineYConfirmed()) {
            boolean hasTorch = earthling.getEarthlingInventory().hasLitBrightTorch();
            MineSafetyRules.Context gateCtx = MineSafetyRules.Context.fromSettlement(
                    settlement, dim, gate, earthling.getLinkedChestPos(), false);
            MiningTaskPlanner.BoundedOrePlanResult remaining = MiningTaskPlanner.peekNextMineGateOreTarget(
                    level, selfPos, gate, settlement, dim, mobileAuras, gateCtx,
                    matcher, blacklistedPositions.keySet(), earthling.getLinkedChestPos(), hasTorch);
            if (remaining.anyOreFound()) {
                roamingAwayFromGate = false;
                returningToGate = false;
                gateUnreachableStreak = 0;
                int maxCarved = gate.isRopeShaft()
                        ? Math.max(1, MineShaftRopeService.computeMaxContiguousRopeStep(level, gate))
                        : gate.getTotalDrop();
                BlockPos axisWaypoint = MineRopeRailMath.getShaftAxisWaypointAtY(gate, selfPos.getY(), maxCarved);
                if (selfPos.distSqr(axisWaypoint) > 4.0) {
                    MiningPathfinder.WorldView gateView = MiningPathfinder.WorldView.fromLevelForMineGate(
                            level, earthling.getLinkedChestPos(), gateLessCtx, settlement, dim, mobileAuras, hasTorch);
                    moveTowardShaftWaypoint(gateView, selfPos, axisWaypoint, gatePos);
                } else {
                    scanCooldown = 2;
                }
                return !planQueue.isEmpty();
            }
        }

        // No lit ores remain nearby: point back toward the Mine Shaft Gate first
        roamingAwayFromGate = false;
        returningToGate = true;
        returnProgressPos = null;
        returnStallTicks = 0;
        tickReturningToGate(level, settings, gate);
        return !planQueue.isEmpty();
    }

    private void tickReturningToGate(ServerLevel level, TaskSettings settings, MineShaftGateRecord gate) {
        BlockPos selfPos = earthling.blockPosition();
        BlockPos gatePos = gate.getGatePos();
        if (!isOutsideActiveGateZone(gate) && !earthling.isScared()) {
            returningToGate = false;
            roamingAwayFromGate = false;
            fallbackFollowOwner = false;
            gateUnreachableStreak = 0;
            returnProgressPos = null;
            returnStallTicks = 0;
            scanCooldown = 0;
            return;
        }

        setWorkingOrScaredState();
        PlayerSettlement settlement = earthling.resolveOwnerSettlement(level);
        String dim = level.dimension().location().toString();
        MineSafetyRules.Context returnCtx = MineSafetyRules.Context.fromSettlement(
                settlement, dim, gate, earthling.getLinkedChestPos(), true);
        MiningPathfinder.WorldView returnView = MiningPathfinder.WorldView.fromLevelForMineGate(
                level, earthling.getLinkedChestPos(), returnCtx, null, null, List.of());

        BlockPos gateTarget = WorkAreaAccessPlanner.getGateSurfaceEntryPos(returnView, gatePos, gate.getDescentDirection());
        if (gateTarget == null) {
            gateTarget = gatePos;
        }
        if (earthling.isScared() && selfPos.distSqr(gateTarget) <= 16.0) {
            List<BrightAuraService.MobileAuraSource> mobileAuras =
                    BrightAuraService.collectMobileAuraSources(level.getServer(), earthling.getOwnerUuid());
            boolean gateLit = settlement != null
                    && BrightAuraService.isInsideBrightAura(settlement, dim, gateTarget, mobileAuras);
            if (!gateLit) {
                enterFallbackFollowOwner(level);
                return;
            }
        }
        earthling.getLookControl().setLookAt(gateTarget.getX() + 0.5, gateTarget.getY() + 0.5, gateTarget.getZ() + 0.5);

        if (returnProgressPos == null) {
            returnProgressPos = selfPos.immutable();
            returnStallTicks = 0;
        } else if (selfPos.distSqr(gatePos) <= returnProgressPos.distSqr(gatePos) - 2.25) {
            returnProgressPos = selfPos.immutable();
            returnStallTicks = 0;
        } else {
            returnStallTicks++;
        }

        BlockPos returnWaypoint = gateTarget;
        if (selfPos.getY() < gatePos.getY() - 2 && !MineRopeRailMath.isNearRopeAxis(selfPos, gate, 2)) {
            int maxCarved = gate.isRopeShaft()
                    ? MineShaftRopeService.computeMaxContiguousRopeStep(level, gate)
                    : gate.getTotalDrop();
            if (maxCarved >= 3) {
                returnWaypoint = MineRopeRailMath.getShaftAxisWaypointAtY(gate, selfPos.getY(), maxCarved);
            }
        }

        BlockPos walkHop = RoamingMinePlanner.hopWaypoint(selfPos, returnWaypoint, RoamingMinePlanner.MAX_HOP);
        boolean refreshNav = cachedNavTarget == null
                || !walkHop.equals(cachedNavForStepPos)
                || (repathCooldown <= 0 && (!isStandableSpot(level, cachedNavTarget)
                        || earthling.getNavigation().isStuck()
                        || (earthling.getNavigation().isDone() && returnStallTicks >= 10)));
        if (refreshNav) {
            cachedNavTarget = findBestStandingPosNear(level, walkHop, true);
            cachedNavForStepPos = walkHop.immutable();
        }
        BlockPos navTarget = cachedNavTarget;

        boolean navBlocked = navTarget.equals(selfPos) && walkHop.distSqr(selfPos) > 4.0;
        if (!earthling.getLiftController().isControllingMovement()
                && !earthling.getRopeTravelController().isControllingMovement()
                && --repathCooldown <= 0) {
            repathCooldown = 10;
            if (gate.isRopeShaft()
                    && earthling.getRopeTravelController().tryStartRopeTravel(level, gate, gateTarget)) {
                return;
            }
            if (!navBlocked) {
                boolean moved = earthling.getNavigation().moveTo(
                        navTarget.getX() + 0.5, navTarget.getY(), navTarget.getZ() + 0.5, 1.05);
                Path navPath = earthling.getNavigation().getPath();
                navBlocked = !moved
                        || earthling.getNavigation().isStuck()
                        || (navPath != null && !navPath.canReach() && earthling.getNavigation().isDone());
            }
            if (navBlocked) {
                if (!earthling.getLiftController().tryLiftToward(level, Vec3.atCenterOf(walkHop), true)) {
                    earthling.getLiftController().tryVaultFenceToward(level, Vec3.atCenterOf(walkHop));
                }
            }
        }

        boolean shouldTryDig = isOutsideActiveGateZone(gate)
                && (returnStallTicks >= 25 || (navBlocked && returnStallTicks >= 8));
        if (shouldTryDig && returnStallTicks < 95) {
            BlockPos digHop = RoamingMinePlanner.hopWaypoint(selfPos, returnWaypoint, RoamingMinePlanner.MAX_DIG_HOP);
            MiningPathfinder.PathResult tunnel = MiningPathfinder.findPathSteps(
                    returnView, selfPos, digHop, true, 800);
            List<PlanStep> candidateSteps = tunnel.found()
                    ? tunnel.steps()
                    : WorkAreaAccessPlanner.planReturnTunnelSegment(returnView, selfPos, digHop, 10);
            List<PlanStep> filtered = filterReturnSteps(level, candidateSteps);
            if (!filtered.isEmpty()) {
                executingAccessWay = true;
                planQueue.addAll(filtered);
                returnStallTicks = 0;
                returnProgressPos = selfPos.immutable();
                return;
            }
            // Tunneling yielded no actionable steps: fast-forward stall toward fallback
            returnStallTicks = Math.max(returnStallTicks, 95);
        }

        if (returnStallTicks >= 100) {
            enterFallbackFollowOwner(level);
        }
    }

    private List<PlanStep> filterReturnSteps(ServerLevel level, List<PlanStep> raw) {
        if (raw == null || raw.isEmpty()) {
            return List.of();
        }
        List<PlanStep> out = new ArrayList<>(raw.size());
        for (PlanStep step : raw) {
            if (blacklistedPositions.containsKey(step.pos())) continue;
            if (isStepAlreadySatisfied(level, step)) continue;
            out.add(step);
        }
        return out;
    }

    private void enterFallbackFollowOwner(ServerLevel level) {
        returningToGate = false;
        roamingAwayFromGate = false;
        fallbackFollowOwner = true;
        returnProgressPos = null;
        returnStallTicks = 0;
        fallbackRetryCooldown = 40;
        fallbackFollowCycles = 0;
        clearQueueForReplan();
        if (earthling.isScared()) {
            earthling.setWorkState(EarthlingWorkState.PAUSED_LOW_MOOD);
            earthling.notifyOwnerThrottled("msg.hearthling.alert.scared", EarthlingWorkState.PAUSED_LOW_MOOD);
            if (!earthling.hasActiveSpeechBubble()) {
                earthling.showSpeechBubble("It's too dark! Scared!", EarthlingEntity.SpeechStyle.SCARED_BLUE, 60);
            }
        } else {
            earthling.setWorkState(EarthlingWorkState.WORKING);
            if (!earthling.hasActiveSpeechBubble()) {
                earthling.showSpeechBubble("Can't reach gate! Following you!", EarthlingEntity.SpeechStyle.NORMAL, 60);
            }
        }
    }

    private void tickFallbackFollowOwner(ServerLevel level, TaskSettings settings, MineShaftGateRecord gate) {
        if (earthling.isScared()) {
            earthling.setWorkState(EarthlingWorkState.PAUSED_LOW_MOOD);
            earthling.notifyOwnerThrottled("msg.hearthling.alert.scared", EarthlingWorkState.PAUSED_LOW_MOOD);
        } else {
            earthling.setWorkState(EarthlingWorkState.WORKING);
        }
        followOwnerWhileScanning(level);

        if (--fallbackRetryCooldown > 0) {
            return;
        }
        fallbackRetryCooldown = 40;
        fallbackFollowCycles++;

        if (!isOutsideActiveGateZone(gate) && !earthling.isScared()) {
            fallbackFollowOwner = false;
            roamingAwayFromGate = false;
            returningToGate = false;
            gateUnreachableStreak = 0;
            clearQueueForReplan();
            return;
        }

        if (!earthling.isScared() && gate.getMineMode() == MineShaftGateRecord.GateMineMode.ORE_TO_BOTTOM) {
            if (buildRoamingPlanBatch(level, settings, gate)) {
                fallbackFollowOwner = false;
                roamingAwayFromGate = true;
                returningToGate = false;
                return;
            }
            // buildRoamingPlanBatch may set returningToGate when no ores are found; stay in fallback unless cycle >= 3
            returningToGate = false;
            if (fallbackFollowCycles >= 3) {
                fallbackFollowOwner = false;
                returningToGate = true;
                returnProgressPos = null;
                returnStallTicks = 0;
            }
        } else if (!earthling.isScared() && fallbackFollowCycles >= 3) {
            fallbackFollowOwner = false;
            returningToGate = true;
            returnProgressPos = null;
            returnStallTicks = 0;
        }
    }

    private void pauseForProtectedZone(ServerLevel level, MineShaftGateRecord gate) {
        earthling.getNavigation().stop();
        if (gate != null && !gate.isAllowProtectedZones() && !gate.isProtectedZonePendingApproval()) {
            gate.setProtectedZonePendingApproval(true);
            SettlementSavedData.get(level.getServer()).setDirty();
        }
        earthling.setWorkState(EarthlingWorkState.PAUSED_PROTECTED_ZONE);
        earthling.notifyOwnerThrottled("msg.hearthling.alert.gate_protected_zone", EarthlingWorkState.PAUSED_PROTECTED_ZONE);
        if (!earthling.hasActiveSpeechBubble()) {
            earthling.showSpeechBubble("Protected zone! Check Gate", EarthlingEntity.SpeechStyle.SCARED_BLUE, 60);
        }
    }

    private void handleMineGateCompleted(TaskSettings settings, MineShaftGateRecord gate) {
        if (gate != null) {
            gate.setProtectedZonePendingApproval(false);
            earthling.markMineGateCompleted(gate.getId());
        }
        executingAccessWay = false;
        planQueue.clear();
        planCursor = 0;
        resetStallTracking();
        settings.setTaskRunning(false);
        earthling.syncTaskSettings();
        earthling.setWorkState(EarthlingWorkState.COMPLETED);
        earthling.triggerActionAnim(EarthlingActionAnim.HAPPY, ItemStack.EMPTY);
        earthling.notifyOwner("msg.hearthling.alert.task_completed");
    }

    private void handleBatchCompleted(ServerLevel level, TaskSettings settings) {
        if (executingAccessWay) {
            MineShaftGateRecord activeGate = earthling.resolveCurrentMineGate(level);
            if (activeGate != null && activeGate.isRopeShaft()) {
                MineShaftRopeService.syncShaftRopes(level, activeGate);
            }
            executingAccessWay = false;
            planQueue.clear();
            planCursor = 0;
            resetStallTracking();
            scanCooldown = 0;
            return;
        }
        if (earthling.resolveCurrentMineGate(level) != null) {
            planQueue.clear();
            planCursor = 0;
            resetStallTracking();
            scanCooldown = 2;
            return;
        }
        planQueue.clear();
        planCursor = 0;
        resetStallTracking();
        settings.setTaskRunning(false);
        earthling.syncTaskSettings();
        earthling.setWorkState(EarthlingWorkState.COMPLETED);
        earthling.triggerActionAnim(EarthlingActionAnim.HAPPY, ItemStack.EMPTY);
        earthling.notifyOwner("msg.hearthling.alert.task_completed");

        if (settings.getMode() == EarthlingTaskMode.BUILD) {
            WorkArea area = earthling.resolveCurrentWorkArea(level);
            if (area != null && area.getType() == WorkAreaType.BUILDING && !area.isBlueprintCompleted()) {
                area.setBlueprintCompleted(true);
                SettlementSavedData.get(level.getServer()).setDirty();
                if (earthling.getOwnerUuid() != null) {
                    ServerPlayer owner = level.getServer().getPlayerList().getPlayer(earthling.getOwnerUuid());
                    if (owner != null) {
                        RuneStoneItem.syncSettlementSnapshot(owner);
                    }
                }
            }
        }
    }

    private boolean isQuarryBox(TaskSettings settings) {
        return settings.getMode() == EarthlingTaskMode.MINE
                && settings.getMineMode() == TaskSettings.MineMode.QUARRY_BOX;
    }

    private void prioritizeNearestQuarryStep(ServerLevel level) {
        if (planCursor >= planQueue.size() - 1) return;
        PlanStep current = planQueue.get(planCursor);
        if (computeWorkDistSq(Vec3.atCenterOf(current.pos())) <= WORK_REACH_SQ
                && !deferredStepCounts.containsKey(current.pos())) {
            return;
        }

        int highestActiveY = Integer.MIN_VALUE;
        int bestIdx = -1;
        double bestScore = Double.MAX_VALUE;
        BlockPos selfPos = earthling.blockPosition();

        for (int i = planCursor; i < planQueue.size(); i++) {
            PlanStep candidate = planQueue.get(i);
            if (candidate.action() != PlanStep.ActionType.BREAK) continue;
            int candY = candidate.pos().getY();
            if (highestActiveY != Integer.MIN_VALUE && candY < highestActiveY) {
                continue;
            }
            if (deferredStepCounts.containsKey(candidate.pos())) continue;
            if (isStepAlreadySatisfied(level, candidate)) continue;

            if (candY > highestActiveY) {
                highestActiveY = candY;
                bestIdx = -1;
                bestScore = Double.MAX_VALUE;
            }
            Vec3 center = Vec3.atCenterOf(candidate.pos());
            double workDistSq = computeWorkDistSq(center);
            double score = candidate.pos().distSqr(selfPos) - (workDistSq <= WORK_REACH_SQ ? 12.0 : 0.0);
            if (score < bestScore) {
                bestScore = score;
                bestIdx = i;
            }
        }

        if (bestIdx > planCursor) {
            PlanStep chosen = planQueue.remove(bestIdx);
            planQueue.add(planCursor, chosen);
            resetStallTracking();
        }
    }

    private boolean isContinuousAreaMine(TaskSettings settings) {
        return settings.getMode() == EarthlingTaskMode.MINE
                && (settings.getMineMode() == TaskSettings.MineMode.XRAY_ORES
                || settings.getMineMode() == TaskSettings.MineMode.TARGET_VEIN);
    }

    private List<PlanStep> findAreaXrayVein(ServerLevel level, Set<Block> matcher, int maxRadius) {
        BlockPos selfPos = earthling.blockPosition();
        BlockPos linkedChest = earthling.getLinkedChestPos();
        BlockPos origin = earthling.getWorkOrigin();
        BlockPos originCand = !origin.equals(BlockPos.ZERO) ? origin : null;
        return scanRotatedAreaCenters(level, selfPos, originCand, maxRadius, (center, radius) ->
                MiningTaskPlanner.planNextXrayOreVein(
                        level, selfPos, center, radius, matcher, blacklistedPositions.keySet(), this::isWalkablePath, linkedChest));
    }

    private List<PlanStep> findAreaTargetVein(ServerLevel level, TaskSettings settings, int maxRadius) {
        BlockPos selfPos = earthling.blockPosition();
        BlockPos linkedChest = earthling.getLinkedChestPos();
        String targetId = settings.getTargetVeinBlockId();
        BlockPos fallbackCenter = !earthling.getWorkOrigin().equals(BlockPos.ZERO) ? earthling.getWorkOrigin() : selfPos;

        if (targetId != null && !targetId.isBlank()) {
            BlockPos originCand = !fallbackCenter.equals(selfPos) ? fallbackCenter : null;
            return scanRotatedAreaCenters(level, selfPos, originCand, maxRadius, (center, radius) ->
                    MiningTaskPlanner.planNextTargetVeinInArea(
                            level, selfPos, center, radius, targetId, blacklistedPositions.keySet(), this::isWalkablePath, linkedChest));
        }
        List<PlanStep> steps = MiningTaskPlanner.planNextTargetVeinInArea(
                level, selfPos, fallbackCenter, maxRadius, "", blacklistedPositions.keySet(), this::isWalkablePath, linkedChest);
        if (steps.isEmpty()) {
            scanCooldown = Math.min(80, 20 << Math.min(2, emptyScanStreak));
            emptyScanStreak++;
        } else {
            emptyScanStreak = 0;
            areaScanCenterCursor = 0;
        }
        return steps;
    }

    @FunctionalInterface
    private interface AreaVeinScanner {
        List<PlanStep> scan(BlockPos center, int radius);
    }

    /**
     * Scans at most one center per tick (selfPos -> origin -> owner) so worst-case
     * area scans and A* probes never stack 3x in a single server tick.
     */
    private List<PlanStep> scanRotatedAreaCenters(
            ServerLevel level,
            BlockPos selfPos,
            BlockPos originCandidate,
            int maxRadius,
            AreaVeinScanner scanner
    ) {
        double skipOverlapDistSq = Math.pow(Math.max(4.0, maxRadius * 0.5), 2);
        int fallbackRadius = Math.min(maxRadius, 20);

        List<BlockPos> centers = new ArrayList<>(3);
        List<Integer> radii = new ArrayList<>(3);
        centers.add(selfPos);
        radii.add(maxRadius);

        if (originCandidate != null && originCandidate.distSqr(selfPos) > skipOverlapDistSq) {
            centers.add(originCandidate);
            radii.add(fallbackRadius);
        }
        net.minecraft.world.entity.player.Player owner = getOwnerPlayer(level);
        if (owner != null && owner.level() == level && owner.blockPosition().distSqr(selfPos) > skipOverlapDistSq) {
            centers.add(owner.blockPosition());
            radii.add(fallbackRadius);
        }

        int idx = areaScanCenterCursor % centers.size();
        List<PlanStep> steps = scanner.scan(centers.get(idx), radii.get(idx));
        if (!steps.isEmpty()) {
            areaScanCenterCursor = 0;
            emptyScanStreak = 0;
            return steps;
        }

        int nextIdx = (idx + 1) % centers.size();
        areaScanCenterCursor = nextIdx;
        if (nextIdx == 0) {
            scanCooldown = Math.min(80, 20 << Math.min(2, emptyScanStreak));
            emptyScanStreak++;
        } else {
            scanCooldown = 4;
        }
        return List.of();
    }

    public static double computeWorkDistSq(Vec3 feetPos, double eyeHeight, Vec3 targetCenter) {
        double feetSq = feetPos.distanceToSqr(targetCenter);
        double eyeSq = feetPos.add(0.0, eyeHeight, 0.0).distanceToSqr(targetCenter);
        return Math.min(feetSq, eyeSq);
    }

    public static boolean isWithinWorkReach(Vec3 feetPos, double eyeHeight, Vec3 targetCenter) {
        return computeWorkDistSq(feetPos, eyeHeight, targetCenter) <= WORK_REACH_SQ;
    }

    public static boolean isWithinStandReach(BlockPos standingPos, double eyeHeight, BlockPos targetPos) {
        Vec3 feetCenter = new Vec3(standingPos.getX() + 0.5, standingPos.getY(), standingPos.getZ() + 0.5);
        return computeWorkDistSq(feetCenter, eyeHeight, Vec3.atCenterOf(targetPos)) <= STAND_REACH_SQ;
    }

    private double computeWorkDistSq(Vec3 targetCenter) {
        return computeWorkDistSq(earthling.position(), earthling.getEyeHeight(), targetCenter);
    }

    private boolean shouldAllowLiftForStep(TaskSettings settings, Vec3 targetCenter) {
        EarthlingTaskMode mode = settings.getMode();
        if ((executingAccessWay || mode == EarthlingTaskMode.MAKE_WAY || mode == EarthlingTaskMode.MAKE_STAIR)
                && (targetCenter.y - earthling.getY()) <= 3.8
                && stepStallTicks < 22) {
            return false;
        }
        return true;
    }

    private BlockPos selfPosIfAtCenter(BlockPos navTarget) {
        double dx = (navTarget.getX() + 0.5) - earthling.getX();
        double dz = (navTarget.getZ() + 0.5) - earthling.getZ();
        return (dx * dx + dz * dz <= 0.06) ? navTarget : null;
    }

    private boolean isStandableSpot(ServerLevel level, int x, int y, int z, BlockPos.MutableBlockPos scratch) {
        scratch.set(x, y, z);
        if (!level.isLoaded(scratch)) return false;
        BlockState feet = level.getBlockState(scratch);
        if (feet.blocksMotion() || feet.getFluidState().is(FluidTags.LAVA)) return false;

        scratch.set(x, y + 1, z);
        if (!level.isLoaded(scratch)) return false;
        BlockState head = level.getBlockState(scratch);
        if (head.blocksMotion() || head.getFluidState().is(FluidTags.LAVA)) return false;

        scratch.set(x, y - 1, z);
        if (!level.isLoaded(scratch)) return false;
        BlockState below = level.getBlockState(scratch);
        if (below.getFluidState().is(FluidTags.LAVA)) return false;

        return below.blocksMotion()
                || !feet.getFluidState().isEmpty()
                || !below.getFluidState().isEmpty();
    }

    private boolean isStandableSpot(ServerLevel level, BlockPos p) {
        return isStandableSpot(level, p.getX(), p.getY(), p.getZ(), new BlockPos.MutableBlockPos());
    }

    private BlockPos findBestStandingPosNear(ServerLevel level, BlockPos target, boolean allowStandingAtTarget) {
        BlockState targetState = level.getBlockState(target);
        if (allowStandingAtTarget
                && !targetState.blocksMotion()
                && !targetState.getFluidState().is(FluidTags.LAVA)
                && level.isLoaded(target.below())) {
            BlockState targetBelow = level.getBlockState(target.below());
            if (targetBelow.blocksMotion() || !targetState.getFluidState().isEmpty() || !targetBelow.getFluidState().isEmpty()) {
                return target;
            }
        }
        BlockPos selfPos = earthling.blockPosition();
        Vec3 targetCenter = Vec3.atCenterOf(target);
        double eyeOffset = earthling.getEyeHeight();
        BlockPos.MutableBlockPos scratch = new BlockPos.MutableBlockPos();
        record StandingCand(BlockPos pos, double score) {}
        List<StandingCand> candidates = new ArrayList<>();
        for (int dy = -5; dy <= 3; dy++) {
            int py = target.getY() + dy;
            for (int dz = -3; dz <= 3; dz++) {
                int pz = target.getZ() + dz;
                for (int dx = -3; dx <= 3; dx++) {
                    if (dx == 0 && dy == 0 && dz == 0) continue;
                    int px = target.getX() + dx;
                    double minDistSq = computeWorkDistSq(
                            new Vec3(px + 0.5, py, pz + 0.5), eyeOffset, targetCenter);
                    if (minDistSq > STAND_REACH_SQ) continue;
                    if (!isStandableSpot(level, px, py, pz, scratch)) continue;
                    double comfortPenalty = (minDistSq > 3.25 * 3.25) ? 6.0 : 0.0;
                    double ddx = px - selfPos.getX();
                    double ddy = py - selfPos.getY();
                    double ddz = pz - selfPos.getZ();
                    double score = (ddx * ddx + ddy * ddy + ddz * ddz) + Math.abs(ddy) * 2.5 + comfortPenalty;
                    candidates.add(new StandingCand(new BlockPos(px, py, pz), score));
                }
            }
        }
        if (candidates.isEmpty()) {
            List<StandingCand> approachCandidates = new ArrayList<>();
            for (int dy = -6; dy <= 6; dy++) {
                int py = target.getY() + dy;
                for (int dz = -6; dz <= 6; dz++) {
                    int pz = target.getZ() + dz;
                    for (int dx = -6; dx <= 6; dx++) {
                        if (dx == 0 && dy == 0 && dz == 0) continue;
                        int px = target.getX() + dx;
                        if (!isStandableSpot(level, px, py, pz, scratch)) continue;
                        double tDistSq = dx * dx + dy * dy + dz * dz;
                        double sx = px - selfPos.getX();
                        double sy = py - selfPos.getY();
                        double sz = pz - selfPos.getZ();
                        double sDistSq = sx * sx + sy * sy + sz * sz;
                        double score = tDistSq * 2.0 + sDistSq * 0.25 + Math.abs(sy) * 1.5;
                        approachCandidates.add(new StandingCand(new BlockPos(px, py, pz), score));
                    }
                }
            }
            if (!approachCandidates.isEmpty()) {
                approachCandidates.sort(Comparator.comparingDouble(StandingCand::score));
                int checkLimit = Math.min(3, approachCandidates.size());
                for (int i = 0; i < checkLimit; i++) {
                    BlockPos cand = approachCandidates.get(i).pos();
                    Path path = earthling.getNavigation().createPath(cand, 0);
                    if (path != null && path.canReach()) {
                        return cand;
                    }
                }
                return approachCandidates.get(0).pos();
            }
            return targetState.blocksMotion() ? selfPos : target;
        }
        candidates.sort(Comparator.comparingDouble(StandingCand::score));
        int checkLimit = Math.min(6, candidates.size());
        for (int i = 0; i < checkLimit; i++) {
            BlockPos cand = candidates.get(i).pos();
            Path path = earthling.getNavigation().createPath(cand, 0);
            if (path != null && path.canReach()) {
                return cand;
            }
        }
        return candidates.get(0).pos();
    }

    private boolean isWalkablePath(BlockPos target) {
        Path path = earthling.getNavigation().createPath(target, 1);
        if (path == null || !path.canReach()) {
            return false;
        }
        Node end = path.getEndNode();
        return end != null && isWithinStandReach(end.asBlockPos(), earthling.getEyeHeight(), target);
    }

    private void followOwnerWhileScanning(ServerLevel level) {
        if (earthling.getLiftController().isControllingMovement()) return;
        net.minecraft.world.entity.player.Player owner = getOwnerPlayer(level);
        if (owner == null || owner.level() != level) return;
        double distSq = earthling.distanceToSqr(owner);
        if (distSq > 576.0) {
            BlockPos target = findSafeFollowSpotNearOwner(level, owner);
            if (target != null) {
                earthling.getLiftController().releaseAndCleanup(level);
                earthling.teleportTo(target.getX() + 0.5, target.getY(), target.getZ() + 0.5);
                if (earthling.resolveCurrentMineGate(level) == null && earthling.resolveCurrentWorkArea(level) == null) {
                    earthling.setWorkOrigin(target);
                }
                return;
            }
        }
        if (distSq > 25.0 && --repathCooldown <= 0) {
            repathCooldown = 10;
            earthling.getLookControl().setLookAt(owner, 10.0F, earthling.getMaxHeadXRot());
            BlockPos hop = RoamingMinePlanner.hopWaypoint(
                    earthling.blockPosition(), owner.blockPosition(), RoamingMinePlanner.MAX_HOP);
            boolean moved = distSq <= 576.0
                    ? earthling.getNavigation().moveTo(owner, 1.05)
                    : earthling.getNavigation().moveTo(hop.getX() + 0.5, hop.getY(), hop.getZ() + 0.5, 1.05);
            double dy = owner.getY() - earthling.getY();
            if ((!moved || earthling.getNavigation().isStuck() || dy >= 1.4) && distSq > 16.0) {
                earthling.getLiftController().tryLiftToward(level, owner.position(), false);
            }
        }
    }

    private BlockPos findSafeFollowSpotNearOwner(ServerLevel level, net.minecraft.world.entity.player.Player owner) {
        BlockPos base = owner.blockPosition();
        Direction back = owner.getDirection().getOpposite();
        BlockPos[] candidates = {
                base.relative(back, 2),
                base.relative(back, 1),
                base.relative(Direction.NORTH),
                base.relative(Direction.SOUTH),
                base.relative(Direction.EAST),
                base.relative(Direction.WEST),
                base
        };
        for (BlockPos cand : candidates) {
            if (isStandableSpot(level, cand)) {
                return cand;
            }
        }
        return null;
    }

    private net.minecraft.world.entity.player.Player getOwnerPlayer(ServerLevel level) {
        if (earthling.getOwnerUuid() == null) return null;
        return level.getServer().getPlayerList().getPlayer(earthling.getOwnerUuid());
    }

    private void blacklistCurrentTarget(ServerLevel level, BlockPos currentStepPos) {
        long expire = level.getGameTime() + 240L;
        blacklistedPositions.put(currentStepPos.immutable(), expire);
        if (!planQueue.isEmpty()) {
            BlockPos finalPos = planQueue.get(planQueue.size() - 1).pos();
            blacklistedPositions.put(finalPos.immutable(), expire);
        }
    }

    private void pruneBlacklist(long now) {
        if (blacklistedPositions.isEmpty()) return;
        Iterator<Map.Entry<BlockPos, Long>> it = blacklistedPositions.entrySet().iterator();
        while (it.hasNext()) {
            if (it.next().getValue() <= now) {
                it.remove();
            }
        }
    }

    public Set<Block> getXrayOreTargets(TaskSettings settings) {
        if (settings.isHarvestFilterEnabled() && !settings.getHarvestFilterRules().isEmpty()) {
            Set<Block> filtered = getOrCompileHarvestMatcher(settings).getAllowedBlocks();
            if (!filtered.isEmpty()) {
                return filtered;
            }
        }
        return getOrCompileMatcher(settings);
    }

    private BlockPos resolveOccludingBlock(ServerLevel level, BlockPos target) {
        BlockHitResult hit = level.clip(new ClipContext(
                earthling.getEyePosition(),
                Vec3.atCenterOf(target),
                ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE,
                earthling
        ));
        if (hit.getType() != HitResult.Type.BLOCK) {
            return null;
        }
        BlockPos hitPos = hit.getBlockPos();
        if (hitPos.equals(target) || hitPos.equals(earthling.getLinkedChestPos())) {
            return null;
        }
        BlockState hitState = level.getBlockState(hitPos);
        if (hitState.isAir() || hitState.getDestroySpeed(level, hitPos) < 0) {
            return null;
        }
        if (!isPosSafeToBreakInCurrentTask(level, hitPos, hitState)) {
            return null;
        }
        return hitPos.immutable();
    }

    private boolean isPosSafeToBreakInCurrentTask(ServerLevel level, BlockPos pos, BlockState state) {
        MineShaftGateRecord gate = earthling.resolveCurrentMineGate(level);
        if (gate == null && earthling.getTaskSettings().getMode() != EarthlingTaskMode.MINE) {
            return true;
        }
        if (gate == null) {
            return false;
        }
        PlayerSettlement settlement = earthling.resolveOwnerSettlement(level);
        String dim = level.dimension().location().toString();
        boolean gateLess = roamingAwayFromGate || returningToGate || isOutsideActiveGateZone(gate);
        MineSafetyRules.Context ctx = MineSafetyRules.Context.fromSettlement(
                settlement, dim, gate, earthling.getLinkedChestPos(), gateLess);
        if (!MineSafetyRules.isPositionSafeForMining(ctx, pos)) {
            return false;
        }
        return MineSafetyRules.isSafeBreakableBlock(level, pos, state);
    }

    private HarvestFilterMatcher getOrCompileHarvestMatcher(TaskSettings settings) {
        List<String> rules = settings.getHarvestFilterRules();
        if (cachedHarvestMatcher == null || !rules.equals(cachedHarvestRules)) {
            cachedHarvestRules = new ArrayList<>(rules);
            cachedHarvestMatcher = HarvestFilterMatcher.compile(rules);
        }
        return cachedHarvestMatcher;
    }

    private Set<Block> getOrCompileMatcher(TaskSettings settings) {
        List<String> rules = settings.getXrayTargetRules();
        if (cachedXrayMatcher == null || !rules.equals(cachedXrayRules)) {
            cachedXrayRules = new ArrayList<>(rules);
            cachedXrayMatcher = MiningTaskPlanner.compileRules(rules);
        }
        return cachedXrayMatcher;
    }

    private boolean isStepAlreadySatisfied(ServerLevel level, PlanStep step) {
        if (!level.isLoaded(step.pos())) return true;
        BlockState state = level.getBlockState(step.pos());
        return switch (step.action()) {
            case BREAK -> state.isAir() || !state.getFluidState().isEmpty() || state.getDestroySpeed(level, step.pos()) < 0;
            case PLACE_SOLID -> !state.isAir() && state.getFluidState().isEmpty() && !state.canBeReplaced();
            case PLACE_TORCH -> !state.isAir();
            case PLACE_STAIR -> state.getBlock() instanceof StairBlock;
            case PLACE_BUILDING_BLOCK -> !state.isAir() && !state.canBeReplaced();
        };
    }

    private void executeBreakStep(ServerLevel level, TaskSettings settings, BlockPos pos, boolean advanceCursor) {
        if (pos.equals(earthling.getLinkedChestPos())) {
            resetBreaking();
            planCursor++;
            return;
        }
        BlockState state = level.getBlockState(pos);
        if (state.isAir() || state.getDestroySpeed(level, pos) < 0 || !isPosSafeToBreakInCurrentTask(level, pos, state)) {
            resetBreaking();
            if (advanceCursor) {
                planCursor++;
            }
            return;
        }

        // Lava hazard check on exposed neighbors
        if (hasAdjacentLava(level, pos)) {
            blacklistCurrentTarget(level, pos);
            resetBreaking();
            planCursor++;
            return;
        }

        // Verify valid non-protected tool in 12 tooling slots (or auto-pull from Linked Chest)
        EarthlingInventory inv = earthling.getEarthlingInventory();
        ServerLevel chestLevel = earthling.resolveLinkedChestLevel(level.getServer());
        BlockPos chestPos = earthling.getLinkedChestPos();
        if (!inv.ensureBestToolFor(state, settings.getToolSaverMode(), chestLevel, chestPos)) {
            earthling.syncInventoryToClient();
            resetBreaking();
            earthling.setWorkState(EarthlingWorkState.PAUSED_NO_TOOL);
            earthling.notifyOwnerThrottled("msg.hearthling.alert.no_tool", EarthlingWorkState.PAUSED_NO_TOOL);
            return;
        }
        earthling.syncHeldTool();

        // Check Linked Chest availability & capacity BEFORE breaking (cached per breaking block, refreshed every 15 ticks)
        if (!pos.equals(verifiedDestPos) || verifiedDestAge >= 15) {
            if (!verifyHarvestDestination(level, settings, pos, state, inv.getActiveTool())) {
                verifiedDestPos = null;
                verifiedDestAge = 0;
                resetBreaking();
                return;
            }
            verifiedDestPos = pos.immutable();
            verifiedDestAge = 0;
        } else {
            verifiedDestAge++;
        }

        setWorkingOrScaredState();

        if (!pos.equals(breakingPos)) {
            resetBreaking();
            breakingPos = pos;
            activeBlockId = Block.getId(state);
        }

        ItemStack tool = inv.getActiveTool();
        boolean drillActive = isCopperDrillReady(level, settings, state, tool, chestLevel, chestPos);
        float destroySpeed = Math.max(0.1f, state.getDestroySpeed(level, pos));
        float toolSpeed = tool.isEmpty() ? 1.0f : Math.max(1.0f, tool.getDestroySpeed(state));
        int eff = tool.isEmpty() ? 0 : EnchantmentHelper.getItemEnchantmentLevel(
                level.registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(Enchantments.EFFICIENCY), tool);
        if (eff > 0 && toolSpeed > 1.0f) {
            toolSpeed += (eff * eff + 1);
        }
        float moodMult = Math.max(0.25f, EarthlingMood.getWorkSpeedMultiplier(earthling.getMood()));
        float hasteMult = Math.max(1.0f, earthling.getWorkSpeedMultiplier());
        float drillMult = drillActive ? CopperDrillLogic.DRILL_SPEED_MULTIPLIER : 1.0f;
        float stepProgress = (toolSpeed * moodMult * hasteMult * drillMult) / (destroySpeed * 22.0f);
        breakProgress += Math.max(0.03f, stepProgress);

        if (++swingTick % 4 == 0) {
            earthling.swing(InteractionHand.MAIN_HAND);
            if (drillActive) {
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                        pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                        3, 0.25, 0.25, 0.25, 0.04);
            }
        }
        int stage = Math.min(9, (int) (breakProgress * 10.0f));
        level.destroyBlockProgress(earthling.getId(), pos, stage);

        if (breakProgress >= 1.0f) {
            completeBlockBreak(level, settings, pos, state, tool, drillActive);
            resetBreaking();
            if (advanceCursor) {
                planCursor++;
            }
            EarthlingDropSnatchGoal.tryImmediateSnatchNearby(level, earthling, 3.2);
            if (earthling.getLiftController().isHangingOnVine() && !hasNearbyQueuedWork(pos)) {
                earthling.getLiftController().releaseGrapple(level);
            }
        }
    }

    private boolean isCopperDrillReady(
            ServerLevel level,
            TaskSettings settings,
            BlockState state,
            ItemStack tool,
            ServerLevel chestLevel,
            BlockPos chestPos
    ) {
        if (!settings.isCopperDrillEnabled() || tool.isEmpty() || tool.getDestroySpeed(state) <= 1.0f) {
            return false;
        }
        if (earthling.getDrillCharge() <= 0) {
            int refilled = earthling.getEarthlingInventory().consumeCopperDrillFuel(chestLevel, chestPos);
            if (refilled > 0) {
                earthling.setDrillCharge(earthling.getDrillCharge() + refilled);
            } else {
                long now = level.getGameTime();
                if (now - lastDrillEmptyBubbleTick >= 400L && !earthling.hasActiveSpeechBubble()) {
                    lastDrillEmptyBubbleTick = now;
                    earthling.showSpeechBubble("Need Copper Ingots for Drill!", EarthlingEntity.SpeechStyle.NORMAL, 60);
                }
                return false;
            }
        }
        return earthling.getDrillCharge() > 0;
    }

    private boolean hasNearbyQueuedWork(BlockPos lastPos) {
        if (planCursor >= planQueue.size()) return false;
        BlockPos next = planQueue.get(planCursor).pos();
        return next.distSqr(lastPos) <= 12.25 && computeWorkDistSq(Vec3.atCenterOf(next)) <= GRAPPLE_REACH_SQ;
    }

    private void completeBlockBreak(
            ServerLevel level,
            TaskSettings settings,
            BlockPos pos,
            BlockState state,
            ItemStack tool,
            boolean drillActive
    ) {
        breakSingleBlockWithTool(level, settings, pos, state, tool, drillActive);
        if (drillActive && state.is(Tags.Blocks.ORES) && earthling.getDrillCharge() > 0) {
            triggerOreVeinBurst(level, settings, pos, state.getBlock(), tool);
        }
    }

    private void triggerOreVeinBurst(
            ServerLevel level,
            TaskSettings settings,
            BlockPos originPos,
            Block targetOreBlock,
            ItemStack tool
    ) {
        int maxExtras = CopperDrillLogic.computeMaxOreBurstExtras(earthling.getDrillCharge());
        if (maxExtras <= 0 || tool.isEmpty()) return;

        ResourceLocation oreKey = BuiltInRegistries.BLOCK.getKey(targetOreBlock);
        List<String> equivIds = oreKey != null ? MiningTaskPlanner.getEquivalentVeinBlockIds(oreKey.toString()) : List.of();
        Set<Block> matchFamily = new HashSet<>();
        matchFamily.add(targetOreBlock);
        for (String id : equivIds) {
            ResourceLocation rl = ResourceLocation.tryParse(id);
            if (rl != null && BuiltInRegistries.BLOCK.containsKey(rl)) {
                Block b = BuiltInRegistries.BLOCK.get(rl);
                if (b != null && b != Blocks.AIR) {
                    matchFamily.add(b);
                }
            }
        }

        int broken = 0;
        for (Direction d : Direction.values()) {
            if (broken >= maxExtras || earthling.getDrillCharge() <= 0) break;
            BlockPos nPos = originPos.relative(d);
            if (nPos.equals(earthling.getLinkedChestPos()) || !level.isLoaded(nPos)) continue;
            BlockState nState = level.getBlockState(nPos);
            if (!matchFamily.contains(nState.getBlock()) || nState.hasBlockEntity()) continue;
            if (nState.getDestroySpeed(level, nPos) < 0 || !isPosSafeToBreakInCurrentTask(level, nPos, nState)) continue;
            if (hasAdjacentLava(level, nPos)) continue;
            if (!verifyHarvestDestination(level, settings, nPos, nState, tool)) break;

            level.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                    nPos.getX() + 0.5, nPos.getY() + 0.5, nPos.getZ() + 0.5,
                    6, 0.25, 0.25, 0.25, 0.06);
            breakSingleBlockWithTool(level, settings, nPos, nState, tool, true);
            broken++;
        }
    }

    private void breakSingleBlockWithTool(
            ServerLevel level,
            TaskSettings settings,
            BlockPos pos,
            BlockState state,
            ItemStack tool,
            boolean drillActive
    ) {
        BlockEntity blockEntity = level.getBlockEntity(pos);
        ItemStack effectiveTool = tool;
        if (earthling.hasMysticFortuneHasteBuff() && !tool.isEmpty()) {
            Holder<Enchantment> fortuneHolder = level.registryAccess()
                    .lookupOrThrow(Registries.ENCHANTMENT)
                    .getOrThrow(Enchantments.FORTUNE);
            effectiveTool = tool.copy();
            int cur = effectiveTool.getEnchantmentLevel(fortuneHolder);
            effectiveTool.enchant(fortuneHolder, Math.min(3, cur + 2));
        }
        List<ItemStack> drops = Block.getDrops(state, level, pos, blockEntity, earthling, effectiveTool);

        level.destroyBlock(pos, false, earthling);
        if (state.is(Tags.Blocks.ORES)) {
            earthling.trySpeak(EarthlingVoiceController.VoiceCategory.ORE_FOUND);
        }

        if (drillActive && earthling.getDrillCharge() > 0) {
            earthling.consumeDrillCharge(1);
        }

        boolean skipWear = drillActive && !earthling.hasActiveStationCopperBoost()
                && CopperDrillLogic.shouldPreserveDurability(level.random.nextDouble());
        if (!skipWear && !tool.isEmpty() && state.getDestroySpeed(level, pos) > 0) {
            EarthlingInventory inv = earthling.getEarthlingInventory();
            int slot = inv.getActiveToolSlot();
            if (slot >= 0) {
                inv.damageToolInSlot(slot, 1, earthling, settings.getToolSaverMode());
            } else {
                EarthlingInventory.damageStackSafely(tool, 1, earthling, settings.getToolSaverMode());
            }
            earthling.syncHeldTool();
        }

        // Void non-matching drops when Harvest Filter is enabled
        if (settings.isHarvestFilterEnabled()) {
            HarvestFilterMatcher filter = getOrCompileHarvestMatcher(settings);
            if (!filter.matchesBlockOrDrops(state, drops)) {
                drainMood();
                return;
            }
        }

        ServerLevel chestLevel = earthling.resolveLinkedChestLevel(level.getServer());
        BlockPos chestPos = earthling.getLinkedChestPos();
        if (chestLevel == null || chestPos == null) {
            java.util.List<BlockPos> settlementChests = earthling.getSettlementStorageChests(level);
            if (!settlementChests.isEmpty()) {
                chestLevel = level;
                chestPos = settlementChests.get(0);
            }
        }
        if (chestLevel != null && chestPos != null) {
            boolean allFit = EarthlingInventory.insertDropsWithOverflow(
                    chestLevel, chestPos, earthling.resolveCurrentWorkArea(level),
                    earthling.getExtraCandidateChests(chestLevel), drops);
            if (!allFit) {
                earthling.setWorkState(EarthlingWorkState.PAUSED_CHEST_FULL);
                earthling.notifyOwnerThrottled("msg.hearthling.alert.chest_full", EarthlingWorkState.PAUSED_CHEST_FULL);
                earthling.trySpeak(EarthlingVoiceController.VoiceCategory.BAG_GLOWING);
            } else if (!drops.isEmpty()) {
                earthling.trySpeak(
                        EarthlingVoiceController.VoiceCategory.BAG_GLOWING,
                        EarthlingVoiceController.ROUTINE_CHEST_ROUTE_COOLDOWN_TICKS
                );
            }
        } else if (settings.isDropIfNoChest()) {
            for (ItemStack drop : drops) {
                if (!drop.isEmpty()) {
                    Block.popResource(level, pos, drop);
                }
            }
        }

        drainMood();
    }

    private boolean verifyHarvestDestination(ServerLevel level, TaskSettings settings, BlockPos pos, BlockState state, ItemStack tool) {
        List<ItemStack> cachedDrops = null;
        if (settings.isHarvestFilterEnabled()) {
            HarvestFilterMatcher filter = getOrCompileHarvestMatcher(settings);
            if (!filter.matchesBlock(state)) {
                BlockEntity be = level.getBlockEntity(pos);
                cachedDrops = Block.getDrops(state, level, pos, be, earthling, tool);
                if (!filter.matchesBlockOrDrops(state, cachedDrops)) {
                    // Drops will be voided; no chest space needed
                    return true;
                }
            }
        }

        BlockPos chestPos = earthling.getLinkedChestPos();
        ServerLevel chestLevel = chestPos != null ? earthling.resolveLinkedChestLevel(level.getServer()) : null;
        if (chestPos == null) {
            java.util.List<BlockPos> settlementChests = earthling.getSettlementStorageChests(level);
            if (!settlementChests.isEmpty()) {
                chestLevel = level;
                chestPos = settlementChests.get(0);
            } else {
                if (settings.isDropIfNoChest()) {
                    return true;
                }
                earthling.setWorkState(EarthlingWorkState.PAUSED_NO_CHEST);
                earthling.notifyOwnerThrottled("msg.hearthling.alert.no_chest", EarthlingWorkState.PAUSED_NO_CHEST);
                return false;
            }
        }

        if (chestLevel == null || !chestLevel.isLoaded(chestPos) || chestLevel.getBlockEntity(chestPos) == null) {
            earthling.setWorkState(EarthlingWorkState.PAUSED_NO_CHEST);
            earthling.notifyOwnerThrottled("msg.hearthling.alert.chest_unavailable", EarthlingWorkState.PAUSED_NO_CHEST);
            return false;
        }

        List<ItemStack> previewDrops = cachedDrops != null
                ? cachedDrops
                : Block.getDrops(state, level, pos, level.getBlockEntity(pos), earthling, tool);
        if (previewDrops.isEmpty() && state.getBlock().asItem() != net.minecraft.world.item.Items.AIR) {
            previewDrops = List.of(new ItemStack(state.getBlock().asItem()));
        }
        if (EarthlingInventory.findAvailableDropChest(
                chestLevel, chestPos, earthling.resolveCurrentWorkArea(level),
                earthling.getExtraCandidateChests(chestLevel), previewDrops) == null) {
            earthling.setWorkState(EarthlingWorkState.PAUSED_CHEST_FULL);
            earthling.notifyOwnerThrottled("msg.hearthling.alert.chest_full", EarthlingWorkState.PAUSED_CHEST_FULL);
            earthling.trySpeak(EarthlingVoiceController.VoiceCategory.BAG_GLOWING);
            return false;
        }
        return true;
    }

    private void executePlaceSolid(ServerLevel level, TaskSettings settings, BlockPos pos) {
        BlockState existing = level.getBlockState(pos);
        if (!existing.isAir() && existing.getFluidState().isEmpty() && !existing.canBeReplaced()) {
            planCursor++;
            return;
        }
        boolean isLava = existing.getFluidState().is(FluidTags.LAVA);
        // Never require or place bridging blocks in water when mining; bot swims naturally
        if (settings.getMode() == EarthlingTaskMode.MINE && !isLava && !existing.getFluidState().isEmpty()) {
            planCursor++;
            return;
        }
        ServerLevel chestLevel = earthling.resolveLinkedChestLevel(level.getServer());
        BlockPos chestPos = earthling.getLinkedChestPos();
        Block block = earthling.getEarthlingInventory().consumeFillerBlock(chestLevel, chestPos);
        if (block == null) {
            // In Mine mode, never pause for flat ground unless bridging over lava or building an access-way floor
            if (settings.getMode() == EarthlingTaskMode.MINE && !isLava && !executingAccessWay) {
                planCursor++;
                return;
            }
            // If bridging over open air/lava in Make a Way/Stair or Access Way, pause so Earthling stays safe
            earthling.setWorkState(EarthlingWorkState.PAUSED_NO_BLOCKS);
            earthling.notifyOwnerThrottled("msg.hearthling.alert.no_blocks", EarthlingWorkState.PAUSED_NO_BLOCKS);
            return;
        }
        placeBlockInWorld(level, pos, block.defaultBlockState());
        planCursor++;
    }

    private void executePlaceTorch(ServerLevel level, BlockPos pos) {
        if (!level.getBlockState(pos).isAir()) {
            planCursor++;
            return;
        }
        BlockPos below = pos.below();
        if (!level.getBlockState(below).isFaceSturdy(level, below, Direction.UP)) {
            planCursor++;
            return;
        }
        ServerLevel chestLevel = earthling.resolveLinkedChestLevel(level.getServer());
        BlockPos chestPos = earthling.getLinkedChestPos();
        ItemStack torch = earthling.getEarthlingInventory().consumeTorch(chestLevel, chestPos);
        if (torch.isEmpty()) {
            torch = consumeItemFromBuilderSupply(level, s -> s.getItem() instanceof BlockItem bi
                    && (bi.getBlock() == Blocks.TORCH || bi.getBlock() == Blocks.WALL_TORCH));
        }
        if (!torch.isEmpty() && torch.getItem() instanceof BlockItem bi) {
            placeBlockInWorld(level, pos, bi.getBlock().defaultBlockState());
        }
        // Torches are optional; advance even if none supplied
        planCursor++;
    }

    private void executePlaceStair(ServerLevel level, TaskSettings settings, PlanStep step) {
        BlockPos pos = step.pos();
        BlockState existing = level.getBlockState(pos);
        ServerLevel chestLevel = earthling.resolveLinkedChestLevel(level.getServer());
        BlockPos chestPos = earthling.getLinkedChestPos();

        // If a non-stair solid block is currently here and we have a real stair block to place, break it first
        if (!existing.isAir() && existing.getFluidState().isEmpty() && !existing.canBeReplaced()) {
            if (existing.getBlock() instanceof StairBlock) {
                planCursor++;
                return;
            }
            // Check if player supplied real stairs in the 12 tooling slots or Linked Chest
            boolean hasRealStair = earthling.getEarthlingInventory().hasStairAvailable(chestLevel, chestPos);
            if (hasRealStair) {
                executeBreakStep(level, settings, pos, false);
                return;
            }
            // No stair item supplied: keep solid block as full-block step
            planCursor++;
            return;
        }

        Block stair = earthling.getEarthlingInventory().consumeStairBlock(chestLevel, chestPos);
        if (stair instanceof StairBlock) {
            BlockState stairState = stair.defaultBlockState();
            if (stairState.hasProperty(StairBlock.FACING)) {
                stairState = stairState.setValue(StairBlock.FACING, step.facing());
            }
            placeBlockInWorld(level, pos, stairState);
            planCursor++;
            return;
        }

        // Fallback to full solid filler block step if crossing air/cave
        Block filler = earthling.getEarthlingInventory().consumeFillerBlock(chestLevel, chestPos);
        if (filler != null) {
            placeBlockInWorld(level, pos, filler.defaultBlockState());
            planCursor++;
            return;
        }

        earthling.setWorkState(EarthlingWorkState.PAUSED_NO_BLOCKS);
        earthling.notifyOwnerThrottled("msg.hearthling.alert.no_blocks", EarthlingWorkState.PAUSED_NO_BLOCKS);
    }

    private void executePlaceBuilding(ServerLevel level, TaskSettings settings, PlanStep step) {
        BlockPos pos = step.pos();
        BlockState existing = level.getBlockState(pos);
        if (!existing.isAir() && !existing.canBeReplaced()) {
            planCursor++;
            return;
        }
        if (step.materialHint() == PlanStep.MaterialHint.TORCH) {
            executePlaceTorch(level, pos);
            return;
        }

        ServerLevel chestLevel = earthling.resolveLinkedChestLevel(level.getServer());
        BlockPos chestPos = earthling.getLinkedChestPos();
        EarthlingInventory inv = earthling.getEarthlingInventory();

        String customBlockId = settings.getBuildBlockId();
        if (customBlockId != null && !customBlockId.isBlank()) {
            ResourceLocation rl = ResourceLocation.tryParse(customBlockId);
            Block overrideBlock = (rl != null && BuiltInRegistries.BLOCK.containsKey(rl))
                    ? BuiltInRegistries.BLOCK.get(rl)
                    : null;
            if (overrideBlock != null && overrideBlock != Blocks.AIR) {
                Block chosen = consumeBuildingBlock(level, inv, chestLevel, chestPos, b -> b == overrideBlock);
                if (chosen == null) {
                    earthling.setWorkState(EarthlingWorkState.PAUSED_NO_BLOCKS);
                    earthling.notifyOwnerThrottled("msg.hearthling.alert.no_blocks", EarthlingWorkState.PAUSED_NO_BLOCKS);
                    return;
                }
                placeBlockInWorld(level, pos, chosen.defaultBlockState());
                tryApplyCopperMatterSave(level, inv, pos, chosen);
                planCursor++;
                return;
            }
        }

        Block chosen = switch (step.materialHint()) {
            case GLASS -> consumeBuildingBlock(level, inv, chestLevel, chestPos,
                    b -> b == Blocks.GLASS || b.defaultBlockState().is(BlockTags.IMPERMEABLE));
            case WOOD_OR_PLANK -> consumeBuildingBlock(level, inv, chestLevel, chestPos,
                    b -> b.defaultBlockState().is(BlockTags.PLANKS) || b.defaultBlockState().is(BlockTags.LOGS));
            case STONE_OR_COBBLESTONE -> consumeBuildingBlock(level, inv, chestLevel, chestPos,
                    b -> b == Blocks.COBBLESTONE || b == Blocks.STONE || b == Blocks.STONE_BRICKS || b == Blocks.COBBLED_DEEPSLATE);
            case STAIR -> consumeBuildingBlock(level, inv, chestLevel, chestPos, b -> b instanceof StairBlock);
            default -> null;
        };

        if (chosen == null) {
            // Fallback to any safe solid non-torch block in inventory, Builder Supply, or Linked Chest
            chosen = inv.consumeFillerBlock(chestLevel, chestPos);
            if (chosen == null) {
                chosen = consumeBlockFromBuilderSupply(level, b -> EarthlingInventory.isPreferredFillerBlock(b) && EarthlingInventory.isSafeFillerBlock(b));
            }
            if (chosen == null) {
                chosen = consumeBlockFromBuilderSupply(level, EarthlingInventory::isSafeFillerBlock);
            }
        }
        if (chosen == null) {
            earthling.setWorkState(EarthlingWorkState.PAUSED_NO_BLOCKS);
            earthling.notifyOwnerThrottled("msg.hearthling.alert.no_blocks", EarthlingWorkState.PAUSED_NO_BLOCKS);
            return;
        }

        placeBlockInWorld(level, pos, chosen.defaultBlockState());
        tryApplyCopperMatterSave(level, inv, pos, chosen);
        planCursor++;
    }

    private void tryApplyCopperMatterSave(ServerLevel level, EarthlingInventory inv, BlockPos pos, Block placedBlock) {
        if (placedBlock == null || placedBlock == Blocks.AIR) return;
        if (!StationCopperBoostService.tryConsumeBoostCharge(level, earthling, pos)) return;
        if (StationCopperBoostLogic.rollChance(StationCopperBoostLogic.BUILDING_BLOCK_SAVE_CHANCE, level.random.nextDouble())) {
            Item item = placedBlock.asItem();
            if (item != Items.AIR) {
                inv.insertItem(new ItemStack(item, 1));
            }
        }
    }

    private Block consumeBuildingBlock(
            ServerLevel level,
            EarthlingInventory inv,
            ServerLevel chestLevel,
            BlockPos chestPos,
            java.util.function.Predicate<Block> filter
    ) {
        Block local = inv.consumeBlockForPlacement(filter);
        if (local != null) return local;
        Block fromSupply = consumeBlockFromBuilderSupply(level, filter);
        if (fromSupply != null) return fromSupply;
        return inv.consumeBlockForPlacement(filter, chestLevel, chestPos);
    }

    private Block consumeBlockFromBuilderSupply(ServerLevel level, java.util.function.Predicate<Block> filter) {
        ItemStack extracted = consumeItemFromBuilderSupply(level,
                s -> s.getItem() instanceof BlockItem bi && bi.getBlock() != Blocks.AIR && filter.test(bi.getBlock()));
        return (!extracted.isEmpty() && extracted.getItem() instanceof BlockItem bi) ? bi.getBlock() : null;
    }

    private ItemStack consumeItemFromBuilderSupply(ServerLevel level, java.util.function.Predicate<ItemStack> filter) {
        WorkArea area = earthling.resolveCurrentWorkArea(level);
        if (area == null || area.getType() != WorkAreaType.BUILDING || !area.hasStationPos()) {
            return ItemStack.EMPTY;
        }
        ServerLevel stationLevel = level.getServer().getLevel(
                ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(area.getDimension())));
        if (stationLevel == null || !stationLevel.isLoaded(area.getStationPos())) {
            return ItemStack.EMPTY;
        }
        if (!(stationLevel.getBlockEntity(area.getStationPos()) instanceof WorkStationBlockEntity stationBe)) {
            return ItemStack.EMPTY;
        }
        var buf = stationBe.getBuffer();
        for (int i = 0; i < WorkStationBlockEntity.BUFFER_SLOTS; i++) {
            ItemStack stack = buf.getStackInSlot(i);
            if (!stack.isEmpty() && filter.test(stack)) {
                ItemStack out = buf.extractItem(i, 1, false);
                if (!out.isEmpty()) {
                    stationBe.setChanged();
                    return out;
                }
            }
        }
        return ItemStack.EMPTY;
    }

    private void placeBlockInWorld(ServerLevel level, BlockPos pos, BlockState state) {
        if (state.blocksMotion() && (pos.equals(earthling.blockPosition()) || pos.equals(earthling.blockPosition().above()))) {
            earthling.setPos(earthling.getX(), pos.getY() + 1.01, earthling.getZ());
        }
        earthling.swing(InteractionHand.MAIN_HAND);
        level.setBlock(pos, state, Block.UPDATE_ALL);
        if (isCommonPreservableBuildBlock(state)
                && MysticMagicLogic.shouldPreserveBuildBlock(earthling.hasMysticFortuneHasteBuff(), level.random.nextDouble())) {
            earthling.getEarthlingInventory().insertItem(new ItemStack(state.getBlock().asItem()));
        }
        SoundType st = state.getSoundType(level, pos, earthling);
        level.playSound(null, pos, st.getPlaceSound(), SoundSource.BLOCKS, 0.7f, 1.0f);
        setWorkingOrScaredState();
        drainMood();
    }

    private static boolean isCommonPreservableBuildBlock(BlockState state) {
        return state.is(BlockTags.PLANKS)
                || state.is(BlockTags.LOGS)
                || state.is(BlockTags.DIRT)
                || state.is(BlockTags.BASE_STONE_OVERWORLD)
                || state.is(BlockTags.STONE_BRICKS)
                || state.getBlock() == Blocks.COBBLESTONE
                || state.getBlock() == Blocks.COBBLED_DEEPSLATE
                || state.getBlock() == Blocks.GLASS;
    }

    private boolean hasAdjacentLava(Level level, BlockPos pos) {
        for (Direction d : Direction.values()) {
            if (d == Direction.DOWN) continue;
            BlockPos n = pos.relative(d);
            if (level.isLoaded(n) && level.getFluidState(n).is(Fluids.LAVA)) {
                return true;
            }
        }
        return false;
    }

    private void drainMood() {
        float drain = EarthlingServerConfig.MOOD_DRAIN_PER_ACTION.get().floatValue();
        earthling.setMood(EarthlingMood.applyActionDrain(earthling.getMood(), drain));
    }

    private void resetBreaking() {
        if (breakingPos != null && earthling.level() instanceof ServerLevel sl && activeBlockId != -1) {
            sl.destroyBlockProgress(earthling.getId(), breakingPos, -1);
        }
        breakingPos = null;
        activeBlockId = -1;
        breakProgress = 0.0f;
        verifiedDestPos = null;
        verifiedDestAge = 0;
    }
}

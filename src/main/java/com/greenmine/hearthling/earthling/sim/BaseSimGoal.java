package com.greenmine.hearthling.earthling.sim;

import com.greenmine.hearthling.config.EarthlingServerConfig;
import com.greenmine.hearthling.earthling.EarthlingActionAnim;
import com.greenmine.hearthling.earthling.task.EarthlingTaskMode;
import com.greenmine.hearthling.earthling.task.EarthlingWorkState;
import com.greenmine.hearthling.earthling.task.TaskSettings;
import com.greenmine.hearthling.entity.EarthlingEntity;
import com.greenmine.hearthling.entity.EarthlingInventory;
import com.greenmine.hearthling.entity.EarthlingMood;
import com.greenmine.hearthling.entity.EarthlingVoiceController;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

/**
 * Autonomous AI Goal executing Farming, Cooking, Livestock, Mob Capture, and unified Base Sim routines.
 */
public final class BaseSimGoal extends Goal {
    private static final double ACTION_REACH_SQ = 3.6 * 3.6;
    private static final long TARGET_FAIL_COOLDOWN_TICKS = 100L;
    private static final int NAV_STALL_THRESHOLD_TICKS = 60;
    private static final int PAUSED_ERROR_RETRY_TICKS = 40;

    private enum NavStatus {
        REACHED,
        MOVING,
        STALLED
    }

    private final EarthlingEntity earthling;
    private final LivestockController livestockController = new LivestockController();
    private final FishingController fishingController = new FishingController();
    private final SimIdleRoutine idleRoutine = new SimIdleRoutine();
    private final SimTargetCooldownTracker targetCooldowns = new SimTargetCooldownTracker();
    private final Map<UUID, Long> areaPauseCooldownUntil = new HashMap<>();

    private int scanCooldown = 0;
    private int emptyScanStreak = 0;
    private int repathCooldown = 0;
    private int pausedErrorCooldown = 0;
    private SimChoreScheduler.ChoreType activeChore = SimChoreScheduler.ChoreType.IDLE_REST;
    private FarmingController.FarmTarget cachedFarmTarget;
    private ForestryController.ForestryTarget cachedForestryTarget;
    private CookingController.CookTarget cachedCookTarget;
    private BlacksmithController.BlacksmithTarget cachedBlacksmithTarget;
    private LivestockController.LivestockTarget cachedLivestockTarget;
    private LivingEntity cachedCaptureTarget;
    private StorageController.StorageTarget cachedStorageTarget;
    private FishingController.FishingTarget cachedFishingTarget;

    public BaseSimGoal(EarthlingEntity earthling) {
        this.earthling = earthling;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    public void invalidateState() {
        invalidateForAreaSwitch();
        targetCooldowns.clear();
        areaPauseCooldownUntil.clear();
    }

    /**
     * Resets transient active-chore and navigation state when switching Work Areas automatically,
     * while preserving per-target and per-area failure/pause cooldowns so blocked areas do not loop.
     */
    public void invalidateForAreaSwitch() {
        scanCooldown = 0;
        emptyScanStreak = 0;
        repathCooldown = 0;
        pausedErrorCooldown = 0;
        activeChore = SimChoreScheduler.ChoreType.IDLE_REST;
        cachedFarmTarget = null;
        cachedForestryTarget = null;
        cachedCookTarget = null;
        cachedBlacksmithTarget = null;
        cachedLivestockTarget = null;
        cachedCaptureTarget = null;
        cachedStorageTarget = null;
        cachedFishingTarget = null;
        targetCooldowns.resetNavigationTracking();
        fishingController.reset(earthling);
        idleRoutine.reset();
    }

    public boolean isPosCoolingDown(BlockPos pos, long gameTime) {
        return targetCooldowns.isCoolingDown(pos, gameTime);
    }

    public boolean isAreaPausedOnStorageError(UUID areaId, long gameTime) {
        if (areaId == null) return false;
        Long until = areaPauseCooldownUntil.get(areaId);
        if (until == null) return false;
        if (gameTime >= until) {
            areaPauseCooldownUntil.remove(areaId);
            return false;
        }
        return true;
    }

    @Override
    public boolean canUse() {
        TaskSettings settings = earthling.getTaskSettings();
        return settings.isTaskRunning() && settings.getMode().isBaseAutomationMode();
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public void stop() {
        earthling.getNavigation().stop();
        earthling.setSimActivity(SimActivity.NONE);
        fishingController.reset(earthling);
        TaskSettings settings = earthling.getTaskSettings();
        if (!settings.isTaskRunning() || !settings.getMode().isBaseAutomationMode()) {
            ItemStack carried = earthling.getCarriedCaptureOrb();
            if (!carried.isEmpty()) {
                ItemStack rem = earthling.getEarthlingInventory().insertItem(carried);
                earthling.setCarriedCaptureOrb(rem);
            }
        }
        if (earthling.level() instanceof ServerLevel sl) {
            if (!settings.isTaskRunning() || !settings.getMode().isBaseAutomationMode()) {
                earthling.releaseCarriedStorageItems(sl);
            }
            earthling.getLiftController().releaseAndCleanup(sl);
        }
    }

    @Override
    public void tick() {
        if (!(earthling.level() instanceof ServerLevel level)) return;
        TaskSettings settings = earthling.getTaskSettings();
        if (!settings.isTaskRunning() || !settings.getMode().isBaseAutomationMode()) {
            earthling.setSimActivity(SimActivity.NONE);
            earthling.setWorkState(EarthlingWorkState.IDLE);
            return;
        }

        // 1. Pause if exhausted
        if (EarthlingMood.isExhausted(earthling.getMood())) {
            earthling.setWorkState(EarthlingWorkState.PAUSED_LOW_MOOD);
            earthling.setSimActivity(SimActivity.NONE);
            earthling.notifyOwnerThrottled("msg.hearthling.alert.low_mood", EarthlingWorkState.PAUSED_LOW_MOOD);
            earthling.trySpeak(EarthlingVoiceController.VoiceCategory.LOW_MOOD);
            earthling.getNavigation().stop();
            return;
        }

        // 1b. Hold paused storage/tool error states stably without overwriting workState every tick
        if (earthling.getWorkState().isPausedError()) {
            if (pausedErrorCooldown > 0) {
                pausedErrorCooldown--;
                earthling.getNavigation().stop();
                return;
            }
        } else {
            pausedErrorCooldown = 0;
        }

        BlockPos origin = earthling.getWorkOrigin();
        if (origin.equals(BlockPos.ZERO)) {
            origin = earthling.blockPosition();
            earthling.setWorkOrigin(origin);
        }
        int effectiveRadius = Math.min(settings.getBaseRadius(), EarthlingServerConfig.MAX_BASE_AUTOMATION_RADIUS.get());

        // 3. Always finish delivering a carried captured mob first!
        if (MobCaptureController.isCarryingCapturedMob(earthling)) {
            earthling.setSimActivity(SimActivity.TRANSPORTING_MOB);
            earthling.setWorkState(EarthlingWorkState.WORKING);
            BlockPos penPos = MobCaptureController.resolvePenPos(earthling, settings, origin);
            if (!settings.isCaptureReleaseAtPen()) {
                if (MobCaptureController.deliverCarriedMob(level, earthling, settings, penPos)) {
                    drainSimMood();
                }
                return;
            }
            Vec3 penCenter = Vec3.atCenterOf(penPos);
            if (navigateToward(level, penCenter, ACTION_REACH_SQ)) {
                if (MobCaptureController.deliverCarriedMob(level, earthling, settings, penPos)) {
                    drainSimMood();
                    scanCooldown = 5;
                }
            }
            return;
        }

        // 3b. Finish delivering any carried storage haul items before starting new chores
        if (!earthling.getCarriedStorageItems().isEmpty()) {
            StorageController.StorageTarget deliverTarget = (cachedStorageTarget != null
                    && cachedStorageTarget.type() == StorageController.TargetType.DELIVER_HAUL)
                    ? cachedStorageTarget
                    : StorageController.findNextTarget(level, earthling, settings, origin, effectiveRadius);
            if (deliverTarget != null && deliverTarget.type() == StorageController.TargetType.DELIVER_HAUL) {
                cachedStorageTarget = deliverTarget;
                earthling.setSimActivity(SimActivity.MANAGING_STORAGE);
                earthling.setWorkState(EarthlingWorkState.WORKING);
                if (navigateToward(level, Vec3.atCenterOf(deliverTarget.pos()), ACTION_REACH_SQ)) {
                    if (StorageController.executeTarget(level, earthling, settings, deliverTarget)) {
                        drainSimMood();
                    }
                    cachedStorageTarget = null;
                    scanCooldown = 1;
                }
                return;
            }
        }

        // 4. Refresh chore targets periodically (faster with Haste infusion, backs off when idle)
        if (--scanCooldown <= 0) {
            if (activeChore == SimChoreScheduler.ChoreType.FISH
                    && settings.getMode() == EarthlingTaskMode.FISH
                    && fishingController.isCasting()
                    && cachedFishingTarget != null) {
                scanCooldown = 10;
            } else {
                refreshChoreSelection(level, settings, origin, effectiveRadius);
                if (activeChore == SimChoreScheduler.ChoreType.IDLE_REST) {
                    emptyScanStreak++;
                    scanCooldown = Math.min(60, 20 << Math.min(2, emptyScanStreak - 1));
                } else {
                    emptyScanStreak = 0;
                    StationCopperBoostService.isStationBoostReady(level, earthling, earthling.resolveCurrentWorkArea(level));
                    scanCooldown = Math.max(4, Math.round(12.0f / Math.max(1.0f, earthling.getWorkSpeedMultiplier())));
                }
            }
        }

        // 5. Execute active chore
        switch (activeChore) {
            case COLLECT_COOKED -> {
                if (cachedCookTarget == null) { scanCooldown = 0; return; }
                CookingController.CookTarget target = cachedCookTarget;
                executeTargetedChore(level, SimActivity.COOKING, target.pos(),
                        () -> CookingController.executeTarget(level, earthling, settings, target),
                        () -> cachedCookTarget = null, 2);
            }
            case LIVESTOCK -> {
                if (cachedLivestockTarget == null || !cachedLivestockTarget.isTargetValid(level)) {
                    cachedLivestockTarget = null;
                    scanCooldown = 0;
                    return;
                }
                boolean isHarvest = cachedLivestockTarget.actionType().isHarvestAction();
                earthling.setSimActivity(isHarvest ? SimActivity.HARVESTING_LIVESTOCK : SimActivity.FEEDING_LIVESTOCK);
                earthling.setWorkState(EarthlingWorkState.WORKING);
                Vec3 animalPos = cachedLivestockTarget.targetPosition(level);
                if (navigateToward(level, animalPos, ACTION_REACH_SQ)) {
                    if (livestockController.executeTarget(level, earthling, settings, cachedLivestockTarget)) {
                        drainSimMood();
                    }
                    cachedLivestockTarget = null;
                    scanCooldown = 2;
                }
            }
            case FARM -> {
                if (cachedFarmTarget == null) {
                    scanCooldown = 0;
                    return;
                }
                earthling.setSimActivity(SimActivity.FARMING);
                earthling.setWorkState(EarthlingWorkState.WORKING);
                BlockPos farmPos = cachedFarmTarget.pos();
                NavStatus nav = navigateTowardWithStallCheck(level, Vec3.atCenterOf(farmPos), ACTION_REACH_SQ, farmPos);
                if (nav == NavStatus.STALLED) {
                    targetCooldowns.markFailed(farmPos, level.getGameTime(), TARGET_FAIL_COOLDOWN_TICKS);
                    cachedFarmTarget = null;
                    scanCooldown = 0;
                } else if (nav == NavStatus.REACHED) {
                    boolean ok = FarmingController.executeTarget(level, earthling, settings, cachedFarmTarget);
                    if (ok) {
                        drainSimMood();
                        targetCooldowns.resetNavigationTracking();
                        scanCooldown = 2;
                    } else {
                        handleTargetExecutionFailure(level, farmPos);
                        scanCooldown = 0;
                    }
                    cachedFarmTarget = null;
                }
            }
            case FORESTRY -> {
                if (cachedForestryTarget == null) {
                    scanCooldown = 0;
                    return;
                }
                earthling.setSimActivity(SimActivity.CHOPPING);
                earthling.setWorkState(EarthlingWorkState.WORKING);
                if (navigateToward(level, Vec3.atCenterOf(cachedForestryTarget.logPos()), ACTION_REACH_SQ)) {
                    if (ForestryController.executeTarget(level, earthling, settings, cachedForestryTarget)) {
                        drainSimMood();
                    }
                    cachedForestryTarget = null;
                    scanCooldown = Math.max(1, Math.round(3.0f / Math.max(1.0f, earthling.getWorkSpeedMultiplier())));
                }
            }
            case LOAD_COOKING -> {
                if (cachedCookTarget == null) { scanCooldown = 0; return; }
                CookingController.CookTarget target = cachedCookTarget;
                executeTargetedChore(level, SimActivity.COOKING, target.pos(),
                        () -> CookingController.executeTarget(level, earthling, settings, target),
                        () -> cachedCookTarget = null, 4);
            }
            case CAPTURE -> {
                if (cachedCaptureTarget == null || !cachedCaptureTarget.isAlive()) {
                    cachedCaptureTarget = null;
                    scanCooldown = 0;
                    return;
                }
                if (!MobCaptureController.hasEmptyOrbAvailable(level, earthling)) {
                    earthling.setWorkState(EarthlingWorkState.PAUSED_NO_ORB);
                    earthling.setSimActivity(SimActivity.CAPTURING_MOB);
                    earthling.notifyOwnerThrottled("msg.hearthling.alert.no_orb", EarthlingWorkState.PAUSED_NO_ORB);
                    earthling.getNavigation().stop();
                    return;
                }
                earthling.setSimActivity(SimActivity.CAPTURING_MOB);
                earthling.setWorkState(EarthlingWorkState.WORKING);
                if (navigateToward(level, cachedCaptureTarget.position(), ACTION_REACH_SQ)) {
                    if (MobCaptureController.captureTarget(level, earthling, settings, cachedCaptureTarget)) {
                        drainSimMood();
                    }
                    cachedCaptureTarget = null;
                    scanCooldown = 4;
                }
            }
            case MANAGE_STORAGE -> {
                if (cachedStorageTarget == null) {
                    scanCooldown = 0;
                    return;
                }
                earthling.setSimActivity(SimActivity.MANAGING_STORAGE);
                earthling.setWorkState(EarthlingWorkState.WORKING);
                Vec3 dest = Vec3.atCenterOf(cachedStorageTarget.pos());
                if (cachedStorageTarget.type() == StorageController.TargetType.PICKUP_DROP
                        && cachedStorageTarget.dropEntityId() != null
                        && level.getEntity(cachedStorageTarget.dropEntityId()) instanceof net.minecraft.world.entity.item.ItemEntity ie
                        && ie.isAlive()) {
                    dest = ie.position();
                }
                if (navigateToward(level, dest, ACTION_REACH_SQ)) {
                    if (StorageController.executeTarget(level, earthling, settings, cachedStorageTarget)) {
                        drainSimMood();
                    }
                    cachedStorageTarget = null;
                    scanCooldown = !earthling.getCarriedStorageItems().isEmpty() ? 0 : 2;
                }
            }
            case COLLECT_SMELTED, REPAIR_GEAR, CRAFT_NEEDED_GEAR, LOAD_SMELTING -> {
                if (cachedBlacksmithTarget == null) { scanCooldown = 0; return; }
                BlacksmithController.BlacksmithTarget target = cachedBlacksmithTarget;
                int cd = activeChore == SimChoreScheduler.ChoreType.COLLECT_SMELTED ? 2 : 4;
                executeTargetedChore(level, SimActivity.SMITHING, target.pos(),
                        () -> BlacksmithController.executeTarget(level, earthling, settings, target),
                        () -> cachedBlacksmithTarget = null, cd);
            }
            case FISH -> {
                if (cachedFishingTarget == null) {
                    fishingController.reset(earthling);
                    scanCooldown = 0;
                    return;
                }
                earthling.setSimActivity(SimActivity.FISHING);
                earthling.setWorkState(EarthlingWorkState.WORKING);
                if (navigateToward(level, Vec3.atCenterOf(cachedFishingTarget.standPos()), 3.2D)) {
                    if (fishingController.tickFishing(level, earthling, settings, cachedFishingTarget)) {
                        drainSimMood();
                        cachedFishingTarget = null;
                        scanCooldown = 2;
                    } else if (earthling.getWorkState().isPausedError()) {
                        pausedErrorCooldown = PAUSED_ERROR_RETRY_TICKS;
                        earthling.setSimActivity(SimActivity.NONE);
                        earthling.getNavigation().stop();
                    }
                } else if (fishingController.isCasting()) {
                    fishingController.reset(earthling);
                }
            }
            case IDLE_REST -> {
                fishingController.reset(earthling);
                idleRoutine.tick(level, earthling, origin, effectiveRadius);
            }
        }
    }

    private void refreshChoreSelection(ServerLevel level, TaskSettings settings, BlockPos origin, int radius) {
        EarthlingTaskMode mode = settings.getMode();
        long gameTime = level.getGameTime();
        targetCooldowns.pruneExpired(gameTime);
        areaPauseCooldownUntil.entrySet().removeIf(entry -> gameTime >= entry.getValue());
        Predicate<BlockPos> skipPos = pos -> targetCooldowns.isCoolingDown(pos, gameTime);

        CookingController.CookTarget collectCook = null;
        CookingController.CookTarget loadCook = null;
        BlacksmithController.BlacksmithTarget collectSmelt = null;
        BlacksmithController.BlacksmithTarget repairGear = null;
        BlacksmithController.BlacksmithTarget craftGear = null;
        BlacksmithController.BlacksmithTarget loadSmelt = null;
        LivestockController.LivestockTarget livestockTarget = null;
        FarmingController.FarmTarget farmTarget = null;
        ForestryController.ForestryTarget forestryTarget = null;
        LivingEntity captureTarget = null;
        StorageController.StorageTarget storageTarget = null;
        FishingController.FishingTarget fishingTarget = null;

        boolean checkCook = mode == EarthlingTaskMode.COOK || (mode == EarthlingTaskMode.BASE_SIM && settings.isSimEnableCook());
        boolean checkBlacksmith = mode == EarthlingTaskMode.BLACKSMITH || (mode == EarthlingTaskMode.BASE_SIM && settings.isSimEnableBlacksmith());
        boolean checkLivestock = mode == EarthlingTaskMode.LIVESTOCK || (mode == EarthlingTaskMode.BASE_SIM && settings.isSimEnableLivestock());
        boolean checkFarm = mode == EarthlingTaskMode.FARM || (mode == EarthlingTaskMode.BASE_SIM && settings.isSimEnableFarm());
        boolean checkForestry = mode == EarthlingTaskMode.FORESTRY;
        boolean checkCapture = mode == EarthlingTaskMode.CAPTURE || (mode == EarthlingTaskMode.BASE_SIM && settings.isSimEnableCapture());
        boolean checkStorage = mode == EarthlingTaskMode.MANAGE_STORAGE || (mode == EarthlingTaskMode.BASE_SIM && settings.isSimEnableStorage());
        boolean checkFish = mode == EarthlingTaskMode.FISH;

        // Evaluate strictly in SimChoreScheduler priority order and short-circuit on the first match
        if (checkCook) {
            collectCook = CookingController.findCollectTarget(level, earthling, origin, radius, skipPos);
        }
        boolean found = collectCook != null;
        if (!found && checkBlacksmith) {
            collectSmelt = BlacksmithController.findCollectTarget(level, earthling, origin, radius, skipPos);
            found = collectSmelt != null;
        }
        if (!found && checkLivestock) {
            livestockTarget = livestockController.findNextTarget(level, earthling, settings, origin, radius);
            found = livestockTarget != null;
        }
        if (!found && checkFarm) {
            farmTarget = FarmingController.findNextTarget(
                    level, earthling, settings, origin, radius,
                    skipPos
            );
            found = farmTarget != null;
        }
        if (!found && checkForestry) {
            forestryTarget = ForestryController.findNextTarget(level, earthling, settings, origin, radius);
            found = forestryTarget != null;
        }
        if (!found && checkCook) {
            loadCook = CookingController.findLoadTarget(level, earthling, settings, origin, radius, skipPos);
            found = loadCook != null;
        }
        if (!found && checkBlacksmith) {
            repairGear = BlacksmithController.findRepairTarget(level, earthling, origin, radius, skipPos);
            found = repairGear != null;
        }
        if (!found && checkBlacksmith) {
            craftGear = BlacksmithController.findCraftTarget(level, earthling, origin, radius, skipPos);
            found = craftGear != null;
        }
        if (!found && checkBlacksmith) {
            loadSmelt = BlacksmithController.findLoadTarget(level, earthling, origin, radius, skipPos);
            found = loadSmelt != null;
        }
        if (!found && checkCapture) {
            captureTarget = MobCaptureController.findCaptureTarget(level, earthling, settings, origin, radius);
            found = captureTarget != null;
        }
        if (!found && checkStorage) {
            storageTarget = StorageController.findNextTarget(level, earthling, settings, origin, radius);
            found = storageTarget != null;
        }
        if (!found && checkFish) {
            fishingTarget = FishingController.findNextTarget(level, earthling, origin, radius);
        }

        SimChoreScheduler.ChoreReadiness readiness = new SimChoreScheduler.ChoreReadiness(
                collectCook != null,
                livestockTarget != null,
                farmTarget != null,
                loadCook != null,
                captureTarget != null,
                forestryTarget != null,
                storageTarget != null,
                collectSmelt != null,
                repairGear != null,
                craftGear != null,
                loadSmelt != null,
                fishingTarget != null
        );
        activeChore = SimChoreScheduler.selectNextChore(mode, settings, readiness);
        cachedCookTarget = activeChore == SimChoreScheduler.ChoreType.COLLECT_COOKED ? collectCook
                : (activeChore == SimChoreScheduler.ChoreType.LOAD_COOKING ? loadCook : null);
        cachedBlacksmithTarget = switch (activeChore) {
            case COLLECT_SMELTED -> collectSmelt;
            case REPAIR_GEAR -> repairGear;
            case CRAFT_NEEDED_GEAR -> craftGear;
            case LOAD_SMELTING -> loadSmelt;
            default -> null;
        };
        cachedLivestockTarget = activeChore == SimChoreScheduler.ChoreType.LIVESTOCK ? livestockTarget : null;
        cachedFarmTarget = activeChore == SimChoreScheduler.ChoreType.FARM ? farmTarget : null;
        cachedForestryTarget = activeChore == SimChoreScheduler.ChoreType.FORESTRY ? forestryTarget : null;
        cachedCaptureTarget = activeChore == SimChoreScheduler.ChoreType.CAPTURE ? captureTarget : null;
        cachedStorageTarget = activeChore == SimChoreScheduler.ChoreType.MANAGE_STORAGE ? storageTarget : null;
        cachedFishingTarget = activeChore == SimChoreScheduler.ChoreType.FISH ? fishingTarget : null;
    }

    private void executeTargetedChore(
            ServerLevel level,
            SimActivity activity,
            BlockPos pos,
            BooleanSupplier action,
            Runnable clearTarget,
            int successScanCooldown
    ) {
        earthling.setSimActivity(activity);
        earthling.setWorkState(EarthlingWorkState.WORKING);
        NavStatus nav = navigateTowardWithStallCheck(level, Vec3.atCenterOf(pos), ACTION_REACH_SQ, pos);
        if (nav == NavStatus.STALLED) {
            targetCooldowns.markFailed(pos, level.getGameTime(), TARGET_FAIL_COOLDOWN_TICKS);
            com.greenmine.hearthling.settlement.WorkArea activeArea = earthling.resolveCurrentWorkArea(level);
            if (activeArea != null) {
                earthling.invalidatePendingWorkCache(activeArea.getId());
            }
            clearTarget.run();
            scanCooldown = 0;
        } else if (nav == NavStatus.REACHED) {
            if (action.getAsBoolean()) {
                drainSimMood();
                targetCooldowns.resetNavigationTracking();
                scanCooldown = successScanCooldown;
            } else {
                handleTargetExecutionFailure(level, pos);
                scanCooldown = 0;
            }
            clearTarget.run();
        }
    }

    private void handleTargetExecutionFailure(ServerLevel level, BlockPos targetPos) {
        targetCooldowns.resetNavigationTracking();
        com.greenmine.hearthling.settlement.WorkArea activeArea = earthling.resolveCurrentWorkArea(level);
        if (activeArea != null) {
            earthling.invalidatePendingWorkCache(activeArea.getId());
        }
        if (earthling.getWorkState().isPausedError()) {
            pausedErrorCooldown = PAUSED_ERROR_RETRY_TICKS;
            earthling.getNavigation().stop();
            if (activeArea != null) {
                areaPauseCooldownUntil.put(activeArea.getId(), level.getGameTime() + TARGET_FAIL_COOLDOWN_TICKS);
            }
            if (targetPos != null) {
                targetCooldowns.markFailed(targetPos, level.getGameTime(), TARGET_FAIL_COOLDOWN_TICKS);
            }
        } else if (targetPos != null) {
            targetCooldowns.markFailed(targetPos, level.getGameTime(), TARGET_FAIL_COOLDOWN_TICKS);
        }
    }

    private NavStatus navigateTowardWithStallCheck(ServerLevel level, Vec3 targetCenter, double reachSq, BlockPos stallPos) {
        if (navigateToward(level, targetCenter, reachSq)) {
            targetCooldowns.resetNavigationTracking();
            return NavStatus.REACHED;
        }
        if (stallPos != null) {
            double distSq = earthling.distanceToSqr(targetCenter.x, targetCenter.y, targetCenter.z);
            if (targetCooldowns.recordNavigationProgress(
                    stallPos, distSq, earthling.getLiftController().isControllingMovement(), NAV_STALL_THRESHOLD_TICKS)) {
                targetCooldowns.resetNavigationTracking();
                earthling.getNavigation().stop();
                return NavStatus.STALLED;
            }
        }
        return NavStatus.MOVING;
    }

    private boolean navigateToward(ServerLevel level, Vec3 targetCenter, double reachSq) {
        earthling.getLookControl().setLookAt(targetCenter.x, targetCenter.y, targetCenter.z);
        double distSq = earthling.distanceToSqr(targetCenter.x, targetCenter.y, targetCenter.z);
        if (distSq <= reachSq) {
            earthling.getNavigation().stop();
            return true;
        }
        if (earthling.getLiftController().isControllingMovement()) {
            return false;
        }
        if (--repathCooldown <= 0) {
            repathCooldown = 10;
            boolean moved = earthling.getNavigation().moveTo(targetCenter.x, targetCenter.y, targetCenter.z, 1.05);
            net.minecraft.world.level.pathfinder.Path navPath = earthling.getNavigation().getPath();
            boolean blockedAtBarrier = !moved
                    || earthling.getNavigation().isStuck()
                    || (earthling.getNavigation().isDone() && distSq > reachSq)
                    || (navPath != null && !navPath.canReach() && earthling.getNavigation().isDone());
            if (blockedAtBarrier) {
                if ((targetCenter.y - earthling.getY()) >= 1.6) {
                    earthling.getLiftController().tryLiftToward(level, targetCenter, false);
                } else {
                    earthling.getLiftController().tryVaultFenceToward(level, targetCenter);
                }
            }
        }
        return false;
    }

    private void drainSimMood() {
        float drain = EarthlingServerConfig.MOOD_DRAIN_PER_ACTION.get().floatValue() * 0.5f;
        earthling.setMood(EarthlingMood.applyActionDrain(earthling.getMood(), drain));
    }
}

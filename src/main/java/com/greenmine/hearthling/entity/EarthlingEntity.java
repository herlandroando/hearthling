package com.greenmine.hearthling.entity;

import com.greenmine.hearthling.HearthlingMod;
import com.greenmine.hearthling.client.render.EarthlingAnimState;
import com.greenmine.hearthling.config.EarthlingServerConfig;
import com.greenmine.hearthling.earthling.EarthlingActionAnim;
import com.greenmine.hearthling.earthling.mobility.EarthlingGroundNavigation;
import com.greenmine.hearthling.earthling.mobility.EarthlingRopeTravelController;
import com.greenmine.hearthling.earthling.mobility.GateTraversalController;
import com.greenmine.hearthling.earthling.mobility.GolemLiftController;
import com.greenmine.hearthling.earthling.mobility.GolemLiftMode;
import com.greenmine.hearthling.earthling.sim.BaseSimGoal;
import com.greenmine.hearthling.earthling.sim.BlacksmithController;
import com.greenmine.hearthling.earthling.sim.ForestryController;
import com.greenmine.hearthling.earthling.sim.SimActivity;
import com.greenmine.hearthling.earthling.sim.StorageController;
import com.greenmine.hearthling.earthling.sim.StoragePlanner;
import com.greenmine.hearthling.earthling.task.CopperDrillLogic;
import com.greenmine.hearthling.earthling.task.EarthlingDropSnatchGoal;
import com.greenmine.hearthling.earthling.task.EarthlingTaskMode;
import com.greenmine.hearthling.earthling.task.EarthlingWorkGoal;
import com.greenmine.hearthling.earthling.task.EarthlingWorkState;
import com.greenmine.hearthling.earthling.task.GuardCombatLogic;
import com.greenmine.hearthling.earthling.task.GuardGoal;
import com.greenmine.hearthling.earthling.task.HostileTargetHelper;
import com.greenmine.hearthling.earthling.task.MiningTaskPlanner;
import com.greenmine.hearthling.earthling.task.MultiWorkScheduler;
import com.greenmine.hearthling.earthling.task.MysticGoal;
import com.greenmine.hearthling.earthling.task.PlanStep;
import com.greenmine.hearthling.earthling.task.RoamingMinePlanner;
import com.greenmine.hearthling.earthling.task.StairTaskPlanner;
import com.greenmine.hearthling.earthling.task.TaskSettings;
import com.greenmine.hearthling.earthling.task.WayTaskPlanner;
import com.greenmine.hearthling.item.MysticStaffHelper;
import com.greenmine.hearthling.item.MysticStaffItem;
import com.greenmine.hearthling.settlement.BrightAuraService;
import com.greenmine.hearthling.settlement.ChunkBlockEntityScanner;
import com.greenmine.hearthling.settlement.MineShaftGateRecord;
import com.greenmine.hearthling.settlement.MobileBrightAuraHandler;
import com.greenmine.hearthling.settlement.MysticSpellFocus;
import com.greenmine.hearthling.settlement.EarthlingRecord;
import com.greenmine.hearthling.settlement.GuardDutyMode;
import com.greenmine.hearthling.settlement.SupportDutyMode;
import com.greenmine.hearthling.settlement.BlacksmithMaterialFilter;
import com.greenmine.hearthling.settlement.CookItemFilter;
import com.greenmine.hearthling.settlement.FarmCropFilter;
import com.greenmine.hearthling.settlement.FishingLootFilter;
import com.greenmine.hearthling.settlement.HpUpgradeTier;
import com.greenmine.hearthling.settlement.InfusionTrack;
import com.greenmine.hearthling.settlement.PlayerSettlement;
import com.greenmine.hearthling.settlement.SettlementSavedData;
import com.greenmine.hearthling.settlement.StationCopperBoostLogic;
import com.greenmine.hearthling.settlement.TotemRitualService;
import com.greenmine.hearthling.settlement.WorkArea;
import com.greenmine.hearthling.settlement.WorkAreaChestResolver;
import com.greenmine.hearthling.settlement.WorkAreaType;
import com.greenmine.hearthling.inventory.EarthlingMenu;
import com.greenmine.hearthling.inventory.LinkedChestMenu;
import com.greenmine.hearthling.inventory.RemoteStorageMenu;
import com.greenmine.hearthling.network.S2CEarthlingAlertPacket;
import com.greenmine.hearthling.registry.ModMenus;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.Nameable;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Summonable Earthling companion entity with 12-slot Tooling & Supplies inventory,
 * Mood system, Linked Chest harvest routing, and 4 work modes.
 */
public final class EarthlingEntity extends PathfinderMob implements OwnableEntity {
    private static final EntityDataAccessor<Optional<UUID>> OWNER_UUID =
            SynchedEntityData.defineId(EarthlingEntity.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<Optional<UUID>> TOTEM_UID =
            SynchedEntityData.defineId(EarthlingEntity.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<Float> MOOD =
            SynchedEntityData.defineId(EarthlingEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> WORK_STATE =
            SynchedEntityData.defineId(EarthlingEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> ACTIVE_TASK =
            SynchedEntityData.defineId(EarthlingEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> ACTIVE_TOOL_SLOT =
            SynchedEntityData.defineId(EarthlingEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<BlockPos> WORK_ORIGIN =
            SynchedEntityData.defineId(EarthlingEntity.class, EntityDataSerializers.BLOCK_POS);
    private static final EntityDataAccessor<Direction> WORK_DIRECTION =
            SynchedEntityData.defineId(EarthlingEntity.class, EntityDataSerializers.DIRECTION);
    private static final EntityDataAccessor<Optional<BlockPos>> LINKED_CHEST_POS =
            SynchedEntityData.defineId(EarthlingEntity.class, EntityDataSerializers.OPTIONAL_BLOCK_POS);
    private static final EntityDataAccessor<String> LINKED_CHEST_DIM =
            SynchedEntityData.defineId(EarthlingEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<CompoundTag> TASK_SETTINGS_TAG =
            SynchedEntityData.defineId(EarthlingEntity.class, EntityDataSerializers.COMPOUND_TAG);
    private static final EntityDataAccessor<Integer> LIFT_MODE =
            SynchedEntityData.defineId(EarthlingEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> GRAPPLE_ACTIVE =
            SynchedEntityData.defineId(EarthlingEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Float> GRAPPLE_X =
            SynchedEntityData.defineId(EarthlingEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> GRAPPLE_Y =
            SynchedEntityData.defineId(EarthlingEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> GRAPPLE_Z =
            SynchedEntityData.defineId(EarthlingEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> SIM_ACTIVITY =
            SynchedEntityData.defineId(EarthlingEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> ACTION_ANIM =
            SynchedEntityData.defineId(EarthlingEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> ACTION_ANIM_ID =
            SynchedEntityData.defineId(EarthlingEntity.class, EntityDataSerializers.INT);
    public enum SpeechStyle {
        NORMAL,
        ALERT_RED,
        SCARED_BLUE;

        public static SpeechStyle byIndex(int idx) {
            SpeechStyle[] vals = values();
            if (idx < 0 || idx >= vals.length) return NORMAL;
            return vals[idx];
        }
    }

    private static final EntityDataAccessor<Optional<UUID>> RECORD_ID =
            SynchedEntityData.defineId(EarthlingEntity.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<Boolean> IS_SCARED =
            SynchedEntityData.defineId(EarthlingEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> GUARD_ALERT_TICKS =
            SynchedEntityData.defineId(EarthlingEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<String> SPEECH_BUBBLE_TEXT =
            SynchedEntityData.defineId(EarthlingEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> SPEECH_BUBBLE_TICKS =
            SynchedEntityData.defineId(EarthlingEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> SPEECH_BUBBLE_STYLE =
            SynchedEntityData.defineId(EarthlingEntity.class, EntityDataSerializers.INT);

    private static final EntityDataAccessor<ItemStack> ACTION_ANIM_ITEM =
            SynchedEntityData.defineId(EarthlingEntity.class, EntityDataSerializers.ITEM_STACK);
    private static final EntityDataAccessor<ItemStack> CARRIED_STORAGE_DISPLAY =
            SynchedEntityData.defineId(EarthlingEntity.class, EntityDataSerializers.ITEM_STACK);
    private static final EntityDataAccessor<Integer> ACTIVE_WORK_ROLE =
            SynchedEntityData.defineId(EarthlingEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> IS_MINER_ACTIVE =
            SynchedEntityData.defineId(EarthlingEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> ARCANE_CHARGE =
            SynchedEntityData.defineId(EarthlingEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DRILL_CHARGE =
            SynchedEntityData.defineId(EarthlingEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> MYSTIC_BUFF_MASK =
            SynchedEntityData.defineId(EarthlingEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> FISHING_BOBBER_ACTIVE =
            SynchedEntityData.defineId(EarthlingEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Float> FISHING_BOBBER_X =
            SynchedEntityData.defineId(EarthlingEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> FISHING_BOBBER_Y =
            SynchedEntityData.defineId(EarthlingEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> FISHING_BOBBER_Z =
            SynchedEntityData.defineId(EarthlingEntity.class, EntityDataSerializers.FLOAT);

    private static final ResourceLocation MYSTIC_WARD_ARMOR_MOD_ID =
            ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "mystic_ward_armor");
    private static final ResourceLocation MYSTIC_WARD_KB_MOD_ID =
            ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "mystic_ward_kb");

    private record CachedPendingWork(long tick, boolean hasWork) {}
    private record CachedAreaChest(long tick, BlockPos pos) {}
    private static final long PENDING_WORK_CACHE_TTL_TICKS = 80L;
    private static final long SCANNED_CHEST_CACHE_TTL_TICKS = 100L;

    private final EarthlingInventory inventory = new EarthlingInventory();
    private final TaskSettings taskSettings = new TaskSettings();
    private final GolemLiftController liftController = new GolemLiftController(this);
    private final EarthlingRopeTravelController ropeTravelController = new EarthlingRopeTravelController(this);
    private final GateTraversalController gateTraversal = new GateTraversalController(this);
    private final EarthlingAnimState animState = new EarthlingAnimState();
    private final EarthlingVoiceController voiceController = new EarthlingVoiceController();
    private EarthlingWorkGoal workGoal;
    private BaseSimGoal simGoal;
    private GuardGoal guardGoal;
    private MysticGoal mysticGoal;
    private int mysticVitalityHealTicks = 0;
    private int mysticHarvestFlockTicks = 0;
    private int mysticFortuneHasteTicks = 0;
    private int mysticValorWardTicks = 0;
    private ItemStack carriedCaptureOrb = ItemStack.EMPTY;
    private final List<ItemStack> carriedStorageItems = new java.util.ArrayList<>();
    private EarthlingWorkState lastAlertState = null;
    private long lastAlertTick = -1000L;
    private int actionAnimTicksRemaining = 0;
    private LivingEntity urgentGuardTarget = null;
    private long lastWorkBubbleTick = -200L;
    private long lastNeedsCookedBubbleTick = -200L;
    private int autoEatCheckCooldown = 0;
    private boolean ownerWasNearby = false;
    private int ownerAwayTicks = 200;
    private FarmCropFilter activeFarmCropFilter = FarmCropFilter.ANY;
    private CookItemFilter activeCookItemFilter = CookItemFilter.ANY;
    private CookItemFilter activeSmeltItemFilter = CookItemFilter.ANY;
    private BlacksmithMaterialFilter activeBlacksmithMaterialFilter = BlacksmithMaterialFilter.DEFAULT;
    private FishingLootFilter activeFishingLootFilter = FishingLootFilter.ALL;
    private UUID cachedActiveWorkAreaId = null;
    private UUID cachedActiveMineGateId = null;
    private boolean probingAreaChest = false;
    private BlockPos probeLinkedChestPos = null;
    private String probeLinkedChestDim = "";
    private final java.util.Set<UUID> completedMineGateIds = new java.util.HashSet<>();
    private final java.util.Map<UUID, CachedPendingWork> pendingWorkCache = new java.util.HashMap<>();
    private final java.util.Map<UUID, CachedAreaChest> scannedAreaChestCache = new java.util.HashMap<>();
    private final java.util.Map<UUID, CachedAreaChest> scannedGateChestCache = new java.util.HashMap<>();
    private List<BlockPos> cachedSettlementStorageChests = null;
    private long cachedSettlementStorageChestsTick = -100L;
    private String cachedSettlementStorageChestsDim = "";
    private List<BlockPos> cachedExtraCandidateChests = null;
    private long cachedExtraCandidateChestsTick = -100L;
    private String cachedExtraCandidateChestsDim = "";
    private int hasteTier = 0;
    private int aegisTier = 0;
    private static final ResourceLocation COPPER_STATION_SPEED_MOD_ID =
            ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "copper_station_boost");
    private boolean activeStationCopperBoost = false;
    private final java.util.Map<UUID, Long> stationCopperRefillMissTick = new java.util.HashMap<>();
    private long lastStationCopperEmptyBubbleTick = -1000L;

    public EarthlingEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        this.setPersistenceRequired();
        this.setPathfindingMalus(PathType.LAVA, -1.0F);
        this.setPathfindingMalus(PathType.DANGER_FIRE, 16.0F);
        this.inventory.setOnChangeCallback(this::syncHeldTool);
        this.inventory.setExtraStorageChestsSupplier(() ->
                level() instanceof ServerLevel sl ? getExtraCandidateChests(sl) : List.of());
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 30.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.30D)
                .add(Attributes.FOLLOW_RANGE, 32.0D);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(OWNER_UUID, Optional.empty());
        builder.define(TOTEM_UID, Optional.empty());
        builder.define(MOOD, 100.0F);
        builder.define(WORK_STATE, EarthlingWorkState.IDLE.ordinal());
        builder.define(ACTIVE_TASK, EarthlingTaskMode.IDLE_FOLLOW.ordinal());
        builder.define(ACTIVE_TOOL_SLOT, -1);
        builder.define(WORK_ORIGIN, BlockPos.ZERO);
        builder.define(WORK_DIRECTION, Direction.NORTH);
        builder.define(LINKED_CHEST_POS, Optional.empty());
        builder.define(LINKED_CHEST_DIM, "");
        builder.define(TASK_SETTINGS_TAG, new CompoundTag());
        builder.define(LIFT_MODE, GolemLiftMode.NONE.ordinal());
        builder.define(GRAPPLE_ACTIVE, false);
        builder.define(GRAPPLE_X, 0.0F);
        builder.define(GRAPPLE_Y, 0.0F);
        builder.define(GRAPPLE_Z, 0.0F);
        builder.define(SIM_ACTIVITY, SimActivity.NONE.ordinal());
        builder.define(ACTION_ANIM, EarthlingActionAnim.NONE.ordinal());
        builder.define(ACTION_ANIM_ID, 0);
        builder.define(ACTION_ANIM_ITEM, ItemStack.EMPTY);
        builder.define(CARRIED_STORAGE_DISPLAY, ItemStack.EMPTY);
        builder.define(RECORD_ID, Optional.empty());
        builder.define(IS_SCARED, false);
        builder.define(GUARD_ALERT_TICKS, 0);
        builder.define(SPEECH_BUBBLE_TEXT, "");
        builder.define(SPEECH_BUBBLE_TICKS, 0);
        builder.define(SPEECH_BUBBLE_STYLE, SpeechStyle.NORMAL.ordinal());
        builder.define(ACTIVE_WORK_ROLE, -1);
        builder.define(IS_MINER_ACTIVE, false);
        builder.define(ARCANE_CHARGE, 0);
        builder.define(DRILL_CHARGE, 0);
        builder.define(MYSTIC_BUFF_MASK, 0);
        builder.define(FISHING_BOBBER_ACTIVE, false);
        builder.define(FISHING_BOBBER_X, 0.0F);
        builder.define(FISHING_BOBBER_Y, 0.0F);
        builder.define(FISHING_BOBBER_Z, 0.0F);
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        return new EarthlingGroundNavigation(this, level);
    }

    @Override
    protected void registerGoals() {
        this.guardGoal = new GuardGoal(this);
        this.mysticGoal = new MysticGoal(this);
        this.workGoal = new EarthlingWorkGoal(this);
        this.simGoal = new BaseSimGoal(this);
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, this.guardGoal);
        this.goalSelector.addGoal(1, this.mysticGoal);
        this.goalSelector.addGoal(2, this.workGoal);
        this.goalSelector.addGoal(2, this.simGoal);
        this.goalSelector.addGoal(3, new EarthlingDropSnatchGoal(this));
        this.goalSelector.addGoal(4, new FollowOwnerGoal(this));
        this.goalSelector.addGoal(5, new LookAtPlayerGoal(this, Player.class, 8.0F));
        this.goalSelector.addGoal(6, new RandomLookAroundGoal(this));
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide) {
            animState.tick(this);
        } else if (level() instanceof ServerLevel sl) {
            liftController.tick(sl);
            ropeTravelController.tick(sl);
            gateTraversal.tick(sl);
            tickActionAnimServer(sl);
            tickAlertAndSpeechTimers();
            tickMysticBuffTimers(sl);
            tickAutoEat(sl);
            if (isSwimmingInWater() && getMood() > EarthlingMood.MIN_MOOD) {
                float drainPerSec = EarthlingServerConfig.SWIM_MOOD_DRAIN_PER_SECOND.get().floatValue();
                if (hasMysticVitalityHealBuff() || hasMysticValorWardBuff()) {
                    drainPerSec *= 0.5F;
                }
                setMood(EarthlingMood.applySwimDrain(getMood(), drainPerSec, 1));
            }
            if ((this.tickCount + Math.max(0, this.getId())) % 20 == 0) {
                tickSettlementAuraAndMultiWork(sl);
                tickOwnerSpottedGreeting(sl);
            }
            if ((this.tickCount + Math.max(0, this.getId())) % 40 == 0) {
                tickBlessedFarmAndBarnZones(sl);
            }
            if ((this.tickCount + Math.max(0, this.getId())) % 120 == 0
                    && getWorkState() == EarthlingWorkState.IDLE
                    && getMood() >= 80.0F
                    && sl.getRandom().nextInt(6) == 0) {
                trySpeak(EarthlingVoiceController.VoiceCategory.IDLE_HAPPY);
            }
        }
    }

    private void tickAlertAndSpeechTimers() {
        int alert = this.entityData.get(GUARD_ALERT_TICKS);
        if (alert > 0) {
            this.entityData.set(GUARD_ALERT_TICKS, alert - 1);
        }
        int bubble = this.entityData.get(SPEECH_BUBBLE_TICKS);
        if (bubble > 0) {
            this.entityData.set(SPEECH_BUBBLE_TICKS, bubble - 1);
            if (bubble - 1 <= 0) {
                this.entityData.set(SPEECH_BUBBLE_TEXT, "");
            }
        }
    }

    private void tickSettlementAuraAndMultiWork(ServerLevel sl) {
        PlayerSettlement settlement = resolveOwnerSettlement(sl);
        if (settlement == null) return;
        String dim = sl.dimension().location().toString();

        // Sync live telemetry into SettlementSavedData
        syncMysticStaffChargeFromInventory();
        EarthlingRecord rec = getRecordId() != null ? settlement.getEarthling(getRecordId()) : settlement.findEarthlingByEntityId(getUUID());
        if (rec != null) {
            if (getRecordId() == null) setRecordId(rec.getEarthlingId());
            rec.setLastDimension(dim);
            rec.setLastPos(blockPosition());
            rec.setLastHp(getHealth());
            rec.setLastMood(getMood());
            rec.setLastScared(isScared());
            rec.setLastGuardAlert(isGuardAlertActive());
            rec.setLastWorkState(getWorkState());
            rec.setLastArcaneCharge(getArcaneCharge());
        }

        // Propagate active HARVEST_FLOCK buff from Farmer/Rancher onto their active Farm/Barn zone
        if (hasMysticHarvestFlockBuff()) {
            WorkArea curArea = resolveCurrentWorkArea(sl);
            if (curArea != null && (curArea.getType() == WorkAreaType.FARM || curArea.getType() == WorkAreaType.BARN)) {
                curArea.setMysticBloomUntilTick(sl.getGameTime() + 60L);
            }
        }

        MobileBrightAuraHandler.tickEarthlingMobileTorch(sl, this);
        if (getWorkState() == EarthlingWorkState.PAUSED_CHEST_FULL && hasAnyAvailableStorageChest(sl)) {
            setWorkState(taskSettings.isTaskRunning() ? EarthlingWorkState.WORKING : EarthlingWorkState.IDLE);
        }

        // Bright Aura check: if player has a Totem, Bright Torch, or mobile Bright Torch carrier, being outside Bright Aura causes Scared + rapid mood drain!
        List<BrightAuraService.MobileAuraSource> mobileAuras = BrightAuraService.collectMobileAuraSources(sl.getServer(), getOwnerUuid());
        boolean hasAnyAuraAnchor = settlement.hasPlacedTotem()
                || settlement.getBrightTorches().stream().anyMatch(t -> !t.isDestroyed())
                || !mobileAuras.isEmpty();
        if (hasAnyAuraAnchor
                && !getEarthlingInventory().hasLitBrightTorch()
                && !BrightAuraService.isInsideBrightAura(settlement, dim, blockPosition(), mobileAuras)) {
            float fearDrain = EarthlingServerConfig.DARKNESS_MOOD_DRAIN_PER_SECOND.get().floatValue();
            if (hasMysticVitalityHealBuff() || hasMysticValorWardBuff()) {
                fearDrain *= 0.5F;
            }
            if (settlement.isTotemAwakened()) {
                // Inner Hearth heals ancestral trauma of darkness: no panic paralysis, gentle 10% drain
                this.entityData.set(IS_SCARED, false);
                setMood(EarthlingMood.applyDarknessFearDrain(getMood(), fearDrain, 20, true));
                return;
            }
            this.entityData.set(IS_SCARED, true);
            setMood(EarthlingMood.applyDarknessFearDrain(getMood(), fearDrain, 20, false));
            setWorkState(EarthlingWorkState.PAUSED_LOW_MOOD);
            notifyOwnerThrottled("msg.hearthling.alert.scared", EarthlingWorkState.PAUSED_LOW_MOOD);
            if (sl.getGameTime() - lastWorkBubbleTick >= 80L) {
                lastWorkBubbleTick = sl.getGameTime();
                showSpeechBubble("It's too dark! Scared!", SpeechStyle.SCARED_BLUE, 60);
            }
            // Active Mine-Shaft-Gate miners let EarthlingWorkGoal handle gate-return & follow-owner fallback
            boolean activeGateMiner = resolveCurrentMineGate(sl) != null
                    && taskSettings.isTaskRunning()
                    && taskSettings.getMode() == EarthlingTaskMode.MINE;
            if (activeGateMiner) {
                return;
            }
            BlockPos safe = BrightAuraService.findNearestSafePoint(settlement, dim, blockPosition(), mobileAuras);
            BlockPos moveTarget = null;
            if (safe != null && safe.distSqr(blockPosition()) <= 48.0D * 48.0D) {
                moveTarget = RoamingMinePlanner.hopWaypoint(blockPosition(), safe, RoamingMinePlanner.MAX_HOP);
            } else {
                ServerPlayer owner = getOwnerUuid() != null ? sl.getServer().getPlayerList().getPlayer(getOwnerUuid()) : null;
                if (owner != null && owner.level() == sl) {
                    moveTarget = RoamingMinePlanner.hopWaypoint(blockPosition(), owner.blockPosition(), RoamingMinePlanner.MAX_HOP);
                } else if (safe != null) {
                    moveTarget = RoamingMinePlanner.hopWaypoint(blockPosition(), safe, RoamingMinePlanner.MAX_HOP);
                }
            }
            if (moveTarget != null) {
                BlockPos navTarget = this.getNavigation().getTargetPos();
                if (this.getNavigation().isDone() || navTarget == null || navTarget.distSqr(moveTarget) > 4.0D) {
                    this.getNavigation().moveTo(moveTarget.getX() + 0.5, moveTarget.getY(), moveTarget.getZ() + 0.5, 1.25D);
                }
            }
            return;
        }

        if (isScared()) {
            this.entityData.set(IS_SCARED, false);
            if (getWorkState() == EarthlingWorkState.PAUSED_LOW_MOOD && !EarthlingMood.isExhausted(getMood())) {
                setWorkState(taskSettings.isTaskRunning() ? EarthlingWorkState.WORKING : EarthlingWorkState.IDLE);
            }
            showSpeechBubble("Safe in the light!", SpeechStyle.NORMAL, 50);
        }

        // Small passive HP regeneration while inside active Bright Aura
        if (hasAnyAuraAnchor && !isDeadOrDying()) {
            float regenPerSec = EarthlingServerConfig.getBrightAuraHpRegenPerSecond();
            if (regenPerSec > 0.0f && getHealth() < getMaxHealth()) {
                heal(regenPerSec);
            }
        }

        // Hybrid Guard Duty mode overrides worker chores while keeping linked chest access
        if (rec != null && rec.getGuardDutyMode() != GuardDutyMode.NONE) {
            WorkArea guardChestArea = MultiWorkScheduler.selectActiveWorkArea(
                    settlement,
                    rec.getAssignedWorkAreaIds(),
                    area -> hasHostileNearArea(sl, area),
                    area -> true
            );
            applyGuardDutyWorkState(sl, settlement, rec, guardChestArea);
            return;
        }

        // Hybrid Mystic Support Duty mode overrides worker chores while keeping linked chest access
        if (rec != null && rec.getSupportDutyMode() != SupportDutyMode.NONE) {
            WorkArea supportChestArea = MultiWorkScheduler.selectActiveWorkArea(
                    settlement,
                    rec.getAssignedWorkAreaIds(),
                    area -> false,
                    area -> area.getType() == WorkAreaType.SHRINE || true
            );
            applySupportDutyWorkState(sl, settlement, rec, supportChestArea);
            return;
        }

        // Multi-Work Scheduler: prioritize active assigned Mine Shaft Gate or highest-priority covered Work Area
        if (rec != null && (!rec.getAssignedMineGateIds().isEmpty() || !rec.getAssignedWorkAreaIds().isEmpty())) {
            MineShaftGateRecord activeGate = selectActiveMineGate(sl, settlement, rec);
            if (activeGate != null) {
                applyActiveMineGate(sl, settlement, rec, activeGate);
            } else {
                cachedActiveMineGateId = null;
                setMinerActive(false);
                WorkArea chosen = MultiWorkScheduler.selectActiveWorkArea(
                        settlement,
                        rec.getAssignedWorkAreaIds(),
                        area -> hasHostileNearArea(sl, area),
                        area -> hasPendingWorkInAreaCached(sl, area)
                );
                applyActiveWorkArea(sl, settlement, rec, chosen);
            }
        } else {
            boolean hadAssignment = cachedActiveWorkAreaId != null || cachedActiveMineGateId != null;
            cachedActiveWorkAreaId = null;
            cachedActiveMineGateId = null;
            activeFarmCropFilter = FarmCropFilter.ANY;
            activeCookItemFilter = CookItemFilter.ANY;
            activeSmeltItemFilter = CookItemFilter.ANY;
            activeBlacksmithMaterialFilter = BlacksmithMaterialFilter.DEFAULT;
            activeFishingLootFilter = FishingLootFilter.ALL;
            setActiveWorkRole(null);
            setMinerActive(false);
            syncStationCopperBoostState(null);
            if (hadAssignment && (taskSettings.isTaskRunning() || getActiveTaskMode() != EarthlingTaskMode.IDLE_FOLLOW)) {
                taskSettings.setTaskRunning(false);
                taskSettings.setMode(EarthlingTaskMode.IDLE_FOLLOW);
                setWorkState(EarthlingWorkState.IDLE);
                setSimActivity(SimActivity.NONE);
                syncTaskSettings();
                if (workGoal != null) workGoal.invalidatePlan();
                if (simGoal != null) simGoal.invalidateState();
            }
        }
    }

    public void invalidatePendingWorkCache(UUID areaId) {
        if (areaId == null) {
            pendingWorkCache.clear();
        } else {
            pendingWorkCache.remove(areaId);
        }
    }

    private boolean hasPendingWorkInAreaCached(ServerLevel sl, WorkArea area) {
        if (area == null) return false;
        long now = sl.getGameTime();
        if (simGoal != null && simGoal.isAreaPausedOnStorageError(area.getId(), now)) {
            return false;
        }
        // GUARD areas stay responsive every 20 ticks via fast entity AABB query
        if (area.getType() == WorkAreaType.GUARD) {
            return hasPendingWorkInArea(sl, area);
        }
        CachedPendingWork cached = pendingWorkCache.get(area.getId());
        if (cached != null && now >= cached.tick() && (now - cached.tick()) < PENDING_WORK_CACHE_TTL_TICKS) {
            return cached.hasWork();
        }
        boolean result = hasPendingWorkInArea(sl, area);
        pendingWorkCache.put(area.getId(), new CachedPendingWork(now, result));
        return result;
    }

    private boolean hasPendingWorkInArea(ServerLevel sl, WorkArea area) {
        if (area == null || !sl.dimension().location().toString().equals(area.getDimension())) return false;
        int radius = Math.min(48, Math.max(8, area.getHorizontalRadiusApprox() + 2));
        BlockPos center = area.getCenter();
        long gameTime = sl.getGameTime();
        java.util.function.Predicate<BlockPos> skipPos = simGoal != null
                ? pos -> simGoal.isPosCoolingDown(pos, gameTime)
                : null;
        return switch (area.getType()) {
            case FARM -> withProbedAreaContext(sl, area, () -> {
                FarmCropFilter prev = this.activeFarmCropFilter;
                this.activeFarmCropFilter = area.getFarmCropFilter();
                try {
                    return com.greenmine.hearthling.earthling.sim.FarmingController.findNextTarget(
                            sl, this, taskSettings, center, radius, skipPos) != null;
                } finally {
                    this.activeFarmCropFilter = prev;
                }
            });
            case COOK -> withProbedAreaContext(sl, area, () -> {
                CookItemFilter prevCook = this.activeCookItemFilter;
                this.activeCookItemFilter = area.getCookItemFilter();
                try {
                    return com.greenmine.hearthling.earthling.sim.CookingController.findCollectTarget(sl, this, center, radius, skipPos) != null
                            || com.greenmine.hearthling.earthling.sim.CookingController.findLoadTarget(sl, this, taskSettings, center, radius, skipPos) != null;
                } finally {
                    this.activeCookItemFilter = prevCook;
                }
            });
            case BARN -> !sl.getEntitiesOfClass(net.minecraft.world.entity.animal.Animal.class,
                    new net.minecraft.world.phys.AABB(area.getMinPos()).minmax(new net.minecraft.world.phys.AABB(area.getMaxPos())).inflate(2.0),
                    net.minecraft.world.entity.animal.Animal::isAlive).isEmpty();
            case GUARD -> hasHostileNearArea(sl, area);
            case BUILDING -> area.isBlueprintConfigured()
                    && !area.isBlueprintCompleted()
                    && (getWorkState() != EarthlingWorkState.COMPLETED || !area.getId().equals(cachedActiveWorkAreaId));
            case FORESTRY -> withProbedAreaContext(sl, area, () ->
                    ForestryController.findNextTarget(sl, this, taskSettings, center, radius) != null);
            case STORAGE -> withProbedAreaContext(sl, area, () ->
                    !carriedStorageItems.isEmpty()
                            || StorageController.findNextTarget(sl, this, taskSettings, center, radius) != null);
            case SHRINE -> true;
            case BLACKSMITH -> withProbedAreaContext(sl, area, () -> {
                CookItemFilter prevSmelt = this.activeSmeltItemFilter;
                BlacksmithMaterialFilter prevMat = this.activeBlacksmithMaterialFilter;
                this.activeSmeltItemFilter = area.getSmeltItemFilter();
                this.activeBlacksmithMaterialFilter = area.getBlacksmithMaterialFilter();
                try {
                    return BlacksmithController.findCollectTarget(sl, this, center, radius, skipPos) != null
                            || BlacksmithController.findRepairTarget(sl, this, center, radius, skipPos) != null
                            || BlacksmithController.findCraftTarget(sl, this, center, radius, skipPos) != null
                            || BlacksmithController.findLoadTarget(sl, this, center, radius, skipPos) != null;
                } finally {
                    this.activeSmeltItemFilter = prevSmelt;
                    this.activeBlacksmithMaterialFilter = prevMat;
                }
            });
            case FISHING -> withProbedAreaContext(sl, area, () -> {
                FishingLootFilter prevFish = this.activeFishingLootFilter;
                this.activeFishingLootFilter = area.getFishingLootFilter();
                try {
                    return com.greenmine.hearthling.earthling.sim.FishingController.hasFishableSpot(sl, this, center, radius);
                } finally {
                    this.activeFishingLootFilter = prevFish;
                }
            });
        };
    }

    private boolean withProbedAreaContext(ServerLevel sl, WorkArea area, java.util.function.BooleanSupplier check) {
        UUID prevAreaId = this.cachedActiveWorkAreaId;
        boolean switchingArea = !area.getId().equals(prevAreaId);
        if (switchingArea) {
            this.cachedActiveWorkAreaId = area.getId();
            PlayerSettlement settlement = resolveOwnerSettlement(sl);
            EarthlingRecord rec = settlement == null ? null
                    : (getRecordId() != null ? settlement.getEarthling(getRecordId()) : settlement.findEarthlingByEntityId(getUUID()));
            String dimId = sl.dimension().location().toString();
            BlockPos areaChest = WorkAreaChestResolver.resolveChestForEarthling(
                    settlement,
                    area,
                    rec != null ? rec.getAssignedWorkAreaIds() : List.of(),
                    dimId,
                    (dim, pos) -> isValidLinkedChestAt(sl, dim, pos),
                    wa -> scanChestInWorkAreaCached(sl, wa)
            );
            this.probingAreaChest = true;
            this.probeLinkedChestPos = areaChest;
            this.probeLinkedChestDim = areaChest != null ? dimId : "";
            invalidateChestCaches();
        }
        try {
            return check.getAsBoolean();
        } finally {
            if (switchingArea) {
                this.probingAreaChest = false;
                this.probeLinkedChestPos = null;
                this.probeLinkedChestDim = "";
                this.cachedActiveWorkAreaId = prevAreaId;
                invalidateChestCaches();
            }
        }
    }

    private BlockPos scanChestInWorkAreaCached(ServerLevel sl, WorkArea area) {
        if (area == null) return null;
        long now = sl.getGameTime();
        String dimId = sl.dimension().location().toString();
        CachedAreaChest cached = scannedAreaChestCache.get(area.getId());
        if (cached != null && now >= cached.tick() && (now - cached.tick()) < SCANNED_CHEST_CACHE_TTL_TICKS) {
            BlockPos cachedPos = cached.pos();
            if (cachedPos == null || isValidLinkedChestAt(sl, dimId, cachedPos)) {
                return cachedPos;
            }
        }
        BlockPos found = scanChestInWorkArea(sl, area);
        scannedAreaChestCache.put(area.getId(), new CachedAreaChest(now, found));
        return found;
    }

    private BlockPos scanChestInWorkArea(ServerLevel sl, WorkArea area) {
        if (area == null) return null;
        BlockPos min = area.getMinPos().offset(-3, -2, -3);
        BlockPos max = area.getMaxPos().offset(3, 3, 3);
        final BlockPos[] inputChestAvailable = new BlockPos[1];
        final BlockPos[] inputChestFull = new BlockPos[1];
        final BlockPos[] availableChest = new BlockPos[1];
        final BlockPos[] fallbackChest = new BlockPos[1];
        final boolean isStorage = area.getType() == WorkAreaType.STORAGE;
        ChunkBlockEntityScanner.forEachInBox(sl, min, max, (pos, be) -> {
            if (!EarthlingInventory.isEligibleStorageContainer(sl, pos, be)) return;
            BlockPos canonical = StoragePlanner.canonicalChestPos(sl, pos);
            boolean hasSpace = EarthlingInventory.canChestAccept(sl, canonical, List.of());
            if (isStorage) {
                String customName = (be instanceof Nameable n && n.hasCustomName()) ? n.getCustomName().getString() : "";
                if (StoragePlanner.isInputChestName(customName)) {
                    if (hasSpace && inputChestAvailable[0] == null) {
                        inputChestAvailable[0] = canonical;
                    } else if (inputChestFull[0] == null) {
                        inputChestFull[0] = canonical;
                    }
                    return;
                }
            }
            if (hasSpace && availableChest[0] == null) {
                availableChest[0] = canonical;
            }
            if (fallbackChest[0] == null) {
                fallbackChest[0] = canonical;
            }
        });
        if (inputChestAvailable[0] != null) return inputChestAvailable[0];
        if (inputChestFull[0] != null) return inputChestFull[0];
        return availableChest[0] != null ? availableChest[0] : fallbackChest[0];
    }

    private boolean isValidLinkedChestAt(ServerLevel sl, String dimId, BlockPos pos) {
        if (sl == null || pos == null || !sl.dimension().location().toString().equals(dimId)) {
            return false;
        }
        if (!sl.isLoaded(pos)) {
            return false;
        }
        return EarthlingInventory.isEligibleStorageContainer(sl, pos, sl.getBlockEntity(pos));
    }

    private boolean hasHostileNearArea(ServerLevel sl, WorkArea area) {
        if (area == null || !sl.dimension().location().toString().equals(area.getDimension())) return false;
        net.minecraft.world.phys.AABB box = new net.minecraft.world.phys.AABB(
                area.getMinPos().getX() - 8, area.getMinPos().getY() - 6, area.getMinPos().getZ() - 8,
                area.getMaxPos().getX() + 9, area.getMaxPos().getY() + 8, area.getMaxPos().getZ() + 9
        );
        LivingEntity owner = getOwner();
        return !sl.getEntitiesOfClass(LivingEntity.class, box,
                e -> HostileTargetHelper.isGuardTarget(this, owner, e)).isEmpty();
    }

    public void refreshLinkedChestFromSettlement(ServerLevel sl) {
        if (sl == null) return;
        scannedAreaChestCache.clear();
        invalidateChestCaches();
        PlayerSettlement settlement = resolveOwnerSettlement(sl);
        if (settlement == null) return;
        UUID recordId = getRecordId();
        EarthlingRecord rec = recordId != null ? settlement.getEarthling(recordId) : null;
        WorkArea activeArea = resolveCurrentWorkArea(sl);
        MineShaftGateRecord activeGate = resolveCurrentMineGate(sl);
        String dimId = sl.dimension().location().toString();
        BlockPos chest = WorkAreaChestResolver.resolveChestForEarthling(
                settlement,
                activeArea,
                activeGate,
                rec != null ? rec.getAssignedWorkAreaIds() : List.of(),
                dimId,
                (dim, pos) -> isValidLinkedChestAt(sl, dim, pos),
                wa -> scanChestInWorkAreaCached(sl, wa),
                g -> scanChestNearMineGateCached(sl, g)
        );
        if (chest != null) {
            if (!chest.equals(getLinkedChestPos()) || !dimId.equals(getLinkedChestDim())) {
                setLinkedChest(chest, dimId);
            }
        } else if (getLinkedChestPos() != null) {
            setLinkedChest(null, "");
        }
    }

    private void applyGuardDutyWorkState(ServerLevel sl, PlayerSettlement settlement, EarthlingRecord rec, WorkArea area) {
        String dimId = sl.dimension().location().toString();
        BlockPos chest = WorkAreaChestResolver.resolveChestForEarthling(
                settlement,
                area,
                rec != null ? rec.getAssignedWorkAreaIds() : List.of(),
                dimId,
                (dim, pos) -> isValidLinkedChestAt(sl, dim, pos),
                wa -> scanChestInWorkAreaCached(sl, wa)
        );
        if (chest != null) {
            if (!chest.equals(getLinkedChestPos()) || !dimId.equals(getLinkedChestDim())) {
                setLinkedChest(chest, dimId);
            }
        } else if (getLinkedChestPos() != null) {
            setLinkedChest(null, "");
        }

        cachedActiveWorkAreaId = area != null ? area.getId() : null;
        setActiveWorkRole(WorkAreaType.GUARD);
        setMinerActive(false);
        syncStationCopperBoostState(area);
        if (taskSettings.isTaskRunning() || getActiveTaskMode() != EarthlingTaskMode.IDLE_FOLLOW) {
            taskSettings.setMode(EarthlingTaskMode.IDLE_FOLLOW);
            taskSettings.setTaskRunning(false);
            setSimActivity(SimActivity.NONE);
            setWorkState(EarthlingWorkState.IDLE);
            syncTaskSettings();
            if (workGoal != null) workGoal.invalidatePlan();
            if (simGoal != null) simGoal.invalidateState();
        }
    }

    private void applyActiveWorkArea(ServerLevel sl, PlayerSettlement settlement, EarthlingRecord rec, WorkArea area) {
        String dimId = sl.dimension().location().toString();
        BlockPos chest = WorkAreaChestResolver.resolveChestForEarthling(
                settlement,
                area,
                rec != null ? rec.getAssignedWorkAreaIds() : List.of(),
                dimId,
                (dim, pos) -> isValidLinkedChestAt(sl, dim, pos),
                wa -> scanChestInWorkAreaCached(sl, wa)
        );
        if (chest != null) {
            if (!chest.equals(getLinkedChestPos()) || !dimId.equals(getLinkedChestDim())) {
                setLinkedChest(chest, dimId);
            }
        } else if (getLinkedChestPos() != null) {
            setLinkedChest(null, "");
        }

        if (area == null) {
            cachedActiveWorkAreaId = null;
            setActiveWorkRole(null);
            return;
        }
        boolean areaChanged = !area.getId().equals(cachedActiveWorkAreaId) || cachedActiveMineGateId != null;
        cachedActiveWorkAreaId = area.getId();
        cachedActiveMineGateId = null;
        setActiveWorkRole(area.getType());
        setMinerActive(false);
        syncStationCopperBoostState(area);
        activeFarmCropFilter = area.getFarmCropFilter();
        activeCookItemFilter = area.getCookItemFilter();
        activeSmeltItemFilter = area.getSmeltItemFilter();
        activeBlacksmithMaterialFilter = area.getBlacksmithMaterialFilter();
        activeFishingLootFilter = area.getFishingLootFilter();
        BlockPos targetOrigin = (area.getType() == WorkAreaType.BUILDING && area.getBlueprintOrigin() != null)
                ? area.getBlueprintOrigin()
                : area.getCenter();
        boolean originChanged = !targetOrigin.equals(getWorkOrigin());
        if (areaChanged || originChanged) {
            setWorkOrigin(targetOrigin);
        }
        boolean dirChanged = false;
        if (area.getType() == WorkAreaType.BUILDING) {
            Direction targetDir = area.getBlueprintFacing();
            dirChanged = targetDir != getWorkDirection();
            if (dirChanged) {
                setWorkDirection(targetDir);
            }
        }

        if (area.getType() == WorkAreaType.BUILDING && (!area.isBlueprintConfigured() || area.isBlueprintCompleted())) {
            boolean wasBuilding = taskSettings.isTaskRunning() || getActiveTaskMode() == EarthlingTaskMode.BUILD;
            taskSettings.setMode(EarthlingTaskMode.IDLE_FOLLOW);
            taskSettings.setTaskRunning(false);
            if (!area.isBlueprintCompleted() && getWorkState() != EarthlingWorkState.IDLE) {
                setWorkState(EarthlingWorkState.IDLE);
            }
            if (wasBuilding || areaChanged) {
                syncTaskSettings();
                if (workGoal != null) workGoal.invalidatePlan();
                if (simGoal != null) simGoal.invalidateState();
            }
            return;
        }

        EarthlingTaskMode mappedMode = switch (area.getType()) {
            case COOK -> EarthlingTaskMode.COOK;
            case BARN -> area.isBarnCaptureEnabled() ? EarthlingTaskMode.BASE_SIM : EarthlingTaskMode.LIVESTOCK;
            case FARM -> EarthlingTaskMode.FARM;
            case GUARD -> EarthlingTaskMode.IDLE_FOLLOW;
            case BUILDING -> EarthlingTaskMode.BUILD;
            case FORESTRY -> EarthlingTaskMode.FORESTRY;
            case STORAGE -> EarthlingTaskMode.MANAGE_STORAGE;
            case SHRINE -> EarthlingTaskMode.MYSTIC;
            case BLACKSMITH -> EarthlingTaskMode.BLACKSMITH;
            case FISHING -> EarthlingTaskMode.FISH;
        };

        boolean blueprintChanged = area.getType() == WorkAreaType.BUILDING && (
                originChanged
                        || dirChanged
                        || taskSettings.getBuildingPreset().ordinal() != area.getBuildingPresetIndex()
                        || taskSettings.getBuildWidth() != area.getBuildWidth()
                        || taskSettings.getBuildHeight() != area.getBuildHeight()
                        || taskSettings.getBuildDepth() != area.getBuildDepth()
                        || taskSettings.isBuildRoomSolid() != area.isBuildRoomSolid()
                        || !java.util.Objects.equals(taskSettings.getBuildBlockId(), area.getBuildBlockId())
                        || !java.util.Objects.equals(taskSettings.getWallEndPos(), area.getBlueprintEndPos())
        );

        boolean rulesChanged = taskSettings.getToolSaverMode() != area.getToolSaverMode()
                || taskSettings.isDropIfNoChest() != area.isDropIfNoChest()
                || taskSettings.isHarvestFilterEnabled() != area.isHarvestFilterEnabled()
                || !taskSettings.getHarvestFilterRules().equals(area.getHarvestFilterRules())
                || blueprintChanged
                || (area.getType() == WorkAreaType.SHRINE && (taskSettings.getMysticSpellFocus() != area.getMysticSpellFocus()
                        || taskSettings.isAllowMysticCatalysts() != area.isAllowSpecialtyCatalysts()));
        boolean shouldStart = areaChanged
                || rulesChanged
                || getActiveTaskMode() != mappedMode
                || (!taskSettings.isTaskRunning() && getWorkState() != EarthlingWorkState.COMPLETED);
        if (shouldStart) {
            taskSettings.setMode(mappedMode);
            taskSettings.setToolSaverMode(area.getToolSaverMode());
            taskSettings.setDropIfNoChest(area.isDropIfNoChest());
            taskSettings.setHarvestFilterEnabled(area.isHarvestFilterEnabled());
            taskSettings.setHarvestFilterRules(area.getHarvestFilterRules());
            if (area.getType() == WorkAreaType.BUILDING) {
                area.populateTaskSettings(taskSettings);
            }
            if (area.getType() == WorkAreaType.SHRINE) {
                taskSettings.setMysticSpellFocus(area.getMysticSpellFocus());
                taskSettings.setAllowMysticCatalysts(area.isAllowSpecialtyCatalysts());
            }
            taskSettings.setTaskRunning(area.getType() != WorkAreaType.GUARD && area.getType() != WorkAreaType.SHRINE);
            taskSettings.setBaseRadius(Math.min(48, Math.max(8, area.getHorizontalRadiusApprox() + 2)));
            syncTaskSettings();
            if (areaChanged || blueprintChanged) {
                if (workGoal != null) workGoal.invalidatePlan();
                if (simGoal != null) simGoal.invalidateForAreaSwitch();
            }
        }

        // Occasional friendly work speech-balloon popup across all work roles
        if (sl.getGameTime() - lastWorkBubbleTick >= 260L && !hasActiveSpeechBubble()) {
            lastWorkBubbleTick = sl.getGameTime();
            String talk = switch (area.getType()) {
                case COOK -> "Cooking meals!";
                case BARN -> "Tending the barn!";
                case FARM -> area.getFarmCropFilter().isAny()
                        ? "Tending the farm!"
                        : ("Farming " + area.getFarmCropFilter().getDisplayName() + "!");
                case GUARD -> "Keeping watch!";
                case BUILDING -> "Building " + area.getName() + "!";
                case FORESTRY -> "Chopping & replanting!";
                case STORAGE -> "Organizing storage!";
                case SHRINE -> "Channeling blessings!";
                case BLACKSMITH -> "Smelting & forging!";
                case FISHING -> "Gone fishing!";
            };
            showSpeechBubble(talk, SpeechStyle.NORMAL, 65);
        }
    }

    private MineShaftGateRecord selectActiveMineGate(ServerLevel sl, PlayerSettlement settlement, EarthlingRecord rec) {
        if (sl == null || settlement == null || rec == null) return null;
        String dimId = sl.dimension().location().toString();
        for (UUID gateId : rec.getAssignedMineGateIds()) {
            if (completedMineGateIds.contains(gateId)) continue;
            MineShaftGateRecord gate = settlement.getMineShaftGate(gateId);
            if (gate == null || !dimId.equals(gate.getDimension())) continue;
            if (!sl.isLoaded(gate.getGatePos())
                    || sl.getBlockState(gate.getGatePos()).getBlock() instanceof com.greenmine.hearthling.block.MineShaftGateBlock) {
                return gate;
            }
        }
        return null;
    }

    private void applyActiveMineGate(ServerLevel sl, PlayerSettlement settlement, EarthlingRecord rec, MineShaftGateRecord gate) {
        String dimId = sl.dimension().location().toString();
        BlockPos chest = WorkAreaChestResolver.resolveChestForEarthling(
                settlement,
                null,
                gate,
                rec != null ? rec.getAssignedWorkAreaIds() : List.of(),
                dimId,
                (dim, pos) -> isValidLinkedChestAt(sl, dim, pos),
                wa -> scanChestInWorkAreaCached(sl, wa),
                g -> scanChestNearMineGateCached(sl, g)
        );
        if (chest != null) {
            if (!chest.equals(getLinkedChestPos()) || !dimId.equals(getLinkedChestDim())) {
                setLinkedChest(chest, dimId);
            }
        } else if (getLinkedChestPos() != null) {
            setLinkedChest(null, "");
        }

        boolean gateChanged = !gate.getId().equals(cachedActiveMineGateId) || cachedActiveWorkAreaId != null;
        cachedActiveMineGateId = gate.getId();
        cachedActiveWorkAreaId = null;
        setActiveWorkRole(null);
        setMinerActive(true);
        syncStationCopperBoostState(null);
        if (gateChanged || !gate.getGatePos().equals(getWorkOrigin())) {
            setWorkOrigin(gate.getGatePos());
        }
        if (sl.isLoaded(gate.getGatePos())) {
            BlockState gateState = sl.getBlockState(gate.getGatePos());
            if (gateState.getBlock() instanceof com.greenmine.hearthling.block.MineShaftGateBlock
                    && gateState.hasProperty(com.greenmine.hearthling.block.MineShaftGateBlock.FACING)) {
                gate.setDescentDirection(gateState.getValue(com.greenmine.hearthling.block.MineShaftGateBlock.FACING).getOpposite());
            }
        }

        boolean isCompleted = completedMineGateIds.contains(gate.getId());
        boolean rulesChanged = taskSettings.isCopperDrillEnabled() != gate.isCopperDrillEnabled()
                || taskSettings.getToolSaverMode() != gate.getToolSaverMode()
                || taskSettings.isDropIfNoChest() != gate.isDropIfNoChest()
                || taskSettings.isHarvestFilterEnabled() != gate.isHarvestFilterEnabled()
                || !taskSettings.getHarvestFilterRules().equals(gate.getHarvestFilterRules());
        boolean shouldStart = !isCompleted && (gateChanged
                || rulesChanged
                || getActiveTaskMode() != EarthlingTaskMode.MINE
                || taskSettings.getMineMode() != TaskSettings.MineMode.XRAY_ORES
                || (!taskSettings.isTaskRunning() && getWorkState() != EarthlingWorkState.COMPLETED));
        if (shouldStart) {
            taskSettings.setMode(EarthlingTaskMode.MINE);
            taskSettings.setMineMode(TaskSettings.MineMode.XRAY_ORES);
            taskSettings.setMineRadius(gate.getHorizontalRadius());
            taskSettings.setCopperDrillEnabled(gate.isCopperDrillEnabled());
            taskSettings.setToolSaverMode(gate.getToolSaverMode());
            taskSettings.setDropIfNoChest(gate.isDropIfNoChest());
            taskSettings.setHarvestFilterEnabled(gate.isHarvestFilterEnabled());
            taskSettings.setHarvestFilterRules(gate.getHarvestFilterRules());
            taskSettings.setTaskRunning(true);
            syncTaskSettings();
            if (gateChanged) {
                if (workGoal != null) workGoal.invalidatePlan();
                if (simGoal != null) simGoal.invalidateState();
            }
        }

        if (sl.getGameTime() - lastWorkBubbleTick >= 260L && !hasActiveSpeechBubble()) {
            lastWorkBubbleTick = sl.getGameTime();
            showSpeechBubble("Mining at " + gate.getName() + "!", SpeechStyle.NORMAL, 65);
        }
    }

    private BlockPos scanChestNearMineGateCached(ServerLevel sl, MineShaftGateRecord gate) {
        if (gate == null) return null;
        long now = sl.getGameTime();
        String dimId = sl.dimension().location().toString();
        CachedAreaChest cached = scannedGateChestCache.get(gate.getId());
        if (cached != null && now >= cached.tick() && (now - cached.tick()) < SCANNED_CHEST_CACHE_TTL_TICKS) {
            BlockPos cachedPos = cached.pos();
            if (cachedPos == null || isValidLinkedChestAt(sl, dimId, cachedPos)) {
                return cachedPos;
            }
        }
        BlockPos found = scanChestNearPos(sl, gate.getGatePos(), 4, 2);
        scannedGateChestCache.put(gate.getId(), new CachedAreaChest(now, found));
        return found;
    }

    private BlockPos scanChestNearPos(ServerLevel sl, BlockPos center, int rXZ, int rY) {
        if (center == null) return null;
        final BlockPos[] best = new BlockPos[1];
        final double[] bestDistSq = {Double.MAX_VALUE};
        ChunkBlockEntityScanner.forEachInBox(
                sl,
                center.getX() - rXZ, center.getY() - rY, center.getZ() - rXZ,
                center.getX() + rXZ, center.getY() + rY, center.getZ() + rXZ,
                (pos, be) -> {
                    if (!EarthlingInventory.isEligibleStorageContainer(sl, pos, be)) return;
                    double d = pos.distSqr(center);
                    if (d < bestDistSq[0]) {
                        bestDistSq[0] = d;
                        best[0] = StoragePlanner.canonicalChestPos(sl, pos);
                    }
                }
        );
        return best[0];
    }

    // ---- Hearthling Settlement & Guard Helpers ----
    public UUID getRecordId() {
        return this.entityData.get(RECORD_ID).orElse(null);
    }

    public void setRecordId(UUID id) {
        this.entityData.set(RECORD_ID, Optional.ofNullable(id));
    }

    public boolean isScared() {
        return this.entityData.get(IS_SCARED);
    }

    public boolean isGuardAlertActive() {
        return this.entityData.get(GUARD_ALERT_TICKS) > 0;
    }

    public void setGuardAlertTicks(int ticks) {
        this.entityData.set(GUARD_ALERT_TICKS, Math.max(0, ticks));
    }

    public boolean hasActiveSpeechBubble() {
        return this.entityData.get(SPEECH_BUBBLE_TICKS) > 0 && !this.entityData.get(SPEECH_BUBBLE_TEXT).isEmpty();
    }

    public String getSpeechBubbleText() {
        return this.entityData.get(SPEECH_BUBBLE_TEXT);
    }

    public SpeechStyle getSpeechBubbleStyle() {
        return SpeechStyle.byIndex(this.entityData.get(SPEECH_BUBBLE_STYLE));
    }

    public void showSpeechBubble(String text, SpeechStyle style, int durationTicks) {
        if (text == null || text.isBlank()) return;
        this.entityData.set(SPEECH_BUBBLE_TEXT, text.length() > 48 ? text.substring(0, 48) : text);
        this.entityData.set(SPEECH_BUBBLE_STYLE, (style != null ? style : SpeechStyle.NORMAL).ordinal());
        this.entityData.set(SPEECH_BUBBLE_TICKS, Math.max(20, durationTicks));
    }

    public void applyHpUpgradeTier(int tier, boolean healToFull) {
        applyInfusionTiers(tier, this.hasteTier, this.aegisTier, healToFull);
    }

    public void applyInfusionTiers(int hpTier, int hasteTier, int aegisTier, boolean healToFull) {
        this.hasteTier = Math.max(0, Math.min(InfusionTrack.MAX_TIER, hasteTier));
        this.aegisTier = Math.max(0, Math.min(InfusionTrack.MAX_TIER, aegisTier));

        double maxHp = HpUpgradeTier.byTier(hpTier).getMaxHealth();
        var hpAttr = this.getAttribute(Attributes.MAX_HEALTH);
        if (hpAttr != null) {
            hpAttr.setBaseValue(maxHp);
        }
        if (healToFull || this.getHealth() > maxHp) {
            this.setHealth((float) maxHp);
        }

        applyMovementAndDefenseTiers(this.hasteTier, this.aegisTier);
    }

    public void applyMovementAndDefenseTiers(int hasteTier, int aegisTier) {
        this.hasteTier = Math.max(0, Math.min(InfusionTrack.MAX_TIER, hasteTier));
        this.aegisTier = Math.max(0, Math.min(InfusionTrack.MAX_TIER, aegisTier));

        var speedAttr = this.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speedAttr != null) {
            speedAttr.setBaseValue(0.30D + InfusionTrack.getMoveSpeedBonus(this.hasteTier));
        }

        var armorAttr = this.getAttribute(Attributes.ARMOR);
        if (armorAttr != null) {
            armorAttr.setBaseValue(InfusionTrack.getArmorBonus(this.aegisTier));
        }

        var kbAttr = this.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
        if (kbAttr != null) {
            kbAttr.setBaseValue(InfusionTrack.getKnockbackResistance(this.aegisTier));
        }
    }

    public float getWorkSpeedMultiplier() {
        float base = InfusionTrack.getWorkSpeedMultiplier(this.hasteTier);
        if (hasMysticFortuneHasteBuff()) {
            base *= 1.35F;
        }
        if (activeStationCopperBoost) {
            base *= StationCopperBoostLogic.WORK_SPEED_MULTIPLIER;
        }
        return base;
    }

    public boolean hasActiveStationCopperBoost() {
        return activeStationCopperBoost;
    }

    public void syncStationCopperBoostState(WorkArea area) {
        boolean active = area != null && area.isCopperBoostActive();
        if (this.activeStationCopperBoost == active) return;
        this.activeStationCopperBoost = active;
        var speedAttr = this.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speedAttr != null) {
            speedAttr.removeModifier(COPPER_STATION_SPEED_MOD_ID);
            if (active) {
                speedAttr.addTransientModifier(new AttributeModifier(
                        COPPER_STATION_SPEED_MOD_ID,
                        StationCopperBoostLogic.MOVE_SPEED_BONUS,
                        AttributeModifier.Operation.ADD_VALUE
                ));
            }
        }
    }

    public boolean canAttemptStationCopperRefill(UUID areaId, long gameTime, long cooldownTicks) {
        if (areaId == null) return false;
        Long lastMiss = stationCopperRefillMissTick.get(areaId);
        return lastMiss == null || gameTime - lastMiss >= cooldownTicks;
    }

    public void markStationCopperRefillMiss(UUID areaId, long gameTime) {
        if (areaId != null) {
            stationCopperRefillMissTick.put(areaId, gameTime);
        }
    }

    public boolean canShowStationCopperEmptyBubble(long gameTime, long cooldownTicks) {
        if (gameTime - lastStationCopperEmptyBubbleTick >= cooldownTicks) {
            lastStationCopperEmptyBubbleTick = gameTime;
            return true;
        }
        return false;
    }

    public int getHasteTier() { return hasteTier; }
    public int getAegisTier() { return aegisTier; }

    public void notifyNeedsCookedFoodThrottled() {
        if (!(level() instanceof ServerLevel sl)) return;
        long now = sl.getGameTime();
        if (now - lastNeedsCookedBubbleTick >= 120L) {
            lastNeedsCookedBubbleTick = now;
            showSpeechBubble("Needs cooked food!", SpeechStyle.NORMAL, 60);
        }
    }

    public void tryEatFoodForHeal() {
        int foodSlot = inventory.findBestFoodSlot(level(), taskSettings.getDietMode());
        if (foodSlot < 0) {
            if (inventory.hasBlockedFood(level(), taskSettings.getDietMode())) {
                notifyNeedsCookedFoodThrottled();
            }
            return;
        }
        ItemStack food = inventory.getHandler().getStackInSlot(foodSlot);
        FoodProperties props = food.get(DataComponents.FOOD);
        if (props == null) return;
        float heal = Math.max(4.0F, props.nutrition() * 1.5F);
        float satMod = props.saturation() / Math.max(1.0F, props.nutrition() * 2.0F);
        int beneficialCount = EarthlingDietHelper.countBeneficialEffects(props);
        boolean allowOvercharge = !EarthlingDietHelper.isHarmfulFood(props) && beneficialCount > 0;
        float moodGain = EarthlingMood.computeFoodMoodGain(props.nutrition(), satMod, beneficialCount);
        food.shrink(1);
        inventory.getHandler().setStackInSlot(foodSlot, food.isEmpty() ? ItemStack.EMPTY : food);
        restoreMoodAndHeal(moodGain, heal, true, allowOvercharge);
        showSpeechBubble("Yum! Feeling better!", SpeechStyle.NORMAL, 50);
    }

    public void notifyTorchUnderAttack(BlockPos torchPos, LivingEntity attacker) {
        if (attacker == null || !attacker.isAlive()) return;
        if (!(level() instanceof ServerLevel sl) || isScared()) return;
        if (isGuardCapable(sl) && HostileTargetHelper.isValidUrgentTarget(this, getOwner(), attacker)) {
            this.urgentGuardTarget = attacker;
            setGuardAlertTicks(100);
            showSpeechBubble("Defending the Bright Torch!", SpeechStyle.ALERT_RED, 75);
        }
    }

    public void notifyAllyUnderAttack(LivingEntity victim, LivingEntity attacker, boolean urgentDamage) {
        if (attacker == null || !attacker.isAlive()) return;
        if (!(level() instanceof ServerLevel sl) || isScared()) return;
        if (!isGuardCapable(sl) || !HostileTargetHelper.isValidUrgentTarget(this, getOwner(), attacker)) {
            return;
        }
        if (urgentDamage || this.urgentGuardTarget == null) {
            boolean hadUrgent = this.urgentGuardTarget != null;
            this.urgentGuardTarget = attacker;
            setGuardAlertTicks(100);
            if (!hadUrgent && !hasActiveSpeechBubble()) {
                String victimName = victim instanceof Player ? "you" : victim.getName().getString();
                showSpeechBubble("Defending " + victimName + "!", SpeechStyle.ALERT_RED, 65);
            }
        }
    }

    public void notifyGuardRally(LivingEntity target) {
        if (target == null || !target.isAlive()) return;
        if (!(level() instanceof ServerLevel sl) || isScared()) return;
        if (isGuardCapable(sl)
                && this.urgentGuardTarget == null
                && HostileTargetHelper.isValidUrgentTarget(this, getOwner(), target)) {
            this.urgentGuardTarget = target;
            setGuardAlertTicks(80);
            showSpeechBubble("On my way to help!", SpeechStyle.ALERT_RED, 60);
        }
    }

    public GuardDutyMode resolveGuardDutyMode(ServerLevel sl) {
        PlayerSettlement settlement = resolveOwnerSettlement(sl);
        if (settlement == null) return GuardDutyMode.NONE;
        EarthlingRecord rec = getRecordId() != null ? settlement.getEarthling(getRecordId()) : settlement.findEarthlingByEntityId(getUUID());
        return rec != null ? rec.getGuardDutyMode() : GuardDutyMode.NONE;
    }

    public boolean isGuardCapable(ServerLevel sl) {
        GuardDutyMode mode = resolveGuardDutyMode(sl);
        return GuardCombatLogic.isGuardCapable(mode, !getAssignedWorkAreasOfType(sl, WorkAreaType.GUARD).isEmpty());
    }

    public List<WorkArea> getAssignedWorkAreasAll(ServerLevel sl) {
        PlayerSettlement settlement = resolveOwnerSettlement(sl);
        if (settlement == null) return List.of();
        EarthlingRecord rec = getRecordId() != null ? settlement.getEarthling(getRecordId()) : settlement.findEarthlingByEntityId(getUUID());
        if (rec == null) return List.of();
        List<WorkArea> result = new java.util.ArrayList<>();
        for (UUID id : rec.getAssignedWorkAreaIds()) {
            WorkArea wa = settlement.getWorkArea(id);
            if (wa != null) {
                result.add(wa);
            }
        }
        return result;
    }

    public EarthlingEntity resolveEscortTargetEntity(ServerLevel sl) {
        PlayerSettlement settlement = resolveOwnerSettlement(sl);
        if (settlement == null) return null;
        EarthlingRecord rec = getRecordId() != null ? settlement.getEarthling(getRecordId()) : settlement.findEarthlingByEntityId(getUUID());
        if (rec == null || rec.getGuardDutyMode() != GuardDutyMode.ESCORT_EARTHLING || rec.getGuardEscortTargetId() == null) {
            return null;
        }
        EarthlingRecord targetRec = settlement.getEarthling(rec.getGuardEscortTargetId());
        if (targetRec == null || targetRec.getStatus() != EarthlingRecord.Status.ACTIVE || targetRec.getActiveEntityId() == null) {
            return null;
        }
        EarthlingEntity entity = TotemRitualService.findActiveEntity(sl.getServer(), targetRec.getActiveEntityId());
        if (entity == null || !entity.isAlive() || entity.level() != sl || entity == this) {
            return null;
        }
        return entity;
    }

    public SupportDutyMode resolveSupportDutyMode(ServerLevel sl) {
        PlayerSettlement settlement = resolveOwnerSettlement(sl);
        if (settlement == null) return SupportDutyMode.NONE;
        EarthlingRecord rec = getRecordId() != null ? settlement.getEarthling(getRecordId()) : settlement.findEarthlingByEntityId(getUUID());
        return rec != null ? rec.getSupportDutyMode() : SupportDutyMode.NONE;
    }

    public EarthlingEntity resolveSupportEscortTargetEntity(ServerLevel sl) {
        PlayerSettlement settlement = resolveOwnerSettlement(sl);
        if (settlement == null) return null;
        EarthlingRecord rec = getRecordId() != null ? settlement.getEarthling(getRecordId()) : settlement.findEarthlingByEntityId(getUUID());
        if (rec == null || rec.getSupportDutyMode() != SupportDutyMode.ESCORT_EARTHLING || rec.getSupportEscortTargetId() == null) {
            return null;
        }
        EarthlingRecord targetRec = settlement.getEarthling(rec.getSupportEscortTargetId());
        if (targetRec == null || targetRec.getStatus() != EarthlingRecord.Status.ACTIVE || targetRec.getActiveEntityId() == null) {
            return null;
        }
        EarthlingEntity entity = TotemRitualService.findActiveEntity(sl.getServer(), targetRec.getActiveEntityId());
        if (entity == null || !entity.isAlive() || entity.level() != sl || entity == this) {
            return null;
        }
        return entity;
    }

    private void applySupportDutyWorkState(ServerLevel sl, PlayerSettlement settlement, EarthlingRecord rec, WorkArea area) {
        String dimId = sl.dimension().location().toString();
        BlockPos chest = WorkAreaChestResolver.resolveChestForEarthling(
                settlement,
                area,
                rec != null ? rec.getAssignedWorkAreaIds() : List.of(),
                dimId,
                (dim, pos) -> isValidLinkedChestAt(sl, dim, pos),
                wa -> scanChestInWorkAreaCached(sl, wa)
        );
        if (chest != null) {
            if (!chest.equals(getLinkedChestPos()) || !dimId.equals(getLinkedChestDim())) {
                setLinkedChest(chest, dimId);
            }
        } else if (getLinkedChestPos() != null) {
            setLinkedChest(null, "");
        }

        cachedActiveWorkAreaId = area != null ? area.getId() : null;
        setActiveWorkRole(WorkAreaType.SHRINE);
        setMinerActive(false);
        syncStationCopperBoostState(area);
        if (area != null && area.getType() == WorkAreaType.SHRINE) {
            taskSettings.setMysticSpellFocus(area.getMysticSpellFocus());
            taskSettings.setAllowMysticCatalysts(area.isAllowSpecialtyCatalysts());
        }
        if (taskSettings.isTaskRunning() || getActiveTaskMode() != EarthlingTaskMode.MYSTIC) {
            taskSettings.setMode(EarthlingTaskMode.MYSTIC);
            taskSettings.setTaskRunning(false);
            setSimActivity(SimActivity.NONE);
            setWorkState(EarthlingWorkState.IDLE);
            syncTaskSettings();
            if (workGoal != null) workGoal.invalidatePlan();
            if (simGoal != null) simGoal.invalidateState();
        }
    }

    public int getArcaneCharge() {
        return this.entityData.get(ARCANE_CHARGE);
    }

    public void setArcaneCharge(int charge) {
        int clamped = Math.max(0, Math.min(MysticStaffHelper.MAX_CHARGE, charge));
        if (this.entityData.get(ARCANE_CHARGE) != clamped) {
            this.entityData.set(ARCANE_CHARGE, clamped);
        }
    }

    public int getDrillCharge() {
        return this.entityData.get(DRILL_CHARGE);
    }

    public void setDrillCharge(int charge) {
        int clamped = Math.max(0, Math.min(CopperDrillLogic.MAX_DRILL_CHARGE, charge));
        if (this.entityData.get(DRILL_CHARGE) != clamped) {
            this.entityData.set(DRILL_CHARGE, clamped);
        }
    }

    public void consumeDrillCharge(int amount) {
        if (amount <= 0) return;
        setDrillCharge(getDrillCharge() - amount);
    }

    public void syncMysticStaffChargeFromInventory() {
        int slot = inventory.findSlot(s -> s.getItem() instanceof MysticStaffItem);
        if (slot < 0) {
            setArcaneCharge(0);
            return;
        }
        ItemStack staff = inventory.getHandler().getStackInSlot(slot);
        setArcaneCharge(MysticStaffHelper.getCharge(staff));
    }

    public void applyMysticBuff(MysticSpellFocus focus, int durationTicks) {
        if (focus == null || durationTicks <= 0) return;
        switch (focus) {
            case VITALITY_HEAL -> mysticVitalityHealTicks = Math.max(mysticVitalityHealTicks, durationTicks);
            case HARVEST_FLOCK -> mysticHarvestFlockTicks = Math.max(mysticHarvestFlockTicks, durationTicks);
            case FORTUNE_HASTE -> mysticFortuneHasteTicks = Math.max(mysticFortuneHasteTicks, durationTicks);
            case VALOR_WARD -> mysticValorWardTicks = Math.max(mysticValorWardTicks, durationTicks);
            case AUTO -> {}
        }
        updateMysticBuffMaskAndModifiers();
    }

    public boolean hasMysticVitalityHealBuff() { return (this.entityData.get(MYSTIC_BUFF_MASK) & 1) != 0; }
    public boolean hasMysticHarvestFlockBuff() { return (this.entityData.get(MYSTIC_BUFF_MASK) & 2) != 0; }
    public boolean hasMysticFortuneHasteBuff() { return (this.entityData.get(MYSTIC_BUFF_MASK) & 4) != 0; }
    public boolean hasMysticValorWardBuff() { return (this.entityData.get(MYSTIC_BUFF_MASK) & 8) != 0; }
    public boolean hasAnyMysticBuff() { return this.entityData.get(MYSTIC_BUFF_MASK) != 0; }

    public int getMysticBuffRemaining(MysticSpellFocus focus) {
        if (focus == null) return 0;
        return switch (focus) {
            case VITALITY_HEAL -> mysticVitalityHealTicks;
            case HARVEST_FLOCK -> mysticHarvestFlockTicks;
            case FORTUNE_HASTE -> mysticFortuneHasteTicks;
            case VALOR_WARD -> mysticValorWardTicks;
            case AUTO -> Math.max(
                    Math.max(mysticVitalityHealTicks, mysticHarvestFlockTicks),
                    Math.max(mysticFortuneHasteTicks, mysticValorWardTicks)
            );
        };
    }

    private void tickMysticBuffTimers(ServerLevel sl) {
        boolean changed = false;
        if (mysticVitalityHealTicks > 0) {
            mysticVitalityHealTicks--;
            if (mysticVitalityHealTicks % 20 == 0 && getMood() < EarthlingMood.MAX_MOOD) {
                setMood(getMood() + 1.0F);
            }
            if (mysticVitalityHealTicks == 0) changed = true;
        }
        if (mysticHarvestFlockTicks > 0) {
            mysticHarvestFlockTicks--;
            if (mysticHarvestFlockTicks == 0) changed = true;
        }
        if (mysticFortuneHasteTicks > 0) {
            mysticFortuneHasteTicks--;
            if (mysticFortuneHasteTicks == 0) changed = true;
        }
        if (mysticValorWardTicks > 0) {
            mysticValorWardTicks--;
            if (mysticValorWardTicks == 0) changed = true;
        }
        if (changed || (this.tickCount % 20 == 0)) {
            updateMysticBuffMaskAndModifiers();
        }
    }

    private void updateMysticBuffMaskAndModifiers() {
        int mask = 0;
        if (mysticVitalityHealTicks > 0) mask |= 1;
        if (mysticHarvestFlockTicks > 0) mask |= 2;
        if (mysticFortuneHasteTicks > 0) mask |= 4;
        if (mysticValorWardTicks > 0) mask |= 8;
        if (this.entityData.get(MYSTIC_BUFF_MASK) != mask) {
            this.entityData.set(MYSTIC_BUFF_MASK, mask);
        }

        if (!level().isClientSide) {
            boolean wardActive = mysticValorWardTicks > 0;
            var armorAttr = this.getAttribute(Attributes.ARMOR);
            if (armorAttr != null) {
                if (wardActive && !armorAttr.hasModifier(MYSTIC_WARD_ARMOR_MOD_ID)) {
                    armorAttr.addTransientModifier(new AttributeModifier(
                            MYSTIC_WARD_ARMOR_MOD_ID, 4.0D, AttributeModifier.Operation.ADD_VALUE));
                } else if (!wardActive && armorAttr.hasModifier(MYSTIC_WARD_ARMOR_MOD_ID)) {
                    armorAttr.removeModifier(MYSTIC_WARD_ARMOR_MOD_ID);
                }
            }
            var kbAttr = this.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
            if (kbAttr != null) {
                if (wardActive && !kbAttr.hasModifier(MYSTIC_WARD_KB_MOD_ID)) {
                    kbAttr.addTransientModifier(new AttributeModifier(
                            MYSTIC_WARD_KB_MOD_ID, 0.25D, AttributeModifier.Operation.ADD_VALUE));
                } else if (!wardActive && kbAttr.hasModifier(MYSTIC_WARD_KB_MOD_ID)) {
                    kbAttr.removeModifier(MYSTIC_WARD_KB_MOD_ID);
                }
            }
        }
    }

    private void tickBlessedFarmAndBarnZones(ServerLevel sl) {
        PlayerSettlement settlement = resolveOwnerSettlement(sl);
        if (settlement == null) return;
        String dimId = sl.dimension().location().toString();
        long now = sl.getGameTime();
        for (WorkArea area : settlement.getWorkAreas()) {
            if (area == null || !dimId.equals(area.getDimension())) continue;
            if (area.getType() != WorkAreaType.FARM && area.getType() != WorkAreaType.BARN) continue;
            if (!area.tryClaimZoneBloomPulse(now, 38L)) continue;
            if (!sl.isLoaded(area.getCenter())) continue;

            if (area.getType() == WorkAreaType.FARM) {
                BlockPos min = area.getMinPos();
                BlockPos max = area.getMaxPos();
                int dx = Math.max(1, max.getX() - min.getX() + 1);
                int dy = Math.max(1, max.getY() - min.getY() + 1);
                int dz = Math.max(1, max.getZ() - min.getZ() + 1);
                int grown = 0;
                for (int attempt = 0; attempt < 24 && grown < 6; attempt++) {
                    BlockPos sample = new BlockPos(
                            min.getX() + sl.random.nextInt(dx),
                            min.getY() + sl.random.nextInt(dy),
                            min.getZ() + sl.random.nextInt(dz)
                    );
                    if (!sl.isLoaded(sample)) continue;
                    BlockState st = sl.getBlockState(sample);
                    if (st.getBlock() instanceof BonemealableBlock growable
                            && (st.getBlock() instanceof CropBlock || st.getBlock() instanceof SweetBerryBushBlock || st.getBlock() instanceof net.minecraft.world.level.block.StemBlock)
                            && growable.isValidBonemealTarget(sl, sample, st)) {
                        growable.performBonemeal(sl, sl.random, sample, st);
                        sl.sendParticles(ParticleTypes.HAPPY_VILLAGER,
                                sample.getX() + 0.5, sample.getY() + 0.4, sample.getZ() + 0.5,
                                3, 0.25, 0.15, 0.25, 0.02);
                        grown++;
                    }
                }
            } else {
                net.minecraft.world.phys.AABB box = new net.minecraft.world.phys.AABB(area.getMinPos())
                        .minmax(new net.minecraft.world.phys.AABB(area.getMaxPos()))
                        .inflate(1.5, 2.0, 1.5);
                List<Animal> babies = sl.getEntitiesOfClass(Animal.class, box, a -> a.isAlive() && a.isBaby());
                int boosted = 0;
                for (Animal baby : babies) {
                    if (boosted >= 6) break;
                    baby.ageUp(45, true);
                    sl.sendParticles(ParticleTypes.HAPPY_VILLAGER,
                            baby.getX(), baby.getY() + baby.getBbHeight() + 0.2, baby.getZ(),
                            3, 0.2, 0.15, 0.2, 0.02);
                    boosted++;
                }
            }
        }
    }

    public LivingEntity consumeUrgentGuardTarget() {
        LivingEntity t = this.urgentGuardTarget;
        this.urgentGuardTarget = null;
        return t;
    }

    public PlayerSettlement resolveOwnerSettlement(ServerLevel sl) {
        UUID owner = getOwnerUuid();
        if (sl == null || owner == null) return null;
        return SettlementSavedData.get(sl.getServer()).getIfPresent(owner);
    }

    public List<WorkArea> getAssignedWorkAreasOfType(ServerLevel sl, WorkAreaType type) {
        PlayerSettlement settlement = resolveOwnerSettlement(sl);
        if (settlement == null) return List.of();
        EarthlingRecord rec = getRecordId() != null ? settlement.getEarthling(getRecordId()) : settlement.findEarthlingByEntityId(getUUID());
        if (rec == null) return List.of();
        List<WorkArea> result = new java.util.ArrayList<>();
        for (UUID id : rec.getAssignedWorkAreaIds()) {
            WorkArea wa = settlement.getWorkArea(id);
            if (wa != null && wa.getType() == type) {
                result.add(wa);
            }
        }
        return result;
    }

    public WorkArea resolveCurrentWorkArea(ServerLevel sl) {
        if (cachedActiveWorkAreaId == null) return null;
        PlayerSettlement settlement = resolveOwnerSettlement(sl);
        return settlement == null ? null : settlement.getWorkArea(cachedActiveWorkAreaId);
    }

    public MineShaftGateRecord resolveCurrentMineGate(ServerLevel sl) {
        if (cachedActiveMineGateId == null) return null;
        PlayerSettlement settlement = resolveOwnerSettlement(sl);
        return settlement == null ? null : settlement.getMineShaftGate(cachedActiveMineGateId);
    }

    public FarmCropFilter getActiveFarmCropFilter() {
        return activeFarmCropFilter != null ? activeFarmCropFilter : FarmCropFilter.ANY;
    }

    public CookItemFilter getActiveCookItemFilter() {
        return activeCookItemFilter != null ? activeCookItemFilter : CookItemFilter.ANY;
    }

    public CookItemFilter getEffectiveCookItemFilter() {
        CookItemFilter areaFilter = getActiveCookItemFilter();
        if (!areaFilter.isAny()) {
            return areaFilter;
        }
        return taskSettings.getCookItemFilter() != null ? taskSettings.getCookItemFilter() : CookItemFilter.ANY;
    }

    public CookItemFilter getActiveSmeltItemFilter() {
        return activeSmeltItemFilter != null ? activeSmeltItemFilter : CookItemFilter.ANY;
    }

    public CookItemFilter getEffectiveSmeltItemFilter() {
        CookItemFilter areaFilter = getActiveSmeltItemFilter();
        if (!areaFilter.isAny()) {
            return areaFilter;
        }
        return taskSettings.getSmeltItemFilter() != null ? taskSettings.getSmeltItemFilter() : CookItemFilter.ANY;
    }

    public BlacksmithMaterialFilter getEffectiveBlacksmithMaterialFilter() {
        if (cachedActiveWorkAreaId != null && activeBlacksmithMaterialFilter != null) {
            return activeBlacksmithMaterialFilter;
        }
        return taskSettings.getBlacksmithMaterialFilter() != null
                ? taskSettings.getBlacksmithMaterialFilter()
                : BlacksmithMaterialFilter.DEFAULT;
    }

    public FishingLootFilter getActiveFishingLootFilter() {
        return activeFishingLootFilter != null ? activeFishingLootFilter : FishingLootFilter.ALL;
    }

    private boolean isSwimmingInWater() {
        return this.isInWater() && this.getFluidHeight(FluidTags.WATER) > this.getFluidJumpThreshold();
    }

    @Override
    public boolean canDrownInFluidType(net.neoforged.neoforge.fluids.FluidType type) {
        return false;
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return source.is(DamageTypes.DROWN) || super.isInvulnerableTo(source);
    }

    private void tickActionAnimServer(ServerLevel sl) {
        if (actionAnimTicksRemaining <= 0) {
            return;
        }
        if (getActionAnim() == EarthlingActionAnim.EAT) {
            ItemStack food = getActionAnimItem();
            if (!food.isEmpty() && actionAnimTicksRemaining % 5 == 0) {
                sl.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, food),
                        getX(), getY() + 1.25, getZ(),
                        2, 0.12, 0.06, 0.12, 0.04);
            }
            if (actionAnimTicksRemaining == 18 || actionAnimTicksRemaining == 9) {
                sl.playSound(null, blockPosition(), SoundEvents.GENERIC_EAT, SoundSource.NEUTRAL,
                        0.35F, 1.15F + getRandom().nextFloat() * 0.25F);
            }
        }
        actionAnimTicksRemaining--;
        if (actionAnimTicksRemaining <= 0) {
            clearActionAnim();
        }
    }

    @Override
    public boolean causeFallDamage(float fallDistance, float damageMultiplier, DamageSource source) {
        if (!level().isClientSide && level() instanceof ServerLevel sl && fallDistance > 1.8F) {
            liftController.notifySafeLanding(sl, fallDistance);
        }
        return false;
    }

    @Override
    public boolean canTrample(BlockState state, BlockPos pos, float fallDistance) {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        UUID owner = getOwnerUuid();
        if (owner != null && !owner.equals(player.getUUID())) {
            if (!level().isClientSide) {
                player.displayClientMessage(Component.translatable("msg.hearthling.not_your_earthling"), true);
            }
            return InteractionResult.FAIL;
        }

        ItemStack held = player.getItemInHand(hand);
        FoodProperties food = held.get(DataComponents.FOOD);
        if (food != null && !player.isShiftKeyDown()) {
            if (!level().isClientSide) {
                if (!EarthlingDietHelper.isFoodAllowed(level(), held, taskSettings.getDietMode())) {
                    showSpeechBubble("Needs cooked food!", SpeechStyle.NORMAL, 55);
                    return InteractionResult.sidedSuccess(false);
                }
                float satMod = food.saturation() / Math.max(1.0F, food.nutrition() * 2.0F);
                int beneficialCount = EarthlingDietHelper.countBeneficialEffects(food);
                boolean allowOvercharge = !EarthlingDietHelper.isHarmfulFood(food) && beneficialCount > 0;
                float gain = EarthlingMood.computeFoodMoodGain(food.nutrition(), satMod, beneficialCount);
                restoreMoodAndHeal(gain, food.nutrition(), true, allowOvercharge);
                triggerActionAnim(EarthlingActionAnim.EAT, held);
                trySpeak(EarthlingVoiceController.VoiceCategory.GREETING);
                if (!player.getAbilities().instabuild) {
                    held.shrink(1);
                }
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }

        if (!level().isClientSide && player instanceof ServerPlayer sp) {
            trySpeak(EarthlingVoiceController.VoiceCategory.GREETING);
            triggerActionAnim(EarthlingActionAnim.HAPPY, ItemStack.EMPTY);
            openGuiFor(sp);
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    public void openGuiFor(ServerPlayer player) {
        ContainerData data = createMenuData();
        player.openMenu(
                new SimpleMenuProvider(
                        (id, playerInv, p) -> new EarthlingMenu(id, playerInv, this, data),
                        this.hasCustomName() ? this.getCustomName() : Component.translatable("entity.hearthling.earthling")
                ),
                buf -> {
                    buf.writeInt(this.getId());
                    buf.writeNbt(this.taskSettings.toTag());
                    BlockPos chest = this.getLinkedChestPos();
                    buf.writeBoolean(chest != null);
                    if (chest != null) {
                        buf.writeBlockPos(chest);
                    }
                }
        );
    }

    private void tickAutoEat(ServerLevel level) {
        if (autoEatCheckCooldown > 0) {
            autoEatCheckCooldown--;
            return;
        }
        boolean needsMood = EarthlingMood.shouldAutoEat(getMood());
        boolean needsHeal = getHealth() < getMaxHealth() * 0.45f;
        if (!needsMood && !needsHeal) {
            return;
        }
        ServerLevel chestLevel = resolveLinkedChestLevel(level.getServer());
        BlockPos chestPos = getLinkedChestPos();
        EarthlingInventory.FoodConsumedResult ate = inventory.tryConsumeFood(
                level, chestLevel, chestPos, taskSettings.getDietMode());
        if (ate.consumed()) {
            restoreMoodAndHeal(ate.moodGain(), ate.healAmount(), true, ate.allowsOvercharge());
            triggerActionAnim(EarthlingActionAnim.EAT, ate.consumedStack());
            trySpeak(EarthlingVoiceController.VoiceCategory.EAT_HAPPY);
            autoEatCheckCooldown = 4;
        } else {
            autoEatCheckCooldown = 20;
            if (ate.blockedByDiet()) {
                notifyNeedsCookedFoodThrottled();
            }
            if (needsMood) {
                trySpeak(EarthlingVoiceController.VoiceCategory.LOW_MOOD);
            }
        }
    }

    public boolean callToPlayer(ServerPlayer player) {
        if (player == null || !(level() instanceof ServerLevel sl)) return false;
        if (player.level() != sl) {
            player.displayClientMessage(Component.translatable("msg.hearthling.earthling_other_dimension"), true);
            return false;
        }
        liftController.releaseAndCleanup(sl);
        ropeTravelController.releaseAndCleanup(sl);
        getNavigation().stop();
        if (workGoal != null) {
            workGoal.invalidatePlan();
        }
        BlockPos dest = findSafeCallDestination(sl, player);
        teleportTo(dest.getX() + 0.5, dest.getY(), dest.getZ() + 0.5);
        if (resolveCurrentMineGate(sl) == null && resolveCurrentWorkArea(sl) == null) {
            setWorkOrigin(dest);
            setWorkDirection(player.getDirection());
        }
        triggerActionAnim(EarthlingActionAnim.HAPPY, ItemStack.EMPTY);
        trySpeak(EarthlingVoiceController.VoiceCategory.FOLLOW);
        sl.sendParticles(ParticleTypes.HAPPY_VILLAGER, dest.getX() + 0.5, dest.getY() + 0.8, dest.getZ() + 0.5,
                10, 0.3, 0.3, 0.3, 0.03);
        player.displayClientMessage(Component.translatable("msg.hearthling.called_earthling"), true);
        return true;
    }

    private static BlockPos findSafeCallDestination(ServerLevel level, ServerPlayer player) {
        BlockPos playerPos = player.blockPosition();
        Direction facing = player.getDirection();
        BlockPos twoAhead = playerPos.relative(facing, 2);
        if (isSafeCallStandSpot(level, twoAhead)) {
            return twoAhead;
        }
        BlockPos oneAhead = playerPos.relative(facing, 1);
        if (isSafeCallStandSpot(level, oneAhead)) {
            return oneAhead;
        }
        for (int dy : new int[]{0, 1, -1}) {
            for (Direction dir : Direction.Plane.HORIZONTAL) {
                BlockPos cand = playerPos.offset(dir.getStepX(), dy, dir.getStepZ());
                if (isSafeCallStandSpot(level, cand)) {
                    return cand;
                }
            }
            for (int dx = -1; dx <= 1; dx += 2) {
                for (int dz = -1; dz <= 1; dz += 2) {
                    BlockPos cand = playerPos.offset(dx, dy, dz);
                    if (isSafeCallStandSpot(level, cand)) {
                        return cand;
                    }
                }
            }
        }
        return playerPos;
    }

    private static boolean isSafeCallStandSpot(ServerLevel level, BlockPos pos) {
        if (!level.isLoaded(pos) || !level.isLoaded(pos.above()) || !level.isLoaded(pos.below())) {
            return false;
        }
        BlockState feet = level.getBlockState(pos);
        if (feet.blocksMotion() || feet.getFluidState().is(FluidTags.LAVA)) {
            return false;
        }
        BlockState head = level.getBlockState(pos.above());
        if (head.blocksMotion() || head.getFluidState().is(FluidTags.LAVA)) {
            return false;
        }
        BlockState below = level.getBlockState(pos.below());
        if (below.getFluidState().is(FluidTags.LAVA)) {
            return false;
        }
        return below.blocksMotion() || !feet.getFluidState().isEmpty() || !below.getFluidState().isEmpty();
    }

    private ContainerData createMenuData() {
        return new ContainerData() {
            @Override
            public int get(int index) {
                return switch (index) {
                    case EarthlingMenu.DATA_MOOD -> Math.round(getMood());
                    case EarthlingMenu.DATA_HEALTH -> Math.round(getHealth());
                    case EarthlingMenu.DATA_MAX_HEALTH -> Math.round(getMaxHealth());
                    case EarthlingMenu.DATA_ACTIVE_TOOL_SLOT -> getActiveToolSlot();
                    case EarthlingMenu.DATA_WORK_STATE -> getWorkState().ordinal();
                    case EarthlingMenu.DATA_TASK_MODE -> taskSettings.getMode().ordinal();
                    case EarthlingMenu.DATA_HAS_CHEST -> getLinkedChestPos() != null ? 1 : 0;
                    case EarthlingMenu.DATA_TASK_RUNNING -> taskSettings.isTaskRunning() ? 1 : 0;
                    case EarthlingMenu.DATA_SIM_ACTIVITY -> getSimActivity().ordinal();
                    case EarthlingMenu.DATA_ARCANE_CHARGE -> getArcaneCharge();
                    case EarthlingMenu.DATA_DRILL_CHARGE -> getDrillCharge();
                    default -> 0;
                };
            }

            @Override
            public void set(int index, int value) {}

            @Override
            public int getCount() {
                return EarthlingMenu.DATA_COUNT;
            }
        };
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.is(DamageTypes.DROWN)) {
            return false;
        }
        if (level().isClientSide) {
            return super.hurt(source, amount);
        }
        if (EarthlingAllianceHelper.shouldBlockFriendlyFire(this, source)) {
            EarthlingAllianceHelper.clearTargetIfTargeting(source, this);
            return false;
        }
        float remaining = this.getHealth() - amount;
        if (remaining <= 0.5f) {
            retreatToTotemOnDefeat();
            return true;
        }
        boolean hit = super.hurt(source, amount);
        if (hit) {
            setMood(EarthlingMood.applyDamagePenalty(getMood(), amount));
            trySpeak(EarthlingVoiceController.VoiceCategory.HURT);
        }
        return hit;
    }

    @Override
    public void die(DamageSource source) {
        if (!level().isClientSide) {
            retreatToTotemOnDefeat();
            return;
        }
        super.die(source);
    }

    /**
     * Retreats safely back into the bound Totem (or Overworld SavedData backup) without dropping items.
     */
    public void retreatToTotemOnDefeat() {
        if (!(level() instanceof ServerLevel sl)) return;
        trySpeak(EarthlingVoiceController.VoiceCategory.RETREAT);
        liftController.releaseAndCleanup(sl);
        ropeTravelController.releaseAndCleanup(sl);
        this.setHealth(1.0F);
        this.setMood(Math.min(getMood(), 15.0F));
        this.taskSettings.setTaskRunning(false);
        this.syncTaskSettings();
        this.setWorkState(EarthlingWorkState.IDLE);

        // Mark FALLEN in SettlementSavedData (preserving name, HP tier, inventory, and Work Areas)
        PlayerSettlement settlement = resolveOwnerSettlement(sl);
        if (settlement != null) {
            EarthlingRecord rec = getRecordId() != null ? settlement.getEarthling(getRecordId()) : settlement.findEarthlingByEntityId(getUUID());
            if (rec != null) {
                settlement.markFallen(rec.getEarthlingId(), exportEarthlingData());
                SettlementSavedData.get(sl.getServer()).setDirty();
                ServerPlayer owner = getOwnerUuid() != null ? sl.getServer().getPlayerList().getPlayer(getOwnerUuid()) : null;
                if (owner != null) {
                    PacketDistributor.sendToPlayer(
                            owner,
                            new S2CEarthlingAlertPacket(
                                    Component.translatable("alert.hearthling.earthling_fallen", rec.getName()), true));
                }
            }
        }

        EarthlingSavedData.get(sl.getServer()).unregisterActive(getOwnerUuid(), getTotemUid(), getUUID());

        sl.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, getX(), getY() + 0.5, getZ(), 16, 0.3, 0.4, 0.3, 0.02);
        sl.playSound(null, blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.NEUTRAL, 0.8f, 1.3f);
        this.discard();
    }

    public boolean recallIntoTotem(ServerPlayer player) {
        if (!(level() instanceof ServerLevel sl)) return false;
        liftController.releaseAndCleanup(sl);
        ropeTravelController.releaseAndCleanup(sl);
        this.taskSettings.setTaskRunning(false);
        this.syncTaskSettings();
        this.setWorkState(EarthlingWorkState.IDLE);

        PlayerSettlement settlement = resolveOwnerSettlement(sl);
        if (settlement != null) {
            EarthlingRecord rec = getRecordId() != null
                    ? settlement.getEarthling(getRecordId())
                    : settlement.findEarthlingByEntityId(getUUID());
            if (rec != null && TotemRitualService.recallSingleRecord(sl.getServer(), rec)) {
                SettlementSavedData.get(sl.getServer()).setDirty();
                EarthlingSavedData.get(sl.getServer()).unregisterActive(getOwnerUuid(), getTotemUid(), getUUID());
                sl.sendParticles(ParticleTypes.HAPPY_VILLAGER, getX(), getY() + 0.5, getZ(), 12, 0.3, 0.3, 0.3, 0.05);
                sl.playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.NEUTRAL, 0.9f, 1.2f);
                return true;
            }
        }

        EarthlingSavedData.get(sl.getServer()).unregisterActive(getOwnerUuid(), getTotemUid(), getUUID());
        sl.sendParticles(ParticleTypes.HAPPY_VILLAGER, getX(), getY() + 0.5, getZ(), 12, 0.3, 0.3, 0.3, 0.05);
        sl.playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.NEUTRAL, 0.9f, 1.2f);
        this.discard();
        return true;
    }

    @Override
    public void remove(RemovalReason reason) {
        super.remove(reason);
        if (!level().isClientSide && level() instanceof ServerLevel sl) {
            // Only unregister if discarded (removal reason != UNLOADED_TO_CHUNK)
            if (reason != null && reason.shouldDestroy()) {
                liftController.releaseAndCleanup(sl);
                ropeTravelController.releaseAndCleanup(sl);
                EarthlingSavedData.get(sl.getServer()).unregisterActive(getOwnerUuid(), getTotemUid(), getUUID());
            }
        }
    }

    public void restoreMoodAndHeal(float moodGain, float healAmount, boolean playFx) {
        restoreMoodAndHeal(moodGain, healAmount, playFx, false);
    }

    public void restoreMoodAndHeal(float moodGain, float healAmount, boolean playFx, boolean allowOvercharge) {
        setMood(EarthlingMood.applyFoodGain(getMood(), moodGain, allowOvercharge));
        if (healAmount > 0) {
            this.heal(healAmount);
        }
        if (getWorkState() == EarthlingWorkState.PAUSED_LOW_MOOD && !EarthlingMood.isExhausted(getMood())) {
            setWorkState(taskSettings.isTaskRunning() ? EarthlingWorkState.WORKING : EarthlingWorkState.IDLE);
        }
        if (playFx && level() instanceof ServerLevel sl) {
            sl.playSound(null, blockPosition(), SoundEvents.GENERIC_EAT, SoundSource.NEUTRAL, 0.7f, 1.25f);
            sl.sendParticles(ParticleTypes.HEART, getX(), getY() + 1.0, getZ(), 5, 0.25, 0.25, 0.25, 0.02);
        }
    }

    public void syncHeldTool() {
        int slot = inventory.getActiveToolSlot();
        this.entityData.set(ACTIVE_TOOL_SLOT, slot);
        ItemStack held = inventory.getActiveTool();
        this.setItemSlot(EquipmentSlot.MAINHAND, held.isEmpty() ? ItemStack.EMPTY : held.copy());
    }

    public void syncInventoryToClient() {
        syncHeldTool();
    }

    public void applyTaskSettings(TaskSettings incoming) {
        if (incoming == null) return;
        boolean wasRunning = this.taskSettings.isTaskRunning();
        this.taskSettings.fromTag(incoming.toTag());
        syncTaskSettings();
        if (this.workGoal != null) {
            this.workGoal.invalidatePlan();
        }
        if (this.simGoal != null) {
            this.simGoal.invalidateState();
        }
        if (!this.taskSettings.isTaskRunning() || this.taskSettings.getMode() == EarthlingTaskMode.IDLE_FOLLOW) {
            setSimActivity(SimActivity.NONE);
            setWorkState(EarthlingWorkState.IDLE);
        } else {
            setWorkState(EarthlingWorkState.WORKING);
            if (!wasRunning) {
                trySpeak(EarthlingVoiceController.VoiceCategory.TASK_START, this.taskSettings.getMode());
            }
        }
    }

    public void syncTaskSettings() {
        this.entityData.set(ACTIVE_TASK, this.taskSettings.getMode().ordinal());
        this.entityData.set(TASK_SETTINGS_TAG, this.taskSettings.toTag());
    }

    public TaskSettings getClientSyncedTaskSettings() {
        TaskSettings s = new TaskSettings();
        s.fromTag(this.entityData.get(TASK_SETTINGS_TAG));
        return s;
    }

    public ServerLevel resolveLinkedChestLevel(MinecraftServer server) {
        if (server == null) return null;
        String dimStr = getLinkedChestDim();
        if (dimStr == null || dimStr.isBlank()) return null;
        ResourceLocation rl = ResourceLocation.tryParse(dimStr);
        if (rl == null) return null;
        return server.getLevel(ResourceKey.create(Registries.DIMENSION, rl));
    }

    public boolean openLinkedChestFor(ServerPlayer player) {
        // Unified Storage integration: if this Earthling is connected to a configured Inventory Shelf
        // (or its linked chest lies inside an Inventory Shelf's Storage Area), open the unified storage UI.
        if (player != null && level() instanceof ServerLevel sl) {
            SettlementSavedData data = SettlementSavedData.get(sl.getServer());
            PlayerSettlement settlement = data.getIfPresent(player.getUUID());
            if (settlement != null) {
                String dim = sl.dimension().location().toString();
                BlockPos linkedPos = getLinkedChestPos();
                WorkArea matchedShelf = null;
                for (WorkArea area : settlement.getWorkAreas()) {
                    if (area.getType() != WorkAreaType.STORAGE || !area.isAreaConfigured()) continue;
                    if (!dim.equals(area.getDimension())) continue;
                    if (linkedPos != null && area.contains(linkedPos)) {
                        matchedShelf = area;
                        break;
                    }
                    if (matchedShelf == null) {
                        matchedShelf = area;
                    }
                }
                if (matchedShelf != null && com.greenmine.hearthling.inventory.UnifiedStorageMenu.openForStation(
                        player, sl, matchedShelf, matchedShelf.getStationPos())) {
                    return true;
                }
            }
        }
        BlockPos chestPos = getLinkedChestPos();
        if (chestPos == null) {
            player.displayClientMessage(Component.translatable("msg.hearthling.no_chest_linked"), true);
            return false;
        }
        return openLinkedChestAt(player, resolveLinkedChestLevel(player.server), chestPos);
    }

    public static boolean openLinkedChestAt(ServerPlayer player, ServerLevel chestLevel, BlockPos chestPos) {
        if (player == null || chestLevel == null || chestPos == null) {
            if (player != null) {
                player.displayClientMessage(Component.translatable("msg.hearthling.no_chest_linked"), true);
            }
            return false;
        }

        int maxRange = EarthlingServerConfig.LINKED_CHEST_REMOTE_ACCESS_RANGE.get();
        if (maxRange >= 0) {
            if (player.level() != chestLevel || player.distanceToSqr(chestPos.getCenter()) > (double) maxRange * maxRange) {
                player.displayClientMessage(Component.translatable("msg.hearthling.chest_out_of_range", maxRange), true);
                return false;
            }
        }

        if (!chestLevel.isLoaded(chestPos)) {
            player.displayClientMessage(Component.translatable("msg.hearthling.chest_unloaded"), true);
            return false;
        }

        BlockEntity be = chestLevel.getBlockEntity(chestPos);
        if (be == null) {
            player.displayClientMessage(Component.translatable("msg.hearthling.chest_missing"), true);
            return false;
        }

        String fallbackName = chestLevel.getBlockState(chestPos).getBlock().getName().getString()
                .replaceAll("%(?:\\d+\\$)?[sd]", "").trim();
        Component title;
        if (be instanceof net.minecraft.world.Nameable nameable) {
            String disp = nameable.getDisplayName().getString().replaceAll("%(?:\\d+\\$)?[sd]", "").trim();
            title = disp.isEmpty()
                    ? Component.translatable("gui.hearthling.linked_chest")
                    : Component.literal(disp);
        } else {
            title = fallbackName.isEmpty()
                    ? Component.translatable("gui.hearthling.linked_chest")
                    : Component.literal(fallbackName);
        }

        Container container = resolveContainer(chestLevel, chestPos, be);
        if (container != null) {
            int rows = Math.max(3, Math.min(6, container.getContainerSize() / 9));
            player.openMenu(
                    new SimpleMenuProvider(
                            (id, inv, p) -> new LinkedChestMenu(
                                    rows == 6 ? ModMenus.LINKED_CHEST_6.get() : ModMenus.LINKED_CHEST_3.get(),
                                    id, inv, container, rows, chestLevel, chestPos
                            ),
                            title
                    ),
                    buf -> {
                        buf.writeVarInt(rows);
                        buf.writeBlockPos(chestPos);
                    }
            );
            return true;
        }

        IItemHandler itemHandler = chestLevel.getCapability(Capabilities.ItemHandler.BLOCK, chestPos, null);
        if (itemHandler != null && itemHandler.getSlots() > 0) {
            int totalSlots = itemHandler.getSlots();
            int visibleSlots = Math.min(RemoteStorageMenu.PAGE_SIZE, Math.max(9, ((totalSlots + 8) / 9) * 9));
            player.openMenu(
                    new SimpleMenuProvider(
                            (id, inv, p) -> RemoteStorageMenu.createServer(id, inv, chestLevel, chestPos, itemHandler),
                            title
                    ),
                    buf -> {
                        buf.writeVarInt(visibleSlots);
                        buf.writeVarInt(totalSlots);
                        buf.writeBlockPos(chestPos);
                    }
            );
            return true;
        }

        player.displayClientMessage(Component.translatable("msg.hearthling.chest_missing"), true);
        return false;
    }

    private static Container resolveContainer(ServerLevel level, BlockPos pos, BlockEntity be) {
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof ChestBlock chestBlock) {
            Container doubleOrSingle = ChestBlock.getContainer(chestBlock, state, level, pos, true);
            if (doubleOrSingle != null) return doubleOrSingle;
        }
        if (be instanceof ChestBlockEntity cbe) return cbe;
        if (be instanceof Container c) return c;
        return null;
    }

    public void notifyOwner(String translationKey) {
        if (!(level() instanceof ServerLevel sl) || getOwnerUuid() == null) return;
        ServerPlayer owner = sl.getServer().getPlayerList().getPlayer(getOwnerUuid());
        if (owner == null) return;
        owner.sendSystemMessage(Component.translatable(translationKey));
        PacketDistributor.sendToPlayer(
                owner,
                new S2CEarthlingAlertPacket(translationKey, getWorkState().isPausedError())
        );
    }

    public void notifyOwnerThrottled(String translationKey, EarthlingWorkState state) {
        long now = level().getGameTime();
        if (state != lastAlertState || now - lastAlertTick >= 100L) {
            lastAlertState = state;
            lastAlertTick = now;
            notifyOwner(translationKey);
        }
    }

    public CompoundTag exportEarthlingData() {
        CompoundTag tag = new CompoundTag();
        tag.put("Inventory", inventory.serializeNBT(this.registryAccess()));
        tag.putFloat("Mood", getMood());
        tag.putFloat("Health", getHealth());
        tag.put("TaskSettings", taskSettings.toTag());
        BlockPos origin = getWorkOrigin();
        tag.putInt("OriginX", origin.getX());
        tag.putInt("OriginY", origin.getY());
        tag.putInt("OriginZ", origin.getZ());
        tag.putInt("WorkDir", getWorkDirection().get3DDataValue());
        BlockPos chest = getLinkedChestPos();
        if (chest != null) {
            tag.putInt("ChestX", chest.getX());
            tag.putInt("ChestY", chest.getY());
            tag.putInt("ChestZ", chest.getZ());
            tag.putString("ChestDim", getLinkedChestDim());
        }
        if (!carriedCaptureOrb.isEmpty()) {
            tag.put("CarriedCaptureOrb", carriedCaptureOrb.save(this.registryAccess()));
        }
        if (!carriedStorageItems.isEmpty()) {
            ListTag haulTag = new ListTag();
            for (ItemStack st : carriedStorageItems) {
                if (!st.isEmpty()) {
                    haulTag.add(st.save(this.registryAccess()));
                }
            }
            tag.put("CarriedStorageItems", haulTag);
        }
        tag.putInt("HasteTier", hasteTier);
        tag.putInt("AegisTier", aegisTier);
        tag.putInt("DrillCharge", getDrillCharge());
        tag.putInt("MysticVitalityTicks", mysticVitalityHealTicks);
        tag.putInt("MysticHarvestTicks", mysticHarvestFlockTicks);
        tag.putInt("MysticFortuneTicks", mysticFortuneHasteTicks);
        tag.putInt("MysticValorTicks", mysticValorWardTicks);
        return tag;
    }

    public void importEarthlingData(CompoundTag tag) {
        if (tag == null) return;
        if (tag.contains("Inventory")) {
            inventory.deserializeNBT(this.registryAccess(), tag.getCompound("Inventory"));
            syncHeldTool();
        }
        if (tag.contains("Mood")) {
            setMood(tag.getFloat("Mood"));
        }
        if (tag.contains("Health")) {
            setHealth(Math.max(1.0F, Math.min(getMaxHealth(), tag.getFloat("Health"))));
        }
        if (tag.contains("TaskSettings")) {
            taskSettings.fromTag(tag.getCompound("TaskSettings"));
            syncTaskSettings();
        }
        if (tag.contains("OriginX")) {
            setWorkOrigin(new BlockPos(tag.getInt("OriginX"), tag.getInt("OriginY"), tag.getInt("OriginZ")));
        }
        if (tag.contains("WorkDir")) {
            setWorkDirection(Direction.from3DDataValue(tag.getInt("WorkDir")));
        }
        if (tag.contains("ChestX")) {
            setLinkedChest(
                    new BlockPos(tag.getInt("ChestX"), tag.getInt("ChestY"), tag.getInt("ChestZ")),
                    tag.getString("ChestDim")
            );
        }
        if (tag.contains("CarriedCaptureOrb")) {
            carriedCaptureOrb = ItemStack.parseOptional(this.registryAccess(), tag.getCompound("CarriedCaptureOrb"));
        } else {
            carriedCaptureOrb = ItemStack.EMPTY;
        }
        carriedStorageItems.clear();
        if (tag.contains("CarriedStorageItems", Tag.TAG_LIST)) {
            ListTag haulTag = tag.getList("CarriedStorageItems", Tag.TAG_COMPOUND);
            for (int i = 0; i < haulTag.size(); i++) {
                ItemStack st = ItemStack.parseOptional(this.registryAccess(), haulTag.getCompound(i));
                if (!st.isEmpty()) {
                    carriedStorageItems.add(st);
                }
            }
        }
        syncCarriedStorageDisplay();
        if (tag.contains("HasteTier") || tag.contains("AegisTier")) {
            applyMovementAndDefenseTiers(tag.getInt("HasteTier"), tag.getInt("AegisTier"));
        }
        setDrillCharge(tag.getInt("DrillCharge"));
        mysticVitalityHealTicks = Math.max(0, tag.getInt("MysticVitalityTicks"));
        mysticHarvestFlockTicks = Math.max(0, tag.getInt("MysticHarvestTicks"));
        mysticFortuneHasteTicks = Math.max(0, tag.getInt("MysticFortuneTicks"));
        mysticValorWardTicks = Math.max(0, tag.getInt("MysticValorTicks"));
        syncMysticStaffChargeFromInventory();
        updateMysticBuffMaskAndModifiers();
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (getOwnerUuid() != null) tag.putUUID("OwnerUuid", getOwnerUuid());
        if (getTotemUid() != null) tag.putUUID("TotemUid", getTotemUid());
        if (getRecordId() != null) tag.putUUID("RecordId", getRecordId());
        tag.put("EarthlingData", exportEarthlingData());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.hasUUID("OwnerUuid")) setOwnerUuid(tag.getUUID("OwnerUuid"));
        if (tag.hasUUID("TotemUid")) setTotemUid(tag.getUUID("TotemUid"));
        if (tag.hasUUID("RecordId")) setRecordId(tag.getUUID("RecordId"));
        if (tag.contains("EarthlingData")) {
            importEarthlingData(tag.getCompound("EarthlingData"));
        }
    }

    public EarthlingInventory getEarthlingInventory() { return inventory; }
    public TaskSettings getTaskSettings() { return taskSettings; }
    public GolemLiftController getLiftController() { return liftController; }
    public EarthlingRopeTravelController getRopeTravelController() { return ropeTravelController; }
    public EarthlingAnimState getAnimState() { return animState; }
    public EarthlingVoiceController getVoiceController() { return voiceController; }

    /**
     * Calls out to the player owner with a cute greeting when newly spotting them in range.
     */
    private void tickOwnerSpottedGreeting(ServerLevel sl) {
        UUID ownerId = getOwnerUuid();
        if (ownerId == null) return;
        ServerPlayer owner = sl.getServer().getPlayerList().getPlayer(ownerId);
        if (owner == null || owner.level() != sl || owner.isSpectator()) {
            ownerWasNearby = false;
            ownerAwayTicks = Math.min(400, ownerAwayTicks + 20);
            return;
        }
        double distSq = this.distanceToSqr(owner);
        boolean inSight = distSq <= 256.0 && this.hasLineOfSight(owner);
        if (inSight) {
            if (!ownerWasNearby && ownerAwayTicks >= 200) {
                if (trySpeak(EarthlingVoiceController.VoiceCategory.CALL_MASTER)) {
                    this.getLookControl().setLookAt(owner, 30.0F, 30.0F);
                    triggerActionAnim(EarthlingActionAnim.HAPPY, ItemStack.EMPTY);
                }
            }
            ownerWasNearby = true;
            ownerAwayTicks = 0;
        } else {
            if (distSq > 576.0) {
                ownerWasNearby = false;
            }
            ownerAwayTicks = Math.min(400, ownerAwayTicks + 20);
            if (ownerAwayTicks >= 200) {
                ownerWasNearby = false;
            }
        }
    }

    public boolean trySpeak(EarthlingVoiceController.VoiceCategory category) {
        return level() instanceof ServerLevel sl && voiceController.tryPlay(sl, blockPosition(), category);
    }

    public boolean trySpeak(EarthlingVoiceController.VoiceCategory category, EarthlingTaskMode taskMode) {
        return level() instanceof ServerLevel sl && voiceController.tryPlay(sl, blockPosition(), category, taskMode);
    }

    public boolean trySpeak(EarthlingVoiceController.VoiceCategory category, int categoryCooldownTicks) {
        return level() instanceof ServerLevel sl
                && voiceController.tryPlay(sl, blockPosition(), category, null, categoryCooldownTicks);
    }

    public GolemLiftMode getLiftMode() {
        return GolemLiftMode.byIndex(this.entityData.get(LIFT_MODE));
    }

    public void setLiftMode(GolemLiftMode mode) {
        this.entityData.set(LIFT_MODE, (mode == null ? GolemLiftMode.NONE : mode).ordinal());
    }

    public boolean isGrappleActive() {
        return this.entityData.get(GRAPPLE_ACTIVE);
    }

    public Vec3 getGrappleAnchor() {
        return new Vec3(
                this.entityData.get(GRAPPLE_X),
                this.entityData.get(GRAPPLE_Y),
                this.entityData.get(GRAPPLE_Z)
        );
    }

    public void setGrappleVisual(boolean active, Vec3 anchor) {
        this.entityData.set(GRAPPLE_ACTIVE, active);
        if (anchor != null) {
            this.entityData.set(GRAPPLE_X, (float) anchor.x);
            this.entityData.set(GRAPPLE_Y, (float) anchor.y);
            this.entityData.set(GRAPPLE_Z, (float) anchor.z);
        }
    }

    public boolean isFishingBobberActive() {
        return this.entityData.get(FISHING_BOBBER_ACTIVE);
    }

    public Vec3 getFishingBobberPos() {
        return new Vec3(
                this.entityData.get(FISHING_BOBBER_X),
                this.entityData.get(FISHING_BOBBER_Y),
                this.entityData.get(FISHING_BOBBER_Z)
        );
    }

    public void setFishingBobber(boolean active, double x, double y, double z) {
        this.entityData.set(FISHING_BOBBER_ACTIVE, active);
        if (active) {
            this.entityData.set(FISHING_BOBBER_X, (float) x);
            this.entityData.set(FISHING_BOBBER_Y, (float) y);
            this.entityData.set(FISHING_BOBBER_Z, (float) z);
        }
    }

    public void clearFishingBobber() {
        if (this.entityData.get(FISHING_BOBBER_ACTIVE)) {
            this.entityData.set(FISHING_BOBBER_ACTIVE, false);
        }
    }

    public UUID getOwnerUuid() { return this.entityData.get(OWNER_UUID).orElse(null); }
    @Override
    public UUID getOwnerUUID() { return getOwnerUuid(); }
    public void setOwnerUuid(UUID uuid) { this.entityData.set(OWNER_UUID, Optional.ofNullable(uuid)); }

    @Override
    public PlayerTeam getTeam() {
        LivingEntity owner = getOwner();
        if (owner != null) {
            return owner.getTeam();
        }
        return super.getTeam();
    }

    @Override
    public boolean isAlliedTo(Entity other) {
        return EarthlingAllianceHelper.isAlliedEntity(this, other) || super.isAlliedTo(other);
    }

    public UUID getTotemUid() { return this.entityData.get(TOTEM_UID).orElse(null); }
    public void setTotemUid(UUID uuid) { this.entityData.set(TOTEM_UID, Optional.ofNullable(uuid)); }

    public float getMood() { return this.entityData.get(MOOD); }
    public void setMood(float mood) { this.entityData.set(MOOD, EarthlingMood.clamp(mood)); }

    public EarthlingWorkState getWorkState() { return EarthlingWorkState.byIndex(this.entityData.get(WORK_STATE)); }
    public void setWorkState(EarthlingWorkState state) {
        this.entityData.set(WORK_STATE, (state == null ? EarthlingWorkState.IDLE : state).ordinal());
    }

    public EarthlingTaskMode getActiveTaskMode() { return EarthlingTaskMode.byIndex(this.entityData.get(ACTIVE_TASK)); }
    public int getActiveToolSlot() { return this.entityData.get(ACTIVE_TOOL_SLOT); }

    public SimActivity getSimActivity() { return SimActivity.byIndex(this.entityData.get(SIM_ACTIVITY)); }
    public void setSimActivity(SimActivity activity) {
        this.entityData.set(SIM_ACTIVITY, (activity == null ? SimActivity.NONE : activity).ordinal());
    }

    public EarthlingActionAnim getActionAnim() {
        return EarthlingActionAnim.byIndex(this.entityData.get(ACTION_ANIM));
    }

    public int getActionAnimId() {
        return this.entityData.get(ACTION_ANIM_ID);
    }

    public ItemStack getActionAnimItem() {
        return this.entityData.get(ACTION_ANIM_ITEM);
    }

    public void triggerActionAnim(EarthlingActionAnim anim, ItemStack displayItem) {
        if (level().isClientSide || anim == null || anim == EarthlingActionAnim.NONE) {
            return;
        }
        this.entityData.set(ACTION_ANIM, anim.ordinal());
        this.entityData.set(ACTION_ANIM_ID, this.entityData.get(ACTION_ANIM_ID) + 1);
        this.entityData.set(ACTION_ANIM_ITEM, (displayItem == null || displayItem.isEmpty())
                ? ItemStack.EMPTY : displayItem.copyWithCount(1));
        this.actionAnimTicksRemaining = anim.getDurationTicks();
    }

    public void clearActionAnim() {
        this.actionAnimTicksRemaining = 0;
        this.entityData.set(ACTION_ANIM, EarthlingActionAnim.NONE.ordinal());
        this.entityData.set(ACTION_ANIM_ITEM, ItemStack.EMPTY);
    }

    public ItemStack getCarriedCaptureOrb() { return carriedCaptureOrb; }
    public void setCarriedCaptureOrb(ItemStack orb) {
        this.carriedCaptureOrb = orb == null ? ItemStack.EMPTY : orb;
    }

    public List<ItemStack> getCarriedStorageItems() {
        return java.util.Collections.unmodifiableList(carriedStorageItems);
    }

    public int getEffectiveMaxHaulStacks() {
        return activeStationCopperBoost
                ? StationCopperBoostLogic.STORAGE_BOOSTED_HAUL_STACKS
                : StorageController.MAX_HAUL_STACKS;
    }

    public boolean addCarriedStorageStack(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        if (carriedStorageItems.size() >= getEffectiveMaxHaulStacks()) return false;
        carriedStorageItems.add(stack);
        syncCarriedStorageDisplay();
        return true;
    }

    public void setCarriedStorageItems(List<ItemStack> items) {
        carriedStorageItems.clear();
        if (items != null) {
            for (ItemStack s : items) {
                if (s != null && !s.isEmpty()) {
                    carriedStorageItems.add(s);
                }
            }
        }
        syncCarriedStorageDisplay();
    }

    public void releaseCarriedStorageItems(ServerLevel sl) {
        if (carriedStorageItems.isEmpty()) return;
        for (ItemStack s : carriedStorageItems) {
            if (!s.isEmpty()) {
                ItemStack rem = inventory.insertItem(s);
                if (!rem.isEmpty()) {
                    net.minecraft.world.level.block.Block.popResource(sl, this.blockPosition(), rem);
                }
            }
        }
        carriedStorageItems.clear();
        syncCarriedStorageDisplay();
    }

    public ItemStack getCarriedStorageDisplayItem() {
        return this.entityData.get(CARRIED_STORAGE_DISPLAY);
    }

    private void syncCarriedStorageDisplay() {
        if (level().isClientSide) return;
        ItemStack first = carriedStorageItems.isEmpty() ? ItemStack.EMPTY : carriedStorageItems.get(0).copyWithCount(1);
        this.entityData.set(CARRIED_STORAGE_DISPLAY, first);
    }

    public void invalidateChestCaches() {
        cachedSettlementStorageChests = null;
        cachedSettlementStorageChestsTick = -100L;
        cachedExtraCandidateChests = null;
        cachedExtraCandidateChestsTick = -100L;
        inventory.invalidateChestPoolCache();
    }

    public List<BlockPos> getExtraCandidateChests(ServerLevel sl) {
        if (sl == null) return List.of();
        long now = sl.getGameTime();
        String dimId = sl.dimension().location().toString();
        if (cachedExtraCandidateChests != null
                && dimId.equals(cachedExtraCandidateChestsDim)
                && now >= cachedExtraCandidateChestsTick
                && (now - cachedExtraCandidateChestsTick) < 40L) {
            return cachedExtraCandidateChests;
        }
        PlayerSettlement settlement = resolveOwnerSettlement(sl);
        if (settlement == null) return List.of();
        UUID recordId = getRecordId();
        EarthlingRecord rec = recordId != null ? settlement.getEarthling(recordId) : null;
        WorkArea activeArea = resolveCurrentWorkArea(sl);
        MineShaftGateRecord activeGate = resolveCurrentMineGate(sl);

        java.util.Set<BlockPos> ordered = new java.util.LinkedHashSet<>(
                WorkAreaChestResolver.resolveChestsForEarthling(
                        settlement,
                        activeArea,
                        activeGate,
                        rec != null ? rec.getAssignedWorkAreaIds() : List.of(),
                        dimId,
                        (dim, pos) -> isValidLinkedChestAt(sl, dim, pos),
                        wa -> scanChestInWorkAreaCached(sl, wa),
                        g -> scanChestNearMineGateCached(sl, g)
                )
        );
        ordered.addAll(getSettlementStorageChests(sl));
        if (activeArea != null && dimId.equals(activeArea.getDimension())) {
            collectEligibleChestsInMargin(sl, activeArea, ordered);
        }
        if (activeGate != null && dimId.equals(activeGate.getDimension())) {
            BlockPos gp = activeGate.getGatePos();
            ChunkBlockEntityScanner.forEachInBox(
                    sl,
                    gp.getX() - 6, gp.getY() - 3, gp.getZ() - 6,
                    gp.getX() + 6, gp.getY() + 3, gp.getZ() + 6,
                    (pos, be) -> {
                        if (EarthlingInventory.isEligibleStorageContainer(sl, pos, be)) {
                            ordered.add(StoragePlanner.canonicalChestPos(sl, pos));
                        }
                    }
            );
        }
        if (rec != null) {
            for (UUID areaId : rec.getAssignedWorkAreaIds()) {
                WorkArea assigned = settlement.getWorkArea(areaId);
                if (assigned != null && dimId.equals(assigned.getDimension())) {
                    collectEligibleChestsInMargin(sl, assigned, ordered);
                }
            }
        }
        List<BlockPos> immutable = List.copyOf(ordered);
        cachedExtraCandidateChests = immutable;
        cachedExtraCandidateChestsTick = now;
        cachedExtraCandidateChestsDim = dimId;
        return immutable;
    }

    private static void collectEligibleChestsInMargin(ServerLevel sl, WorkArea area, java.util.Set<BlockPos> out) {
        BlockPos min = area.getMinPos().offset(-3, -2, -3);
        BlockPos max = area.getMaxPos().offset(3, 3, 3);
        ChunkBlockEntityScanner.forEachInBox(sl, min, max, (pos, be) -> {
            if (EarthlingInventory.isEligibleStorageContainer(sl, pos, be)) {
                out.add(StoragePlanner.canonicalChestPos(sl, pos));
            }
        });
    }

    public List<BlockPos> getSettlementStorageChests(ServerLevel sl) {
        if (sl == null) return List.of();
        long now = sl.getGameTime();
        String dimId = sl.dimension().location().toString();
        if (cachedSettlementStorageChests != null
                && dimId.equals(cachedSettlementStorageChestsDim)
                && now >= cachedSettlementStorageChestsTick
                && (now - cachedSettlementStorageChestsTick) < 40L) {
            return cachedSettlementStorageChests;
        }
        PlayerSettlement settlement = resolveOwnerSettlement(sl);
        if (settlement == null) return List.of();
        java.util.Set<BlockPos> result = new java.util.LinkedHashSet<>();
        for (WorkArea area : settlement.getWorkAreas()) {
            if (area.getType() != WorkAreaType.STORAGE || !dimId.equals(area.getDimension())) continue;
            for (BlockPos explicit : WorkAreaChestResolver.resolveAreaExplicitChests(settlement, area)) {
                if (isValidLinkedChestAt(sl, dimId, explicit)) {
                    result.add(StoragePlanner.canonicalChestPos(sl, explicit));
                }
            }
            collectEligibleChestsInMargin(sl, area, result);
        }
        List<BlockPos> immutable = List.copyOf(result);
        cachedSettlementStorageChests = immutable;
        cachedSettlementStorageChestsTick = now;
        cachedSettlementStorageChestsDim = dimId;
        return immutable;
    }

    private boolean hasAnyAvailableStorageChest(ServerLevel sl) {
        BlockPos chestPos = getLinkedChestPos();
        ServerLevel chestLevel = chestPos != null ? resolveLinkedChestLevel(sl.getServer()) : sl;
        if (chestLevel == null) chestLevel = sl;
        if (taskSettings.getMode() == EarthlingTaskMode.MANAGE_STORAGE) {
            WorkArea activeArea = resolveCurrentWorkArea(sl);
            if (activeArea != null && activeArea.getType() == WorkAreaType.STORAGE) {
                java.util.Set<BlockPos> areaChests = new java.util.LinkedHashSet<>();
                collectEligibleChestsInMargin(sl, activeArea, areaChests);
                for (BlockPos p : areaChests) {
                    if (EarthlingInventory.canChestAccept(sl, p, List.of())) {
                        return true;
                    }
                }
            }
        }
        return EarthlingInventory.findAvailableDropChest(
                chestLevel, chestPos, resolveCurrentWorkArea(sl), getExtraCandidateChests(chestLevel), List.of()) != null;
    }

    public boolean ensureStorageReadyForHarvest(TaskSettings settings) {
        if (!(level() instanceof ServerLevel sl)) return false;
        BlockPos chestPos = getLinkedChestPos();
        if (chestPos == null) {
            BlockPos available = EarthlingInventory.findAvailableDropChest(
                    sl, null, resolveCurrentWorkArea(sl), getExtraCandidateChests(sl), List.of());
            if (available != null) {
                if (getWorkState() == EarthlingWorkState.PAUSED_CHEST_FULL) {
                    setWorkState(taskSettings.isTaskRunning() ? EarthlingWorkState.WORKING : EarthlingWorkState.IDLE);
                }
                return true;
            }
            List<BlockPos> settlementChests = getSettlementStorageChests(sl);
            if (!settlementChests.isEmpty() || !getExtraCandidateChests(sl).isEmpty()) {
                setWorkState(EarthlingWorkState.PAUSED_CHEST_FULL);
                notifyOwnerThrottled("msg.hearthling.alert.chest_full", EarthlingWorkState.PAUSED_CHEST_FULL);
                return false;
            }
            if (settings != null && settings.isDropIfNoChest()) {
                return true;
            }
            setWorkState(EarthlingWorkState.PAUSED_NO_CHEST);
            notifyOwnerThrottled("msg.hearthling.alert.no_chest", EarthlingWorkState.PAUSED_NO_CHEST);
            return false;
        }
        ServerLevel chestLevel = resolveLinkedChestLevel(sl.getServer());
        if (chestLevel == null || !chestLevel.isLoaded(chestPos) || chestLevel.getBlockEntity(chestPos) == null) {
            BlockPos fallback = EarthlingInventory.findAvailableDropChest(
                    sl, null, resolveCurrentWorkArea(sl), getExtraCandidateChests(sl), List.of());
            if (fallback != null) {
                if (getWorkState() == EarthlingWorkState.PAUSED_CHEST_FULL) {
                    setWorkState(taskSettings.isTaskRunning() ? EarthlingWorkState.WORKING : EarthlingWorkState.IDLE);
                }
                return true;
            }
            setWorkState(EarthlingWorkState.PAUSED_NO_CHEST);
            notifyOwnerThrottled("msg.hearthling.alert.chest_unavailable", EarthlingWorkState.PAUSED_NO_CHEST);
            return false;
        }
        if (EarthlingInventory.findAvailableDropChest(
                chestLevel, chestPos, resolveCurrentWorkArea(sl), getExtraCandidateChests(chestLevel), List.of()) == null) {
            setWorkState(EarthlingWorkState.PAUSED_CHEST_FULL);
            notifyOwnerThrottled("msg.hearthling.alert.chest_full", EarthlingWorkState.PAUSED_CHEST_FULL);
            trySpeak(EarthlingVoiceController.VoiceCategory.BAG_GLOWING);
            return false;
        }
        if (getWorkState() == EarthlingWorkState.PAUSED_CHEST_FULL) {
            setWorkState(taskSettings.isTaskRunning() ? EarthlingWorkState.WORKING : EarthlingWorkState.IDLE);
        }
        return true;
    }

    public boolean routeDropsToChestOrGround(ServerLevel level, BlockPos fallbackPos, List<ItemStack> drops) {
        if (drops == null || drops.isEmpty()) return true;
        ServerLevel chestLevel = resolveLinkedChestLevel(level.getServer());
        BlockPos chestPos = getLinkedChestPos();
        if (chestLevel == null || chestPos == null) {
            List<BlockPos> settlementChests = getSettlementStorageChests(level);
            if (!settlementChests.isEmpty()) {
                chestLevel = level;
                chestPos = settlementChests.get(0);
            }
        }
        if (chestLevel != null && chestPos != null) {
            boolean allFit = EarthlingInventory.insertDropsWithOverflow(
                    chestLevel, chestPos, resolveCurrentWorkArea(level), getExtraCandidateChests(chestLevel), drops);
            if (!allFit) {
                setWorkState(EarthlingWorkState.PAUSED_CHEST_FULL);
                notifyOwnerThrottled("msg.hearthling.alert.chest_full", EarthlingWorkState.PAUSED_CHEST_FULL);
                trySpeak(EarthlingVoiceController.VoiceCategory.BAG_GLOWING);
            } else {
                trySpeak(
                        EarthlingVoiceController.VoiceCategory.BAG_GLOWING,
                        EarthlingVoiceController.ROUTINE_CHEST_ROUTE_COOLDOWN_TICKS
                );
            }
            return allFit;
        }
        if (taskSettings.isDropIfNoChest()) {
            BlockPos dropAt = fallbackPos != null ? fallbackPos : this.blockPosition();
            for (ItemStack drop : drops) {
                if (!drop.isEmpty()) {
                    Block.popResource(level, dropAt, drop);
                }
            }
            return true;
        }
        return false;
    }

    public void markMineGateCompleted(UUID gateId) {
        if (gateId != null) {
            completedMineGateIds.add(gateId);
        }
    }

    public boolean isMinerActive() {
        return this.entityData.get(IS_MINER_ACTIVE);
    }

    public void setMinerActive(boolean active) {
        if (this.entityData.get(IS_MINER_ACTIVE) != active) {
            this.entityData.set(IS_MINER_ACTIVE, active);
        }
    }

    public WorkAreaType getActiveWorkRole() {
        int ord = this.entityData.get(ACTIVE_WORK_ROLE);
        if (ord < 0) return null;
        WorkAreaType[] vals = WorkAreaType.values();
        return ord < vals.length ? vals[ord] : null;
    }

    public void setActiveWorkRole(WorkAreaType role) {
        int next = role != null ? role.ordinal() : -1;
        if (this.entityData.get(ACTIVE_WORK_ROLE) != next) {
            this.entityData.set(ACTIVE_WORK_ROLE, next);
        }
    }

    public void onMineGateChanged(UUID gateId) {
        invalidateChestCaches();
        if (gateId == null) {
            completedMineGateIds.clear();
            scannedGateChestCache.clear();
        } else {
            completedMineGateIds.remove(gateId);
            scannedGateChestCache.remove(gateId);
        }
        if (gateId == null || gateId.equals(cachedActiveMineGateId)) {
            if (getWorkState() == EarthlingWorkState.COMPLETED
                    || getWorkState() == EarthlingWorkState.PAUSED_PROTECTED_ZONE) {
                setWorkState(EarthlingWorkState.IDLE);
            }
            if (workGoal != null) workGoal.invalidatePlan();
            if (simGoal != null) simGoal.invalidateState();
        }
        if (level() instanceof ServerLevel sl) {
            tickSettlementAuraAndMultiWork(sl);
        }
    }

    public void onMineGateRemoved(UUID gateId) {
        invalidateChestCaches();
        if (gateId != null) {
            completedMineGateIds.remove(gateId);
            scannedGateChestCache.remove(gateId);
        }
        if (gateId != null && gateId.equals(cachedActiveMineGateId)) {
            cachedActiveMineGateId = null;
            setMinerActive(false);
            if (workGoal != null) workGoal.invalidatePlan();
        }
        if (level() instanceof ServerLevel sl) {
            tickSettlementAuraAndMultiWork(sl);
        }
    }

    public void onWorkAreaChanged(UUID areaId) {
        invalidateChestCaches();
        if (areaId == null) {
            completedMineGateIds.clear();
            pendingWorkCache.clear();
            scannedAreaChestCache.clear();
            scannedGateChestCache.clear();
        } else {
            pendingWorkCache.remove(areaId);
            scannedAreaChestCache.remove(areaId);
        }
        if (areaId == null || areaId.equals(cachedActiveWorkAreaId)) {
            if (getWorkState() == EarthlingWorkState.COMPLETED) {
                setWorkState(EarthlingWorkState.IDLE);
            }
            if (workGoal != null) workGoal.invalidatePlan();
            if (simGoal != null) simGoal.invalidateState();
        }
        if (level() instanceof ServerLevel sl) {
            tickSettlementAuraAndMultiWork(sl);
        }
    }

    private static boolean hasUnsatisfiedMiningPlanSteps(ServerLevel sl, List<PlanStep> steps) {
        for (PlanStep step : steps) {
            if (!sl.isLoaded(step.pos())) continue;
            BlockState st = sl.getBlockState(step.pos());
            if (step.action() == PlanStep.ActionType.BREAK) {
                if (!st.isAir() && st.getFluidState().isEmpty() && st.getDestroySpeed(sl, step.pos()) >= 0) {
                    return true;
                }
            } else if (step.action() == PlanStep.ActionType.PLACE_SOLID) {
                if (st.isAir() || !st.getFluidState().isEmpty() || st.canBeReplaced()) {
                    return true;
                }
            }
        }
        return false;
    }

    public BlockPos getWorkOrigin() { return this.entityData.get(WORK_ORIGIN); }
    public void setWorkOrigin(BlockPos pos) {
        BlockPos next = pos == null ? this.blockPosition() : pos.immutable();
        if (next.equals(getWorkOrigin())) {
            return;
        }
        this.entityData.set(WORK_ORIGIN, next);
        if (workGoal != null) workGoal.invalidatePlan();
        if (simGoal != null) simGoal.invalidateState();
    }

    public Direction getWorkDirection() { return this.entityData.get(WORK_DIRECTION); }
    public void setWorkDirection(Direction dir) {
        Direction horizontal = (dir != null && dir.getAxis().isHorizontal()) ? dir : Direction.NORTH;
        if (horizontal == getWorkDirection()) {
            return;
        }
        this.entityData.set(WORK_DIRECTION, horizontal);
        if (workGoal != null) workGoal.invalidatePlan();
        if (simGoal != null) simGoal.invalidateState();
    }

    public BlockPos getLinkedChestPos() {
        return probingAreaChest ? probeLinkedChestPos : this.entityData.get(LINKED_CHEST_POS).orElse(null);
    }
    public String getLinkedChestDim() {
        return probingAreaChest ? probeLinkedChestDim : this.entityData.get(LINKED_CHEST_DIM);
    }

    public void setLinkedChest(BlockPos pos, String dim) {
        this.entityData.set(LINKED_CHEST_POS, Optional.ofNullable(pos == null ? null : pos.immutable()));
        this.entityData.set(LINKED_CHEST_DIM, dim == null ? "" : dim);
        invalidateChestCaches();
        if (getWorkState() == EarthlingWorkState.PAUSED_NO_CHEST || getWorkState() == EarthlingWorkState.PAUSED_CHEST_FULL) {
            setWorkState(taskSettings.isTaskRunning() ? EarthlingWorkState.WORKING : EarthlingWorkState.IDLE);
        }
    }

    /**
     * Gentle follow goal active when IDLE_FOLLOW or when no task is currently running.
     */
    private static final class FollowOwnerGoal extends Goal {
        private final EarthlingEntity earthling;
        private int recalcTicks = 0;

        FollowOwnerGoal(EarthlingEntity earthling) {
            this.earthling = earthling;
            this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            if (!(earthling.level() instanceof ServerLevel sl) || earthling.getOwnerUuid() == null) return false;
            GuardDutyMode guardMode = earthling.resolveGuardDutyMode(sl);
            if (guardMode == GuardDutyMode.GUARD_AREAS || guardMode == GuardDutyMode.ESCORT_EARTHLING) {
                return false;
            }
            TaskSettings s = earthling.getTaskSettings();
            if (s.isTaskRunning() && s.getMode() != EarthlingTaskMode.IDLE_FOLLOW) return false;
            Player owner = sl.getServer().getPlayerList().getPlayer(earthling.getOwnerUuid());
            return owner != null && owner.level() == earthling.level() && earthling.distanceToSqr(owner) > 20.0;
        }

        @Override
        public boolean canContinueToUse() {
            if (!(earthling.level() instanceof ServerLevel sl) || earthling.getOwnerUuid() == null) return false;
            GuardDutyMode guardMode = earthling.resolveGuardDutyMode(sl);
            if (guardMode == GuardDutyMode.GUARD_AREAS || guardMode == GuardDutyMode.ESCORT_EARTHLING) {
                return false;
            }
            TaskSettings s = earthling.getTaskSettings();
            if (s.isTaskRunning() && s.getMode() != EarthlingTaskMode.IDLE_FOLLOW) return false;
            Player owner = sl.getServer().getPlayerList().getPlayer(earthling.getOwnerUuid());
            return owner != null && owner.level() == earthling.level() && earthling.distanceToSqr(owner) > 6.25;
        }

        @Override
        public void start() {
            if (!(earthling.level() instanceof ServerLevel sl) || earthling.getOwnerUuid() == null) return;
            Player owner = sl.getServer().getPlayerList().getPlayer(earthling.getOwnerUuid());
            if (owner != null && earthling.distanceToSqr(owner) > 64.0) {
                earthling.trySpeak(EarthlingVoiceController.VoiceCategory.FOLLOW);
            }
        }

        @Override
        public void tick() {
            if (!(earthling.level() instanceof ServerLevel sl) || earthling.getOwnerUuid() == null) return;
            Player owner = sl.getServer().getPlayerList().getPlayer(earthling.getOwnerUuid());
            if (owner == null) return;
            earthling.getLookControl().setLookAt(owner, 10.0F, earthling.getMaxHeadXRot());
            double distSq = earthling.distanceToSqr(owner);
            if (distSq > 576.0) {
                BlockPos target = owner.blockPosition().relative(owner.getDirection().getOpposite(), 2);
                if (sl.getBlockState(target).isAir() && sl.getBlockState(target.above()).isAir()) {
                    earthling.getLiftController().releaseAndCleanup(sl);
                    earthling.teleportTo(target.getX() + 0.5, target.getY(), target.getZ() + 0.5);
                    earthling.trySpeak(EarthlingVoiceController.VoiceCategory.FOLLOW);
                }
            } else if (!earthling.getLiftController().isControllingMovement() && --recalcTicks <= 0) {
                recalcTicks = 10;
                boolean ok = earthling.getNavigation().moveTo(owner, 1.05D);
                net.minecraft.world.level.pathfinder.Path navPath = earthling.getNavigation().getPath();
                double dy = owner.getY() - earthling.getY();
                boolean blocked = !ok
                        || earthling.getNavigation().isStuck()
                        || (navPath != null && !navPath.canReach() && earthling.getNavigation().isDone());
                if ((blocked || dy >= 1.4) && distSq > 9.0) {
                    if (!earthling.getLiftController().tryLiftToward(sl, owner.position(), false)) {
                        earthling.getLiftController().tryVaultFenceToward(sl, owner.position());
                    }
                }
            }
        }
    }
}

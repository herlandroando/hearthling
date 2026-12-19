package com.greenmine.hearthling.entity.boss;

import com.greenmine.hearthling.HearthlingMod;
import com.greenmine.hearthling.entity.EarthlingEntity;
import com.greenmine.hearthling.entity.EarthlingMood;
import com.greenmine.hearthling.entity.boss.VoidWeaverPhaseLogic.ActionState;
import com.greenmine.hearthling.entity.boss.VoidWeaverPhaseLogic.Phase;
import com.greenmine.hearthling.entity.enemy.AmethystBoltEntity;
import com.greenmine.hearthling.entity.enemy.ExplodedAmethystShardEntity;
import com.greenmine.hearthling.entity.enemy.HollowHuskEntity;
import com.greenmine.hearthling.entity.enemy.UmbralChronicleHooks;
import com.greenmine.hearthling.entity.enemy.UmbralMobBalanceHelper;
import com.greenmine.hearthling.entity.enemy.UmbralWispEntity;
import com.greenmine.hearthling.network.S2CVoidWeaverDramaPacket;
import com.greenmine.hearthling.network.S2CVoidWeaverHudPacket;
import com.greenmine.hearthling.registry.ModEntities;
import com.greenmine.hearthling.registry.ModItems;
import com.greenmine.hearthling.settlement.BrightAuraService;
import com.greenmine.hearthling.settlement.PlayerSettlement;
import com.greenmine.hearthling.settlement.SettlementSavedData;
import com.greenmine.hearthling.settlement.VoidPalaceSavedData;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Final Boss of the Hollow Eclipse arc inside the Void Weaver's Palace:
 * - Passive Dark Sight: shrouds nearby challengers in Darkness (softened inside Bright Aura)
 * - Area Weave Bind: snares Players & Guard Earthlings; requires Sword swings to sever (progress scales with damage)
 *   or reels targets in for massive knockback & damage on timeout
 * - 15% HP Crack Portal Hide: vanishes and opens 2-3 destructible Crack Portals spawning Tier 4-5 Hollow Husks
 *   until every open portal is shattered
 * - Silk Lance Volley, Void Step Blink, Phase 3 Crystal Nova, and Mood Siphon Pulse
 */
public final class VoidWeaverEntity extends Monster {
    private static final EntityDataAccessor<Integer> DATA_PHASE =
            SynchedEntityData.defineId(VoidWeaverEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_ACTION_STATE =
            SynchedEntityData.defineId(VoidWeaverEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_ACTION_TICKS =
            SynchedEntityData.defineId(VoidWeaverEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_HIDDEN_IN_CRACKS =
            SynchedEntityData.defineId(VoidWeaverEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> DATA_OPEN_CRACK_COUNT =
            SynchedEntityData.defineId(VoidWeaverEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<String> DATA_BOUND_IDS =
            SynchedEntityData.defineId(VoidWeaverEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> DATA_AWAKEN_TICKS =
            SynchedEntityData.defineId(VoidWeaverEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_TRANSITION_TICKS =
            SynchedEntityData.defineId(VoidWeaverEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_DEATH_TICKS =
            SynchedEntityData.defineId(VoidWeaverEntity.class, EntityDataSerializers.INT);

    private static final TagKey<Item> VOID_WEAVE_BREAKERS =
            TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "void_weave_breakers"));

    private static final class BindRecord {
        int progressRemaining = VoidWeaverPhaseLogic.WEAVE_BIND_PROGRESS_MAX;
        int ticksRemaining = VoidWeaverPhaseLogic.WEAVE_BIND_DURATION_TICKS;
        int bindPhase = 0; // 0 = BOUND, 1 = REELING, 2 = SLAM_WINDUP
        int phaseTicks = 0;
        long lastSwingGameTime = -100L;
    }

    private final ServerBossEvent bossEvent = new ServerBossEvent(
            this.getDisplayName(),
            BossEvent.BossBarColor.PURPLE,
            BossEvent.BossBarOverlay.NOTCHED_10
    );

    private BlockPos anchorPos;
    private boolean activated = false;
    private boolean wave65Done = false;
    private boolean wave30Done = false;

    private int completedCrackMask = 0;
    private boolean hiddenInCracks = false;
    private boolean pendingCrystalNovaOnReturn = false;
    private final List<UUID> activePortalUuids = new ArrayList<>();

    private int siphonCooldown = 40;
    private int weaveBindCooldown = 120;
    private int silkLanceCooldown = 65;
    private int voidStepCooldown = 140;
    private int darkSightCooldown = 10;

    private float recentBurstDamage = 0.0F;
    private int burstResetTicks = 0;

    private Vec3 weaveTelegraphCenter = null;
    private int weaveTelegraphTicks = 0;
    private int silkLanceWindupTicks = 0;
    private int crystalNovaWindupTicks = 0;
    private int awakenTicksRemaining = 0;
    private int transitionTicksRemaining = 0;
    private int deathSequenceTicks = 0;
    private boolean deathFinaleTriggered = false;
    private Phase announcedPhase = Phase.WAITING;
    private int heartbeatCooldown = 36;
    private boolean configScaled = false;

    private final Map<UUID, BindRecord> boundTargets = new HashMap<>();

    public VoidWeaverEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.moveControl = new FlyingMoveControl(this, 14, true);
        this.xpReward = 180;
        this.bossEvent.setVisible(false);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, VoidWeaverPhaseLogic.VOID_WEAVER_MAX_HEALTH)
                .add(Attributes.ARMOR, VoidWeaverPhaseLogic.VOID_WEAVER_ARMOR)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.90D)
                .add(Attributes.ATTACK_DAMAGE, VoidWeaverPhaseLogic.VOID_WEAVER_MELEE_DAMAGE)
                .add(Attributes.FLYING_SPEED, 0.36D)
                .add(Attributes.MOVEMENT_SPEED, 0.25D)
                .add(Attributes.FOLLOW_RANGE, 40.0D);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_PHASE, Phase.WAITING.ordinal());
        builder.define(DATA_ACTION_STATE, ActionState.IDLE.ordinal());
        builder.define(DATA_ACTION_TICKS, 0);
        builder.define(DATA_HIDDEN_IN_CRACKS, false);
        builder.define(DATA_OPEN_CRACK_COUNT, 0);
        builder.define(DATA_BOUND_IDS, "");
        builder.define(DATA_AWAKEN_TICKS, 0);
        builder.define(DATA_TRANSITION_TICKS, 0);
        builder.define(DATA_DEATH_TICKS, 0);
    }

    public int getAwakenTicks() {
        return this.entityData.get(DATA_AWAKEN_TICKS);
    }

    public int getTransitionTicks() {
        return this.entityData.get(DATA_TRANSITION_TICKS);
    }

    public int getDeathSequenceTicks() {
        return this.entityData.get(DATA_DEATH_TICKS);
    }

    public boolean isInDramaticSequence() {
        return this.awakenTicksRemaining > 0
                || this.transitionTicksRemaining > 0
                || this.deathSequenceTicks > 0
                || this.isDeadOrDying();
    }

    public Phase getCurrentPhase() {
        int idx = this.entityData.get(DATA_PHASE);
        Phase[] vals = Phase.values();
        return (idx >= 0 && idx < vals.length) ? vals[idx] : Phase.WAITING;
    }

    public ActionState getActionState() {
        int idx = this.entityData.get(DATA_ACTION_STATE);
        ActionState[] vals = ActionState.values();
        return (idx >= 0 && idx < vals.length) ? vals[idx] : ActionState.IDLE;
    }

    public int getActionTicks() {
        return this.entityData.get(DATA_ACTION_TICKS);
    }

    public boolean isHiddenInCracks() {
        return this.entityData.get(DATA_HIDDEN_IN_CRACKS);
    }

    public int getOpenCrackCount() {
        return this.entityData.get(DATA_OPEN_CRACK_COUNT);
    }

    public List<Integer> getSyncedBoundEntityIds() {
        String raw = this.entityData.get(DATA_BOUND_IDS);
        if (raw == null || raw.isEmpty()) {
            return List.of();
        }
        String[] parts = raw.split(",");
        List<Integer> ids = new ArrayList<>(parts.length);
        for (String p : parts) {
            try {
                ids.add(Integer.parseInt(p));
            } catch (NumberFormatException ignored) {
            }
        }
        return ids;
    }

    public void setAnchorPos(BlockPos anchorPos) {
        this.anchorPos = anchorPos != null ? anchorPos.immutable() : null;
    }

    private void setActionState(ActionState state, int ticks) {
        this.entityData.set(DATA_ACTION_STATE, state.ordinal());
        this.entityData.set(DATA_ACTION_TICKS, Math.max(0, ticks));
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        FlyingPathNavigation nav = new FlyingPathNavigation(this, level);
        nav.setCanOpenDoors(false);
        nav.setCanFloat(true);
        nav.setCanPassDoors(true);
        return nav;
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.05D, false) {
            @Override
            public boolean canUse() {
                return VoidWeaverEntity.this.activated && !VoidWeaverEntity.this.hiddenInCracks
                        && !VoidWeaverEntity.this.isInDramaticSequence() && super.canUse();
            }

            @Override
            public boolean canContinueToUse() {
                return VoidWeaverEntity.this.activated && !VoidWeaverEntity.this.hiddenInCracks
                        && !VoidWeaverEntity.this.isInDramaticSequence() && super.canContinueToUse();
            }
        });
        this.goalSelector.addGoal(2, new LookAtPlayerGoal(this, Player.class, 18.0F));

        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true) {
            @Override
            public boolean canUse() {
                return VoidWeaverEntity.this.activated && !VoidWeaverEntity.this.hiddenInCracks
                        && !VoidWeaverEntity.this.isInDramaticSequence() && super.canUse();
            }
        });
        this.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, EarthlingEntity.class, true) {
            @Override
            public boolean canUse() {
                return VoidWeaverEntity.this.activated && !VoidWeaverEntity.this.hiddenInCracks
                        && !VoidWeaverEntity.this.isInDramaticSequence() && super.canUse();
            }
        });
    }

    @Override
    public boolean isPickable() {
        return !isHiddenInCracks() && super.isPickable();
    }

    @Override
    public boolean isPushable() {
        return !isHiddenInCracks() && super.isPushable();
    }

    @Override
    public boolean causeFallDamage(float fallDistance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    protected void checkFallDamage(double y, boolean onGround, BlockState state, BlockPos pos) {
        // Floating boss ignores fall damage
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if ((this.hiddenInCracks || this.awakenTicksRemaining > 0 || this.transitionTicksRemaining > 0 || this.isDeadOrDying())
                && !source.isCreativePlayer()) {
            return false;
        }
        boolean hit = super.hurt(source, amount);
        if (hit && this.level() instanceof ServerLevel sl) {
            if (!this.activated) {
                activateEncounter(sl);
                return true;
            }
            if (this.isAlive() && this.getHealth() > 0.0F && !this.hiddenInCracks) {
                float hpRatio = this.getHealth() / Math.max(1.0F, this.getMaxHealth());
                int triggeredStage = VoidWeaverPhaseLogic.findTriggeredCrackStage(hpRatio, this.completedCrackMask);
                if (triggeredStage >= 0) {
                    enterCrackHidePhase(sl, triggeredStage);
                    return true;
                }
                this.recentBurstDamage += amount;
                this.burstResetTicks = 40;
                if (this.recentBurstDamage >= 35.0F && this.voidStepCooldown <= 0) {
                    this.recentBurstDamage = 0.0F;
                    performVoidStepBlink(sl);
                }
            }
        }
        return hit;
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (!(this.level() instanceof ServerLevel sl)) return;

        if (!this.configScaled) {
            this.configScaled = true;
            UmbralMobBalanceHelper.applyConfigAttributeMultipliers(this, true);
        }

        if (!this.activated) {
            if (this.tickCount % 10 == 0) {
                AABB wakeBox = this.getBoundingBox().inflate(14.0D, 6.0D, 14.0D);
                boolean intruderPresent = !sl.getEntitiesOfClass(Player.class, wakeBox, p -> p.isAlive() && !p.isSpectator()).isEmpty()
                        || !sl.getEntitiesOfClass(EarthlingEntity.class, wakeBox, LivingEntity::isAlive).isEmpty();
                if (intruderPresent) {
                    activateEncounter(sl);
                }
            }
            if (this.anchorPos != null && this.distanceToSqr(this.anchorPos.getX() + 0.5, this.anchorPos.getY() + 1.0, this.anchorPos.getZ() + 0.5) > 4.0D) {
                this.getNavigation().moveTo(this.anchorPos.getX() + 0.5, this.anchorPos.getY() + 1.0, this.anchorPos.getZ() + 0.5, 0.8D);
            }
            return;
        }

        if (this.awakenTicksRemaining > 0) {
            tickAwakeningSequence(sl);
            return;
        }

        float hpRatio = this.getHealth() / Math.max(1.0F, this.getMaxHealth());
        Phase phase = VoidWeaverPhaseLogic.resolvePhase(true, hpRatio);
        this.entityData.set(DATA_PHASE, phase.ordinal());
        this.bossEvent.setProgress(hpRatio);

        if (this.burstResetTicks > 0 && --this.burstResetTicks == 0) {
            this.recentBurstDamage = 0.0F;
        }

        // Passive Dark Sight & client HUD sync
        if (--darkSightCooldown <= 0) {
            darkSightCooldown = 15;
            tickDarkSightAndHud(sl);
        }

        // Active bound-target tracking runs even while hidden so existing binds resolve cleanly
        tickBoundTargets(sl);

        if (this.hiddenInCracks) {
            tickCrackHideState(sl);
            return;
        }

        if (this.transitionTicksRemaining > 0) {
            tickPhaseTransition(sl, phase);
            return;
        }

        if (VoidWeaverPhaseLogic.isPhaseEscalation(this.announcedPhase, phase)) {
            beginPhaseTransition(sl, phase);
            return;
        }

        // Phase 3 ambient dread heartbeat & embers
        if (phase == Phase.PHASE_3_ECLIPSE_ABYSS && --heartbeatCooldown <= 0) {
            heartbeatCooldown = 34;
            sl.playSound(null, this.blockPosition(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.HOSTILE, 0.9f, 0.85f);
            sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, this.getX(), this.getY() + 1.6, this.getZ(), 10, 1.4, 1.1, 1.4, 0.02);
        }

        // Arena tether: prevent wandering off the floating Palace
        if (this.anchorPos != null && this.tickCount % 20 == 0) {
            double dx = this.getX() - (this.anchorPos.getX() + 0.5);
            double dz = this.getZ() - (this.anchorPos.getZ() + 0.5);
            if (dx * dx + dz * dz > 16.0D * 16.0D || Math.abs(this.getY() - (this.anchorPos.getY() + 2.0)) > 8.0D) {
                this.getNavigation().moveTo(this.anchorPos.getX() + 0.5, this.anchorPos.getY() + 2.0, this.anchorPos.getZ() + 0.5, 1.15D);
            }
        }

        // Handle active wind-up telegraphs
        if (tickActiveWindups(sl, phase)) {
            return;
        }

        // Check minion waves at 65% and 30% HP (safety fallback if not already spawned on phase transition)
        int wave = VoidWeaverPhaseLogic.selectWaveToTrigger(phase, wave65Done, wave30Done);
        if (wave == 1) {
            wave65Done = true;
            spawnMinionWave(sl, 2, 1);
        } else if (wave == 2) {
            wave30Done = true;
            spawnMinionWave(sl, 2, 2);
        }

        // Mood Siphon Pulse every 40 ticks
        if (--siphonCooldown <= 0) {
            siphonCooldown = 40;
            executeMoodSiphonPulse(sl, phase);
        }

        float cdMult = VoidWeaverPhaseLogic.computeSkillCooldownMultiplier(phase);

        // Periodic Area Weave Bind
        if (--weaveBindCooldown <= 0) {
            weaveBindCooldown = Math.round(210 * cdMult);
            startWeaveBindTelegraph(sl);
        }

        // Silk Lance Volley
        if (--silkLanceCooldown <= 0 && this.getTarget() != null && this.getTarget().isAlive()) {
            silkLanceCooldown = Math.round(95 * cdMult);
            this.silkLanceWindupTicks = 18;
            setActionState(ActionState.SILK_LANCE, 18);
            sl.playSound(null, this.blockPosition(), SoundEvents.EVOKER_PREPARE_ATTACK, SoundSource.HOSTILE, 0.9f, 1.25f);
        }

        // Periodic Void Step Blink
        if (--voidStepCooldown <= 0) {
            voidStepCooldown = Math.round(200 * cdMult);
            performVoidStepBlink(sl);
        }
    }

    private boolean tickActiveWindups(ServerLevel sl, Phase phase) {
        if (this.crystalNovaWindupTicks > 0) {
            this.crystalNovaWindupTicks--;
            setActionState(ActionState.CRYSTAL_NOVA, this.crystalNovaWindupTicks);
            float p = VoidWeaverPhaseLogic.computeSequenceProgress(this.crystalNovaWindupTicks, 22);
            double telegraphR = 6.5D * (1.0D - p * 0.45D);
            emitFloorParticleRing(sl, this.position(), telegraphR, 20, ParticleTypes.WITCH, 0.06);
            sl.sendParticles(ParticleTypes.PORTAL, this.getX(), this.getY() + 1.4, this.getZ(), 10, 1.2, 0.7, 1.2, 0.14);
            if (this.crystalNovaWindupTicks == 0) {
                executeCrystalNova(sl);
                setActionState(ActionState.IDLE, 0);
            }
            return true;
        }

        if (this.weaveTelegraphTicks > 0 && this.weaveTelegraphCenter != null) {
            this.weaveTelegraphTicks--;
            setActionState(ActionState.WEAVE_CAST, this.weaveTelegraphTicks);
            emitWeaveTelegraphRing(sl, this.weaveTelegraphCenter);
            if (this.weaveTelegraphTicks == 0) {
                executeAreaWeaveBind(sl, this.weaveTelegraphCenter);
                this.weaveTelegraphCenter = null;
                setActionState(ActionState.IDLE, 0);
            }
        }

        if (this.silkLanceWindupTicks > 0) {
            this.silkLanceWindupTicks--;
            setActionState(ActionState.SILK_LANCE, this.silkLanceWindupTicks);
            sl.sendParticles(ParticleTypes.END_ROD, this.getX(), this.getY() + 2.0, this.getZ(), 4, 0.7, 0.5, 0.7, 0.02);
            if (this.silkLanceWindupTicks == 0) {
                fireSilkLanceVolley(sl, phase);
                setActionState(ActionState.IDLE, 0);
            }
        }

        if (this.getActionState() == ActionState.VOID_STEP) {
            int rem = Math.max(0, getActionTicks() - 1);
            setActionState(rem == 0 ? ActionState.IDLE : ActionState.VOID_STEP, rem);
        }
        return false;
    }

    private void activateEncounter(ServerLevel sl) {
        this.activated = true;
        this.announcedPhase = Phase.PHASE_1_THREADS_OF_DUSK;
        this.awakenTicksRemaining = VoidWeaverPhaseLogic.AWAKENING_DURATION_TICKS;
        this.entityData.set(DATA_AWAKEN_TICKS, this.awakenTicksRemaining);
        this.entityData.set(DATA_PHASE, Phase.PHASE_1_THREADS_OF_DUSK.ordinal());
        setActionState(ActionState.AWAKENING, this.awakenTicksRemaining);

        this.bossEvent.setVisible(true);
        this.bossEvent.setProgress(0.01F);
        updateBossBarName();
        this.getNavigation().stop();
        this.setDeltaMovement(Vec3.ZERO);

        sl.playSound(null, this.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 1.35f, 0.62f);
        sl.playSound(null, this.blockPosition(), SoundEvents.WARDEN_EMERGE, SoundSource.HOSTILE, 1.35f, 0.75f);
        spawnVisualLightning(sl, this.getX(), this.getY(), this.getZ());
        broadcastDramaPulse(sl, 0.85F, 26, 0x3D6A1BB8, 12);

        for (ServerPlayer sp : sl.getEntitiesOfClass(ServerPlayer.class, this.getBoundingBox().inflate(36.0D))) {
            sp.displayClientMessage(Component.translatable("msg.hearthling.void_weaver_awaken")
                    .withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD), true);
        }
    }

    private void tickAwakeningSequence(ServerLevel sl) {
        this.awakenTicksRemaining = Math.max(0, this.awakenTicksRemaining - 1);
        this.entityData.set(DATA_AWAKEN_TICKS, this.awakenTicksRemaining);
        setActionState(ActionState.AWAKENING, this.awakenTicksRemaining);

        float progress = VoidWeaverPhaseLogic.computeAwakeningProgress(this.awakenTicksRemaining);
        this.bossEvent.setProgress(Math.max(0.01F, progress * (this.getHealth() / Math.max(1.0F, this.getMaxHealth()))));

        BlockPos center = this.anchorPos != null ? this.anchorPos : this.blockPosition();
        double targetY = center.getY() + 0.9D + progress * 2.1D;
        this.setPos(center.getX() + 0.5, targetY, center.getZ() + 0.5);
        this.setDeltaMovement(Vec3.ZERO);

        double swirlR = 5.5D * (1.0D - progress * 0.65D);
        double ang = (this.tickCount * 0.35D);
        for (int i = 0; i < 4; i++) {
            double a = ang + (Math.PI * 0.5D * i);
            sl.sendParticles(i % 2 == 0 ? ParticleTypes.REVERSE_PORTAL : ParticleTypes.WITCH,
                    this.getX() + Math.cos(a) * swirlR,
                    this.getY() + 0.4 + progress * 2.2,
                    this.getZ() + Math.sin(a) * swirlR,
                    3, 0.15, 0.35, 0.15, 0.05);
        }
        emitFloorParticleRing(sl, new Vec3(center.getX() + 0.5, center.getY() + 0.15, center.getZ() + 0.5),
                VoidWeaverPhaseLogic.computeShockwaveRadius(progress, 9.0F), 16, ParticleTypes.PORTAL, 0.04);

        if (this.awakenTicksRemaining == 40 || this.awakenTicksRemaining == 20) {
            float pitch = this.awakenTicksRemaining == 40 ? 0.85F : 1.15F;
            sl.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.HOSTILE, 1.3f, pitch);
            sl.playSound(null, this.blockPosition(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.HOSTILE, 1.2f, 0.8f);
            spawnVisualLightning(sl,
                    center.getX() + 0.5 + (this.random.nextDouble() - 0.5) * 6.0,
                    center.getY(),
                    center.getZ() + 0.5 + (this.random.nextDouble() - 0.5) * 6.0);
            broadcastDramaPulse(sl, 0.70F, 12, 0x337D24C4, 6);
        }

        if (this.awakenTicksRemaining == 0) {
            setActionState(ActionState.IDLE, 0);
            this.bossEvent.setProgress(this.getHealth() / Math.max(1.0F, this.getMaxHealth()));
            spawnVisualLightning(sl, this.getX(), this.getY(), this.getZ());
            sl.playSound(null, this.blockPosition(), SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 1.35f, 0.82f);
            sl.playSound(null, this.blockPosition(), SoundEvents.WARDEN_ROAR, SoundSource.HOSTILE, 1.45f, 0.75f);
            sl.playSound(null, this.blockPosition(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.HOSTILE, 1.15f, 0.65f);

            sl.sendParticles(ParticleTypes.EXPLOSION_EMITTER, this.getX(), this.getY() + 1.8, this.getZ(), 2, 0.5, 0.5, 0.5, 0.0);
            sl.sendParticles(ParticleTypes.SONIC_BOOM, this.getX(), this.getY() + 1.8, this.getZ(), 1, 0.0, 0.0, 0.0, 0.0);
            sl.sendParticles(ParticleTypes.WITCH, this.getX(), this.getY() + 1.8, this.getZ(), 64, 2.6, 1.8, 2.6, 0.14);
            sl.sendParticles(ParticleTypes.END_ROD, this.getX(), this.getY() + 1.8, this.getZ(), 36, 2.0, 2.0, 2.0, 0.18);
            emitFloorParticleRing(sl, new Vec3(this.getX(), center.getY() + 0.3, this.getZ()), 10.5D, 36, ParticleTypes.DRAGON_BREATH, 0.08);
            applyDramaticGustPush(sl, 12.0D, 0.72D, 0.28D);
            broadcastDramaPulse(sl, 1.75F, 24, 0x558B2CE8, 14);
        }
    }

    private void beginPhaseTransition(ServerLevel sl, Phase targetPhase) {
        this.announcedPhase = targetPhase;
        this.transitionTicksRemaining = VoidWeaverPhaseLogic.PHASE_TRANSITION_DURATION_TICKS;
        this.entityData.set(DATA_TRANSITION_TICKS, this.transitionTicksRemaining);
        setActionState(ActionState.PHASE_TRANSITION, this.transitionTicksRemaining);
        this.weaveTelegraphTicks = 0;
        this.weaveTelegraphCenter = null;
        this.silkLanceWindupTicks = 0;
        this.crystalNovaWindupTicks = 0;
        this.getNavigation().stop();
        this.setDeltaMovement(Vec3.ZERO);
        updateBossBarName();

        boolean phase3 = targetPhase == Phase.PHASE_3_ECLIPSE_ABYSS;
        sl.playSound(null, this.blockPosition(), SoundEvents.EVOKER_PREPARE_SUMMON, SoundSource.HOSTILE, 1.3f, phase3 ? 0.55f : 0.72f);
        sl.playSound(null, this.blockPosition(), SoundEvents.WARDEN_SONIC_CHARGE, SoundSource.HOSTILE, 1.25f, phase3 ? 0.8f : 1.0f);
        spawnVisualLightning(sl, this.getX(), this.getY(), this.getZ());
        broadcastDramaPulse(sl, phase3 ? 1.35F : 0.95F, 18, phase3 ? 0x4DB0183A : 0x40A830E8, 10);

        String key = phase3 ? "msg.hearthling.void_weaver_phase3" : "msg.hearthling.void_weaver_phase2";
        ChatFormatting col = phase3 ? ChatFormatting.RED : ChatFormatting.LIGHT_PURPLE;
        for (ServerPlayer sp : sl.getEntitiesOfClass(ServerPlayer.class, this.getBoundingBox().inflate(38.0D))) {
            sp.displayClientMessage(Component.translatable(key).withStyle(col, ChatFormatting.BOLD), false);
        }
    }

    private void tickPhaseTransition(ServerLevel sl, Phase phase) {
        this.transitionTicksRemaining = Math.max(0, this.transitionTicksRemaining - 1);
        this.entityData.set(DATA_TRANSITION_TICKS, this.transitionTicksRemaining);
        setActionState(ActionState.PHASE_TRANSITION, this.transitionTicksRemaining);

        boolean phase3 = phase == Phase.PHASE_3_ECLIPSE_ABYSS;
        float progress = VoidWeaverPhaseLogic.computeSequenceProgress(
                this.transitionTicksRemaining, VoidWeaverPhaseLogic.PHASE_TRANSITION_DURATION_TICKS);

        this.setDeltaMovement(0.0, progress < 0.5F ? 0.045D : -0.02D, 0.0);
        sl.sendParticles(phase3 ? ParticleTypes.DRAGON_BREATH : ParticleTypes.WITCH,
                this.getX(), this.getY() + 1.8, this.getZ(), 14, 1.8, 1.2, 1.8, 0.08);
        sl.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                this.getX(), this.getY() + 1.6, this.getZ(), 8, 1.3, 1.4, 1.3, 0.12);
        emitFloorParticleRing(sl, new Vec3(this.getX(), this.getY() + 0.15, this.getZ()),
                VoidWeaverPhaseLogic.computeShockwaveRadius(progress, phase3 ? 12.5F : 9.5F),
                24, phase3 ? ParticleTypes.SOUL_FIRE_FLAME : ParticleTypes.WITCH, 0.06);

        if (this.transitionTicksRemaining == 0) {
            setActionState(ActionState.IDLE, 0);
            spawnVisualLightning(sl, this.getX(), this.getY(), this.getZ());
            if (phase3) {
                spawnVisualLightning(sl, this.getX() + 4.5, this.getY(), this.getZ() + 4.5);
                spawnVisualLightning(sl, this.getX() - 4.5, this.getY(), this.getZ() - 4.5);
            }
            sl.playSound(null, this.blockPosition(), SoundEvents.WARDEN_ROAR, SoundSource.HOSTILE, 1.5f, phase3 ? 0.62f : 0.78f);
            sl.playSound(null, this.blockPosition(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.HOSTILE, 1.25f, phase3 ? 0.55f : 0.72f);
            sl.playSound(null, this.blockPosition(), SoundEvents.WITHER_BREAK_BLOCK, SoundSource.HOSTILE, 1.3f, 0.72f);
            sl.sendParticles(ParticleTypes.EXPLOSION_EMITTER, this.getX(), this.getY() + 1.6, this.getZ(), 2, 0.6, 0.5, 0.6, 0.0);
            sl.sendParticles(ParticleTypes.SONIC_BOOM, this.getX(), this.getY() + 1.6, this.getZ(), 1, 0.0, 0.0, 0.0, 0.0);
            emitFloorParticleRing(sl, new Vec3(this.getX(), this.getY() + 0.25, this.getZ()),
                    phase3 ? 12.5D : 9.5D, 40, phase3 ? ParticleTypes.DRAGON_BREATH : ParticleTypes.END_ROD, 0.12);

            applyDramaticGustPush(sl, phase3 ? 13.5D : 11.0D, phase3 ? 0.92D : 0.75D, 0.30D);
            broadcastDramaPulse(sl, phase3 ? 1.95F : 1.45F, phase3 ? 26 : 20, phase3 ? 0x62B0183A : 0x52A830E8, 14);

            // Spawn the matching minion wave directly inside the lightning climax
            int wave = VoidWeaverPhaseLogic.selectWaveToTrigger(phase, wave65Done, wave30Done);
            if (wave == 1) {
                wave65Done = true;
                spawnMinionWave(sl, 2, 1);
            } else if (wave == 2) {
                wave30Done = true;
                spawnMinionWave(sl, 2, 2);
            }
        }
    }

    private void spawnVisualLightning(ServerLevel sl, double x, double y, double z) {
        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(sl);
        if (bolt != null) {
            bolt.moveTo(x, y, z);
            bolt.setVisualOnly(true);
            sl.addFreshEntity(bolt);
        }
    }

    private void emitFloorParticleRing(ServerLevel sl, Vec3 center, double radius, int count,
                                       net.minecraft.core.particles.ParticleOptions particle, double speed) {
        for (int i = 0; i < count; i++) {
            double ang = (Math.PI * 2.0 * i) / count;
            sl.sendParticles(particle,
                    center.x + Math.cos(ang) * radius,
                    center.y,
                    center.z + Math.sin(ang) * radius,
                    1, 0.0, 0.05, 0.0, speed);
        }
    }

    private void applyDramaticGustPush(ServerLevel sl, double radius, double horizSpeed, double upSpeed) {
        AABB box = this.getBoundingBox().inflate(radius, 6.0D, radius);
        for (LivingEntity le : sl.getEntitiesOfClass(LivingEntity.class, box,
                e -> e.isAlive() && (e instanceof Player || e instanceof EarthlingEntity))) {
            if (le instanceof Player p && (p.isSpectator() || p.isCreative())) continue;
            double dx = le.getX() - this.getX();
            double dz = le.getZ() - this.getZ();
            double dist = Math.sqrt(dx * dx + dz * dz);
            if (dist < 0.01D) {
                dx = 1.0D;
                dz = 0.0D;
                dist = 1.0D;
            }
            if (dist <= radius) {
                double falloff = 1.0D - (dist / (radius * 1.15D));
                le.setDeltaMovement(
                        le.getDeltaMovement().x + (dx / dist) * horizSpeed * falloff,
                        Math.max(le.getDeltaMovement().y, upSpeed * falloff),
                        le.getDeltaMovement().z + (dz / dist) * horizSpeed * falloff);
                le.hurtMarked = true;
            }
        }
    }

    private void broadcastDramaPulse(ServerLevel sl, float baseShake, int shakeTicks, int flashArgb, int flashTicks) {
        double maxRange = VoidWeaverPhaseLogic.DRAMA_EFFECT_MAX_RANGE;
        AABB box = this.getBoundingBox().inflate(maxRange, 24.0D, maxRange);
        for (ServerPlayer sp : sl.getEntitiesOfClass(ServerPlayer.class, box)) {
            float scaledShake = VoidWeaverPhaseLogic.computeCameraShakeIntensity(
                    baseShake, sp.distanceToSqr(this), maxRange);
            if (scaledShake > 0.02F || flashTicks > 0) {
                PacketDistributor.sendToPlayer(sp, new S2CVoidWeaverDramaPacket(
                        scaledShake, shakeTicks, flashArgb, flashTicks));
            }
        }
    }

    private void tickDarkSightAndHud(ServerLevel sl) {
        SettlementSavedData data = SettlementSavedData.get(sl.getServer());
        String dim = sl.dimension().location().toString();
        AABB auraBox = this.getBoundingBox().inflate(30.0D, 16.0D, 30.0D);
        List<ServerPlayer> players = sl.getEntitiesOfClass(ServerPlayer.class, auraBox, p -> p.isAlive() && !p.isSpectator());
        for (ServerPlayer sp : players) {
            PlayerSettlement ps = data.getIfPresent(sp.getUUID());
            List<BrightAuraService.MobileAuraSource> mobile = BrightAuraService.collectMobileAuraSources(sl.getServer(), sp.getUUID());
            boolean insideBrightAura = ps != null && BrightAuraService.isInsideBrightAura(ps, dim, sp.blockPosition(), mobile);
            int darkTicks = VoidWeaverPhaseLogic.computeDarkSightDurationTicks(insideBrightAura);
            sp.addEffect(new MobEffectInstance(MobEffects.DARKNESS, darkTicks, 0, true, false, false));
            sendHudPacketTo(sp, insideBrightAura);
        }
    }

    private void sendHudPacketTo(ServerPlayer sp, boolean insideBrightAura) {
        BindRecord rec = this.boundTargets.get(sp.getUUID());
        boolean bound = rec != null;
        int progressDone = bound ? Math.max(0, VoidWeaverPhaseLogic.WEAVE_BIND_PROGRESS_MAX - rec.progressRemaining) : 0;
        int ticksRem = bound ? rec.ticksRemaining : 0;
        PacketDistributor.sendToPlayer(sp, new S2CVoidWeaverHudPacket(
                this.activated && this.isAlive(),
                insideBrightAura,
                bound,
                progressDone,
                VoidWeaverPhaseLogic.WEAVE_BIND_PROGRESS_MAX,
                ticksRem,
                VoidWeaverPhaseLogic.WEAVE_BIND_DURATION_TICKS,
                this.activePortalUuids.size()
        ));
    }

    private void clearHudForNearbyPlayers(ServerLevel sl) {
        AABB box = this.getBoundingBox().inflate(48.0D, 24.0D, 48.0D);
        for (ServerPlayer sp : sl.getEntitiesOfClass(ServerPlayer.class, box)) {
            PacketDistributor.sendToPlayer(sp, S2CVoidWeaverHudPacket.CLEAR);
        }
    }

    // --- 15% HP Crack Portal Hide Phase ---

    private void enterCrackHidePhase(ServerLevel sl, int stageIndex) {
        this.completedCrackMask = VoidWeaverPhaseLogic.markCrackStagesCompletedUpTo(this.completedCrackMask, stageIndex);
        this.hiddenInCracks = true;
        this.entityData.set(DATA_HIDDEN_IN_CRACKS, true);
        setActionState(ActionState.HIDDEN_IN_CRACKS, 20);
        this.weaveTelegraphTicks = 0;
        this.weaveTelegraphCenter = null;
        this.silkLanceWindupTicks = 0;

        this.setInvisible(true);
        this.setInvulnerable(true);
        this.getNavigation().stop();
        this.setDeltaMovement(Vec3.ZERO);

        BlockPos center = this.anchorPos != null ? this.anchorPos : this.blockPosition();
        this.setPos(center.getX() + 0.5, center.getY() + 8.5, center.getZ() + 0.5);

        int count = VoidWeaverPhaseLogic.computeCrackPortalCount(stageIndex);
        this.activePortalUuids.clear();
        for (int i = 0; i < count; i++) {
            double angle = (Math.PI * 2.0 * i) / count + this.random.nextDouble() * 0.4;
            double radius = 6.5D;
            double px = center.getX() + 0.5 + Math.cos(angle) * radius;
            double pz = center.getZ() + 0.5 + Math.sin(angle) * radius;
            double py = findPortalFloorY(sl, BlockPos.containing(px, center.getY(), pz), center.getY());

            VoidCrackPortalEntity portal = ModEntities.VOID_CRACK_PORTAL.get().create(sl);
            if (portal != null) {
                portal.initializePortal(this.getUUID(), stageIndex);
                portal.moveTo(px, py, pz, 0.0F, 0.0F);
                sl.addFreshEntity(portal);
                this.activePortalUuids.add(portal.getUUID());
                spawnVisualLightning(sl, px, py, pz);
            }
        }

        this.entityData.set(DATA_OPEN_CRACK_COUNT, this.activePortalUuids.size());
        updateBossBarName();

        sl.playSound(null, center, SoundEvents.END_PORTAL_SPAWN, SoundSource.HOSTILE, 1.4f, 0.62f);
        sl.playSound(null, center, SoundEvents.WARDEN_SONIC_BOOM, SoundSource.HOSTILE, 0.9f, 0.72f);
        sl.sendParticles(ParticleTypes.REVERSE_PORTAL, center.getX() + 0.5, center.getY() + 1.5, center.getZ() + 0.5,
                68, 3.2, 1.8, 3.2, 0.14);
        sl.sendParticles(ParticleTypes.SONIC_BOOM, center.getX() + 0.5, center.getY() + 2.0, center.getZ() + 0.5, 1, 0.0, 0.0, 0.0, 0.0);
        broadcastDramaPulse(sl, 1.15F, 14, 0x426D1BBF, 9);

        for (ServerPlayer sp : sl.getEntitiesOfClass(ServerPlayer.class, new AABB(center).inflate(32.0D))) {
            sp.displayClientMessage(Component.translatable("msg.hearthling.void_cracks_opened", this.activePortalUuids.size())
                    .withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD), false);
            sendHudPacketTo(sp, false);
        }
    }

    private double findPortalFloorY(ServerLevel sl, BlockPos candidate, int fallbackY) {
        for (int dy = 2; dy >= -4; dy--) {
            BlockPos check = new BlockPos(candidate.getX(), fallbackY + dy, candidate.getZ());
            if (!sl.getBlockState(check).isAir() && sl.getBlockState(check.above()).isAir() && sl.getBlockState(check.above(2)).isAir()) {
                return check.getY() + 1.0D;
            }
        }
        return fallbackY;
    }

    private void tickCrackHideState(ServerLevel sl) {
        BlockPos center = this.anchorPos != null ? this.anchorPos : this.blockPosition();
        this.setDeltaMovement(Vec3.ZERO);
        this.setPos(center.getX() + 0.5, center.getY() + 8.5, center.getZ() + 0.5);

        if (this.tickCount % 10 == 0) {
            reconcileOpenPortals(sl);
        }
    }

    public void onCrackPortalClosed(UUID portalUuid) {
        if (!(this.level() instanceof ServerLevel sl)) return;

        if (!this.configScaled) {
            this.configScaled = true;
            UmbralMobBalanceHelper.applyConfigAttributeMultipliers(this, true);
        }
        if (this.activePortalUuids.remove(portalUuid)) {
            this.entityData.set(DATA_OPEN_CRACK_COUNT, this.activePortalUuids.size());
            updateBossBarName();
            if (this.activePortalUuids.isEmpty() && this.hiddenInCracks) {
                exitCrackHidePhase(sl);
            }
        }
    }

    private void reconcileOpenPortals(ServerLevel sl) {
        boolean changed = false;
        Iterator<UUID> it = this.activePortalUuids.iterator();
        while (it.hasNext()) {
            UUID id = it.next();
            Entity e = sl.getEntity(id);
            if (!(e instanceof VoidCrackPortalEntity portal) || !portal.isAlive() || portal.isFullyCollapsed()) {
                it.remove();
                changed = true;
            }
        }
        if (changed) {
            this.entityData.set(DATA_OPEN_CRACK_COUNT, this.activePortalUuids.size());
            updateBossBarName();
        }
        if (this.activePortalUuids.isEmpty() && this.hiddenInCracks) {
            exitCrackHidePhase(sl);
        }
    }

    private void exitCrackHidePhase(ServerLevel sl) {
        this.hiddenInCracks = false;
        this.entityData.set(DATA_HIDDEN_IN_CRACKS, false);
        this.entityData.set(DATA_OPEN_CRACK_COUNT, 0);
        this.setInvisible(false);
        this.setInvulnerable(false);

        BlockPos center = this.anchorPos != null ? this.anchorPos : this.blockPosition();
        this.setPos(center.getX() + 0.5, center.getY() + 1.8, center.getZ() + 0.5);
        updateBossBarName();

        sl.playSound(null, center, SoundEvents.ENDERMAN_SCREAM, SoundSource.HOSTILE, 1.25f, 0.68f);
        sl.playSound(null, center, SoundEvents.WARDEN_SONIC_BOOM, SoundSource.HOSTILE, 1.0f, 0.85f);
        spawnVisualLightning(sl, center.getX() + 0.5, center.getY(), center.getZ() + 0.5);
        sl.sendParticles(ParticleTypes.WITCH, this.getX(), this.getY() + 1.5, this.getZ(), 56, 1.8, 1.8, 1.8, 0.14);
        sl.sendParticles(ParticleTypes.SONIC_BOOM, this.getX(), this.getY() + 1.6, this.getZ(), 1, 0.0, 0.0, 0.0, 0.0);
        emitFloorParticleRing(sl, new Vec3(center.getX() + 0.5, center.getY() + 0.25, center.getZ() + 0.5), 8.5D, 30, ParticleTypes.END_ROD, 0.08);
        broadcastDramaPulse(sl, 1.35F, 16, 0x489B34F0, 10);

        for (ServerPlayer sp : sl.getEntitiesOfClass(ServerPlayer.class, new AABB(center).inflate(32.0D))) {
            sp.displayClientMessage(Component.translatable("msg.hearthling.void_cracks_closed")
                    .withStyle(ChatFormatting.LIGHT_PURPLE), false);
            sendHudPacketTo(sp, false);
        }

        if (getCurrentPhase() == Phase.PHASE_3_ECLIPSE_ABYSS || this.pendingCrystalNovaOnReturn) {
            this.pendingCrystalNovaOnReturn = false;
            this.crystalNovaWindupTicks = 22;
            setActionState(ActionState.CRYSTAL_NOVA, 22);
        } else {
            setActionState(ActionState.IDLE, 0);
            this.pendingCrystalNovaOnReturn = true;
        }
    }

    private void updateBossBarName() {
        Phase phase = getCurrentPhase();
        if (phase == Phase.PHASE_3_ECLIPSE_ABYSS) {
            this.bossEvent.setColor(BossEvent.BossBarColor.RED);
            this.bossEvent.setOverlay(BossEvent.BossBarOverlay.NOTCHED_20);
        } else if (phase == Phase.PHASE_2_LIGHT_SNUFF) {
            this.bossEvent.setColor(BossEvent.BossBarColor.PINK);
            this.bossEvent.setOverlay(BossEvent.BossBarOverlay.NOTCHED_12);
        } else {
            this.bossEvent.setColor(BossEvent.BossBarColor.PURPLE);
            this.bossEvent.setOverlay(BossEvent.BossBarOverlay.NOTCHED_10);
        }

        if (this.hiddenInCracks) {
            this.bossEvent.setName(Component.translatable("msg.hearthling.void_weaver_hidden_bossbar", this.activePortalUuids.size()));
        } else if (phase == Phase.PHASE_3_ECLIPSE_ABYSS) {
            this.bossEvent.setName(Component.translatable("msg.hearthling.void_weaver_phase3_bossbar"));
        } else if (phase == Phase.PHASE_2_LIGHT_SNUFF) {
            this.bossEvent.setName(Component.translatable("msg.hearthling.void_weaver_phase2_bossbar"));
        } else {
            this.bossEvent.setName(this.getDisplayName());
        }
    }

    // --- Area Weave Bind Skill ---

    private void startWeaveBindTelegraph(ServerLevel sl) {
        LivingEntity target = this.getTarget();
        if (target == null || !target.isAlive()) {
            List<ServerPlayer> nearby = sl.getEntitiesOfClass(ServerPlayer.class, this.getBoundingBox().inflate(18.0D), p -> p.isAlive() && !p.isSpectator());
            if (!nearby.isEmpty()) {
                target = nearby.get(this.random.nextInt(nearby.size()));
            }
        }
        if (target == null) return;
        this.weaveTelegraphCenter = target.position();
        this.weaveTelegraphTicks = VoidWeaverPhaseLogic.WEAVE_BIND_TELEGRAPH_TICKS;
        setActionState(ActionState.WEAVE_CAST, this.weaveTelegraphTicks);
        sl.playSound(null, BlockPos.containing(this.weaveTelegraphCenter), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.HOSTILE, 1.2f, 0.55f);
    }

    private void emitWeaveTelegraphRing(ServerLevel sl, Vec3 center) {
        double r = VoidWeaverPhaseLogic.WEAVE_BIND_RADIUS;
        for (int i = 0; i < 18; i++) {
            double ang = (Math.PI * 2.0 * i) / 18.0;
            sl.sendParticles(ParticleTypes.WITCH,
                    center.x + Math.cos(ang) * r,
                    center.y + 0.15,
                    center.z + Math.sin(ang) * r,
                    1, 0.0, 0.05, 0.0, 0.01);
        }
    }

    private void executeAreaWeaveBind(ServerLevel sl, Vec3 center) {
        double r = VoidWeaverPhaseLogic.WEAVE_BIND_RADIUS;
        AABB zone = new AABB(center.x - r, center.y - 2.0, center.z - r, center.x + r, center.y + 3.5, center.z + r);
        List<LivingEntity> candidates = new ArrayList<>();
        candidates.addAll(sl.getEntitiesOfClass(ServerPlayer.class, zone, p -> p.isAlive() && !p.isSpectator() && !p.isCreative()));
        candidates.addAll(sl.getEntitiesOfClass(EarthlingEntity.class, zone, LivingEntity::isAlive));

        boolean anyBound = false;
        for (LivingEntity le : candidates) {
            if (le.distanceToSqr(center) <= r * r && !this.boundTargets.containsKey(le.getUUID())) {
                this.boundTargets.put(le.getUUID(), new BindRecord());
                anyBound = true;
                if (le instanceof ServerPlayer sp) {
                    sp.displayClientMessage(Component.translatable("msg.hearthling.void_weave_bound")
                            .withStyle(ChatFormatting.LIGHT_PURPLE), true);
                    sendHudPacketTo(sp, false);
                }
            }
        }
        if (anyBound) {
            syncBoundEntityIds(sl);
            sl.playSound(null, BlockPos.containing(center), SoundEvents.EVOKER_CAST_SPELL, SoundSource.HOSTILE, 1.1f, 0.6f);
            sl.sendParticles(ParticleTypes.WITCH, center.x, center.y + 0.6, center.z, 30, 1.8, 0.5, 1.8, 0.05);
        }
    }

    private void tickBoundTargets(ServerLevel sl) {
        if (this.boundTargets.isEmpty()) return;

        boolean changed = false;
        Iterator<Map.Entry<UUID, BindRecord>> it = this.boundTargets.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, BindRecord> entry = it.next();
            Entity ent = sl.getEntity(entry.getKey());
            if (!(ent instanceof LivingEntity target) || !target.isAlive()
                    || (target instanceof ServerPlayer sp && (sp.isSpectator() || sp.isCreative()))) {
                it.remove();
                changed = true;
                continue;
            }

            BindRecord rec = entry.getValue();
            if (rec.bindPhase == 0) {
                rec.ticksRemaining--;
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 10, 5, false, false, true));
                Vec3 v = target.getDeltaMovement();
                target.setDeltaMovement(0.0, Math.min(0.02, v.y), 0.0);
                target.hurtMarked = true;

                if (this.tickCount % 4 == 0) {
                    sl.sendParticles(ParticleTypes.WITCH, target.getX(), target.getY() + 1.0, target.getZ(), 4, 0.35, 0.4, 0.35, 0.01);
                    if (target instanceof ServerPlayer sp) {
                        sendHudPacketTo(sp, false);
                    }
                }
                if (rec.ticksRemaining <= 0) {
                    rec.bindPhase = 1;
                    rec.phaseTicks = VoidWeaverPhaseLogic.WEAVE_PULL_DURATION_TICKS;
                    sl.playSound(null, target.blockPosition(), SoundEvents.ENDERMAN_STARE, SoundSource.HOSTILE, 1.0f, 0.7f);
                }
            } else if (rec.bindPhase == 1) {
                rec.phaseTicks--;
                double[] vel = VoidWeaverPhaseLogic.computeBindPullVelocity(
                        target.getX(), target.getY(), target.getZ(),
                        this.getX(), this.getY(), this.getZ()
                );
                target.setDeltaMovement(vel[0], vel[1], vel[2]);
                target.hurtMarked = true;
                sl.sendParticles(ParticleTypes.PORTAL, target.getX(), target.getY() + 1.0, target.getZ(), 5, 0.2, 0.3, 0.2, 0.04);
                if (rec.phaseTicks <= 0 || target.distanceToSqr(this) <= 2.5D * 2.5D) {
                    rec.bindPhase = 2;
                    rec.phaseTicks = VoidWeaverPhaseLogic.WEAVE_SLAM_WINDUP_TICKS;
                    sl.playSound(null, this.blockPosition(), SoundEvents.EVOKER_PREPARE_SUMMON, SoundSource.HOSTILE, 1.1f, 0.65f);
                }
            } else {
                rec.phaseTicks--;
                target.setDeltaMovement(0.0, 0.04, 0.0);
                target.hurtMarked = true;
                if (rec.phaseTicks <= 0) {
                    double[] kb = VoidWeaverPhaseLogic.computeBindKnockbackVelocity(
                            target.getX(), target.getZ(), this.getX(), this.getZ());
                    target.invulnerableTime = 0;
                    target.hurt(this.damageSources().sonicBoom(this),
                            UmbralMobBalanceHelper.scaleDamage(VoidWeaverPhaseLogic.WEAVE_SLAM_DAMAGE));
                    target.setDeltaMovement(kb[0], kb[1], kb[2]);
                    target.hurtMarked = true;
                    sl.playSound(null, this.blockPosition(), SoundEvents.WITHER_BREAK_BLOCK, SoundSource.HOSTILE, 1.35f, 0.72f);
                    sl.playSound(null, this.blockPosition(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.HOSTILE, 1.0f, 0.9f);
                    sl.sendParticles(ParticleTypes.EXPLOSION, target.getX(), target.getY() + 1.0, target.getZ(), 6, 0.5, 0.5, 0.5, 0.06);
                    sl.sendParticles(ParticleTypes.SONIC_BOOM, target.getX(), target.getY() + 1.0, target.getZ(), 1, 0.0, 0.0, 0.0, 0.0);
                    broadcastDramaPulse(sl, 1.35F, 14, 0x45FFFFFF, 8);
                    it.remove();
                    changed = true;
                    if (target instanceof ServerPlayer sp) {
                        sendHudPacketTo(sp, false);
                    }
                }
            }
        }
        if (changed) {
            syncBoundEntityIds(sl);
        }
    }

    /**
     * Handles a swing attempt by a player trying to sever their own bind or an ally's bind.
     */
    public boolean handleBoundSwingAttempt(ServerPlayer swinger, @Nullable LivingEntity hitAlly) {
        UUID targetUuid = null;
        if (hitAlly != null && this.boundTargets.containsKey(hitAlly.getUUID())) {
            targetUuid = hitAlly.getUUID();
        } else if (this.boundTargets.containsKey(swinger.getUUID())) {
            targetUuid = swinger.getUUID();
        }
        if (targetUuid == null) {
            return false;
        }

        BindRecord rec = this.boundTargets.get(targetUuid);
        if (rec == null || rec.bindPhase != 0) {
            return false;
        }

        ItemStack mainHand = swinger.getMainHandItem();
        if (!isWeaveBreakerWeapon(mainHand)) {
            long now = swinger.level().getGameTime();
            if (now - rec.lastSwingGameTime >= 10L) {
                rec.lastSwingGameTime = now;
                swinger.displayClientMessage(Component.translatable("msg.hearthling.void_weave_need_netherite")
                        .withStyle(ChatFormatting.RED), true);
                swinger.level().playSound(null, swinger.blockPosition(), SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 0.8f, 0.8f);
            }
            return true;
        }

        long now = swinger.level().getGameTime();
        if (now - rec.lastSwingGameTime < 3L) {
            return true;
        }
        rec.lastSwingGameTime = now;
        int severGain = VoidWeaverPhaseLogic.computeWeaveSeverProgressPerSwing(computeSwordSeverDamage(swinger, mainHand));
        rec.progressRemaining = Math.max(0, rec.progressRemaining - severGain);

        Entity targetEnt = swinger.serverLevel().getEntity(targetUuid);
        Vec3 fxPos = targetEnt != null ? targetEnt.position() : swinger.position();
        swinger.serverLevel().playSound(null, BlockPos.containing(fxPos), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.9f, 1.3f);
        swinger.serverLevel().sendParticles(ParticleTypes.SWEEP_ATTACK, fxPos.x, fxPos.y + 1.1, fxPos.z, 1, 0.1, 0.1, 0.1, 0.0);

        if (rec.progressRemaining <= 0) {
            this.boundTargets.remove(targetUuid);
            if (targetEnt instanceof LivingEntity le) {
                le.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
            }
            swinger.serverLevel().playSound(null, BlockPos.containing(fxPos), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 1.0f, 1.2f);
            if (swinger.serverLevel().random.nextFloat() < VoidWeaverPhaseLogic.WEAVE_BIND_VOID_STRING_DROP_CHANCE) {
                ItemEntity drop = new ItemEntity(
                        swinger.serverLevel(), fxPos.x, fxPos.y + 0.5D, fxPos.z,
                        new ItemStack(ModItems.VOID_STRING.get()));
                drop.setDefaultPickUpDelay();
                swinger.serverLevel().addFreshEntity(drop);
            }
            swinger.displayClientMessage(Component.translatable("msg.hearthling.void_weave_severed")
                    .withStyle(ChatFormatting.LIGHT_PURPLE), true);
            syncBoundEntityIds(swinger.serverLevel());
        }
        if (targetEnt instanceof ServerPlayer boundPlayer) {
            sendHudPacketTo(boundPlayer, false);
        }
        if (!targetUuid.equals(swinger.getUUID())) {
            sendHudPacketTo(swinger, false);
        }
        return true;
    }

    private static boolean isWeaveBreakerWeapon(ItemStack stack) {
        return !stack.isEmpty()
                && (stack.is(ItemTags.SWORDS)
                || stack.getItem() instanceof SwordItem
                || stack.is(VOID_WEAVE_BREAKERS));
    }

    private static double computeSwordSeverDamage(ServerPlayer swinger, ItemStack stack) {
        double baseDamage = swinger.getAttributeValue(Attributes.ATTACK_DAMAGE);
        int sharpness = swinger.level().registryAccess()
                .registryOrThrow(Registries.ENCHANTMENT)
                .getHolder(Enchantments.SHARPNESS)
                .map(holder -> EnchantmentHelper.getItemEnchantmentLevel(holder, stack))
                .orElse(0);
        double sharpnessBonus = sharpness > 0 ? (0.5D * sharpness + 0.5D) : 0.0D;
        return baseDamage + sharpnessBonus;
    }

    public boolean isEntityBound(UUID uuid) {
        return this.boundTargets.containsKey(uuid);
    }

    private void syncBoundEntityIds(ServerLevel sl) {
        if (this.boundTargets.isEmpty()) {
            this.entityData.set(DATA_BOUND_IDS, "");
            return;
        }
        StringBuilder sb = new StringBuilder();
        for (UUID uuid : this.boundTargets.keySet()) {
            Entity e = sl.getEntity(uuid);
            if (e != null && e.isAlive()) {
                if (!sb.isEmpty()) sb.append(',');
                sb.append(e.getId());
            }
        }
        this.entityData.set(DATA_BOUND_IDS, sb.toString());
    }

    // --- Additional Signature Skills: Silk Lance Volley, Void Step Blink, Crystal Nova ---

    private void fireSilkLanceVolley(ServerLevel sl, Phase phase) {
        LivingEntity target = this.getTarget();
        if (target == null || !target.isAlive()) return;

        int count = VoidWeaverPhaseLogic.computeSilkLanceCount(phase);
        Vec3 origin = new Vec3(this.getX(), this.getY() + 2.1, this.getZ());
        Vec3 toTarget = target.position().add(0, target.getBbHeight() * 0.55, 0).subtract(origin).normalize();
        double baseYaw = Math.atan2(toTarget.z, toTarget.x);

        float lanceDmg = UmbralMobBalanceHelper.scaleDamage(phase == Phase.PHASE_3_ECLIPSE_ABYSS
                ? VoidWeaverPhaseLogic.SILK_LANCE_DAMAGE_PHASE3
                : VoidWeaverPhaseLogic.SILK_LANCE_DAMAGE_NORMAL);
        for (int i = 0; i < count; i++) {
            double offset = (i - (count - 1) * 0.5) * 0.16;
            double dirX = Math.cos(baseYaw + offset);
            double dirZ = Math.sin(baseYaw + offset);
            AmethystBoltEntity bolt = new AmethystBoltEntity(sl, this, lanceDmg);
            bolt.setPos(origin.x, origin.y, origin.z);
            bolt.shoot(dirX, toTarget.y, dirZ, 1.35F, 1.5F);
            sl.addFreshEntity(bolt);
        }
        sl.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.HOSTILE, 1.15f, 1.35f);
        sl.playSound(null, this.blockPosition(), SoundEvents.TRIDENT_THROW.value(), SoundSource.HOSTILE, 0.85f, 0.78f);
        sl.sendParticles(ParticleTypes.END_ROD, origin.x, origin.y, origin.z, 12, 0.4, 0.35, 0.4, 0.08);
        broadcastDramaPulse(sl, 0.42F, 6, 0, 0);
    }

    private void performVoidStepBlink(ServerLevel sl) {
        BlockPos center = this.anchorPos != null ? this.anchorPos : this.blockPosition();
        sl.sendParticles(ParticleTypes.SMOKE, this.getX(), this.getY() + 1.5, this.getZ(), 28, 0.7, 1.0, 0.7, 0.04);
        sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, this.getX(), this.getY() + 1.5, this.getZ(), 14, 0.4, 1.4, 0.4, 0.12);
        sl.playSound(null, this.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 1.15f, 0.72f);

        double ang = this.random.nextDouble() * Math.PI * 2.0;
        double dist = 7.0 + this.random.nextDouble() * 3.5;
        double nx = center.getX() + 0.5 + Math.cos(ang) * dist;
        double nz = center.getZ() + 0.5 + Math.sin(ang) * dist;
        double ny = center.getY() + 1.8;

        this.setPos(nx, ny, nz);
        this.getNavigation().stop();
        setActionState(ActionState.VOID_STEP, 12);
        sl.sendParticles(ParticleTypes.REVERSE_PORTAL, nx, ny + 1.4, nz, 32, 0.6, 1.2, 0.6, 0.09);
        if (getCurrentPhase() == Phase.PHASE_3_ECLIPSE_ABYSS) {
            sl.playSound(null, BlockPos.containing(nx, ny, nz), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.HOSTILE, 0.75f, 1.35f);
            spawnVisualLightning(sl, nx, center.getY(), nz);
        }
    }

    private void executeCrystalNova(ServerLevel sl) {
        sl.playSound(null, this.blockPosition(), SoundEvents.WITHER_BREAK_BLOCK, SoundSource.HOSTILE, 1.35f, 0.75f);
        sl.playSound(null, this.blockPosition(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.HOSTILE, 1.2f, 0.8f);
        spawnVisualLightning(sl, this.getX(), this.getY(), this.getZ());
        sl.sendParticles(ParticleTypes.EXPLOSION_EMITTER, this.getX(), this.getY() + 1.5, this.getZ(), 1, 0.0, 0.0, 0.0, 0.0);
        sl.sendParticles(ParticleTypes.SONIC_BOOM, this.getX(), this.getY() + 1.5, this.getZ(), 1, 0.0, 0.0, 0.0, 0.0);
        sl.sendParticles(ParticleTypes.WITCH, this.getX(), this.getY() + 1.2, this.getZ(), 64, 3.2, 1.1, 3.2, 0.14);
        emitFloorParticleRing(sl, new Vec3(this.getX(), this.getY() + 0.25, this.getZ()), 7.5D, 32, ParticleTypes.END_ROD, 0.10);
        broadcastDramaPulse(sl, 1.65F, 18, 0x559D2BF0, 11);

        int shards = 8;
        float shardDmg = UmbralMobBalanceHelper.scaleDamage(VoidWeaverPhaseLogic.CRYSTAL_NOVA_SHARD_DAMAGE);
        for (int i = 0; i < shards; i++) {
            double ang = (Math.PI * 2.0 * i) / shards;
            ExplodedAmethystShardEntity shard = new ExplodedAmethystShardEntity(sl, this, shardDmg, 0.015D);
            shard.setPos(this.getX(), this.getY() + 1.5, this.getZ());
            shard.shoot(Math.cos(ang), 0.15, Math.sin(ang), 1.15F, 2.0F);
            sl.addFreshEntity(shard);
        }

        float novaDmg = UmbralMobBalanceHelper.scaleDamage(VoidWeaverPhaseLogic.CRYSTAL_NOVA_DAMAGE);
        AABB novaBox = this.getBoundingBox().inflate(6.5D, 3.5D, 6.5D);
        for (LivingEntity le : sl.getEntitiesOfClass(LivingEntity.class, novaBox,
                e -> e.isAlive() && (e instanceof Player || e instanceof EarthlingEntity))) {
            if (le instanceof Player p && (p.isSpectator() || p.isCreative())) continue;
            double[] kb = VoidWeaverPhaseLogic.computeBindKnockbackVelocity(le.getX(), le.getZ(), this.getX(), this.getZ());
            le.hurt(this.damageSources().magic(), novaDmg);
            le.setDeltaMovement(kb[0] * 0.65, 0.30, kb[2] * 0.65);
            le.hurtMarked = true;
        }
    }

    // --- Existing Mood Siphon & Minion Waves ---

    private void executeMoodSiphonPulse(ServerLevel sl, Phase phase) {
        String dim = sl.dimension().location().toString();
        SettlementSavedData data = SettlementSavedData.get(sl.getServer());
        AABB pulseBox = this.getBoundingBox().inflate(18.0D, 8.0D, 18.0D);
        List<EarthlingEntity> earthlings = sl.getEntitiesOfClass(EarthlingEntity.class, pulseBox, LivingEntity::isAlive);
        for (EarthlingEntity e : earthlings) {
            UUID ownerId = e.getOwnerUuid();
            PlayerSettlement ps = ownerId != null ? data.getIfPresent(ownerId) : null;
            List<BrightAuraService.MobileAuraSource> mobile = ownerId != null
                    ? BrightAuraService.collectMobileAuraSources(sl.getServer(), ownerId) : List.of();
            boolean insideAura = ps != null && BrightAuraService.isInsideBrightAura(ps, dim, e.blockPosition(), mobile);
            boolean mysticProtected = e.hasMysticVitalityHealBuff() || e.hasMysticValorWardBuff();
            float drain = VoidWeaverPhaseLogic.computeMoodSiphonAmount(phase, insideAura, mysticProtected);
            if (drain > 0.0F) {
                e.setMood(EarthlingMood.applyActionDrain(e.getMood(), drain));
            }
        }
        sl.sendParticles(ParticleTypes.WITCH, this.getX(), this.getY() + 1.5, this.getZ(),
                12, 2.2, 0.6, 2.2, 0.03);
    }

    private void spawnMinionWave(ServerLevel sl, int wispCount, int huskCount) {
        sl.playSound(null, this.blockPosition(), SoundEvents.ENDERMAN_SCREAM, SoundSource.HOSTILE, 0.85f, 0.7f);
        for (int i = 0; i < wispCount; i++) {
            UmbralWispEntity wisp = ModEntities.UMBRAL_WISP.get().create(sl);
            if (wisp != null) {
                double angle = (Math.PI * 2.0 * i) / Math.max(1, wispCount);
                wisp.moveTo(this.getX() + Math.cos(angle) * 3.5, this.getY() + 1.2, this.getZ() + Math.sin(angle) * 3.5, 0.0F, 0.0F);
                sl.addFreshEntity(wisp);
            }
        }
        for (int i = 0; i < huskCount; i++) {
            HollowHuskEntity husk = ModEntities.HOLLOW_HUSK.get().create(sl);
            if (husk != null) {
                double angle = (Math.PI * 2.0 * i) / Math.max(1, huskCount) + 0.7;
                husk.moveTo(this.getX() + Math.cos(angle) * 4.0, this.getY(), this.getZ() + Math.sin(angle) * 4.0, 0.0F, 0.0F);
                husk.initSpawnLoadout(sl, sl.getCurrentDifficultyAt(this.blockPosition()).getEffectiveDifficulty(), true);
                sl.addFreshEntity(husk);
            }
        }
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (this.level().isClientSide && !isHiddenInCracks() && this.random.nextInt(3) == 0) {
            this.level().addParticle(ParticleTypes.WITCH,
                    this.getX() + (this.random.nextDouble() - 0.5) * 1.4,
                    this.getY() + 0.4 + this.random.nextDouble() * 2.2,
                    this.getZ() + (this.random.nextDouble() - 0.5) * 1.4,
                    0.0, 0.02, 0.0);
        }
    }

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        this.bossEvent.addPlayer(player);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        this.bossEvent.removePlayer(player);
        PacketDistributor.sendToPlayer(player, S2CVoidWeaverHudPacket.CLEAR);
    }

    @Override
    public boolean shouldDropLoot() {
        return false;
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource damageSource, boolean hitByPlayer) {
        // Loot drops in a dramatic fountain burst during the death finale (spawnDeathFinaleLoot)
    }

    private void spawnDeathFinaleLoot(ServerLevel sl) {
        ItemEntity core = this.spawnAtLocation(new ItemStack(ModItems.HEARTH_CORE.get(), 1), 1.4F);
        if (core != null) {
            core.setDeltaMovement(0.0D, 0.48D, 0.0D);
            core.setGlowingTag(true);
        }
        int shards = 6 + this.random.nextInt(5);
        for (int i = 0; i < shards; i++) {
            double ang = (Math.PI * 2.0 * i) / shards;
            ItemEntity shard = this.spawnAtLocation(new ItemStack(Items.AMETHYST_SHARD, 1), 1.2F);
            if (shard != null) {
                shard.setDeltaMovement(Math.cos(ang) * 0.22D, 0.36D + this.random.nextDouble() * 0.12D, Math.sin(ang) * 0.22D);
            }
        }
        ItemEntity crying = this.spawnAtLocation(new ItemStack(Items.CRYING_OBSIDIAN, 2), 1.2F);
        if (crying != null) {
            crying.setDeltaMovement(0.14D, 0.34D, -0.14D);
        }
        ExperienceOrb.award(sl, this.position().add(0.0D, 1.2D, 0.0D), this.xpReward);
    }

    @Override
    public void die(DamageSource source) {
        if (this.level() instanceof ServerLevel sl) {
            this.boundTargets.clear();
            syncBoundEntityIds(sl);
            clearHudForNearbyPlayers(sl);

            // Clean up any lingering crack portals immediately so victory isn't spoiled by stray spawns
            for (UUID portalId : this.activePortalUuids) {
                Entity e = sl.getEntity(portalId);
                if (e != null) {
                    e.discard();
                }
            }
            this.activePortalUuids.clear();
            this.entityData.set(DATA_OPEN_CRACK_COUNT, 0);
            this.hiddenInCracks = false;
            this.entityData.set(DATA_HIDDEN_IN_CRACKS, false);
            this.setInvisible(false);

            this.bossEvent.setProgress(0.0F);
            this.deathSequenceTicks = 0;
            this.deathFinaleTriggered = false;
            this.entityData.set(DATA_DEATH_TICKS, 1);
            setActionState(ActionState.DYING, VoidWeaverPhaseLogic.DEATH_SEQUENCE_DURATION_TICKS);

            sl.playSound(null, this.blockPosition(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.HOSTILE, 1.5f, 0.55f);
            sl.playSound(null, this.blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.HOSTILE, 1.4f, 0.65f);
            broadcastDramaPulse(sl, 1.35F, 22, 0x48C280FF, 12);

            UmbralChronicleHooks.recordEnemyDefeat(sl, source, "hearthling:void_weaver");
            VoidPalaceSavedData.get(sl.getServer()).scheduleDissolveNear(
                    sl.getServer(),
                    sl.dimension().location().toString(),
                    this.blockPosition(),
                    sl.getGameTime() + 1200L
            );
        }
        super.die(source);
    }

    @Override
    protected void tickDeath() {
        this.deathSequenceTicks++;
        this.deathTime = Math.min(20, this.deathSequenceTicks / 4);
        this.setDeltaMovement(0.0D, 0.032D, 0.0D);

        if (this.level() instanceof ServerLevel sl) {
            this.entityData.set(DATA_DEATH_TICKS, this.deathSequenceTicks);
            setActionState(ActionState.DYING, Math.max(0, VoidWeaverPhaseLogic.DEATH_SEQUENCE_DURATION_TICKS - this.deathSequenceTicks));
            this.setPos(this.getX(), this.getY() + 0.032D, this.getZ());

            if (this.deathSequenceTicks % 5 == 0) {
                double ox = (this.random.nextDouble() - 0.5D) * 2.4D;
                double oy = this.random.nextDouble() * 2.8D;
                double oz = (this.random.nextDouble() - 0.5D) * 2.4D;
                sl.sendParticles(ParticleTypes.EXPLOSION, this.getX() + ox, this.getY() + oy, this.getZ() + oz, 1, 0.0, 0.0, 0.0, 0.0);
                sl.sendParticles(ParticleTypes.END_ROD, this.getX(), this.getY() + 1.8D, this.getZ(), 10, 1.1, 1.3, 1.1, 0.09);
                sl.sendParticles(ParticleTypes.REVERSE_PORTAL, this.getX(), this.getY() + 1.8D, this.getZ(), 12, 1.2, 1.2, 1.2, 0.14);
                float pitch = 0.7F + (this.deathSequenceTicks / (float) VoidWeaverPhaseLogic.DEATH_SEQUENCE_DURATION_TICKS) * 1.1F;
                sl.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.HOSTILE, 1.2f, pitch);
            }

            if (this.deathSequenceTicks == 28 || this.deathSequenceTicks == 52 || this.deathSequenceTicks == 70) {
                spawnVisualLightning(sl, this.getX(), this.getY(), this.getZ());
                sl.sendParticles(ParticleTypes.SONIC_BOOM, this.getX(), this.getY() + 1.8D, this.getZ(), 1, 0.0, 0.0, 0.0, 0.0);
                broadcastDramaPulse(sl, 1.15F, 12, 0x3CE0B0FF, 8);
            }

            if (this.deathSequenceTicks >= VoidWeaverPhaseLogic.DEATH_SEQUENCE_DURATION_TICKS && !this.deathFinaleTriggered) {
                this.deathFinaleTriggered = true;
                this.bossEvent.setVisible(false);

                sl.playSound(null, this.blockPosition(), SoundEvents.WITHER_DEATH, SoundSource.HOSTILE, 1.5f, 0.85f);
                sl.playSound(null, this.blockPosition(), SoundEvents.ENDER_DRAGON_DEATH, SoundSource.HOSTILE, 1.25f, 0.9f);
                sl.playSound(null, this.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0f, 1.0f);

                sl.sendParticles(ParticleTypes.EXPLOSION_EMITTER, this.getX(), this.getY() + 1.8D, this.getZ(), 3, 0.8, 0.8, 0.8, 0.0);
                sl.sendParticles(ParticleTypes.FLASH, this.getX(), this.getY() + 1.8D, this.getZ(), 2, 0.0, 0.0, 0.0, 0.0);
                sl.sendParticles(ParticleTypes.END_ROD, this.getX(), this.getY() + 1.8D, this.getZ(), 90, 2.5, 2.5, 2.5, 0.28);
                sl.sendParticles(ParticleTypes.WITCH, this.getX(), this.getY() + 1.8D, this.getZ(), 60, 2.2, 2.2, 2.2, 0.22);
                sl.sendParticles(ParticleTypes.FIREWORK, this.getX(), this.getY() + 1.8D, this.getZ(), 42, 1.8, 1.8, 1.8, 0.30);

                broadcastDramaPulse(sl, 2.2F, 28, 0x6EC8B4FF, 24);
                for (ServerPlayer sp : sl.getEntitiesOfClass(ServerPlayer.class, this.getBoundingBox().inflate(48.0D))) {
                    sp.displayClientMessage(Component.translatable("msg.hearthling.void_weaver_defeated")
                            .withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD), false);
                }

                spawnDeathFinaleLoot(sl);
                this.remove(Entity.RemovalReason.KILLED);
            }
        } else if (this.deathSequenceTicks >= VoidWeaverPhaseLogic.DEATH_SEQUENCE_DURATION_TICKS) {
            this.remove(Entity.RemovalReason.KILLED);
        }
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Activated", activated);
        tag.putBoolean("Wave65", wave65Done);
        tag.putBoolean("Wave30", wave30Done);
        tag.putInt("CrackMask", completedCrackMask);
        tag.putBoolean("HiddenInCracks", hiddenInCracks);
        tag.putBoolean("PendingNova", pendingCrystalNovaOnReturn);
        tag.putInt("SiphonCd", siphonCooldown);
        tag.putInt("BindCd", weaveBindCooldown);
        tag.putInt("LanceCd", silkLanceCooldown);
        tag.putInt("StepCd", voidStepCooldown);
        tag.putInt("AwakenTicks", awakenTicksRemaining);
        tag.putInt("TransitionTicks", transitionTicksRemaining);
        tag.putInt("AnnouncedPhase", announcedPhase.ordinal());
        tag.putInt("DeathSeqTicks", deathSequenceTicks);
        tag.putBoolean("DeathFinaleDone", deathFinaleTriggered);
        tag.putBoolean("ConfigScaled", configScaled);
        if (anchorPos != null) {
            tag.putLong("AnchorPos", anchorPos.asLong());
        }
        ListTag portalList = new ListTag();
        for (UUID id : activePortalUuids) {
            portalList.add(StringTag.valueOf(id.toString()));
        }
        tag.put("ActivePortals", portalList);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.activated = tag.getBoolean("Activated");
        this.wave65Done = tag.getBoolean("Wave65");
        this.wave30Done = tag.getBoolean("Wave30");
        this.completedCrackMask = tag.getInt("CrackMask");
        this.hiddenInCracks = tag.getBoolean("HiddenInCracks");
        this.pendingCrystalNovaOnReturn = tag.getBoolean("PendingNova");
        this.siphonCooldown = Math.max(0, tag.getInt("SiphonCd"));
        this.weaveBindCooldown = Math.max(0, tag.getInt("BindCd"));
        this.silkLanceCooldown = Math.max(0, tag.getInt("LanceCd"));
        this.voidStepCooldown = Math.max(0, tag.getInt("StepCd"));
        this.awakenTicksRemaining = Math.max(0, tag.getInt("AwakenTicks"));
        this.transitionTicksRemaining = Math.max(0, tag.getInt("TransitionTicks"));
        int annIdx = tag.getInt("AnnouncedPhase");
        Phase[] phaseVals = Phase.values();
        this.announcedPhase = (annIdx >= 0 && annIdx < phaseVals.length) ? phaseVals[annIdx] : Phase.WAITING;
        this.deathSequenceTicks = Math.max(0, tag.getInt("DeathSeqTicks"));
        this.deathFinaleTriggered = tag.getBoolean("DeathFinaleDone");
        this.configScaled = tag.getBoolean("ConfigScaled");
        if (tag.contains("AnchorPos")) {
            this.anchorPos = BlockPos.of(tag.getLong("AnchorPos"));
        }
        this.activePortalUuids.clear();
        if (tag.contains("ActivePortals", Tag.TAG_LIST)) {
            ListTag portalList = tag.getList("ActivePortals", Tag.TAG_STRING);
            for (int i = 0; i < portalList.size(); i++) {
                try {
                    this.activePortalUuids.add(UUID.fromString(portalList.getString(i)));
                } catch (IllegalArgumentException ignored) {
                }
            }
        }
        this.entityData.set(DATA_HIDDEN_IN_CRACKS, this.hiddenInCracks);
        this.entityData.set(DATA_OPEN_CRACK_COUNT, this.activePortalUuids.size());
        this.entityData.set(DATA_AWAKEN_TICKS, this.awakenTicksRemaining);
        this.entityData.set(DATA_TRANSITION_TICKS, this.transitionTicksRemaining);
        this.entityData.set(DATA_DEATH_TICKS, this.deathSequenceTicks);
        this.setInvisible(this.hiddenInCracks);
        this.setInvulnerable(this.hiddenInCracks);
        this.bossEvent.setVisible(this.activated && !this.deathFinaleTriggered);
        float hpRatio = this.getHealth() / Math.max(1.0F, this.getMaxHealth());
        this.entityData.set(DATA_PHASE, VoidWeaverPhaseLogic.resolvePhase(this.activated, hpRatio).ordinal());
        updateBossBarName();
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.ENDERMAN_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.BLAZE_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.WITHER_DEATH;
    }
}

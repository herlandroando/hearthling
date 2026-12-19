package com.greenmine.hearthling.entity.enemy;

import com.greenmine.hearthling.block.CrackedRiftStoneBlock;
import com.greenmine.hearthling.block.entity.CrackedRiftStoneBlockEntity;
import com.greenmine.hearthling.config.EarthlingServerConfig;
import com.greenmine.hearthling.entity.EarthlingEntity;
import com.greenmine.hearthling.entity.EarthlingMood;
import com.greenmine.hearthling.entity.boss.VoidWeaverEntity;
import com.greenmine.hearthling.entity.enemy.EclipseWardenLogic.ActionState;
import com.greenmine.hearthling.entity.enemy.EclipseWardenLogic.WardenSkill;
import com.greenmine.hearthling.registry.ModBlocks;
import com.greenmine.hearthling.registry.ModEntities;
import com.greenmine.hearthling.registry.ModItems;
import com.greenmine.hearthling.settlement.VoidPalaceSavedData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

/**
 * Tier 3 Mini-Boss: Towering armored eclipse knight wielding a rune-carved Void Halberd.
 * Combats players & Guard Earthlings with:
 * - Rift Slam: fractures stone into Cracked Rift Stone with a countdown to close & erupts destructible Amethyst Crystals
 * - Halberd Seismic Cleave: telegraphed wide frontal sweep with heavy knockback
 * - Crescent Ring Shard Volley: aimed spread of Exploded Amethyst Shards from its floating halo
 * - Shadow Veil: darkness & morale suppression aura
 * - Phase 2 Eclipse Overdrive (<50% HP) & Crystal Resonance Stagger counterplay
 */
public final class EclipseWardenEntity extends Monster {
    private static final EntityDataAccessor<Boolean> DATA_VEIL_ACTIVE =
            SynchedEntityData.defineId(EclipseWardenEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_OVERDRIVE =
            SynchedEntityData.defineId(EclipseWardenEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> DATA_ACTION_STATE =
            SynchedEntityData.defineId(EclipseWardenEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_ACTION_TICKS =
            SynchedEntityData.defineId(EclipseWardenEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_COMBAT_STANCE =
            SynchedEntityData.defineId(EclipseWardenEntity.class, EntityDataSerializers.BOOLEAN);

    private final ServerBossEvent bossEvent = new ServerBossEvent(
            this.getDisplayName(),
            BossEvent.BossBarColor.PURPLE,
            BossEvent.BossBarOverlay.NOTCHED_6
    );

    private final UmbralWallSiegeController wallSiegeController = new UmbralWallSiegeController(this, 3, 2.0F);
    private int veilTicksRemaining = 0;
    private int veilCooldownTicks = 80;
    private int riftSlamCooldownTicks = 60;
    private int cleaveCooldownTicks = 40;
    private int volleyCooldownTicks = 70;
    private boolean overdriveActive = false;
    private boolean configScaled = false;

    private UUID activeWaveId;
    private int activeWaveRemainingCrystals = 0;
    private int activeWaveTotalCrystals = 0;
    private int activeWaveDisarmedCrystals = 0;

    public EclipseWardenEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 65;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, EclipseWardenLogic.WARDEN_MAX_HEALTH)
                .add(Attributes.ARMOR, EclipseWardenLogic.WARDEN_ARMOR)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.80D)
                .add(Attributes.ATTACK_DAMAGE, EclipseWardenLogic.WARDEN_BASE_MELEE_DAMAGE)
                .add(Attributes.MOVEMENT_SPEED, 0.25D)
                .add(Attributes.FOLLOW_RANGE, 32.0D);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_VEIL_ACTIVE, false);
        builder.define(DATA_OVERDRIVE, false);
        builder.define(DATA_ACTION_STATE, ActionState.IDLE.ordinal());
        builder.define(DATA_ACTION_TICKS, 0);
        builder.define(DATA_COMBAT_STANCE, false);
    }

    public boolean isCombatStanceActive() {
        return this.entityData.get(DATA_COMBAT_STANCE);
    }

    private void setCombatStanceActive(boolean active) {
        if (this.entityData.get(DATA_COMBAT_STANCE) != active) {
            this.entityData.set(DATA_COMBAT_STANCE, active);
        }
    }

    public boolean isShadowVeilActive() {
        return this.entityData.get(DATA_VEIL_ACTIVE);
    }

    public boolean isOverdriveActive() {
        return this.entityData.get(DATA_OVERDRIVE);
    }

    public ActionState getActionState() {
        int idx = this.entityData.get(DATA_ACTION_STATE);
        ActionState[] vals = ActionState.values();
        return (idx >= 0 && idx < vals.length) ? vals[idx] : ActionState.IDLE;
    }

    public int getActionTicks() {
        return this.entityData.get(DATA_ACTION_TICKS);
    }

    private void setActionState(ActionState state, int ticks) {
        this.entityData.set(DATA_ACTION_STATE, state.ordinal());
        this.entityData.set(DATA_ACTION_TICKS, ticks);
    }

    /**
     * Allows automated visual verification harnesses to pose the Warden in a specific action frame.
     */
    public void forceActionStateForVerifier(ActionState state, int ticks, boolean combatStance) {
        setActionState(state, ticks);
        setCombatStanceActive(combatStance);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new WardenCombatGoal(this));
        this.goalSelector.addGoal(2, new WaterAvoidingRandomStrollGoal(this, 0.8D));
        this.goalSelector.addGoal(3, new LookAtPlayerGoal(this, Player.class, 10.0F));
        this.goalSelector.addGoal(4, new RandomLookAroundGoal(this));

        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
        this.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, EarthlingEntity.class, true));
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        float effective = getActionState() == ActionState.STAGGERED
                ? amount * EclipseWardenLogic.WARDEN_STAGGER_DAMAGE_MULT
                : amount;
        boolean damaged = super.hurt(source, effective);
        if (damaged && this.level() instanceof ServerLevel sl) {
            wallSiegeController.onHurt(sl);
        }
        return damaged;
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        float hpRatio = this.getHealth() / Math.max(1.0F, this.getMaxHealth());
        this.bossEvent.setProgress(hpRatio);

        if (!(this.level() instanceof ServerLevel sl)) return;
        wallSiegeController.tick(sl);

        if (!this.configScaled) {
            this.configScaled = true;
            UmbralMobBalanceHelper.applyConfigAttributeMultipliers(this, true);
        }

        if (!this.overdriveActive && hpRatio <= EclipseWardenLogic.WARDEN_OVERDRIVE_THRESHOLD) {
            triggerOverdrive(sl);
        }

        if (riftSlamCooldownTicks > 0) riftSlamCooldownTicks--;
        if (cleaveCooldownTicks > 0) cleaveCooldownTicks--;
        if (volleyCooldownTicks > 0) volleyCooldownTicks--;

        if (veilTicksRemaining > 0) {
            veilTicksRemaining--;
            if (veilTicksRemaining == 0) {
                this.entityData.set(DATA_VEIL_ACTIVE, false);
            } else if (veilTicksRemaining % 20 == 0) {
                applyShadowVeilPulse(sl);
            }
        } else if (veilCooldownTicks > 0) {
            veilCooldownTicks--;
        }
    }

    private void triggerOverdrive(ServerLevel sl) {
        this.overdriveActive = true;
        this.entityData.set(DATA_OVERDRIVE, true);
        this.bossEvent.setColor(BossEvent.BossBarColor.RED);
        this.bossEvent.setName(Component.translatable("entity.hearthling.eclipse_warden.overdrive"));
        this.riftSlamCooldownTicks = Math.min(this.riftSlamCooldownTicks, 20);
        this.volleyCooldownTicks = Math.min(this.volleyCooldownTicks, 15);

        sl.playSound(null, this.blockPosition(), SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 0.95F, 0.85F);
        sl.sendParticles(ParticleTypes.WITCH, this.getX(), this.getY() + 1.5, this.getZ(), 42, 1.5, 1.0, 1.5, 0.10);
        sl.sendParticles(ParticleTypes.END_ROD, this.getX(), this.getY() + 1.6, this.getZ(), 24, 1.2, 0.9, 1.2, 0.08);
    }

    private int scaleCooldown(int baseTicks) {
        return overdriveActive ? Math.max(20, (baseTicks * 3) / 4) : baseTicks;
    }

    public void activateShadowVeil(ServerLevel sl) {
        this.veilTicksRemaining = UmbralEnemyLogic.WARDEN_VEIL_DURATION_TICKS;
        this.veilCooldownTicks = scaleCooldown(UmbralEnemyLogic.WARDEN_VEIL_COOLDOWN_TICKS);
        this.entityData.set(DATA_VEIL_ACTIVE, true);
        sl.playSound(null, this.blockPosition(), SoundEvents.EVOKER_CAST_SPELL, SoundSource.HOSTILE, 1.2f, 0.65f);
        sl.sendParticles(ParticleTypes.WITCH, this.getX(), this.getY() + 1.4, this.getZ(),
                26, 1.4, 0.8, 1.4, 0.06);
        applyShadowVeilPulse(sl);
    }

    private void applyShadowVeilPulse(ServerLevel sl) {
        AABB veilBox = this.getBoundingBox().inflate(UmbralEnemyLogic.WARDEN_VEIL_RADIUS, 6.0D, UmbralEnemyLogic.WARDEN_VEIL_RADIUS);
        List<ServerPlayer> players = sl.getEntitiesOfClass(ServerPlayer.class, veilBox, LivingEntity::isAlive);
        for (ServerPlayer sp : players) {
            if (UmbralEnemyLogic.isInsideShadowVeil(this.blockPosition(), sp.blockPosition(), UmbralEnemyLogic.WARDEN_VEIL_RADIUS)) {
                sp.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 60, 0, false, true, true));
            }
        }
        List<EarthlingEntity> earthlings = sl.getEntitiesOfClass(EarthlingEntity.class, veilBox, LivingEntity::isAlive);
        for (EarthlingEntity e : earthlings) {
            if (UmbralEnemyLogic.isInsideShadowVeil(this.blockPosition(), e.blockPosition(), UmbralEnemyLogic.WARDEN_VEIL_RADIUS)) {
                e.setMood(EarthlingMood.applyActionDrain(e.getMood(), 3.0F));
            }
        }
        sl.sendParticles(ParticleTypes.SMOKE, this.getX(), this.getY() + 0.6, this.getZ(),
                10, 3.2, 0.3, 3.2, 0.01);
    }

    /**
     * Executes Rift Slam: cracks nearby natural ground blocks into {@link CrackedRiftStoneBlock}
     * with a countdown to close, and erupts destructible {@link AmethystCrystalEntity} spires.
     */
    public int executeRiftSlam(ServerLevel sl) {
        this.riftSlamCooldownTicks = scaleCooldown(210);
        int duration = overdriveActive
                ? EclipseWardenLogic.RIFT_DURATION_OVERDRIVE_TICKS
                : EclipseWardenLogic.RIFT_DURATION_NORMAL_TICKS;

        Vec3 forward = Vec3.directionFromRotation(0.0F, this.getYRot());
        BlockPos impactCenter = BlockPos.containing(
                this.getX() + forward.x * 2.2D,
                this.getY() - 0.5D,
                this.getZ() + forward.z * 2.2D
        );

        List<BlockPos> offsets = EclipseWardenLogic.planFissureOffsets(overdriveActive);
        List<BlockPos> crackedPositions = new ArrayList<>();

        for (BlockPos off : offsets) {
            BlockPos candidate = findGroundSurfaceNear(sl, impactCenter.offset(off.getX(), 0, off.getZ()));
            if (candidate == null) continue;
            BlockState oldState = sl.getBlockState(candidate);
            boolean hasBe = sl.getBlockEntity(candidate) != null;
            if (!EclipseWardenLogic.isCrackableGroundBlock(oldState, hasBe)) continue;

            sl.setBlock(candidate, ModBlocks.CRACKED_RIFT_STONE.get().defaultBlockState().setValue(CrackedRiftStoneBlock.STAGE, 0), Block.UPDATE_ALL);
            if (sl.getBlockEntity(candidate) instanceof CrackedRiftStoneBlockEntity riftBe) {
                riftBe.initializeRift(oldState, duration, this.getUUID());
            }
            sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, oldState),
                    candidate.getX() + 0.5, candidate.getY() + 1.05, candidate.getZ() + 0.5,
                    10, 0.3, 0.15, 0.3, 0.08);
            crackedPositions.add(candidate);
        }

        UUID waveId = UUID.randomUUID();
        int spawnedCrystals = 0;
        if (!crackedPositions.isEmpty()) {
            List<Integer> crystalIndices = EclipseWardenLogic.selectCrystalIndices(crackedPositions.size(), overdriveActive);
            for (int idx : crystalIndices) {
                BlockPos basePos = crackedPositions.get(idx);
                BlockPos crystalPos = basePos.above();
                if (!sl.getBlockState(crystalPos).isAir() || !sl.getBlockState(crystalPos.above()).isAir()) {
                    continue;
                }
                AmethystCrystalEntity crystal = ModEntities.AMETHYST_CRYSTAL.get().create(sl);
                if (crystal != null) {
                    crystal.moveTo(crystalPos.getX() + 0.5D, crystalPos.getY(), crystalPos.getZ() + 0.5D,
                            this.random.nextFloat() * 360.0F, 0.0F);
                    crystal.initializeCrystal(this.getUUID(), waveId, basePos, duration);
                    sl.addFreshEntity(crystal);
                    spawnedCrystals++;
                }
            }
        }

        this.activeWaveId = spawnedCrystals > 0 ? waveId : null;
        this.activeWaveTotalCrystals = spawnedCrystals;
        this.activeWaveRemainingCrystals = spawnedCrystals;
        this.activeWaveDisarmedCrystals = 0;

        sl.playSound(null, impactCenter, SoundEvents.ANVIL_LAND, SoundSource.HOSTILE, 0.90F, 0.60F);
        sl.playSound(null, impactCenter, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.HOSTILE, 1.15F, 0.70F);
        sl.sendParticles(ParticleTypes.WITCH, impactCenter.getX() + 0.5, impactCenter.getY() + 1.2, impactCenter.getZ() + 0.5,
                28, 1.8, 0.35, 1.8, 0.08);

        return spawnedCrystals;
    }

    private static BlockPos findGroundSurfaceNear(ServerLevel sl, BlockPos approx) {
        for (int dy = 2; dy >= -2; dy--) {
            BlockPos p = approx.offset(0, dy, 0);
            if (!sl.getBlockState(p).isAir() && sl.getBlockState(p.above()).isAir()) {
                return p;
            }
        }
        return null;
    }

    private void executeSeismicCleave(ServerLevel sl) {
        this.cleaveCooldownTicks = scaleCooldown(95);

        Vec3 look = Vec3.directionFromRotation(0.0F, this.getYRot()).normalize();
        AABB box = this.getBoundingBox().inflate(EclipseWardenLogic.CLEAVE_RANGE, 2.0D, EclipseWardenLogic.CLEAVE_RANGE);
        List<LivingEntity> candidates = sl.getEntitiesOfClass(LivingEntity.class, box, LivingEntity::isAlive);
        for (LivingEntity target : candidates) {
            if (isUmbralAlly(target)) continue;
            Vec3 toTarget = target.position().subtract(this.position());
            double horizDistSq = toTarget.x * toTarget.x + toTarget.z * toTarget.z;
            if (horizDistSq > EclipseWardenLogic.CLEAVE_RANGE * EclipseWardenLogic.CLEAVE_RANGE) continue;
            Vec3 dir = new Vec3(toTarget.x, 0.0D, toTarget.z);
            double dot = dir.lengthSqr() < 1.0E-5D ? 1.0D : dir.normalize().dot(look);
            if (dot >= 0.15D || horizDistSq <= 2.2D * 2.2D) {
                target.hurt(this.damageSources().mobAttack(this),
                        UmbralMobBalanceHelper.scaleDamage(EclipseWardenLogic.CLEAVE_DAMAGE));
                Vec3 push = dir.lengthSqr() > 1.0E-5D ? dir.normalize() : look;
                target.push(push.x * 1.15D, 0.36D, push.z * 1.15D);
                target.hurtMarked = true;
            }
        }

        sl.playSound(null, this.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.HOSTILE, 1.35F, 0.58F);
        sl.playSound(null, this.blockPosition(), SoundEvents.IRON_GOLEM_ATTACK, SoundSource.HOSTILE, 0.90F, 0.65F);
        sl.playSound(null, this.blockPosition(), SoundEvents.DEEPSLATE_BREAK, SoundSource.HOSTILE, 0.95F, 0.72F);
        for (int i = -4; i <= 4; i++) {
            double angle = Math.toRadians(this.getYRot() + 90.0F + i * 16.0F);
            double px = this.getX() + Math.cos(angle) * 2.8D;
            double pz = this.getZ() + Math.sin(angle) * 2.8D;
            sl.sendParticles(ParticleTypes.WITCH, px, this.getY() + 1.05, pz, 2, 0.12, 0.12, 0.12, 0.03);
            sl.sendParticles(ParticleTypes.SMOKE, px, this.getY() + 0.55, pz, 1, 0.15, 0.08, 0.15, 0.01);
        }
    }

    private void executeMeleeComboHit(ServerLevel sl, LivingEntity target, int comboStep) {
        Vec3 look = Vec3.directionFromRotation(0.0F, this.getYRot()).normalize();
        double reach = (comboStep == 2) ? 3.8D : 3.4D;
        double minDot = (comboStep == 2) ? 0.55D : 0.25D;

        AABB box = this.getBoundingBox().inflate(reach, 1.8D, reach);
        List<LivingEntity> candidates = sl.getEntitiesOfClass(LivingEntity.class, box, LivingEntity::isAlive);
        for (LivingEntity candidate : candidates) {
            if (isUmbralAlly(candidate)) continue;
            if (comboStep == 2 && candidate != target && this.distanceToSqr(candidate) > 3.8D * 3.8D) continue;
            Vec3 to = candidate.position().subtract(this.position());
            double hDistSq = to.x * to.x + to.z * to.z;
            if (hDistSq > reach * reach) continue;
            Vec3 dir = new Vec3(to.x, 0.0D, to.z);
            double dot = dir.lengthSqr() < 1.0E-5D ? 1.0D : dir.normalize().dot(look);
            if (dot >= minDot || hDistSq <= 1.8D * 1.8D) {
                float dmg = UmbralMobBalanceHelper.scaleDamage((float) EclipseWardenLogic.WARDEN_BASE_MELEE_DAMAGE);
                if (comboStep == 2) {
                    dmg *= 1.08F; // focused spearhead thrust bonus
                }
                candidate.hurt(this.damageSources().mobAttack(this), dmg);
                Vec3 push = dir.lengthSqr() > 1.0E-5D ? dir.normalize() : look;
                if (comboStep == 0) {
                    // Horizontal R->L sweep knockback
                    candidate.push(push.x * 0.55D + look.z * 0.28D, 0.16D, push.z * 0.55D - look.x * 0.28D);
                } else if (comboStep == 1) {
                    // Backhand L->R knockback
                    candidate.push(push.x * 0.55D - look.z * 0.28D, 0.20D, push.z * 0.55D + look.x * 0.28D);
                } else {
                    // Piercing forward thrust knockback
                    candidate.push(push.x * 0.85D, 0.14D, push.z * 0.85D);
                }
                candidate.hurtMarked = true;
            }
        }

        if (comboStep == 2) {
            sl.playSound(null, this.blockPosition(), SoundEvents.TRIDENT_THROW.value(), SoundSource.HOSTILE, 0.95F, 0.72F);
            sl.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.HOSTILE, 0.65F, 0.82F);
            Vec3 tip = this.position().add(look.scale(2.5D)).add(0.0D, 1.35D, 0.0D);
            sl.sendParticles(ParticleTypes.END_ROD, tip.x, tip.y, tip.z, 8, 0.18, 0.12, 0.18, 0.04);
        } else {
            float pitch = (comboStep == 0) ? 0.68F : 0.78F;
            sl.playSound(null, this.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.HOSTILE, 1.05F, pitch);
            sl.playSound(null, this.blockPosition(), SoundEvents.IRON_GOLEM_ATTACK, SoundSource.HOSTILE, 0.65F, pitch + 0.05F);
            Vec3 arc = this.position().add(look.scale(2.2D)).add(0.0D, 1.25D, 0.0D);
            sl.sendParticles(ParticleTypes.WITCH, arc.x, arc.y, arc.z, 6, 0.45, 0.15, 0.45, 0.02);
        }
    }

    private void executeShardVolley(ServerLevel sl, LivingEntity target) {
        this.volleyCooldownTicks = scaleCooldown(130);
        int count = overdriveActive ? 5 : 3;
        float spread = overdriveActive ? 0.52F : 0.36F;
        double spawnY = this.getY() + 2.2D;
        double dx = target.getX() - this.getX();
        double dy = (target.getY() + target.getBbHeight() * 0.5D) - spawnY;
        double dz = target.getZ() - this.getZ();

        List<double[]> velocities = EclipseWardenLogic.computeFanVolleyVelocities(dx, dy, dz, count, spread, 1.05D);
        float shardDmg = UmbralMobBalanceHelper.scaleDamage(EclipseWardenLogic.SHARD_VOLLEY_DAMAGE);
        for (double[] v : velocities) {
            ExplodedAmethystShardEntity shard = new ExplodedAmethystShardEntity(sl, this, shardDmg, 0.0D);
            shard.setPos(this.getX(), spawnY, this.getZ());
            shard.setDeltaMovement(v[0], v[1], v[2]);
            sl.addFreshEntity(shard);
        }

        sl.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.HOSTILE, 1.2F, 0.65F);
        sl.sendParticles(ParticleTypes.END_ROD, this.getX(), spawnY, this.getZ(), 14, 0.45, 0.25, 0.45, 0.04);
    }

    public void onCrystalDisarmed(UUID waveId) {
        if (waveId == null || !waveId.equals(this.activeWaveId)) return;
        this.activeWaveRemainingCrystals = Math.max(0, this.activeWaveRemainingCrystals - 1);
        this.activeWaveDisarmedCrystals++;
        if (this.activeWaveRemainingCrystals == 0
                && this.activeWaveDisarmedCrystals >= this.activeWaveTotalCrystals
                && this.activeWaveTotalCrystals > 0
                && this.level() instanceof ServerLevel sl) {
            this.activeWaveId = null;
            enterStaggeredState(sl);
        }
    }

    public void onCrystalDetonated(UUID waveId) {
        if (waveId == null || !waveId.equals(this.activeWaveId)) return;
        this.activeWaveRemainingCrystals = Math.max(0, this.activeWaveRemainingCrystals - 1);
        if (this.activeWaveRemainingCrystals == 0) {
            this.activeWaveId = null;
        }
    }

    private void enterStaggeredState(ServerLevel sl) {
        setActionState(ActionState.STAGGERED, EclipseWardenLogic.WARDEN_STAGGER_TICKS);
        this.getNavigation().stop();
        this.hurt(this.damageSources().magic(), EclipseWardenLogic.WARDEN_STAGGER_RESONANCE_DAMAGE);
        sl.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.HOSTILE, 1.3F, 0.60F);
        sl.playSound(null, this.blockPosition(), SoundEvents.IRON_GOLEM_HURT, SoundSource.HOSTILE, 1.1F, 0.70F);
        sl.sendParticles(ParticleTypes.END_ROD, this.getX(), this.getY() + 1.4, this.getZ(), 28, 0.7, 0.6, 0.7, 0.08);
    }

    private boolean isUmbralAlly(Entity target) {
        return target == this
                || target instanceof EclipseWardenEntity
                || target instanceof UmbralWispEntity
                || target instanceof HollowHuskEntity
                || target instanceof VoidWeaverEntity
                || target instanceof AmethystCrystalEntity;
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
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource damageSource, boolean hitByPlayer) {
        super.dropCustomDeathLoot(level, damageSource, hitByPlayer);
        this.spawnAtLocation(new ItemStack(ModItems.ECLIPSE_SIGIL.get(), 1));
        this.spawnAtLocation(new ItemStack(Items.AMETHYST_SHARD, 3 + this.random.nextInt(4)));

        int looting = getLootingLevel(level, damageSource);
        double baseChance = EarthlingServerConfig.getEclipseWardenHalberdFragmentDropChance();
        if (EclipseWardenLogic.shouldDropHalberdFragment(baseChance, looting, this.random.nextDouble())) {
            this.spawnAtLocation(new ItemStack(ModItems.ECLIPSE_HALBERD_FRAGMENT.get(), 1));
        }
    }

    private static int getLootingLevel(ServerLevel level, DamageSource source) {
        ItemStack weapon = source.getWeaponItem();
        if (weapon == null || weapon.isEmpty()) {
            return 0;
        }
        return EnchantmentHelper.getItemEnchantmentLevel(
                level.registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(Enchantments.LOOTING),
                weapon
        );
    }

    @Override
    public void die(DamageSource source) {
        if (this.level() instanceof ServerLevel sl) {
            wallSiegeController.releaseAndCleanup(sl);
            UmbralChronicleHooks.recordEnemyDefeat(sl, source, "hearthling:eclipse_warden");
            UmbralChronicleHooks.recordSigilPickupOrDrop(sl, source, 1);
            VoidPalaceSavedData.get(sl.getServer()).scheduleDissolveNear(
                    sl.getServer(), sl.dimension().location().toString(), this.blockPosition(), sl.getGameTime() + 1200L);
        }
        super.die(source);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("VeilTicks", veilTicksRemaining);
        tag.putInt("VeilCooldown", veilCooldownTicks);
        tag.putInt("RiftSlamCd", riftSlamCooldownTicks);
        tag.putInt("CleaveCd", cleaveCooldownTicks);
        tag.putInt("VolleyCd", volleyCooldownTicks);
        tag.putBoolean("Overdrive", overdriveActive);
        tag.putBoolean("ConfigScaled", configScaled);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.veilTicksRemaining = Math.max(0, tag.getInt("VeilTicks"));
        this.veilCooldownTicks = Math.max(0, tag.getInt("VeilCooldown"));
        this.riftSlamCooldownTicks = Math.max(0, tag.getInt("RiftSlamCd"));
        this.cleaveCooldownTicks = Math.max(0, tag.getInt("CleaveCd"));
        this.volleyCooldownTicks = Math.max(0, tag.getInt("VolleyCd"));
        this.overdriveActive = tag.getBoolean("Overdrive");
        this.configScaled = tag.getBoolean("ConfigScaled");

        this.entityData.set(DATA_VEIL_ACTIVE, this.veilTicksRemaining > 0);
        this.entityData.set(DATA_OVERDRIVE, this.overdriveActive);
        this.bossEvent.setColor(this.overdriveActive ? BossEvent.BossBarColor.RED : BossEvent.BossBarColor.PURPLE);
        this.bossEvent.setName(this.overdriveActive
                ? Component.translatable("entity.hearthling.eclipse_warden.overdrive")
                : this.getDisplayName());
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.WITHER_SKELETON_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.IRON_GOLEM_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.WITHER_SKELETON_DEATH;
    }

    private static final class WardenCombatGoal extends Goal {
        private final EclipseWardenEntity warden;
        private int meleeCooldown = 0;
        private int meleeComboStep = 0;
        private boolean strikeImpactFired = false;

        WardenCombatGoal(EclipseWardenEntity warden) {
            this.warden = warden;
            this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            if (warden.getActionState() != ActionState.IDLE) return true;
            LivingEntity target = warden.getTarget();
            return target != null && target.isAlive();
        }

        @Override
        public boolean canContinueToUse() {
            if (warden.getActionState() != ActionState.IDLE) return true;
            LivingEntity target = warden.getTarget();
            return target != null && target.isAlive() && warden.distanceToSqr(target) <= 36.0D * 36.0D;
        }

        @Override
        public void start() {
            warden.setCombatStanceActive(true);
            strikeImpactFired = false;
        }

        @Override
        public void stop() {
            warden.getNavigation().stop();
            warden.setCombatStanceActive(false);
            strikeImpactFired = false;
            if (warden.level() instanceof ServerLevel sl) {
                warden.wallSiegeController.clearActivePlan(sl);
            }
            if (warden.getActionState() != ActionState.STAGGERED) {
                warden.setActionState(ActionState.IDLE, 0);
            }
        }

        private void transitionTo(ActionState next) {
            warden.setActionState(next, 1);
            strikeImpactFired = false;
        }

        private void applyForwardLunge(double strength) {
            Vec3 look = Vec3.directionFromRotation(0.0F, warden.getYRot()).normalize();
            Vec3 cur = warden.getDeltaMovement();
            warden.setDeltaMovement(cur.x + look.x * strength, cur.y, cur.z + look.z * strength);
            warden.hurtMarked = true;
        }

        @Override
        public void tick() {
            if (!(warden.level() instanceof ServerLevel sl)) return;
            if (meleeCooldown > 0) meleeCooldown--;

            ActionState state = warden.getActionState();
            int ticks = warden.getActionTicks();
            boolean overdrive = warden.isOverdriveActive();
            LivingEntity target = warden.getTarget();
            warden.setCombatStanceActive(target != null && target.isAlive());

            if (state == ActionState.STAGGERED) {
                warden.getNavigation().stop();
                if (ticks <= 1) {
                    warden.setActionState(ActionState.IDLE, 0);
                } else {
                    warden.setActionState(ActionState.STAGGERED, ticks - 1);
                }
                return;
            }

            if (state != ActionState.IDLE) {
                warden.getNavigation().stop();
                int duration = EclipseWardenLogic.getStateDurationTicks(state, overdrive);
                // Track target smoothly during windup (capped yaw rate so players can sidestep); lock yaw during strike!
                boolean isWindup = state == ActionState.RIFT_SLAM_WINDUP
                        || state == ActionState.CLEAVE_WINDUP
                        || state == ActionState.VOLLEY_WINDUP
                        || state == ActionState.MELEE_SWEEP_WINDUP
                        || state == ActionState.MELEE_BACKHAND_WINDUP
                        || state == ActionState.MELEE_THRUST_WINDUP;
                if (isWindup && target != null && target.isAlive()) {
                    warden.getLookControl().setLookAt(target, 16.0F, 20.0F);
                }

                // Synced hit-frame triggers
                if (EclipseWardenLogic.isStrikeTrailState(state)) {
                    int hitTick = EclipseWardenLogic.getHitFrameTick(state, overdrive);
                    if (!strikeImpactFired && ticks >= hitTick) {
                        strikeImpactFired = true;
                        switch (state) {
                            case RIFT_SLAM_STRIKE -> warden.executeRiftSlam(sl);
                            case CLEAVE_STRIKE -> warden.executeSeismicCleave(sl);
                            case MELEE_SWEEP_STRIKE -> warden.executeMeleeComboHit(sl, target, 0);
                            case MELEE_BACKHAND_STRIKE -> warden.executeMeleeComboHit(sl, target, 1);
                            case MELEE_THRUST_STRIKE -> warden.executeMeleeComboHit(sl, target, 2);
                            default -> {}
                        }
                    }
                }

                if (ticks >= duration) {
                    ActionState next = EclipseWardenLogic.getNextPhase(state);
                    // Side effects on phase transitions
                    if (state == ActionState.VOLLEY_WINDUP && target != null && target.isAlive()) {
                        warden.executeShardVolley(sl, target);
                    } else if (next == ActionState.RIFT_SLAM_STRIKE) {
                        applyForwardLunge(0.18D);
                        sl.playSound(null, warden.blockPosition(), SoundEvents.TRIDENT_THROW.value(), SoundSource.HOSTILE, 0.9F, 0.55F);
                    } else if (next == ActionState.CLEAVE_STRIKE) {
                        applyForwardLunge(0.16D);
                    } else if (next == ActionState.MELEE_THRUST_STRIKE) {
                        applyForwardLunge(0.28D);
                    } else if (next == ActionState.MELEE_SWEEP_STRIKE || next == ActionState.MELEE_BACKHAND_STRIKE) {
                        applyForwardLunge(0.12D);
                    }

                    if (next == ActionState.IDLE) {
                        if (state == ActionState.MELEE_SWEEP_RECOVERY
                                || state == ActionState.MELEE_BACKHAND_RECOVERY
                                || state == ActionState.MELEE_THRUST_RECOVERY) {
                            meleeComboStep = (meleeComboStep + 1) % 3;
                            meleeCooldown = overdrive ? 14 : 20;
                        }
                        warden.setActionState(ActionState.IDLE, 0);
                        strikeImpactFired = false;
                    } else {
                        transitionTo(next);
                    }
                } else {
                    warden.setActionState(state, ticks + 1);
                }
                return;
            }

            if (target == null || !target.isAlive()) {
                warden.getNavigation().stop();
                return;
            }

            warden.getLookControl().setLookAt(target, 30.0F, 30.0F);
            double distSq = warden.distanceToSqr(target);
            boolean hasLos = warden.hasLineOfSight(target);

            WardenSkill skill = EclipseWardenLogic.selectNextSkill(
                    state,
                    true,
                    distSq,
                    hasLos,
                    warden.riftSlamCooldownTicks,
                    warden.cleaveCooldownTicks,
                    warden.volleyCooldownTicks,
                    warden.veilCooldownTicks,
                    warden.isShadowVeilActive(),
                    warden.activeWaveRemainingCrystals > 0
            );

            switch (skill) {
                case RIFT_SLAM -> {
                    transitionTo(ActionState.RIFT_SLAM_WINDUP);
                    sl.playSound(null, warden.blockPosition(), SoundEvents.TRIDENT_THUNDER.value(), SoundSource.HOSTILE, 0.72F, 0.65F);
                    return;
                }
                case SEISMIC_CLEAVE -> {
                    transitionTo(ActionState.CLEAVE_WINDUP);
                    sl.playSound(null, warden.blockPosition(), SoundEvents.IRON_GOLEM_REPAIR, SoundSource.HOSTILE, 0.65F, 0.55F);
                    return;
                }
                case SHARD_VOLLEY -> {
                    transitionTo(ActionState.VOLLEY_WINDUP);
                    return;
                }
                case SHADOW_VEIL -> warden.activateShadowVeil(sl);
                case NONE -> {}
            }

            if (warden.wallSiegeController.trySiegeStep(sl, target, 0)) {
                return;
            }

            double speed = overdrive ? 1.15D : 1.0D;
            warden.getNavigation().moveTo(target, speed);

            if (distSq <= 3.1D * 3.1D && meleeCooldown <= 0 && hasLos) {
                ActionState windup = EclipseWardenLogic.getNextMeleeWindup(meleeComboStep);
                transitionTo(windup);
            }
        }
    }
}

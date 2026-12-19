package com.greenmine.hearthling.entity.enemy;

import com.greenmine.hearthling.block.entity.BrightTorchBlockEntity;
import com.greenmine.hearthling.entity.EarthlingEntity;
import com.greenmine.hearthling.entity.EarthlingMood;
import com.greenmine.hearthling.entity.boss.VoidWeaverEntity;
import com.greenmine.hearthling.entity.enemy.UmbralEnemyLogic.RushState;
import com.greenmine.hearthling.settlement.BrightTorchRecord;
import com.greenmine.hearthling.settlement.PlayerSettlement;
import com.greenmine.hearthling.settlement.SettlementSavedData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomFlyingGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Tier 1 Umbral Enemy: Agile floating shadow spirit that hunts Bright Torches
 * to extinguish Bright Aura, spooks unguarded Earthling workers, fights in melee,
 * and unleashes an Umbral Rush collision-knockback skill on cooldown.
 */
public final class UmbralWispEntity extends Monster {
    private static final EntityDataAccessor<Integer> DATA_RUSH_STATE =
            SynchedEntityData.defineId(UmbralWispEntity.class, EntityDataSerializers.INT);

    private int moodShockTick = 0;
    private int rushCooldownTicks = 40;
    private boolean configScaled = false;

    public UmbralWispEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.moveControl = new FlyingMoveControl(this, 16, true);
        this.xpReward = 6;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, UmbralEnemyLogic.WISP_MAX_HEALTH)
                .add(Attributes.ATTACK_DAMAGE, UmbralEnemyLogic.WISP_MELEE_DAMAGE)
                .add(Attributes.FLYING_SPEED, 0.42D)
                .add(Attributes.MOVEMENT_SPEED, 0.28D)
                .add(Attributes.FOLLOW_RANGE, 28.0D);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_RUSH_STATE, RushState.IDLE.ordinal());
    }

    public RushState getRushState() {
        int idx = this.entityData.get(DATA_RUSH_STATE);
        RushState[] values = RushState.values();
        return (idx >= 0 && idx < values.length) ? values[idx] : RushState.IDLE;
    }

    void setRushState(RushState state) {
        this.entityData.set(DATA_RUSH_STATE, state != null ? state.ordinal() : RushState.IDLE.ordinal());
    }

    public int getRushCooldownTicks() {
        return this.rushCooldownTicks;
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
        this.goalSelector.addGoal(1, new WispRushGoal(this));
        this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.25D, false));
        this.goalSelector.addGoal(3, new WispDrainTorchGoal(this));
        this.goalSelector.addGoal(4, new WaterAvoidingRandomFlyingGoal(this, 0.9D));
        this.goalSelector.addGoal(5, new LookAtPlayerGoal(this, Player.class, 10.0F));

        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
        this.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, EarthlingEntity.class, true));
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (!this.configScaled) {
            this.configScaled = true;
            UmbralMobBalanceHelper.applyConfigAttributeMultipliers(this, true);
        }
        if (this.rushCooldownTicks > 0 && getRushState() == RushState.IDLE) {
            this.rushCooldownTicks--;
        }
    }

    @Override
    public boolean causeFallDamage(float fallDistance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    protected void checkFallDamage(double y, boolean onGround, BlockState state, BlockPos pos) {
        // Floating spirit ignores fall damage
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (!this.level().isClientSide && this.level() instanceof ServerLevel sl) {
            this.moodShockTick++;
            if (this.moodShockTick >= 40) {
                this.moodShockTick = 0;
                List<EarthlingEntity> nearby = sl.getEntitiesOfClass(
                        EarthlingEntity.class,
                        this.getBoundingBox().inflate(6.0D, 3.0D, 6.0D),
                        e -> e.isAlive() && !e.isGuardCapable(sl)
                );
                for (EarthlingEntity worker : nearby) {
                    worker.setMood(EarthlingMood.applyActionDrain(worker.getMood(), UmbralEnemyLogic.WISP_MOOD_SHOCK));
                }
                if (!nearby.isEmpty()) {
                    sl.sendParticles(ParticleTypes.WITCH, this.getX(), this.getY() + 0.6, this.getZ(),
                            4, 0.3, 0.3, 0.3, 0.02);
                }
            }
        } else if (this.level().isClientSide && this.random.nextInt(4) == 0) {
            this.level().addParticle(ParticleTypes.WITCH,
                    this.getX() + (this.random.nextDouble() - 0.5) * 0.4,
                    this.getY() + 0.35 + this.random.nextDouble() * 0.4,
                    this.getZ() + (this.random.nextDouble() - 0.5) * 0.4,
                    0.0, 0.02, 0.0);
        }
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource damageSource, boolean hitByPlayer) {
        super.dropCustomDeathLoot(level, damageSource, hitByPlayer);
        int amethyst = HuskCombatAndUpgradeLogic.computeWispAmethystCount(this.random.nextDouble());
        this.spawnAtLocation(new ItemStack(Items.AMETHYST_SHARD, amethyst));

        int coal = HuskCombatAndUpgradeLogic.computeWispCoalCount(this.random.nextDouble());
        if (coal > 0) {
            this.spawnAtLocation(new ItemStack(Items.COAL, coal));
        }
        if (HuskCombatAndUpgradeLogic.shouldWispDropDust(this.random.nextDouble())) {
            this.spawnAtLocation(new ItemStack(this.random.nextBoolean() ? Items.GLOWSTONE_DUST : Items.REDSTONE, 1));
        }
    }

    @Override
    public void die(DamageSource source) {
        if (this.level() instanceof ServerLevel sl) {
            UmbralChronicleHooks.recordEnemyDefeat(sl, source, "hearthling:umbral_wisp");
        }
        super.die(source);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("RushCooldown", this.rushCooldownTicks);
        tag.putBoolean("ConfigScaled", this.configScaled);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.rushCooldownTicks = Math.max(0, tag.getInt("RushCooldown"));
        this.configScaled = tag.getBoolean("ConfigScaled");
        setRushState(RushState.IDLE);
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.PHANTOM_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.VEX_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.VEX_DEATH;
    }

    private boolean hasCloseCombatTarget() {
        LivingEntity target = this.getTarget();
        return target != null
                && target.isAlive()
                && this.distanceToSqr(target) <= UmbralEnemyLogic.WISP_COMBAT_PRIORITY_DIST_SQ;
    }

    private static boolean isUmbralAlly(LivingEntity entity) {
        return entity instanceof UmbralWispEntity
                || entity instanceof HollowHuskEntity
                || entity instanceof EclipseWardenEntity
                || entity instanceof VoidWeaverEntity;
    }

    private static final class WispRushGoal extends Goal {
        private final UmbralWispEntity wisp;
        private final Set<UUID> hitTargetIds = new HashSet<>();
        private RushState stage = RushState.IDLE;
        private int stageTicks = 0;
        private double dashVx = 0.0D;
        private double dashVy = 0.0D;
        private double dashVz = 0.0D;

        WispRushGoal(UmbralWispEntity wisp) {
            this.wisp = wisp;
            this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity target = wisp.getTarget();
            if (target == null) return false;
            return UmbralEnemyLogic.shouldStartWispRush(
                    wisp.rushCooldownTicks,
                    true,
                    target.isAlive(),
                    wisp.distanceToSqr(target),
                    wisp.hasLineOfSight(target)
            );
        }

        @Override
        public boolean canContinueToUse() {
            return stage != RushState.IDLE && wisp.isAlive();
        }

        @Override
        public void start() {
            this.hitTargetIds.clear();
            this.stage = RushState.WINDUP;
            this.stageTicks = UmbralEnemyLogic.WISP_RUSH_WINDUP_TICKS;
            this.wisp.setRushState(RushState.WINDUP);
            this.wisp.getNavigation().stop();
            lockDashVectorToTarget();

            if (wisp.level() instanceof ServerLevel sl) {
                sl.playSound(null, wisp.blockPosition(), SoundEvents.ILLUSIONER_PREPARE_MIRROR,
                        SoundSource.HOSTILE, 0.85F, 1.55F);
            }
        }

        @Override
        public void stop() {
            this.stage = RushState.IDLE;
            this.stageTicks = 0;
            this.hitTargetIds.clear();
            this.wisp.setRushState(RushState.IDLE);
            this.wisp.rushCooldownTicks = UmbralEnemyLogic.WISP_RUSH_COOLDOWN_TICKS;
        }

        @Override
        public void tick() {
            if (!(wisp.level() instanceof ServerLevel sl)) return;
            this.stageTicks--;

            switch (stage) {
                case WINDUP -> tickWindup(sl);
                case DASHING -> tickDashing(sl);
                case RECOVERING -> tickRecovering();
                case IDLE -> { }
            }
        }

        private void tickWindup(ServerLevel sl) {
            wisp.getNavigation().stop();
            wisp.setDeltaMovement(wisp.getDeltaMovement().scale(0.65D));

            LivingEntity target = wisp.getTarget();
            if (target != null && target.isAlive()) {
                wisp.getLookControl().setLookAt(target, 45.0F, 45.0F);
                // Track target slightly during first 80% of windup, then lock aim so players can sidestep
                if (this.stageTicks > 3) {
                    lockDashVectorToTarget();
                }
            }

            sl.sendParticles(ParticleTypes.WITCH, wisp.getX(), wisp.getY() + 0.6D, wisp.getZ(),
                    3, 0.45D, 0.45D, 0.45D, 0.04D);

            if (this.stageTicks <= 0) {
                this.stage = RushState.DASHING;
                this.stageTicks = UmbralEnemyLogic.WISP_RUSH_DASH_TICKS;
                this.wisp.setRushState(RushState.DASHING);
                sl.playSound(null, wisp.blockPosition(), SoundEvents.PHANTOM_BITE,
                        SoundSource.HOSTILE, 0.9F, 1.35F);
            }
        }

        private void tickDashing(ServerLevel sl) {
            wisp.setDeltaMovement(dashVx, dashVy, dashVz);
            wisp.hasImpulse = true;
            wisp.getLookControl().setLookAt(
                    wisp.getX() + dashVx * 4.0D,
                    wisp.getY() + 0.5D + dashVy * 4.0D,
                    wisp.getZ() + dashVz * 4.0D,
                    60.0F, 60.0F
            );

            sl.sendParticles(ParticleTypes.WITCH, wisp.getX(), wisp.getY() + 0.55D, wisp.getZ(),
                    4, 0.18D, 0.18D, 0.18D, 0.02D);
            sl.sendParticles(ParticleTypes.SMOKE, wisp.getX(), wisp.getY() + 0.50D, wisp.getZ(),
                    2, 0.15D, 0.15D, 0.15D, 0.01D);

            boolean collidedTarget = checkRushCollisions(sl);
            if (collidedTarget || wisp.horizontalCollision || this.stageTicks <= 0) {
                if (collidedTarget) {
                    wisp.setDeltaMovement(-dashVx * 0.25D, 0.14D, -dashVz * 0.25D);
                    wisp.hasImpulse = true;
                }
                this.stage = RushState.RECOVERING;
                this.stageTicks = UmbralEnemyLogic.WISP_RUSH_RECOVER_TICKS;
                this.wisp.setRushState(RushState.RECOVERING);
            }
        }

        private void tickRecovering() {
            wisp.setDeltaMovement(wisp.getDeltaMovement().scale(0.75D));
            if (this.stageTicks <= 0) {
                this.stage = RushState.IDLE;
            }
        }

        private boolean checkRushCollisions(ServerLevel sl) {
            List<LivingEntity> candidates = sl.getEntitiesOfClass(
                    LivingEntity.class,
                    wisp.getBoundingBox().inflate(0.45D),
                    e -> isValidRushTarget(e) && !hitTargetIds.contains(e.getUUID())
            );
            if (candidates.isEmpty()) return false;

            boolean struckAny = false;
            for (LivingEntity hit : candidates) {
                hitTargetIds.add(hit.getUUID());
                boolean hurt = hit.hurt(wisp.damageSources().mobAttack(wisp),
                        UmbralMobBalanceHelper.scaleDamage(UmbralEnemyLogic.WISP_RUSH_DAMAGE));
                double[] kb = UmbralEnemyLogic.computeRushKnockbackVector(
                        dashVx, dashVz,
                        hit.getX() - wisp.getX(),
                        hit.getZ() - wisp.getZ(),
                        UmbralEnemyLogic.WISP_RUSH_KNOCKBACK_STRENGTH,
                        UmbralEnemyLogic.WISP_RUSH_KNOCKBACK_UPWARD
                );
                hit.push(kb[0], kb[1], kb[2]);
                hit.hurtMarked = true;

                if (hurt && hit instanceof EarthlingEntity earthling) {
                    earthling.setMood(EarthlingMood.applyActionDrain(
                            earthling.getMood(), UmbralEnemyLogic.WISP_RUSH_MOOD_SHOCK));
                }

                sl.sendParticles(ParticleTypes.WITCH, hit.getX(), hit.getY() + hit.getBbHeight() * 0.5D, hit.getZ(),
                        14, 0.35D, 0.35D, 0.35D, 0.08D);
                sl.sendParticles(ParticleTypes.CRIT, hit.getX(), hit.getY() + hit.getBbHeight() * 0.5D, hit.getZ(),
                        8, 0.25D, 0.25D, 0.25D, 0.06D);
                sl.playSound(null, hit.blockPosition(), SoundEvents.PLAYER_ATTACK_KNOCKBACK,
                        SoundSource.HOSTILE, 0.95F, 1.1F);
                sl.playSound(null, hit.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME,
                        SoundSource.HOSTILE, 0.85F, 0.75F);
                struckAny = true;
            }
            return struckAny;
        }

        private boolean isValidRushTarget(LivingEntity entity) {
            if (entity == null || !entity.isAlive() || entity == wisp || isUmbralAlly(entity)) {
                return false;
            }
            if (entity instanceof Player player) {
                return !player.isCreative() && !player.isSpectator();
            }
            return entity instanceof EarthlingEntity || entity == wisp.getTarget();
        }

        private void lockDashVectorToTarget() {
            LivingEntity target = wisp.getTarget();
            if (target == null) return;
            double dx = target.getX() - wisp.getX();
            double dy = (target.getY() + target.getBbHeight() * 0.45D) - (wisp.getY() + wisp.getBbHeight() * 0.45D);
            double dz = target.getZ() - wisp.getZ();
            double[] vec = UmbralEnemyLogic.computeRushDashVelocity(dx, dy, dz, UmbralEnemyLogic.WISP_RUSH_SPEED);
            this.dashVx = vec[0];
            this.dashVy = vec[1];
            this.dashVz = vec[2];
        }
    }

    private static final class WispDrainTorchGoal extends Goal {
        private final UmbralWispEntity wisp;
        private BlockPos targetTorchPos;
        private int scanCooldown = 0;
        private int drainCooldown = 0;

        WispDrainTorchGoal(UmbralWispEntity wisp) {
            this.wisp = wisp;
            this.setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            if (!(wisp.level() instanceof ServerLevel sl)) return false;
            if (wisp.hasCloseCombatTarget()) return false;
            if (scanCooldown > 0) {
                scanCooldown--;
                return targetTorchPos != null;
            }
            scanCooldown = 25;
            targetTorchPos = findNearestTorchPos(sl);
            return targetTorchPos != null;
        }

        @Override
        public boolean canContinueToUse() {
            return !wisp.hasCloseCombatTarget()
                    && targetTorchPos != null
                    && wisp.level() instanceof ServerLevel sl
                    && isTorchStillLit(sl, targetTorchPos)
                    && wisp.distanceToSqr(targetTorchPos.getX() + 0.5, targetTorchPos.getY() + 0.5, targetTorchPos.getZ() + 0.5) <= 28.0D * 28.0D;
        }

        @Override
        public void stop() {
            targetTorchPos = null;
            drainCooldown = 0;
        }

        @Override
        public void tick() {
            if (!(wisp.level() instanceof ServerLevel sl) || targetTorchPos == null) return;
            double tx = targetTorchPos.getX() + 0.5D;
            double ty = targetTorchPos.getY() + 1.1D;
            double tz = targetTorchPos.getZ() + 0.5D;
            wisp.getLookControl().setLookAt(tx, ty, tz);

            double distSq = wisp.distanceToSqr(tx, ty, tz);
            if (distSq > UmbralEnemyLogic.WISP_DRAIN_REACH_SQ) {
                if (wisp.tickCount % 10 == 0) {
                    wisp.getNavigation().moveTo(tx, ty, tz, 1.15D);
                }
                return;
            }

            if (drainCooldown > 0) {
                drainCooldown--;
                return;
            }
            drainCooldown = 25;

            boolean damaged = BrightTorchBlockEntity.damageTorchAt(sl, targetTorchPos, UmbralEnemyLogic.WISP_TORCH_DRAIN_HP);
            sl.sendParticles(ParticleTypes.WITCH, tx, targetTorchPos.getY() + 0.85, tz, 8, 0.2, 0.25, 0.2, 0.03);
            sl.playSound(null, targetTorchPos, SoundEvents.FIRE_EXTINGUISH, SoundSource.HOSTILE, 0.45f, 1.5f);
            if (!damaged || !isTorchStillLit(sl, targetTorchPos)) {
                targetTorchPos = null;
            }
        }

        private BlockPos findNearestTorchPos(ServerLevel sl) {
            String dim = sl.dimension().location().toString();
            SettlementSavedData data = SettlementSavedData.get(sl.getServer());
            BrightTorchRecord best = null;
            double bestDistSq = Double.MAX_VALUE;
            BlockPos origin = wisp.blockPosition();
            for (PlayerSettlement ps : data.getAllSettlements()) {
                BrightTorchRecord candidate = UmbralEnemyLogic.findNearestLitTorch(
                        ps.getBrightTorches(), dim, origin, UmbralEnemyLogic.WISP_TORCH_SCAN_RADIUS);
                if (candidate == null) continue;
                double dSq = candidate.getPos().distSqr(origin);
                if (dSq < bestDistSq) {
                    bestDistSq = dSq;
                    best = candidate;
                }
            }
            return best != null ? best.getPos() : null;
        }

        private static boolean isTorchStillLit(ServerLevel sl, BlockPos pos) {
            String dim = sl.dimension().location().toString();
            SettlementSavedData.TorchOwnerMatch match = SettlementSavedData.get(sl.getServer()).findBrightTorchAt(dim, pos);
            return match != null && !match.torch().isDestroyed();
        }
    }
}

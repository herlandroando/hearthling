package com.greenmine.hearthling.entity.enemy;

import com.greenmine.hearthling.entity.EarthlingEntity;
import com.greenmine.hearthling.entity.EarthlingMood;
import com.greenmine.hearthling.entity.boss.VoidWeaverEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * Destructible Amethyst Rift Crystal spire erupted by the Eclipse Warden's Rift Slam.
 * Players and Guard Earthlings can shatter it during the countdown to disarm it;
 * if still standing when the countdown expires, it explodes into radial {@link ExplodedAmethystShardEntity} projectiles.
 */
public final class AmethystCrystalEntity extends LivingEntity implements Enemy {
    private static final EntityDataAccessor<Integer> DATA_REMAINING_TICKS =
            SynchedEntityData.defineId(AmethystCrystalEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_TOTAL_TICKS =
            SynchedEntityData.defineId(AmethystCrystalEntity.class, EntityDataSerializers.INT);

    private UUID wardenUuid;
    private UUID waveId;
    private BlockPos baseBlockPos;
    private boolean disarmed = false;
    private boolean configScaled = false;

    public AmethystCrystalEntity(EntityType<? extends LivingEntity> type, Level level) {
        super(type, level);
        this.setNoGravity(true);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return LivingEntity.createLivingAttributes()
                .add(Attributes.MAX_HEALTH, EclipseWardenLogic.CRYSTAL_MAX_HEALTH)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0D)
                .add(Attributes.ARMOR, 2.0D);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_REMAINING_TICKS, EclipseWardenLogic.RIFT_DURATION_NORMAL_TICKS);
        builder.define(DATA_TOTAL_TICKS, EclipseWardenLogic.RIFT_DURATION_NORMAL_TICKS);
    }

    public void initializeCrystal(UUID wardenUuid, UUID waveId, BlockPos baseBlockPos, int durationTicks) {
        this.wardenUuid = wardenUuid;
        this.waveId = waveId;
        this.baseBlockPos = baseBlockPos != null ? baseBlockPos.immutable() : null;
        int dur = Math.max(20, durationTicks);
        this.entityData.set(DATA_TOTAL_TICKS, dur);
        this.entityData.set(DATA_REMAINING_TICKS, dur);
    }

    public int getRemainingTicks() {
        return this.entityData.get(DATA_REMAINING_TICKS);
    }

    public int getTotalTicks() {
        return Math.max(1, this.entityData.get(DATA_TOTAL_TICKS));
    }

    public UUID getWaveId() {
        return waveId;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public void push(Entity entity) {
        // Rooted crystalline spire cannot be shoved off its cracked rift stone
    }

    @Override
    public boolean causeFallDamage(float fallDistance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        Entity attacker = source.getEntity();
        if (attacker instanceof EclipseWardenEntity
                || attacker instanceof UmbralWispEntity
                || attacker instanceof HollowHuskEntity
                || attacker instanceof VoidWeaverEntity
                || attacker instanceof AmethystCrystalEntity) {
            return false;
        }
        return super.hurt(source, amount);
    }

    @Override
    public void tick() {
        super.tick();
        this.setDeltaMovement(Vec3.ZERO);

        if (this.level().isClientSide) {
            int rem = getRemainingTicks();
            int total = getTotalTicks();
            if (rem <= 30 || this.tickCount % 3 == 0) {
                this.level().addParticle(
                        rem <= 30 ? ParticleTypes.END_ROD : ParticleTypes.WITCH,
                        this.getX() + (this.random.nextDouble() - 0.5) * 0.55,
                        this.getY() + 0.25 + this.random.nextDouble() * 0.95,
                        this.getZ() + (this.random.nextDouble() - 0.5) * 0.55,
                        0.0, 0.03 + (1.0 - (rem / (double) total)) * 0.04, 0.0
                );
            }
            return;
        }

        if (!(this.level() instanceof ServerLevel sl)) return;
        if (!this.isAlive()) return;
        if (!this.configScaled) {
            this.configScaled = true;
            UmbralMobBalanceHelper.applyConfigAttributeMultipliers(this, true);
        }

        // If owning Warden already died, cleanly shatter without punishing players
        if (this.wardenUuid != null && sl.getGameTime() % 10L == 0L) {
            Entity warden = sl.getEntity(this.wardenUuid);
            if (warden == null || !warden.isAlive()) {
                this.disarmed = true;
                sl.sendParticles(ParticleTypes.WITCH, this.getX(), this.getY() + 0.6, this.getZ(),
                        10, 0.25, 0.35, 0.25, 0.04);
                this.discard();
                return;
            }
        }

        int rem = getRemainingTicks() - 1;
        this.entityData.set(DATA_REMAINING_TICKS, Math.max(0, rem));
        if (rem <= 0) {
            detonateAndDiscard(sl);
        }
    }

    private void detonateAndDiscard(ServerLevel sl) {
        this.disarmed = true;
        LivingEntity ownerWarden = (this.wardenUuid != null && sl.getEntity(this.wardenUuid) instanceof LivingEntity le)
                ? le : this;

        // Launch radial Exploded Amethyst Shard projectiles
        List<double[]> velocities = EclipseWardenLogic.computeRadialShardVelocities(
                EclipseWardenLogic.CRYSTAL_BURST_SHARD_COUNT,
                EclipseWardenLogic.CRYSTAL_BURST_SHARD_SPEED,
                0.18D
        );
        float shardDmg = UmbralMobBalanceHelper.scaleDamage(EclipseWardenLogic.CRYSTAL_BURST_SHARD_DAMAGE);
        for (double[] v : velocities) {
            ExplodedAmethystShardEntity shard = new ExplodedAmethystShardEntity(sl, ownerWarden, shardDmg, 0.025D);
            shard.setPos(this.getX(), this.getY() + 0.65D, this.getZ());
            shard.setDeltaMovement(v[0], v[1], v[2]);
            sl.addFreshEntity(shard);
        }

        // AoE shockwave damage to nearby players and Earthlings
        float aoeDmg = UmbralMobBalanceHelper.scaleDamage(EclipseWardenLogic.CRYSTAL_BURST_AOE_DAMAGE);
        AABB aoe = this.getBoundingBox().inflate(EclipseWardenLogic.CRYSTAL_BURST_AOE_RADIUS, 1.8D, EclipseWardenLogic.CRYSTAL_BURST_AOE_RADIUS);
        List<LivingEntity> victims = sl.getEntitiesOfClass(LivingEntity.class, aoe, LivingEntity::isAlive);
        for (LivingEntity victim : victims) {
            if (victim == this
                    || victim instanceof EclipseWardenEntity
                    || victim instanceof UmbralWispEntity
                    || victim instanceof HollowHuskEntity
                    || victim instanceof VoidWeaverEntity
                    || victim instanceof AmethystCrystalEntity) {
                continue;
            }
            if (victim.distanceToSqr(this) <= EclipseWardenLogic.CRYSTAL_BURST_AOE_RADIUS * EclipseWardenLogic.CRYSTAL_BURST_AOE_RADIUS) {
                victim.hurt(this.damageSources().indirectMagic(this, ownerWarden), aoeDmg);
                victim.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 40, 0, false, true, true));
                if (victim instanceof EarthlingEntity earthling) {
                    earthling.setMood(EarthlingMood.applyActionDrain(earthling.getMood(), 5.0F));
                }
                Vec3 push = victim.position().subtract(this.position());
                double horiz = Math.max(0.1D, Math.hypot(push.x, push.z));
                victim.push((push.x / horiz) * 0.65D, 0.28D, (push.z / horiz) * 0.65D);
                victim.hurtMarked = true;
            }
        }

        sl.sendParticles(ParticleTypes.EXPLOSION, this.getX(), this.getY() + 0.6, this.getZ(), 1, 0.0, 0.0, 0.0, 0.0);
        sl.sendParticles(
                new ItemParticleOption(ParticleTypes.ITEM, new ItemStack(Items.AMETHYST_SHARD)),
                this.getX(), this.getY() + 0.6, this.getZ(), 22, 0.4, 0.4, 0.4, 0.14
        );
        sl.sendParticles(ParticleTypes.WITCH, this.getX(), this.getY() + 0.6, this.getZ(), 18, 0.45, 0.45, 0.45, 0.08);
        sl.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.HOSTILE, 1.15F, 0.75F);
        sl.playSound(null, this.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 0.75F, 1.25F);

        if (this.wardenUuid != null && sl.getEntity(this.wardenUuid) instanceof EclipseWardenEntity warden) {
            warden.onCrystalDetonated(this.waveId);
        }
        this.discard();
    }

    @Override
    public void die(DamageSource source) {
        if (!this.disarmed && this.level() instanceof ServerLevel sl) {
            sl.sendParticles(
                    new ItemParticleOption(ParticleTypes.ITEM, new ItemStack(Items.AMETHYST_SHARD)),
                    this.getX(), this.getY() + 0.6, this.getZ(), 14, 0.3, 0.35, 0.3, 0.10
            );
            sl.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.HOSTILE, 0.95F, 1.15F);
            if (this.random.nextFloat() < 0.50F) {
                this.spawnAtLocation(new ItemStack(Items.AMETHYST_SHARD, 1));
            }
            if (this.wardenUuid != null && sl.getEntity(this.wardenUuid) instanceof EclipseWardenEntity warden) {
                warden.onCrystalDisarmed(this.waveId);
            }
        }
        super.die(source);
    }

    @Override
    public Iterable<ItemStack> getArmorSlots() {
        return Collections.emptyList();
    }

    @Override
    public ItemStack getItemBySlot(EquipmentSlot slot) {
        return ItemStack.EMPTY;
    }

    @Override
    public void setItemSlot(EquipmentSlot slot, ItemStack stack) {
    }

    @Override
    public HumanoidArm getMainArm() {
        return HumanoidArm.RIGHT;
    }

    @Override
    protected net.minecraft.sounds.SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.AMETHYST_BLOCK_HIT;
    }

    @Override
    protected net.minecraft.sounds.SoundEvent getDeathSound() {
        return SoundEvents.AMETHYST_CLUSTER_BREAK;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("RemainingTicks", getRemainingTicks());
        tag.putInt("TotalTicks", getTotalTicks());
        if (this.wardenUuid != null) {
            tag.putUUID("WardenUuid", this.wardenUuid);
        }
        if (this.waveId != null) {
            tag.putUUID("WaveId", this.waveId);
        }
        if (this.baseBlockPos != null) {
            tag.putLong("BaseBlockPos", this.baseBlockPos.asLong());
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        int total = Math.max(1, tag.getInt("TotalTicks"));
        int rem = Math.max(0, tag.getInt("RemainingTicks"));
        this.entityData.set(DATA_TOTAL_TICKS, total);
        this.entityData.set(DATA_REMAINING_TICKS, rem);
        if (tag.hasUUID("WardenUuid")) {
            this.wardenUuid = tag.getUUID("WardenUuid");
        }
        if (tag.hasUUID("WaveId")) {
            this.waveId = tag.getUUID("WaveId");
        }
        if (tag.contains("BaseBlockPos")) {
            this.baseBlockPos = BlockPos.of(tag.getLong("BaseBlockPos"));
        }
    }
}

package com.greenmine.hearthling.entity.enemy;

import com.greenmine.hearthling.entity.EarthlingEntity;
import com.greenmine.hearthling.entity.EarthlingMood;
import com.greenmine.hearthling.entity.boss.VoidCrackPortalEntity;
import com.greenmine.hearthling.entity.boss.VoidWeaverEntity;
import com.greenmine.hearthling.registry.ModEntities;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * Glowing amethyst void bolt cast by Hollow Mystic mini-bosses and The Void Weaver.
 */
public final class AmethystBoltEntity extends ThrowableItemProjectile {
    private static final int DEFAULT_DARKNESS_TICKS = 45;
    private static final float DEFAULT_MOOD_DRAIN = 6.0F;

    private float damage = 7.0F;
    private int darknessTicks = DEFAULT_DARKNESS_TICKS;
    private float moodDrain = DEFAULT_MOOD_DRAIN;

    public AmethystBoltEntity(EntityType<? extends AmethystBoltEntity> type, Level level) {
        super(type, level);
        this.setNoGravity(true);
    }

    public AmethystBoltEntity(Level level, LivingEntity shooter, float damage) {
        this(level, shooter, damage, DEFAULT_DARKNESS_TICKS, DEFAULT_MOOD_DRAIN);
    }

    public AmethystBoltEntity(Level level, LivingEntity shooter, float damage, int darknessTicks, float moodDrain) {
        super(ModEntities.AMETHYST_BOLT.get(), shooter, level);
        this.damage = damage;
        this.darknessTicks = Math.max(0, darknessTicks);
        this.moodDrain = Math.max(0.0F, moodDrain);
        this.setNoGravity(true);
    }

    @Override
    protected Item getDefaultItem() {
        return Items.AMETHYST_SHARD;
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) {
            this.level().addParticle(ParticleTypes.WITCH, this.getX(), this.getY(), this.getZ(), 0.0, 0.01, 0.0);
            if (this.tickCount % 2 == 0) {
                this.level().addParticle(ParticleTypes.END_ROD, this.getX(), this.getY(), this.getZ(), 0.0, 0.0, 0.0);
            }
        } else if (this.tickCount > 70) {
            this.discard();
        }
    }

    @Override
    protected boolean canHitEntity(Entity target) {
        if (!super.canHitEntity(target)) return false;
        return !(target instanceof UmbralWispEntity
                || target instanceof HollowHuskEntity
                || target instanceof EclipseWardenEntity
                || target instanceof VoidWeaverEntity
                || target instanceof VoidCrackPortalEntity
                || target instanceof AmethystCrystalEntity);
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        super.onHitEntity(result);
        if (!(this.level() instanceof ServerLevel sl)) return;
        Entity hit = result.getEntity();
        Entity owner = this.getOwner();
        hit.hurt(this.damageSources().indirectMagic(this, owner), damage);
        if (hit instanceof LivingEntity living) {
            if (this.darknessTicks > 0) {
                living.addEffect(new MobEffectInstance(MobEffects.DARKNESS, this.darknessTicks, 0, false, true, true));
            }
            if (this.moodDrain > 0.0F && living instanceof EarthlingEntity earthling) {
                earthling.setMood(EarthlingMood.applyActionDrain(earthling.getMood(), this.moodDrain));
            }
        }
        sl.sendParticles(ParticleTypes.WITCH, hit.getX(), hit.getY() + hit.getBbHeight() * 0.5, hit.getZ(),
                12, 0.3, 0.3, 0.3, 0.05);
        sl.playSound(null, hit.blockPosition(), SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.HOSTILE, 0.85F, 0.85F);
    }

    @Override
    protected void onHit(HitResult result) {
        super.onHit(result);
        if (!this.level().isClientSide) {
            if (this.level() instanceof ServerLevel sl) {
                sl.sendParticles(ParticleTypes.WITCH, this.getX(), this.getY(), this.getZ(), 6, 0.15, 0.15, 0.15, 0.03);
            }
            this.discard();
        }
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putFloat("BoltDamage", this.damage);
        tag.putInt("DarknessTicks", this.darknessTicks);
        tag.putFloat("MoodDrain", this.moodDrain);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("BoltDamage")) {
            this.damage = tag.getFloat("BoltDamage");
        }
        if (tag.contains("DarknessTicks")) {
            this.darknessTicks = Math.max(0, tag.getInt("DarknessTicks"));
        }
        if (tag.contains("MoodDrain")) {
            this.moodDrain = Math.max(0.0F, tag.getFloat("MoodDrain"));
        }
    }
}

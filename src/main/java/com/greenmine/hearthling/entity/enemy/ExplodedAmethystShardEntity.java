package com.greenmine.hearthling.entity.enemy;

import com.greenmine.hearthling.entity.EarthlingEntity;
import com.greenmine.hearthling.entity.EarthlingMood;
import com.greenmine.hearthling.entity.boss.VoidCrackPortalEntity;
import com.greenmine.hearthling.entity.boss.VoidWeaverEntity;
import com.greenmine.hearthling.registry.ModEntities;
import net.minecraft.core.particles.ItemParticleOption;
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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * Sharp spinning amethyst shard projectile launched either by detonating Amethyst Rift Crystals
 * or by the Eclipse Warden's Crescent Ring Shard Volley.
 */
public final class ExplodedAmethystShardEntity extends ThrowableItemProjectile {
    private float damage = 6.0F;
    private double customGravity = 0.025D;

    public ExplodedAmethystShardEntity(EntityType<? extends ExplodedAmethystShardEntity> type, Level level) {
        super(type, level);
    }

    public ExplodedAmethystShardEntity(Level level, LivingEntity shooter, float damage, double gravity) {
        super(ModEntities.EXPLODED_AMETHYST_SHARD.get(), shooter, level);
        this.damage = damage;
        this.customGravity = Math.max(0.0D, gravity);
        if (this.customGravity <= 1.0E-5D) {
            this.setNoGravity(true);
        }
    }

    @Override
    protected Item getDefaultItem() {
        return Items.AMETHYST_SHARD;
    }

    @Override
    protected double getDefaultGravity() {
        return customGravity;
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) {
            this.level().addParticle(ParticleTypes.WITCH, this.getX(), this.getY(), this.getZ(), 0.0, 0.01, 0.0);
            if (this.tickCount % 2 == 0) {
                this.level().addParticle(ParticleTypes.END_ROD, this.getX(), this.getY(), this.getZ(), 0.0, 0.0, 0.0);
            }
        } else if (this.tickCount > 65) {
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
        hit.hurt(this.damageSources().indirectMagic(this, owner), this.damage);
        if (hit instanceof LivingEntity living) {
            living.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 35, 0, false, true, true));
            if (living instanceof EarthlingEntity earthling) {
                earthling.setMood(EarthlingMood.applyActionDrain(earthling.getMood(), 4.0F));
            }
        }
        sl.sendParticles(
                new ItemParticleOption(ParticleTypes.ITEM, new ItemStack(Items.AMETHYST_SHARD)),
                hit.getX(), hit.getY() + hit.getBbHeight() * 0.5, hit.getZ(),
                10, 0.25, 0.25, 0.25, 0.08
        );
        sl.playSound(null, hit.blockPosition(), SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.HOSTILE, 0.80F, 1.15F);
    }

    @Override
    protected void onHit(HitResult result) {
        super.onHit(result);
        if (!this.level().isClientSide) {
            if (this.level() instanceof ServerLevel sl) {
                sl.sendParticles(
                        new ItemParticleOption(ParticleTypes.ITEM, new ItemStack(Items.AMETHYST_SHARD)),
                        this.getX(), this.getY(), this.getZ(),
                        7, 0.15, 0.15, 0.15, 0.06
                );
                sl.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_CLUSTER_HIT, SoundSource.HOSTILE, 0.55F, 1.3F);
            }
            this.discard();
        }
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putFloat("ShardDamage", this.damage);
        tag.putDouble("ShardGravity", this.customGravity);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("ShardDamage")) {
            this.damage = tag.getFloat("ShardDamage");
        }
        if (tag.contains("ShardGravity")) {
            this.customGravity = tag.getDouble("ShardGravity");
            this.setNoGravity(this.customGravity <= 1.0E-5D);
        }
    }
}

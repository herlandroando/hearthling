package com.greenmine.hearthling.entity.enemy;

import com.greenmine.hearthling.item.MysticStaffHelper;
import com.greenmine.hearthling.registry.ModItems;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.List;

/**
 * Tier 3 Husk Mini-Boss ("Hollow Mystic"):
 * Wields a Mystic Staff, casts Amethyst Void Bolts & Corrupted Blessing Auras,
 * uses Earthen Pillars for high ground, and has a 15% chance to drop a pre-charged Mystic Staff.
 */
public final class HollowMysticEntity extends HollowHuskEntity {
    private final ServerBossEvent bossEvent = new ServerBossEvent(
            this.getDisplayName(),
            BossEvent.BossBarColor.PURPLE,
            BossEvent.BossBarOverlay.NOTCHED_6
    );

    public HollowMysticEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 40;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return HollowHuskEntity.createAttributes()
                .add(Attributes.MAX_HEALTH, 60.0D)
                .add(Attributes.ARMOR, 6.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.45D)
                .add(Attributes.ATTACK_DAMAGE, 5.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.27D)
                .add(Attributes.FOLLOW_RANGE, 32.0D);
    }

    @Override
    public boolean isMiniBoss() {
        return true;
    }

    @Override
    protected void registerCombatGoals() {
        this.goalSelector.addGoal(1, new HollowMysticCombatGoal(this));
    }

    @Override
    public void initRaidLoadout(ServerLevel sl, int raidLevel) {
        // Mini-boss Mystic maintains at least Tier 2-3 stats even when first unlocked at Raid Lv 4
        super.initRaidLoadout(sl, Math.max(raidLevel, 6));
    }

    @Override
    protected void rollEquipmentForArchetype(HuskCombatAndUpgradeLogic.UpgradeTiers tiers) {
        ItemStack staff = new ItemStack(ModItems.MYSTIC_STAFF.get());
        MysticStaffHelper.setChargeAndReserve(staff, 100, 0);
        this.setItemSlot(EquipmentSlot.MAINHAND, staff);
        this.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
        this.setSidearmWeapon(ItemStack.EMPTY);
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        this.bossEvent.setProgress(this.getHealth() / this.getMaxHealth());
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
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.bossEvent.setName(this.getDisplayName());
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource damageSource, boolean hitByPlayer) {
        // 15% chance to drop the Mystic Staff pre-charged with 40..100 Arcane Charge
        if (HuskCombatAndUpgradeLogic.shouldDropMysticStaff(this.random.nextDouble())) {
            ItemStack droppedStaff = new ItemStack(ModItems.MYSTIC_STAFF.get());
            MysticStaffHelper.setChargeAndReserve(droppedStaff,
                    HuskCombatAndUpgradeLogic.computeMysticStaffDropCharge(this.random.nextDouble()), 0);
            this.spawnAtLocation(droppedStaff);
        }

        this.spawnAtLocation(new ItemStack(Items.AMETHYST_SHARD, 3 + this.random.nextInt(4)));
        this.spawnAtLocation(new ItemStack(Items.COPPER_INGOT, 2 + this.random.nextInt(3)));
        this.spawnAtLocation(new ItemStack(this.random.nextBoolean() ? Items.GOLD_INGOT : Items.EMERALD, 1));
        if (this.random.nextFloat() < 0.15F) {
            this.spawnAtLocation(new ItemStack(Items.DIAMOND, 1));
        }
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
    }

    private void castAmethystBolt(ServerLevel sl, LivingEntity target) {
        this.swing(InteractionHand.MAIN_HAND);
        this.triggerCastingTicks(6);
        float boltDamage = UmbralMobBalanceHelper.scaleDamage(
                HuskCombatAndUpgradeLogic.computeMysticBoltDamage(getMaxUpgradeTier()));
        AmethystBoltEntity bolt = new AmethystBoltEntity(
                sl,
                this,
                boltDamage,
                HuskCombatAndUpgradeLogic.MYSTIC_BOLT_DARKNESS_TICKS,
                HuskCombatAndUpgradeLogic.MYSTIC_BOLT_MOOD_DRAIN
        );
        double dx = target.getX() - this.getX();
        double dy = (target.getY() + target.getBbHeight() * 0.5D) - (this.getY() + 1.25D);
        double dz = target.getZ() - this.getZ();
        bolt.setPos(this.getX(), this.getY() + 1.25D, this.getZ());
        bolt.shoot(dx, dy, dz,
                HuskCombatAndUpgradeLogic.MYSTIC_BOLT_SPEED,
                HuskCombatAndUpgradeLogic.MYSTIC_BOLT_INACCURACY);
        sl.addFreshEntity(bolt);
        sl.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.HOSTILE, 1.0F, 0.75F);
        sl.sendParticles(ParticleTypes.WITCH, this.getX(), this.getY() + 1.35D, this.getZ(), 10, 0.25, 0.25, 0.25, 0.04);
    }

    private void castCorruptedBlessingAura(ServerLevel sl) {
        this.triggerCastingTicks(18);
        sl.playSound(null, this.blockPosition(), SoundEvents.EVOKER_CAST_SPELL, SoundSource.HOSTILE, 1.0F, 0.85F);
        sl.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.HOSTILE, 0.9F, 0.70F);

        double cx = this.getX();
        double cy = this.getY() + 0.4D;
        double cz = this.getZ();
        for (double r : new double[]{2.5D, 5.5D, 9.0D}) {
            int pts = (int) (r * 4);
            for (int i = 0; i < pts; i++) {
                double a = (Math.PI * 2.0D * i) / pts;
                sl.sendParticles(ParticleTypes.WITCH, cx + Math.cos(a) * r, cy, cz + Math.sin(a) * r, 1, 0.05, 0.08, 0.05, 0.01);
            }
        }

        AABB box = this.getBoundingBox().inflate(10.0D, 5.0D, 10.0D);
        List<LivingEntity> nearby = sl.getEntitiesOfClass(LivingEntity.class, box, LivingEntity::isAlive);
        for (LivingEntity e : nearby) {
            if (e instanceof UmbralWispEntity || e instanceof HollowHuskEntity || e instanceof EclipseWardenEntity) {
                e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 80, 0, true, true));
                e.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 40, 0, true, true));
            } else if ((e instanceof Player p && !p.isCreative() && !p.isSpectator()) && this.distanceToSqr(p) <= 3.8D * 3.8D) {
                Vec3 push = p.position().subtract(this.position());
                double len = Math.max(0.1D, Math.hypot(push.x, push.z));
                p.push((push.x / len) * 0.95D, 0.35D, (push.z / len) * 0.95D);
                p.hurtMarked = true;
            }
        }
    }

    private static final class HollowMysticCombatGoal extends Goal {
        private final HollowMysticEntity mystic;
        private int boltCooldown = 25;
        private int boltWindupTicks = 0;
        private int auraCooldown = 90;
        private int pillarCooldown = 30;

        HollowMysticCombatGoal(HollowMysticEntity mystic) {
            this.mystic = mystic;
            this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity target = mystic.getTarget();
            return target != null && target.isAlive();
        }

        @Override
        public boolean canContinueToUse() {
            LivingEntity target = mystic.getTarget();
            return target != null && target.isAlive() && mystic.distanceToSqr(target) <= 36.0D * 36.0D;
        }

        @Override
        public void stop() {
            boltWindupTicks = 0;
            mystic.getNavigation().stop();
            if (mystic.level() instanceof ServerLevel sl) {
                mystic.wallSiegeController.clearActivePlan(sl);
            }
        }

        @Override
        public void tick() {
            if (!(mystic.level() instanceof ServerLevel sl)) return;
            LivingEntity target = mystic.getTarget();
            if (target == null || !target.isAlive()) return;

            if (boltCooldown > 0) boltCooldown--;
            if (auraCooldown > 0) auraCooldown--;
            if (pillarCooldown > 0) pillarCooldown--;

            mystic.getLookControl().setLookAt(target, 30.0F, 30.0F);
            double distSq = mystic.distanceToSqr(target);
            boolean hasLos = mystic.hasLineOfSight(target);

            if (boltWindupTicks > 0) {
                if (!hasLos || distSq > HuskCombatAndUpgradeLogic.MYSTIC_BOLT_MAX_RANGE_SQ) {
                    // Reward breaking line-of-sight or kiting out of range mid-telegraph
                    boltWindupTicks = 0;
                    boltCooldown = 15;
                } else {
                    mystic.getNavigation().stop();
                    boltWindupTicks--;
                    if (boltWindupTicks % 3 == 0) {
                        sl.sendParticles(ParticleTypes.WITCH, mystic.getX(), mystic.getY() + 1.45D, mystic.getZ(),
                                4, 0.22, 0.22, 0.22, 0.02);
                    }
                    if (boltWindupTicks == 0) {
                        mystic.castAmethystBolt(sl, target);
                        boltCooldown = HuskCombatAndUpgradeLogic.computeMysticBoltCooldownTicks(mystic.getHasteTier());
                    }
                    return;
                }
            }

            if (auraCooldown <= 0 && distSq <= 14.0D * 14.0D) {
                mystic.castCorruptedBlessingAura(sl);
                auraCooldown = 260;
            }

            if (!hasLos && pillarCooldown <= 0) {
                pillarCooldown = 25;
                if (mystic.liftController.tryElevateForHighGround(sl, target)) {
                    return;
                }
            }

            if (distSq < 5.5D * 5.5D && hasLos) {
                Vec3 away = mystic.position().subtract(target.position()).normalize().scale(6.0D);
                mystic.getNavigation().moveTo(mystic.getX() + away.x, mystic.getY(), mystic.getZ() + away.z, 1.18D);
            } else if (distSq > 16.0D * 16.0D || !hasLos) {
                if (!mystic.liftController.isControllingMovement()
                        && mystic.wallSiegeController.trySiegeStep(sl, target, mystic.getHasteTier())) {
                    return;
                }
                mystic.getNavigation().moveTo(target, 1.05D);
            } else {
                mystic.getNavigation().stop();
            }

            if (boltCooldown <= 0 && hasLos && distSq <= HuskCombatAndUpgradeLogic.MYSTIC_BOLT_MAX_RANGE_SQ) {
                boltWindupTicks = HuskCombatAndUpgradeLogic.MYSTIC_BOLT_WINDUP_TICKS;
                mystic.getNavigation().stop();
                mystic.triggerCastingTicks(HuskCombatAndUpgradeLogic.MYSTIC_BOLT_WINDUP_TICKS + 4);
                sl.playSound(null, mystic.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE,
                        SoundSource.HOSTILE, 0.85F, 1.25F);
                sl.sendParticles(ParticleTypes.END_ROD, mystic.getX(), mystic.getY() + 1.45D, mystic.getZ(),
                        6, 0.2, 0.2, 0.2, 0.02);
            }
        }
    }
}

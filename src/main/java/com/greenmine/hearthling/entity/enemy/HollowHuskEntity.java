package com.greenmine.hearthling.entity.enemy;

import com.greenmine.hearthling.earthling.mobility.GolemLiftMode;
import com.greenmine.hearthling.earthling.task.GuardCombatLogic;
import com.greenmine.hearthling.entity.EarthlingEntity;
import com.greenmine.hearthling.entity.EarthlingMood;
import com.greenmine.hearthling.entity.enemy.HuskCombatAndUpgradeLogic.HuskArchetype;
import com.greenmine.hearthling.entity.enemy.HuskCombatAndUpgradeLogic.HuskWeaponMode;
import com.greenmine.hearthling.entity.enemy.HuskCombatAndUpgradeLogic.UpgradeTiers;
import com.greenmine.hearthling.settlement.BrightTorchRecord;
import com.greenmine.hearthling.settlement.PlayerSettlement;
import com.greenmine.hearthling.settlement.SettlementSavedData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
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
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.EnumSet;

/**
 * Tier 2 Umbral Enemy: Corrupted ancient Earthling whose amethyst spark shattered
 * in the first Hollow Eclipse.
 * Supports ranged/melee equipment loadouts, Earthling-equivalent Vitality/Haste/Aegis upgrades,
 * Earthen Pillar climbing, and Shadow-Vine Rope grappling/yanking.
 */
public class HollowHuskEntity extends Monster implements RangedAttackMob {
    private static final EntityDataAccessor<Integer> DATA_VITALITY_TIER =
            SynchedEntityData.defineId(HollowHuskEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_HASTE_TIER =
            SynchedEntityData.defineId(HollowHuskEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_AEGIS_TIER =
            SynchedEntityData.defineId(HollowHuskEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_LIFT_MODE =
            SynchedEntityData.defineId(HollowHuskEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_GRAPPLE_ACTIVE =
            SynchedEntityData.defineId(HollowHuskEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Float> DATA_GRAPPLE_X =
            SynchedEntityData.defineId(HollowHuskEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_GRAPPLE_Y =
            SynchedEntityData.defineId(HollowHuskEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_GRAPPLE_Z =
            SynchedEntityData.defineId(HollowHuskEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> DATA_AIMING_BOW =
            SynchedEntityData.defineId(HollowHuskEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> DATA_CASTING_TICKS =
            SynchedEntityData.defineId(HollowHuskEntity.class, EntityDataSerializers.INT);

    private ItemStack sidearmWeapon = ItemStack.EMPTY;
    protected final HuskLiftController liftController = new HuskLiftController(this);
    protected final UmbralWallSiegeController wallSiegeController = new UmbralWallSiegeController(this, 2, 1.0F);
    private boolean upgradesInitialized = false;

    public HollowHuskEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 14;
        this.setCanPickUpLoot(true);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, HuskCombatAndUpgradeLogic.HUSK_BASE_MAX_HEALTH)
                .add(Attributes.ARMOR, 0.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.0D)
                .add(Attributes.ATTACK_DAMAGE, HuskCombatAndUpgradeLogic.HUSK_BASE_ATTACK_DAMAGE)
                .add(Attributes.MOVEMENT_SPEED, 0.26D)
                .add(Attributes.FOLLOW_RANGE, 28.0D);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_VITALITY_TIER, 0);
        builder.define(DATA_HASTE_TIER, 0);
        builder.define(DATA_AEGIS_TIER, 0);
        builder.define(DATA_LIFT_MODE, GolemLiftMode.NONE.ordinal());
        builder.define(DATA_GRAPPLE_ACTIVE, false);
        builder.define(DATA_GRAPPLE_X, 0.0F);
        builder.define(DATA_GRAPPLE_Y, 0.0F);
        builder.define(DATA_GRAPPLE_Z, 0.0F);
        builder.define(DATA_AIMING_BOW, false);
        builder.define(DATA_CASTING_TICKS, 0);
    }

    public int getVitalityTier() { return this.entityData.get(DATA_VITALITY_TIER); }
    public int getHasteTier() { return this.entityData.get(DATA_HASTE_TIER); }
    public int getAegisTier() { return this.entityData.get(DATA_AEGIS_TIER); }
    public int getMaxUpgradeTier() {
        return Math.max(getVitalityTier(), Math.max(getHasteTier(), getAegisTier()));
    }

    public GolemLiftMode getLiftMode() {
        int idx = this.entityData.get(DATA_LIFT_MODE);
        GolemLiftMode[] values = GolemLiftMode.values();
        return (idx >= 0 && idx < values.length) ? values[idx] : GolemLiftMode.NONE;
    }

    public void setLiftMode(GolemLiftMode mode) {
        this.entityData.set(DATA_LIFT_MODE, mode != null ? mode.ordinal() : GolemLiftMode.NONE.ordinal());
    }

    public boolean isGrappleActive() {
        return this.entityData.get(DATA_GRAPPLE_ACTIVE);
    }

    public Vec3 getGrappleAnchor() {
        return new Vec3(
                this.entityData.get(DATA_GRAPPLE_X),
                this.entityData.get(DATA_GRAPPLE_Y),
                this.entityData.get(DATA_GRAPPLE_Z)
        );
    }

    public void setGrappleVisual(boolean active, Vec3 anchor) {
        this.entityData.set(DATA_GRAPPLE_ACTIVE, active);
        if (active && anchor != null) {
            this.entityData.set(DATA_GRAPPLE_X, (float) anchor.x);
            this.entityData.set(DATA_GRAPPLE_Y, (float) anchor.y);
            this.entityData.set(DATA_GRAPPLE_Z, (float) anchor.z);
        }
    }

    public boolean isAimingBow() {
        return this.entityData.get(DATA_AIMING_BOW);
    }

    protected void setAimingBow(boolean aiming) {
        this.entityData.set(DATA_AIMING_BOW, aiming);
    }

    public int getCastingTicks() {
        return this.entityData.get(DATA_CASTING_TICKS);
    }

    protected void triggerCastingTicks(int ticks) {
        this.entityData.set(DATA_CASTING_TICKS, Math.max(getCastingTicks(), ticks));
    }

    public boolean isMiniBoss() {
        return false;
    }

    public ItemStack getSidearmWeapon() {
        return sidearmWeapon;
    }

    public void setSidearmWeapon(ItemStack stack) {
        this.sidearmWeapon = stack != null ? stack : ItemStack.EMPTY;
    }

    protected double computeBaseMaxHealthForTiers(UpgradeTiers tiers) {
        return tiers.maxHealth() + (isMiniBoss() ? HuskCombatAndUpgradeLogic.MYSTIC_BONUS_HEALTH : 0.0D);
    }

    /**
     * Applies decoupled Vitality/Haste/Aegis Infusion tiers and server balance multipliers.
     */
    public void applyUpgradeTiers(int vitalityTier, int hasteTier, int aegisTier, boolean healToFull) {
        UpgradeTiers tiers = new UpgradeTiers(vitalityTier, hasteTier, aegisTier);
        this.entityData.set(DATA_VITALITY_TIER, tiers.vitalityTier());
        this.entityData.set(DATA_HASTE_TIER, tiers.hasteTier());
        this.entityData.set(DATA_AEGIS_TIER, tiers.aegisTier());
        this.upgradesInitialized = true;

        double maxHp = computeBaseMaxHealthForTiers(tiers);
        AttributeInstance hpAttr = this.getAttribute(Attributes.MAX_HEALTH);
        if (hpAttr != null) {
            hpAttr.setBaseValue(maxHp);
        }
        AttributeInstance speedAttr = this.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speedAttr != null) {
            speedAttr.setBaseValue(0.26D + tiers.moveSpeedBonus());
        }
        AttributeInstance armorAttr = this.getAttribute(Attributes.ARMOR);
        if (armorAttr != null) {
            armorAttr.setBaseValue(tiers.armorBonus());
        }
        AttributeInstance kbAttr = this.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
        if (kbAttr != null) {
            kbAttr.setBaseValue(tiers.knockbackResistance());
        }
        UmbralMobBalanceHelper.applyConfigAttributeMultipliers(this, healToFull);
        this.xpReward = 14 + tiers.maxTier() * 3 + (isMiniBoss() ? 25 : 0);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        registerCombatGoals();
        this.goalSelector.addGoal(3, new WaterAvoidingRandomStrollGoal(this, 0.85D));
        this.goalSelector.addGoal(4, new LookAtPlayerGoal(this, Player.class, 8.0F));
        this.goalSelector.addGoal(5, new RandomLookAroundGoal(this));

        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, EarthlingEntity.class, true));
        this.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    protected void registerCombatGoals() {
        this.goalSelector.addGoal(1, new HuskCombatGoal(this));
    }

    @Nullable
    @Override
    public SpawnGroupData finalizeSpawn(
            ServerLevelAccessor level,
            DifficultyInstance difficulty,
            MobSpawnType spawnType,
            @Nullable SpawnGroupData spawnGroupData
    ) {
        SpawnGroupData data = super.finalizeSpawn(level, difficulty, spawnType, spawnGroupData);
        if (level instanceof ServerLevel sl) {
            initSpawnLoadout(sl, difficulty.getEffectiveDifficulty(), false);
        }
        return data;
    }

    public void initSpawnLoadout(ServerLevel sl, float localDifficulty, boolean isVoidPalace) {
        int darkTorches = countNearbyDarkTorches(sl);
        UpgradeTiers tiers = HuskCombatAndUpgradeLogic.rollSpawnTiers(
                this.blockPosition().getY(),
                darkTorches,
                localDifficulty,
                isVoidPalace,
                isMiniBoss(),
                this.random.nextDouble(),
                this.random.nextDouble(),
                this.random.nextDouble()
        );
        applyUpgradeTiers(tiers.vitalityTier(), tiers.hasteTier(), tiers.aegisTier(), true);
        rollEquipmentForArchetype(tiers);
    }

    /**
     * Initializes a Night Raid Hollow Husk whose tier scales directly with {@code raidLevel}.
     */
    public void initRaidLoadout(ServerLevel sl, int raidLevel) {
        UpgradeTiers tiers = HuskCombatAndUpgradeLogic.rollRaidSpawnTiers(
                raidLevel,
                this.random.nextDouble(),
                this.random.nextDouble(),
                this.random.nextDouble()
        );
        applyUpgradeTiers(tiers.vitalityTier(), tiers.hasteTier(), tiers.aegisTier(), true);
        rollEquipmentForArchetype(tiers);
    }

    protected void rollEquipmentForArchetype(UpgradeTiers tiers) {
        HuskArchetype arch = HuskCombatAndUpgradeLogic.rollSpawnArchetype(this.random.nextDouble());
        boolean highTier = tiers.maxTier() >= 3;
        switch (arch) {
            case MELEE_FIGHTER -> {
                ItemStack weapon = highTier
                        ? new ItemStack(this.random.nextBoolean() ? Items.IRON_SWORD : Items.IRON_AXE)
                        : new ItemStack(this.random.nextBoolean() ? Items.STONE_SWORD : Items.STONE_AXE);
                this.setItemSlot(EquipmentSlot.MAINHAND, weapon);
                this.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
                if (this.random.nextFloat() < 0.25F) {
                    this.sidearmWeapon = new ItemStack(Items.BOW);
                }
            }
            case RANGED_SKIRMISHER -> {
                this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
                this.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
                if (this.random.nextFloat() < 0.35F) {
                    this.sidearmWeapon = new ItemStack(highTier ? Items.IRON_SWORD : Items.STONE_SWORD);
                }
            }
            case STAFF_WALKER -> {
                this.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
                this.sidearmWeapon = ItemStack.EMPTY;
            }
        }
    }

    private int countNearbyDarkTorches(ServerLevel sl) {
        String dim = sl.dimension().location().toString();
        int count = 0;
        for (PlayerSettlement ps : SettlementSavedData.get(sl.getServer()).getAllSettlements()) {
            for (BrightTorchRecord rec : ps.getBrightTorches()) {
                if (rec.isDestroyed() && dim.equals(rec.getDimension())) {
                    count++;
                }
            }
        }
        return count;
    }

    @Override
    public boolean wantsToPickUp(ItemStack stack) {
        if (stack.isEmpty() || isMiniBoss()) return false;
        return stack.getItem() instanceof BowItem
                || stack.getItem() instanceof SwordItem
                || stack.getItem() instanceof AxeItem;
    }

    @Override
    protected void pickUpItem(net.minecraft.world.entity.item.ItemEntity itemEntity) {
        ItemStack picked = itemEntity.getItem();
        if (!wantsToPickUp(picked)) return;
        ItemStack copy = picked.copyWithCount(1);
        ItemStack main = this.getMainHandItem();
        if (picked.getItem() instanceof BowItem) {
            if (!(main.getItem() instanceof BowItem)) {
                if (!main.isEmpty() && isMeleeWeapon(main) && this.sidearmWeapon.isEmpty()) {
                    this.sidearmWeapon = main.copy();
                } else if (!main.isEmpty()) {
                    this.spawnAtLocation(main.copy());
                }
                this.setItemSlot(EquipmentSlot.MAINHAND, copy);
                picked.shrink(1);
                this.onItemPickup(itemEntity);
            } else if (this.sidearmWeapon.isEmpty()) {
                this.sidearmWeapon = copy;
                picked.shrink(1);
                this.onItemPickup(itemEntity);
            }
            return;
        }
        if (isMeleeWeapon(picked)) {
            float pickedDmg = estimateMeleeDamage(picked);
            float mainDmg = isMeleeWeapon(main) ? estimateMeleeDamage(main) : 0.0F;
            if (main.getItem() instanceof BowItem && this.sidearmWeapon.isEmpty()) {
                this.sidearmWeapon = copy;
                picked.shrink(1);
                this.onItemPickup(itemEntity);
            } else if (!isMeleeWeapon(main) || pickedDmg > mainDmg) {
                if (!main.isEmpty()) {
                    if (main.getItem() instanceof BowItem && this.sidearmWeapon.isEmpty()) {
                        this.sidearmWeapon = main.copy();
                    } else {
                        this.spawnAtLocation(main.copy());
                    }
                }
                this.setItemSlot(EquipmentSlot.MAINHAND, copy);
                picked.shrink(1);
                this.onItemPickup(itemEntity);
            }
        }
    }

    public boolean hasBowEquippedOrSidearm() {
        return this.getMainHandItem().getItem() instanceof BowItem
                || this.sidearmWeapon.getItem() instanceof BowItem;
    }

    public boolean hasMeleeEquippedOrSidearm() {
        return isMeleeWeapon(this.getMainHandItem()) || isMeleeWeapon(this.sidearmWeapon);
    }

    protected void swapToWeapon(boolean wantBow) {
        ItemStack main = this.getMainHandItem();
        if (wantBow) {
            if (!(main.getItem() instanceof BowItem) && this.sidearmWeapon.getItem() instanceof BowItem) {
                ItemStack prev = main.copy();
                this.setItemSlot(EquipmentSlot.MAINHAND, this.sidearmWeapon);
                this.sidearmWeapon = prev;
            }
        } else {
            if (!isMeleeWeapon(main) && isMeleeWeapon(this.sidearmWeapon)) {
                ItemStack prev = main.copy();
                this.setItemSlot(EquipmentSlot.MAINHAND, this.sidearmWeapon);
                this.sidearmWeapon = prev;
            }
        }
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (this.level() instanceof ServerLevel sl) {
            if (!upgradesInitialized) {
                initSpawnLoadout(sl, sl.getCurrentDifficultyAt(this.blockPosition()).getEffectiveDifficulty(), false);
            }
            liftController.tick(sl);
            wallSiegeController.tick(sl);
            int cast = getCastingTicks();
            if (cast > 0) {
                this.entityData.set(DATA_CASTING_TICKS, cast - 1);
            }
        }
    }

    @Override
    public boolean causeFallDamage(float fallDistance, float multiplier, DamageSource source) {
        if (this.getLiftMode() == GolemLiftMode.SPRING_BOUNCE || this.getLiftMode() == GolemLiftMode.PILLAR_HOP) {
            return false;
        }
        return super.causeFallDamage(fallDistance, multiplier, source);
    }

    @Override
    public void performRangedAttack(LivingEntity target, float pullProgress) {
        if (!(this.level() instanceof ServerLevel sl)) return;
        ItemStack bow = this.getMainHandItem().getItem() instanceof BowItem
                ? this.getMainHandItem()
                : this.sidearmWeapon;
        AbstractArrow arrow = ProjectileUtil.getMobArrow(this, new ItemStack(Items.ARROW), pullProgress, bow);
        double dx = target.getX() - this.getX();
        double dy = target.getY(0.3333333333333333D) - arrow.getY();
        double dz = target.getZ() - this.getZ();
        double horiz = Math.sqrt(dx * dx + dz * dz);
        arrow.setBaseDamage(UmbralMobBalanceHelper.scaleDamage(arrow.getBaseDamage() + getMaxUpgradeTier() * 0.25D));
        arrow.shoot(dx, dy + horiz * 0.2D, dz, 1.6F, (float) (14 - sl.getDifficulty().getId() * 4));
        this.swing(InteractionHand.MAIN_HAND);
        sl.sendParticles(getMaxUpgradeTier() >= 3 ? ParticleTypes.WITCH : ParticleTypes.SMOKE,
                this.getX(), this.getY() + 0.95D, this.getZ(),
                4, 0.16D, 0.12D, 0.16D, 0.02D);
        sl.playSound(null, this.blockPosition(), SoundEvents.SKELETON_SHOOT, SoundSource.HOSTILE, 0.9F, 0.9F);
        sl.addFreshEntity(arrow);
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        boolean hit = super.doHurtTarget(target);
        if (hit && this.level() instanceof ServerLevel sl) {
            if (target instanceof EarthlingEntity earthling) {
                earthling.setMood(EarthlingMood.applyActionDrain(
                        earthling.getMood(), UmbralEnemyLogic.HUSK_HIT_MOOD_PENALTY));
            }
            sl.sendParticles(ParticleTypes.ASH, target.getX(), target.getY() + 0.9, target.getZ(),
                    8, 0.3, 0.3, 0.3, 0.02);
            if (getMaxUpgradeTier() >= 3) {
                sl.sendParticles(ParticleTypes.WITCH, target.getX(), target.getY() + 0.95, target.getZ(),
                        4, 0.2, 0.2, 0.2, 0.02);
            }
        }
        return hit;
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (this.level().isClientSide) {
            int freq = getMaxUpgradeTier() >= 3 ? 6 : 10;
            if (this.random.nextInt(freq) == 0) {
                this.level().addParticle(getMaxUpgradeTier() >= 3 ? ParticleTypes.WITCH : ParticleTypes.SMOKE,
                        this.getX() + (this.random.nextDouble() - 0.5) * 0.45,
                        this.getY() + 0.95,
                        this.getZ() + (this.random.nextDouble() - 0.5) * 0.45,
                        0.0, 0.015, 0.0);
            }
        }
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource damageSource, boolean hitByPlayer) {
        super.dropCustomDeathLoot(level, damageSource, hitByPlayer);
        int maxTier = getMaxUpgradeTier();
        int amethyst = HuskCombatAndUpgradeLogic.computeHuskAmethystCount(maxTier, this.random.nextDouble());
        int copper = HuskCombatAndUpgradeLogic.computeHuskCopperCount(this.random.nextDouble());
        this.spawnAtLocation(new ItemStack(Items.AMETHYST_SHARD, amethyst));
        this.spawnAtLocation(new ItemStack(this.random.nextBoolean() ? Items.COPPER_INGOT : Items.RAW_COPPER, copper));
        this.spawnAtLocation(new ItemStack(Items.COBBLED_DEEPSLATE, 1));
        if (this.random.nextFloat() < 0.50F) {
            this.spawnAtLocation(new ItemStack(this.random.nextBoolean() ? Items.MOSS_BLOCK : Items.VINE, 1));
        }

        int looting = getLootingLevel(level, damageSource);
        if (HuskCombatAndUpgradeLogic.shouldHuskDropEquipment(this.random.nextDouble(), looting)) {
            ItemStack main = this.getMainHandItem();
            if (!main.isEmpty()) {
                ItemStack drop = main.copy();
                if (drop.isDamageableItem() && drop.getMaxDamage() > 8) {
                    drop.setDamageValue(this.random.nextInt(Math.max(1, drop.getMaxDamage() / 2)));
                }
                this.spawnAtLocation(drop);
            }
        }
        if (hasBowEquippedOrSidearm()) {
            this.spawnAtLocation(new ItemStack(Items.ARROW, 2 + this.random.nextInt(4)));
        }
        if (maxTier >= 3 && this.random.nextFloat() < 0.22F) {
            ItemStack catalyst = switch (this.random.nextInt(3)) {
                case 0 -> new ItemStack(Items.IRON_INGOT);
                case 1 -> new ItemStack(Items.GOLD_INGOT);
                default -> new ItemStack(Items.EMERALD);
            };
            this.spawnAtLocation(catalyst);
        }
    }

    protected static int getLootingLevel(ServerLevel level, DamageSource source) {
        ItemStack weapon = source.getWeaponItem();
        if (weapon == null || weapon.isEmpty()) return 0;
        return EnchantmentHelper.getItemEnchantmentLevel(
                level.registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(Enchantments.LOOTING),
                weapon
        );
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean damaged = super.hurt(source, amount);
        if (damaged && this.level() instanceof ServerLevel sl) {
            wallSiegeController.onHurt(sl);
        }
        return damaged;
    }

    @Override
    public void die(DamageSource source) {
        if (this.level() instanceof ServerLevel sl) {
            liftController.releaseAndCleanup(sl);
            wallSiegeController.releaseAndCleanup(sl);
            UmbralChronicleHooks.recordEnemyDefeat(sl, source, "hearthling:hollow_husk");
        }
        super.die(source);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("VitalityTier", getVitalityTier());
        tag.putInt("HasteTier", getHasteTier());
        tag.putInt("AegisTier", getAegisTier());
        tag.putBoolean("UpgradesInit", upgradesInitialized);
        if (!this.sidearmWeapon.isEmpty()) {
            tag.put("SidearmWeapon", this.sidearmWeapon.save(this.registryAccess()));
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.upgradesInitialized = tag.getBoolean("UpgradesInit");
        if (this.upgradesInitialized || tag.contains("VitalityTier")) {
            applyUpgradeTiers(
                    tag.getInt("VitalityTier"),
                    tag.getInt("HasteTier"),
                    tag.getInt("AegisTier"),
                    false
            );
        }
        if (tag.contains("SidearmWeapon")) {
            this.sidearmWeapon = ItemStack.parseOptional(this.registryAccess(), tag.getCompound("SidearmWeapon"));
        } else {
            this.sidearmWeapon = ItemStack.EMPTY;
        }
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.HUSK_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.STONE_HIT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.STONE_BREAK;
    }

    public static boolean isMeleeWeapon(ItemStack stack) {
        return stack != null && !stack.isEmpty()
                && (stack.getItem() instanceof SwordItem || stack.getItem() instanceof AxeItem);
    }

    public static float estimateMeleeDamage(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return 0.0F;
        ItemAttributeModifiers mods = stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
        double bonus = 0.0D;
        for (ItemAttributeModifiers.Entry entry : mods.modifiers()) {
            if (entry.attribute().is(Attributes.ATTACK_DAMAGE) && entry.slot().test(EquipmentSlot.MAINHAND)) {
                if (entry.modifier().operation() == AttributeModifier.Operation.ADD_VALUE) {
                    bonus += entry.modifier().amount();
                }
            }
        }
        return (float) (GuardCombatLogic.UNARMED_SLAM_DAMAGE + bonus);
    }

    private static final class HuskCombatGoal extends Goal {
        private final HollowHuskEntity husk;
        private int attackCooldown = 0;
        private int bowChargeTicks = 0;
        private int liftCheckCooldown = 0;

        HuskCombatGoal(HollowHuskEntity husk) {
            this.husk = husk;
            this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity target = husk.getTarget();
            return target != null && target.isAlive();
        }

        @Override
        public boolean canContinueToUse() {
            LivingEntity target = husk.getTarget();
            return target != null && target.isAlive() && husk.distanceToSqr(target) <= 34.0D * 34.0D;
        }

        @Override
        public void stop() {
            husk.setAimingBow(false);
            bowChargeTicks = 0;
            husk.getNavigation().stop();
            if (husk.level() instanceof ServerLevel sl) {
                husk.wallSiegeController.clearActivePlan(sl);
            }
        }

        @Override
        public void tick() {
            if (!(husk.level() instanceof ServerLevel sl)) return;
            LivingEntity target = husk.getTarget();
            if (target == null || !target.isAlive()) return;

            if (attackCooldown > 0) attackCooldown--;
            if (liftCheckCooldown > 0) liftCheckCooldown--;

            husk.getLookControl().setLookAt(target, 30.0F, 30.0F);
            double distSq = husk.distanceToSqr(target);
            boolean hasLos = husk.hasLineOfSight(target);
            boolean hasBow = husk.hasBowEquippedOrSidearm();
            boolean hasMelee = husk.hasMeleeEquippedOrSidearm();

            HuskWeaponMode mode = HuskCombatAndUpgradeLogic.selectAttackMode(hasBow, hasMelee, distSq, hasLos);

            if (mode == HuskWeaponMode.RANGED_BOW) {
                husk.swapToWeapon(true);
                husk.setAimingBow(true);

                // Maintain spacing or get high ground with Earthen Pillar if obstructed
                if (distSq < 7.0D * 7.0D) {
                    Vec3 away = husk.position().subtract(target.position()).normalize().scale(4.0D);
                    husk.getNavigation().moveTo(husk.getX() + away.x, husk.getY(), husk.getZ() + away.z, 1.05D);
                } else if (distSq > 15.0D * 15.0D) {
                    husk.getNavigation().moveTo(target, 1.08D);
                } else {
                    husk.getNavigation().stop();
                }

                bowChargeTicks++;
                int fireThreshold = HuskCombatAndUpgradeLogic.computeAttackCooldownTicks(32, husk.getHasteTier());
                if (bowChargeTicks >= fireThreshold && attackCooldown <= 0) {
                    husk.performRangedAttack(target, 1.0F);
                    bowChargeTicks = 0;
                    attackCooldown = fireThreshold;
                }
                return;
            }

            husk.setAimingBow(false);
            bowChargeTicks = 0;

            if (mode == HuskWeaponMode.MELEE_WEAPON) {
                husk.swapToWeapon(false);
            }

            // Try high-ground Earthen Pillar if carrying a Bow and LOS is blocked
            if (hasBow && !hasLos && liftCheckCooldown <= 0) {
                liftCheckCooldown = 20;
                if (husk.liftController.tryElevateForHighGround(sl, target)) {
                    return;
                }
            }

            // Tactical Shadow-Vine Rope yank on fleeing/mid-range targets
            if (husk.liftController.tryVineYankTarget(sl, target, mode)) {
                husk.triggerCastingTicks(10);
            }

            // Traversal skills (Earthen Pillar climb, Shadow-Vine grapple, Fence vault) when chasing
            if (liftCheckCooldown <= 0 && !husk.liftController.isControllingMovement()
                    && !husk.wallSiegeController.isActivelyMining()
                    && !husk.wallSiegeController.isBuildingStairs()) {
                liftCheckCooldown = 16;
                if (husk.liftController.tryVaultFenceToward(sl, target.position())
                        || (target.getY() - husk.getY() > 1.5D || husk.horizontalCollision)) {
                    husk.liftController.tryLiftToward(sl, target.position());
                }
            }

            if (!husk.liftController.isControllingMovement()) {
                if (husk.wallSiegeController.trySiegeStep(sl, target, husk.getHasteTier())) {
                    return;
                }
                husk.getNavigation().moveTo(target, 1.12D);
            }

            if (distSq <= HuskCombatAndUpgradeLogic.MELEE_REACH_SQ && attackCooldown <= 0) {
                husk.swing(InteractionHand.MAIN_HAND);
                husk.doHurtTarget(target);
                attackCooldown = HuskCombatAndUpgradeLogic.computeAttackCooldownTicks(22, husk.getHasteTier());
            }
        }
    }
}

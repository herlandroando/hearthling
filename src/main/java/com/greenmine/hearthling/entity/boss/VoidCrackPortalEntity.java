package com.greenmine.hearthling.entity.boss;

import com.greenmine.hearthling.entity.enemy.HollowHuskEntity;
import com.greenmine.hearthling.entity.enemy.UmbralMobBalanceHelper;
import com.greenmine.hearthling.registry.ModEntities;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.entity.PartEntity;

import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * Non-mob dimensional rift opened when The Void Weaver vanishes every 15% HP lost.
 * Infinitely summons Tier 4-5 Hollow Husks (capped) until all 3 orbiting Void Seal Anchors
 * (multipart {@link PartEntity} hitboxes) are shattered by melee or ranged attacks.
 * Once the final seal snaps, the rift enters a 16-tick implosion that knocks back nearby
 * portal-spawned Husks and calls The Void Weaver back into the arena.
 */
public final class VoidCrackPortalEntity extends LivingEntity {
    public static final String PORTAL_HUSK_TAG = "hearthling:void_portal_husk";

    private static final EntityDataAccessor<Integer> DATA_STAGE_INDEX =
            SynchedEntityData.defineId(VoidCrackPortalEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_SEAL_MASK =
            SynchedEntityData.defineId(VoidCrackPortalEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_OPEN_TICKS =
            SynchedEntityData.defineId(VoidCrackPortalEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_IMPLODE_TICKS =
            SynchedEntityData.defineId(VoidCrackPortalEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_RECOIL_TICKS =
            SynchedEntityData.defineId(VoidCrackPortalEntity.class, EntityDataSerializers.INT);

    private final VoidSealPart[] sealParts;

    private UUID ownerBossUuid;
    private int stageIndex = 0;
    private int spawnCooldownTicks = 30;
    private long lastHintGameTime = -100L;
    private boolean notifiedBossClosed = false;
    private boolean configScaled = false;

    public VoidCrackPortalEntity(EntityType<? extends LivingEntity> type, Level level) {
        super(type, level);
        this.setNoGravity(true);
        this.sealParts = new VoidSealPart[VoidWeaverPhaseLogic.CRACK_PORTAL_SEAL_COUNT];
        for (int i = 0; i < this.sealParts.length; i++) {
            this.sealParts[i] = new VoidSealPart(this, i);
        }
        this.setId(ENTITY_COUNTER.getAndAdd(this.sealParts.length + 1) + 1);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return LivingEntity.createLivingAttributes()
                .add(Attributes.MAX_HEALTH, VoidWeaverPhaseLogic.CRACK_PORTAL_MAX_HEALTH)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0D)
                .add(Attributes.ARMOR, 0.0D);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_STAGE_INDEX, 0);
        builder.define(DATA_SEAL_MASK, VoidWeaverPhaseLogic.CRACK_PORTAL_INITIAL_SEAL_MASK);
        builder.define(DATA_OPEN_TICKS, 0);
        builder.define(DATA_IMPLODE_TICKS, 0);
        builder.define(DATA_RECOIL_TICKS, 0);
    }

    @Override
    public void setId(int id) {
        super.setId(id);
        if (this.sealParts != null) {
            for (int i = 0; i < this.sealParts.length; i++) {
                this.sealParts[i].setId(id + i + 1);
            }
        }
    }

    @Override
    public boolean isMultipartEntity() {
        return true;
    }

    @Override
    public PartEntity<?>[] getParts() {
        return this.sealParts;
    }

    public void initializePortal(UUID ownerBossUuid, int stageIndex) {
        this.ownerBossUuid = ownerBossUuid;
        this.stageIndex = Math.max(0, stageIndex);
        this.entityData.set(DATA_STAGE_INDEX, this.stageIndex);
        this.entityData.set(DATA_SEAL_MASK, VoidWeaverPhaseLogic.CRACK_PORTAL_INITIAL_SEAL_MASK);
        this.entityData.set(DATA_OPEN_TICKS, 0);
        this.entityData.set(DATA_IMPLODE_TICKS, 0);
        this.entityData.set(DATA_RECOIL_TICKS, 0);
        this.spawnCooldownTicks = 30;
    }

    public int getStageIndex() {
        return this.entityData.get(DATA_STAGE_INDEX);
    }

    public int getSealMask() {
        return this.entityData.get(DATA_SEAL_MASK);
    }

    public int getRemainingSealCount() {
        return VoidWeaverPhaseLogic.countRemainingSeals(getSealMask());
    }

    public int getOpenTicks() {
        return this.entityData.get(DATA_OPEN_TICKS);
    }

    public float getOpenProgress(float partialTick) {
        float t = Math.min(VoidWeaverPhaseLogic.CRACK_PORTAL_OPEN_TICKS, getOpenTicks() + partialTick);
        return Math.max(0.0F, Math.min(1.0F, t / (float) VoidWeaverPhaseLogic.CRACK_PORTAL_OPEN_TICKS));
    }

    public int getImplodeTicks() {
        return this.entityData.get(DATA_IMPLODE_TICKS);
    }

    public boolean isImploding() {
        return getImplodeTicks() > 0;
    }

    public boolean isFullyCollapsed() {
        return this.notifiedBossClosed || getImplodeTicks() >= VoidWeaverPhaseLogic.CRACK_PORTAL_IMPLODE_TICKS;
    }

    public float getImplodeProgress(float partialTick) {
        int ticks = getImplodeTicks();
        if (ticks <= 0) return 0.0F;
        return Math.max(0.0F, Math.min(1.0F, (ticks - 1 + partialTick) / (float) VoidWeaverPhaseLogic.CRACK_PORTAL_IMPLODE_TICKS));
    }

    public int getRecoilTicks() {
        return this.entityData.get(DATA_RECOIL_TICKS);
    }

    public float getInstability() {
        if (isImploding()) return 1.0F;
        return VoidWeaverPhaseLogic.computePortalInstability(getRemainingSealCount());
    }

    public UUID getOwnerBossUuid() {
        return ownerBossUuid;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public void push(Entity entity) {
        // Anchored dimensional rift
    }

    @Override
    public boolean causeFallDamage(float fallDistance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    public boolean canBeSeenByAnyone() {
        return false;
    }

    @Override
    protected void tickDeath() {
        // Dimensional rifts never tip over or poof like a slain mob
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        Entity attacker = source.getEntity();
        if (attacker instanceof VoidWeaverEntity
                || attacker instanceof HollowHuskEntity
                || attacker instanceof VoidCrackPortalEntity) {
            return false;
        }
        if (this.level().isClientSide || isImploding()) {
            return false;
        }
        if (source.isCreativePlayer() && this.level() instanceof ServerLevel sl) {
            // Creative players can still clear a rift directly with a single click or /kill
            forceCollapseInstantForDebug(sl);
            return true;
        }
        if (this.level() instanceof ServerLevel sl) {
            // Core tear deflects direct hits — players must shatter the orbiting Void Seal Anchors
            this.entityData.set(DATA_RECOIL_TICKS, Math.max(getRecoilTicks(), 6));
            sl.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.HOSTILE, 0.9f, 0.72f);
            sl.sendParticles(ParticleTypes.REVERSE_PORTAL,
                    this.getX(), this.getY() + 1.4, this.getZ(),
                    14, 0.45, 0.7, 0.45, 0.08);
            if (attacker instanceof ServerPlayer sp) {
                long now = sl.getGameTime();
                if (now - lastHintGameTime >= 30L) {
                    lastHintGameTime = now;
                    sp.displayClientMessage(
                            Component.translatable("msg.hearthling.void_crack_hit_seals").withStyle(ChatFormatting.LIGHT_PURPLE),
                            true
                    );
                }
            }
        }
        return false;
    }

    /**
     * Shatters a single orbiting Void Seal Anchor. Safe to call repeatedly for the same index.
     */
    public boolean shatterSeal(int sealIndex, DamageSource source) {
        if (!(this.level() instanceof ServerLevel sl) || !this.isAlive() || isImploding()) {
            return false;
        }
        int currentMask = getSealMask();
        if (!VoidWeaverPhaseLogic.isSealIntact(currentMask, sealIndex)) {
            return false;
        }
        Entity attacker = source.getEntity();
        if (attacker instanceof VoidWeaverEntity
                || attacker instanceof HollowHuskEntity
                || attacker instanceof VoidCrackPortalEntity) {
            return false;
        }

        int newMask = VoidWeaverPhaseLogic.breakSealBit(currentMask, sealIndex);
        this.entityData.set(DATA_SEAL_MASK, newMask);
        this.entityData.set(DATA_RECOIL_TICKS, VoidWeaverPhaseLogic.CRACK_PORTAL_RECOIL_TICKS);

        VoidSealPart part = this.sealParts[sealIndex];
        double ax = part.getX();
        double ay = part.getY() + part.getBbHeight() * 0.5D;
        double az = part.getZ();

        int remaining = VoidWeaverPhaseLogic.countRemainingSeals(newMask);
        int broken = VoidWeaverPhaseLogic.CRACK_PORTAL_SEAL_COUNT - remaining;
        float pitch = 0.85F + broken * 0.22F;

        sl.playSound(null, part.blockPosition(), SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.HOSTILE, 1.2f, pitch);
        sl.playSound(null, this.blockPosition(), SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(), SoundSource.HOSTILE, 0.9f, pitch);
        sl.sendParticles(
                new ItemParticleOption(ParticleTypes.ITEM, new ItemStack(Items.AMETHYST_SHARD)),
                ax, ay, az, 20, 0.25, 0.25, 0.25, 0.14
        );
        sl.sendParticles(ParticleTypes.WITCH, ax, ay, az, 16, 0.3, 0.3, 0.3, 0.08);
        sl.sendParticles(ParticleTypes.END_ROD, ax, ay, az, 8, 0.2, 0.2, 0.2, 0.06);

        // Emit snapped-tether spark line from broken anchor back to rift core
        double cx = this.getX();
        double cy = this.getY() + 1.5D;
        double cz = this.getZ();
        for (int s = 1; s <= 5; s++) {
            double t = s / 6.0D;
            sl.sendParticles(ParticleTypes.END_ROD,
                    ax + (cx - ax) * t, ay + (cy - ay) * t, az + (cz - az) * t,
                    1, 0.05, 0.05, 0.05, 0.02);
        }

        if (remaining > 0) {
            if (attacker instanceof ServerPlayer sp) {
                sp.displayClientMessage(
                        Component.translatable("msg.hearthling.void_crack_seal_broken", remaining)
                                .withStyle(ChatFormatting.LIGHT_PURPLE),
                        true
                );
            }
        } else {
            beginImplosion(sl);
        }
        return true;
    }

    private void beginImplosion(ServerLevel sl) {
        this.entityData.set(DATA_IMPLODE_TICKS, 1);
        this.entityData.set(DATA_RECOIL_TICKS, VoidWeaverPhaseLogic.CRACK_PORTAL_RECOIL_TICKS);
        sl.playSound(null, this.blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.HOSTILE, 1.15f, 1.25f);
        sl.sendParticles(ParticleTypes.REVERSE_PORTAL,
                this.getX(), this.getY() + 1.4, this.getZ(),
                40, 0.9, 1.1, 0.9, 0.14);
    }

    private void finishImplosion(ServerLevel sl) {
        if (this.notifiedBossClosed) {
            return;
        }
        this.notifiedBossClosed = true;

        sl.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.HOSTILE, 1.35f, 0.6f);
        sl.playSound(null, this.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 0.9f, 1.25f);
        sl.sendParticles(ParticleTypes.REVERSE_PORTAL,
                this.getX(), this.getY() + 1.4, this.getZ(),
                56, 0.8, 1.1, 0.8, 0.22);
        sl.sendParticles(ParticleTypes.END_ROD,
                this.getX(), this.getY() + 1.4, this.getZ(),
                24, 0.7, 0.9, 0.7, 0.16);
        sl.sendParticles(
                new ItemParticleOption(ParticleTypes.ITEM, new ItemStack(Items.AMETHYST_SHARD)),
                this.getX(), this.getY() + 1.4, this.getZ(),
                26, 0.6, 0.8, 0.6, 0.18
        );

        // Reward sealing the rift with a shockwave pushing back nearby portal-spawned Husks
        double r = VoidWeaverPhaseLogic.CRACK_PORTAL_IMPLOSION_KNOCKBACK_RADIUS;
        AABB blastBox = this.getBoundingBox().inflate(r, 4.0D, r);
        for (HollowHuskEntity husk : sl.getEntitiesOfClass(HollowHuskEntity.class, blastBox,
                h -> h.isAlive() && h.getTags().contains(PORTAL_HUSK_TAG))) {
            Vec3 push = husk.position().subtract(this.position());
            double horiz = Math.max(0.1D, Math.hypot(push.x, push.z));
            if (horiz <= r) {
                double strength = 1.05D * (1.0D - (horiz / (r * 1.45D)));
                husk.push((push.x / horiz) * strength, 0.38D, (push.z / horiz) * strength);
                husk.hurtMarked = true;
            }
        }

        if (ownerBossUuid != null && sl.getEntity(ownerBossUuid) instanceof VoidWeaverEntity boss) {
            boss.onCrackPortalClosed(this.getUUID());
        }
        this.discard();
    }

    /**
     * Immediately shatters all remaining seals and completes implosion (used by creative hits & automated verifiers).
     */
    public void forceCollapseInstantForDebug(ServerLevel sl) {
        this.entityData.set(DATA_SEAL_MASK, 0);
        this.entityData.set(DATA_IMPLODE_TICKS, VoidWeaverPhaseLogic.CRACK_PORTAL_IMPLODE_TICKS);
        finishImplosion(sl);
    }

    @Override
    public void tick() {
        super.tick();
        this.setDeltaMovement(Vec3.ZERO);

        int openTicks = getOpenTicks();
        if (!this.level().isClientSide) {
            if (openTicks < VoidWeaverPhaseLogic.CRACK_PORTAL_OPEN_TICKS) {
                this.entityData.set(DATA_OPEN_TICKS, openTicks + 1);
            }
            int recoil = getRecoilTicks();
            if (recoil > 0) {
                this.entityData.set(DATA_RECOIL_TICKS, recoil - 1);
            }
        }

        updateSealPartPositions();

        if (this.level().isClientSide) {
            spawnClientAmbientParticles();
            return;
        }

        if (!(this.level() instanceof ServerLevel sl) || !this.isAlive()) {
            return;
        }
        if (!this.configScaled) {
            this.configScaled = true;
            UmbralMobBalanceHelper.applyConfigAttributeMultipliers(this, true);
        }

        if (isImploding()) {
            int nextImplode = getImplodeTicks() + 1;
            this.entityData.set(DATA_IMPLODE_TICKS, nextImplode);
            if (nextImplode >= VoidWeaverPhaseLogic.CRACK_PORTAL_IMPLODE_TICKS) {
                finishImplosion(sl);
            }
            return;
        }

        if (getRemainingSealCount() <= 0) {
            beginImplosion(sl);
            return;
        }

        if (--spawnCooldownTicks <= 0) {
            spawnCooldownTicks = VoidWeaverPhaseLogic.CRACK_PORTAL_SPAWN_INTERVAL_TICKS;
            trySpawnHighTierHusk(sl);
        }
    }

    private void updateSealPartPositions() {
        float openProgress = getOpenProgress(0.0F);
        float instab = getInstability();
        int mask = getSealMask();
        for (int i = 0; i < this.sealParts.length; i++) {
            VoidSealPart part = this.sealParts[i];
            double[] offset = VoidWeaverPhaseLogic.computeSealAnchorOffset(i, this.tickCount, openProgress, instab);
            double px = this.getX() + offset[0];
            double py = this.getY() + offset[1] - part.getBbHeight() * 0.5D;
            double pz = this.getZ() + offset[2];
            part.xo = part.getX();
            part.yo = part.getY();
            part.zo = part.getZ();
            part.xOld = part.getX();
            part.yOld = part.getY();
            part.zOld = part.getZ();
            part.setPos(px, py, pz);
            part.setActive(VoidWeaverPhaseLogic.isSealIntact(mask, i) && !isImploding() && openProgress >= 0.45F);
        }
    }

    private void spawnClientAmbientParticles() {
        if (isImploding()) {
            // Pull particles violently inward toward the collapsing slit
            for (int i = 0; i < 4; i++) {
                double ang = this.random.nextDouble() * Math.PI * 2.0;
                double rad = 1.6 + this.random.nextDouble() * 1.4;
                double px = this.getX() + Math.cos(ang) * rad;
                double py = this.getY() + 0.5 + this.random.nextDouble() * 2.0;
                double pz = this.getZ() + Math.sin(ang) * rad;
                this.level().addParticle(ParticleTypes.REVERSE_PORTAL,
                        px, py, pz,
                        (this.getX() - px) * 0.16,
                        ((this.getY() + 1.5) - py) * 0.16,
                        (this.getZ() - pz) * 0.16);
            }
            return;
        }
        float instab = getInstability();
        int step = instab > 0.6F ? 1 : 2;
        if (this.tickCount % step == 0) {
            this.level().addParticle(ParticleTypes.REVERSE_PORTAL,
                    this.getX() + (this.random.nextDouble() - 0.5) * 0.9,
                    this.getY() + 0.3 + this.random.nextDouble() * 2.1,
                    this.getZ() + (this.random.nextDouble() - 0.5) * 0.9,
                    0.0, 0.04, 0.0);
            this.level().addParticle(ParticleTypes.WITCH,
                    this.getX() + (this.random.nextDouble() - 0.5) * 0.6,
                    this.getY() + 0.5 + this.random.nextDouble() * 1.8,
                    this.getZ() + (this.random.nextDouble() - 0.5) * 0.6,
                    0.0, 0.02 + instab * 0.03, 0.0);
        }
    }

    private void trySpawnHighTierHusk(ServerLevel sl) {
        AABB arenaBox = this.getBoundingBox().inflate(28.0D, 12.0D, 28.0D);
        List<HollowHuskEntity> livePortalHusks = sl.getEntitiesOfClass(
                HollowHuskEntity.class,
                arenaBox,
                h -> h.isAlive() && h.getTags().contains(PORTAL_HUSK_TAG)
        );
        if (livePortalHusks.size() >= VoidWeaverPhaseLogic.CRACK_PORTAL_MAX_LIVE_HUSKS) {
            return;
        }

        HollowHuskEntity husk = ModEntities.HOLLOW_HUSK.get().create(sl);
        if (husk == null) return;

        double angle = this.random.nextDouble() * Math.PI * 2.0;
        double spawnX = this.getX() + Math.cos(angle) * 1.4;
        double spawnZ = this.getZ() + Math.sin(angle) * 1.4;
        husk.moveTo(spawnX, this.getY(), spawnZ, (float) (this.random.nextDouble() * 360.0), 0.0F);
        husk.initSpawnLoadout(sl, sl.getCurrentDifficultyAt(this.blockPosition()).getEffectiveDifficulty(), true);

        int highTier = this.stageIndex >= 3 ? 5 : 4;
        husk.applyUpgradeTiers(highTier, highTier, highTier, true);
        if (husk.getMainHandItem().is(Items.IRON_SWORD) || husk.getMainHandItem().is(Items.STONE_SWORD)) {
            husk.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(highTier >= 5 ? Items.NETHERITE_SWORD : Items.DIAMOND_SWORD));
            husk.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
        } else if (husk.getMainHandItem().is(Items.IRON_AXE) || husk.getMainHandItem().is(Items.STONE_AXE)) {
            husk.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.DIAMOND_AXE));
            husk.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
        }
        husk.addTag(PORTAL_HUSK_TAG);
        sl.addFreshEntity(husk);

        sl.playSound(null, this.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 0.9f, 0.7f);
        sl.sendParticles(ParticleTypes.WITCH, spawnX, this.getY() + 1.0, spawnZ, 22, 0.5, 0.8, 0.5, 0.06);
    }

    @Override
    public void die(DamageSource source) {
        if (!notifiedBossClosed && this.level() instanceof ServerLevel sl) {
            finishImplosion(sl);
            return;
        }
        super.die(source);
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!notifiedBossClosed && reason != RemovalReason.UNLOADED_TO_CHUNK && reason != RemovalReason.UNLOADED_WITH_PLAYER
                && this.level() instanceof ServerLevel sl && ownerBossUuid != null
                && sl.getEntity(ownerBossUuid) instanceof VoidWeaverEntity boss) {
            notifiedBossClosed = true;
            boss.onCrackPortalClosed(this.getUUID());
        }
        super.remove(reason);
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
        // Rift portals have no equipment slots
    }

    @Override
    public HumanoidArm getMainArm() {
        return HumanoidArm.RIGHT;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (ownerBossUuid != null) {
            tag.putUUID("OwnerBoss", ownerBossUuid);
        }
        tag.putInt("StageIndex", stageIndex);
        tag.putInt("SpawnCd", spawnCooldownTicks);
        tag.putInt("SealMask", getSealMask());
        tag.putInt("OpenTicks", getOpenTicks());
        tag.putInt("ImplodeTicks", getImplodeTicks());
        tag.putBoolean("ConfigScaled", configScaled);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.hasUUID("OwnerBoss")) {
            this.ownerBossUuid = tag.getUUID("OwnerBoss");
        }
        this.stageIndex = Math.max(0, tag.getInt("StageIndex"));
        this.entityData.set(DATA_STAGE_INDEX, this.stageIndex);
        this.spawnCooldownTicks = Math.max(10, tag.getInt("SpawnCd"));
        int loadedMask = tag.contains("SealMask")
                ? (tag.getInt("SealMask") & VoidWeaverPhaseLogic.CRACK_PORTAL_INITIAL_SEAL_MASK)
                : VoidWeaverPhaseLogic.CRACK_PORTAL_INITIAL_SEAL_MASK;
        this.entityData.set(DATA_SEAL_MASK, loadedMask);
        this.entityData.set(DATA_OPEN_TICKS, Math.max(0, tag.getInt("OpenTicks")));
        this.entityData.set(DATA_IMPLODE_TICKS, Math.max(0, tag.getInt("ImplodeTicks")));
        this.configScaled = tag.getBoolean("ConfigScaled");
    }

    /**
     * Multipart hitbox representing one orbiting Void Seal Anchor crystal.
     * Supports both melee strikes and ranged projectiles (bows, crossbows, tridents).
     */
    public static final class VoidSealPart extends PartEntity<VoidCrackPortalEntity> {
        private static final EntityDimensions SEAL_DIMS = EntityDimensions.fixed(0.68F, 0.68F);

        private final int sealIndex;
        private boolean active = true;

        public VoidSealPart(VoidCrackPortalEntity parent, int sealIndex) {
            super(parent);
            this.sealIndex = sealIndex;
            this.refreshDimensions();
        }

        public int getSealIndex() {
            return sealIndex;
        }

        public void setActive(boolean active) {
            this.active = active;
        }

        @Override
        protected void defineSynchedData(SynchedEntityData.Builder builder) {
            // State is synced on the parent VoidCrackPortalEntity
        }

        @Override
        protected void readAdditionalSaveData(CompoundTag tag) {
            // Persisted on parent
        }

        @Override
        protected void addAdditionalSaveData(CompoundTag tag) {
            // Persisted on parent
        }

        @Override
        public boolean isPickable() {
            return this.active && this.getParent().isAlive() && !this.getParent().isImploding();
        }

        @Override
        public boolean isPushable() {
            return false;
        }

        @Override
        public boolean shouldBeSaved() {
            return false;
        }

        @Override
        public boolean is(Entity entity) {
            return this == entity || this.getParent() == entity;
        }

        @Override
        public EntityDimensions getDimensions(Pose pose) {
            return SEAL_DIMS;
        }

        @Override
        public boolean hurt(DamageSource source, float amount) {
            if (!this.active) {
                return false;
            }
            return this.getParent().shatterSeal(this.sealIndex, source);
        }
    }
}

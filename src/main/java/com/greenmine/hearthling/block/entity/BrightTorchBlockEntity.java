package com.greenmine.hearthling.block.entity;

import com.greenmine.hearthling.block.BrightTorchBlock;
import com.greenmine.hearthling.config.EarthlingServerConfig;
import com.greenmine.hearthling.earthling.task.HostileTargetHelper;
import com.greenmine.hearthling.entity.EarthlingEntity;
import com.greenmine.hearthling.entity.EarthlingMood;
import com.greenmine.hearthling.entity.enemy.HollowHuskEntity;
import com.greenmine.hearthling.entity.enemy.UmbralEnemyLogic;
import com.greenmine.hearthling.item.RuneStoneItem;
import com.greenmine.hearthling.network.S2CEarthlingAlertPacket;
import com.greenmine.hearthling.registry.ModBlockEntities;
import com.greenmine.hearthling.registry.ModEntities;
import com.greenmine.hearthling.settlement.BrightTorchRecord;
import com.greenmine.hearthling.settlement.EarthlingRecord;
import com.greenmine.hearthling.settlement.GuardDutyMode;
import com.greenmine.hearthling.settlement.PlayerSettlement;
import com.greenmine.hearthling.settlement.SettlementSavedData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;
import java.util.UUID;

/**
 * Lightweight Bright Torch block entity (ticks every 100 ticks / 5s, staggered by position):
 * - No 28-block mob taunt or pathfinding spam.
 * - Slowly consumes fuel/HP (slowed when a Guard-duty Earthling is stationed nearby).
 * - Opportunistically registers hits from monsters already within 2.6 blocks.
 * - Extinguishes in-place at 0 HP and triggers a localized Shadow Surge if unguarded.
 */
public final class BrightTorchBlockEntity extends BlockEntity {
    public static final int TICK_INTERVAL = 100; // 5 seconds
    public static final double ATTACK_REACH_SQ = 2.6D * 2.6D;
    private static final double GUARD_STABILIZE_RANGE_SQ = 32.0D * 32.0D;

    private UUID ownerUuid;
    private int tickCounter = 0;
    private int lastKnownFuel = BrightTorchRecord.DEFAULT_MAX_HP;
    private long lastDamageTick = -100L;
    private long lastAlertTick = -200L;

    public BrightTorchBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.BRIGHT_TORCH.get(), pos, state);
    }

    public UUID getOwnerUuid() { return ownerUuid; }
    public void setOwnerUuid(UUID ownerUuid) {
        this.ownerUuid = ownerUuid;
        setChanged();
    }

    public int getLastKnownFuel() { return lastKnownFuel; }
    public void setLastKnownFuel(int lastKnownFuel) {
        int clamped = Math.max(0, Math.min(BrightTorchRecord.DEFAULT_MAX_HP, lastKnownFuel));
        if (this.lastKnownFuel != clamped) {
            this.lastKnownFuel = clamped;
            setChanged();
        }
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, BrightTorchBlockEntity be) {
        if (!(level instanceof ServerLevel sl)) return;
        be.tickCounter++;
        int stagger = Math.abs(pos.hashCode()) % TICK_INTERVAL;
        if ((be.tickCounter + stagger) % TICK_INTERVAL != 0) return;
        if (!state.getValue(BrightTorchBlock.LIT)) return;

        String dim = sl.dimension().location().toString();
        SettlementSavedData data = SettlementSavedData.get(sl.getServer());
        SettlementSavedData.TorchOwnerMatch match = data.findBrightTorchAt(dim, pos);
        if (match == null) {
            if (be.ownerUuid != null) {
                PlayerSettlement ps = data.getOrCreate(be.ownerUuid);
                BrightTorchRecord rec = ps.registerBrightTorch(dim, pos);
                rec.setHp(be.lastKnownFuel);
                data.setDirty();
                match = new SettlementSavedData.TorchOwnerMatch(ps, rec);
            } else {
                return;
            }
        }

        BrightTorchRecord torch = match.torch();
        PlayerSettlement settlement = match.settlement();
        if (torch.isDestroyed()) {
            be.setLastKnownFuel(0);
            sl.setBlock(pos, state.setValue(BrightTorchBlock.LIT, false), Block.UPDATE_ALL);
            return;
        }

        long gameTime = sl.getGameTime();
        boolean hasNearbyGuard = hasNearbyActiveGuardRecord(settlement, dim, pos);

        // 1. Slow fuel burnout (per 5-second interval; Eternal Flame disables decay when Totem awakened)
        double decayPerMin = settlement.isTotemAwakened() ? 0.0D : EarthlingServerConfig.getBrightTorchDecayHpPerMinute();
        if (decayPerMin > 0.0) {
            double decay = decayPerMin * (TICK_INTERVAL / 1200.0D);
            if (hasNearbyGuard) {
                decay *= EarthlingServerConfig.getBrightTorchGuardedDecayMultiplier();
            }
            if (decay > 0.0) {
                int prevRadius = torch.getEffectiveRadius();
                boolean extinguished = torch.damage((float) decay);
                be.setLastKnownFuel(Math.round(torch.getHp()));
                data.setDirty();
                if (extinguished) {
                    handleTorchExtinguished(sl, pos, state, settlement, be, hasNearbyGuard);
                    return;
                }
                if (torch.getEffectiveRadius() != prevRadius) {
                    syncOwnerSnapshot(sl, settlement.getOwnerUuid());
                }
            }
        }

        // 2. Opportunistic close-range hostile hit (no luring or wide entity scan)
        AABB meleeBox = new AABB(pos).inflate(2.6D, 2.0D, 2.6D);
        List<LivingEntity> closeHostiles = sl.getEntitiesOfClass(LivingEntity.class, meleeBox,
                e -> HostileTargetHelper.isTorchAttackerCandidate(settlement, e));
        if (!closeHostiles.isEmpty() && gameTime - be.lastDamageTick >= 30L) {
            LivingEntity primaryAttacker = closeHostiles.get(0);
            float dmg = 3.0f;
            if (primaryAttacker.getAttribute(Attributes.ATTACK_DAMAGE) != null) {
                dmg = Math.max(2.0f, (float) primaryAttacker.getAttributeValue(Attributes.ATTACK_DAMAGE));
            }
            boolean extinguished = torch.damage(dmg);
            be.setLastKnownFuel(Math.round(torch.getHp()));
            data.setDirty();
            be.lastDamageTick = gameTime;

            sl.sendParticles(ParticleTypes.LAVA, pos.getX() + 0.5, pos.getY() + 0.8, pos.getZ() + 0.5,
                    8, 0.25, 0.25, 0.25, 0.04);
            sl.playSound(null, pos, SoundEvents.WOOD_HIT, SoundSource.BLOCKS, 0.9f, 0.8f);

            if (extinguished) {
                handleTorchExtinguished(sl, pos, state, settlement, be, hasNearbyGuard);
                return;
            }

            // Alert nearby Guards owned by this player
            AABB guardScan = new AABB(pos).inflate(32.0D, 16.0D, 32.0D);
            List<EarthlingEntity> guards = sl.getEntitiesOfClass(EarthlingEntity.class, guardScan,
                    e -> e.isAlive() && settlement.getOwnerUuid().equals(e.getOwnerUuid()));
            for (EarthlingEntity g : guards) {
                g.notifyTorchUnderAttack(pos, primaryAttacker);
            }

            if (gameTime - be.lastAlertTick >= 160L) {
                be.lastAlertTick = gameTime;
                notifyOwner(sl, settlement.getOwnerUuid(),
                        Component.translatable("alert.hearthling.bright_torch_attacked",
                                pos.getX(), pos.getY(), pos.getZ(), Math.round(torch.getHp()), Math.round(torch.getMaxHp())),
                        false);
            }
        }
    }

    private static boolean hasNearbyActiveGuardRecord(PlayerSettlement settlement, String dim, BlockPos pos) {
        for (EarthlingRecord rec : settlement.getEarthlings()) {
            if (rec.getStatus() != EarthlingRecord.Status.ACTIVE) continue;
            if (!dim.equals(rec.getLastDimension())) continue;
            boolean isGuard = rec.getGuardDutyMode() != GuardDutyMode.NONE
                    || rec.getAssignedWorkAreaIds().stream()
                    .map(settlement::getWorkArea)
                    .anyMatch(w -> w != null && w.getType() == com.greenmine.hearthling.settlement.WorkAreaType.GUARD);
            if (!isGuard) continue;
            if (rec.getLastPos().distSqr(pos) <= GUARD_STABILIZE_RANGE_SQ) {
                return true;
            }
        }
        return false;
    }

    private static void handleTorchExtinguished(
            ServerLevel sl,
            BlockPos pos,
            BlockState state,
            PlayerSettlement settlement,
            BrightTorchBlockEntity be,
            boolean hasNearbyGuard
    ) {
        be.setLastKnownFuel(0);
        sl.setBlock(pos, state.setValue(BrightTorchBlock.LIT, false), Block.UPDATE_ALL);
        sl.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.9f, 0.9f);
        sl.sendParticles(ParticleTypes.SMOKE, pos.getX() + 0.5, pos.getY() + 0.85, pos.getZ() + 0.5,
                14, 0.25, 0.25, 0.25, 0.03);

        notifyOwner(sl, settlement.getOwnerUuid(),
                Component.translatable("alert.hearthling.bright_torch_destroyed",
                        pos.getX(), pos.getY(), pos.getZ()), true);

        if (!EarthlingServerConfig.isBrightTorchShadowSurgeEnabled() || settlement.isTotemAwakened()) {
            syncOwnerSnapshot(sl, settlement.getOwnerUuid());
            return;
        }

        settlement.getChronicle().recordShadowSurge();
        SettlementSavedData.get(sl.getServer()).setDirty();
        syncOwnerSnapshot(sl, settlement.getOwnerUuid());

        // Mood shock to nearby owned Earthlings
        UUID ownerId = settlement.getOwnerUuid();
        List<EarthlingEntity> nearbyWorkers = sl.getEntities(
                ModEntities.EARTHLING.get(),
                new AABB(pos).inflate(24.0D, 12.0D, 24.0D),
                e -> e.isAlive() && ownerId.equals(e.getOwnerUuid())
        );
        for (EarthlingEntity worker : nearbyWorkers) {
            worker.setMood(EarthlingMood.clamp(worker.getMood() - 15.0f));
            worker.showSpeechBubble("The torch went out!", EarthlingEntity.SpeechStyle.SCARED_BLUE, 70);
        }

        // If unguarded (no Guard within 20 blocks), spawn thematic Umbral Shadow Surge attackers near the extinguished torch
        boolean guardedClose = nearbyWorkers.stream().anyMatch(w ->
                w.blockPosition().distSqr(pos) <= 400.0D && w.isGuardCapable(sl));
        if (!hasNearbyGuard && !guardedClose) {
            int darkTorches = 0;
            for (BrightTorchRecord rec : settlement.getBrightTorches()) {
                if (rec.isDestroyed()) {
                    darkTorches++;
                }
            }
            List<UmbralEnemyLogic.SurgeMobType> surgePlan = new java.util.ArrayList<>(UmbralEnemyLogic.planShadowSurgeSpawns(
                    darkTorches, pos.getY(), sl.random.nextBoolean()));
            if (UmbralEnemyLogic.shouldEscalateSurgeToHollowMystic(darkTorches, pos.getY(), sl.random.nextDouble())) {
                surgePlan.add(UmbralEnemyLogic.SurgeMobType.HOLLOW_MYSTIC);
            }
            for (UmbralEnemyLogic.SurgeMobType mobType : surgePlan) {
                BlockPos spawnPos = findSafeShadowSpawnPos(sl, pos);
                if (spawnPos == null) continue;
                Monster mob = switch (mobType) {
                    case UMBRAL_WISP -> ModEntities.UMBRAL_WISP.get().create(sl);
                    case HOLLOW_HUSK -> ModEntities.HOLLOW_HUSK.get().create(sl);
                    case HOLLOW_MYSTIC -> ModEntities.HOLLOW_MYSTIC.get().create(sl);
                    case ECLIPSE_WARDEN -> ModEntities.ECLIPSE_WARDEN.get().create(sl);
                };
                if (mob == null) continue;
                mob.moveTo(spawnPos.getX() + 0.5, spawnPos.getY(), spawnPos.getZ() + 0.5, sl.random.nextFloat() * 360.0f, 0.0f);
                if (mob instanceof HollowHuskEntity husk) {
                    husk.initSpawnLoadout(sl, sl.getCurrentDifficultyAt(spawnPos).getEffectiveDifficulty(), false);
                }
                if (!nearbyWorkers.isEmpty()) {
                    mob.setTarget(nearbyWorkers.get(0));
                }
                sl.addFreshEntity(mob);
            }
        }
    }

    /**
     * External damage hook used by Umbral Wisps to drain Bright Torch fuel/HP
     * and trigger standard extinguish / Shadow Surge behavior at 0 HP.
     */
    public static boolean damageTorchAt(ServerLevel sl, BlockPos pos, float amount) {
        if (sl == null || pos == null || amount <= 0.0F) return false;
        BlockState state = sl.getBlockState(pos);
        if (!(state.getBlock() instanceof BrightTorchBlock) || !state.getValue(BrightTorchBlock.LIT)) {
            return false;
        }
        String dim = sl.dimension().location().toString();
        SettlementSavedData data = SettlementSavedData.get(sl.getServer());
        SettlementSavedData.TorchOwnerMatch match = data.findBrightTorchAt(dim, pos);
        if (match == null) return false;

        BrightTorchRecord torch = match.torch();
        PlayerSettlement settlement = match.settlement();
        if (torch.isDestroyed()) return false;

        int prevRadius = torch.getEffectiveRadius();
        boolean extinguished = torch.damage(amount);
        if (sl.getBlockEntity(pos) instanceof BrightTorchBlockEntity be) {
            be.setLastKnownFuel(Math.round(torch.getHp()));
        }
        data.setDirty();
        if (extinguished) {
            boolean hasGuard = hasNearbyActiveGuardRecord(settlement, dim, pos);
            BlockEntity rawBe = sl.getBlockEntity(pos);
            if (rawBe instanceof BrightTorchBlockEntity be) {
                handleTorchExtinguished(sl, pos, state, settlement, be, hasGuard);
            } else {
                sl.setBlock(pos, state.setValue(BrightTorchBlock.LIT, false), Block.UPDATE_ALL);
                syncOwnerSnapshot(sl, settlement.getOwnerUuid());
            }
        } else if (torch.getEffectiveRadius() != prevRadius) {
            syncOwnerSnapshot(sl, settlement.getOwnerUuid());
        }
        return true;
    }

    private static BlockPos findSafeShadowSpawnPos(ServerLevel sl, BlockPos center) {
        for (int attempt = 0; attempt < 8; attempt++) {
            int dx = (sl.random.nextBoolean() ? 1 : -1) * (4 + sl.random.nextInt(5));
            int dz = (sl.random.nextBoolean() ? 1 : -1) * (4 + sl.random.nextInt(5));
            for (int dy = 2; dy >= -2; dy--) {
                BlockPos p = center.offset(dx, dy, dz);
                if (sl.getBlockState(p).isAir()
                        && sl.getBlockState(p.above()).isAir()
                        && !sl.getBlockState(p.below()).isAir()) {
                    return p;
                }
            }
        }
        return null;
    }

    private static void syncOwnerSnapshot(ServerLevel level, UUID ownerUuid) {
        if (ownerUuid == null) return;
        ServerPlayer sp = level.getServer().getPlayerList().getPlayer(ownerUuid);
        if (sp != null) {
            RuneStoneItem.syncSettlementSnapshot(sp);
        }
    }

    private static void notifyOwner(ServerLevel level, UUID ownerUuid, Component message, boolean urgent) {
        if (ownerUuid == null) return;
        ServerPlayer sp = level.getServer().getPlayerList().getPlayer(ownerUuid);
        if (sp != null) {
            PacketDistributor.sendToPlayer(
                    sp,
                    new S2CEarthlingAlertPacket(message, urgent)
            );
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (ownerUuid != null) {
            tag.putUUID("OwnerUuid", ownerUuid);
        }
        tag.putInt("LastKnownFuel", lastKnownFuel);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.hasUUID("OwnerUuid")) {
            this.ownerUuid = tag.getUUID("OwnerUuid");
        }
        if (tag.contains("LastKnownFuel")) {
            this.lastKnownFuel = Math.max(0, Math.min(BrightTorchRecord.DEFAULT_MAX_HP, tag.getInt("LastKnownFuel")));
        }
    }
}

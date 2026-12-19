package com.greenmine.hearthling.settlement;

import com.greenmine.hearthling.config.EarthlingServerConfig;
import com.greenmine.hearthling.entity.EarthlingEntity;
import com.greenmine.hearthling.entity.EarthlingVoiceController;
import com.greenmine.hearthling.item.RuneStoneItem;
import com.greenmine.hearthling.registry.ModEntities;
import com.greenmine.hearthling.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.UUID;

/**
 * Server-side service handling Hearthling Totem rituals:
 * - Summoning new named Earthlings from ritual ingredients
 * - Respawning Fallen Earthlings with 1 Amethyst Shard
 * - Deploying Stored Earthlings after Totem relocation
 * - 4-Tier Per-Earthling HP Crystal Infusion
 */
public final class TotemRitualService {
    public static final int SUMMON_MOSS_COUNT = 1;
    public static final int SUMMON_COPPER_COUNT = 2;
    public static final int SUMMON_IRON_COUNT = 2;
    public static final int SUMMON_AMETHYST_COUNT = 1;
    public static final int RESPAWN_AMETHYST_COUNT = 1;

    public enum ActivationGateResult {
        ALLOWED,
        NEED_RUNE_STONE,
        NEED_CONFIRMATION
    }

    private TotemRitualService() {}

    public static ActivationGateResult checkActivationGate(
            boolean alreadyActivated,
            boolean isCreative,
            boolean hasRuneStone,
            boolean confirmActivation
    ) {
        if (alreadyActivated) {
            return ActivationGateResult.ALLOWED;
        }
        if (!isCreative && !hasRuneStone) {
            return ActivationGateResult.NEED_RUNE_STONE;
        }
        if (!confirmActivation) {
            return ActivationGateResult.NEED_CONFIRMATION;
        }
        return ActivationGateResult.ALLOWED;
    }

    public static boolean hasRuneStone(Inventory inv) {
        return inv != null && countItem(inv, ModItems.RUNE_STONE.get()) > 0;
    }

    private static Component validateActivationGate(
            ServerPlayer player,
            PlayerSettlement settlement,
            boolean enforceGate,
            boolean confirmActivation
    ) {
        if (!enforceGate) {
            return null;
        }
        ActivationGateResult result = checkActivationGate(
                settlement.isDarkThreatActivated(),
                player.isCreative(),
                hasRuneStone(player.getInventory()),
                confirmActivation
        );
        return switch (result) {
            case ALLOWED -> null;
            case NEED_RUNE_STONE -> Component.translatable("msg.hearthling.need_rune_stone_activation");
            case NEED_CONFIRMATION -> Component.translatable("msg.hearthling.activation_confirm_required");
        };
    }

    private static void commitThreatActivationIfNeeded(
            ServerLevel level,
            ServerPlayer player,
            BlockPos totemPos,
            PlayerSettlement settlement
    ) {
        if (settlement.isDarkThreatActivated()) {
            return;
        }
        settlement.setDarkThreatActivated(true);
        settlement.setLastNightRaidGameTime(NightRaidPlanner.computeInitialGraceLastRaidTick(
                level.getGameTime(),
                EarthlingServerConfig.getNightUmbralRaidCooldownTicks(),
                EarthlingServerConfig.getNightUmbralRaidFirstDelayTicks()
        ));
        level.sendParticles(ParticleTypes.WITCH, totemPos.getX() + 0.5, totemPos.getY() + 1.4, totemPos.getZ() + 0.5,
                22, 0.5, 0.6, 0.5, 0.04);
        level.playSound(null, totemPos, SoundEvents.RESPAWN_ANCHOR_SET_SPAWN, SoundSource.BLOCKS, 0.9f, 0.85f);
        player.displayClientMessage(Component.translatable("msg.hearthling.totem_threat_activated"), false);
    }

    public static Component summonNamedEarthling(ServerLevel level, ServerPlayer player, BlockPos totemPos, String rawName) {
        return summonNamedEarthling(level, player, totemPos, rawName, false, false);
    }

    public static Component summonNamedEarthling(
            ServerLevel level,
            ServerPlayer player,
            BlockPos totemPos,
            String rawName,
            boolean enforceActivationGate,
            boolean confirmActivation
    ) {
        if (rawName == null || rawName.trim().isEmpty()) {
            return Component.translatable("msg.hearthling.name_required");
        }
        String name = rawName.trim();
        if (name.length() > 24) {
            name = name.substring(0, 24);
        }

        SettlementSavedData data = SettlementSavedData.get(level.getServer());
        PlayerSettlement settlement = data.getOrCreate(player.getUUID());
        int cap = EarthlingServerConfig.MAX_ACTIVE_EARTHLINGS_PER_PLAYER.get();
        if (settlement.countOwnedEarthlings() >= cap) {
            return Component.translatable("msg.hearthling.max_earthlings_reached", cap);
        }

        Component gateErr = validateActivationGate(player, settlement, enforceActivationGate, confirmActivation);
        if (gateErr != null) {
            return gateErr;
        }

        if (!player.isCreative()) {
            if (countTag(player.getInventory(), ModItems.EARTHLING_MOSS_TAG) < SUMMON_MOSS_COUNT
                    || countItem(player.getInventory(), Items.COPPER_INGOT) < SUMMON_COPPER_COUNT
                    || countItem(player.getInventory(), Items.IRON_INGOT) < SUMMON_IRON_COUNT
                    || countItem(player.getInventory(), Items.AMETHYST_SHARD) < SUMMON_AMETHYST_COUNT) {
                return Component.translatable("msg.hearthling.missing_summon_ingredients");
            }
            consumeTag(player.getInventory(), ModItems.EARTHLING_MOSS_TAG, SUMMON_MOSS_COUNT);
            consumeItem(player.getInventory(), Items.COPPER_INGOT, SUMMON_COPPER_COUNT);
            consumeItem(player.getInventory(), Items.IRON_INGOT, SUMMON_IRON_COUNT);
            consumeItem(player.getInventory(), Items.AMETHYST_SHARD, SUMMON_AMETHYST_COUNT);
        }

        EarthlingRecord rec = settlement.createNamedEarthling(name, cap);
        if (rec == null) {
            return Component.translatable("msg.hearthling.max_earthlings_reached", cap);
        }

        commitThreatActivationIfNeeded(level, player, totemPos, settlement);

        EarthlingEntity entity = spawnEntityFromRecord(level, player.getUUID(), totemPos, rec);
        if (entity != null) {
            rec.setStatus(EarthlingRecord.Status.ACTIVE);
            rec.setActiveEntityId(entity.getUUID());
            rec.setLastDimension(level.dimension().location().toString());
            rec.setLastPos(entity.blockPosition());
            rec.setLastHp(entity.getHealth());
            rec.setLastMood(entity.getMood());
            entity.trySpeak(EarthlingVoiceController.VoiceCategory.GREETING);
            entity.showSpeechBubble("Hi! I'm " + name + "!", EarthlingEntity.SpeechStyle.NORMAL, 80);
        }
        data.setDirty();

        level.sendParticles(ParticleTypes.HAPPY_VILLAGER, totemPos.getX() + 0.5, totemPos.getY() + 1.2, totemPos.getZ() + 0.5,
                18, 0.45, 0.5, 0.45, 0.05);
        level.playSound(null, totemPos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1.0f, 1.0f);
        return Component.translatable("msg.hearthling.summoned_named", name);
    }

    public static Component respawnFallenEarthling(ServerLevel level, ServerPlayer player, BlockPos totemPos, UUID earthlingId) {
        return respawnFallenEarthling(level, player, totemPos, earthlingId, false, false);
    }

    public static Component respawnFallenEarthling(
            ServerLevel level,
            ServerPlayer player,
            BlockPos totemPos,
            UUID earthlingId,
            boolean enforceActivationGate,
            boolean confirmActivation
    ) {
        SettlementSavedData data = SettlementSavedData.get(level.getServer());
        PlayerSettlement settlement = data.getOrCreate(player.getUUID());
        EarthlingRecord rec = settlement.getEarthling(earthlingId);
        if (rec == null) {
            return Component.translatable("msg.hearthling.earthling_not_found");
        }
        if (rec.getStatus() != EarthlingRecord.Status.FALLEN) {
            return Component.translatable("msg.hearthling.earthling_not_fallen", rec.getName());
        }

        Component gateErr = validateActivationGate(player, settlement, enforceActivationGate, confirmActivation);
        if (gateErr != null) {
            return gateErr;
        }

        if (!player.isCreative()) {
            if (countItem(player.getInventory(), Items.AMETHYST_SHARD) < RESPAWN_AMETHYST_COUNT) {
                return Component.translatable("msg.hearthling.need_amethyst_respawn");
            }
            consumeItem(player.getInventory(), Items.AMETHYST_SHARD, RESPAWN_AMETHYST_COUNT);
        }

        commitThreatActivationIfNeeded(level, player, totemPos, settlement);

        EarthlingEntity entity = spawnEntityFromRecord(level, player.getUUID(), totemPos, rec);
        if (entity == null) {
            return Component.translatable("msg.hearthling.earthling_not_found");
        }
        settlement.markRespawned(earthlingId, entity.getUUID(), level.dimension().location().toString(), entity.blockPosition());
        data.setDirty();

        entity.showSpeechBubble("I'm back!", EarthlingEntity.SpeechStyle.NORMAL, 80);
        level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, totemPos.getX() + 0.5, totemPos.getY() + 1.2, totemPos.getZ() + 0.5,
                24, 0.4, 0.5, 0.4, 0.08);
        level.playSound(null, totemPos, SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.BLOCKS, 1.0f, 1.2f);
        return Component.translatable("msg.hearthling.respawned_named", rec.getName());
    }

    public static Component deployStoredEarthling(ServerLevel level, ServerPlayer player, BlockPos totemPos, UUID earthlingId) {
        return deployStoredEarthling(level, player, totemPos, earthlingId, false, false);
    }

    public static Component deployStoredEarthling(
            ServerLevel level,
            ServerPlayer player,
            BlockPos totemPos,
            UUID earthlingId,
            boolean enforceActivationGate,
            boolean confirmActivation
    ) {
        SettlementSavedData data = SettlementSavedData.get(level.getServer());
        PlayerSettlement settlement = data.getOrCreate(player.getUUID());
        EarthlingRecord rec = settlement.getEarthling(earthlingId);
        if (rec == null || rec.getStatus() != EarthlingRecord.Status.STORED) {
            return Component.translatable("msg.hearthling.earthling_not_found");
        }
        Component gateErr = validateActivationGate(player, settlement, enforceActivationGate, confirmActivation);
        if (gateErr != null) {
            return gateErr;
        }
        commitThreatActivationIfNeeded(level, player, totemPos, settlement);

        EarthlingEntity entity = spawnEntityFromRecord(level, player.getUUID(), totemPos, rec);
        if (entity == null) {
            return Component.translatable("msg.hearthling.earthling_not_found");
        }
        rec.setStatus(EarthlingRecord.Status.ACTIVE);
        rec.setActiveEntityId(entity.getUUID());
        rec.setLastDimension(level.dimension().location().toString());
        rec.setLastPos(entity.blockPosition());
        data.setDirty();
        entity.showSpeechBubble("Ready to work!", EarthlingEntity.SpeechStyle.NORMAL, 70);
        return Component.translatable("msg.hearthling.deployed_named", rec.getName());
    }

    public static Component renameEarthling(ServerLevel level, ServerPlayer player, UUID earthlingId, String rawName) {
        if (rawName == null || rawName.trim().isEmpty()) {
            return Component.translatable("msg.hearthling.name_required");
        }
        SettlementSavedData data = SettlementSavedData.get(level.getServer());
        PlayerSettlement settlement = data.getOrCreate(player.getUUID());
        EarthlingRecord rec = settlement.getEarthling(earthlingId);
        if (rec == null || !settlement.renameEarthling(earthlingId, rawName)) {
            return Component.translatable("msg.hearthling.earthling_not_found");
        }
        EarthlingEntity active = findActiveEntity(level.getServer(), rec.getActiveEntityId());
        if (active != null) {
            active.setCustomName(Component.literal(rec.getName()));
            active.setCustomNameVisible(true);
            active.showSpeechBubble("Call me " + rec.getName() + "!", EarthlingEntity.SpeechStyle.NORMAL, 70);
        }
        data.setDirty();
        return Component.translatable("msg.hearthling.renamed_earthling", rec.getName());
    }

    public static Component deployAllStored(ServerLevel level, ServerPlayer player, BlockPos totemPos) {
        return deployAllStored(level, player, totemPos, false, false);
    }

    public static Component deployAllStored(
            ServerLevel level,
            ServerPlayer player,
            BlockPos totemPos,
            boolean enforceActivationGate,
            boolean confirmActivation
    ) {
        SettlementSavedData data = SettlementSavedData.get(level.getServer());
        PlayerSettlement settlement = data.getOrCreate(player.getUUID());
        boolean hasStored = false;
        for (EarthlingRecord rec : settlement.getEarthlings()) {
            if (rec.getStatus() == EarthlingRecord.Status.STORED) {
                hasStored = true;
                break;
            }
        }
        if (!hasStored) {
            return Component.translatable("msg.hearthling.none_to_deploy");
        }
        Component gateErr = validateActivationGate(player, settlement, enforceActivationGate, confirmActivation);
        if (gateErr != null) {
            return gateErr;
        }
        commitThreatActivationIfNeeded(level, player, totemPos, settlement);

        int deployed = 0;
        for (EarthlingRecord rec : settlement.getEarthlings()) {
            if (rec.getStatus() == EarthlingRecord.Status.STORED) {
                EarthlingEntity entity = spawnEntityFromRecord(level, player.getUUID(), totemPos, rec);
                if (entity != null) {
                    rec.setStatus(EarthlingRecord.Status.ACTIVE);
                    rec.setActiveEntityId(entity.getUUID());
                    rec.setLastDimension(level.dimension().location().toString());
                    rec.setLastPos(entity.blockPosition());
                    deployed++;
                }
            }
        }
        if (deployed == 0) {
            return Component.translatable("msg.hearthling.none_to_deploy");
        }
        data.setDirty();
        level.playSound(null, totemPos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1.0f, 1.15f);
        return Component.translatable("msg.hearthling.deployed_all", deployed);
    }

    public static Component recallAllActive(ServerLevel level, ServerPlayer player) {
        SettlementSavedData data = SettlementSavedData.get(level.getServer());
        PlayerSettlement settlement = data.getOrCreate(player.getUUID());
        int recalled = 0;
        for (EarthlingRecord rec : settlement.getEarthlings()) {
            if (rec.getStatus() == EarthlingRecord.Status.ACTIVE) {
                if (recallSingleRecord(level.getServer(), rec)) {
                    recalled++;
                }
            }
        }
        if (recalled == 0) {
            return Component.translatable("msg.hearthling.none_to_recall");
        }
        data.setDirty();
        level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.8f, 0.9f);
        return Component.translatable("msg.hearthling.recalled_all", recalled);
    }

    public static boolean recallSingleRecord(MinecraftServer server, EarthlingRecord rec) {
        if (rec == null || rec.getStatus() != EarthlingRecord.Status.ACTIVE) return false;
        EarthlingEntity entity = rec.getActiveEntityId() != null ? findActiveEntity(server, rec.getActiveEntityId()) : null;
        if (entity != null) {
            entity.getTaskSettings().setTaskRunning(false);
            entity.syncTaskSettings();
            rec.setSerializedNbt(entity.exportEarthlingData());
            rec.setLastMood(entity.getMood());
            rec.setLastHp(entity.getHealth());
            rec.setLastWorkState(entity.getWorkState());
            entity.discard();
        }
        rec.setStatus(EarthlingRecord.Status.STORED);
        rec.setActiveEntityId(null);
        return true;
    }

    public static Component respawnAllFallen(ServerLevel level, ServerPlayer player, BlockPos totemPos) {
        return respawnAllFallen(level, player, totemPos, false, false);
    }

    public static Component respawnAllFallen(
            ServerLevel level,
            ServerPlayer player,
            BlockPos totemPos,
            boolean enforceActivationGate,
            boolean confirmActivation
    ) {
        SettlementSavedData data = SettlementSavedData.get(level.getServer());
        PlayerSettlement settlement = data.getOrCreate(player.getUUID());
        int fallenCount = 0;
        for (EarthlingRecord rec : settlement.getEarthlings()) {
            if (rec.getStatus() == EarthlingRecord.Status.FALLEN) {
                fallenCount++;
            }
        }
        if (fallenCount == 0) {
            return Component.translatable("msg.hearthling.none_fallen");
        }
        Component gateErr = validateActivationGate(player, settlement, enforceActivationGate, confirmActivation);
        if (gateErr != null) {
            return gateErr;
        }
        if (!player.isCreative() && countItem(player.getInventory(), Items.AMETHYST_SHARD) < RESPAWN_AMETHYST_COUNT) {
            return Component.translatable("msg.hearthling.need_amethyst_respawn");
        }
        commitThreatActivationIfNeeded(level, player, totemPos, settlement);

        int respawned = 0;
        int fallenFound = 0;
        for (EarthlingRecord rec : settlement.getEarthlings()) {
            if (rec.getStatus() != EarthlingRecord.Status.FALLEN) continue;
            fallenFound++;
            if (!player.isCreative()) {
                if (countItem(player.getInventory(), Items.AMETHYST_SHARD) < RESPAWN_AMETHYST_COUNT) {
                    if (respawned == 0) {
                        return Component.translatable("msg.hearthling.need_amethyst_respawn");
                    }
                    break;
                }
                consumeItem(player.getInventory(), Items.AMETHYST_SHARD, RESPAWN_AMETHYST_COUNT);
            }
            EarthlingEntity entity = spawnEntityFromRecord(level, player.getUUID(), totemPos, rec);
            if (entity != null) {
                settlement.markRespawned(rec.getEarthlingId(), entity.getUUID(),
                        level.dimension().location().toString(), entity.blockPosition());
                entity.showSpeechBubble("I'm back!", EarthlingEntity.SpeechStyle.NORMAL, 80);
                respawned++;
            }
        }
        if (fallenFound == 0) {
            return Component.translatable("msg.hearthling.none_fallen");
        }
        data.setDirty();
        level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, totemPos.getX() + 0.5, totemPos.getY() + 1.2, totemPos.getZ() + 0.5,
                24, 0.4, 0.5, 0.4, 0.08);
        level.playSound(null, totemPos, SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.BLOCKS, 1.0f, 1.2f);
        return Component.translatable("msg.hearthling.respawned_all", respawned);
    }

    public static boolean openEarthlingInventory(ServerLevel level, ServerPlayer player, UUID earthlingId) {
        if (earthlingId == null) return false;
        PlayerSettlement settlement = SettlementSavedData.get(level.getServer()).getOrCreate(player.getUUID());
        EarthlingRecord rec = settlement.getEarthling(earthlingId);
        if (rec == null || rec.getActiveEntityId() == null) return false;
        EarthlingEntity entity = findActiveEntity(level.getServer(), rec.getActiveEntityId());
        if (entity == null) return false;
        entity.openGuiFor(player);
        return true;
    }

    public static Component infuseHpTier(ServerLevel level, ServerPlayer player, BlockPos totemPos, UUID earthlingId) {
        return infuseTrack(level, player, totemPos, earthlingId, InfusionTrack.VITALITY);
    }

    public static Component infuseTrack(ServerLevel level, ServerPlayer player, BlockPos totemPos, UUID earthlingId, InfusionTrack track) {
        SettlementSavedData data = SettlementSavedData.get(level.getServer());
        PlayerSettlement settlement = data.getOrCreate(player.getUUID());
        EarthlingRecord rec = settlement.getEarthling(earthlingId);
        if (rec == null) {
            return Component.translatable("msg.hearthling.earthling_not_found");
        }
        int curTier = rec.getTierForTrack(track);
        InfusionTrack.TierSpec next = InfusionTrack.getNextSpec(track, curTier, settlement.isTotemAwakened());
        if (next == null) {
            return Component.translatable("msg.hearthling.infusion_already_max", rec.getName(), track.getLabel());
        }

        Item catalyst = resolveItem(next.catalystItemId());
        if (catalyst == null) {
            return Component.translatable("msg.hearthling.missing_infuse_ingredients");
        }

        if (!player.isCreative()) {
            if (countItem(player.getInventory(), catalyst) < next.catalystCount()
                    || countItem(player.getInventory(), Items.AMETHYST_SHARD) < next.amethystCount()) {
                return Component.translatable("msg.hearthling.missing_infuse_ingredients");
            }
            consumeItem(player.getInventory(), catalyst, next.catalystCount());
            consumeItem(player.getInventory(), Items.AMETHYST_SHARD, next.amethystCount());
        }

        switch (track) {
            case VITALITY -> settlement.upgradeHpTier(earthlingId);
            case HASTE -> settlement.upgradeHasteTier(earthlingId);
            case AEGIS -> settlement.upgradeAegisTier(earthlingId);
        }

        EarthlingEntity active = findActiveEntity(level.getServer(), rec.getActiveEntityId());
        if (active != null) {
            active.applyInfusionTiers(rec.getHpTier(), rec.getHasteTier(), rec.getAegisTier(), track == InfusionTrack.VITALITY);
            rec.setLastHp(active.getHealth());
            active.showSpeechBubble(track.getLabel() + " T" + next.tier() + "!", EarthlingEntity.SpeechStyle.NORMAL, 80);
        }
        data.setDirty();

        level.sendParticles(ParticleTypes.ENCHANT, totemPos.getX() + 0.5, totemPos.getY() + 1.3, totemPos.getZ() + 0.5,
                25, 0.5, 0.5, 0.5, 0.15);
        level.playSound(null, totemPos, SoundEvents.PLAYER_LEVELUP, SoundSource.BLOCKS, 0.8f, 1.3f);
        return Component.translatable("msg.hearthling.infused_track", rec.getName(), track.getLabel(), next.displayName());
    }

    /**
     * Awakens the settlement's Hearthling Totem using 1 Hearth Core, unlocking Inner Hearth,
     * Eternal Flame on Bright Torches, and Tier 5 (Awakened) Crystal Infusions.
     */
    public static Component awakenTotemWithHearthCore(ServerLevel level, ServerPlayer player, BlockPos totemPos) {
        SettlementSavedData data = SettlementSavedData.get(level.getServer());
        PlayerSettlement settlement = data.getOrCreate(player.getUUID());
        if (settlement.isTotemAwakened()) {
            return Component.translatable("msg.hearthling.totem_already_awakened");
        }
        Item hearthCore = ModItems.HEARTH_CORE.get();
        if (!player.isCreative()) {
            if (countItem(player.getInventory(), hearthCore) < 1) {
                return Component.translatable("msg.hearthling.need_hearth_core");
            }
            consumeItem(player.getInventory(), hearthCore, 1);
        }

        settlement.getChronicle().recordTotemAwakened();
        data.setDirty();
        RuneStoneItem.syncSettlementSnapshot(player);

        level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, totemPos.getX() + 0.5, totemPos.getY() + 1.3, totemPos.getZ() + 0.5,
                40, 0.6, 0.7, 0.6, 0.12);
        level.sendParticles(ParticleTypes.END_ROD, totemPos.getX() + 0.5, totemPos.getY() + 1.5, totemPos.getZ() + 0.5,
                24, 0.5, 0.8, 0.5, 0.06);
        level.playSound(null, totemPos, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 1.1f, 1.1f);
        return Component.translatable("msg.hearthling.totem_awakened");
    }

    public static void recallAllForTotemBreak(ServerLevel level, UUID ownerUuid) {
        if (level == null || ownerUuid == null) return;
        SettlementSavedData data = SettlementSavedData.get(level.getServer());
        PlayerSettlement settlement = data.getIfPresent(ownerUuid);
        if (settlement == null) return;

        for (EarthlingRecord rec : settlement.getEarthlings()) {
            if (rec.getStatus() == EarthlingRecord.Status.ACTIVE && rec.getActiveEntityId() != null) {
                EarthlingEntity entity = findActiveEntity(level.getServer(), rec.getActiveEntityId());
                if (entity != null) {
                    rec.setSerializedNbt(entity.exportEarthlingData());
                    rec.setLastMood(entity.getMood());
                    rec.setLastHp(entity.getHealth());
                    entity.discard();
                }
            }
        }
        settlement.removeTotemForRelocation();
        data.setDirty();
    }

    public static EarthlingEntity spawnEntityFromRecord(ServerLevel level, UUID ownerUuid, BlockPos totemPos, EarthlingRecord rec) {
        EarthlingEntity entity = ModEntities.EARTHLING.get().create(level);
        if (entity == null) return null;

        BlockPos spawnPos = findSafeSpawnNear(level, totemPos);
        entity.moveTo(spawnPos.getX() + 0.5, spawnPos.getY(), spawnPos.getZ() + 0.5, 0.0F, 0.0F);
        entity.setOwnerUuid(ownerUuid);
        entity.setRecordId(rec.getEarthlingId());
        entity.setCustomName(Component.literal(rec.getName()));
        entity.setCustomNameVisible(true);

        CompoundTag saved = rec.getSerializedNbt();
        if (saved != null && !saved.isEmpty()) {
            entity.importEarthlingData(saved);
        }
        entity.applyInfusionTiers(rec.getHpTier(), rec.getHasteTier(), rec.getAegisTier(), true);
        entity.setMood(100.0f);
        entity.setWorkOrigin(totemPos);

        level.addFreshEntity(entity);
        return entity;
    }

    private static BlockPos findSafeSpawnNear(ServerLevel level, BlockPos center) {
        int[][] offsets = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {-1, -1}, {2, 0}, {0, 2}};
        for (int[] off : offsets) {
            BlockPos p = center.offset(off[0], 0, off[1]);
            if (level.getBlockState(p).isAir() && level.getBlockState(p.above()).isAir()) {
                return p;
            }
        }
        return center.above();
    }

    public static EarthlingEntity findActiveEntity(MinecraftServer server, UUID entityId) {
        if (server == null || entityId == null) return null;
        for (ServerLevel sl : server.getAllLevels()) {
            Entity e = sl.getEntity(entityId);
            if (e instanceof EarthlingEntity earthling && earthling.isAlive()) {
                return earthling;
            }
        }
        return null;
    }

    public static int countItem(Inventory inv, Item item) {
        return countMatching(inv, s -> s.is(item));
    }

    public static int countTag(Inventory inv, TagKey<Item> tag) {
        return countMatching(inv, s -> s.is(tag));
    }

    public static void consumeItem(Inventory inv, Item item, int count) {
        consumeMatching(inv, s -> s.is(item), count);
    }

    public static void consumeTag(Inventory inv, TagKey<Item> tag, int count) {
        consumeMatching(inv, s -> s.is(tag), count);
    }

    private static int countMatching(Inventory inv, java.util.function.Predicate<ItemStack> matcher) {
        int total = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (!s.isEmpty() && matcher.test(s)) {
                total += s.getCount();
            }
        }
        return total;
    }

    private static void consumeMatching(Inventory inv, java.util.function.Predicate<ItemStack> matcher, int count) {
        int remaining = count;
        for (int i = 0; i < inv.getContainerSize() && remaining > 0; i++) {
            ItemStack s = inv.getItem(i);
            if (!s.isEmpty() && matcher.test(s)) {
                int take = Math.min(remaining, s.getCount());
                s.shrink(take);
                remaining -= take;
            }
        }
        inv.setChanged();
    }

    private static Item resolveItem(String id) {
        if (id == null || id.isBlank()) return null;
        ResourceLocation rl = ResourceLocation.tryParse(id);
        return (rl != null && BuiltInRegistries.ITEM.containsKey(rl)) ? BuiltInRegistries.ITEM.get(rl) : null;
    }
}

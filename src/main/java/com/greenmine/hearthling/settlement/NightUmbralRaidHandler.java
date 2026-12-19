package com.greenmine.hearthling.settlement;

import com.greenmine.hearthling.config.EarthlingServerConfig;
import com.greenmine.hearthling.entity.EarthlingEntity;
import com.greenmine.hearthling.entity.enemy.HollowHuskEntity;
import com.greenmine.hearthling.entity.enemy.UmbralEnemyLogic.SurgeMobType;
import com.greenmine.hearthling.item.RuneStoneItem;
import com.greenmine.hearthling.network.S2CEarthlingAlertPacket;
import com.greenmine.hearthling.registry.ModEntities;
import com.greenmine.hearthling.settlement.NightRaidPlanner.IncenseUseGateResult;
import com.greenmine.hearthling.settlement.NightRaidPlanner.RaidOutcome;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Periodically spawns night-only Umbral raiding waves outside Bright Aura for
 * activated settlements that currently have at least one active Earthling.
 */
public final class NightUmbralRaidHandler {
    private static final int CHECK_INTERVAL_TICKS = 100; // 5 seconds
    private static final int ACTIVE_RAID_CHECK_INTERVAL_TICKS = 20; // 1 second

    public record IncenseTriggerOutcome(boolean success, boolean shiftedTime, Component message) {
        public static IncenseTriggerOutcome ok(boolean shiftedTime) {
            return new IncenseTriggerOutcome(true, shiftedTime, Component.empty());
        }

        public static IncenseTriggerOutcome fail(Component message) {
            return new IncenseTriggerOutcome(false, false, message);
        }
    }

    private NightUmbralRaidHandler() {}

    @SubscribeEvent
    public static void onServerTickPost(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (server == null) {
            return;
        }
        int tickCount = server.getTickCount();
        boolean checkActive = tickCount % ACTIVE_RAID_CHECK_INTERVAL_TICKS == 0;
        boolean checkPassiveSpawn = tickCount % CHECK_INTERVAL_TICKS == 0;
        if (!checkActive && !checkPassiveSpawn) {
            return;
        }

        SettlementSavedData data = SettlementSavedData.get(server);
        boolean raidsEnabled = EarthlingServerConfig.isNightUmbralRaidsEnabled();
        int cooldownTicks = EarthlingServerConfig.getNightUmbralRaidCooldownTicks();
        int maxLevel = EarthlingServerConfig.getNightUmbralRaidMaxLevel();
        int maxWaveSize = EarthlingServerConfig.getNightUmbralRaidMaxWaveSize();
        boolean allowAfterAwakening = EarthlingServerConfig.isNightUmbralRaidsAfterAwakening();
        boolean dirty = false;

        for (PlayerSettlement settlement : data.getAllSettlements()) {
            ServerPlayer owner = server.getPlayerList().getPlayer(settlement.getOwnerUuid());
            if (owner == null) {
                continue;
            }

            if (settlement.hasActiveRaid()) {
                if (checkActive && tickActiveRaid(server, data, settlement, owner, maxLevel)) {
                    dirty = true;
                }
                continue;
            }

            if (!checkPassiveSpawn
                    || !raidsEnabled
                    || !settlement.hasPlacedTotem()
                    || !settlement.isDarkThreatActivated()) {
                continue;
            }
            int activeCount = settlement.countActiveEarthlings();
            if (activeCount <= 0) {
                continue;
            }

            ServerLevel level = resolveLevel(server, settlement.getTotemDimension());
            if (level == null) {
                continue;
            }

            BlockPos totemPos = settlement.getTotemPos();
            if (totemPos == null || !level.isLoaded(totemPos)) {
                continue;
            }

            long dayTime = level.getDayTime();
            long gameTime = level.getGameTime();
            if (!NightRaidPlanner.shouldTriggerNightRaid(
                    true,
                    true,
                    settlement.isDarkThreatActivated(),
                    settlement.isTotemAwakened(),
                    allowAfterAwakening,
                    false,
                    activeCount,
                    dayTime,
                    gameTime,
                    settlement.getLastNightRaidGameTime(),
                    cooldownTicks
            )) {
                continue;
            }

            int allowedCap = NightRaidPlanner.computeMaxAllowedRaidLevel(settlement.getChronicle(), maxLevel);
            int effectiveLevel = Math.min(settlement.getRaidLevel(), allowedCap);
            if (spawnNightRaidWave(server, level, settlement, owner, totemPos, effectiveLevel, maxWaveSize)) {
                settlement.setLastNightRaidGameTime(gameTime);
                dirty = true;
            }
        }

        if (dirty) {
            data.setDirty();
        }
    }

    /**
     * Checks whether the player's settlement is currently eligible to consume Umbral Incense
     * without modifying world state. Returns null if allowed, or an error message component.
     */
    public static Component validateIncenseUse(ServerLevel playerLevel, ServerPlayer player) {
        if (playerLevel == null || player == null) {
            return Component.empty();
        }
        MinecraftServer server = playerLevel.getServer();
        SettlementSavedData data = SettlementSavedData.get(server);
        PlayerSettlement settlement = data.getOrCreate(player.getUUID());
        return validateIncenseEligibility(playerLevel, settlement);
    }

    /**
     * Attempts to consume Umbral Incense effects: shifts daytime/near-dawn to night (saving
     * the original dayTime for restoration on completion) and immediately spawns the next raid wave.
     */
    public static IncenseTriggerOutcome tryTriggerRaidFromIncense(ServerLevel playerLevel, ServerPlayer player) {
        if (playerLevel == null || player == null) {
            return IncenseTriggerOutcome.fail(Component.empty());
        }
        MinecraftServer server = playerLevel.getServer();
        SettlementSavedData data = SettlementSavedData.get(server);
        PlayerSettlement settlement = data.getOrCreate(player.getUUID());

        Component error = validateIncenseEligibility(playerLevel, settlement);
        if (error != null) {
            return IncenseTriggerOutcome.fail(error);
        }

        BlockPos totemPos = settlement.getTotemPos();
        int maxLevel = EarthlingServerConfig.getNightUmbralRaidMaxLevel();
        int maxWaveSize = EarthlingServerConfig.getNightUmbralRaidMaxWaveSize();
        int allowedCap = NightRaidPlanner.computeMaxAllowedRaidLevel(settlement.getChronicle(), maxLevel);
        int effectiveLevel = Math.min(settlement.getRaidLevel(), allowedCap);

        if (!spawnNightRaidWave(server, playerLevel, settlement, player, totemPos, effectiveLevel, maxWaveSize)) {
            return IncenseTriggerOutcome.fail(Component.translatable("msg.hearthling.incense_no_spawn_spot"));
        }

        long previousDayTime = playerLevel.getDayTime();
        boolean shiftedTime = false;
        if (NightRaidPlanner.shouldShiftTimeForIncense(previousDayTime)) {
            long nightTarget = NightRaidPlanner.computeIncenseNightDayTime(previousDayTime);
            setAndSyncDayTime(playerLevel, nightTarget);
            settlement.markRaidTimeShift(previousDayTime);
            shiftedTime = true;
        }

        settlement.setLastNightRaidGameTime(playerLevel.getGameTime());
        data.setDirty();
        RuneStoneItem.syncSettlementSnapshot(player);
        return IncenseTriggerOutcome.ok(shiftedTime);
    }

    private static Component validateIncenseEligibility(ServerLevel playerLevel, PlayerSettlement settlement) {
        String playerDim = playerLevel.dimension().location().toString();
        boolean sameDim = settlement.hasPlacedTotem() && playerDim.equals(settlement.getTotemDimension());
        BlockPos totemPos = settlement.getTotemPos();
        boolean totemLoaded = sameDim && totemPos != null && playerLevel.isLoaded(totemPos);

        IncenseUseGateResult gate = NightRaidPlanner.evaluateIncenseTrigger(
                EarthlingServerConfig.isNightUmbralRaidsEnabled(),
                settlement.hasPlacedTotem(),
                sameDim,
                totemLoaded,
                settlement.isDarkThreatActivated(),
                settlement.isTotemAwakened(),
                EarthlingServerConfig.isUmbralIncenseAllowedAfterAwakening(),
                settlement.hasActiveRaid(),
                settlement.countActiveEarthlings()
        );
        return switch (gate) {
            case ALLOWED -> null;
            case RAIDS_DISABLED -> Component.translatable("msg.hearthling.incense_raids_disabled");
            case NO_TOTEM -> Component.translatable("msg.hearthling.incense_no_totem");
            case WRONG_DIMENSION -> Component.translatable("msg.hearthling.incense_wrong_dimension");
            case TOTEM_UNLOADED -> Component.translatable("msg.hearthling.incense_totem_unloaded");
            case THREAT_NOT_ACTIVATED -> Component.translatable("msg.hearthling.incense_threat_inactive");
            case TOTEM_AWAKENED -> Component.translatable("msg.hearthling.incense_totem_awakened");
            case RAID_ALREADY_ACTIVE -> Component.translatable("msg.hearthling.incense_raid_already_active");
            case NO_ACTIVE_EARTHLINGS -> Component.translatable("msg.hearthling.incense_no_earthlings");
        };
    }

    private static boolean tickActiveRaid(
            MinecraftServer server,
            SettlementSavedData data,
            PlayerSettlement settlement,
            ServerPlayer owner,
            int configuredMaxLevel
    ) {
        String raidDim = settlement.getActiveRaidDimension() != null
                ? settlement.getActiveRaidDimension()
                : settlement.getTotemDimension();
        ServerLevel raidWorld = resolveLevel(server, raidDim);
        if (raidWorld == null) {
            return false;
        }
        BlockPos totemPos = settlement.getTotemPos();
        if (totemPos != null && !raidWorld.isLoaded(totemPos)) {
            return false;
        }

        List<Monster> livingMobs = new ArrayList<>();
        Set<UUID> livingIds = new HashSet<>();
        for (UUID mobId : settlement.getActiveRaidMobIds()) {
            Entity entity = raidWorld.getEntity(mobId);
            if (entity instanceof Monster monster && monster.isAlive()) {
                livingMobs.add(monster);
                livingIds.add(mobId);
            }
        }

        if (!settlement.hasPlacedTotem()) {
            retreatRemainingRaiders(raidWorld, livingMobs);
            settlement.clearActiveRaid();
            restoreTimeAfterRaidIfNeeded(raidWorld, data, settlement, owner);
            RuneStoneItem.syncSettlementSnapshot(owner);
            return true;
        }

        int activeCount = settlement.countActiveEarthlings();
        RaidOutcome outcome = NightRaidPlanner.resolveActiveRaidOutcome(
                NightRaidPlanner.isNightTime(raidWorld.getDayTime()),
                activeCount,
                livingMobs.size()
        );
        long gameTime = raidWorld.getGameTime();

        switch (outcome) {
            case VICTORY -> {
                int clearedLevel = Math.max(1, settlement.getActiveRaidLevel());
                if (clearedLevel >= 5
                        && !settlement.getChronicle().isUnlocked(ChronicleProgress.Chapter.CH4_THE_ECLIPSE_VEIL)) {
                    settlement.getChronicle().recordEnemyDefeat("hearthling:eclipse_warden");
                }
                int allowedCap = NightRaidPlanner.computeMaxAllowedRaidLevel(settlement.getChronicle(), configuredMaxLevel);
                boolean leveledUp = settlement.advanceRaidLevelOnVictory(allowedCap);
                settlement.clearActiveRaid();
                settlement.setLastNightRaidGameTime(gameTime);
                raidWorld.playSound(null, totemPos, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.75F, 1.1F);
                Component msg = leveledUp
                        ? Component.translatable("alert.hearthling.night_raid_won", settlement.getRaidLevel())
                        : Component.translatable(
                                NightRaidPlanner.resolveCappedVictoryTranslationKey(
                                        settlement.getChronicle(), clearedLevel, configuredMaxLevel),
                                clearedLevel);
                PacketDistributor.sendToPlayer(owner, new S2CEarthlingAlertPacket(msg, false));
                restoreTimeAfterRaidIfNeeded(raidWorld, data, settlement, owner);
                RuneStoneItem.syncSettlementSnapshot(owner);
                return true;
            }
            case DAWN_RETREAT -> {
                retreatRemainingRaiders(raidWorld, livingMobs);
                settlement.clearActiveRaid();
                settlement.setLastNightRaidGameTime(gameTime);
                PacketDistributor.sendToPlayer(owner, new S2CEarthlingAlertPacket(
                        Component.translatable("alert.hearthling.night_raid_dawn_retreat", settlement.getRaidLevel()),
                        false));
                restoreTimeAfterRaidIfNeeded(raidWorld, data, settlement, owner);
                RuneStoneItem.syncSettlementSnapshot(owner);
                return true;
            }
            case DEFEAT -> {
                retreatRemainingRaiders(raidWorld, livingMobs);
                settlement.stepDownRaidLevelOnDefeat();
                settlement.clearActiveRaid();
                settlement.setLastNightRaidGameTime(gameTime);
                PacketDistributor.sendToPlayer(owner, new S2CEarthlingAlertPacket(
                        Component.translatable("alert.hearthling.night_raid_defeat", settlement.getRaidLevel()),
                        true));
                restoreTimeAfterRaidIfNeeded(raidWorld, data, settlement, owner);
                RuneStoneItem.syncSettlementSnapshot(owner);
                return true;
            }
            case ONGOING -> {
                return settlement.retainLivingActiveRaidMobs(livingIds);
            }
        }
        return false;
    }

    private static void restoreTimeAfterRaidIfNeeded(
            ServerLevel raidWorld,
            SettlementSavedData data,
            PlayerSettlement settlement,
            ServerPlayer owner
    ) {
        if (!settlement.isRaidTimeRestorePending()) {
            return;
        }
        long savedDayTime = settlement.getRaidSavedDayTime();
        String dimId = raidWorld.dimension().location().toString();
        settlement.clearRaidTimeRestore();

        // Defer time restoration if another settlement in this dimension still has an active raid
        for (PlayerSettlement other : data.getAllSettlements()) {
            if (other != settlement && other.hasActiveRaid()) {
                String otherDim = other.getActiveRaidDimension() != null
                        ? other.getActiveRaidDimension()
                        : other.getTotemDimension();
                if (dimId.equals(otherDim)) {
                    if (!other.isRaidTimeRestorePending()) {
                        other.markRaidTimeShift(savedDayTime);
                    }
                    return;
                }
            }
        }

        setAndSyncDayTime(raidWorld, savedDayTime);
        if (owner != null) {
            PacketDistributor.sendToPlayer(owner, new S2CEarthlingAlertPacket(
                    Component.translatable("alert.hearthling.incense_time_restored"), false));
        }
    }

    private static void setAndSyncDayTime(ServerLevel level, long dayTime) {
        level.setDayTime(dayTime);
        boolean doDaylight = level.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT);
        level.getServer().getPlayerList().broadcastAll(
                new ClientboundSetTimePacket(level.getGameTime(), level.getDayTime(), doDaylight),
                level.dimension()
        );
    }

    private static void retreatRemainingRaiders(ServerLevel level, List<Monster> mobs) {
        for (Monster mob : mobs) {
            if (mob != null && mob.isAlive()) {
                level.sendParticles(ParticleTypes.SMOKE, mob.getX(), mob.getY() + 0.8D, mob.getZ(),
                        10, 0.25D, 0.35D, 0.25D, 0.02D);
                mob.discard();
            }
        }
    }

    private static boolean spawnNightRaidWave(
            MinecraftServer server,
            ServerLevel level,
            PlayerSettlement settlement,
            ServerPlayer owner,
            BlockPos totemPos,
            int raidLevel,
            int maxWaveSize
    ) {
        String dim = level.dimension().location().toString();
        List<EarthlingEntity> activeEntities = collectActiveEarthlingsInDimension(server, settlement, dim);
        LivingEntity primaryTarget = !activeEntities.isEmpty() ? activeEntities.get(0) : owner;

        List<SurgeMobType> wave = NightRaidPlanner.planWaveForLevel(raidLevel, maxWaveSize);
        if (wave.isEmpty()) {
            return false;
        }

        double baseAngle = level.random.nextDouble() * Math.PI * 2.0D;
        BlockPos anchorPos = findRaidSpawnAnchor(level, settlement, dim, totemPos, baseAngle);
        if (anchorPos == null) {
            return false;
        }

        List<UUID> spawnedIds = new ArrayList<>(wave.size());
        for (int i = 0; i < wave.size(); i++) {
            BlockPos spawnPos = findNearbyGroundSpawn(level, anchorPos, i == 0 ? 0 : 4);
            if (spawnPos == null) {
                continue;
            }
            Monster mob = createRaidMob(level, wave.get(i));
            if (mob == null) {
                continue;
            }
            mob.moveTo(spawnPos.getX() + 0.5, spawnPos.getY(), spawnPos.getZ() + 0.5,
                    level.random.nextFloat() * 360.0F, 0.0F);
            mob.setPersistenceRequired();
            if (mob instanceof HollowHuskEntity husk) {
                husk.initRaidLoadout(level, raidLevel);
            }
            LivingEntity target = !activeEntities.isEmpty()
                    ? activeEntities.get(i % activeEntities.size())
                    : primaryTarget;
            if (target != null && target.isAlive()) {
                mob.setTarget(target);
            }
            level.addFreshEntity(mob);
            spawnedIds.add(mob.getUUID());
        }

        if (spawnedIds.isEmpty()) {
            return false;
        }

        settlement.startActiveRaid(raidLevel, dim, spawnedIds);
        level.playSound(null, totemPos, SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 0.35F, 0.65F);
        PacketDistributor.sendToPlayer(
                owner,
                new S2CEarthlingAlertPacket(
                        Component.translatable("alert.hearthling.night_raid_approaching",
                                raidLevel, spawnedIds.size(), anchorPos.getX(), anchorPos.getZ()),
                        true
                )
        );
        RuneStoneItem.syncSettlementSnapshot(owner);
        return true;
    }

    private static List<EarthlingEntity> collectActiveEarthlingsInDimension(
            MinecraftServer server,
            PlayerSettlement settlement,
            String dim
    ) {
        List<EarthlingEntity> result = new ArrayList<>();
        for (EarthlingRecord rec : settlement.getEarthlings()) {
            if (rec.getStatus() != EarthlingRecord.Status.ACTIVE || rec.getActiveEntityId() == null) {
                continue;
            }
            EarthlingEntity e = TotemRitualService.findActiveEntity(server, rec.getActiveEntityId());
            if (e != null && e.isAlive() && dim.equals(e.level().dimension().location().toString())) {
                result.add(e);
            }
        }
        return result;
    }

    private static BlockPos findRaidSpawnAnchor(
            ServerLevel level,
            PlayerSettlement settlement,
            String dim,
            BlockPos totemPos,
            double baseAngle
    ) {
        for (int attempt = 0; attempt < 8; attempt++) {
            double angle = baseAngle + attempt * (Math.PI / 4.0D);
            int dist = NightRaidPlanner.DEFAULT_RAID_MIN_RADIUS
                    + level.random.nextInt(NightRaidPlanner.DEFAULT_RAID_MAX_RADIUS - NightRaidPlanner.DEFAULT_RAID_MIN_RADIUS + 1);
            int[] off = NightRaidPlanner.computeRingOffset(angle, dist);
            int x = totemPos.getX() + off[0];
            int z = totemPos.getZ() + off[1];
            if (BrightAuraService.isInsideBrightAuraXZ(settlement, dim, x, z)) {
                continue;
            }
            BlockPos probe = new BlockPos(x, totemPos.getY(), z);
            if (!level.isLoaded(probe)) {
                continue;
            }
            int surfaceY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            int minY = level.getMinBuildHeight() + 1;
            int maxY = level.getMaxBuildHeight() - 2;
            int y = Math.max(minY, Math.min(maxY, surfaceY));
            BlockPos candidate = new BlockPos(x, y, z);
            if (isStandableSpawn(level, candidate)) {
                return candidate;
            }
            BlockPos near = findNearbyGroundSpawn(level, new BlockPos(x, totemPos.getY(), z), 5);
            if (near != null && !BrightAuraService.isInsideBrightAuraXZ(settlement, dim, near.getX(), near.getZ())) {
                return near;
            }
        }
        return null;
    }

    private static BlockPos findNearbyGroundSpawn(ServerLevel level, BlockPos center, int spread) {
        for (int attempt = 0; attempt < 8; attempt++) {
            int dx = spread == 0 ? 0 : level.random.nextInt(spread * 2 + 1) - spread;
            int dz = spread == 0 ? 0 : level.random.nextInt(spread * 2 + 1) - spread;
            for (int dy = 3; dy >= -4; dy--) {
                BlockPos p = center.offset(dx, dy, dz);
                if (level.isLoaded(p) && isStandableSpawn(level, p)) {
                    return p;
                }
            }
        }
        return null;
    }

    private static boolean isStandableSpawn(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).isAir()
                && level.getBlockState(pos.above()).isAir()
                && level.getBlockState(pos.below()).isSolidRender(level, pos.below());
    }

    private static Monster createRaidMob(ServerLevel level, SurgeMobType type) {
        return switch (type) {
            case UMBRAL_WISP -> ModEntities.UMBRAL_WISP.get().create(level);
            case HOLLOW_HUSK -> ModEntities.HOLLOW_HUSK.get().create(level);
            case HOLLOW_MYSTIC -> ModEntities.HOLLOW_MYSTIC.get().create(level);
            case ECLIPSE_WARDEN -> ModEntities.ECLIPSE_WARDEN.get().create(level);
        };
    }

    private static ServerLevel resolveLevel(MinecraftServer server, String dimensionId) {
        if (server == null || dimensionId == null || dimensionId.isBlank()) {
            return null;
        }
        ResourceLocation rl = ResourceLocation.tryParse(dimensionId);
        if (rl == null) {
            return null;
        }
        ResourceKey<Level> key = ResourceKey.create(Registries.DIMENSION, rl);
        return server.getLevel(key);
    }
}

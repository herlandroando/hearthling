package com.greenmine.hearthling.entity;

import com.greenmine.hearthling.config.EarthlingServerConfig;
import com.greenmine.hearthling.item.RuneStoneItem;
import com.greenmine.hearthling.settlement.EarthlingRecord;
import com.greenmine.hearthling.settlement.GuardDutyMode;
import com.greenmine.hearthling.settlement.PlayerSettlement;
import com.greenmine.hearthling.settlement.SettlementSavedData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

import java.util.UUID;

/**
 * NeoForge event guard preventing allied summons and pets from locking onto or damaging
 * an owner's Earthling even when third-party mods bypass {@code OwnableEntity}/{@code isAlliedTo},
 * and alerting nearby Guard Earthlings when their owner or allied Earthlings are targeted or hurt.
 */
public final class EarthlingAllianceHandler {
    private static final double GUARD_DAMAGE_ALERT_RANGE_SQ = 32.0D * 32.0D;
    private static final double GUARD_TARGET_ALERT_RANGE_SQ = 24.0D * 24.0D;

    private EarthlingAllianceHandler() {}

    @SubscribeEvent
    public static void onLivingChangeTarget(LivingChangeTargetEvent event) {
        LivingEntity newTarget = event.getNewAboutToBeSetTarget();
        LivingEntity attacker = event.getEntity();
        if (attacker == null || attacker.level().isClientSide || !(attacker.level() instanceof ServerLevel sl)) {
            return;
        }

        if (newTarget instanceof EarthlingEntity earthling) {
            if (EarthlingServerConfig.PREVENT_ALLIED_SUMMON_FRIENDLY_FIRE.get()
                    && EarthlingAllianceHelper.isAlliedForCombat(earthling, attacker)) {
                event.setNewAboutToBeSetTarget(null);
                event.setCanceled(true);
                return;
            }
            if (earthling.getOwnerUuid() != null) {
                notifyNearbyGuardsOfThreat(sl, earthling.getOwnerUuid(), earthling, attacker, false);
            }
            return;
        }

        if (newTarget instanceof ServerPlayer player) {
            notifyNearbyGuardsOfThreat(sl, player.getUUID(), player, attacker, false);
        }
    }

    @SubscribeEvent
    public static void onLivingIncomingDamage(LivingIncomingDamageEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim == null || victim.level().isClientSide || !(victim.level() instanceof ServerLevel sl)) {
            return;
        }

        DamageSource source = event.getSource();
        if (victim instanceof EarthlingEntity earthling) {
            if (EarthlingAllianceHelper.shouldBlockFriendlyFire(earthling, source)) {
                EarthlingAllianceHelper.clearTargetIfTargeting(source, earthling);
                event.setCanceled(true);
                return;
            }
        }

        if (event.isCanceled() || event.getAmount() <= 0.0F) {
            return;
        }
        if (!(source.getEntity() instanceof LivingEntity attacker)) {
            return;
        }

        UUID ownerUuid = null;
        if (victim instanceof ServerPlayer player) {
            ownerUuid = player.getUUID();
        } else if (victim instanceof EarthlingEntity earthling) {
            ownerUuid = earthling.getOwnerUuid();
        }
        if (ownerUuid != null) {
            notifyNearbyGuardsOfThreat(sl, ownerUuid, victim, attacker, true);
        }
    }

    private static void notifyNearbyGuardsOfThreat(
            ServerLevel sl,
            UUID ownerUuid,
            LivingEntity victim,
            LivingEntity attacker,
            boolean isDamageEvent
    ) {
        if (ownerUuid == null || victim == null || attacker == null) return;
        if (!attacker.isAlive() || attacker.isRemoved() || attacker instanceof net.minecraft.world.entity.player.Player) {
            return;
        }

        PlayerSettlement settlement = SettlementSavedData.get(sl.getServer()).getIfPresent(ownerUuid);
        if (settlement == null) return;

        String dimId = sl.dimension().location().toString();
        double maxDistSq = isDamageEvent ? GUARD_DAMAGE_ALERT_RANGE_SQ : GUARD_TARGET_ALERT_RANGE_SQ;

        for (EarthlingRecord rec : settlement.getEarthlings()) {
            if (rec.getStatus() != EarthlingRecord.Status.ACTIVE) continue;
            if (rec.getActiveEntityId() == null) continue;
            if (!dimId.equals(rec.getLastDimension())) continue;

            Entity entity = sl.getEntity(rec.getActiveEntityId());
            if (!(entity instanceof EarthlingEntity guard) || !guard.isAlive() || guard.level() != sl) continue;
            if (guard.isScared() || !guard.isGuardCapable(sl)) continue;

            if (!isDamageEvent) {
                GuardDutyMode mode = guard.resolveGuardDutyMode(sl);
                if (mode != GuardDutyMode.FOLLOW_PLAYER && mode != GuardDutyMode.ESCORT_EARTHLING) {
                    continue;
                }
            }

            if (guard.distanceToSqr(victim) <= maxDistSq || guard.distanceToSqr(attacker) <= maxDistSq) {
                guard.notifyAllyUnderAttack(victim, attacker, isDamageEvent);
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            RuneStoneItem.syncSettlementSnapshot(sp);
        }
    }

    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            RuneStoneItem.syncSettlementSnapshot(sp);
        }
    }
}

package com.greenmine.hearthling.entity.boss;

import com.greenmine.hearthling.entity.EarthlingEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import java.util.List;

/**
 * Server-side NeoForge event hooks for Void Weaver's Area Weave Bind:
 * counts Sword swings against blocks or entities (including rescuing bound allies).
 */
public final class VoidWeaverEventHandlers {
    private VoidWeaverEventHandlers() {}

    @SubscribeEvent
    public static void onAttackEntity(AttackEntityEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        LivingEntity target = event.getTarget() instanceof LivingEntity le ? le : null;
        AABB box = player.getBoundingBox().inflate(48.0D);
        List<VoidWeaverEntity> bosses = player.serverLevel().getEntitiesOfClass(VoidWeaverEntity.class, box, VoidWeaverEntity::isAlive);
        for (VoidWeaverEntity boss : bosses) {
            if (target != null && boss.isEntityBound(target.getUUID())) {
                if (boss.handleBoundSwingAttempt(player, target)) {
                    // Protect friendly Earthlings/players from sword damage while cutting them free
                    if (target instanceof EarthlingEntity || target instanceof ServerPlayer) {
                        event.setCanceled(true);
                    }
                    return;
                }
            }
            if (boss.handleBoundSwingAttempt(player, null)) {
                return;
            }
        }
    }

    @SubscribeEvent
    public static void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (event.getAction() != PlayerInteractEvent.LeftClickBlock.Action.START) return;
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        AABB box = player.getBoundingBox().inflate(48.0D);
        List<VoidWeaverEntity> bosses = player.serverLevel().getEntitiesOfClass(VoidWeaverEntity.class, box, VoidWeaverEntity::isAlive);
        for (VoidWeaverEntity boss : bosses) {
            if (boss.handleBoundSwingAttempt(player, null)) {
                return;
            }
        }
    }
}

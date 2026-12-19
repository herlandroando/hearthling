package com.greenmine.hearthling.earthling.sim;

import com.greenmine.hearthling.earthling.task.TaskSettings;
import com.greenmine.hearthling.entity.EarthlingAllianceHelper;
import com.greenmine.hearthling.entity.EarthlingEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ambient.AmbientCreature;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.Tags;

import java.util.List;
import java.util.Locale;

/**
 * Pure and world-level filtering logic for Mob Capture Orbs and Earthling mob capture.
 */
public final class CaptureFilter {
    public static final double DEFAULT_PEN_SAFE_RADIUS = 5.0;

    private CaptureFilter() {}

    public static boolean isHardBlocked(Entity entity) {
        if (entity == null || !entity.isAlive()) return true;
        if (entity instanceof Player || entity instanceof EarthlingEntity) return true;
        if (entity instanceof EnderDragon || entity instanceof WitherBoss || entity instanceof Warden) return true;
        return entity.getType().is(Tags.EntityTypes.BOSSES);
    }

    public static boolean isInsidePenSafeZone(double ex, double ey, double ez, BlockPos penPos, double safeRadius) {
        if (penPos == null) return false;
        double dx = ex - (penPos.getX() + 0.5);
        double dz = ez - (penPos.getZ() + 0.5);
        double dy = Math.abs(ey - penPos.getY());
        return (dx * dx + dz * dz) <= (safeRadius * safeRadius) && dy <= 4.0;
    }

    public static boolean matchesRules(
            String entityTypeId,
            boolean isPassive,
            boolean isNeutral,
            boolean isHostile,
            boolean allowPassive,
            boolean allowNeutral,
            boolean allowHostile,
            boolean serverAllowHostile,
            List<String> entityFilter
    ) {
        if (entityTypeId == null || entityTypeId.isBlank()) return false;

        if (entityFilter != null && !entityFilter.isEmpty()) {
            String normalizedId = entityTypeId.trim().toLowerCase(Locale.ROOT);
            boolean matchedFilter = false;
            for (String rule : entityFilter) {
                if (rule == null || rule.isBlank()) continue;
                String normalizedRule = rule.trim().toLowerCase(Locale.ROOT);
                if (normalizedRule.equals(normalizedId)) {
                    matchedFilter = true;
                    break;
                }
                if (normalizedRule.endsWith(":*") && normalizedId.startsWith(normalizedRule.substring(0, normalizedRule.length() - 1))) {
                    matchedFilter = true;
                    break;
                }
            }
            if (!matchedFilter) return false;
        }

        if (isHostile) {
            return allowHostile && serverAllowHostile;
        }
        if (isNeutral) {
            return allowNeutral;
        }
        if (isPassive) {
            return allowPassive;
        }
        return false;
    }

    public static boolean canPlayerCapture(LivingEntity target) {
        return target != null && !isHardBlocked(target);
    }

    public static boolean canEarthlingCapture(
            LivingEntity target,
            TaskSettings settings,
            BlockPos penPos,
            boolean serverAllowHostile
    ) {
        if (target == null || settings == null || isHardBlocked(target)) {
            return false;
        }
        if (settings.isCaptureReleaseAtPen() && penPos != null
                && isInsidePenSafeZone(target.getX(), target.getY(), target.getZ(), penPos, DEFAULT_PEN_SAFE_RADIUS)) {
            return false;
        }
        // Protect named mobs, tamed pets, and owned summons unless explicitly whitelisted in captureEntityFilter
        if (settings.getCaptureEntityFilter().isEmpty()) {
            if (target.hasCustomName()) return false;
            if (target instanceof TamableAnimal t && t.isTame()) return false;
            if (target instanceof AbstractHorse h && h.isTamed()) return false;
            if (EarthlingAllianceHelper.hasAnyOwner(target)) return false;
        }
        ResourceLocation key = BuiltInRegistries.ENTITY_TYPE.getKey(target.getType());
        if (key == null) return false;

        boolean isHostile = target instanceof Enemy;
        boolean isNeutral = !isHostile && (target instanceof NeutralMob || target instanceof AbstractVillager);
        boolean isPassive = !isHostile && !isNeutral
                && (target instanceof Animal || target instanceof WaterAnimal || target instanceof AmbientCreature
                || (target instanceof Mob && !(target instanceof Enemy)));

        return matchesRules(
                key.toString(),
                isPassive,
                isNeutral,
                isHostile,
                settings.isCapturePassive(),
                settings.isCaptureNeutral(),
                settings.isCaptureHostile(),
                serverAllowHostile,
                settings.getCaptureEntityFilter()
        );
    }
}

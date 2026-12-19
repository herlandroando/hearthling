package com.greenmine.hearthling.earthling.task;

import com.greenmine.hearthling.config.EarthlingServerConfig;
import com.greenmine.hearthling.entity.EarthlingAllianceHelper;
import com.greenmine.hearthling.entity.EarthlingEntity;
import com.greenmine.hearthling.settlement.PlayerSettlement;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Unified hostile-target classification for Guard Earthlings, Bright Torch defense,
 * Multi-Work Guard threat checks, and Mystic threat kiting.
 *
 * <p>Supports vanilla {@link Enemy} implementations, {@link MobCategory#MONSTER} modded mobs,
 * Brain/NeutralMob/recent-damage attackers chasing or hurting the owner or allied Earthlings,
 * and configurable whitelist/blacklist entity rules.</p>
 */
public final class HostileTargetHelper {
    private static final int RECENT_HURT_WINDOW_TICKS = 100;

    private record CompiledEntityRules(
            List<String> sourceRules,
            Set<EntityType<?>> exactTypes,
            Set<String> namespacePrefixes,
            Set<TagKey<EntityType<?>>> entityTags
    ) {
        boolean matches(EntityType<?> type) {
            if (type == null) return false;
            if (exactTypes.contains(type)) return true;
            if (!namespacePrefixes.isEmpty()) {
                ResourceLocation key = BuiltInRegistries.ENTITY_TYPE.getKey(type);
                if (key != null && namespacePrefixes.contains(key.getNamespace().toLowerCase(Locale.ROOT))) {
                    return true;
                }
            }
            for (TagKey<EntityType<?>> tag : entityTags) {
                if (type.is(tag)) {
                    return true;
                }
            }
            return false;
        }
    }

    private static volatile CompiledEntityRules cachedWhitelist;
    private static volatile CompiledEntityRules cachedBlacklist;

    private HostileTargetHelper() {}

    /**
     * Returns true when {@code candidate} is a valid hostile or active-attacker target
     * for {@code guard} (and optionally its {@code owner}).
     */
    public static boolean isGuardTarget(EarthlingEntity guard, LivingEntity owner, LivingEntity candidate) {
        if (guard == null || candidate == null || candidate == guard) return false;
        boolean alive = candidate.isAlive() && !candidate.isRemoved();
        boolean isPlayer = candidate instanceof Player;
        boolean isAllied = EarthlingAllianceHelper.isAlliedForCombat(guard, candidate);
        boolean isBlacklisted = matchesBlacklist(candidate.getType());
        boolean isWhitelisted = matchesWhitelist(candidate.getType());
        boolean isEnemyInterface = candidate instanceof Enemy;
        boolean isMonsterCategory = candidate.getType().getCategory() == MobCategory.MONSTER;
        boolean isTamedOrOwned = isTamedOrOwned(candidate);
        boolean activeThreat = isActivelyThreateningAllies(guard, owner, candidate);

        return GuardCombatLogic.classifyGuardTarget(
                alive,
                isPlayer,
                isAllied,
                isBlacklisted,
                isWhitelisted,
                isEnemyInterface,
                isMonsterCategory,
                isTamedOrOwned,
                activeThreat
        );
    }

    /**
     * Returns true when {@code candidate} is valid to keep/accept as an urgent guard target
     * (used for event-driven alerts when an ally or torch is attacked).
     */
    public static boolean isValidUrgentTarget(EarthlingEntity guard, LivingEntity owner, LivingEntity candidate) {
        if (guard == null || candidate == null || candidate == guard) return false;
        if (!candidate.isAlive() || candidate.isRemoved() || candidate instanceof Player) return false;
        if (EarthlingAllianceHelper.isAlliedForCombat(guard, candidate)) return false;
        return !matchesBlacklist(candidate.getType());
    }

    /**
     * Returns true when {@code candidate} can damage a Bright Torch and alert nearby Guards.
     */
    public static boolean isTorchAttackerCandidate(PlayerSettlement settlement, LivingEntity candidate) {
        if (candidate == null || !candidate.isAlive() || candidate.isRemoved()) return false;
        if (candidate instanceof Player || candidate instanceof EarthlingEntity) return false;
        if (matchesBlacklist(candidate.getType())) return false;

        if (settlement != null) {
            UUID ownerUuid = settlement.getOwnerUuid();
            UUID entityOwner = EarthlingAllianceHelper.resolveThirdPartyOwnerUuid(candidate);
            if (EarthlingAllianceHelper.isSameOwner(ownerUuid, entityOwner)) {
                return false;
            }
        }
        if (isTamedOrOwned(candidate)) {
            return false;
        }
        return matchesWhitelist(candidate.getType())
                || candidate instanceof Enemy
                || candidate.getType().getCategory() == MobCategory.MONSTER;
    }

    /**
     * Returns true if {@code candidate} is actively targeting, angry at, or recently hurt
     * {@code guard}, {@code owner}, or another allied Earthling.
     */
    public static boolean isActivelyThreateningAllies(EarthlingEntity guard, LivingEntity owner, LivingEntity candidate) {
        if (guard == null || candidate == null) return false;
        UUID ownerUuid = owner != null ? owner.getUUID() : guard.getOwnerUuid();

        if (candidate instanceof Mob mob) {
            if (isProtectedAlly(guard, owner, ownerUuid, mob.getTarget())) {
                return true;
            }
            LivingEntity brainTarget = tryGetBrainAttackTarget(mob);
            if (isProtectedAlly(guard, owner, ownerUuid, brainTarget)) {
                return true;
            }
        }

        if (candidate instanceof NeutralMob neutral) {
            UUID angerTarget = neutral.getPersistentAngerTarget();
            if (isProtectedAllyUuid(guard, ownerUuid, angerTarget)) {
                return true;
            }
        }

        LivingEntity lastHurt = candidate.getLastHurtMob();
        if (isProtectedAlly(guard, owner, ownerUuid, lastHurt)
                && (candidate.tickCount - candidate.getLastHurtMobTimestamp()) <= RECENT_HURT_WINDOW_TICKS) {
            return true;
        }

        if (guard.getLastHurtByMob() == candidate
                && (guard.tickCount - guard.getLastHurtByMobTimestamp()) <= RECENT_HURT_WINDOW_TICKS) {
            return true;
        }

        if (owner != null && owner.getLastHurtByMob() == candidate
                && (owner.tickCount - owner.getLastHurtByMobTimestamp()) <= RECENT_HURT_WINDOW_TICKS) {
            return true;
        }

        return false;
    }

    /**
     * Returns true if {@code candidate} is actively targeting, angry at, or recently hurt {@code target}.
     */
    public static boolean isActivelyTargetingEntity(LivingEntity candidate, LivingEntity target) {
        if (candidate == null || target == null) return false;
        if (candidate instanceof Mob mob) {
            if (mob.getTarget() == target) return true;
            if (tryGetBrainAttackTarget(mob) == target) return true;
        }
        if (candidate instanceof NeutralMob neutral && target.getUUID().equals(neutral.getPersistentAngerTarget())) {
            return true;
        }
        if (candidate.getLastHurtMob() == target
                && (candidate.tickCount - candidate.getLastHurtMobTimestamp()) <= RECENT_HURT_WINDOW_TICKS) {
            return true;
        }
        return target.getLastHurtByMob() == candidate
                && (target.tickCount - target.getLastHurtByMobTimestamp()) <= RECENT_HURT_WINDOW_TICKS;
    }

    /**
     * Returns true if {@code entity} is a protected ally of {@code guard} (the guard itself,
     * its owner, or an allied Earthling).
     */
    public static boolean isProtectedAlly(EarthlingEntity guard, LivingEntity owner, UUID ownerUuid, Entity entity) {
        if (entity == null || guard == null) return false;
        if (entity == guard) return true;
        if (owner != null && entity == owner) return true;
        if (ownerUuid != null && entity.getUUID().equals(ownerUuid)) return true;
        return entity instanceof EarthlingEntity otherEarthling
                && EarthlingAllianceHelper.isSameOwner(ownerUuid, otherEarthling.getOwnerUuid());
    }

    private static boolean isProtectedAllyUuid(EarthlingEntity guard, UUID ownerUuid, UUID targetUuid) {
        if (targetUuid == null || guard == null) return false;
        if (targetUuid.equals(guard.getUUID())) return true;
        if (ownerUuid != null && targetUuid.equals(ownerUuid)) return true;
        if (guard.level() instanceof ServerLevel sl) {
            Entity target = sl.getEntity(targetUuid);
            return target instanceof EarthlingEntity otherEarthling
                    && EarthlingAllianceHelper.isSameOwner(ownerUuid, otherEarthling.getOwnerUuid());
        }
        return false;
    }

    private static boolean isTamedOrOwned(LivingEntity entity) {
        if (entity instanceof TamableAnimal tamable && tamable.isTame()) return true;
        if (entity instanceof AbstractHorse horse && horse.isTamed()) return true;
        return EarthlingAllianceHelper.hasAnyOwner(entity);
    }

    private static LivingEntity tryGetBrainAttackTarget(Mob mob) {
        var brain = mob.getBrain();
        if (!brain.hasMemoryValue(MemoryModuleType.ATTACK_TARGET)) {
            return null;
        }
        Optional<LivingEntity> opt = brain.getMemory(MemoryModuleType.ATTACK_TARGET);
        return opt != null ? opt.orElse(null) : null;
    }

    public static boolean matchesWhitelist(EntityType<?> type) {
        List<String> rules = EarthlingServerConfig.getGuardHostileWhitelist();
        if (rules.isEmpty()) return false;
        CompiledEntityRules compiled = cachedWhitelist;
        if (compiled == null || !compiled.sourceRules().equals(rules)) {
            compiled = compileRules(rules);
            cachedWhitelist = compiled;
        }
        return compiled.matches(type);
    }

    public static boolean matchesBlacklist(EntityType<?> type) {
        List<String> rules = EarthlingServerConfig.getGuardHostileBlacklist();
        if (rules.isEmpty()) return false;
        CompiledEntityRules compiled = cachedBlacklist;
        if (compiled == null || !compiled.sourceRules().equals(rules)) {
            compiled = compileRules(rules);
            cachedBlacklist = compiled;
        }
        return compiled.matches(type);
    }

    private static CompiledEntityRules compileRules(List<String> rules) {
        Set<EntityType<?>> exact = new HashSet<>();
        Set<String> prefixes = new HashSet<>();
        Set<TagKey<EntityType<?>>> tags = new HashSet<>();

        for (String raw : rules) {
            if (raw == null || raw.isBlank()) continue;
            String entry = raw.trim().toLowerCase(Locale.ROOT);
            if (entry.startsWith("#") || entry.startsWith("tag:")) {
                String tagStr = entry.startsWith("#") ? entry.substring(1) : entry.substring(4);
                ResourceLocation rl = ResourceLocation.tryParse(tagStr);
                if (rl != null) {
                    tags.add(TagKey.create(Registries.ENTITY_TYPE, rl));
                }
            } else if (entry.endsWith(":*")) {
                String ns = entry.substring(0, entry.length() - 2);
                if (!ns.isEmpty()) {
                    prefixes.add(ns);
                }
            } else {
                ResourceLocation rl = ResourceLocation.tryParse(entry);
                if (rl != null && BuiltInRegistries.ENTITY_TYPE.containsKey(rl)) {
                    EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.get(rl);
                    if (type != null) {
                        exact.add(type);
                    }
                }
            }
        }
        return new CompiledEntityRules(List.copyOf(rules), Set.copyOf(exact), Set.copyOf(prefixes), Set.copyOf(tags));
    }
}

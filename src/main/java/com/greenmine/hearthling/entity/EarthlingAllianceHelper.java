package com.greenmine.hearthling.entity;

import com.greenmine.hearthling.config.EarthlingServerConfig;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.player.Player;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Shared ownership and alliance resolution helpers for Earthling companions.
 * Supports vanilla {@link OwnableEntity}, scoreboard teams, Forge PersistentData tags,
 * and common third-party summon getter methods without hard mod dependencies.
 */
public final class EarthlingAllianceHelper {
    private static final List<String> OWNER_NBT_KEYS = List.of(
            "Owner",
            "OwnerUUID",
            "ownerUUID",
            "Summoner",
            "SummonerUUID",
            "CasterUUID",
            "caster"
    );

    private static final List<String> OWNER_UUID_METHOD_NAMES = List.of(
            "getOwnerUUID",
            "getOwnerUuid",
            "getSummonerUUID"
    );

    private static final List<String> OWNER_ENTITY_METHOD_NAMES = List.of(
            "getOwner",
            "getSummoner"
    );

    private static final ClassValue<Optional<OwnerAccessor>> OWNER_ACCESSOR_CACHE = new ClassValue<>() {
        @Override
        protected Optional<OwnerAccessor> computeValue(Class<?> type) {
            return discoverOwnerAccessor(type);
        }
    };

    private EarthlingAllianceHelper() {}

    /**
     * Pure UUID equality helper for unit tests and ownership comparisons.
     */
    public static boolean isSameOwner(UUID ownerA, UUID ownerB) {
        return ownerA != null && ownerA.equals(ownerB);
    }

    /**
     * Extracts an owner UUID from common Forge PersistentData / NBT keys if present.
     */
    public static UUID readOwnerUuidFromTag(CompoundTag tag) {
        if (tag == null) return null;
        for (String key : OWNER_NBT_KEYS) {
            if (tag.hasUUID(key)) {
                return tag.getUUID(key);
            }
            if (tag.contains(key, Tag.TAG_STRING)) {
                String raw = tag.getString(key);
                if (!raw.isBlank()) {
                    try {
                        return UUID.fromString(raw.trim());
                    } catch (IllegalArgumentException ignored) {
                        // Not a UUID string; continue checking remaining keys.
                    }
                }
            }
        }
        return null;
    }

    /**
     * Resolves an entity's owner UUID across {@link OwnableEntity}, PersistentData tags,
     * and cached third-party owner/summoner methods.
     */
    public static UUID resolveThirdPartyOwnerUuid(Entity entity) {
        if (entity == null) return null;
        if (entity instanceof OwnableEntity ownable) {
            UUID uuid = ownable.getOwnerUUID();
            if (uuid != null) return uuid;
            LivingEntity owner = ownable.getOwner();
            if (owner != null) return owner.getUUID();
        }
        UUID fromTag = readOwnerUuidFromTag(entity.getPersistentData());
        if (fromTag != null) {
            return fromTag;
        }
        return resolveOwnerUuidByMethod(entity);
    }

    static UUID resolveOwnerUuidByMethod(Object instance) {
        if (instance == null) return null;
        Optional<OwnerAccessor> accessor = OWNER_ACCESSOR_CACHE.get(instance.getClass());
        return accessor.map(ownerAccessor -> ownerAccessor.readOwnerUuid(instance)).orElse(null);
    }

    /**
     * Returns true if {@code entity} belongs to any owner/summoner.
     */
    public static boolean hasAnyOwner(Entity entity) {
        return resolveThirdPartyOwnerUuid(entity) != null;
    }

    /**
     * Checks whether {@code other} is allied to {@code earthling} (itself, its owner,
     * an entity owned by the same player, or an entity allied to the Earthling's owner).
     * Does not invoke {@code other.isAlliedTo(earthling)} to prevent mutual recursion.
     */
    public static boolean isAlliedEntity(EarthlingEntity earthling, Entity other) {
        if (earthling == null || other == null) return false;
        if (other == earthling) return true;

        UUID ownerUuid = earthling.getOwnerUuid();
        if (ownerUuid != null) {
            if (other.getUUID().equals(ownerUuid)) {
                return true;
            }
            UUID otherOwnerUuid = resolveThirdPartyOwnerUuid(other);
            if (isSameOwner(ownerUuid, otherOwnerUuid)) {
                return true;
            }
            LivingEntity owner = earthling.getOwner();
            if (owner != null) {
                if (owner.isAlliedTo(other)) {
                    return true;
                }
                if (other instanceof OwnableEntity ownable && ownable.getOwner() != null
                        && owner.isAlliedTo(ownable.getOwner())) {
                    return true;
                }
                if (otherOwnerUuid != null && earthling.level() != null) {
                    Player otherOwner = earthling.level().getPlayerByUUID(otherOwnerUuid);
                    if (otherOwner != null && owner.isAlliedTo(otherOwner)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /**
     * Symmetric alliance check safe to call from Forge event handlers (outside {@code Entity.isAlliedTo}).
     */
    public static boolean isAlliedForCombat(EarthlingEntity earthling, Entity other) {
        if (earthling == null || other == null) return false;
        return earthling.isAlliedTo(other) || other.isAlliedTo(earthling);
    }

    /**
     * Returns true if damage from {@code source} should be blocked as allied summon friendly fire.
     */
    public static boolean shouldBlockFriendlyFire(EarthlingEntity earthling, DamageSource source) {
        if (earthling == null || source == null) return false;
        if (!EarthlingServerConfig.PREVENT_ALLIED_SUMMON_FRIENDLY_FIRE.get()) return false;
        Entity attacker = source.getEntity();
        if (attacker == null || attacker instanceof Player) return false;
        return isAlliedForCombat(earthling, attacker);
    }

    /**
     * Clears a mob's attack target if it is currently locked onto {@code earthling}.
     */
    public static void clearTargetIfTargeting(DamageSource source, EarthlingEntity earthling) {
        if (source == null || earthling == null) return;
        if (source.getEntity() instanceof Mob mob && mob.getTarget() == earthling) {
            mob.setTarget(null);
        }
    }

    private static Optional<OwnerAccessor> discoverOwnerAccessor(Class<?> type) {
        if (OwnableEntity.class.isAssignableFrom(type) || Player.class.isAssignableFrom(type)) {
            return Optional.empty();
        }
        for (String name : OWNER_UUID_METHOD_NAMES) {
            Method m = findNoArgMethod(type, name, UUID.class);
            if (m != null) {
                return Optional.of(entity -> {
                    try {
                        return (UUID) m.invoke(entity);
                    } catch (ReflectiveOperationException | RuntimeException ignored) {
                        return null;
                    }
                });
            }
        }
        for (String name : OWNER_ENTITY_METHOD_NAMES) {
            Method m = findNoArgMethod(type, name, Entity.class);
            if (m != null) {
                return Optional.of(entity -> {
                    try {
                        Object res = m.invoke(entity);
                        return res instanceof Entity e ? e.getUUID() : null;
                    } catch (ReflectiveOperationException | RuntimeException ignored) {
                        return null;
                    }
                });
            }
        }
        return Optional.empty();
    }

    private static Method findNoArgMethod(Class<?> type, String name, Class<?> expectedReturnUpperBound) {
        try {
            Method m = type.getMethod(name);
            if (expectedReturnUpperBound.isAssignableFrom(m.getReturnType())) {
                return m;
            }
        } catch (NoSuchMethodException | SecurityException ignored) {
            // Method does not exist or is inaccessible.
        }
        return null;
    }

    @FunctionalInterface
    private interface OwnerAccessor {
        UUID readOwnerUuid(Object entity);
    }
}

package com.greenmine.hearthling.registry;

import com.greenmine.hearthling.HearthlingMod;
import com.greenmine.hearthling.entity.EarthlingEntity;
import com.greenmine.hearthling.entity.MineRopeRideEntity;
import com.greenmine.hearthling.entity.boss.VoidCrackPortalEntity;
import com.greenmine.hearthling.entity.boss.VoidWeaverEntity;
import com.greenmine.hearthling.entity.enemy.AmethystBoltEntity;
import com.greenmine.hearthling.entity.enemy.AmethystCrystalEntity;
import com.greenmine.hearthling.entity.enemy.EclipseWardenEntity;
import com.greenmine.hearthling.entity.enemy.ExplodedAmethystShardEntity;
import com.greenmine.hearthling.entity.enemy.HollowHuskEntity;
import com.greenmine.hearthling.entity.enemy.HollowMysticEntity;
import com.greenmine.hearthling.entity.enemy.UmbralWispEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModEntities {
    public static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.ENTITY_TYPE, HearthlingMod.MOD_ID);

    public static final DeferredHolder<EntityType<?>, EntityType<EarthlingEntity>> EARTHLING = ENTITIES.register(
            "earthling",
            () -> EntityType.Builder.of(EarthlingEntity::new, MobCategory.CREATURE)
                    .sized(0.6F, 1.52F)
                    .clientTrackingRange(64)
                    .updateInterval(3)
                    .build("earthling")
    );

    public static final DeferredHolder<EntityType<?>, EntityType<UmbralWispEntity>> UMBRAL_WISP = ENTITIES.register(
            "umbral_wisp",
            () -> EntityType.Builder.of(UmbralWispEntity::new, MobCategory.MONSTER)
                    .sized(0.75F, 1.15F)
                    .clientTrackingRange(64)
                    .updateInterval(3)
                    .build("umbral_wisp")
    );

    public static final DeferredHolder<EntityType<?>, EntityType<HollowHuskEntity>> HOLLOW_HUSK = ENTITIES.register(
            "hollow_husk",
            () -> EntityType.Builder.of(HollowHuskEntity::new, MobCategory.MONSTER)
                    .sized(0.65F, 1.55F)
                    .clientTrackingRange(64)
                    .updateInterval(3)
                    .build("hollow_husk")
    );

    public static final DeferredHolder<EntityType<?>, EntityType<HollowMysticEntity>> HOLLOW_MYSTIC = ENTITIES.register(
            "hollow_mystic",
            () -> EntityType.Builder.of(HollowMysticEntity::new, MobCategory.MONSTER)
                    .sized(0.78F, 1.85F)
                    .clientTrackingRange(72)
                    .updateInterval(3)
                    .build("hollow_mystic")
    );

    public static final DeferredHolder<EntityType<?>, EntityType<AmethystBoltEntity>> AMETHYST_BOLT = ENTITIES.register(
            "amethyst_bolt",
            () -> EntityType.Builder.<AmethystBoltEntity>of(AmethystBoltEntity::new, MobCategory.MISC)
                    .sized(0.35F, 0.35F)
                    .clientTrackingRange(4)
                    .updateInterval(10)
                    .build("amethyst_bolt")
    );

    public static final DeferredHolder<EntityType<?>, EntityType<EclipseWardenEntity>> ECLIPSE_WARDEN = ENTITIES.register(
            "eclipse_warden",
            () -> EntityType.Builder.of(EclipseWardenEntity::new, MobCategory.MONSTER)
                    .sized(0.95F, 2.55F)
                    .clientTrackingRange(80)
                    .updateInterval(3)
                    .build("eclipse_warden")
    );

    public static final DeferredHolder<EntityType<?>, EntityType<VoidWeaverEntity>> VOID_WEAVER = ENTITIES.register(
            "void_weaver",
            () -> EntityType.Builder.of(VoidWeaverEntity::new, MobCategory.MONSTER)
                    .sized(1.4F, 3.8F)
                    .clientTrackingRange(96)
                    .updateInterval(3)
                    .build("void_weaver")
    );

    public static final DeferredHolder<EntityType<?>, EntityType<VoidCrackPortalEntity>> VOID_CRACK_PORTAL = ENTITIES.register(
            "void_crack_portal",
            () -> EntityType.Builder.of(VoidCrackPortalEntity::new, MobCategory.MISC)
                    .sized(1.0F, 2.6F)
                    .clientTrackingRange(80)
                    .updateInterval(2)
                    .build("void_crack_portal")
    );

    public static final DeferredHolder<EntityType<?>, EntityType<AmethystCrystalEntity>> AMETHYST_CRYSTAL = ENTITIES.register(
            "amethyst_crystal",
            () -> EntityType.Builder.of(AmethystCrystalEntity::new, MobCategory.MONSTER)
                    .sized(0.70F, 1.35F)
                    .clientTrackingRange(64)
                    .updateInterval(2)
                    .build("amethyst_crystal")
    );

    public static final DeferredHolder<EntityType<?>, EntityType<ExplodedAmethystShardEntity>> EXPLODED_AMETHYST_SHARD = ENTITIES.register(
            "exploded_amethyst_shard",
            () -> EntityType.Builder.<ExplodedAmethystShardEntity>of(ExplodedAmethystShardEntity::new, MobCategory.MISC)
                    .sized(0.30F, 0.30F)
                    .clientTrackingRange(64)
                    .updateInterval(2)
                    .build("exploded_amethyst_shard")
    );

    public static final DeferredHolder<EntityType<?>, EntityType<MineRopeRideEntity>> MINE_ROPE_RIDE = ENTITIES.register(
            "mine_rope_ride",
            () -> EntityType.Builder.<MineRopeRideEntity>of(MineRopeRideEntity::new, MobCategory.MISC)
                    .sized(0.40F, 0.40F)
                    .clientTrackingRange(64)
                    .updateInterval(1)
                    .build("mine_rope_ride")
    );

    private ModEntities() {}
}

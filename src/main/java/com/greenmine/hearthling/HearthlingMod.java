package com.greenmine.hearthling;

import com.greenmine.hearthling.client.ClientInit;
import com.greenmine.hearthling.config.EarthlingServerConfig;
import com.greenmine.hearthling.entity.EarthlingAllianceHandler;
import com.greenmine.hearthling.entity.EarthlingEntity;
import com.greenmine.hearthling.entity.boss.VoidCrackPortalEntity;
import com.greenmine.hearthling.entity.boss.VoidWeaverEntity;
import com.greenmine.hearthling.entity.boss.VoidWeaverEventHandlers;
import com.greenmine.hearthling.entity.enemy.AmethystCrystalEntity;
import com.greenmine.hearthling.entity.enemy.EclipseWardenEntity;
import com.greenmine.hearthling.entity.enemy.HollowHuskEntity;
import com.greenmine.hearthling.entity.enemy.HollowMysticEntity;
import com.greenmine.hearthling.entity.enemy.UmbralWispEntity;
import com.greenmine.hearthling.network.HearthlingNetwork;
import com.greenmine.hearthling.registry.ModBlockEntities;
import com.greenmine.hearthling.registry.ModBlocks;
import com.greenmine.hearthling.registry.ModCreativeTabs;
import com.greenmine.hearthling.registry.ModEntities;
import com.greenmine.hearthling.registry.ModItems;
import com.greenmine.hearthling.registry.ModMenus;
import com.greenmine.hearthling.registry.ModSounds;
import com.greenmine.hearthling.settlement.MobileBrightAuraHandler;
import com.greenmine.hearthling.settlement.NightUmbralRaidHandler;
import com.greenmine.hearthling.settlement.VoidPalaceDissolver;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent;

@Mod(HearthlingMod.MOD_ID)
public final class HearthlingMod {
    public static final String MOD_ID = "hearthling";

    public HearthlingMod(IEventBus modBus, ModContainer modContainer) {
        ModBlocks.BLOCKS.register(modBus);
        ModBlockEntities.BLOCK_ENTITIES.register(modBus);
        ModItems.ITEMS.register(modBus);
        ModEntities.ENTITIES.register(modBus);
        ModMenus.MENUS.register(modBus);
        ModSounds.SOUNDS.register(modBus);

        modContainer.registerConfig(ModConfig.Type.COMMON, EarthlingServerConfig.SPEC, "hearthling-common.toml");

        modBus.addListener(HearthlingNetwork::register);
        modBus.addListener(this::onEntityAttributes);
        modBus.addListener(this::onRegisterSpawnPlacements);
        modBus.addListener(ModCreativeTabs::addCreative);

        NeoForge.EVENT_BUS.register(EarthlingAllianceHandler.class);
        NeoForge.EVENT_BUS.register(MobileBrightAuraHandler.class);
        NeoForge.EVENT_BUS.register(NightUmbralRaidHandler.class);
        NeoForge.EVENT_BUS.register(VoidPalaceDissolver.class);
        NeoForge.EVENT_BUS.register(VoidWeaverEventHandlers.class);
        NeoForge.EVENT_BUS.addListener(com.greenmine.hearthling.earthling.sim.BlacksmithTemperingLogic::onBreakSpeed);
        NeoForge.EVENT_BUS.addListener(com.greenmine.hearthling.earthling.sim.BlacksmithTemperingLogic::onLivingIncomingDamage);
        NeoForge.EVENT_BUS.addListener(com.greenmine.hearthling.earthling.sim.BlacksmithTemperingLogic::onLivingExperienceDrop);
        NeoForge.EVENT_BUS.addListener(com.greenmine.hearthling.earthling.sim.BlacksmithTemperingLogic::onItemTooltip);

        if (FMLEnvironment.dist == Dist.CLIENT) {
            ClientInit.init(modBus);
        }
    }

    private void onEntityAttributes(EntityAttributeCreationEvent event) {
        event.put(ModEntities.EARTHLING.get(), EarthlingEntity.createAttributes().build());
        event.put(ModEntities.UMBRAL_WISP.get(), UmbralWispEntity.createAttributes().build());
        event.put(ModEntities.HOLLOW_HUSK.get(), HollowHuskEntity.createAttributes().build());
        event.put(ModEntities.HOLLOW_MYSTIC.get(), HollowMysticEntity.createAttributes().build());
        event.put(ModEntities.ECLIPSE_WARDEN.get(), EclipseWardenEntity.createAttributes().build());
        event.put(ModEntities.VOID_WEAVER.get(), VoidWeaverEntity.createAttributes().build());
        event.put(ModEntities.VOID_CRACK_PORTAL.get(), VoidCrackPortalEntity.createAttributes().build());
        event.put(ModEntities.AMETHYST_CRYSTAL.get(), AmethystCrystalEntity.createAttributes().build());
    }

    private void onRegisterSpawnPlacements(RegisterSpawnPlacementsEvent event) {
        event.register(
                ModEntities.HOLLOW_HUSK.get(),
                SpawnPlacementTypes.ON_GROUND,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                (type, level, spawnType, pos, random) ->
                        pos.getY() < 20 && Monster.checkMonsterSpawnRules(type, level, spawnType, pos, random),
                RegisterSpawnPlacementsEvent.Operation.REPLACE
        );
        event.register(
                ModEntities.HOLLOW_MYSTIC.get(),
                SpawnPlacementTypes.ON_GROUND,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                (type, level, spawnType, pos, random) ->
                        pos.getY() < 10 && Monster.checkMonsterSpawnRules(type, level, spawnType, pos, random),
                RegisterSpawnPlacementsEvent.Operation.REPLACE
        );
    }
}

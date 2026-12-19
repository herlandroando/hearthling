package com.greenmine.hearthling.client;

import com.greenmine.hearthling.HearthlingMod;
import com.greenmine.hearthling.client.gui.AreaSelectionHudOverlay;
import com.greenmine.hearthling.client.gui.AstralToastOverlay;
import com.greenmine.hearthling.client.gui.EarthlingPingHudOverlay;
import com.greenmine.hearthling.client.gui.EarthlingScreen;
import com.greenmine.hearthling.client.gui.LinkedChestScreen;
import com.greenmine.hearthling.client.gui.RemoteStorageScreen;
import com.greenmine.hearthling.client.gui.RuneStoneScreen;
import com.greenmine.hearthling.client.gui.StationOverlayPickers;
import com.greenmine.hearthling.client.gui.UnifiedStorageScreen;
import com.greenmine.hearthling.client.gui.VoidWeaverHudOverlay;
import com.greenmine.hearthling.client.render.AmethystCrystalModel;
import com.greenmine.hearthling.client.render.AmethystCrystalRenderer;
import com.greenmine.hearthling.client.render.BuildingPreviewRenderer;
import com.greenmine.hearthling.client.render.EarthlingModel;
import com.greenmine.hearthling.client.render.EarthlingPingWorldRenderer;
import com.greenmine.hearthling.client.render.EarthlingRenderer;
import com.greenmine.hearthling.client.render.EclipseWardenModel;
import com.greenmine.hearthling.client.render.EclipseWardenRenderer;
import com.greenmine.hearthling.client.render.ExplodedAmethystShardRenderer;
import com.greenmine.hearthling.client.render.HearthlingTotemModel;
import com.greenmine.hearthling.client.render.HearthlingTotemRenderer;
import com.greenmine.hearthling.client.render.HollowHuskModel;
import com.greenmine.hearthling.client.render.HollowHuskRenderer;
import com.greenmine.hearthling.client.render.HollowMysticRenderer;
import com.greenmine.hearthling.client.render.MineRopeRideRenderer;
import com.greenmine.hearthling.client.render.MineShaftGateModel;
import com.greenmine.hearthling.client.render.MineShaftGateRenderer;
import com.greenmine.hearthling.client.render.UmbralWispModel;
import com.greenmine.hearthling.client.render.UmbralWispRenderer;
import com.greenmine.hearthling.client.render.VoidCrackPortalModel;
import com.greenmine.hearthling.client.render.VoidCrackPortalRenderer;
import com.greenmine.hearthling.client.render.VoidRiftSkyRenderer;
import com.greenmine.hearthling.client.render.VoidWeaverModel;
import com.greenmine.hearthling.client.render.VoidWeaverRenderer;
import com.greenmine.hearthling.client.render.WorkStationRenderer;
import com.greenmine.hearthling.network.C2SWeaveSwingPacket;
import com.greenmine.hearthling.item.BrightTorchItemHelper;
import com.greenmine.hearthling.registry.ModBlockEntities;
import com.greenmine.hearthling.registry.ModEntities;
import com.greenmine.hearthling.registry.ModItems;
import com.greenmine.hearthling.registry.ModMenus;
import com.greenmine.hearthling.settlement.BrightAuraService;
import com.greenmine.hearthling.settlement.BrightTorchRecord;
import com.greenmine.hearthling.settlement.PlayerSettlement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.lwjgl.glfw.GLFW;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Client-only initialization for Hearthling screens, keybinds, HUD overlays, and renderers.
 */
public final class ClientInit {
    private ClientInit() {}

    public static void init(IEventBus modBus) {
        modBus.addListener(ClientInit::onClientSetup);
        modBus.addListener(ClientInit::onRegisterMenuScreens);
        modBus.addListener(HearthlingKeybinds::register);
        modBus.addListener(ClientInit::onRegisterGuiLayers);
        modBus.addListener(ClientInit::onRegisterRenderers);
        modBus.addListener(ClientInit::onRegisterLayerDefinitions);
        modBus.addListener(VoidRiftSkyRenderer::onRegisterShaders);

        IEventBus neoBus = NeoForge.EVENT_BUS;
        neoBus.addListener(ClientInit::onClientTickPre);
        neoBus.addListener(ClientInit::onClientTick);
        neoBus.addListener(ClientInit::onMovementInputUpdate);
        neoBus.addListener(ClientInit::onComputeCameraAngles);
        neoBus.addListener(ClientInit::onRenderHand);
        neoBus.addListener(ClientInit::onScreenOpening);
        neoBus.addListener(ClientInit::onLeftClickEmpty);
        neoBus.addListener(ClientInit::onInteractionKey);
        neoBus.addListener(ClientInit::onMouseScroll);
        neoBus.addListener(ClientInit::onKeyInput);
        neoBus.addListener(ClientInit::onScreenRenderPost);
        neoBus.addListener(ClientInit::onServerTick);
        neoBus.addListener(ClientInit::onLoggingOut);
        neoBus.addListener(BuildingPreviewRenderer::onRenderLevelStage);
        neoBus.addListener(EarthlingPingWorldRenderer::onRenderLevelStage);
        neoBus.addListener(VoidRiftSkyRenderer::onRenderLevelStage);
        neoBus.addListener(VoidRiftSkyRenderer::onComputeFogColor);
        neoBus.addListener(VoidRiftSkyRenderer::onRenderFog);
    }

    private static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> ItemProperties.register(
                ModItems.BRIGHT_TORCH.get(),
                ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "extinguished"),
                (stack, level, entity, seed) -> BrightTorchItemHelper.isExtinguished(stack) ? 1.0F : 0.0F
        ));
    }

    private static void onRegisterMenuScreens(RegisterMenuScreensEvent event) {
        event.register(ModMenus.EARTHLING_MENU.get(), EarthlingScreen::new);
        event.register(ModMenus.LINKED_CHEST_3.get(), LinkedChestScreen::new);
        event.register(ModMenus.LINKED_CHEST_6.get(), LinkedChestScreen::new);
        event.register(ModMenus.REMOTE_STORAGE_MENU.get(), RemoteStorageScreen::new);
        event.register(ModMenus.UNIFIED_STORAGE_MENU.get(), UnifiedStorageScreen::new);
    }

    private static void onRegisterGuiLayers(RegisterGuiLayersEvent event) {
        event.registerAboveAll(
                ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "earthling_ping_hud"),
                new EarthlingPingHudOverlay()
        );
        event.registerAboveAll(
                ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "astral_toast_hud"),
                new AstralToastOverlay()
        );
        event.registerAboveAll(
                ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "void_weaver_hud"),
                new VoidWeaverHudOverlay()
        );
        event.registerAboveAll(
                ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "area_selection_hud"),
                new AreaSelectionHudOverlay()
        );
    }

    private static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.EARTHLING.get(), EarthlingRenderer::new);
        event.registerEntityRenderer(ModEntities.UMBRAL_WISP.get(), UmbralWispRenderer::new);
        event.registerEntityRenderer(ModEntities.HOLLOW_HUSK.get(), HollowHuskRenderer::new);
        event.registerEntityRenderer(ModEntities.HOLLOW_MYSTIC.get(), HollowMysticRenderer::new);
        event.registerEntityRenderer(ModEntities.AMETHYST_BOLT.get(), ThrownItemRenderer::new);
        event.registerEntityRenderer(ModEntities.ECLIPSE_WARDEN.get(), EclipseWardenRenderer::new);
        event.registerEntityRenderer(ModEntities.VOID_WEAVER.get(), VoidWeaverRenderer::new);
        event.registerEntityRenderer(ModEntities.VOID_CRACK_PORTAL.get(), VoidCrackPortalRenderer::new);
        event.registerEntityRenderer(ModEntities.AMETHYST_CRYSTAL.get(), AmethystCrystalRenderer::new);
        event.registerEntityRenderer(ModEntities.EXPLODED_AMETHYST_SHARD.get(), ExplodedAmethystShardRenderer::new);
        event.registerEntityRenderer(ModEntities.MINE_ROPE_RIDE.get(), MineRopeRideRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.HEARTHLING_TOTEM.get(), HearthlingTotemRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.MINE_SHAFT_GATE.get(), MineShaftGateRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.WORK_STATION.get(), WorkStationRenderer::new);
    }

    private static void onRegisterLayerDefinitions(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(EarthlingModel.LAYER_LOCATION, EarthlingModel::createBodyLayer);
        event.registerLayerDefinition(UmbralWispModel.LAYER_LOCATION, UmbralWispModel::createBodyLayer);
        event.registerLayerDefinition(HollowHuskModel.LAYER_LOCATION, HollowHuskModel::createBodyLayer);
        event.registerLayerDefinition(EclipseWardenModel.LAYER_LOCATION, EclipseWardenModel::createBodyLayer);
        event.registerLayerDefinition(AmethystCrystalModel.LAYER_LOCATION, AmethystCrystalModel::createBodyLayer);
        event.registerLayerDefinition(VoidWeaverModel.LAYER_LOCATION, VoidWeaverModel::createBodyLayer);
        event.registerLayerDefinition(VoidCrackPortalModel.LAYER_LOCATION, VoidCrackPortalModel::createBodyLayer);
        event.registerLayerDefinition(HearthlingTotemModel.LAYER_LOCATION, HearthlingTotemModel::createBodyLayer);
        event.registerLayerDefinition(MineShaftGateModel.LAYER_LOCATION, MineShaftGateModel::createBodyLayer);
        event.registerLayerDefinition(MineRopeRideRenderer.LAYER_LOCATION, MineRopeRideRenderer::createBodyLayer);
    }

    private static void onClientTickPre(ClientTickEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        ClientAreaSelectionManager.tickGhost(mc);
        ClientBlueprintPlacementManager.tickGhost(mc);
    }

    private static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        HearthlingKeybinds.handleClientTick(mc);
        ClientVoidWeaverState.tickClient();
        ClientWardenImpactState.tickClient();
        spawnBrightAuraSparkles(mc);
        VoidRiftSkyRenderer.onClientTick(mc);
        EarthlingVisualVerifier.onClientTick(mc);
        BaseSimVisualVerifier.onClientTick(mc);
        QolVisualVerifier.onClientTick(mc);
        HearthlingLiveVerifier.onClientTick(mc);
        StoryVisualVerifier.onClientTick(mc);
    }

    private static void spawnBrightAuraSparkles(Minecraft mc) {
        if (mc.level == null || mc.player == null || mc.isPaused()) return;
        if (mc.player.tickCount % 4 != 0) return;
        PlayerSettlement settlement = ClientSettlementCache.get();
        if (settlement == null) return;

        String dim = mc.level.dimension().location().toString();
        var rand = mc.level.random;

        if (settlement.hasPlacedTotem() && dim.equals(settlement.getTotemDimension())) {
            BlockPos tp = settlement.getTotemPos();
            if (tp.distSqr(mc.player.blockPosition()) <= 80.0 * 80.0) {
                spawnPerimeterSparkles(mc, tp.getX() + 0.5, tp.getY() + 0.6, tp.getZ() + 0.5,
                        BrightAuraService.TOTEM_AURA_RADIUS, 3, rand);
            }
        }

        for (BrightTorchRecord torch : settlement.getBrightTorches()) {
            if (torch.isDestroyed() || !dim.equals(torch.getDimension())) continue;
            BlockPos bp = torch.getPos();
            if (bp.distSqr(mc.player.blockPosition()) > 56.0 * 56.0) continue;
            int radius = torch.getEffectiveRadius();
            spawnPerimeterSparkles(mc, bp.getX() + 0.5, bp.getY() + 0.5, bp.getZ() + 0.5, radius, 4, rand);
            if (rand.nextInt(2) == 0) {
                mc.level.addParticle(ParticleTypes.END_ROD,
                        bp.getX() + 0.5 + (rand.nextDouble() - 0.5) * 1.4,
                        bp.getY() + 0.8 + rand.nextDouble() * 0.8,
                        bp.getZ() + 0.5 + (rand.nextDouble() - 0.5) * 1.4,
                        0.0, 0.02, 0.0);
            }
        }
    }

    private static void spawnPerimeterSparkles(Minecraft mc, double cx, double cy, double cz,
                                               int radius, int count, net.minecraft.util.RandomSource rand) {
        for (int i = 0; i < count; i++) {
            double angle = rand.nextDouble() * Math.PI * 2.0;
            double r = radius + (rand.nextDouble() - 0.5) * 0.6;
            double px = cx + Math.cos(angle) * r;
            double pz = cz + Math.sin(angle) * r;
            if (mc.player.distanceToSqr(px, cy, pz) > 48.0 * 48.0) continue;
            double py = cy + (rand.nextDouble() - 0.3) * 1.6;
            mc.level.addParticle(ParticleTypes.END_ROD, px, py, pz, 0.0, 0.018, 0.0);
        }
    }

    private static void onLeftClickEmpty(PlayerInteractEvent.LeftClickEmpty event) {
        if (ClientVoidWeaverState.isBoundActive()) {
            PacketDistributor.sendToServer(C2SWeaveSwingPacket.INSTANCE);
        }
    }

    private static void onServerTick(ServerTickEvent.Post event) {
        HearthlingLiveVerifier.onServerTick(event);
        StoryVisualVerifier.onServerTick(event);
    }

    private static void onInteractionKey(InputEvent.InteractionKeyMappingTriggered event) {
        if (ClientAreaSelectionManager.isActive()) {
            if (event.isAttack()) {
                if (ClientAreaSelectionManager.handleLeftClick()) {
                    event.setCanceled(true);
                    event.setSwingHand(false);
                }
            } else if (event.isUseItem()) {
                if (ClientAreaSelectionManager.handleRightClick()) {
                    event.setCanceled(true);
                    event.setSwingHand(false);
                }
            }
            return;
        }
        if (ClientBlueprintPlacementManager.isActive()) {
            if (event.isAttack()) {
                if (ClientBlueprintPlacementManager.handleLeftClick()) {
                    event.setCanceled(true);
                    event.setSwingHand(false);
                }
            } else if (event.isUseItem()) {
                if (ClientBlueprintPlacementManager.handleRightClick()) {
                    event.setCanceled(true);
                    event.setSwingHand(false);
                }
            }
        }
    }

    private static void onMovementInputUpdate(MovementInputUpdateEvent event) {
        boolean areaActive = ClientAreaSelectionManager.isActive();
        boolean blueprintActive = ClientBlueprintPlacementManager.isActive();
        if (!areaActive && !blueprintActive) return;
        Minecraft mc = Minecraft.getInstance();
        if (event.getEntity() != mc.player) return;

        var input = event.getInput();
        boolean sprint = mc.options != null && mc.options.keySprint.isDown();
        if (areaActive) {
            ClientAreaSelectionManager.updateGhostInput(
                    input.forwardImpulse,
                    input.leftImpulse,
                    input.jumping,
                    input.shiftKeyDown,
                    sprint
            );
        } else {
            ClientBlueprintPlacementManager.updateGhostInput(
                    input.forwardImpulse,
                    input.leftImpulse,
                    input.jumping,
                    input.shiftKeyDown,
                    sprint
            );
        }

        // Freeze real player in place while Ghost Freecam flies
        input.forwardImpulse = 0.0F;
        input.leftImpulse = 0.0F;
        input.up = false;
        input.down = false;
        input.left = false;
        input.right = false;
        input.jumping = false;
        input.shiftKeyDown = false;
        event.getEntity().setSprinting(false);
    }

    private static void onComputeCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        Minecraft mc = Minecraft.getInstance();
        boolean areaActive = ClientAreaSelectionManager.isActive();
        boolean blueprintActive = ClientBlueprintPlacementManager.isActive();
        if (mc.level != null && mc.player != null && !areaActive && !blueprintActive) {
            float pt = (float) event.getPartialTick();
            float[] shake = ClientVoidPalaceState.computeCameraShake(mc.player.position(), mc.level.getGameTime(), pt);
            float[] bossShake = ClientVoidWeaverState.computeCameraShake(pt);
            float[] wardenShake = ClientWardenImpactState.computeCameraShake(mc.player.position(), pt);
            float totalYaw = shake[0] + bossShake[0] + wardenShake[0];
            float totalPitch = shake[1] + bossShake[1] + wardenShake[1];
            if (totalYaw != 0.0F || totalPitch != 0.0F) {
                event.setYaw(event.getYaw() + totalYaw);
                event.setPitch(event.getPitch() + totalPitch);
            }
            return;
        }
        if (!areaActive && !blueprintActive) return;
        if (mc.player == null) return;
        float pt = (float) event.getPartialTick();
        float yaw = mc.player.getViewYRot(pt);
        float pitch = mc.player.getViewXRot(pt);
        if (areaActive) {
            ClientAreaSelectionManager.syncCameraAngles(yaw, pitch);
        } else {
            ClientBlueprintPlacementManager.syncCameraAngles(yaw, pitch);
        }
        event.setYaw(yaw);
        event.setPitch(pitch);
    }

    private static void onRenderHand(RenderHandEvent event) {
        if (ClientAreaSelectionManager.isActive() || ClientBlueprintPlacementManager.isActive()) {
            event.setCanceled(true);
        }
    }

    private static void onScreenOpening(ScreenEvent.Opening event) {
        if (!(event.getNewScreen() instanceof PauseScreen)) return;
        if (ClientAreaSelectionManager.isActive()) {
            ClientAreaSelectionManager.cancelSelection();
            event.setCanceled(true);
        } else if (ClientBlueprintPlacementManager.isActive()) {
            ClientBlueprintPlacementManager.cancelPlacement();
            event.setCanceled(true);
        }
    }

    private static void onMouseScroll(InputEvent.MouseScrollingEvent event) {
        boolean shift = Screen.hasShiftDown();
        if (ClientAreaSelectionManager.isActive()) {
            if (ClientAreaSelectionManager.handleScroll(event.getScrollDeltaY(), shift)) {
                event.setCanceled(true);
            }
            return;
        }
        if (ClientBlueprintPlacementManager.isActive()) {
            if (ClientBlueprintPlacementManager.handleScroll(event.getScrollDeltaY(), shift)) {
                event.setCanceled(true);
            }
        }
    }

    private static void onKeyInput(InputEvent.Key event) {
        if (event.getAction() != GLFW.GLFW_PRESS) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen != null) return;
        if (ClientAreaSelectionManager.isActive()) {
            if (event.getKey() == GLFW.GLFW_KEY_ENTER || event.getKey() == GLFW.GLFW_KEY_KP_ENTER) {
                ClientAreaSelectionManager.confirmSelection();
            } else if (event.getKey() == GLFW.GLFW_KEY_F) {
                ClientAreaSelectionManager.toggleAirLock();
            }
            return;
        }
        if (ClientBlueprintPlacementManager.isActive()) {
            if (event.getKey() == GLFW.GLFW_KEY_ENTER || event.getKey() == GLFW.GLFW_KEY_KP_ENTER) {
                ClientBlueprintPlacementManager.confirmPlacement();
            } else if (event.getKey() == GLFW.GLFW_KEY_F) {
                ClientBlueprintPlacementManager.toggleAirLock();
            } else if (event.getKey() == GLFW.GLFW_KEY_R) {
                ClientBlueprintPlacementManager.rotateFacing();
            }
        }
    }

    private static void onScreenRenderPost(ScreenEvent.Render.Post event) {
        HearthlingLiveVerifier.onScreenRenderPost(event.getScreen());
    }

    private static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        EarthlingPingManager.clear();
        AstralToastOverlay.clear();
        ClientSettlementCache.clear();
        ClientVoidWeaverState.clear();
        ClientWardenImpactState.clear();
        ClientVoidPalaceState.clear();
        ClientAreaSelectionManager.clear();
        ClientBlueprintPlacementManager.clear();
        StationOverlayPickers.clearCaches();
        HollowHuskRenderer.clearAnimCaches();
    }
}

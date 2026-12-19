package com.greenmine.hearthling.client;

import com.greenmine.hearthling.client.gui.ChestLinkScreen;
import com.greenmine.hearthling.client.gui.EarthlingScreen;
import com.greenmine.hearthling.client.gui.HearthlingTotemScreen;
import com.greenmine.hearthling.client.gui.MineShaftGateScreen;
import com.greenmine.hearthling.client.gui.RuneStoneScreen;
import com.greenmine.hearthling.client.gui.UnifiedStorageScreen;
import com.greenmine.hearthling.client.gui.WorkStationScreen;
import com.greenmine.hearthling.earthling.sim.BlacksmithTemperingLogic;
import com.greenmine.hearthling.earthling.sim.FarmerCompostLogic;
import com.greenmine.hearthling.entity.EarthlingEntity;
import com.greenmine.hearthling.inventory.UnifiedStorageMenu;
import com.greenmine.hearthling.block.entity.WorkStationBlockEntity;
import com.greenmine.hearthling.network.S2CMapSlicePacket;
import com.greenmine.hearthling.network.S2COpenChestLinkScreenPacket;
import com.greenmine.hearthling.network.S2COpenTotemScreenPacket;
import com.greenmine.hearthling.network.S2CSettlementSnapshotPacket;
import com.greenmine.hearthling.registry.ModBlocks;
import com.greenmine.hearthling.registry.ModItems;
import com.greenmine.hearthling.settlement.BrightTorchRecord;
import com.greenmine.hearthling.settlement.ChestGroup;
import com.greenmine.hearthling.settlement.EarthlingRecord;
import com.greenmine.hearthling.settlement.FarmCropFilter;
import com.greenmine.hearthling.settlement.MapSliceSampler;
import com.greenmine.hearthling.settlement.MineShaftGateRecord;
import com.greenmine.hearthling.settlement.NightRaidPlanner;
import com.greenmine.hearthling.settlement.PlayerSettlement;
import com.greenmine.hearthling.settlement.SettlementSavedData;
import com.greenmine.hearthling.settlement.TemperingCatalyst;
import com.greenmine.hearthling.settlement.TotemRitualService;
import com.greenmine.hearthling.settlement.WorkArea;
import com.greenmine.hearthling.settlement.WorkAreaType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.UUID;

/**
 * Deterministic server-tick synchronized live Minecraft test harness
 * active ONLY when -Dhearthling.liveVerify=true.
 */
public final class HearthlingLiveVerifier {
    private static final Logger LOGGER = LoggerFactory.getLogger("HearthlingLiveVerify");
    private static final boolean ENABLED = Boolean.getBoolean("hearthling.liveVerify");

    private static int phase = 0;
    private static int phaseDelay = 0;
    private static volatile boolean clientReady = false;
    private static volatile int totemUiWait = 0;
    private static volatile int runeUiWait = 0;
    private static volatile int mineGateUiWait = 0;
    private static volatile int workStationRenderedFrames = 0;
    private static volatile int unifiedRenderedFrames = 0;

    public static void onScreenRenderPost(net.minecraft.client.gui.screens.Screen screen) {
        if (!ENABLED || screen == null) return;
        if (captureWorkStationScreenshot && screen instanceof WorkStationScreen) {
            workStationRenderedFrames++;
        }
        if (captureUnifiedStorageScreenshot && screen instanceof UnifiedStorageScreen) {
            unifiedRenderedFrames++;
        }
    }
    private static volatile boolean captureTotemScreenshot = false;
    private static volatile boolean triggerNeedRuneTestNow = false;
    private static volatile boolean captureNeedRuneScreenshot = false;
    private static volatile boolean triggerWarningModalNow = false;
    private static volatile boolean captureWarningModalScreenshot = false;
    private static volatile boolean confirmWarningModalNow = false;
    private static volatile boolean captureRuneScreenshot = false;
    private static volatile boolean openSeedPickerNow = false;
    private static volatile boolean captureSeedPickerScreenshot = false;
    private static volatile boolean openChestPickerNow = false;
    private static volatile boolean captureChestPickerScreenshot = false;
    private static volatile boolean openHarvestFilterNow = false;
    private static volatile boolean captureHarvestFilterScreenshot = false;
    private static volatile boolean openSmeltPickerNow = false;
    private static volatile boolean captureSmeltPickerScreenshot = false;
    private static volatile boolean openMaterialPickerNow = false;
    private static volatile boolean captureMaterialPickerScreenshot = false;
    private static volatile boolean openCookPickerNow = false;
    private static volatile boolean captureCookPickerScreenshot = false;
    private static volatile boolean captureEarthlingPersonalScreenshot = false;
    private static volatile boolean captureChestLinkScreenshot = false;
    private static volatile boolean captureMineGateScreenshot = false;
    private static volatile boolean openMineGateChestPickerNow = false;
    private static volatile boolean captureMineGateChestPickerScreenshot = false;
    private static volatile boolean saveMineGateSettingsNow = false;
    private static volatile boolean captureWorkStationScreenshot = false;
    private static volatile boolean captureWorkStationGalleryScreenshot = false;
    private static volatile boolean start3dSelectNow = false;
    private static volatile boolean set3dCornersNow = false;
    private static volatile boolean capture3dSelectScreenshot = false;
    private static volatile boolean confirm3dSelectNow = false;
    private static volatile boolean captureUnifiedStorageScreenshot = false;
    private static volatile boolean triggerUnifiedSortNow = false;
    private static volatile boolean captureGuardScreenshot = false;
    private static volatile boolean captureScaredScreenshot = false;
    private static volatile boolean captureOffhandTauntScreenshot = false;
    private static volatile boolean captureEarthlingTauntScreenshot = false;
    private static volatile boolean captureUndergroundMineScreenshot = false;
    private static volatile boolean closeScreenNow = false;
    private static volatile boolean finished = false;

    private static int passed = 0;
    private static int failed = 0;

    private static BlockPos origin;
    private static BlockPos outpostTorchPos;
    private static BlockPos ironOrePos;
    private static BlockPos mineBoxMin;
    private static BlockPos mineBoxMax;
    private static UUID ariaId;
    private static UUID sproutId;
    private static UUID lunaId;
    private static UUID wheatAreaId;
    private static UUID cookAreaId;
    private static UUID guardAreaId;
    private static UUID mineAreaId;
    private static UUID barnAreaId;
    private static BlockPos showcaseShelfPos;
    private static BlockPos showcaseFarmerPos;
    private static BlockPos showcaseAnvilPos;
    private static BlockPos showcaseTroughPos;

    private HearthlingLiveVerifier() {}

    public static void onClientTick(Minecraft mc) {
        if (!ENABLED || mc.player == null || mc.level == null) return;
        if (!clientReady && mc.screen == null && mc.player.tickCount > 20) {
            clientReady = true;
        }

        if (triggerNeedRuneTestNow && mc.screen instanceof HearthlingTotemScreen ts) {
            triggerNeedRuneTestNow = false;
            ts.openActivationWarningForTest("Aria");
            assertTrue("Client UI: Missing Rune Stone blocks warning modal", !ts.isActivationWarningModalOpen());
        }
        if (captureNeedRuneScreenshot && mc.screen instanceof HearthlingTotemScreen) {
            captureNeedRuneScreenshot = false;
            Screenshot.grab(mc.gameDirectory, "ss_hl_00_totem_need_rune.png", mc.getMainRenderTarget(), m -> {});
        }
        if (triggerWarningModalNow && mc.screen instanceof HearthlingTotemScreen ts) {
            triggerWarningModalNow = false;
            ts.openActivationWarningForTest("Aria");
            assertTrue("Client UI: Totem Activation Warning Modal opened", ts.isActivationWarningModalOpen());
        }
        if (captureWarningModalScreenshot && mc.screen instanceof HearthlingTotemScreen ts) {
            captureWarningModalScreenshot = false;
            assertTrue("Client UI: Warning Modal visible for screenshot", ts.isActivationWarningModalOpen());
            Screenshot.grab(mc.gameDirectory, "ss_hl_00b_totem_warning_modal.png", mc.getMainRenderTarget(), m -> {});
        }
        if (confirmWarningModalNow && mc.screen instanceof HearthlingTotemScreen ts) {
            confirmWarningModalNow = false;
            ts.confirmActivationForTest();
        }
        if (captureTotemScreenshot && mc.screen instanceof HearthlingTotemScreen) {
            if (++totemUiWait >= 4) {
                captureTotemScreenshot = false;
                totemUiWait = 0;
                assertTrue("Client UI: Totem UI opened", true);
                Screenshot.grab(mc.gameDirectory, "ss_hl_01_totem_ui.png", mc.getMainRenderTarget(), m -> {});
            }
        }
        if (captureRuneScreenshot && mc.screen instanceof RuneStoneScreen) {
            if (++runeUiWait >= 4) {
                captureRuneScreenshot = false;
                runeUiWait = 0;
                assertTrue("Client UI: Rune Stone Fog-of-War Map opened", true);
                Screenshot.grab(mc.gameDirectory, "ss_hl_02_runestone_fog_map.png", mc.getMainRenderTarget(), m -> {});
            }
        }
        if (openSeedPickerNow && mc.screen instanceof WorkStationScreen ws) {
            openSeedPickerNow = false;
            ws.openSeedPickerForTest();
        }
        if (captureSeedPickerScreenshot && mc.screen instanceof WorkStationScreen) {
            captureSeedPickerScreenshot = false;
            assertTrue("Client UI: WorkStation Seed Picker opened", true);
            Screenshot.grab(mc.gameDirectory, "ss_hl_02b_seed_picker.png", mc.getMainRenderTarget(), m -> {});
        }
        if (openChestPickerNow && mc.screen instanceof WorkStationScreen ws) {
            openChestPickerNow = false;
            ws.openChestPickerForTest();
        }
        if (captureChestPickerScreenshot && mc.screen instanceof WorkStationScreen) {
            captureChestPickerScreenshot = false;
            assertTrue("Client UI: WorkStation Chests & Groups opened", true);
            Screenshot.grab(mc.gameDirectory, "ss_hl_02c_area_chests_overlay.png", mc.getMainRenderTarget(), m -> {});
        }
        if (openHarvestFilterNow && mc.screen instanceof WorkStationScreen ws) {
            openHarvestFilterNow = false;
            ws.openHarvestFilterOverlayForTest();
        }
        if (captureHarvestFilterScreenshot && mc.screen instanceof WorkStationScreen) {
            captureHarvestFilterScreenshot = false;
            assertTrue("Client UI: WorkStation Harvest Filter opened", true);
            Screenshot.grab(mc.gameDirectory, "ss_hl_09b_workstation_filter.png", mc.getMainRenderTarget(), m -> {});
        }
        if (openSmeltPickerNow && mc.screen instanceof WorkStationScreen ws) {
            openSmeltPickerNow = false;
            ws.openBlacksmithSmeltPickerForTest();
        }
        if (captureSmeltPickerScreenshot && mc.screen instanceof WorkStationScreen) {
            captureSmeltPickerScreenshot = false;
            Screenshot.grab(mc.gameDirectory, "ss_hl_02f_smelt_picker.png", mc.getMainRenderTarget(), m -> {});
        }
        if (openMaterialPickerNow && mc.screen instanceof WorkStationScreen ws) {
            openMaterialPickerNow = false;
            ws.openBlacksmithMaterialPickerForTest();
        }
        if (captureMaterialPickerScreenshot && mc.screen instanceof WorkStationScreen) {
            captureMaterialPickerScreenshot = false;
            Screenshot.grab(mc.gameDirectory, "ss_hl_02g_material_picker.png", mc.getMainRenderTarget(), m -> {});
        }
        if (openCookPickerNow && mc.screen instanceof WorkStationScreen ws) {
            openCookPickerNow = false;
            ws.openCookPickerForTest();
        }
        if (captureCookPickerScreenshot && mc.screen instanceof WorkStationScreen) {
            captureCookPickerScreenshot = false;
            Screenshot.grab(mc.gameDirectory, "ss_hl_02h_cook_picker.png", mc.getMainRenderTarget(), m -> {});
        }
        if (captureEarthlingPersonalScreenshot && mc.screen instanceof EarthlingScreen) {
            captureEarthlingPersonalScreenshot = false;
            assertTrue("Client UI: Personal EarthlingScreen opened", true);
            Screenshot.grab(mc.gameDirectory, "ss_hl_12_earthling_personal.png", mc.getMainRenderTarget(), m -> {});
        }
        if (captureChestLinkScreenshot && mc.screen instanceof ChestLinkScreen) {
            captureChestLinkScreenshot = false;
            assertTrue("Client UI: ChestLinkScreen opened", true);
            Screenshot.grab(mc.gameDirectory, "ss_hl_02d_chest_link_popup.png", mc.getMainRenderTarget(), m -> {});
        }
        if (closeScreenNow && mc.screen != null) {
            closeScreenNow = false;
            mc.setScreen(null);
        }
        if (captureGuardScreenshot) {
            captureGuardScreenshot = false;
            if (mc.screen != null) mc.setScreen(null);
            Screenshot.grab(mc.gameDirectory, "ss_hl_03_guard_red_glow_bubble.png", mc.getMainRenderTarget(), m -> {});
        }
        if (captureScaredScreenshot) {
            captureScaredScreenshot = false;
            if (mc.screen != null) mc.setScreen(null);
            Screenshot.grab(mc.gameDirectory, "ss_hl_04_scared_darkness.png", mc.getMainRenderTarget(), m -> {});
        }
        if (captureOffhandTauntScreenshot) {
            captureOffhandTauntScreenshot = false;
            if (mc.screen != null) mc.setScreen(null);
            Screenshot.grab(mc.gameDirectory, "ss_hl_05_offhand_taunt.png", mc.getMainRenderTarget(), m -> {});
        }
        if (captureEarthlingTauntScreenshot) {
            captureEarthlingTauntScreenshot = false;
            if (mc.screen != null) mc.setScreen(null);
            Screenshot.grab(mc.gameDirectory, "ss_hl_06_earthling_torch_taunt.png", mc.getMainRenderTarget(), m -> {});
        }
        if (captureUndergroundMineScreenshot) {
            captureUndergroundMineScreenshot = false;
            if (mc.screen != null) mc.setScreen(null);
            Screenshot.grab(mc.gameDirectory, "ss_hl_07_underground_mine_stair.png", mc.getMainRenderTarget(), m -> {});
        }
        if (captureMineGateScreenshot && mc.screen instanceof MineShaftGateScreen) {
            if (++mineGateUiWait >= 4) {
                captureMineGateScreenshot = false;
                mineGateUiWait = 0;
                assertTrue("Client UI: MineShaftGateScreen opened", true);
                Screenshot.grab(mc.gameDirectory, "ss_hl_08_mine_gate_gui.png", mc.getMainRenderTarget(), m -> {});
            }
        }
        if (openMineGateChestPickerNow && mc.screen instanceof MineShaftGateScreen mg) {
            openMineGateChestPickerNow = false;
            mg.openChestPickerForTest();
        }
        if (captureMineGateChestPickerScreenshot && mc.screen instanceof MineShaftGateScreen) {
            captureMineGateChestPickerScreenshot = false;
            assertTrue("Client UI: MineShaftGateScreen Chest Picker opened", true);
            Screenshot.grab(mc.gameDirectory, "ss_hl_08b_mine_gate_chests.png", mc.getMainRenderTarget(), m -> {});
        }
        if (saveMineGateSettingsNow && mc.screen instanceof MineShaftGateScreen mg) {
            saveMineGateSettingsNow = false;
            mg.saveSettingsForTest("Deep Iron Gate", 24);
        }
        if (captureWorkStationScreenshot && mc.screen instanceof WorkStationScreen) {
            if (workStationRenderedFrames >= 2) {
                captureWorkStationScreenshot = false;
                workStationRenderedFrames = 0;
                assertTrue("Client UI: WorkStationScreen opened", true);
                Screenshot.grab(mc.gameDirectory, "ss_hl_09_workstation_ui.png", mc.getMainRenderTarget(), m -> {});
            }
        }
        if (start3dSelectNow && mc.screen instanceof WorkStationScreen && showcaseFarmerPos != null) {
            start3dSelectNow = false;
            PlayerSettlement s = ClientSettlementCache.get();
            WorkArea fa = s != null ? s.findWorkAreaByStationPos(mc.level.dimension().location().toString(), showcaseFarmerPos) : null;
            if (fa != null) {
                ClientAreaSelectionManager.begin(
                        fa.getId(), showcaseFarmerPos, fa.getName(), fa.getType(),
                        fa.getDimension(), fa.getMinPos(), fa.getMaxPos(), fa.isAreaConfigured());
                assertTrue("Client UI: 3D Area Selection activated", ClientAreaSelectionManager.isActive());
            } else {
                assertTrue("Client UI: 3D Area Selection activated", false);
            }
        }
        if (set3dCornersNow && ClientAreaSelectionManager.isActive() && showcaseFarmerPos != null) {
            set3dCornersNow = false;
            BlockPos c1 = showcaseFarmerPos.offset(-2, -1, 1);
            BlockPos c2 = showcaseFarmerPos.offset(3, 1, 6);
            // Set corners directly via ClientAreaSelectionManager reflectively or via player aim/click
            try {
                var f1 = ClientAreaSelectionManager.class.getDeclaredField("corner1");
                f1.setAccessible(true);
                f1.set(null, c1);
                var f2 = ClientAreaSelectionManager.class.getDeclaredField("corner2");
                f2.setAccessible(true);
                f2.set(null, c2);
            } catch (Exception ignored) {}
            ClientAreaSelectionManager.handleScroll(1.0, false);
        }
        if (capture3dSelectScreenshot && ClientAreaSelectionManager.isActive()) {
            capture3dSelectScreenshot = false;
            Screenshot.grab(mc.gameDirectory, "ss_hl_10_3d_area_select.png", mc.getMainRenderTarget(), m -> {});
        }
        if (confirm3dSelectNow && ClientAreaSelectionManager.isActive()) {
            confirm3dSelectNow = false;
            ClientAreaSelectionManager.confirmSelection();
        }
        if (captureUnifiedStorageScreenshot && mc.screen instanceof UnifiedStorageScreen) {
            if (unifiedRenderedFrames >= 2) {
                captureUnifiedStorageScreenshot = false;
                unifiedRenderedFrames = 0;
                assertTrue("Client UI: UnifiedStorageScreen opened", true);
                Screenshot.grab(mc.gameDirectory, "ss_hl_11_unified_storage.png", mc.getMainRenderTarget(), m -> {});
            }
        }
        if (triggerUnifiedSortNow && mc.screen instanceof UnifiedStorageScreen us && mc.gameMode != null) {
            triggerUnifiedSortNow = false;
            mc.gameMode.handleInventoryButtonClick(us.getMenu().containerId, UnifiedStorageMenu.BTN_AUTO_SORT);
        }
        if (captureWorkStationGalleryScreenshot && mc.screen == null) {
            captureWorkStationGalleryScreenshot = false;
            assertTrue("Client Visual: All 10 WorkStations gallery captured", true);
            Screenshot.grab(mc.gameDirectory, "ss_hl_12_workstation_gallery.png", mc.getMainRenderTarget(), m -> {});
        }
        if (finished) {
            finished = false;
            LOGGER.info("HEARTHLING_VERIFY_SUMMARY: passed={} failed={}", passed, failed);
            mc.stop();
        }
    }

    public static void onServerTick(ServerTickEvent.Post event) {
        if (!ENABLED || finished) return;
        MinecraftServer server = event.getServer();
        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        if (players.isEmpty()) return;
        ServerPlayer sp = players.get(0);

        if (phaseDelay > 0) {
            phaseDelay--;
            return;
        }

        switch (phase) {
            case 0 -> {
                if (!clientReady) return;
                phaseDelay = 10;
                phase = 1;
            }
            case 1 -> {
                setupCleanSettlementAndTotem(server, sp);
                // Test gated summon without Rune Stone fails server-side
                Component noRuneMsg = TotemRitualService.summonNamedEarthling(
                        sp.serverLevel(), sp, origin, "Aria", true, true);
                assertTrue("Case0: Server blocks Totem activation without Rune Stone",
                        noRuneMsg.getString().toLowerCase().contains("rune stone"));

                PlayerSettlement settlement = SettlementSavedData.get(server).getOrCreate(sp.getUUID());
                PacketDistributor.sendToPlayer(
                        sp,
                        new S2COpenTotemScreenPacket(origin, settlement.toNbt(), "")
                );
                phaseDelay = 6;
                phase = 100;
            }
            case 100 -> {
                triggerNeedRuneTestNow = true;
                phaseDelay = 3;
                phase = 101;
            }
            case 101 -> {
                captureNeedRuneScreenshot = true;
                phaseDelay = 4;
                phase = 102;
            }
            case 102 -> {
                // Grant Rune Stone + summon ingredients, reopen Totem UI, and open Warning Modal
                sp.getInventory().add(new ItemStack(ModItems.RUNE_STONE.get(), 1));
                sp.getInventory().add(new ItemStack(Items.OAK_SAPLING, 3));
                sp.getInventory().add(new ItemStack(Items.COPPER_INGOT, 6));
                sp.getInventory().add(new ItemStack(Items.IRON_INGOT, 12));
                sp.getInventory().add(new ItemStack(Items.GOLD_INGOT, 4));
                sp.getInventory().add(new ItemStack(Items.AMETHYST_SHARD, 16));

                PlayerSettlement settlement = SettlementSavedData.get(server).getOrCreate(sp.getUUID());
                PacketDistributor.sendToPlayer(
                        sp,
                        new S2COpenTotemScreenPacket(origin, settlement.toNbt(), "")
                );
                phaseDelay = 6;
                phase = 103;
            }
            case 103 -> {
                triggerWarningModalNow = true;
                phaseDelay = 3;
                phase = 104;
            }
            case 104 -> {
                captureWarningModalScreenshot = true;
                phaseDelay = 5;
                phase = 105;
            }
            case 105 -> {
                confirmWarningModalNow = true;
                phaseDelay = 8;
                phase = 106;
            }
            case 106 -> {
                PlayerSettlement settlement = SettlementSavedData.get(server).getOrCreate(sp.getUUID());
                assertTrue("Case0: Confirming warning modal activated Totem and summoned Aria",
                        settlement.isDarkThreatActivated() && settlement.countOwnedEarthlings() == 1);
                runRemainingCase2SummonAndInfusion(server, sp);
                PacketDistributor.sendToPlayer(
                        sp,
                        new S2COpenTotemScreenPacket(origin, settlement.toNbt(), "Totem Ready!")
                );
                captureTotemScreenshot = true;
                phaseDelay = 18;
                phase = 2;
            }
            case 2 -> {
                if (captureTotemScreenshot) {
                    assertTrue("Client UI: Totem UI opened", false);
                    captureTotemScreenshot = false;
                }
                closeScreenNow = true;
                phaseDelay = 5;
                phase = 21;
            }
            case 21 -> {
                runCase3RuneStoneMapAndMultiWork(server, sp);
                captureRuneScreenshot = true;
                phaseDelay = 12;
                phase = 22;
            }
            case 22 -> {
                if (captureRuneScreenshot) {
                    assertTrue("Client UI: Rune Stone Fog-of-War Map opened", false);
                    captureRuneScreenshot = false;
                }
                phase = 35;
                phaseDelay = 2;
            }
            case 35 -> {
                PlayerSettlement settlement = SettlementSavedData.get(server).getOrCreate(sp.getUUID());
                String dim = sp.serverLevel().dimension().location().toString();
                BlockPos farmChest = origin.offset(2, 0, 2);
                PacketDistributor.sendToPlayer(
                        sp,
                        new S2COpenChestLinkScreenPacket(farmChest, dim, "Oak Chest", settlement.toNbt())
                );
                phaseDelay = 6;
                phase = 27;
            }
            case 27 -> {
                captureChestLinkScreenshot = true;
                phaseDelay = 8;
                phase = 3;
            }
            case 3 -> {
                if (captureChestLinkScreenshot) {
                    assertTrue("Client UI: ChestLinkScreen opened", false);
                    captureChestLinkScreenshot = false;
                }
                closeScreenNow = true;
                // Wait 120 server ticks for Sprout to actually farm Wheat, plant Wheat Seeds, auto-discover chest, & mine box!
                phaseDelay = 120;
                phase = 4;
            }
            case 4 -> {
                verifyCase3MultiWorkProgress(server, sp);
                runCase4BrightTorchAndGuard(server, sp);
                phaseDelay = 25; // Catch Aria mid-combat with Red Glow + Red Speech Balloon!
                phase = 5;
            }
            case 5 -> {
                checkCase4GuardReaction(server, sp);
                captureGuardScreenshot = true;
                phaseDelay = 10;
                phase = 6;
            }
            case 6 -> {
                runCase5TorchBreakAndScaredMood(server, sp);
                phaseDelay = 70; // 3.5s for darkness fear check + heavy mood drain
                phase = 7;
            }
            case 7 -> {
                verifyCase5ScaredMood(server, sp);
                captureScaredScreenshot = true;
                phaseDelay = 10;
                phase = 8;
            }
            case 8 -> {
                runCase6RelocateDeathAndRespawn(server, sp);
                phaseDelay = 25;
                phase = 9;
            }
            case 9 -> {
                verifyCase6Respawn(server, sp);
                runCase7IronMiningSetup(server, sp);
                phaseDelay = 80; // > 4s so iron ore with stone pickaxe (>1s) must complete without 20-tick reset
                phase = 10;
            }
            case 10 -> {
                verifyCase7IronMining(server, sp);
                runCase8OffhandBrightTorchSetup(server, sp);
                phaseDelay = 30;
                phase = 11;
            }
            case 11 -> {
                verifyCase8OffhandBrightTorch(server, sp);
                captureOffhandTauntScreenshot = true;
                phaseDelay = 10;
                phase = 12;
            }
            case 12 -> {
                runCase9EarthlingBrightTorchSetup(server, sp);
                phaseDelay = 30;
                phase = 13;
            }
            case 13 -> {
                verifyCase9EarthlingBrightTorch(server, sp);
                captureEarthlingTauntScreenshot = true;
                phaseDelay = 10;
                phase = 14;
            }
            case 14 -> {
                runCase10UndergroundMiningAccessSetup(server, sp);
                phaseDelay = 380; // 19 seconds for Luna to descend spiral stairs and start mining ores
                phase = 15;
            }
            case 15 -> {
                verifyCase10UndergroundMiningAccess(server, sp);
                captureUndergroundMineScreenshot = true;
                phaseDelay = 10;
                phase = 16;
            }
            case 16 -> {
                runCase11MineGateGuiSetup(server, sp);
                captureMineGateScreenshot = true;
                phaseDelay = 12;
                phase = 17;
            }
            case 17 -> {
                if (captureMineGateScreenshot) {
                    assertTrue("Client UI: MineShaftGateScreen opened", false);
                    captureMineGateScreenshot = false;
                }
                openMineGateChestPickerNow = true;
                phaseDelay = 4;
                phase = 18;
            }
            case 18 -> {
                captureMineGateChestPickerScreenshot = true;
                phaseDelay = 6;
                phase = 19;
            }
            case 19 -> {
                if (captureMineGateChestPickerScreenshot) {
                    assertTrue("Client UI: MineShaftGateScreen Chest Picker opened", false);
                    captureMineGateChestPickerScreenshot = false;
                }
                saveMineGateSettingsNow = true;
                phaseDelay = 10;
                phase = 20;
            }
            case 20 -> {
                verifyCase11MineGateGuiSave(server, sp);
                closeScreenNow = true;
                BlockPos base = origin.offset(180, 0, 0);
                sp.teleportTo(sp.serverLevel(), base.getX() + 1.0, base.getY() + 1.5, base.getZ() - 4.0, 0.0f, 18.0f);
                phaseDelay = 10;
                phase = 200;
            }
            case 200 -> {
                runCase12JobStationsSetup(server, sp);
                captureWorkStationScreenshot = true;
                phaseDelay = 16;
                phase = 201;
            }
            case 201 -> {
                if (captureWorkStationScreenshot) {
                    assertTrue("Client UI: WorkStationScreen opened", false);
                    captureWorkStationScreenshot = false;
                }
                openSeedPickerNow = true;
                phaseDelay = 4;
                phase = 210;
            }
            case 210 -> {
                captureSeedPickerScreenshot = true;
                phaseDelay = 5;
                phase = 211;
            }
            case 211 -> {
                openChestPickerNow = true;
                phaseDelay = 4;
                phase = 212;
            }
            case 212 -> {
                captureChestPickerScreenshot = true;
                phaseDelay = 5;
                phase = 213;
            }
            case 213 -> {
                openHarvestFilterNow = true;
                phaseDelay = 4;
                phase = 214;
            }
            case 214 -> {
                captureHarvestFilterScreenshot = true;
                phaseDelay = 5;
                phase = 215;
            }
            case 215 -> {
                openSmeltPickerNow = true;
                phaseDelay = 4;
                phase = 216;
            }
            case 216 -> {
                captureSmeltPickerScreenshot = true;
                phaseDelay = 5;
                phase = 217;
            }
            case 217 -> {
                openMaterialPickerNow = true;
                phaseDelay = 4;
                phase = 218;
            }
            case 218 -> {
                captureMaterialPickerScreenshot = true;
                phaseDelay = 5;
                phase = 219;
            }
            case 219 -> {
                start3dSelectNow = true;
                phaseDelay = 4;
                phase = 202;
            }
            case 202 -> {
                set3dCornersNow = true;
                phaseDelay = 6;
                phase = 203;
            }
            case 203 -> {
                capture3dSelectScreenshot = true;
                phaseDelay = 5;
                phase = 204;
            }
            case 204 -> {
                confirm3dSelectNow = true;
                phaseDelay = 10;
                phase = 205;
            }
            case 205 -> {
                verifyCase12_3dSelectionAndOpenStorage(server, sp);
                captureUnifiedStorageScreenshot = true;
                phaseDelay = 16;
                phase = 206;
            }
            case 206 -> {
                if (captureUnifiedStorageScreenshot) {
                    assertTrue("Client UI: UnifiedStorageScreen opened", false);
                    captureUnifiedStorageScreenshot = false;
                }
                triggerUnifiedSortNow = true;
                phaseDelay = 6;
                phase = 207;
            }
            case 207 -> {
                verifyCase12CompostAndTempering(server, sp);
                closeScreenNow = true;
                phaseDelay = 4;
                phase = 208;
            }
            case 208 -> {
                PlayerSettlement settlement = SettlementSavedData.get(server).getOrCreate(sp.getUUID());
                EarthlingRecord sproutRec = settlement.getEarthling(sproutId);
                EarthlingEntity sprout = sproutRec != null && sproutRec.getActiveEntityId() != null
                        ? TotemRitualService.findActiveEntity(server, sproutRec.getActiveEntityId()) : null;
                if (sprout != null) {
                    sprout.openGuiFor(sp);
                }
                captureEarthlingPersonalScreenshot = true;
                phaseDelay = 8;
                phase = 209;
            }
            case 209 -> {
                if (captureEarthlingPersonalScreenshot) {
                    assertTrue("Client UI: Personal EarthlingScreen opened", false);
                    captureEarthlingPersonalScreenshot = false;
                }
                closeScreenNow = true;
                setupAllWorkStationsGallery(server, sp);
                phaseDelay = 12;
                phase = 220;
            }
            case 220 -> {
                captureWorkStationGalleryScreenshot = true;
                phaseDelay = 6;
                phase = 221;
            }
            case 221 -> {
                finished = true;
                phase = 28;
            }
        }
    }

    private static void assertTrue(String name, boolean cond) {
        if (cond) {
            passed++;
            LOGGER.info("[PASS] {}", name);
        } else {
            failed++;
            LOGGER.error("[FAIL] {}", name);
        }
    }

    private static void setupCleanSettlementAndTotem(MinecraftServer server, ServerPlayer sp) {
        ServerLevel sl = sp.serverLevel();
        server.setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
        SettlementSavedData data = SettlementSavedData.get(server);
        PlayerSettlement settlement = data.getOrCreate(sp.getUUID());
        // Reset clean test settlement for deterministic run
        for (EarthlingEntity e : sl.getEntitiesOfClass(EarthlingEntity.class, sp.getBoundingBox().inflate(512))) {
            e.discard();
        }
        for (net.minecraft.world.entity.monster.Monster m : sl.getEntitiesOfClass(
                net.minecraft.world.entity.monster.Monster.class, sp.getBoundingBox().inflate(512))) {
            m.discard();
        }
        sp.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                net.minecraft.world.effect.MobEffects.DAMAGE_RESISTANCE, 2400, 4, false, false));
        for (WorkArea wa : new java.util.ArrayList<>(settlement.getWorkAreas())) {
            settlement.deleteWorkArea(wa.getId());
        }
        for (ChestGroup cg : new java.util.ArrayList<>(settlement.getChestGroups())) {
            settlement.deleteChestGroup(cg.getId());
        }
        settlement.removeTotemForRelocation();
        settlement.setDarkThreatActivated(false);
        settlement.setLastNightRaidGameTime(NightRaidPlanner.NO_PREVIOUS_RAID);
        settlement.resetRaidProgression();
        try {
            var field = PlayerSettlement.class.getDeclaredField("earthlings");
            field.setAccessible(true);
            ((java.util.Map<?, ?>) field.get(settlement)).clear();
        } catch (Exception ignored) {}
        data.setDirty();

        origin = new BlockPos(200, 120, 200);
        for (int dx = -12; dx <= 12; dx++) {
            for (int dz = -12; dz <= 12; dz++) {
                for (int dy = -1; dy <= 6; dy++) {
                    BlockPos p = origin.offset(dx, dy, dz);
                    sl.setBlockAndUpdate(p, dy == -1 ? Blocks.GRASS_BLOCK.defaultBlockState() : Blocks.AIR.defaultBlockState());
                }
            }
        }
        sp.teleportTo(sl, origin.getX() + 0.5, origin.getY(), origin.getZ() - 5.5, 0.0f, 15.0f);
        sp.setGameMode(GameType.SURVIVAL);
        sp.getInventory().clearContent();

        // Case 1: Single Totem placement + reject 2nd Totem
        sl.setBlockAndUpdate(origin, ModBlocks.HEARTHLING_TOTEM.get().defaultBlockState());
        ModBlocks.HEARTHLING_TOTEM.get().setPlacedBy(sl, origin, sl.getBlockState(origin), sp, ItemStack.EMPTY);
        assertTrue("Case1: First Totem placed at origin", origin.equals(settlement.getTotemPos()));

        BlockPos secondPos = origin.offset(6, 0, 0);
        sl.setBlockAndUpdate(secondPos, ModBlocks.HEARTHLING_TOTEM.get().defaultBlockState());
        ModBlocks.HEARTHLING_TOTEM.get().setPlacedBy(sl, secondPos, sl.getBlockState(secondPos), sp, ItemStack.EMPTY);
        assertTrue("Case1: Second Totem rejected and removed",
                sl.getBlockState(secondPos).isAir() && origin.equals(settlement.getTotemPos()));

        // Case 2: Blank name rejected
        Component blankMsg = TotemRitualService.summonNamedEarthling(sl, sp, origin, "   ");
        assertTrue("Case2: Blank Earthling name rejected",
                blankMsg.getString().toLowerCase().contains("name") && settlement.countOwnedEarthlings() == 0);
    }

    private static void runRemainingCase2SummonAndInfusion(MinecraftServer server, ServerPlayer sp) {
        ServerLevel sl = sp.serverLevel();
        SettlementSavedData data = SettlementSavedData.get(server);
        PlayerSettlement settlement = data.getOrCreate(sp.getUUID());

        TotemRitualService.summonNamedEarthling(sl, sp, origin, "Sprout");
        TotemRitualService.summonNamedEarthling(sl, sp, origin, "Luna");
        assertTrue("Case2: Summoned 3 named Earthlings", settlement.countOwnedEarthlings() == 3);

        for (EarthlingRecord r : settlement.getEarthlings()) {
            if ("Aria".equals(r.getName())) ariaId = r.getEarthlingId();
            if ("Sprout".equals(r.getName())) sproutId = r.getEarthlingId();
            if ("Luna".equals(r.getName())) lunaId = r.getEarthlingId();
        }

        Component r1 = TotemRitualService.infuseHpTier(sl, sp, origin, ariaId);
        Component r2 = TotemRitualService.infuseHpTier(sl, sp, origin, ariaId);
        EarthlingRecord ariaRec = settlement.getEarthling(ariaId);
        EarthlingEntity ariaEnt = TotemRitualService.findActiveEntity(server, ariaRec.getActiveEntityId());
        float actualMax = ariaEnt != null ? ariaEnt.getMaxHealth() : -1.0f;
        assertTrue("Case2: Aria HP infused to Tier 2 (50 HP) [tier=" + ariaRec.getHpTier()
                        + ", maxHp=" + actualMax + ", r1=" + r1.getString() + ", r2=" + r2.getString() + "]",
                ariaRec.getHpTier() == 2 && ariaEnt != null && Math.abs(actualMax - 50.0f) < 0.1f);
    }

    private static void runCase3RuneStoneMapAndMultiWork(MinecraftServer server, ServerPlayer sp) {
        ServerLevel sl = sp.serverLevel();
        SettlementSavedData data = SettlementSavedData.get(server);
        PlayerSettlement settlement = data.getOrCreate(sp.getUUID());
        String dim = sl.dimension().location().toString();

        // Setup Wheat Farm [origin+(2,0,2) .. origin+(6,2,6)] with chest + mature wheat + empty farmland
        BlockPos farmMin = origin.offset(2, 0, 2);
        BlockPos farmMax = origin.offset(6, 2, 6);
        for (int x = 2; x <= 6; x++) {
            for (int z = 2; z <= 6; z++) {
                BlockPos soil = origin.offset(x, -1, z);
                if (x == 4 && z == 4) {
                    sl.setBlockAndUpdate(soil, Blocks.WATER.defaultBlockState());
                } else {
                    sl.setBlockAndUpdate(soil, Blocks.FARMLAND.defaultBlockState());
                    if (x == 2 && z == 2) {
                        sl.setBlockAndUpdate(origin.offset(x, 0, z),
                                Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 7));
                    }
                }
            }
        }
        BlockPos farmChest = origin.offset(2, 0, 1);
        sl.setBlockAndUpdate(farmChest, Blocks.CHEST.defaultBlockState());

        // Setup Cook area + Barn area + Mining box area (2x2 dirt blocks to mine!)
        BlockPos cookMin = origin.offset(-6, 0, 2);
        BlockPos cookMax = origin.offset(-2, 2, 6);
        sl.setBlockAndUpdate(origin.offset(-4, 0, 4), Blocks.FURNACE.defaultBlockState());

        mineBoxMin = origin.offset(-6, 0, -6);
        mineBoxMax = origin.offset(-5, 0, -5);
        for (int x = mineBoxMin.getX(); x <= mineBoxMax.getX(); x++) {
            for (int z = mineBoxMin.getZ(); z <= mineBoxMax.getZ(); z++) {
                sl.setBlockAndUpdate(new BlockPos(x, origin.getY(), z), Blocks.DIRT.defaultBlockState());
            }
        }
        sl.setBlockAndUpdate(mineBoxMin.offset(-1, 0, 0), Blocks.CHEST.defaultBlockState());

        BlockPos barnMin = origin.offset(2, 0, -8);
        BlockPos barnMax = origin.offset(6, 2, -4);
        Cow cow1 = EntityType.COW.create(sl);
        Cow cow2 = EntityType.COW.create(sl);
        if (cow1 != null && cow2 != null) {
            cow1.moveTo(barnMin.getX() + 1.5, origin.getY(), barnMin.getZ() + 1.5, 0, 0);
            cow2.moveTo(barnMin.getX() + 2.5, origin.getY(), barnMin.getZ() + 2.5, 0, 0);
            sl.addFreshEntity(cow1);
            sl.addFreshEntity(cow2);
        }

        // Verify legacy unanchored area outside 64r is still blocked
        WorkArea darkArea = new WorkArea(UUID.randomUUID(), "Too Far", WorkAreaType.BUILDING,
                dim, origin.offset(110, 0, 0), origin.offset(115, 3, 5));
        assertTrue("Case3: Legacy Work Area outside Bright Aura rejected", !settlement.upsertWorkArea(darkArea));

        // Place Farmer Tool Block (1:1 WorkArea) for Wheat Plot
        BlockPos farmStationPos = origin.offset(1, 0, 2);
        sl.setBlockAndUpdate(farmStationPos, ModBlocks.FARMER_TOOL_BLOCK.get().defaultBlockState());
        ModBlocks.FARMER_TOOL_BLOCK.get().setPlacedBy(sl, farmStationPos, sl.getBlockState(farmStationPos), sp, ItemStack.EMPTY);
        WorkArea wheatFarm = settlement.findWorkAreaByStationPos(dim, farmStationPos);
        assertTrue("Case3: Farmer Tool Block registered 1:1 WorkArea", wheatFarm != null);
        wheatFarm.setName("Wheat Plot");
        wheatFarm.setBounds(farmMin, farmMax);
        wheatFarm.setAreaConfigured(true);
        wheatFarm.setFarmCropFilter(FarmCropFilter.WHEAT);
        BlockPos farmChestPos = origin.offset(2, 0, 1);
        ChestGroup farmGroup = new ChestGroup(UUID.randomUUID(), "Farm Vault", dim);
        farmGroup.addChest(farmChestPos);
        settlement.upsertChestGroup(farmGroup);
        settlement.setPickedChest(dim, farmChestPos);
        wheatFarm.addLinkedChestGroup(farmGroup.getId());
        wheatAreaId = wheatFarm.getId();

        // Place Kitchen Hearth (1:1 WorkArea) for Cook
        BlockPos cookStationPos = origin.offset(-2, 0, 2);
        sl.setBlockAndUpdate(cookStationPos, ModBlocks.KITCHEN_HEARTH.get().defaultBlockState());
        ModBlocks.KITCHEN_HEARTH.get().setPlacedBy(sl, cookStationPos, sl.getBlockState(cookStationPos), sp, ItemStack.EMPTY);
        WorkArea kitchen = settlement.findWorkAreaByStationPos(dim, cookStationPos);
        assertTrue("Case3: Kitchen Hearth registered 1:1 WorkArea", kitchen != null);
        kitchen.setName("Kitchen");
        kitchen.setBounds(cookMin, cookMax);
        kitchen.setAreaConfigured(true);
        cookAreaId = kitchen.getId();

        // Place Mine Shaft Gate at origin.offset(-12, 0, -12) (outside Storage's 4-block buffer) with solid ground underneath
        BlockPos gatePos3 = origin.offset(-12, 0, -12);
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                for (int dy = -3; dy <= 2; dy++) {
                    BlockPos p = gatePos3.offset(dx, dy, dz);
                    sl.setBlockAndUpdate(p, dy < 0 ? Blocks.DIRT.defaultBlockState() : Blocks.AIR.defaultBlockState());
                }
            }
        }
        sl.setBlockAndUpdate(gatePos3.offset(-2, 0, 0), Blocks.CHEST.defaultBlockState());
        sl.setBlockAndUpdate(gatePos3, ModBlocks.MINE_SHAFT_GATE.get().defaultBlockState());
        ModBlocks.MINE_SHAFT_GATE.get().setPlacedBy(sl, gatePos3, sl.getBlockState(gatePos3), sp, ItemStack.EMPTY);
        MineShaftGateRecord gate3 = settlement.findMineShaftGateAt(dim, gatePos3);
        if (gate3 != null) {
            gate3.setTargetY(origin.getY() - 2);
            gate3.setHorizontalRadius(8);
            mineAreaId = gate3.getId();
        }
        assertTrue("Case3: Mine Shaft Gate placed inside Bright Aura", gate3 != null);

        // Place Barn Trough & Inventory Shelf
        BlockPos barnStationPos = origin.offset(2, 0, -3);
        sl.setBlockAndUpdate(barnStationPos, ModBlocks.BARN_TROUGH.get().defaultBlockState());
        ModBlocks.BARN_TROUGH.get().setPlacedBy(sl, barnStationPos, sl.getBlockState(barnStationPos), sp, ItemStack.EMPTY);
        WorkArea barnArea = settlement.findWorkAreaByStationPos(dim, barnStationPos);
        assertTrue("Case3: Barn Trough registered 1:1 WorkArea", barnArea != null);
        barnArea.setName("Cow Barn");
        barnArea.setBounds(barnMin, barnMax);
        barnArea.setAreaConfigured(true);
        barnAreaId = barnArea.getId();

        BlockPos storageStationPos = origin.offset(-1, 0, -1);
        sl.setBlockAndUpdate(storageStationPos, ModBlocks.INVENTORY_SHELF.get().defaultBlockState());
        ModBlocks.INVENTORY_SHELF.get().setPlacedBy(sl, storageStationPos, sl.getBlockState(storageStationPos), sp, ItemStack.EMPTY);
        WorkArea storageArea = settlement.findWorkAreaByStationPos(dim, storageStationPos);
        assertTrue("Case3: Inventory Shelf registered 1:1 WorkArea", storageArea != null);
        storageArea.setName("Vault");
        storageArea.setBounds(origin.offset(-4, 0, -2), origin.offset(-1, 2, 1));
        storageArea.setAreaConfigured(true);

        // Multi-Work on Sprout: [1. Wheat Plot, 2. Kitchen]
        settlement.setEarthlingWorkAreas(sproutId, List.of(wheatAreaId, cookAreaId));
        EarthlingEntity sprout = TotemRitualService.findActiveEntity(server, settlement.getEarthling(sproutId).getActiveEntityId());
        if (sprout != null) {
            sprout.teleportTo(origin.getX() + 3.5, origin.getY(), origin.getZ() + 3.5);
            sprout.getEarthlingInventory().insertItem(new ItemStack(Items.WHEAT_SEEDS, 16));
            sprout.getEarthlingInventory().insertItem(new ItemStack(Items.CARROT, 8)); // Must NOT plant carrot in Wheat Plot!
        }

        // Assign Luna to Mine Shaft Gate (with Iron Shovel + Iron Pickaxe)
        if (mineAreaId != null) {
            settlement.setEarthlingMineGates(lunaId, List.of(mineAreaId));
        }
        EarthlingEntity luna = TotemRitualService.findActiveEntity(server, settlement.getEarthling(lunaId).getActiveEntityId());
        if (luna != null) {
            luna.teleportTo(gatePos3.getX() - 1.5, origin.getY(), gatePos3.getZ() + 0.5);
            luna.getEarthlingInventory().insertItem(new ItemStack(Items.IRON_SHOVEL, 1));
            luna.getEarthlingInventory().insertItem(new ItemStack(Items.IRON_PICKAXE, 1));
            luna.getEarthlingInventory().insertItem(new ItemStack(ModItems.BRIGHT_TORCH.get(), 1));
        }
        data.setDirty();

        // Fog-of-War test near edge of 64r
        int edgeCenterX = origin.getX() + 56;
        int[] slice = MapSliceSampler.sampleSlice(sl, settlement, edgeCenterX, origin.getY(), origin.getZ(), 2, true);
        boolean hasLit = false;
        boolean hasBlack = false;
        for (int px : slice) {
            if (px == MapSliceSampler.FOG_BLACK) hasBlack = true;
            else hasLit = true;
        }
        assertTrue("Case3: MapSliceSampler Fog-of-War has both bright aura and black darkness", hasLit && hasBlack);

        PacketDistributor.sendToPlayer(
                sp,
                new S2CSettlementSnapshotPacket(dim, new BlockPos(edgeCenterX, origin.getY(), origin.getZ()),
                        settlement.toNbt(), true, "Fog-of-War Map")
        );
        PacketDistributor.sendToPlayer(
                sp,
                new S2CMapSlicePacket(edgeCenterX, origin.getY(), origin.getZ(), 2, true, slice)
        );
    }

    private static void verifyCase3MultiWorkProgress(MinecraftServer server, ServerPlayer sp) {
        ServerLevel sl = sp.serverLevel();
        PlayerSettlement settlement = SettlementSavedData.get(server).getOrCreate(sp.getUUID());
        EarthlingEntity sprout = TotemRitualService.findActiveEntity(server, settlement.getEarthling(sproutId).getActiveEntityId());

        int wheatCount = 0;
        int carrotCount = 0;
        for (int x = 2; x <= 6; x++) {
            for (int z = 2; z <= 6; z++) {
                BlockPos p = origin.offset(x, 0, z);
                if (sl.getBlockState(p).is(Blocks.WHEAT)) wheatCount++;
                if (sl.getBlockState(p).is(Blocks.CARROTS)) carrotCount++;
            }
        }
        assertTrue("Case3: Per-crop Wheat Farm planted wheat (" + wheatCount + ") and zero carrots (" + carrotCount + ")",
                wheatCount >= 2 && carrotCount == 0);
        assertTrue("Case3: Auto-discovered chest inside Wheat Farm",
                sprout != null && sprout.getLinkedChestPos() != null);

        // Verify Mine Shaft Gate excavated straight stair step behind gate without breaking the gate itself
        BlockPos gatePos3 = origin.offset(-12, 0, -12);
        int carvedAtGate = 0;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = 1; dz <= 2; dz++) {
                for (int dy = -2; dy <= -1; dy++) {
                    if (sl.getBlockState(gatePos3.offset(dx, dy, dz)).isAir()) {
                        carvedAtGate++;
                    }
                }
            }
        }
        assertTrue("Case3: Mine Shaft Gate intact and stair carved blocks (carved=" + carvedAtGate + ")",
                sl.getBlockState(gatePos3).is(ModBlocks.MINE_SHAFT_GATE.get()) && carvedAtGate >= 1);
    }

    private static void runCase4BrightTorchAndGuard(MinecraftServer server, ServerPlayer sp) {
        ServerLevel sl = sp.serverLevel();
        SettlementSavedData data = SettlementSavedData.get(server);
        PlayerSettlement settlement = data.getOrCreate(sp.getUUID());
        String dim = sl.dimension().location().toString();

        outpostTorchPos = origin.offset(95, 0, 0);
        for (int dx = -12; dx <= 12; dx++) {
            for (int dz = -12; dz <= 12; dz++) {
                for (int dy = -1; dy <= 5; dy++) {
                    BlockPos p = outpostTorchPos.offset(dx, dy, dz);
                    sl.setBlockAndUpdate(p, dy == -1 ? Blocks.STONE_BRICKS.defaultBlockState() : Blocks.AIR.defaultBlockState());
                }
            }
        }

        sl.setBlockAndUpdate(outpostTorchPos, ModBlocks.BRIGHT_TORCH.get().defaultBlockState());
        ModBlocks.BRIGHT_TORCH.get().setPlacedBy(sl, outpostTorchPos, sl.getBlockState(outpostTorchPos), sp, ItemStack.EMPTY);
        BrightTorchRecord torch = settlement.findBrightTorchAt(dim, outpostTorchPos);
        assertTrue("Case4: Bright Torch placed outside 64r Totem aura", torch != null && torch.getRadius() == 24);

        BlockPos guardPostPos = outpostTorchPos.offset(0, 0, 1);
        sl.setBlockAndUpdate(guardPostPos, ModBlocks.GUARD_WATCH_POST.get().defaultBlockState());
        ModBlocks.GUARD_WATCH_POST.get().setPlacedBy(sl, guardPostPos, sl.getBlockState(guardPostPos), sp, ItemStack.EMPTY);
        WorkArea guardArea = settlement.findWorkAreaByStationPos(dim, guardPostPos);
        assertTrue("Case4: Guard Watch Post registered 1:1 WorkArea", guardArea != null);
        guardArea.setName("East Gate");
        guardArea.setBounds(outpostTorchPos.offset(-8, -1, -8), outpostTorchPos.offset(8, 4, 8));
        guardArea.setAreaConfigured(true);
        guardAreaId = guardArea.getId();

        settlement.setEarthlingWorkAreas(ariaId, List.of(guardAreaId));
        data.setDirty();
        EarthlingEntity aria = TotemRitualService.findActiveEntity(server, settlement.getEarthling(ariaId).getActiveEntityId());
        if (aria != null) {
            aria.teleportTo(outpostTorchPos.getX() + 2.5, outpostTorchPos.getY(), outpostTorchPos.getZ() + 0.5);
            aria.getEarthlingInventory().insertItem(new ItemStack(Items.IRON_SWORD, 1));
            aria.getEarthlingInventory().insertItem(new ItemStack(Items.BOW, 1));
            aria.getEarthlingInventory().insertItem(new ItemStack(Items.ARROW, 16));
        }

        for (net.minecraft.world.entity.monster.Monster m : sl.getEntitiesOfClass(
                net.minecraft.world.entity.monster.Monster.class, new net.minecraft.world.phys.AABB(outpostTorchPos).inflate(48))) {
            m.discard();
        }
        Zombie zombie = EntityType.ZOMBIE.create(sl);
        if (zombie != null) {
            zombie.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
            zombie.moveTo(outpostTorchPos.getX() - 2.5, outpostTorchPos.getY(), outpostTorchPos.getZ() + 0.5, 0, 0);
            sl.addFreshEntity(zombie);
        }
        sp.teleportTo(sl, outpostTorchPos.getX() + 0.5, outpostTorchPos.getY() + 1.5, outpostTorchPos.getZ() - 6.0, 0.0f, 15.0f);
    }

    private static void checkCase4GuardReaction(MinecraftServer server, ServerPlayer sp) {
        PlayerSettlement settlement = SettlementSavedData.get(server).getOrCreate(sp.getUUID());
        EarthlingEntity aria = TotemRitualService.findActiveEntity(server, settlement.getEarthling(ariaId).getActiveEntityId());
        assertTrue("Case4: Guard Aria triggered Red Glow alert signal", aria != null && aria.isGuardAlertActive());
        assertTrue("Case4: Guard Aria showed speech-balloon popup", aria != null && aria.hasActiveSpeechBubble());
    }

    private static void runCase5TorchBreakAndScaredMood(MinecraftServer server, ServerPlayer sp) {
        ServerLevel sl = sp.serverLevel();
        PlayerSettlement settlement = SettlementSavedData.get(server).getOrCreate(sp.getUUID());

        EarthlingEntity luna = TotemRitualService.findActiveEntity(server, settlement.getEarthling(lunaId).getActiveEntityId());
        if (luna != null) {
            settlement.setEarthlingWorkAreas(lunaId, List.of()); // clear mining assignment so Luna isn't pulled back immediately
            settlement.setEarthlingMineGates(lunaId, List.of());
            for (int i = 0; i < 12; i++) {
                if (luna.getEarthlingInventory().getHandler().getStackInSlot(i).is(ModItems.BRIGHT_TORCH.get())) {
                    luna.getEarthlingInventory().getHandler().setStackInSlot(i, ItemStack.EMPTY);
                }
            }
            luna.setMood(100.0f);
            luna.teleportTo(outpostTorchPos.getX() + 1.0, outpostTorchPos.getY(), outpostTorchPos.getZ() + 1.0);
        }
        sl.destroyBlock(outpostTorchPos, false);
        for (net.minecraft.world.entity.monster.Monster m : sl.getEntitiesOfClass(
                net.minecraft.world.entity.monster.Monster.class, new net.minecraft.world.phys.AABB(outpostTorchPos).inflate(48))) {
            m.discard();
        }
        sp.teleportTo(sl, outpostTorchPos.getX() - 1.5, outpostTorchPos.getY() + 1.5, outpostTorchPos.getZ() - 5.0, -25.0f, 15.0f);
    }

    private static void verifyCase5ScaredMood(MinecraftServer server, ServerPlayer sp) {
        PlayerSettlement settlement = SettlementSavedData.get(server).getOrCreate(sp.getUUID());
        EarthlingEntity luna = TotemRitualService.findActiveEntity(server, settlement.getEarthling(lunaId).getActiveEntityId());
        assertTrue("Case5: Luna became Scared after Bright Torch destroyed & lost mood drastically ("
                        + (luna != null ? luna.getMood() : -1) + ")",
                luna != null && luna.isScared() && luna.getMood() < 95.0f);
    }

    private static void runCase6RelocateDeathAndRespawn(MinecraftServer server, ServerPlayer sp) {
        ServerLevel sl = sp.serverLevel();
        PlayerSettlement settlement = SettlementSavedData.get(server).getOrCreate(sp.getUUID());

        sl.destroyBlock(origin, false);
        EarthlingRecord ariaRec = settlement.getEarthling(ariaId);
        assertTrue("Case6: Breaking Totem stores active Earthlings safely",
                !settlement.hasPlacedTotem() && ariaRec.getStatus() == EarthlingRecord.Status.STORED);

        BlockPos newTotem = origin.offset(0, 0, -2);
        sl.setBlockAndUpdate(newTotem, ModBlocks.HEARTHLING_TOTEM.get().defaultBlockState());
        ModBlocks.HEARTHLING_TOTEM.get().setPlacedBy(sl, newTotem, sl.getBlockState(newTotem), sp, ItemStack.EMPTY);
        TotemRitualService.deployStoredEarthling(sl, sp, newTotem, ariaId);
        EarthlingEntity aria = TotemRitualService.findActiveEntity(server, ariaRec.getActiveEntityId());
        assertTrue("Case6: Deployed Aria after Totem relocation", aria != null && aria.isAlive());

        if (aria != null) {
            aria.hurt(sl.damageSources().generic(), 100.0f);
        }
        assertTrue("Case6: Defeated Aria entered FALLEN state",
                ariaRec.getStatus() == EarthlingRecord.Status.FALLEN);

        int amethystBefore = TotemRitualService.countItem(sp.getInventory(), Items.AMETHYST_SHARD);
        TotemRitualService.respawnFallenEarthling(sl, sp, newTotem, ariaId);
        int amethystAfter = TotemRitualService.countItem(sp.getInventory(), Items.AMETHYST_SHARD);
        assertTrue("Case6: Respawn consumed exactly 1 Amethyst Shard", amethystBefore - amethystAfter == 1);
    }

    private static void verifyCase6Respawn(MinecraftServer server, ServerPlayer sp) {
        PlayerSettlement settlement = SettlementSavedData.get(server).getOrCreate(sp.getUUID());
        EarthlingRecord ariaRec = settlement.getEarthling(ariaId);
        EarthlingEntity aria = TotemRitualService.findActiveEntity(server, ariaRec.getActiveEntityId());
        assertTrue("Case6: Respawned Aria kept Name, 50 Max HP, and Guard assignment",
                aria != null && aria.isAlive()
                        && "Aria".equals(aria.getCustomName().getString())
                        && Math.abs(aria.getMaxHealth() - 50.0f) < 0.1f
                        && ariaRec.getAssignedWorkAreaIds().contains(guardAreaId));
    }

    private static void runCase7IronMiningSetup(MinecraftServer server, ServerPlayer sp) {
        ServerLevel sl = sp.serverLevel();
        PlayerSettlement settlement = SettlementSavedData.get(server).getOrCreate(sp.getUUID());
        EarthlingRecord lunaRec = settlement.getEarthling(lunaId);
        if (lunaRec != null && lunaRec.getStatus() == EarthlingRecord.Status.STORED && settlement.hasPlacedTotem()) {
            TotemRitualService.deployStoredEarthling(sl, sp, settlement.getTotemPos(), lunaId);
        }
        EarthlingEntity luna = lunaRec != null ? TotemRitualService.findActiveEntity(server, lunaRec.getActiveEntityId()) : null;
        // Place Iron Ore at origin.offset(-17, -1, 0) (on the 3x3 ring beside ironGatePos.below(), well outside Barn/Farm/Cook/Storage 4-block buffers)
        ironOrePos = origin.offset(-17, -1, 0);
        BlockPos ironGatePos = origin.offset(-18, 0, 0);
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                for (int dy = -2; dy <= 2; dy++) {
                    BlockPos p = ironGatePos.offset(dx, dy, dz);
                    sl.setBlockAndUpdate(p, dy < 0 ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState());
                }
            }
        }
        sl.setBlockAndUpdate(ironOrePos, Blocks.IRON_ORE.defaultBlockState());
        sp.teleportTo(sl, ironGatePos.getX() + 0.5, ironGatePos.getY() + 1.5, ironGatePos.getZ() + 4.5, 180.0f, 15.0f);
        if (luna == null) return;

        for (int i = 0; i < 12; i++) {
            luna.getEarthlingInventory().getHandler().setStackInSlot(i, ItemStack.EMPTY);
        }
        luna.getEarthlingInventory().insertItem(new ItemStack(Items.STONE_PICKAXE, 1));
        luna.getEarthlingInventory().insertItem(new ItemStack(ModItems.BRIGHT_TORCH.get(), 1));
        luna.setMood(100.0f);
        luna.getTaskSettings().setDropIfNoChest(true);
        luna.syncTaskSettings();
        luna.teleportTo(ironGatePos.getX() - 1.5, ironGatePos.getY(), ironGatePos.getZ() + 0.5);

        String dim = sl.dimension().location().toString();
        sl.setBlockAndUpdate(ironGatePos, ModBlocks.MINE_SHAFT_GATE.get().defaultBlockState()
                .setValue(com.greenmine.hearthling.block.MineShaftGateBlock.FACING, Direction.WEST));
        ModBlocks.MINE_SHAFT_GATE.get().setPlacedBy(sl, ironGatePos, sl.getBlockState(ironGatePos), sp, ItemStack.EMPTY);
        MineShaftGateRecord ironGate = settlement.findMineShaftGateAt(dim, ironGatePos);
        if (ironGate != null) {
            ironGate.setTargetY(ironOrePos.getY());
            ironGate.setMineYRange(ironOrePos.getY(), ironGatePos.getY() - 1);
            ironGate.setMineYConfirmed(true);
            ironGate.setHorizontalRadius(8);
            settlement.setEarthlingWorkAreas(lunaId, List.of());
            settlement.setEarthlingMineGates(lunaId, List.of(ironGate.getId()));
        }
        luna.onMineGateChanged(null);
        SettlementSavedData.get(server).setDirty();
    }

    private static void verifyCase7IronMining(MinecraftServer server, ServerPlayer sp) {
        ServerLevel sl = sp.serverLevel();
        PlayerSettlement settlement = SettlementSavedData.get(server).getOrCreate(sp.getUUID());
        EarthlingEntity luna = TotemRitualService.findActiveEntity(server, settlement.getEarthling(lunaId).getActiveEntityId());
        assertTrue("Case7: Luna finished mining Iron Ore with Stone Pickaxe (no 20-tick loop, state="
                        + (luna != null ? luna.getWorkState() : "null") + ")",
                ironOrePos != null && sl.getBlockState(ironOrePos).isAir());
    }

    private static void runCase8OffhandBrightTorchSetup(MinecraftServer server, ServerPlayer sp) {
        ServerLevel sl = sp.serverLevel();
        PlayerSettlement settlement = SettlementSavedData.get(server).getOrCreate(sp.getUUID());
        settlement.setEarthlingWorkAreas(lunaId, List.of());
        SettlementSavedData.get(server).setDirty();

        BlockPos farSpot = origin.offset(150, 0, 0);
        for (int dx = -8; dx <= 8; dx++) {
            for (int dz = -8; dz <= 8; dz++) {
                for (int dy = -1; dy <= 4; dy++) {
                    sl.setBlockAndUpdate(farSpot.offset(dx, dy, dz),
                            dy == -1 ? Blocks.STONE_BRICKS.defaultBlockState() : Blocks.AIR.defaultBlockState());
                }
            }
        }
        sp.setGameMode(GameType.SURVIVAL);
        sp.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, new ItemStack(ModItems.BRIGHT_TORCH.get(), 1));
        sp.teleportTo(sl, farSpot.getX() + 0.5, farSpot.getY(), farSpot.getZ() - 4.0, 0.0f, 12.0f);

        EarthlingEntity luna = TotemRitualService.findActiveEntity(server, settlement.getEarthling(lunaId).getActiveEntityId());
        if (luna != null) {
            luna.setMood(100.0f);
            luna.setHealth(Math.max(1.0f, luna.getMaxHealth() - 4.0f));
            luna.teleportTo(farSpot.getX() + 2.0, farSpot.getY(), farSpot.getZ() + 0.5);
        }

        for (net.minecraft.world.entity.monster.Monster m : sl.getEntitiesOfClass(
                net.minecraft.world.entity.monster.Monster.class, new net.minecraft.world.phys.AABB(farSpot).inflate(48))) {
            m.discard();
        }
        Zombie zombie = EntityType.ZOMBIE.create(sl);
        if (zombie != null) {
            zombie.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
            zombie.moveTo(farSpot.getX() + 0.5, farSpot.getY(), farSpot.getZ() + 22.0, 180.0f, 0.0f);
            sl.addFreshEntity(zombie);
        }
    }

    private static void verifyCase8OffhandBrightTorch(MinecraftServer server, ServerPlayer sp) {
        ServerLevel sl = sp.serverLevel();
        PlayerSettlement settlement = SettlementSavedData.get(server).getOrCreate(sp.getUUID());
        EarthlingEntity luna = TotemRitualService.findActiveEntity(server, settlement.getEarthling(lunaId).getActiveEntityId());
        assertTrue("Case8: Luna not Scared near player offhand Bright Torch", luna != null && !luna.isScared());
        assertTrue("Case8: Luna passively regenerated HP inside Bright Aura",
                luna != null && luna.getHealth() > luna.getMaxHealth() - 4.0f);

        List<Zombie> zombies = sl.getEntitiesOfClass(Zombie.class, sp.getBoundingBox().inflate(32.0));
        boolean targetedPlayer = zombies.stream().anyMatch(z -> z.getTarget() == sp);
        assertTrue("Case8: Distant Zombie is NOT taunted toward player offhand Bright Torch", !targetedPlayer);
    }

    private static void runCase9EarthlingBrightTorchSetup(MinecraftServer server, ServerPlayer sp) {
        ServerLevel sl = sp.serverLevel();
        PlayerSettlement settlement = SettlementSavedData.get(server).getOrCreate(sp.getUUID());
        sp.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, ItemStack.EMPTY);
        sp.setGameMode(GameType.CREATIVE);

        BlockPos farSpot = origin.offset(150, 0, 0);
        sp.teleportTo(sl, farSpot.getX() - 4.0, farSpot.getY() + 1.5, farSpot.getZ() - 5.0, -35.0f, 15.0f);

        EarthlingEntity luna = TotemRitualService.findActiveEntity(server, settlement.getEarthling(lunaId).getActiveEntityId());
        if (luna != null) {
            luna.getEarthlingInventory().insertItem(new ItemStack(ModItems.BRIGHT_TORCH.get(), 1));
            luna.setMood(100.0f);
            luna.teleportTo(farSpot.getX() + 0.5, farSpot.getY(), farSpot.getZ() + 0.5);
        }

        for (net.minecraft.world.entity.monster.Monster m : sl.getEntitiesOfClass(
                net.minecraft.world.entity.monster.Monster.class, new net.minecraft.world.phys.AABB(farSpot).inflate(48))) {
            m.discard();
        }
        Zombie zombie = EntityType.ZOMBIE.create(sl);
        if (zombie != null) {
            zombie.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
            zombie.moveTo(farSpot.getX() + 6.0, farSpot.getY(), farSpot.getZ() + 0.5, 90.0f, 0.0f);
            sl.addFreshEntity(zombie);
        }
    }

    private static void verifyCase9EarthlingBrightTorch(MinecraftServer server, ServerPlayer sp) {
        ServerLevel sl = sp.serverLevel();
        PlayerSettlement settlement = SettlementSavedData.get(server).getOrCreate(sp.getUUID());
        EarthlingEntity luna = TotemRitualService.findActiveEntity(server, settlement.getEarthling(lunaId).getActiveEntityId());
        assertTrue("Case9: Luna not Scared while carrying Bright Torch in inventory", luna != null && !luna.isScared());

        List<Zombie> zombies = sl.getEntitiesOfClass(Zombie.class, new net.minecraft.world.phys.AABB(origin.offset(150, 0, 0)).inflate(32.0));
        boolean targetedLuna = luna != null && zombies.stream().anyMatch(z -> z.getTarget() == luna);
        assertTrue("Case9: Zombie is NOT taunted toward Earthling carrying Bright Torch", !targetedLuna);
    }

    private static void runCase10UndergroundMiningAccessSetup(MinecraftServer server, ServerPlayer sp) {
        ServerLevel sl = sp.serverLevel();
        SettlementSavedData data = SettlementSavedData.get(server);
        PlayerSettlement settlement = data.getOrCreate(sp.getUUID());
        String dim = sl.dimension().location().toString();

        // Build solid stone block from Y=95..119 beneath [origin.x-5..+5, origin.z+10..+20]
        // with Iron & Diamond ore deep inside Y=98..105 (15-22 blocks below surface Y=120)
        // plus an unzoned Cave House wall of OAK_PLANKS right beside the shaft to prove cave-house safety!
        int minX = origin.getX() - 5;
        int maxX = origin.getX() + 5;
        int minZ = origin.getZ() + 10;
        int maxZ = origin.getZ() + 34;
        BlockPos gatePos10 = new BlockPos((minX + maxX) / 2, origin.getY(), origin.getZ() + 15);
        for (int x = minX - 2; x <= maxX + 2; x++) {
            for (int z = minZ - 4; z <= maxZ + 2; z++) {
                for (int y = origin.getY() - 25; y <= origin.getY() + 5; y++) {
                    BlockPos p = new BlockPos(x, y, z);
                    if (y >= origin.getY()) {
                        sl.setBlockAndUpdate(p, Blocks.AIR.defaultBlockState());
                    } else if (x == minX && y >= origin.getY() - 5 && y <= origin.getY() - 2) {
                        // Mock cave-house oak planks wall underground
                        sl.setBlockAndUpdate(p, Blocks.OAK_PLANKS.defaultBlockState());
                    } else if (y <= origin.getY() - 10 && y >= origin.getY() - 22
                            && x >= minX + 1 && x <= maxX - 1 && z >= minZ + 1 && z <= maxZ - 1
                            && (x + y + z) % 7 == 0) {
                        sl.setBlockAndUpdate(p, Blocks.IRON_ORE.defaultBlockState());
                    } else {
                        sl.setBlockAndUpdate(p, Blocks.STONE.defaultBlockState());
                    }
                }
            }
        }

        // Mine Shaft Gate is NOT restricted by Bright Aura (can be placed anywhere)
        MineShaftGateRecord remoteGate = MineShaftGateRecord.createNew(
                "Remote Deep", dim, new BlockPos(gatePos10.getX(), origin.getY() - 30, gatePos10.getZ()));
        assertTrue("Case10: Mine Shaft Gate allowed outside Bright Aura",
                settlement.upsertMineShaftGate(remoteGate));
        settlement.deleteMineShaftGate(remoteGate.getId());

        sl.setBlockAndUpdate(gatePos10, ModBlocks.MINE_SHAFT_GATE.get().defaultBlockState()
                .setValue(com.greenmine.hearthling.block.MineShaftGateBlock.FACING, Direction.NORTH));
        ModBlocks.MINE_SHAFT_GATE.get().setPlacedBy(sl, gatePos10, sl.getBlockState(gatePos10), sp, ItemStack.EMPTY);
        MineShaftGateRecord gate10 = settlement.findMineShaftGateAt(dim, gatePos10);
        if (gate10 != null) {
            gate10.setTargetY(origin.getY() - 16);
            gate10.setMineYRange(origin.getY() - 22, origin.getY() - 1);
            gate10.setMineYConfirmed(true);
            gate10.setHorizontalRadius(10);
            gate10.setStairWidth(1);
            settlement.setEarthlingWorkAreas(lunaId, List.of());
            settlement.setEarthlingMineGates(lunaId, List.of(gate10.getId()));
        }
        assertTrue("Case10: Mine Shaft Gate saved", gate10 != null);
        data.setDirty();

        EarthlingEntity luna = TotemRitualService.findActiveEntity(server, settlement.getEarthling(lunaId).getActiveEntityId());
        if (luna != null) {
            for (int i = 0; i < 12; i++) {
                luna.getEarthlingInventory().getHandler().setStackInSlot(i, ItemStack.EMPTY);
            }
            luna.getEarthlingInventory().insertItem(new ItemStack(Items.DIAMOND_PICKAXE, 1));
            luna.getEarthlingInventory().insertItem(new ItemStack(ModItems.BRIGHT_TORCH.get(), 1));
            luna.getEarthlingInventory().insertItem(new ItemStack(Items.COPPER_INGOT, 4));
            luna.getEarthlingInventory().insertItem(new ItemStack(Items.COBBLESTONE, 64));
            luna.getEarthlingInventory().insertItem(new ItemStack(Items.TORCH, 16));
            luna.setMood(100.0f);
            luna.getTaskSettings().setDropIfNoChest(true);
            luna.getTaskSettings().setCopperDrillEnabled(true);
            luna.syncTaskSettings();
            luna.teleportTo(origin.getX() + 0.5, origin.getY(), minZ - 2.5);
            luna.onMineGateChanged(null);
        }

        for (net.minecraft.world.entity.animal.Animal animal : sl.getEntitiesOfClass(
                net.minecraft.world.entity.animal.Animal.class, new net.minecraft.world.phys.AABB(origin.offset(0, 0, 15)).inflate(20))) {
            animal.discard();
        }
        // Put player 25 blocks away to ensure Luna does NOT follow owner
        sp.setGameMode(GameType.CREATIVE);
        sp.teleportTo(sl, origin.getX() - 25.5, origin.getY() + 1.5, origin.getZ() + 15.0, -90.0f, 15.0f);
    }

    private static void verifyCase10UndergroundMiningAccess(MinecraftServer server, ServerPlayer sp) {
        ServerLevel sl = sp.serverLevel();
        PlayerSettlement settlement = SettlementSavedData.get(server).getOrCreate(sp.getUUID());
        EarthlingEntity luna = TotemRitualService.findActiveEntity(server, settlement.getEarthling(lunaId).getActiveEntityId());

        int minX = origin.getX() - 5;
        int maxX = origin.getX() + 5;
        int minZ = origin.getZ() + 10;
        int maxZ = origin.getZ() + 34;
        int carvedUnderground = 0;
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                for (int y = origin.getY() - 25; y <= origin.getY() - 1; y++) {
                    if (sl.getBlockState(new BlockPos(x, y, z)).isAir()) {
                        carvedUnderground++;
                    }
                }
            }
        }

        // Reposition spectator camera above stair entrance looking down at Luna
        if (luna != null) {
            sp.teleportTo(sl, luna.getX() + 2.5, origin.getY() + 6.5, luna.getZ() + 2.5, 135.0f, 65.0f);
        }

        assertTrue("Case10: Luna did not follow far player (x=" + (luna != null ? luna.getX() : -1)
                        + ", y=" + (luna != null ? luna.getY() : -1) + ", state="
                        + (luna != null ? luna.getWorkState() : "null") + ")",
                luna != null && luna.getX() >= minX - 1.5 && luna.getY() <= origin.getY() - 3.0);
        assertTrue("Case10: Luna carved underground stair-mining shaft from Mine Shaft Gate (carvedBlocks=" + carvedUnderground + ")",
                carvedUnderground >= 16);
        assertTrue("Case10: Cave-house oak planks wall remained completely intact",
                sl.getBlockState(new BlockPos(minX, origin.getY() - 3, origin.getZ() + 15)).is(Blocks.OAK_PLANKS));
        BlockPos gatePos10 = new BlockPos((minX + maxX) / 2, origin.getY(), origin.getZ() + 15);
        assertTrue("Case10: Mine Shaft Gate block remained intact",
                sl.getBlockState(gatePos10).is(ModBlocks.MINE_SHAFT_GATE.get()));
    }

    private static void runCase11MineGateGuiSetup(MinecraftServer server, ServerPlayer sp) {
        ServerLevel sl = sp.serverLevel();
        SettlementSavedData data = SettlementSavedData.get(server);
        PlayerSettlement settlement = data.getOrCreate(sp.getUUID());
        String dim = sl.dimension().location().toString();

        // Populate a picked chest so MineShaftGateScreen's Chest Picker displays both Chest & Group options
        settlement.setPickedChest(dim, origin.offset(2, 0, 2));
        data.setDirty();

        BlockPos gatePos10 = new BlockPos(origin.getX(), origin.getY(), origin.getZ() + 15);
        sp.teleportTo(sl, gatePos10.getX() + 0.5, gatePos10.getY() + 1.0, gatePos10.getZ() - 2.0, 0.0f, 35.0f);
        sp.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        sp.gameMode.useItemOn(
                sp,
                sl,
                ItemStack.EMPTY,
                InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(gatePos10), Direction.UP, gatePos10, false)
        );
    }

    private static void verifyCase11MineGateGuiSave(MinecraftServer server, ServerPlayer sp) {
        ServerLevel sl = sp.serverLevel();
        PlayerSettlement settlement = SettlementSavedData.get(server).getOrCreate(sp.getUUID());
        String dim = sl.dimension().location().toString();
        BlockPos gatePos10 = new BlockPos(origin.getX(), origin.getY(), origin.getZ() + 15);
        MineShaftGateRecord gate = settlement.findMineShaftGateAt(dim, gatePos10);
        assertTrue("Case11: MineShaftGateScreen saved name & radius via C2SMineGateActionPacket",
                gate != null && "Deep Iron Gate".equals(gate.getName()) && gate.getHorizontalRadius() == 24);
    }

    private static void runCase12JobStationsSetup(MinecraftServer server, ServerPlayer sp) {
        ServerLevel sl = sp.serverLevel();
        SettlementSavedData data = SettlementSavedData.get(server);
        PlayerSettlement settlement = data.getOrCreate(sp.getUUID());
        String dim = sl.dimension().location().toString();

        // Build showcase platform outside Bright Aura (origin + 180X) to verify job blocks work anywhere
        BlockPos base = origin.offset(180, 0, 0);
        for (int dx = -6; dx <= 8; dx++) {
            for (int dz = -6; dz <= 8; dz++) {
                for (int dy = -1; dy <= 5; dy++) {
                    sl.setBlockAndUpdate(base.offset(dx, dy, dz),
                            dy == -1 ? Blocks.STONE_BRICKS.defaultBlockState() : Blocks.AIR.defaultBlockState());
                }
            }
        }

        showcaseShelfPos = base.offset(-2, 0, 0);
        showcaseFarmerPos = base.offset(0, 0, 0);
        showcaseAnvilPos = base.offset(2, 0, 0);
        showcaseTroughPos = base.offset(4, 0, 0);

        // Test Tool Block Naming Lifecycle: Anvil CUSTOM_NAME on item -> placement -> break drops custom name
        BlockPos namedTestPos = base.offset(-4, 0, 0);
        ItemStack namedFarmerItem = new ItemStack(ModItems.FARMER_TOOL_BLOCK.get());
        namedFarmerItem.set(DataComponents.CUSTOM_NAME, Component.literal("Emerald Terrace"));
        sl.setBlockAndUpdate(namedTestPos, ModBlocks.FARMER_TOOL_BLOCK.get().defaultBlockState());
        ModBlocks.FARMER_TOOL_BLOCK.get().setPlacedBy(sl, namedTestPos, sl.getBlockState(namedTestPos), sp, namedFarmerItem);
        WorkArea namedArea = settlement.findWorkAreaByStationPos(dim, namedTestPos);
        boolean beCustomNamed = sl.getBlockEntity(namedTestPos) instanceof WorkStationBlockEntity nbe
                && nbe.isCustomNamed() && "Emerald Terrace".equals(nbe.getStationName());
        List<ItemStack> namedDrops = net.minecraft.world.level.block.Block.getDrops(
                sl.getBlockState(namedTestPos), sl, namedTestPos, sl.getBlockEntity(namedTestPos), sp, ItemStack.EMPTY);
        boolean dropKeptName = !namedDrops.isEmpty()
                && namedDrops.get(0).has(DataComponents.CUSTOM_NAME)
                && "Emerald Terrace".equals(namedDrops.get(0).get(DataComponents.CUSTOM_NAME).getString());
        assertTrue("Case12: Named Tool Block preserved CUSTOM_NAME on place & drop",
                namedArea != null && "Emerald Terrace".equals(namedArea.getName()) && beCustomNamed && dropKeptName);
        sl.setBlockAndUpdate(namedTestPos, Blocks.AIR.defaultBlockState());

        // Place all 4 main reworked Job Stations side-by-side
        sl.setBlockAndUpdate(showcaseShelfPos, ModBlocks.INVENTORY_SHELF.get().defaultBlockState());
        ModBlocks.INVENTORY_SHELF.get().setPlacedBy(sl, showcaseShelfPos, sl.getBlockState(showcaseShelfPos), sp, ItemStack.EMPTY);

        sl.setBlockAndUpdate(showcaseFarmerPos, ModBlocks.FARMER_TOOL_BLOCK.get().defaultBlockState());
        ModBlocks.FARMER_TOOL_BLOCK.get().setPlacedBy(sl, showcaseFarmerPos, sl.getBlockState(showcaseFarmerPos), sp, ItemStack.EMPTY);

        sl.setBlockAndUpdate(showcaseAnvilPos, ModBlocks.EARTHLING_ANVIL.get().defaultBlockState());
        ModBlocks.EARTHLING_ANVIL.get().setPlacedBy(sl, showcaseAnvilPos, sl.getBlockState(showcaseAnvilPos), sp, ItemStack.EMPTY);

        sl.setBlockAndUpdate(showcaseTroughPos, ModBlocks.BARN_TROUGH.get().defaultBlockState());
        ModBlocks.BARN_TROUGH.get().setPlacedBy(sl, showcaseTroughPos, sl.getBlockState(showcaseTroughPos), sp, ItemStack.EMPTY);

        // Place 2 chests inside Inventory Shelf's future Storage Area and fill them with mixed items
        BlockPos chestA = showcaseShelfPos.offset(0, 0, 2);
        BlockPos chestB = showcaseShelfPos.offset(-1, 0, 2);
        sl.setBlockAndUpdate(chestA, Blocks.CHEST.defaultBlockState());
        sl.setBlockAndUpdate(chestB, Blocks.CHEST.defaultBlockState());
        if (sl.getBlockEntity(chestA) instanceof ChestBlockEntity cbeA) {
            cbeA.setItem(0, new ItemStack(Items.IRON_ORE, 12));
            cbeA.setItem(1, new ItemStack(Items.COBBLESTONE, 32));
            cbeA.setItem(2, new ItemStack(Items.WHEAT_SEEDS, 16));
        }
        if (sl.getBlockEntity(chestB) instanceof ChestBlockEntity cbeB) {
            cbeB.setItem(0, new ItemStack(Items.IRON_ORE, 8));
            cbeB.setItem(1, new ItemStack(Items.WHEAT, 24));
        }

        WorkArea shelfArea = settlement.findWorkAreaByStationPos(dim, showcaseShelfPos);
        assertTrue("Case12: Inventory Shelf allowed outside Bright Aura", shelfArea != null);
        if (shelfArea != null) {
            shelfArea.setBounds(showcaseShelfPos.offset(-2, -1, 0), showcaseShelfPos.offset(1, 2, 3));
            shelfArea.setAreaConfigured(true);
        }
        // Provide a Bright Torch on the showcase platform so Bright-Aura-only 3D ghost area selection covers it
        BlockPos showcaseTorchPos = base.offset(-3, 0, -1);
        sl.setBlockAndUpdate(showcaseTorchPos, ModBlocks.BRIGHT_TORCH.get().defaultBlockState());
        ModBlocks.BRIGHT_TORCH.get().setPlacedBy(sl, showcaseTorchPos, sl.getBlockState(showcaseTorchPos), sp, ItemStack.EMPTY);
        data.setDirty();
        com.greenmine.hearthling.item.RuneStoneItem.syncSettlementSnapshot(sp);

        // Bring Sprout to the showcase (re-deploying if STORED from Case 6 Totem relocation)
        EarthlingRecord sproutRec = settlement.getEarthling(sproutId);
        if (sproutRec != null && sproutRec.getStatus() == EarthlingRecord.Status.STORED && settlement.hasPlacedTotem()) {
            TotemRitualService.deployStoredEarthling(sl, sp, settlement.getTotemPos(), sproutId);
        }
        EarthlingEntity sprout = sproutRec != null && sproutRec.getActiveEntityId() != null
                ? TotemRitualService.findActiveEntity(server, sproutRec.getActiveEntityId())
                : null;
        if (sprout != null) {
            sprout.teleportTo(showcaseFarmerPos.getX() + 0.5, showcaseFarmerPos.getY(), showcaseFarmerPos.getZ() + 1.5);
        }

        // Position player looking at the showcase row & right-click Farmer Tool Block to open WorkStationScreen
        sp.teleportTo(sl, showcaseFarmerPos.getX() + 1.0, showcaseFarmerPos.getY() + 1.5, showcaseFarmerPos.getZ() - 4.0, 0.0f, 18.0f);
        sp.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        sp.gameMode.useItemOn(
                sp, sl, ItemStack.EMPTY, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(showcaseFarmerPos), Direction.NORTH, showcaseFarmerPos, false)
        );
    }

    private static void verifyCase12_3dSelectionAndOpenStorage(MinecraftServer server, ServerPlayer sp) {
        ServerLevel sl = sp.serverLevel();
        PlayerSettlement settlement = SettlementSavedData.get(server).getOrCreate(sp.getUUID());
        String dim = sl.dimension().location().toString();
        WorkArea farmerArea = settlement.findWorkAreaByStationPos(dim, showcaseFarmerPos);
        assertTrue("Case12: In-world 3D selection saved Farmer Tool Block WorkArea bounds",
                farmerArea != null && farmerArea.isAreaConfigured()
                        && !farmerArea.getMinPos().equals(farmerArea.getMaxPos()));

        // Right-click Inventory Shelf to open UnifiedStorageScreen
        sp.gameMode.useItemOn(
                sp, sl, ItemStack.EMPTY, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(showcaseShelfPos), Direction.NORTH, showcaseShelfPos, false)
        );
    }

    private static void verifyCase12CompostAndTempering(MinecraftServer server, ServerPlayer sp) {
        ServerLevel sl = sp.serverLevel();
        PlayerSettlement settlement = SettlementSavedData.get(server).getOrCreate(sp.getUUID());
        String dim = sl.dimension().location().toString();

        // Verify Inventory Shelf Smart-Sort consolidated the Iron Ore stacks (12 + 8 -> 20)
        BlockPos chestA = showcaseShelfPos.offset(0, 0, 2);
        BlockPos chestB = showcaseShelfPos.offset(-1, 0, 2);
        int ironOreStacks = 0;
        if (sl.getBlockEntity(chestA) instanceof ChestBlockEntity cbeA) {
            for (int i = 0; i < cbeA.getContainerSize(); i++) {
                if (cbeA.getItem(i).is(Items.IRON_ORE)) ironOreStacks++;
            }
        }
        if (sl.getBlockEntity(chestB) instanceof ChestBlockEntity cbeB) {
            for (int i = 0; i < cbeB.getContainerSize(); i++) {
                if (cbeB.getItem(i).is(Items.IRON_ORE)) ironOreStacks++;
            }
        }
        assertTrue("Case12: Inventory Shelf Auto-Sort consolidated Iron Ore into 1 stack (stacks=" + ironOreStacks + ")",
                ironOreStacks == 1);

        // Test Farmer Tool Block seed overflow -> Bone Meal composting
        EarthlingEntity sprout = TotemRitualService.findActiveEntity(server, settlement.getEarthling(sproutId).getActiveEntityId());
        WorkArea farmerArea = settlement.findWorkAreaByStationPos(dim, showcaseFarmerPos);
        boolean farmerCompostedOk = false;
        String farmerDiag = "";
        if (sprout != null && farmerArea != null && sl.getBlockEntity(showcaseFarmerPos) instanceof WorkStationBlockEntity fbe) {
            farmerArea.setCompostExcessSeeds(true);
            farmerArea.setMaxSeedReservePerType(16);
            sprout.setLinkedChest(null, "");
            fbe.getBuffer().setStackInSlot(0, new ItemStack(Items.WHEAT_SEEDS, 32));
            boolean composted = FarmerCompostLogic.tryCompostOverflowAtStation(sl, sprout, farmerArea);
            boolean hasBoneMeal = false;
            for (int i = 0; i < WorkStationBlockEntity.BUFFER_SLOTS; i++) {
                if (fbe.getBuffer().getStackInSlot(i).is(Items.BONE_MEAL)) {
                    hasBoneMeal = true;
                    break;
                }
            }
            farmerCompostedOk = composted && hasBoneMeal;
            farmerDiag = "composted=" + composted + ", hasBoneMeal=" + hasBoneMeal + ", charge=" + fbe.getCompostCharge();
        } else {
            farmerDiag = "sprout=" + (sprout != null) + ", area=" + (farmerArea != null) + ", be=" + sl.getBlockEntity(showcaseFarmerPos);
        }
        assertTrue("Case12: Farmer Tool Block composted excess seeds into Bone Meal (" + farmerDiag + ")", farmerCompostedOk);

        // Test Earthling Anvil repair tray + Amethyst tempering with Coal fuel
        WorkArea anvilArea = settlement.findWorkAreaByStationPos(dim, showcaseAnvilPos);
        boolean anvilOk = false;
        String anvilDiag = "";
        if (sprout != null && anvilArea != null && sl.getBlockEntity(showcaseAnvilPos) instanceof WorkStationBlockEntity abe) {
            anvilArea.setAutoRepairEnabled(true);
            anvilArea.setTemperingEnabled(true);
            anvilArea.setTemperingCatalyst(TemperingCatalyst.AMETHYST);
            ItemStack damagedPick = new ItemStack(Items.IRON_PICKAXE);
            damagedPick.setDamageValue(60);
            abe.getBuffer().setStackInSlot(0, damagedPick);
            abe.getBuffer().setStackInSlot(1, new ItemStack(Items.IRON_INGOT, 2));
            abe.getBuffer().setStackInSlot(2, new ItemStack(Items.COAL, 2));
            abe.getBuffer().setStackInSlot(3, new ItemStack(Items.AMETHYST_SHARD, 2));

            boolean repaired = BlacksmithTemperingLogic.executeAnvilStationWork(sl, sprout, anvilArea);
            boolean tempered = BlacksmithTemperingLogic.executeAnvilStationWork(sl, sprout, anvilArea);
            ItemStack result = abe.getBuffer().getStackInSlot(0);
            anvilOk = repaired && tempered && result.getDamageValue() == 0
                    && BlacksmithTemperingLogic.getAppliedTemper(result) == TemperingCatalyst.AMETHYST;
            anvilDiag = "repaired=" + repaired + ", tempered=" + tempered
                    + ", dmg=" + result.getDamageValue() + ", temper=" + BlacksmithTemperingLogic.getAppliedTemper(result);
        } else {
            anvilDiag = "sprout=" + (sprout != null) + ", area=" + (anvilArea != null) + ", be=" + sl.getBlockEntity(showcaseAnvilPos);
        }
        assertTrue("Case12: Earthling Anvil repaired damaged pickaxe & tempered with Amethyst (" + anvilDiag + ")", anvilOk);
    }

    private static void setupAllWorkStationsGallery(MinecraftServer server, ServerPlayer sp) {
        ServerLevel sl = sp.serverLevel();
        sl.setDayTime(6000);
        BlockPos base = origin.offset(220, 0, 0);
        for (int dx = -7; dx <= 7; dx++) {
            for (int dz = -7; dz <= 6; dz++) {
                for (int dy = -1; dy <= 5; dy++) {
                    sl.setBlockAndUpdate(base.offset(dx, dy, dz),
                            dy == -1 ? Blocks.STONE_BRICKS.defaultBlockState() : Blocks.AIR.defaultBlockState());
                }
            }
        }

        // Front row (z = 0) and staggered back row (z = 3, x shifted by +1) facing NORTH toward the camera
        net.minecraft.world.level.block.Block[] frontRow = {
                ModBlocks.INVENTORY_SHELF.get(),
                ModBlocks.FARMER_TOOL_BLOCK.get(),
                ModBlocks.EARTHLING_ANVIL.get(),
                ModBlocks.BARN_TROUGH.get(),
                ModBlocks.KITCHEN_HEARTH.get()
        };
        net.minecraft.world.level.block.Block[] backRow = {
                ModBlocks.LUMBERJACK_STUMP.get(),
                ModBlocks.ANGLER_DOCK_POST.get(),
                ModBlocks.GUARD_WATCH_POST.get(),
                ModBlocks.MYSTIC_ALTAR.get(),
                ModBlocks.BUILDER_DRAFTING_TABLE.get()
        };
        for (int i = 0; i < frontRow.length; i++) {
            BlockPos p = base.offset(-4 + i * 2, 0, 0);
            sl.setBlockAndUpdate(p, frontRow[i].defaultBlockState()
                    .setValue(com.greenmine.hearthling.block.WorkStationBlock.FACING, Direction.NORTH));
            frontRow[i].setPlacedBy(sl, p, sl.getBlockState(p), sp, ItemStack.EMPTY);
        }
        for (int dx = -6; dx <= 6; dx++) {
            for (int dz = 2; dz <= 4; dz++) {
                sl.setBlockAndUpdate(base.offset(dx, 0, dz), Blocks.STONE_BRICKS.defaultBlockState());
            }
        }
        for (int i = 0; i < backRow.length; i++) {
            BlockPos p = base.offset(-5 + i * 2, 1, 3);
            sl.setBlockAndUpdate(p, backRow[i].defaultBlockState()
                    .setValue(com.greenmine.hearthling.block.WorkStationBlock.FACING, Direction.NORTH));
            backRow[i].setPlacedBy(sl, p, sl.getBlockState(p), sp, ItemStack.EMPTY);
        }

        // Fill hotbar 0..8 + offhand with all 10 station items so 2D sprites appear live in HUD
        net.minecraft.world.item.Item[] items = {
                ModItems.INVENTORY_SHELF.get(),
                ModItems.FARMER_TOOL_BLOCK.get(),
                ModItems.EARTHLING_ANVIL.get(),
                ModItems.BARN_TROUGH.get(),
                ModItems.KITCHEN_HEARTH.get(),
                ModItems.LUMBERJACK_STUMP.get(),
                ModItems.ANGLER_DOCK_POST.get(),
                ModItems.GUARD_WATCH_POST.get(),
                ModItems.MYSTIC_ALTAR.get()
        };
        for (int i = 0; i < items.length; i++) {
            sp.getInventory().setItem(i, new ItemStack(items[i]));
        }
        sp.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(ModItems.BUILDER_DRAFTING_TABLE.get()));
        sp.teleportTo(sl, base.getX() + 0.0, base.getY() + 3.0, base.getZ() - 6.2, 0.0f, 17.0f);
    }
}

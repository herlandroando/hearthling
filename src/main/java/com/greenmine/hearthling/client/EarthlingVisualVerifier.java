package com.greenmine.hearthling.client;

import com.greenmine.hearthling.client.gui.EarthlingScreen;
import com.greenmine.hearthling.earthling.mobility.GolemLiftMode;
import com.greenmine.hearthling.earthling.task.EarthlingTaskMode;
import com.greenmine.hearthling.earthling.task.TaskSettings;
import com.greenmine.hearthling.entity.EarthlingEntity;
import com.greenmine.hearthling.network.S2CEarthlingPingPacket;
import com.greenmine.hearthling.registry.ModBlocks;
import com.greenmine.hearthling.registry.ModEntities;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/**
 * Automated in-game visual & functional verification harness active ONLY when -Dhearthling.visualVerify=true.
 * Captures screenshots of the Earthling, updated GUI, Harvest Filter overlay, Golem Lift poses,
 * live autonomous Target Vein mining with Harvest Filter voiding, and Remote GUI access from >100 blocks away.
 */
public final class EarthlingVisualVerifier {
    private static final Logger LOGGER = LoggerFactory.getLogger("AstralVisualVerify");
    private static final boolean ENABLED = Boolean.getBoolean("hearthling.visualVerify");
    private static int tick = 0;
    private static int entityId = -1;
    private static BlockPos stageOrigin = null;
    private static BlockPos chestPos = null;

    private EarthlingVisualVerifier() {}

    public static void onClientTick(Minecraft mc) {
        if (!ENABLED || mc.player == null || mc.level == null) return;
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null) return;

        tick++;

        if (tick == 40) {
            server.execute(() -> setupStage(server, mc.player.getUUID()));
        } else if (tick == 58) {
            Screenshot.grab(mc.gameDirectory, "ss_verify_01_front.png", mc.getMainRenderTarget(), m -> {});
        } else if (tick == 62) {
            server.execute(() -> rotateForSideView(server));
        } else if (tick == 70) {
            Screenshot.grab(mc.gameDirectory, "ss_verify_02_side_3q.png", mc.getMainRenderTarget(), m -> {});
        } else if (tick == 74) {
            server.execute(() -> moveCloserForBust(server, mc.player.getUUID()));
        } else if (tick == 82) {
            Screenshot.grab(mc.gameDirectory, "ss_verify_02b_closeup.png", mc.getMainRenderTarget(), m -> {});
        } else if (tick == 86) {
            server.execute(() -> openGui(server, mc.player.getUUID()));
        } else if (tick == 98) {
            Screenshot.grab(mc.gameDirectory, "ss_verify_03_gui.png", mc.getMainRenderTarget(), m -> {});
        } else if (tick == 118) {
            mc.setScreen(null);
        } else if (tick == 138) {
            server.execute(() -> poseVineGrapple(server, mc.player.getUUID()));
        } else if (tick == 150) {
            Screenshot.grab(mc.gameDirectory, "ss_verify_04_vine_grapple.png", mc.getMainRenderTarget(), m -> {});
        } else if (tick == 154) {
            server.execute(() -> poseEarthenPillar(server, mc.player.getUUID()));
        } else if (tick == 164) {
            Screenshot.grab(mc.gameDirectory, "ss_verify_05_earthen_pillar.png", mc.getMainRenderTarget(), m -> {});
        } else if (tick == 168) {
            server.execute(() -> poseSpringBounce(server, mc.player.getUUID()));
        } else if (tick == 176) {
            Screenshot.grab(mc.gameDirectory, "ss_verify_06_spring_bounce.png", mc.getMainRenderTarget(), m -> {});
        } else if (tick == 182) {
            server.execute(() -> startLiveMiningTest(server, mc.player.getUUID()));
        } else if (tick == 322) {
            server.execute(() -> logLiveMiningResult(server));
            Screenshot.grab(mc.gameDirectory, "ss_verify_07_live_mining.png", mc.getMainRenderTarget(), m -> {});
        } else if (tick == 328) {
            server.execute(() -> openRemoteGuiFarAway(server, mc.player.getUUID()));
        } else if (tick == 342) {
            Screenshot.grab(mc.gameDirectory, "ss_verify_08_remote_gui.png", mc.getMainRenderTarget(), m -> {});
            mc.setScreen(null);
        } else if (tick == 346) {
            server.execute(() -> startWaterMiningTest(server, mc.player.getUUID()));
        } else if (tick == 462) {
            server.execute(() -> logWaterMiningResult(server));
            Screenshot.grab(mc.gameDirectory, "ss_verify_09_water_mining.png", mc.getMainRenderTarget(), m -> {});
        } else if (tick == 466) {
            server.execute(() -> startChestFallbackTest(server, mc.player.getUUID()));
        } else if (tick == 562) {
            server.execute(() -> logChestFallbackResult(server));
            Screenshot.grab(mc.gameDirectory, "ss_verify_10_chest_fallback.png", mc.getMainRenderTarget(), m -> {});
        } else if (tick == 566) {
            server.execute(() -> startPingOnScreenTest(server, mc.player.getUUID()));
        } else if (tick == 584) {
            Screenshot.grab(mc.gameDirectory, "ss_verify_11_ping_onscreen.png", mc.getMainRenderTarget(), m -> {});
        } else if (tick == 588) {
            server.execute(() -> rotateAwayForOffscreenPing(server, mc.player.getUUID()));
        } else if (tick == 602) {
            Screenshot.grab(mc.gameDirectory, "ss_verify_12_ping_offscreen.png", mc.getMainRenderTarget(), m -> {});
        } else if (tick == 606) {
            server.execute(() -> startCorridorTest(server, mc.player.getUUID()));
        } else if (tick == 846) {
            server.execute(() -> logCorridorResult(server));
            Screenshot.grab(mc.gameDirectory, "ss_verify_13_corridor.png", mc.getMainRenderTarget(), m -> {});
        } else if (tick == 850) {
            server.execute(() -> startQuarryBoxTest(server, mc.player.getUUID()));
        } else if (tick == 1130) {
            server.execute(() -> logQuarryBoxResult(server));
            Screenshot.grab(mc.gameDirectory, "ss_verify_14_quarry_box.png", mc.getMainRenderTarget(), m -> {});
        } else if (tick == 1134) {
            server.execute(() -> startBuildDirtFarmTest(server, mc.player.getUUID()));
        } else if (tick == 1360) {
            server.execute(() -> logBuildDirtFarmResult(server));
            Screenshot.grab(mc.gameDirectory, "ss_verify_15_build_dirt.png", mc.getMainRenderTarget(), m -> {});
        } else if (tick == 1366) {
            server.execute(() -> startEnclosedOreTest(server, mc.player.getUUID()));
        } else if (tick == 1566) {
            server.execute(() -> logEnclosedOreResult(server));
            Screenshot.grab(mc.gameDirectory, "ss_verify_16_enclosed_ore.png", mc.getMainRenderTarget(), m -> {});
        } else if (tick == 1570) {
            server.execute(() -> startHighCeilingOreTest(server, mc.player.getUUID()));
        } else if (tick == 1770) {
            server.execute(() -> logHighCeilingOreResult(server));
            Screenshot.grab(mc.gameDirectory, "ss_verify_17_high_ceiling_grapple.png", mc.getMainRenderTarget(), m -> {});
        } else if (tick == 1774) {
            server.execute(() -> startStairUp3WideTest(server, mc.player.getUUID()));
        } else if (tick == 2194) {
            server.execute(() -> logStairUp3WideResult(server));
            Screenshot.grab(mc.gameDirectory, "ss_verify_18_stair_up_3wide.png", mc.getMainRenderTarget(), m -> {});
        } else if (tick == 2198) {
            server.execute(() -> startHighBuildTowerTest(server, mc.player.getUUID()));
        } else if (tick == 2518) {
            server.execute(() -> logHighBuildTowerResult(server));
            Screenshot.grab(mc.gameDirectory, "ss_verify_19_high_build_tower.png", mc.getMainRenderTarget(), m -> {});
        } else if (tick == 2526) {
            mc.stop();
        }
    }

    private static void setupStage(MinecraftServer server, java.util.UUID playerUuid) {
        ServerPlayer player = server.getPlayerList().getPlayer(playerUuid);
        if (player == null) return;
        ServerLevel level = player.serverLevel();

        for (EarthlingEntity e : level.getEntitiesOfClass(EarthlingEntity.class, player.getBoundingBox().inflate(128))) {
            e.discard();
        }

        stageOrigin = new BlockPos(0, 120, 0);
        for (int dx = -5; dx <= 5; dx++) {
            for (int dz = -3; dz <= 8; dz++) {
                for (int dy = -1; dy <= 6; dy++) {
                    BlockPos p = stageOrigin.offset(dx, dy, dz);
                    if (dy == -1) {
                        level.setBlockAndUpdate(p, (Math.abs(dx + dz) % 3 == 0) ? Blocks.MOSS_BLOCK.defaultBlockState() : Blocks.STONE.defaultBlockState());
                    } else if (dy == 6 || Math.abs(dx) == 5 || dz == 8) {
                        level.setBlockAndUpdate(p, (Math.abs(dx * 2 + dy) % 4 == 0) ? Blocks.MOSSY_COBBLESTONE.defaultBlockState() : Blocks.STONE.defaultBlockState());
                    } else {
                        level.setBlockAndUpdate(p, Blocks.AIR.defaultBlockState());
                    }
                }
            }
        }
        level.setBlockAndUpdate(stageOrigin.offset(-2, 0, 4), Blocks.LANTERN.defaultBlockState());
        level.setBlockAndUpdate(stageOrigin.offset(2, 0, 4), Blocks.LANTERN.defaultBlockState());
        level.setBlockAndUpdate(stageOrigin.offset(0, 5, 3), Blocks.DIAMOND_ORE.defaultBlockState());
        level.setBlockAndUpdate(stageOrigin.offset(1, 5, 3), Blocks.EMERALD_ORE.defaultBlockState());
        level.setBlockAndUpdate(stageOrigin.offset(-1, 5, 3), Blocks.AMETHYST_CLUSTER.defaultBlockState());

        // Linked chest for filter + mining verification
        chestPos = stageOrigin.offset(-3, 0, 2);
        level.setBlockAndUpdate(chestPos, Blocks.CHEST.defaultBlockState());

        player.teleportTo(level, 0.5, 120.0, -0.35, 0.0F, 4.0F);
        player.setYHeadRot(0.0F);

        EarthlingEntity e = ModEntities.EARTHLING.get().create(level);
        if (e != null) {
            e.setOwnerUuid(player.getUUID());
            e.getEarthlingInventory().getHandler().setStackInSlot(0, new ItemStack(Items.IRON_PICKAXE));
            e.syncHeldTool();
            e.setLinkedChest(chestPos, level.dimension().location().toString());
            TaskSettings s = e.getTaskSettings();
            s.setMode(EarthlingTaskMode.MINE);
            s.setMineMode(TaskSettings.MineMode.TARGET_VEIN);
            s.setTargetVeinBlockId("minecraft:iron_ore");
            s.setHarvestFilterEnabled(true);
            s.setHarvestFilterRules(List.of("block:minecraft:iron_ore", "block:minecraft:deepslate_iron_ore"));
            e.applyTaskSettings(s);

            e.moveTo(0.5, 120.0, 2.3, 180.0F, 0.0F);
            e.setYBodyRot(180.0F);
            e.setYHeadRot(180.0F);
            e.setNoAi(true);
            level.addFreshEntity(e);
            entityId = e.getId();
        }
    }

    private static void rotateForSideView(MinecraftServer server) {
        ServerLevel level = server.overworld();
        if (level.getEntity(entityId) instanceof EarthlingEntity e) {
            e.setYRot(135.0F);
            e.setYBodyRot(135.0F);
            e.setYHeadRot(135.0F);
        }
    }

    private static void moveCloserForBust(MinecraftServer server, java.util.UUID playerUuid) {
        ServerPlayer player = server.getPlayerList().getPlayer(playerUuid);
        if (player == null) return;
        player.teleportTo(player.serverLevel(), 0.5, 120.0, 1.15, 0.0F, 8.0F);
        if (player.level().getEntity(entityId) instanceof EarthlingEntity e) {
            e.setYRot(168.0F);
            e.setYBodyRot(168.0F);
            e.setYHeadRot(168.0F);
        }
    }

    private static void openGui(MinecraftServer server, java.util.UUID playerUuid) {
        ServerPlayer player = server.getPlayerList().getPlayer(playerUuid);
        if (player == null) return;
        if (player.level().getEntity(entityId) instanceof EarthlingEntity e) {
            e.setYRot(180.0F);
            e.setYBodyRot(180.0F);
            e.setYHeadRot(180.0F);
            e.openGuiFor(player);
        }
    }

    private static void poseVineGrapple(MinecraftServer server, java.util.UUID playerUuid) {
        ServerPlayer player = server.getPlayerList().getPlayer(playerUuid);
        if (player == null || stageOrigin == null) return;
        player.teleportTo(player.serverLevel(), 0.5, 120.5, -0.5, 0.0F, -18.0F);
        if (player.level().getEntity(entityId) instanceof EarthlingEntity e) {
            e.setNoGravity(true);
            e.moveTo(0.5, 123.1, 3.0, 165.0F, -25.0F);
            e.setYBodyRot(165.0F);
            e.setYHeadRot(165.0F);
            e.setLiftMode(GolemLiftMode.VINE_GRAPPLE_HOLD);
            e.setGrappleVisual(true, new Vec3(0.5, 125.05, 3.5));
        }
    }

    private static void poseEarthenPillar(MinecraftServer server, java.util.UUID playerUuid) {
        ServerPlayer player = server.getPlayerList().getPlayer(playerUuid);
        if (player == null || stageOrigin == null) return;
        ServerLevel level = player.serverLevel();
        player.teleportTo(level, 0.5, 120.2, -0.3, 0.0F, -5.0F);
        BlockPos base = stageOrigin.offset(0, 0, 3);
        level.setBlockAndUpdate(base, ModBlocks.EARTHEN_PILLAR.get().defaultBlockState());
        level.setBlockAndUpdate(base.above(), ModBlocks.EARTHEN_PILLAR.get().defaultBlockState());
        if (level.getEntity(entityId) instanceof EarthlingEntity e) {
            e.setNoGravity(false);
            e.setGrappleVisual(false, Vec3.ZERO);
            e.setLiftMode(GolemLiftMode.PILLAR_HOP);
            e.moveTo(0.5, 122.02, 3.5, 180.0F, 0.0F);
            e.setYBodyRot(180.0F);
            e.setYHeadRot(180.0F);
        }
    }

    private static void poseSpringBounce(MinecraftServer server, java.util.UUID playerUuid) {
        ServerPlayer player = server.getPlayerList().getPlayer(playerUuid);
        if (player == null || stageOrigin == null) return;
        ServerLevel level = player.serverLevel();
        BlockPos base = stageOrigin.offset(0, 0, 3);
        level.setBlockAndUpdate(base, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(base.above(), Blocks.AIR.defaultBlockState());
        player.teleportTo(level, 0.5, 120.2, -0.3, 0.0F, -12.0F);
        if (level.getEntity(entityId) instanceof EarthlingEntity e) {
            e.setNoGravity(true);
            e.setLiftMode(GolemLiftMode.SPRING_BOUNCE);
            e.moveTo(0.5, 122.4, 2.8, 175.0F, 0.0F);
            e.setYBodyRot(175.0F);
            e.setYHeadRot(175.0F);
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.END_ROD, 0.5, 121.8, 2.8, 14, 0.3, 0.5, 0.3, 0.04);
        }
    }

    private static void startLiveMiningTest(MinecraftServer server, java.util.UUID playerUuid) {
        ServerPlayer player = server.getPlayerList().getPlayer(playerUuid);
        if (player == null || stageOrigin == null) return;
        ServerLevel level = player.serverLevel();

        // Vein 1: buried behind a 1-block stone wall at z=4 (x=1)
        level.setBlockAndUpdate(stageOrigin.offset(1, 0, 4), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(stageOrigin.offset(1, 1, 4), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(stageOrigin.offset(1, 0, 5), Blocks.IRON_ORE.defaultBlockState());
        level.setBlockAndUpdate(stageOrigin.offset(1, 1, 5), Blocks.DEEPSLATE_IRON_ORE.defaultBlockState());

        // Vein 2: separate iron vein across the room at x=-2, z=6
        level.setBlockAndUpdate(stageOrigin.offset(-2, 0, 6), Blocks.IRON_ORE.defaultBlockState());
        level.setBlockAndUpdate(stageOrigin.offset(-2, 1, 6), Blocks.IRON_ORE.defaultBlockState());

        player.teleportTo(level, 0.5, 120.0, -1.5, 0.0F, 10.0F);

        if (level.getEntity(entityId) instanceof EarthlingEntity e) {
            e.setNoGravity(false);
            e.setGrappleVisual(false, Vec3.ZERO);
            e.setLiftMode(GolemLiftMode.NONE);
            e.setNoAi(false);
            e.moveTo(0.5, 120.0, 2.0, 0.0F, 0.0F);
            e.setWorkOrigin(stageOrigin.offset(1, 0, 5));

            TaskSettings s = e.getTaskSettings();
            s.setMode(EarthlingTaskMode.MINE);
            s.setMineMode(TaskSettings.MineMode.TARGET_VEIN);
            s.setTargetVeinBlockId("minecraft:iron_ore");
            s.setMineRadius(14);
            s.setHarvestFilterEnabled(true);
            s.setHarvestFilterRules(List.of("block:minecraft:iron_ore", "block:minecraft:deepslate_iron_ore"));
            s.setTaskRunning(true);
            e.applyTaskSettings(s);
        }
    }

    private static void logLiveMiningResult(MinecraftServer server) {
        ServerLevel level = server.overworld();
        if (stageOrigin == null || chestPos == null) return;
        int rawIronCount = 0;
        int cobbleCount = 0;
        if (level.getBlockEntity(chestPos) instanceof ChestBlockEntity cbe) {
            for (int i = 0; i < cbe.getContainerSize(); i++) {
                ItemStack st = cbe.getItem(i);
                if (st.is(Items.RAW_IRON)) rawIronCount += st.getCount();
                if (st.is(Items.COBBLESTONE)) cobbleCount += st.getCount();
            }
        }
        int looseCobble = 0;
        for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, new AABB(stageOrigin).inflate(16))) {
            if (item.getItem().is(Items.COBBLESTONE)) looseCobble += item.getItem().getCount();
        }
        EarthlingEntity e = level.getEntity(entityId) instanceof EarthlingEntity ent ? ent : null;
        LOGGER.info("VISUAL_VERIFY_LIVE_MINING: rawIronInChest={}, cobbleInChest={}, looseCobble={}, taskRunning={}, workState={}, liftMode={}, pos={}",
                rawIronCount, cobbleCount, looseCobble,
                e != null && e.getTaskSettings().isTaskRunning(),
                e != null ? e.getWorkState() : null,
                e != null ? e.getLiftMode() : null,
                e != null ? e.blockPosition() : null);
    }

    private static void openRemoteGuiFarAway(MinecraftServer server, java.util.UUID playerUuid) {
        ServerPlayer player = server.getPlayerList().getPlayer(playerUuid);
        if (player == null || stageOrigin == null) return;
        ServerLevel level = player.serverLevel();
        // Move player 200 blocks away (outside client entity tracking range!)
        BlockPos far = stageOrigin.offset(200, 0, 0);
        level.setBlockAndUpdate(far.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(far, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(far.above(), Blocks.AIR.defaultBlockState());
        player.teleportTo(level, far.getX() + 0.5, far.getY(), far.getZ() + 0.5, 0.0F, 0.0F);
        if (level.getEntity(entityId) instanceof EarthlingEntity e) {
            e.setNoAi(true);
            e.openGuiFor(player);
            LOGGER.info("VISUAL_VERIFY_REMOTE_GUI: opened from 200 blocks away, playerOpenMenu={}",
                    player.containerMenu != null && player.containerMenu.stillValid(player));
        }
    }

    private static void startWaterMiningTest(MinecraftServer server, java.util.UUID playerUuid) {
        ServerPlayer player = server.getPlayerList().getPlayer(playerUuid);
        if (player == null || stageOrigin == null) return;
        ServerLevel level = player.serverLevel();

        // Build a water basin at stageOrigin.offset(0, 0, 2..6) with underwater iron ore
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = 2; dz <= 6; dz++) {
                level.setBlockAndUpdate(stageOrigin.offset(dx, -1, dz), Blocks.STONE.defaultBlockState());
                level.setBlockAndUpdate(stageOrigin.offset(dx, 0, dz), Blocks.WATER.defaultBlockState());
                level.setBlockAndUpdate(stageOrigin.offset(dx, 1, dz), Blocks.AIR.defaultBlockState());
            }
        }
        level.setBlockAndUpdate(stageOrigin.offset(0, 0, 5), Blocks.IRON_ORE.defaultBlockState());

        player.teleportTo(level, 0.5, 121.0, -0.8, 0.0F, 12.0F);
        if (level.getEntity(entityId) instanceof EarthlingEntity e) {
            e.setNoAi(false);
            e.setNoGravity(false);
            e.setGrappleVisual(false, Vec3.ZERO);
            e.setLiftMode(GolemLiftMode.NONE);
            // Clear all non-pickaxe slots to guarantee Earthling has ZERO blocks
            for (int i = 1; i < 12; i++) {
                e.getEarthlingInventory().getHandler().setStackInSlot(i, ItemStack.EMPTY);
            }
            e.moveTo(0.5, 120.0, 2.2, 0.0F, 0.0F);
            e.setWorkOrigin(stageOrigin.offset(0, 0, 5));

            TaskSettings s = e.getTaskSettings();
            s.setMode(EarthlingTaskMode.MINE);
            s.setMineMode(TaskSettings.MineMode.TARGET_VEIN);
            s.setTargetVeinBlockId("minecraft:iron_ore");
            s.setMineRadius(10);
            s.setHarvestFilterEnabled(false);
            s.setTaskRunning(true);
            e.applyTaskSettings(s);
        }
    }

    private static void logWaterMiningResult(MinecraftServer server) {
        ServerLevel level = server.overworld();
        if (stageOrigin == null) return;
        boolean oreMined = level.getBlockState(stageOrigin.offset(0, 0, 5)).isAir()
                || !level.getBlockState(stageOrigin.offset(0, 0, 5)).is(Blocks.IRON_ORE);
        EarthlingEntity e = level.getEntity(entityId) instanceof EarthlingEntity ent ? ent : null;
        LOGGER.info("VISUAL_VERIFY_WATER_MINING: oreMined={}, workState={}, pos={}",
                oreMined,
                e != null ? e.getWorkState() : null,
                e != null ? e.blockPosition() : null);
    }

    private static void startChestFallbackTest(MinecraftServer server, java.util.UUID playerUuid) {
        ServerPlayer player = server.getPlayerList().getPlayer(playerUuid);
        if (player == null || stageOrigin == null || chestPos == null) return;
        ServerLevel level = player.serverLevel();

        // Restore dry floor, then create a 2-block gap along +Z to bridge with Make a Way
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = 2; dz <= 6; dz++) {
                level.setBlockAndUpdate(stageOrigin.offset(dx, 0, dz), Blocks.AIR.defaultBlockState());
                level.setBlockAndUpdate(stageOrigin.offset(dx, 1, dz), Blocks.AIR.defaultBlockState());
                level.setBlockAndUpdate(stageOrigin.offset(dx, -1, dz), (dz == 3 || dz == 4)
                        ? Blocks.AIR.defaultBlockState()
                        : Blocks.STONE.defaultBlockState());
            }
        }
        if (level.getBlockEntity(chestPos) instanceof ChestBlockEntity cbe) {
            cbe.setItem(0, new ItemStack(Blocks.COBBLESTONE, 16));
            cbe.setChanged();
        }

        player.teleportTo(level, 0.5, 121.0, -0.8, 0.0F, 12.0F);
        if (level.getEntity(entityId) instanceof EarthlingEntity e) {
            e.setNoAi(false);
            for (int i = 1; i < 12; i++) {
                e.getEarthlingInventory().getHandler().setStackInSlot(i, ItemStack.EMPTY);
            }
            e.moveTo(0.5, 120.0, 2.0, 0.0F, 0.0F);
            e.setWorkOrigin(stageOrigin.offset(0, 0, 2));
            e.setWorkDirection(Direction.SOUTH);

            TaskSettings s = e.getTaskSettings();
            s.setMode(EarthlingTaskMode.MAKE_WAY);
            s.setWayMode(TaskSettings.WayMode.CORRIDOR);
            s.setWayWidth(1);
            s.setWayHeight(2);
            s.setWayLength(4);
            s.setPlaceTorches(false);
            s.setTaskRunning(true);
            e.applyTaskSettings(s);
        }
    }

    private static void logChestFallbackResult(MinecraftServer server) {
        ServerLevel level = server.overworld();
        if (stageOrigin == null) return;
        boolean bridged1 = !level.getBlockState(stageOrigin.offset(0, -1, 3)).isAir();
        boolean bridged2 = !level.getBlockState(stageOrigin.offset(0, -1, 4)).isAir();
        EarthlingEntity e = level.getEntity(entityId) instanceof EarthlingEntity ent ? ent : null;
        LOGGER.info("VISUAL_VERIFY_CHEST_FALLBACK: bridged1={}, bridged2={}, workState={}",
                bridged1, bridged2, e != null ? e.getWorkState() : null);
    }

    private static void startPingOnScreenTest(MinecraftServer server, java.util.UUID playerUuid) {
        ServerPlayer player = server.getPlayerList().getPlayer(playerUuid);
        if (player == null || stageOrigin == null) return;
        ServerLevel level = player.serverLevel();
        player.teleportTo(level, 0.5, 120.5, -1.5, 0.0F, 5.0F);
        if (level.getEntity(entityId) instanceof EarthlingEntity e) {
            e.setNoAi(true);
            e.moveTo(0.5, 120.0, 5.5, 180.0F, 0.0F);
            PacketDistributor.sendToPlayer(
                    player,
                    new S2CEarthlingPingPacket(e.getId(), "Earthling", e.getX(), e.getY(), e.getZ(), 200)
            );
        }
    }

    private static void rotateAwayForOffscreenPing(MinecraftServer server, java.util.UUID playerUuid) {
        ServerPlayer player = server.getPlayerList().getPlayer(playerUuid);
        if (player == null) return;
        // Turn player 135 degrees away so the pinged Earthling is behind/off-screen to the left/right
        player.teleportTo(player.serverLevel(), 0.5, 120.5, -1.5, 135.0F, 5.0F);
    }

    private static void startCorridorTest(MinecraftServer server, java.util.UUID playerUuid) {
        ServerPlayer player = server.getPlayerList().getPlayer(playerUuid);
        if (player == null || stageOrigin == null) return;
        ServerLevel level = player.serverLevel();

        // Build solid 3x5x12 stone mass ahead at dz=4..15 with solid floor at dz=1..3
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = 1; dz <= 15; dz++) {
                level.setBlockAndUpdate(stageOrigin.offset(dx, -1, dz), Blocks.STONE.defaultBlockState());
                for (int dy = 0; dy <= 3; dy++) {
                    level.setBlockAndUpdate(stageOrigin.offset(dx, dy, dz),
                            dz >= 4 ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState());
                }
            }
        }

        player.teleportTo(level, 0.5, 120.6, 1.5, 0.0F, 6.0F);
        if (level.getEntity(entityId) instanceof EarthlingEntity e) {
            e.setNoAi(false);
            e.setNoGravity(false);
            e.setGrappleVisual(false, Vec3.ZERO);
            e.setLiftMode(GolemLiftMode.NONE);
            e.getEarthlingInventory().getHandler().setStackInSlot(0, new ItemStack(Items.DIAMOND_PICKAXE));
            e.syncHeldTool();
            e.moveTo(0.5, 120.0, 2.5, 0.0F, 0.0F);
            e.setWorkOrigin(stageOrigin.offset(0, 0, 4));
            e.setWorkDirection(Direction.SOUTH);

            TaskSettings s = e.getTaskSettings();
            s.setMode(EarthlingTaskMode.MAKE_WAY);
            s.setWayMode(TaskSettings.WayMode.CORRIDOR);
            s.setWayWidth(1);
            s.setWayHeight(3);
            s.setWayLength(10);
            s.setPlaceTorches(false);
            s.setHarvestFilterEnabled(false);
            s.setTaskRunning(true);
            e.applyTaskSettings(s);
        }
    }

    private static void logCorridorResult(MinecraftServer server) {
        ServerLevel level = server.overworld();
        if (stageOrigin == null) return;
        int carved = 0;
        for (int dz = 4; dz < 14; dz++) {
            for (int dy = 0; dy < 3; dy++) {
                if (level.getBlockState(stageOrigin.offset(0, dy, dz)).isAir()) {
                    carved++;
                }
            }
        }
        EarthlingEntity e = level.getEntity(entityId) instanceof EarthlingEntity ent ? ent : null;
        LOGGER.info("VISUAL_VERIFY_CORRIDOR: carved={}/30, earthlingPos={}, liftMode={}, workState={}",
                carved,
                e != null ? e.blockPosition() : null,
                e != null ? e.getLiftMode() : null,
                e != null ? e.getWorkState() : null);
    }

    private static void startQuarryBoxTest(MinecraftServer server, java.util.UUID playerUuid) {
        ServerPlayer player = server.getPlayerList().getPlayer(playerUuid);
        if (player == null || stageOrigin == null) return;
        ServerLevel level = player.serverLevel();

        BlockPos qBase = stageOrigin.offset(30, 0, 0);
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -2; dz <= 6; dz++) {
                level.setBlockAndUpdate(qBase.offset(dx, -1, dz), Blocks.STONE.defaultBlockState());
                for (int dy = 0; dy <= 3; dy++) {
                    boolean inQuarry = dx >= -2 && dx <= 2 && dz >= 1 && dz <= 4 && dy >= 0 && dy <= 1;
                    if (inQuarry) {
                        level.setBlockAndUpdate(qBase.offset(dx, dy, dz),
                                ((dx + dz + dy) % 2 == 0) ? Blocks.COBBLESTONE.defaultBlockState() : Blocks.STONE.defaultBlockState());
                    } else {
                        level.setBlockAndUpdate(qBase.offset(dx, dy, dz), Blocks.AIR.defaultBlockState());
                    }
                }
            }
        }

        player.teleportTo(level, qBase.getX() + 0.5, qBase.getY() + 2.5, qBase.getZ() - 1.8, 0.0F, 26.0F);
        if (level.getEntity(entityId) instanceof EarthlingEntity e) {
            e.setNoAi(false);
            e.setNoGravity(false);
            e.setGrappleVisual(false, Vec3.ZERO);
            e.setLiftMode(GolemLiftMode.NONE);
            e.getEarthlingInventory().getHandler().setStackInSlot(0, new ItemStack(Items.NETHERITE_PICKAXE));
            e.syncHeldTool();
            e.moveTo(qBase.getX() + 0.5, qBase.getY(), qBase.getZ() + 0.5, 0.0F, 0.0F);
            e.setWorkOrigin(qBase.offset(0, 0, 1));
            e.setWorkDirection(Direction.SOUTH);

            TaskSettings s = e.getTaskSettings();
            s.setMode(EarthlingTaskMode.MINE);
            s.setMineMode(TaskSettings.MineMode.QUARRY_BOX);
            s.setQuarryWidth(5);
            s.setQuarryHeight(2);
            s.setQuarryDepth(4);
            s.setDropIfNoChest(true);
            s.setHarvestFilterEnabled(false);
            s.setTaskRunning(true);
            e.applyTaskSettings(s);
        }
    }

    private static void logQuarryBoxResult(MinecraftServer server) {
        ServerLevel level = server.overworld();
        if (stageOrigin == null) return;
        BlockPos qBase = stageOrigin.offset(30, 0, 0);
        int cleared = 0;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = 1; dz <= 4; dz++) {
                for (int dy = 0; dy <= 1; dy++) {
                    if (level.getBlockState(qBase.offset(dx, dy, dz)).isAir()) {
                        cleared++;
                    }
                }
            }
        }
        EarthlingEntity e = level.getEntity(entityId) instanceof EarthlingEntity ent ? ent : null;
        LOGGER.info("VISUAL_VERIFY_QUARRY_BOX: cleared={}/40, workState={}, taskRunning={}, pos={}",
                cleared,
                e != null ? e.getWorkState() : null,
                e != null && e.getTaskSettings().isTaskRunning(),
                e != null ? e.blockPosition() : null);
    }

    private static void startBuildDirtFarmTest(MinecraftServer server, java.util.UUID playerUuid) {
        ServerPlayer player = server.getPlayerList().getPlayer(playerUuid);
        if (player == null || stageOrigin == null) return;
        ServerLevel level = player.serverLevel();

        BlockPos bBase = stageOrigin.offset(60, 0, 0);
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -2; dz <= 6; dz++) {
                level.setBlockAndUpdate(bBase.offset(dx, -1, dz), Blocks.STONE.defaultBlockState());
                for (int dy = 0; dy <= 3; dy++) {
                    level.setBlockAndUpdate(bBase.offset(dx, dy, dz), Blocks.AIR.defaultBlockState());
                }
            }
        }

        player.teleportTo(level, bBase.getX() + 0.5, bBase.getY() + 2.8, bBase.getZ() - 1.8, 0.0F, 30.0F);
        if (level.getEntity(entityId) instanceof EarthlingEntity e) {
            e.setNoAi(false);
            e.setNoGravity(false);
            e.setGrappleVisual(false, Vec3.ZERO);
            e.setLiftMode(GolemLiftMode.NONE);
            // Put both Cobblestone (slot 1) and Dirt (slot 2) to prove Dirt override strictly wins over Cobblestone
            e.getEarthlingInventory().getHandler().setStackInSlot(1, new ItemStack(Blocks.COBBLESTONE, 64));
            e.getEarthlingInventory().getHandler().setStackInSlot(2, new ItemStack(Blocks.DIRT, 64));
            e.moveTo(bBase.getX() + 0.5, bBase.getY(), bBase.getZ() + 0.2, 0.0F, 0.0F);
            e.setWorkOrigin(bBase.offset(0, 0, 1));
            e.setWorkDirection(Direction.SOUTH);

            TaskSettings s = e.getTaskSettings();
            s.setMode(EarthlingTaskMode.BUILD);
            s.setBuildingPreset(TaskSettings.BuildingPreset.CUSTOM_ROOM);
            s.setBuildWidth(4);
            s.setBuildHeight(1);
            s.setBuildDepth(4);
            s.setBuildRoomSolid(true);
            s.setBuildBlockId("minecraft:dirt");
            s.setTaskRunning(true);
            e.applyTaskSettings(s);
        }
    }

    private static void logBuildDirtFarmResult(MinecraftServer server) {
        ServerLevel level = server.overworld();
        if (stageOrigin == null) return;
        BlockPos bBase = stageOrigin.offset(60, 0, 0);
        int dirtCount = 0;
        int cobbleCount = 0;
        for (int dx = -2; dx <= 1; dx++) {
            for (int dz = 1; dz <= 4; dz++) {
                var st = level.getBlockState(bBase.offset(dx, 0, dz));
                if (st.is(Blocks.DIRT)) dirtCount++;
                else if (st.is(Blocks.COBBLESTONE)) cobbleCount++;
            }
        }
        EarthlingEntity e = level.getEntity(entityId) instanceof EarthlingEntity ent ? ent : null;
        LOGGER.info("VISUAL_VERIFY_BUILD_DIRT: dirt={}/16, cobble={}, workState={}, taskRunning={}, pos={}",
                dirtCount, cobbleCount,
                e != null ? e.getWorkState() : null,
                e != null && e.getTaskSettings().isTaskRunning(),
                e != null ? e.blockPosition() : null);
    }

    private static void startEnclosedOreTest(MinecraftServer server, java.util.UUID playerUuid) {
        ServerPlayer player = server.getPlayerList().getPlayer(playerUuid);
        if (player == null || stageOrigin == null) return;
        ServerLevel level = player.serverLevel();

        BlockPos eBase = stageOrigin.offset(90, 0, 0);
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -2; dz <= 8; dz++) {
                boolean isTrench = (dz == 2 && dx >= -3 && dx <= 3);
                level.setBlockAndUpdate(eBase.offset(dx, -1, dz), isTrench ? Blocks.AIR.defaultBlockState() : Blocks.STONE.defaultBlockState());
                level.setBlockAndUpdate(eBase.offset(dx, -2, dz), Blocks.STONE.defaultBlockState());
                for (int dy = 0; dy <= 4; dy++) {
                    boolean inWall = (dz >= 3 && dz <= 6 && dx >= -2 && dx <= 2 && dy <= 3);
                    level.setBlockAndUpdate(eBase.offset(dx, dy, dz), inWall ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState());
                }
            }
        }
        // Enclosed 3-block iron vein hidden at dz=5 (completely boxed behind 2 layers of stone + 1-block trench at dz=2)
        level.setBlockAndUpdate(eBase.offset(0, 0, 5), Blocks.IRON_ORE.defaultBlockState());
        level.setBlockAndUpdate(eBase.offset(0, 1, 5), Blocks.IRON_ORE.defaultBlockState());
        level.setBlockAndUpdate(eBase.offset(1, 1, 5), Blocks.DEEPSLATE_IRON_ORE.defaultBlockState());

        player.teleportTo(level, eBase.getX() - 2.5, eBase.getY() + 3.2, eBase.getZ() - 1.5, -28.0F, 28.0F);
        if (level.getEntity(entityId) instanceof EarthlingEntity e) {
            e.setNoAi(false);
            e.setNoGravity(false);
            e.setGrappleVisual(false, Vec3.ZERO);
            e.setLiftMode(GolemLiftMode.NONE);
            e.getEarthlingInventory().getHandler().setStackInSlot(0, new ItemStack(Items.NETHERITE_PICKAXE));
            e.getEarthlingInventory().getHandler().setStackInSlot(1, new ItemStack(Blocks.COBBLESTONE, 32));
            e.syncHeldTool();
            e.moveTo(eBase.getX() + 0.5, eBase.getY(), eBase.getZ() + 0.5, 0.0F, 0.0F);
            e.setWorkOrigin(eBase.offset(0, 0, 5));

            TaskSettings s = e.getTaskSettings();
            s.setMode(EarthlingTaskMode.MINE);
            s.setMineMode(TaskSettings.MineMode.TARGET_VEIN);
            s.setTargetVeinBlockId("minecraft:iron_ore");
            s.setMineRadius(14);
            s.setDropIfNoChest(true);
            s.setHarvestFilterEnabled(false);
            s.setTaskRunning(true);
            e.applyTaskSettings(s);
        }
    }

    private static void logEnclosedOreResult(MinecraftServer server) {
        ServerLevel level = server.overworld();
        if (stageOrigin == null) return;
        BlockPos eBase = stageOrigin.offset(90, 0, 0);
        int remaining = 0;
        BlockPos[] orePositions = {
                eBase.offset(0, 0, 5),
                eBase.offset(0, 1, 5),
                eBase.offset(1, 1, 5)
        };
        for (BlockPos p : orePositions) {
            var st = level.getBlockState(p);
            if (st.is(Blocks.IRON_ORE) || st.is(Blocks.DEEPSLATE_IRON_ORE)) {
                remaining++;
            }
        }
        EarthlingEntity e = level.getEntity(entityId) instanceof EarthlingEntity ent ? ent : null;
        LOGGER.info("VISUAL_VERIFY_ENCLOSED_ORE: mined={}/3, workState={}, pos={}",
                3 - remaining,
                e != null ? e.getWorkState() : null,
                e != null ? e.blockPosition() : null);
    }

    private static void startHighCeilingOreTest(MinecraftServer server, java.util.UUID playerUuid) {
        ServerPlayer player = server.getPlayerList().getPlayer(playerUuid);
        if (player == null || stageOrigin == null) return;
        ServerLevel level = player.serverLevel();

        BlockPos cBase = stageOrigin.offset(120, 0, 0);
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -2; dz <= 6; dz++) {
                level.setBlockAndUpdate(cBase.offset(dx, -1, dz), Blocks.STONE.defaultBlockState());
                for (int dy = 0; dy <= 8; dy++) {
                    boolean isWall = (Math.abs(dx) == 4 || dz == 6 || dy == 7 || dy == 8);
                    level.setBlockAndUpdate(cBase.offset(dx, dy, dz), isWall ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState());
                }
            }
        }
        // Small stone obstacle on the floor directly beneath to test nav/lift around obstacles
        level.setBlockAndUpdate(cBase.offset(0, 0, 3), Blocks.COBBLESTONE.defaultBlockState());
        level.setBlockAndUpdate(cBase.offset(0, 1, 3), Blocks.COBBLESTONE.defaultBlockState());
        // High ceiling ore at dy=6 (requires Golem Lift / Vine Grapple / Pillar)
        level.setBlockAndUpdate(cBase.offset(0, 6, 4), Blocks.DIAMOND_ORE.defaultBlockState());
        level.setBlockAndUpdate(cBase.offset(1, 6, 4), Blocks.DIAMOND_ORE.defaultBlockState());

        player.teleportTo(level, cBase.getX() + 0.5, cBase.getY() + 1.0, cBase.getZ() - 1.5, 0.0F, -22.0F);
        if (level.getEntity(entityId) instanceof EarthlingEntity e) {
            e.setNoAi(false);
            e.setNoGravity(false);
            e.setGrappleVisual(false, Vec3.ZERO);
            e.setLiftMode(GolemLiftMode.NONE);
            e.getEarthlingInventory().getHandler().setStackInSlot(0, new ItemStack(Items.NETHERITE_PICKAXE));
            e.syncHeldTool();
            e.moveTo(cBase.getX() + 0.5, cBase.getY(), cBase.getZ() + 0.5, 0.0F, 0.0F);
            e.setWorkOrigin(cBase.offset(0, 6, 4));

            TaskSettings s = e.getTaskSettings();
            s.setMode(EarthlingTaskMode.MINE);
            s.setMineMode(TaskSettings.MineMode.TARGET_VEIN);
            s.setTargetVeinBlockId("minecraft:diamond_ore");
            s.setMineRadius(12);
            s.setDropIfNoChest(true);
            s.setHarvestFilterEnabled(false);
            s.setTaskRunning(true);
            e.applyTaskSettings(s);
        }
    }

    private static void logHighCeilingOreResult(MinecraftServer server) {
        ServerLevel level = server.overworld();
        if (stageOrigin == null) return;
        BlockPos cBase = stageOrigin.offset(120, 0, 0);
        int remaining = 0;
        if (level.getBlockState(cBase.offset(0, 6, 4)).is(Blocks.DIAMOND_ORE)) remaining++;
        if (level.getBlockState(cBase.offset(1, 6, 4)).is(Blocks.DIAMOND_ORE)) remaining++;
        EarthlingEntity e = level.getEntity(entityId) instanceof EarthlingEntity ent ? ent : null;
        LOGGER.info("VISUAL_VERIFY_HIGH_CEILING_ORE: mined={}/2, liftMode={}, workState={}, pos={}",
                2 - remaining,
                e != null ? e.getLiftMode() : null,
                e != null ? e.getWorkState() : null,
                e != null ? e.blockPosition() : null);
    }

    private static void startStairUp3WideTest(MinecraftServer server, java.util.UUID playerUuid) {
        ServerPlayer player = server.getPlayerList().getPlayer(playerUuid);
        if (player == null || stageOrigin == null) return;
        ServerLevel level = player.serverLevel();

        BlockPos sBase = stageOrigin.offset(150, 0, 0);
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -2; dz <= 8; dz++) {
                level.setBlockAndUpdate(sBase.offset(dx, -1, dz), Blocks.STONE.defaultBlockState());
                for (int dy = 0; dy <= 9; dy++) {
                    boolean solidCliff = (dz >= 2 && dz <= 7 && Math.abs(dx) <= 2 && dy <= 7);
                    level.setBlockAndUpdate(sBase.offset(dx, dy, dz), solidCliff ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState());
                }
            }
        }

        player.teleportTo(level, sBase.getX() - 2.5, sBase.getY() + 3.0, sBase.getZ() - 1.5, -24.0F, 18.0F);
        if (level.getEntity(entityId) instanceof EarthlingEntity e) {
            e.setNoAi(false);
            e.setNoGravity(false);
            e.setGrappleVisual(false, Vec3.ZERO);
            e.setLiftMode(GolemLiftMode.NONE);
            e.getEarthlingInventory().getHandler().setStackInSlot(0, new ItemStack(Items.NETHERITE_PICKAXE));
            e.getEarthlingInventory().getHandler().setStackInSlot(1, new ItemStack(Blocks.OAK_STAIRS, 32));
            e.getEarthlingInventory().getHandler().setStackInSlot(2, new ItemStack(Blocks.COBBLESTONE, 32));
            e.syncHeldTool();
            e.moveTo(sBase.getX() + 0.5, sBase.getY(), sBase.getZ() + 0.5, 0.0F, 0.0F);
            e.setWorkOrigin(sBase.offset(0, 0, 2));
            e.setWorkDirection(Direction.SOUTH);

            TaskSettings s = e.getTaskSettings();
            s.setMode(EarthlingTaskMode.MAKE_STAIR);
            s.setStairDirection(TaskSettings.StairDirection.UP);
            s.setStairWidth(3);
            s.setUseTargetY(false);
            s.setStairSteps(4);
            s.setPlaceTorches(false);
            s.setDropIfNoChest(true);
            s.setTaskRunning(true);
            e.applyTaskSettings(s);
        }
    }

    private static void logStairUp3WideResult(MinecraftServer server) {
        ServerLevel level = server.overworld();
        if (stageOrigin == null) return;
        BlockPos sBase = stageOrigin.offset(150, 0, 0);
        int stairsPlaced = 0;
        int headroomCleared = 0;
        for (int step = 0; step < 4; step++) {
            for (int dx = -1; dx <= 1; dx++) {
                BlockPos stPos = sBase.offset(dx, step, 2 + step);
                if (level.getBlockState(stPos).is(Blocks.OAK_STAIRS)) {
                    stairsPlaced++;
                }
                for (int h = 1; h <= 3; h++) {
                    if (level.getBlockState(stPos.above(h)).isAir()) {
                        headroomCleared++;
                    }
                }
            }
        }
        EarthlingEntity e = level.getEntity(entityId) instanceof EarthlingEntity ent ? ent : null;
        LOGGER.info("VISUAL_VERIFY_STAIR_UP_3WIDE: stairs={}/12, headroom={}/36, workState={}, taskRunning={}, pos={}",
                stairsPlaced, headroomCleared,
                e != null ? e.getWorkState() : null,
                e != null && e.getTaskSettings().isTaskRunning(),
                e != null ? e.blockPosition() : null);
    }

    private static void startHighBuildTowerTest(MinecraftServer server, java.util.UUID playerUuid) {
        ServerPlayer player = server.getPlayerList().getPlayer(playerUuid);
        if (player == null || stageOrigin == null) return;
        ServerLevel level = player.serverLevel();

        BlockPos tBase = stageOrigin.offset(180, 0, 0);
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -2; dz <= 6; dz++) {
                level.setBlockAndUpdate(tBase.offset(dx, -1, dz), Blocks.STONE.defaultBlockState());
                for (int dy = 0; dy <= 7; dy++) {
                    level.setBlockAndUpdate(tBase.offset(dx, dy, dz), Blocks.AIR.defaultBlockState());
                }
            }
        }
        // Place obstructing dirt/stone pillar inside the footprint that must be cleared first
        level.setBlockAndUpdate(tBase.offset(0, 0, 2), Blocks.DIRT.defaultBlockState());
        level.setBlockAndUpdate(tBase.offset(0, 1, 2), Blocks.STONE.defaultBlockState());

        player.teleportTo(level, tBase.getX() - 3.5, tBase.getY() + 4.5, tBase.getZ() - 2.0, -35.0F, 18.0F);
        if (level.getEntity(entityId) instanceof EarthlingEntity e) {
            e.setNoAi(false);
            e.setNoGravity(false);
            e.setGrappleVisual(false, Vec3.ZERO);
            e.setLiftMode(GolemLiftMode.NONE);
            e.getEarthlingInventory().getHandler().setStackInSlot(0, new ItemStack(Items.NETHERITE_PICKAXE));
            e.getEarthlingInventory().getHandler().setStackInSlot(1, new ItemStack(Blocks.STONE_BRICKS, 64));
            e.getEarthlingInventory().getHandler().setStackInSlot(2, new ItemStack(Blocks.OAK_PLANKS, 32));
            e.syncHeldTool();
            e.moveTo(tBase.getX() + 0.5, tBase.getY(), tBase.getZ() + 0.2, 0.0F, 0.0F);
            e.setWorkOrigin(tBase.offset(0, 0, 1));
            e.setWorkDirection(Direction.SOUTH);

            TaskSettings s = e.getTaskSettings();
            s.setMode(EarthlingTaskMode.BUILD);
            s.setBuildingPreset(TaskSettings.BuildingPreset.CUSTOM_ROOM);
            s.setBuildWidth(3);
            s.setBuildHeight(6);
            s.setBuildDepth(3);
            s.setBuildRoomSolid(false);
            s.setBuildBlockId("minecraft:stone_bricks");
            s.setDropIfNoChest(true);
            s.setTaskRunning(true);
            e.applyTaskSettings(s);
        }
    }

    private static void logHighBuildTowerResult(MinecraftServer server) {
        ServerLevel level = server.overworld();
        if (stageOrigin == null) return;
        BlockPos tBase = stageOrigin.offset(180, 0, 0);
        int topRoofPlaced = 0;
        int upperWallPlaced = 0;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = 1; dz <= 3; dz++) {
                if (level.getBlockState(tBase.offset(dx, 5, dz)).is(Blocks.STONE_BRICKS)) {
                    topRoofPlaced++;
                }
                boolean isPerim = (dx == -1 || dx == 1 || dz == 1 || dz == 3);
                if (isPerim && level.getBlockState(tBase.offset(dx, 4, dz)).is(Blocks.STONE_BRICKS)) {
                    upperWallPlaced++;
                }
            }
        }
        EarthlingEntity e = level.getEntity(entityId) instanceof EarthlingEntity ent ? ent : null;
        LOGGER.info("VISUAL_VERIFY_HIGH_BUILD: upperWall={}/8, roof={}/9, workState={}, taskRunning={}, pos={}",
                upperWallPlaced, topRoofPlaced,
                e != null ? e.getWorkState() : null,
                e != null && e.getTaskSettings().isTaskRunning(),
                e != null ? e.blockPosition() : null);
    }
}

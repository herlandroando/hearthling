package com.greenmine.hearthling.client;

import com.greenmine.hearthling.client.gui.EarthlingScreen;
import com.greenmine.hearthling.earthling.task.EarthlingTaskMode;
import com.greenmine.hearthling.earthling.task.TaskSettings;
import com.greenmine.hearthling.entity.EarthlingEntity;
import com.greenmine.hearthling.item.MobCaptureOrbItem;
import com.greenmine.hearthling.registry.ModEntities;
import com.greenmine.hearthling.registry.ModItems;
import com.greenmine.hearthling.settlement.CookItemFilter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.level.block.entity.SmokerBlockEntity;
import net.minecraft.world.phys.AABB;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/**
 * Automated in-game Minecraft verification harness for Base Sim modes (Farm, Cook, Livestock,
 * Capture, Base Sim) and edge cases. Active ONLY when -Dhearthling.simVerify=true.
 */
public final class BaseSimVisualVerifier {
    private static final Logger LOGGER = LoggerFactory.getLogger("AstralSimVerify");
    private static final boolean ENABLED = Boolean.getBoolean("hearthling.simVerify");

    private static int phase = 0;
    private static int phaseTicks = 0;
    private static volatile boolean guiOpenedOnServer = false;
    private static volatile long serverTickBaseline = 0L;
    private static int entityId = -1;
    private static final BlockPos STAGE_BASE = new BlockPos(300, 120, 300);
    private static BlockPos activeChestPos = null;
    private static float moodBeforeRest = 0.0f;
    private static int summonId = -1;
    private static int wolfId = -1;
    private static int hostileZombieId = -1;
    private static float earthlingHealthBeforeGuard = 0.0f;

    private BaseSimVisualVerifier() {}

    public static void onClientTick(Minecraft mc) {
        if (!ENABLED || mc.player == null || mc.level == null) return;
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null) return;

        phaseTicks++;

        switch (phase) {
            case 0 -> {
                if (phaseTicks == 30) {
                    guiOpenedOnServer = false;
                    server.execute(() -> setupGuiShowcase(server, mc.player.getUUID()));
                    phase = 1;
                    phaseTicks = 0;
                }
            }
            case 1 -> {
                if (guiOpenedOnServer && mc.screen instanceof EarthlingScreen && phaseTicks >= 12) {
                    Screenshot.grab(mc.gameDirectory, "ss_sim_01_gui_compact.png", mc.getMainRenderTarget(), m -> {});
                    phase = 3;
                    phaseTicks = 0;
                }
            }
            case 3 -> {
                if (phaseTicks == 8) {
                    Screenshot.grab(mc.gameDirectory, "ss_sim_02_gui_filter.png", mc.getMainRenderTarget(), m -> {});
                    mc.setScreen(null);
                    serverTickBaseline = server.overworld().getGameTime();
                    server.execute(() -> startFarmingEdgeCaseTest(server, mc.player.getUUID()));
                    phase = 4;
                    phaseTicks = 0;
                }
            }
            case 4 -> {
                if (mc.screen != null) mc.setScreen(null);
                if (server.overworld().getGameTime() - serverTickBaseline >= 280L) {
                    server.execute(() -> logFarmingResults(server));
                    Screenshot.grab(mc.gameDirectory, "ss_sim_04_farming.png", mc.getMainRenderTarget(), m -> {});
                    serverTickBaseline = server.overworld().getGameTime();
                    server.execute(() -> startCookingEdgeCaseTest(server, mc.player.getUUID()));
                    phase = 5;
                    phaseTicks = 0;
                }
            }
            case 5 -> {
                if (server.overworld().getGameTime() - serverTickBaseline >= 220L) {
                    server.execute(() -> logCookingResults(server));
                    Screenshot.grab(mc.gameDirectory, "ss_sim_05_cooking.png", mc.getMainRenderTarget(), m -> {});
                    serverTickBaseline = server.overworld().getGameTime();
                    server.execute(() -> startLivestockEdgeCaseTest(server, mc.player.getUUID()));
                    phase = 6;
                    phaseTicks = 0;
                }
            }
            case 6 -> {
                if (server.overworld().getGameTime() - serverTickBaseline >= 220L) {
                    server.execute(() -> logLivestockResults(server));
                    Screenshot.grab(mc.gameDirectory, "ss_sim_06_livestock.png", mc.getMainRenderTarget(), m -> {});
                    serverTickBaseline = server.overworld().getGameTime();
                    server.execute(() -> startCaptureEdgeCaseTest(server, mc.player.getUUID()));
                    phase = 7;
                    phaseTicks = 0;
                }
            }
            case 7 -> {
                if (server.overworld().getGameTime() - serverTickBaseline >= 240L) {
                    server.execute(() -> logCaptureResults(server));
                    Screenshot.grab(mc.gameDirectory, "ss_sim_07_capture_pen.png", mc.getMainRenderTarget(), m -> {});
                    serverTickBaseline = server.overworld().getGameTime();
                    server.execute(() -> startNoOrbPauseEdgeCase(server, mc.player.getUUID()));
                    phase = 8;
                    phaseTicks = 0;
                }
            }
            case 8 -> {
                if (server.overworld().getGameTime() - serverTickBaseline >= 40L) {
                    server.execute(() -> logNoOrbPauseResult(server));
                    serverTickBaseline = server.overworld().getGameTime();
                    server.execute(() -> startBaseSimRestTest(server, mc.player.getUUID()));
                    phase = 9;
                    phaseTicks = 0;
                }
            }
            case 9 -> {
                if (server.overworld().getGameTime() - serverTickBaseline >= 140L) {
                    server.execute(() -> logBaseSimRestResults(server));
                    Screenshot.grab(mc.gameDirectory, "ss_sim_08_base_sim_rest.png", mc.getMainRenderTarget(), m -> {});
                    serverTickBaseline = server.overworld().getGameTime();
                    server.execute(() -> startAllianceGuardTest(server, mc.player.getUUID()));
                    phase = 10;
                    phaseTicks = 0;
                }
            }
            case 10 -> {
                if (server.overworld().getGameTime() - serverTickBaseline >= 60L) {
                    server.execute(() -> logAllianceGuardResults(server));
                    Screenshot.grab(mc.gameDirectory, "ss_sim_09_alliance_guard.png", mc.getMainRenderTarget(), m -> {});
                    serverTickBaseline = server.overworld().getGameTime();
                    server.execute(() -> startManageStorageTest(server, mc.player.getUUID()));
                    phase = 14;
                    phaseTicks = 0;
                }
            }
            case 14 -> {
                if (server.overworld().getGameTime() - serverTickBaseline >= 220L) {
                    server.execute(() -> logManageStorageResults(server));
                    Screenshot.grab(mc.gameDirectory, "ss_sim_10_manage_storage.png", mc.getMainRenderTarget(), m -> {});
                    serverTickBaseline = server.overworld().getGameTime();
                    server.execute(() -> startBarnGateTest(server, mc.player.getUUID()));
                    phase = 15;
                    phaseTicks = 0;
                }
            }
            case 15 -> {
                if (server.overworld().getGameTime() - serverTickBaseline >= 220L) {
                    server.execute(() -> logBarnGateResults(server));
                    Screenshot.grab(mc.gameDirectory, "ss_sim_11_barn_gate.png", mc.getMainRenderTarget(), m -> {});
                    serverTickBaseline = server.overworld().getGameTime();
                    server.execute(() -> startFenceVaultTest(server, mc.player.getUUID()));
                    phase = 16;
                    phaseTicks = 0;
                }
            }
            case 16 -> {
                if (server.overworld().getGameTime() - serverTickBaseline >= 160L) {
                    server.execute(() -> logFenceVaultResults(server));
                    Screenshot.grab(mc.gameDirectory, "ss_sim_12_fence_vault.png", mc.getMainRenderTarget(), m -> {});
                    serverTickBaseline = server.overworld().getGameTime();
                    server.execute(() -> startBlacksmithEdgeCaseTest(server, mc.player.getUUID()));
                    phase = 17;
                    phaseTicks = 0;
                }
            }
            case 17 -> {
                if (server.overworld().getGameTime() - serverTickBaseline >= 300L) {
                    server.execute(() -> logBlacksmithResults(server));
                    Screenshot.grab(mc.gameDirectory, "ss_sim_13_blacksmith.png", mc.getMainRenderTarget(), m -> {});
                    serverTickBaseline = server.overworld().getGameTime();
                    server.execute(() -> startFishingTest(server, mc.player.getUUID()));
                    phase = 18;
                    phaseTicks = 0;
                }
            }
            case 18 -> {
                long elapsed = server.overworld().getGameTime() - serverTickBaseline;
                if (elapsed >= 30L && elapsed % 10L == 0L) {
                    server.execute(() -> {
                        if (entityId >= 0 && server.overworld().getEntity(entityId) instanceof EarthlingEntity e) {
                            fishingBobberObserved |= e.isFishingBobberActive();
                        }
                    });
                }
                if (elapsed == 85L) {
                    Screenshot.grab(mc.gameDirectory, "ss_sim_14_fishing_cast.png", mc.getMainRenderTarget(), m -> {});
                }
                if (elapsed >= 280L) {
                    server.execute(() -> logFishingResults(server));
                    Screenshot.grab(mc.gameDirectory, "ss_sim_14_fishing_done.png", mc.getMainRenderTarget(), m -> {});
                    phase = 11;
                    phaseTicks = 0;
                }
            }
            case 11 -> {
                if (phaseTicks >= 10) {
                    mc.stop();
                }
            }
        }
    }

    private static void clearPlatform(ServerLevel level, BlockPos origin, int rx, int rz) {
        for (net.minecraft.world.entity.Entity ent : level.getEntities(null, new AABB(origin).inflate(rx + 6, 8, rz + 6))) {
            if (!(ent instanceof ServerPlayer) && !(ent instanceof EarthlingEntity)) {
                ent.discard();
            }
        }
        for (int dx = -rx; dx <= rx; dx++) {
            for (int dz = -rz; dz <= rz; dz++) {
                level.setBlockAndUpdate(origin.offset(dx, -2, dz), Blocks.STONE.defaultBlockState());
                level.setBlockAndUpdate(origin.offset(dx, -1, dz), Blocks.GRASS_BLOCK.defaultBlockState());
                for (int dy = 0; dy <= 6; dy++) {
                    BlockPos p = origin.offset(dx, dy, dz);
                    if (level.getBlockEntity(p) instanceof net.minecraft.world.Clearable clearable) {
                        clearable.clearContent();
                    }
                    level.setBlockAndUpdate(p, Blocks.AIR.defaultBlockState());
                }
            }
        }
    }

    private static EarthlingEntity resetEarthlingAt(ServerLevel level, ServerPlayer player, BlockPos pos, BlockPos chestPos) {
        EarthlingEntity e = level.getEntity(entityId) instanceof EarthlingEntity existing ? existing : null;
        boolean newlyCreated = false;
        if (e == null) {
            e = ModEntities.EARTHLING.get().create(level);
            if (e == null) return null;
            e.setOwnerUuid(player.getUUID());
            newlyCreated = true;
        }
        e.setNoAi(false);
        e.setNoGravity(false);
        e.setCarriedCaptureOrb(ItemStack.EMPTY);
        e.setMood(100.0f);
        e.setHealth(e.getMaxHealth());
        for (int i = 0; i < 12; i++) {
            e.getEarthlingInventory().getHandler().setStackInSlot(i, ItemStack.EMPTY);
        }
        e.syncHeldTool();
        e.setLinkedChest(chestPos, level.dimension().location().toString());
        e.getNavigation().stop();
        e.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0.0F, 0.0F);
        if (newlyCreated) {
            level.addFreshEntity(e);
            entityId = e.getId();
        }
        e.setWorkOrigin(pos);
        e.setWorkDirection(Direction.SOUTH);
        return e;
    }

    private static void setupGuiShowcase(MinecraftServer server, java.util.UUID playerUuid) {
        ServerPlayer player = server.getPlayerList().getPlayer(playerUuid);
        if (player == null) return;
        ServerLevel level = player.serverLevel();
        for (EarthlingEntity old : level.getEntitiesOfClass(EarthlingEntity.class, new AABB(STAGE_BASE).inflate(256))) {
            old.discard();
        }
        entityId = -1;

        clearPlatform(level, STAGE_BASE, 6, 6);
        activeChestPos = STAGE_BASE.offset(-3, 0, 0);
        level.setBlockAndUpdate(activeChestPos, Blocks.CHEST.defaultBlockState());

        EarthlingEntity e = resetEarthlingAt(level, player, STAGE_BASE, activeChestPos);
        if (e == null) return;
        e.setNoAi(true);
        e.getEarthlingInventory().getHandler().setStackInSlot(0, new ItemStack(Items.IRON_HOE));
        e.getEarthlingInventory().getHandler().setStackInSlot(1, new ItemStack(Items.SHEARS));
        e.getEarthlingInventory().getHandler().setStackInSlot(2, new ItemStack(ModItems.MOB_CAPTURE_ORB.get()));
        e.getEarthlingInventory().getHandler().setStackInSlot(3, new ItemStack(Items.BREAD, 8));
        e.syncHeldTool();

        TaskSettings s = e.getTaskSettings();
        s.setMode(EarthlingTaskMode.BASE_SIM);
        s.setSimEnableFarm(true);
        s.setSimEnableCook(true);
        s.setSimEnableLivestock(true);
        s.setLivestockCullExcess(true);
        s.setSimEnableCapture(true);
        s.setSecondaryPoint(STAGE_BASE.getX() + 4, STAGE_BASE.getY(), STAGE_BASE.getZ() + 4);
        s.setTaskRunning(false);
        e.applyTaskSettings(s);

        player.teleportTo(level, STAGE_BASE.getX() + 0.5, STAGE_BASE.getY() + 1.0, STAGE_BASE.getZ() - 3.0, 0.0F, 12.0F);
        e.openGuiFor(player);
        guiOpenedOnServer = true;
    }

    private static void startFarmingEdgeCaseTest(MinecraftServer server, java.util.UUID playerUuid) {
        ServerPlayer player = server.getPlayerList().getPlayer(playerUuid);
        if (player == null) return;
        ServerLevel level = player.serverLevel();
        BlockPos fBase = STAGE_BASE;
        clearPlatform(level, fBase, 7, 7);

        activeChestPos = fBase.offset(-3, 0, 0);
        level.setBlockAndUpdate(activeChestPos, Blocks.CHEST.defaultBlockState());
        if (level.getBlockEntity(activeChestPos) instanceof ChestBlockEntity cbe) {
            cbe.clearContent();
            cbe.setItem(0, new ItemStack(Items.WHEAT_SEEDS, 16));
            cbe.setItem(1, new ItemStack(Items.BONE_MEAL, 8));
        }

        level.setBlockAndUpdate(fBase.offset(0, -1, 2), Blocks.WATER.defaultBlockState());
        level.setBlockAndUpdate(fBase.offset(1, -1, 2), Blocks.FARMLAND.defaultBlockState());
        level.setBlockAndUpdate(fBase.offset(1, 0, 2), Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 7));
        level.setBlockAndUpdate(fBase.offset(2, -1, 2), Blocks.FARMLAND.defaultBlockState());
        level.setBlockAndUpdate(fBase.offset(-1, -1, 2), Blocks.DIRT.defaultBlockState());

        level.setBlockAndUpdate(fBase.offset(0, -1, 3), Blocks.SAND.defaultBlockState());
        level.setBlockAndUpdate(fBase.offset(0, 0, 3), Blocks.SUGAR_CANE.defaultBlockState());
        level.setBlockAndUpdate(fBase.offset(0, 1, 3), Blocks.SUGAR_CANE.defaultBlockState());
        level.setBlockAndUpdate(fBase.offset(0, 2, 3), Blocks.SUGAR_CANE.defaultBlockState());

        level.setBlockAndUpdate(fBase.offset(2, -1, 4), Blocks.FARMLAND.defaultBlockState());
        level.setBlockAndUpdate(fBase.offset(2, 0, 4), Blocks.PUMPKIN_STEM.defaultBlockState());
        level.setBlockAndUpdate(fBase.offset(3, 0, 4), Blocks.PUMPKIN.defaultBlockState());
        level.setBlockAndUpdate(fBase.offset(-3, 0, 4), Blocks.PUMPKIN.defaultBlockState());

        EarthlingEntity e = resetEarthlingAt(level, player, fBase, activeChestPos);
        if (e == null) return;
        e.getEarthlingInventory().getHandler().setStackInSlot(0, new ItemStack(Items.IRON_HOE));
        e.syncHeldTool();

        TaskSettings s = e.getTaskSettings();
        s.setMode(EarthlingTaskMode.FARM);
        s.setBaseRadius(10);
        s.setFarmAutoTill(true);
        s.setFarmUseBoneMeal(true);
        s.setTaskRunning(true);
        e.applyTaskSettings(s);

        player.teleportTo(level, fBase.getX() + 0.5, fBase.getY() + 3.5, fBase.getZ() - 4.5, 0.0F, 26.0F);
    }

    private static void logFarmingResults(MinecraftServer server) {
        ServerLevel level = server.overworld();
        BlockPos fBase = STAGE_BASE;
        boolean wheatReplanted = level.getBlockState(fBase.offset(1, 0, 2)).is(Blocks.WHEAT);
        boolean emptyFarmlandPlanted = level.getBlockState(fBase.offset(2, 0, 2)).getBlock() instanceof CropBlock;
        boolean dirtTilled = level.getBlockState(fBase.offset(-1, -1, 2)).is(Blocks.FARMLAND);
        boolean sugarCaneBaseKept = level.getBlockState(fBase.offset(0, 0, 3)).is(Blocks.SUGAR_CANE);
        boolean sugarCaneTopsHarvested = level.getBlockState(fBase.offset(0, 2, 3)).isAir();
        boolean stemPumpkinHarvested = level.getBlockState(fBase.offset(3, 0, 4)).isAir();
        boolean decorativePumpkinKept = level.getBlockState(fBase.offset(-3, 0, 4)).is(Blocks.PUMPKIN);

        int chestWheat = 0, chestCane = 0, chestPumpkin = 0;
        if (level.getBlockEntity(activeChestPos) instanceof ChestBlockEntity cbe) {
            for (int i = 0; i < cbe.getContainerSize(); i++) {
                ItemStack st = cbe.getItem(i);
                if (st.is(Items.WHEAT)) chestWheat += st.getCount();
                if (st.is(Items.SUGAR_CANE)) chestCane += st.getCount();
                if (st.is(Items.PUMPKIN)) chestPumpkin += st.getCount();
            }
        }
        LOGGER.info("SIM_VERIFY_FARMING: wheatReplanted={}, emptyFarmlandPlanted={}, dirtTilled={}, caneBaseKept={}, caneTopsCleared={}, stemPumpkinHarvested={}, decorativePumpkinKept={}, chest(wheat={},cane={},pumpkin={})",
                wheatReplanted, emptyFarmlandPlanted, dirtTilled, sugarCaneBaseKept, sugarCaneTopsHarvested,
                stemPumpkinHarvested, decorativePumpkinKept, chestWheat, chestCane, chestPumpkin);
    }

    private static void startCookingEdgeCaseTest(MinecraftServer server, java.util.UUID playerUuid) {
        ServerPlayer player = server.getPlayerList().getPlayer(playerUuid);
        if (player == null) return;
        ServerLevel level = player.serverLevel();
        BlockPos cBase = STAGE_BASE.offset(40, 0, 0);
        clearPlatform(level, cBase, 6, 6);

        activeChestPos = cBase.offset(-2, 0, 0);
        level.setBlockAndUpdate(activeChestPos, Blocks.CHEST.defaultBlockState());
        if (level.getBlockEntity(activeChestPos) instanceof ChestBlockEntity cbe) {
            cbe.clearContent();
            cbe.setItem(0, new ItemStack(Items.BEEF, 2));
            cbe.setItem(1, new ItemStack(Items.RAW_IRON, 4));
            cbe.setItem(2, new ItemStack(Items.COAL, 8));
            cbe.setItem(3, new ItemStack(Items.BOW, 1));
            cbe.setItem(4, new ItemStack(Items.CHEST, 1));
            cbe.setItem(5, new ItemStack(Items.PORKCHOP, 2));
            cbe.setItem(6, new ItemStack(Items.OAK_PLANKS, 4));
            cbe.setItem(7, new ItemStack(Items.WOODEN_PICKAXE, 1));
            cbe.setItem(8, new ItemStack(Items.WHEAT, 3));
            cbe.setItem(9, new ItemStack(Items.PUMPKIN, 1));
            cbe.setItem(10, new ItemStack(Items.SUGAR, 1));
            cbe.setItem(11, new ItemStack(Items.EGG, 1));
            cbe.setItem(12, new ItemStack(Items.GOLD_INGOT, 8));
            cbe.setItem(13, new ItemStack(Items.APPLE, 1));
        }

        BlockPos craftingTablePos = cBase.offset(-1, 0, 2);
        level.setBlockAndUpdate(craftingTablePos, Blocks.CRAFTING_TABLE.defaultBlockState());

        BlockPos smokerPos = cBase.offset(1, 0, 2);
        level.setBlockAndUpdate(smokerPos, Blocks.SMOKER.defaultBlockState());
        if (level.getBlockEntity(smokerPos) instanceof SmokerBlockEntity smoker) {
            smoker.setItem(1, new ItemStack(Items.BUCKET, 1));
            smoker.setChanged();
        }

        BlockPos furnacePos = cBase.offset(3, 0, 2);
        level.setBlockAndUpdate(furnacePos, Blocks.FURNACE.defaultBlockState());

        BlockPos campfirePos = cBase.offset(2, 0, 3);
        level.setBlockAndUpdate(campfirePos, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true));

        EarthlingEntity e = resetEarthlingAt(level, player, cBase, activeChestPos);
        if (e == null) return;
        TaskSettings s = e.getTaskSettings();
        s.setMode(EarthlingTaskMode.COOK);
        s.setBaseRadius(10);
        s.setCookAllowNonFood(false);
        s.setCookItemFilter(CookItemFilter.ofBlacklist(List.of("minecraft:bread")));
        s.setTaskRunning(true);
        e.applyTaskSettings(s);

        player.teleportTo(level, cBase.getX() + 1.0, cBase.getY() + 2.5, cBase.getZ() - 3.5, -10.0F, 22.0F);
    }

    private static void logCookingResults(MinecraftServer server) {
        ServerLevel level = server.overworld();
        BlockPos cBase = STAGE_BASE.offset(40, 0, 0);
        BlockPos smokerPos = cBase.offset(1, 0, 2);
        BlockPos furnacePos = cBase.offset(3, 0, 2);
        BlockPos campfirePos = cBase.offset(2, 0, 3);

        int cookedBeef = 0, bucketsInChest = 0, bowsInChest = 0, chestsInChest = 0;
        int planksInChest = 0, picksInChest = 0, wheatInChest = 0, breadInChest = 0;
        int pumpkinPieInChest = 0, goldenAppleInChest = 0, goldInChest = 0;
        if (level.getBlockEntity(activeChestPos) instanceof ChestBlockEntity cbe) {
            for (int i = 0; i < cbe.getContainerSize(); i++) {
                ItemStack st = cbe.getItem(i);
                if (st.is(Items.COOKED_BEEF)) cookedBeef += st.getCount();
                if (st.is(Items.BUCKET)) bucketsInChest += st.getCount();
                if (st.is(Items.BOW)) bowsInChest += st.getCount();
                if (st.is(Items.CHEST)) chestsInChest += st.getCount();
                if (st.is(Items.OAK_PLANKS)) planksInChest += st.getCount();
                if (st.is(Items.WOODEN_PICKAXE)) picksInChest += st.getCount();
                if (st.is(Items.WHEAT)) wheatInChest += st.getCount();
                if (st.is(Items.BREAD)) breadInChest += st.getCount();
                if (st.is(Items.PUMPKIN_PIE)) pumpkinPieInChest += st.getCount();
                if (st.is(Items.GOLDEN_APPLE)) goldenAppleInChest += st.getCount();
                if (st.is(Items.GOLD_INGOT)) goldInChest += st.getCount();
            }
        }
        int smokerOut = level.getBlockEntity(smokerPos) instanceof SmokerBlockEntity sm ? sm.getItem(2).getCount() : 0;
        boolean furnaceIgnoredRawIron = level.getBlockEntity(furnacePos) instanceof FurnaceBlockEntity fn && fn.getItem(0).isEmpty();
        int campfireItems = 0;
        if (level.getBlockEntity(campfirePos) instanceof CampfireBlockEntity cf) {
            for (ItemStack slot : cf.getItems()) {
                if (!slot.isEmpty()) campfireItems++;
            }
        }
        LOGGER.info("SIM_VERIFY_COOKING: residualBucketExtracted={}, cookedBeefInChest={}, smokerOut={}, furnaceIgnoredRawIron={}, campfireItems={}, bowsSafe={}, chestsSafe={}, planksSafe={}, pickSafe={}, wheatPreserved={}, breadBlocked={}, pumpkinPieCrafted={}, goldenAppleGuarded={}, goldSafe={}",
                bucketsInChest == 1, cookedBeef, smokerOut, furnaceIgnoredRawIron, campfireItems,
                bowsInChest == 1, chestsInChest == 1,
                planksInChest == 4, picksInChest == 1,
                wheatInChest == 3, breadInChest == 0,
                pumpkinPieInChest >= 1, goldenAppleInChest == 0, goldInChest == 8);
    }

    private static void startLivestockEdgeCaseTest(MinecraftServer server, java.util.UUID playerUuid) {
        ServerPlayer player = server.getPlayerList().getPlayer(playerUuid);
        if (player == null) return;
        ServerLevel level = player.serverLevel();
        BlockPos lBase = STAGE_BASE.offset(80, 0, 0);
        clearPlatform(level, lBase, 7, 7);

        activeChestPos = lBase.offset(-3, 0, 0);
        level.setBlockAndUpdate(activeChestPos, Blocks.CHEST.defaultBlockState());
        if (level.getBlockEntity(activeChestPos) instanceof ChestBlockEntity cbe) {
            cbe.clearContent();
            cbe.setItem(0, new ItemStack(Items.WHEAT, 12));
            cbe.setItem(1, new ItemStack(Items.BUCKET, 2));
        }

        for (int i = 0; i < 2; i++) {
            Sheep sh = EntityType.SHEEP.create(level);
            if (sh != null) {
                sh.moveTo(lBase.getX() + 1.5 + i, lBase.getY(), lBase.getZ() + 2.0, 0, 0);
                level.addFreshEntity(sh);
            }
            Cow cow = EntityType.COW.create(level);
            if (cow != null) {
                cow.moveTo(lBase.getX() - 1.5 + i, lBase.getY(), lBase.getZ() + 3.0, 0, 0);
                level.addFreshEntity(cow);
            }
        }
        for (int i = 0; i < 4; i++) {
            Pig p = EntityType.PIG.create(level);
            if (p != null) {
                p.moveTo(lBase.getX() + 2.5, lBase.getY(), lBase.getZ() + 1.5 + i * 0.6, 0, 0);
                level.addFreshEntity(p);
            }
        }
        Pig babe = EntityType.PIG.create(level);
        if (babe != null) {
            babe.setCustomName(Component.literal("Babe"));
            babe.moveTo(lBase.getX() + 3.0, lBase.getY(), lBase.getZ() + 4.0, 0, 0);
            level.addFreshEntity(babe);
        }
        Pig babyPig = EntityType.PIG.create(level);
        if (babyPig != null) {
            babyPig.setBaby(true);
            babyPig.moveTo(lBase.getX() + 3.5, lBase.getY(), lBase.getZ() + 3.5, 0, 0);
            level.addFreshEntity(babyPig);
        }
        Wolf wolf = EntityType.WOLF.create(level);
        if (wolf != null) {
            wolf.tame(player);
            wolf.moveTo(lBase.getX() - 2.0, lBase.getY(), lBase.getZ() + 2.5, 0, 0);
            level.addFreshEntity(wolf);
        }

        EarthlingEntity e = resetEarthlingAt(level, player, lBase, activeChestPos);
        if (e == null) return;
        e.getEarthlingInventory().getHandler().setStackInSlot(0, new ItemStack(Items.SHEARS));
        e.syncHeldTool();

        TaskSettings s = e.getTaskSettings();
        s.setMode(EarthlingTaskMode.LIVESTOCK);
        s.setBaseRadius(10);
        s.setLivestockMaxPerSpecies(2);
        s.setLivestockCullExcess(true);
        s.setLivestockCullAbove(2);
        s.setTaskRunning(true);
        e.applyTaskSettings(s);

        player.teleportTo(level, lBase.getX() + 0.5, lBase.getY() + 3.5, lBase.getZ() - 4.5, 0.0F, 26.0F);
    }

    private static void logLivestockResults(MinecraftServer server) {
        ServerLevel level = server.overworld();
        BlockPos lBase = STAGE_BASE.offset(80, 0, 0);
        AABB box = new AABB(lBase).inflate(12);

        int shearedSheep = (int) level.getEntitiesOfClass(Sheep.class, box).stream().filter(Sheep::isSheared).count();
        boolean babeAlive = level.getEntitiesOfClass(Pig.class, box).stream().anyMatch(Pig::hasCustomName);
        boolean babyAlive = level.getEntitiesOfClass(Pig.class, box).stream().anyMatch(Pig::isBaby);
        long adultUnnamedPigs = level.getEntitiesOfClass(Pig.class, box).stream()
                .filter(p -> !p.isBaby() && !p.hasCustomName() && p.isAlive()).count();
        boolean wolfAlive = level.getEntitiesOfClass(Wolf.class, box).stream().anyMatch(Wolf::isAlive);

        int milkBuckets = 0, porkchops = 0, woolCount = 0;
        if (level.getBlockEntity(activeChestPos) instanceof ChestBlockEntity cbe) {
            for (int i = 0; i < cbe.getContainerSize(); i++) {
                ItemStack st = cbe.getItem(i);
                if (st.is(Items.MILK_BUCKET)) milkBuckets += st.getCount();
                if (st.is(Items.PORKCHOP)) porkchops += st.getCount();
                if (st.is(Items.WHITE_WOOL)) woolCount += st.getCount();
            }
        }
        LOGGER.info("SIM_VERIFY_LIVESTOCK: shearedSheep={}, milkBuckets={}, wool={}, porkchops={}, adultUnnamedPigs={}, babeAlive={}, babyAlive={}, wolfAlive={}",
                shearedSheep, milkBuckets, woolCount, porkchops, adultUnnamedPigs, babeAlive, babyAlive, wolfAlive);
    }

    private static void startCaptureEdgeCaseTest(MinecraftServer server, java.util.UUID playerUuid) {
        ServerPlayer player = server.getPlayerList().getPlayer(playerUuid);
        if (player == null) return;
        ServerLevel level = player.serverLevel();
        BlockPos mBase = STAGE_BASE.offset(120, 0, 0);
        clearPlatform(level, mBase, 12, 12);

        activeChestPos = mBase.offset(-2, 0, 0);
        level.setBlockAndUpdate(activeChestPos, Blocks.CHEST.defaultBlockState());

        BlockPos penPos = mBase.offset(-6, 0, 4);
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if (Math.abs(dx) == 2 || Math.abs(dz) == 2) {
                    if (!(dx == 0 && dz == -2)) {
                        level.setBlockAndUpdate(penPos.offset(dx, 0, dz), Blocks.OAK_FENCE.defaultBlockState());
                    }
                }
            }
        }

        Cow penCow = EntityType.COW.create(level);
        if (penCow != null) {
            penCow.moveTo(penPos.getX() + 0.5, penPos.getY(), penPos.getZ() + 0.5, 0, 0);
            level.addFreshEntity(penCow);
        }

        Sheep dolly = EntityType.SHEEP.create(level);
        if (dolly != null) {
            dolly.setCustomName(Component.literal("Dolly"));
            dolly.moveTo(mBase.getX() + 4.5, mBase.getY(), mBase.getZ() + 2.5, 0, 0);
            level.addFreshEntity(dolly);
        }

        Cow wildCow = EntityType.COW.create(level);
        if (wildCow != null) {
            wildCow.moveTo(mBase.getX() + 2.5, mBase.getY(), mBase.getZ() + 0.5, 0, 0);
            level.addFreshEntity(wildCow);
        }

        EarthlingEntity e = resetEarthlingAt(level, player, mBase, activeChestPos);
        if (e == null) return;
        e.getEarthlingInventory().getHandler().setStackInSlot(0, new ItemStack(ModItems.MOB_CAPTURE_ORB.get()));

        TaskSettings s = e.getTaskSettings();
        s.setMode(EarthlingTaskMode.CAPTURE);
        s.setBaseRadius(14);
        s.setCaptureReleaseAtPen(true);
        s.setCapturePassive(true);
        s.setCaptureNeutral(false);
        s.setCaptureHostile(false);
        s.setSecondaryPoint(penPos.getX(), penPos.getY(), penPos.getZ());
        s.setTaskRunning(true);
        e.applyTaskSettings(s);

        player.teleportTo(level, mBase.getX() - 1.5, mBase.getY() + 4.5, mBase.getZ() - 5.5, 18.0F, 26.0F);
    }

    private static void logCaptureResults(MinecraftServer server) {
        ServerLevel level = server.overworld();
        BlockPos mBase = STAGE_BASE.offset(120, 0, 0);
        BlockPos penPos = mBase.offset(-6, 0, 4);
        int cowsInPen = level.getEntitiesOfClass(Cow.class, new AABB(penPos).inflate(5.0)).size();
        boolean dollyUntouched = level.getEntitiesOfClass(Sheep.class, new AABB(mBase).inflate(15.0))
                .stream().anyMatch(s -> s.hasCustomName() && s.distanceToSqr(penPos.getX() + 0.5, penPos.getY(), penPos.getZ() + 0.5) > 25.0);
        EarthlingEntity e = level.getEntity(entityId) instanceof EarthlingEntity ent ? ent : null;
        boolean emptyOrbReturned = e != null && e.getEarthlingInventory().findSlot(
                st -> st.getItem() instanceof MobCaptureOrbItem && !MobCaptureOrbItem.hasCapturedMob(st)) >= 0;

        LOGGER.info("SIM_VERIFY_CAPTURE: cowsInPen={}, dollyUntouched={}, emptyOrbReturned={}, carriedEmpty={}",
                cowsInPen, dollyUntouched, emptyOrbReturned,
                e != null && e.getCarriedCaptureOrb().isEmpty());
    }

    private static void startNoOrbPauseEdgeCase(MinecraftServer server, java.util.UUID playerUuid) {
        ServerPlayer player = server.getPlayerList().getPlayer(playerUuid);
        if (player == null) return;
        ServerLevel level = player.serverLevel();
        BlockPos mBase = STAGE_BASE.offset(120, 0, 0);

        Cow wildCow2 = EntityType.COW.create(level);
        if (wildCow2 != null) {
            wildCow2.moveTo(mBase.getX() + 5.5, mBase.getY(), mBase.getZ() + 0.5, 0, 0);
            level.addFreshEntity(wildCow2);
        }
        if (level.getEntity(entityId) instanceof EarthlingEntity e) {
            for (int i = 0; i < 12; i++) {
                e.getEarthlingInventory().getHandler().setStackInSlot(i, ItemStack.EMPTY);
            }
            e.setCarriedCaptureOrb(ItemStack.EMPTY);
        }
    }

    private static void logNoOrbPauseResult(MinecraftServer server) {
        ServerLevel level = server.overworld();
        EarthlingEntity e = level.getEntity(entityId) instanceof EarthlingEntity ent ? ent : null;
        LOGGER.info("SIM_VERIFY_NO_ORB_PAUSE: workState={}", e != null ? e.getWorkState() : null);
    }

    private static void startBaseSimRestTest(MinecraftServer server, java.util.UUID playerUuid) {
        ServerPlayer player = server.getPlayerList().getPlayer(playerUuid);
        if (player == null) return;
        ServerLevel level = player.serverLevel();
        BlockPos rBase = STAGE_BASE.offset(160, 0, 0);
        clearPlatform(level, rBase, 6, 6);

        activeChestPos = rBase.offset(-2, 0, 0);
        level.setBlockAndUpdate(activeChestPos, Blocks.CHEST.defaultBlockState());
        BlockPos campfire = rBase.offset(0, 0, 2);
        level.setBlockAndUpdate(campfire, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true));

        EarthlingEntity e = resetEarthlingAt(level, player, rBase, activeChestPos);
        if (e == null) return;
        e.setMood(60.0f);
        moodBeforeRest = 60.0f;

        TaskSettings s = e.getTaskSettings();
        s.setMode(EarthlingTaskMode.BASE_SIM);
        s.setBaseRadius(10);
        s.setSimEnableFarm(true);
        s.setSimEnableCook(true);
        s.setSimEnableLivestock(true);
        s.setSimEnableCapture(false);
        s.setTaskRunning(true);
        e.applyTaskSettings(s);

        player.teleportTo(level, rBase.getX() + 0.5, rBase.getY() + 1.5, rBase.getZ() - 3.0, 0.0F, 14.0F);
    }

    private static void logBaseSimRestResults(MinecraftServer server) {
        ServerLevel level = server.overworld();
        EarthlingEntity e = level.getEntity(entityId) instanceof EarthlingEntity ent ? ent : null;
        LOGGER.info("SIM_VERIFY_BASE_SIM_REST: workState={}, simActivity={}, moodBefore={}, moodAfter={}",
                e != null ? e.getWorkState() : null,
                e != null ? e.getSimActivity() : null,
                moodBeforeRest,
                e != null ? e.getMood() : null);
    }

    private static void startAllianceGuardTest(MinecraftServer server, java.util.UUID playerUuid) {
        ServerPlayer player = server.getPlayerList().getPlayer(playerUuid);
        if (player == null) return;
        ServerLevel level = player.serverLevel();
        BlockPos aBase = STAGE_BASE.offset(200, 0, 0);
        clearPlatform(level, aBase, 8, 8);

        activeChestPos = aBase.offset(-3, 0, 0);
        level.setBlockAndUpdate(activeChestPos, Blocks.CHEST.defaultBlockState());

        EarthlingEntity e = resetEarthlingAt(level, player, aBase, activeChestPos);
        if (e == null) return;
        e.setNoAi(true);
        TaskSettings s = e.getTaskSettings();
        s.setMode(EarthlingTaskMode.IDLE_FOLLOW);
        s.setTaskRunning(false);
        e.applyTaskSettings(s);
        earthlingHealthBeforeGuard = e.getHealth();

        // 1. Tamed wolf (OwnableEntity) owned by the same player
        Wolf wolf = EntityType.WOLF.create(level);
        if (wolf != null) {
            wolf.moveTo(aBase.getX() - 1.5, aBase.getY(), aBase.getZ() + 1.5, 0, 0);
            wolf.tame(player);
            level.addFreshEntity(wolf);
            wolfId = wolf.getId();
        }

        // 2. Simulated third-party summon with PersistentData OwnerUUID + aggressive target goal
        IronGolem summon = EntityType.IRON_GOLEM.create(level);
        if (summon != null) {
            summon.moveTo(aBase.getX() + 2.0, aBase.getY(), aBase.getZ() + 0.5, 90.0F, 0.0F);
            summon.getPersistentData().putUUID("OwnerUUID", player.getUUID());
            summon.targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(summon, EarthlingEntity.class, false));
            level.addFreshEntity(summon);
            summon.setTarget(e);
            summonId = summon.getId();
        }

        // 3. Unowned hostile/neutral mob in a fenced pen outside summon aggro range to verify unowned mobs CAN still target Earthlings
        BlockPos zPos = aBase.offset(0, 0, 20);
        clearPlatform(level, zPos, 2, 2);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx != 0 || dz != 0) {
                    level.setBlockAndUpdate(zPos.offset(dx, 0, dz), Blocks.OAK_FENCE.defaultBlockState());
                }
            }
        }
        IronGolem unownedMob = EntityType.IRON_GOLEM.create(level);
        if (unownedMob != null) {
            unownedMob.moveTo(zPos.getX() + 0.5, zPos.getY(), zPos.getZ() + 0.5, 0, 0);
            unownedMob.targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(unownedMob, EarthlingEntity.class, false));
            level.addFreshEntity(unownedMob);
            unownedMob.setTarget(e);
            hostileZombieId = unownedMob.getId();
        }

        level.setBlockAndUpdate(aBase.offset(0, 0, -2), Blocks.TORCH.defaultBlockState());
        level.setBlockAndUpdate(aBase.offset(2, 0, -2), Blocks.TORCH.defaultBlockState());
        level.setBlockAndUpdate(aBase.offset(-2, 0, -2), Blocks.TORCH.defaultBlockState());

        player.teleportTo(level, aBase.getX() + 0.5, aBase.getY() + 1.8, aBase.getZ() - 4.5, 0.0F, 14.0F);
    }

    private static void logAllianceGuardResults(MinecraftServer server) {
        ServerLevel level = server.overworld();
        EarthlingEntity e = level.getEntity(entityId) instanceof EarthlingEntity ent ? ent : null;
        IronGolem summon = level.getEntity(summonId) instanceof IronGolem g ? g : null;
        Wolf wolf = level.getEntity(wolfId) instanceof Wolf w ? w : null;
        IronGolem unownedMob = level.getEntity(hostileZombieId) instanceof IronGolem g ? g : null;

        boolean earthlingAlliedToWolf = e != null && wolf != null && e.isAlliedTo(wolf);
        boolean earthlingAlliedToSummon = e != null && summon != null && e.isAlliedTo(summon);
        boolean summonTargetCleared = summon != null && summon.getTarget() == null;
        boolean unownedTargetAllowed = unownedMob != null && unownedMob.getTarget() == e;

        LOGGER.info("SIM_VERIFY_ALLIANCE_GUARD: healthBefore={}, healthAfter={}, earthlingAlliedToWolf={}, earthlingAlliedToSummon={}, summonTargetCleared={}, unownedTargetAllowed={}",
                earthlingHealthBeforeGuard,
                e != null ? e.getHealth() : null,
                earthlingAlliedToWolf,
                earthlingAlliedToSummon,
                summonTargetCleared,
                unownedTargetAllowed);
    }

    private static BlockPos storageWheatChest;
    private static BlockPos storageIronChest;
    private static BlockPos storageCobbleChest;

    private static void startManageStorageTest(MinecraftServer server, java.util.UUID playerUuid) {
        ServerPlayer player = server.getPlayerList().getPlayer(playerUuid);
        if (player == null) return;
        ServerLevel level = player.serverLevel();
        // Discard mobs from previous alliance guard test so they don't teleport into storage showcase
        for (int id : new int[]{wolfId, summonId, hostileZombieId}) {
            if (id >= 0) {
                net.minecraft.world.entity.Entity old = level.getEntity(id);
                if (old != null) old.discard();
            }
        }
        BlockPos sBase = STAGE_BASE.offset(280, 0, 0);
        clearPlatform(level, sBase, 8, 8);

        // Input chest linked to Earthling
        activeChestPos = sBase.offset(-3, 0, 0);
        level.setBlockAndUpdate(activeChestPos, Blocks.CHEST.defaultBlockState());
        if (level.getBlockEntity(activeChestPos) instanceof ChestBlockEntity cbe) {
            cbe.setItem(0, new ItemStack(Items.WHEAT, 24));
            cbe.setItem(1, new ItemStack(Items.IRON_INGOT, 16));
            cbe.setItem(2, new ItemStack(Items.COBBLESTONE, 10));
        }

        // Destination Chest 1: Wheat Item Frame
        storageWheatChest = sBase.offset(2, 0, -2);
        level.setBlockAndUpdate(storageWheatChest, Blocks.CHEST.defaultBlockState());
        net.minecraft.world.entity.decoration.ItemFrame wheatFrame = new net.minecraft.world.entity.decoration.ItemFrame(
                level, storageWheatChest.south(), Direction.SOUTH);
        wheatFrame.setItem(new ItemStack(Items.WHEAT), false);
        level.addFreshEntity(wheatFrame);

        // Destination Chest 2: Iron Ingot Item Frame
        storageIronChest = sBase.offset(2, 0, 2);
        level.setBlockAndUpdate(storageIronChest, Blocks.CHEST.defaultBlockState());
        net.minecraft.world.entity.decoration.ItemFrame ironFrame = new net.minecraft.world.entity.decoration.ItemFrame(
                level, storageIronChest.north(), Direction.NORTH);
        ironFrame.setItem(new ItemStack(Items.IRON_INGOT), false);
        level.addFreshEntity(ironFrame);

        // Destination Chest 3: Existing cobblestone partial stack
        storageCobbleChest = sBase.offset(4, 0, 0);
        level.setBlockAndUpdate(storageCobbleChest, Blocks.CHEST.defaultBlockState());
        if (level.getBlockEntity(storageCobbleChest) instanceof ChestBlockEntity cbe) {
            cbe.setItem(0, new ItemStack(Items.COBBLESTONE, 20));
        }

        // Loose drop on floor
        net.minecraft.world.entity.item.ItemEntity drop = new net.minecraft.world.entity.item.ItemEntity(
                level, sBase.getX() + 0.5, sBase.getY() + 0.5, sBase.getZ() + 1.5,
                new ItemStack(Items.IRON_INGOT, 8));
        drop.setDefaultPickUpDelay();
        drop.setPickUpDelay(0);
        level.addFreshEntity(drop);

        EarthlingEntity e = resetEarthlingAt(level, player, sBase, activeChestPos);
        if (e == null) return;
        e.setNoAi(false);
        TaskSettings s = e.getTaskSettings();
        s.setMode(EarthlingTaskMode.MANAGE_STORAGE);
        s.setBaseRadius(10);
        s.setStorageConsolidate(true);
        s.setStorageCollectWorkChests(false);
        s.setStoragePickUpDrops(true);
        s.setTaskRunning(true);
        e.applyTaskSettings(s);

        level.setBlockAndUpdate(sBase.offset(0, 0, -4), Blocks.TORCH.defaultBlockState());
        player.teleportTo(level, sBase.getX() + 0.5, sBase.getY() + 2.2, sBase.getZ() - 5.5, 0.0F, 18.0F);
    }

    private static void logManageStorageResults(MinecraftServer server) {
        ServerLevel level = server.overworld();
        int wheatMoved = countItemInChest(level, storageWheatChest, Items.WHEAT);
        int ironMoved = countItemInChest(level, storageIronChest, Items.IRON_INGOT);
        int cobbleMerged = countItemInChest(level, storageCobbleChest, Items.COBBLESTONE);
        int inputRemaining = countItemInChest(level, activeChestPos, Items.WHEAT)
                + countItemInChest(level, activeChestPos, Items.IRON_INGOT)
                + countItemInChest(level, activeChestPos, Items.COBBLESTONE);
        LOGGER.info("SIM_VERIFY_MANAGE_STORAGE: wheatMoved={}, ironMoved={}, cobbleMerged={}, inputRemaining={}",
                wheatMoved, ironMoved, cobbleMerged, inputRemaining);
    }

    private static int countItemInChest(ServerLevel level, BlockPos pos, net.minecraft.world.item.Item item) {
        if (pos == null || !(level.getBlockEntity(pos) instanceof ChestBlockEntity cbe)) return 0;
        int total = 0;
        for (int i = 0; i < cbe.getContainerSize(); i++) {
            ItemStack s = cbe.getItem(i);
            if (!s.isEmpty() && s.is(item)) total += s.getCount();
        }
        return total;
    }

    private static void buildFencedPen(ServerLevel level, BlockPos center, int halfSize, boolean withGate) {
        for (int dx = -halfSize; dx <= halfSize; dx++) {
            for (int dz = -halfSize; dz <= halfSize; dz++) {
                boolean onPerimeter = Math.abs(dx) == halfSize || Math.abs(dz) == halfSize;
                if (!onPerimeter) continue;
                BlockPos p = center.offset(dx, 0, dz);
                if (withGate && dx == 0 && dz == -halfSize) {
                    level.setBlockAndUpdate(p, Blocks.OAK_FENCE_GATE.defaultBlockState().setValue(FenceGateBlock.OPEN, false));
                } else {
                    level.setBlockAndUpdate(p, Blocks.OAK_FENCE.defaultBlockState());
                }
            }
        }
    }

    private static void startBarnGateTest(MinecraftServer server, java.util.UUID playerUuid) {
        ServerPlayer player = server.getPlayerList().getPlayer(playerUuid);
        if (player == null) return;
        ServerLevel level = player.serverLevel();
        level.setDayTime(6000L);
        BlockPos bBase = STAGE_BASE.offset(240, 0, 0);
        clearPlatform(level, bBase, 10, 10);

        buildFencedPen(level, bBase, 3, true);

        // Chest outside the pen
        activeChestPos = bBase.offset(-2, 0, -5);
        level.setBlockAndUpdate(activeChestPos, Blocks.CHEST.defaultBlockState());
        if (level.getBlockEntity(activeChestPos) instanceof ChestBlockEntity cbe) {
            cbe.clearContent();
            cbe.setItem(0, new ItemStack(Items.BUCKET, 2));
        }

        // Spawn cows & sheep inside the pen, including one right next to the inside of the gate
        Cow gateCow = EntityType.COW.create(level);
        if (gateCow != null) {
            gateCow.moveTo(bBase.getX() + 0.5, bBase.getY(), bBase.getZ() - 1.7, 180.0F, 0.0F);
            level.addFreshEntity(gateCow);
        }
        Sheep sheep = EntityType.SHEEP.create(level);
        if (sheep != null) {
            sheep.moveTo(bBase.getX() + 1.5, bBase.getY(), bBase.getZ() + 1.0, 0.0F, 0.0F);
            level.addFreshEntity(sheep);
        }

        // Earthling starts outside the closed gate
        EarthlingEntity e = resetEarthlingAt(level, player, bBase.offset(0, 0, -5), activeChestPos);
        if (e == null) return;
        e.setNoAi(false);
        e.getEarthlingInventory().getHandler().setStackInSlot(0, new ItemStack(Items.SHEARS));
        e.syncHeldTool();

        TaskSettings s = e.getTaskSettings();
        s.setMode(EarthlingTaskMode.LIVESTOCK);
        s.setBaseRadius(10);
        s.setLivestockMaxPerSpecies(4);
        s.setLivestockCullExcess(false);
        s.setTaskRunning(true);
        e.applyTaskSettings(s);

        level.setBlockAndUpdate(bBase.offset(2, 0, -5), Blocks.TORCH.defaultBlockState());
        player.teleportTo(level, bBase.getX() + 4.5, bBase.getY() + 3.5, bBase.getZ() - 6.5, 35.0F, 26.0F);
    }

    private static void logBarnGateResults(MinecraftServer server) {
        ServerLevel level = server.overworld();
        BlockPos bBase = STAGE_BASE.offset(240, 0, 0);
        BlockPos gatePos = bBase.offset(0, 0, -3);
        boolean gateClosed = level.getBlockState(gatePos).getBlock() instanceof FenceGateBlock
                && !level.getBlockState(gatePos).getValue(FenceGateBlock.OPEN);

        AABB insideBox = new AABB(
                bBase.getX() - 2.5, bBase.getY() - 1, bBase.getZ() - 2.5,
                bBase.getX() + 3.5, bBase.getY() + 3, bBase.getZ() + 3.5
        );
        AABB outerBox = new AABB(bBase).inflate(12);
        long animalsInside = level.getEntitiesOfClass(Cow.class, insideBox).size()
                + level.getEntitiesOfClass(Sheep.class, insideBox).size();
        long animalsTotal = level.getEntitiesOfClass(Cow.class, outerBox).size()
                + level.getEntitiesOfClass(Sheep.class, outerBox).size();
        boolean earthlingInside = !level.getEntitiesOfClass(EarthlingEntity.class, insideBox).isEmpty();
        int sheared = (int) level.getEntitiesOfClass(Sheep.class, insideBox).stream().filter(Sheep::isSheared).count();
        int milk = countItemInChest(level, activeChestPos, Items.MILK_BUCKET);

        LOGGER.info("SIM_VERIFY_BARN_GATE: earthlingInside={}, gateClosed={}, animalsInside={}/{}, sheared={}, milk={}",
                earthlingInside, gateClosed, animalsInside, animalsTotal, sheared, milk);
    }

    private static void startFenceVaultTest(MinecraftServer server, java.util.UUID playerUuid) {
        ServerPlayer player = server.getPlayerList().getPlayer(playerUuid);
        if (player == null) return;
        ServerLevel level = player.serverLevel();
        level.setDayTime(6000L);
        BlockPos fBase = STAGE_BASE.offset(280, 0, 0);
        clearPlatform(level, fBase, 10, 10);

        // Solid fence perimeter with NO gate
        buildFencedPen(level, fBase, 3, false);

        activeChestPos = fBase.offset(-2, 0, -5);
        level.setBlockAndUpdate(activeChestPos, Blocks.CHEST.defaultBlockState());

        Sheep sheep = EntityType.SHEEP.create(level);
        if (sheep != null) {
            sheep.moveTo(fBase.getX() + 0.5, fBase.getY(), fBase.getZ() + 0.5, 0.0F, 0.0F);
            level.addFreshEntity(sheep);
        }

        // Earthling starts right outside the solid fence
        EarthlingEntity e = resetEarthlingAt(level, player, fBase.offset(0, 0, -4), activeChestPos);
        if (e == null) return;
        e.setNoAi(false);
        e.getEarthlingInventory().getHandler().setStackInSlot(0, new ItemStack(Items.SHEARS));
        e.syncHeldTool();

        TaskSettings s = e.getTaskSettings();
        s.setMode(EarthlingTaskMode.LIVESTOCK);
        s.setBaseRadius(10);
        s.setLivestockMaxPerSpecies(4);
        s.setLivestockCullExcess(false);
        s.setTaskRunning(true);
        e.applyTaskSettings(s);

        level.setBlockAndUpdate(fBase.offset(2, 0, -5), Blocks.TORCH.defaultBlockState());
        player.teleportTo(level, fBase.getX() + 4.0, fBase.getY() + 3.5, fBase.getZ() - 6.0, 35.0F, 26.0F);
    }

    private static void logFenceVaultResults(MinecraftServer server) {
        ServerLevel level = server.overworld();
        BlockPos fBase = STAGE_BASE.offset(280, 0, 0);
        AABB insideBox = new AABB(
                fBase.getX() - 2.5, fBase.getY() - 1, fBase.getZ() - 2.5,
                fBase.getX() + 3.5, fBase.getY() + 3, fBase.getZ() + 3.5
        );
        boolean earthlingInside = !level.getEntitiesOfClass(EarthlingEntity.class, insideBox).isEmpty();
        int sheared = (int) level.getEntitiesOfClass(Sheep.class, insideBox).stream().filter(Sheep::isSheared).count();
        long sheepInside = level.getEntitiesOfClass(Sheep.class, insideBox).size();
        LOGGER.info("SIM_VERIFY_FENCE_VAULT: earthlingInside={}, sheepInside={}, sheared={}",
                earthlingInside, sheepInside, sheared);
    }

    private static BlockPos blacksmithBlastPos = null;
    private static BlockPos blacksmithMinerChestPos = null;
    private static int blacksmithSecondaryId = -1;

    private static void startBlacksmithEdgeCaseTest(MinecraftServer server, java.util.UUID playerUuid) {
        ServerPlayer player = server.getPlayerList().getPlayer(playerUuid);
        if (player == null) return;
        ServerLevel level = player.serverLevel();
        level.setDayTime(6000L);
        BlockPos bBase = STAGE_BASE.offset(320, 0, 0);
        clearPlatform(level, bBase, 10, 10);

        activeChestPos = bBase.offset(-2, 0, 1);
        level.setBlockAndUpdate(activeChestPos, Blocks.CHEST.defaultBlockState());
        if (level.getBlockEntity(activeChestPos) instanceof ChestBlockEntity cbe) {
            cbe.clearContent();
            cbe.setItem(0, new ItemStack(Items.RAW_IRON, 4));
            cbe.setItem(1, new ItemStack(Items.COAL, 12));
            cbe.setItem(2, new ItemStack(Items.OAK_LOG, 4));
            cbe.setItem(3, new ItemStack(Items.COBBLESTONE, 8));
            cbe.setItem(4, new ItemStack(Items.IRON_INGOT, 12));
            cbe.setItem(5, new ItemStack(Items.STICK, 6));

            ItemStack wornPick = new ItemStack(Items.IRON_PICKAXE);
            wornPick.setDamageValue(wornPick.getMaxDamage() - 1);
            var effHolder = level.registryAccess()
                    .lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
                    .getOrThrow(net.minecraft.world.item.enchantment.Enchantments.EFFICIENCY);
            wornPick.enchant(effHolder, 2);
            cbe.setItem(6, wornPick);
            cbe.setChanged();
        }

        blacksmithBlastPos = bBase.offset(0, 0, 2);
        level.setBlockAndUpdate(blacksmithBlastPos, Blocks.BLAST_FURNACE.defaultBlockState());
        level.setBlockAndUpdate(bBase.offset(2, 0, 2),
                com.greenmine.hearthling.registry.ModBlocks.EARTHLING_ANVIL.get().defaultBlockState());
        level.setBlockAndUpdate(bBase.offset(-2, 0, 2), Blocks.CRAFTING_TABLE.defaultBlockState());

        // Spawn a companion Miner Earthling registered in the player's settlement with an isolated chest (> 6 blocks away)
        blacksmithMinerChestPos = bBase.offset(7, 0, 1);
        level.setBlockAndUpdate(blacksmithMinerChestPos, Blocks.CHEST.defaultBlockState());
        if (level.getBlockEntity(blacksmithMinerChestPos) instanceof ChestBlockEntity mcbe) {
            mcbe.clearContent();
            mcbe.setChanged();
        }
        var settlement = com.greenmine.hearthling.settlement.SettlementSavedData.get(server).getOrCreate(playerUuid);
        EarthlingEntity miner = ModEntities.EARTHLING.get().create(level);
        if (miner != null) {
            miner.moveTo(bBase.getX() + 4.5, bBase.getY(), bBase.getZ() + 0.5, 180.0F, 0.0F);
            miner.setOwnerUuid(player.getUUID());
            miner.setCustomName(Component.literal("ForgeBuddy"));
            miner.setLinkedChest(blacksmithMinerChestPos, level.dimension().location().toString());
            TaskSettings ms = miner.getTaskSettings();
            ms.setMode(EarthlingTaskMode.MINE);
            ms.setTaskRunning(false);
            miner.applyTaskSettings(ms);
            ItemStack damagedMinerAxe = new ItemStack(Items.IRON_AXE);
            damagedMinerAxe.setDamageValue(100);
            miner.getEarthlingInventory().getHandler().setStackInSlot(0, damagedMinerAxe);
            miner.syncHeldTool();
            level.addFreshEntity(miner);
            blacksmithSecondaryId = miner.getId();
            com.greenmine.hearthling.settlement.EarthlingRecord rec = null;
            for (var existing : settlement.getEarthlings()) {
                if ("ForgeBuddy".equals(existing.getName())) {
                    rec = existing;
                    break;
                }
            }
            if (rec == null) {
                rec = settlement.createNamedEarthling("ForgeBuddy", 32);
            }
            if (rec != null) {
                rec.setStatus(com.greenmine.hearthling.settlement.EarthlingRecord.Status.ACTIVE);
                rec.setActiveEntityId(miner.getUUID());
                com.greenmine.hearthling.settlement.SettlementSavedData.get(server).setDirty();
            }
        }

        EarthlingEntity e = resetEarthlingAt(level, player, bBase, activeChestPos);
        if (e == null) return;
        e.setNoAi(false);
        TaskSettings s = e.getTaskSettings();
        s.setMode(EarthlingTaskMode.BLACKSMITH);
        s.setBaseRadius(10);
        s.setSmeltItemFilter(CookItemFilter.ANY);
        s.setBlacksmithMaterialFilter(com.greenmine.hearthling.settlement.BlacksmithMaterialFilter.DEFAULT);
        s.setTaskRunning(true);
        e.applyTaskSettings(s);

        level.setBlockAndUpdate(bBase.offset(0, 0, -2), Blocks.TORCH.defaultBlockState());
        player.teleportTo(level, bBase.getX() + 0.5, bBase.getY() + 2.5, bBase.getZ() - 4.0, 0.0F, 22.0F);
    }

    private static void logBlacksmithResults(MinecraftServer server) {
        ServerLevel level = server.overworld();
        int charcoal = countItemInChest(level, activeChestPos, Items.CHARCOAL);
        int stone = countItemInChest(level, activeChestPos, Items.STONE);
        int logsLeft = countItemInChest(level, activeChestPos, Items.OAK_LOG);
        int cobbleLeft = countItemInChest(level, activeChestPos, Items.COBBLESTONE);
        int ingotsInForgeChest = countItemInChest(level, activeChestPos, Items.IRON_INGOT);
        int ironInMinerChest = countItemInChest(level, blacksmithMinerChestPos, Items.IRON_PICKAXE);

        boolean pickRepairedAndEnchanted = false;
        if (level.getBlockEntity(activeChestPos) instanceof ChestBlockEntity cbe) {
            for (int i = 0; i < cbe.getContainerSize(); i++) {
                ItemStack st = cbe.getItem(i);
                if (st.is(Items.IRON_PICKAXE) && st.getDamageValue() < st.getMaxDamage() - 2 && st.isEnchanted()) {
                    pickRepairedAndEnchanted = true;
                }
            }
        }
        int blastIn = level.getBlockEntity(blacksmithBlastPos) instanceof net.minecraft.world.level.block.entity.BlastFurnaceBlockEntity bf
                ? bf.getItem(0).getCount() : 0;
        int blastOut = level.getBlockEntity(blacksmithBlastPos) instanceof net.minecraft.world.level.block.entity.BlastFurnaceBlockEntity bf
                ? bf.getItem(2).getCount() : 0;

        boolean buddyAxeRepaired = false;
        if (level.getEntity(blacksmithSecondaryId) instanceof EarthlingEntity miner) {
            var invHandler = miner.getEarthlingInventory().getHandler();
            for (int i = 0; i < invHandler.getSlots(); i++) {
                ItemStack st = invHandler.getStackInSlot(i);
                if (st.is(Items.IRON_AXE) && !st.isDamaged()) {
                    buddyAxeRepaired = true;
                    break;
                }
            }
            var settlement = com.greenmine.hearthling.settlement.SettlementSavedData.get(server).getIfPresent(miner.getOwnerUuid());
            if (settlement != null) {
                var rec = settlement.findEarthlingByEntityId(miner.getUUID());
                if (rec != null) {
                    rec.setStatus(com.greenmine.hearthling.settlement.EarthlingRecord.Status.STORED);
                    rec.setActiveEntityId(null);
                    com.greenmine.hearthling.settlement.SettlementSavedData.get(server).setDirty();
                }
            }
            miner.discard();
        }
        LOGGER.info("SIM_VERIFY_BLACKSMITH: pickRepairedAndEnchanted={}, buddyAxeRepaired={}, craftedPickForMinerChest={}, ingotsInForgeChest={}, blastIn={}, blastOut={}, charcoal={}, stone={}, logsLeft={}, cobbleLeft={}",
                pickRepairedAndEnchanted, buddyAxeRepaired, ironInMinerChest, ingotsInForgeChest, blastIn, blastOut, charcoal, stone, logsLeft, cobbleLeft);
    }

    private static boolean fishingBobberObserved = false;

    private static void startFishingTest(MinecraftServer server, java.util.UUID playerUuid) {
        ServerPlayer player = server.getPlayerList().getPlayer(playerUuid);
        if (player == null) return;
        ServerLevel level = player.serverLevel();
        level.setDayTime(6000L);
        BlockPos fBase = STAGE_BASE.offset(360, 0, 0);
        clearPlatform(level, fBase, 10, 10);
        for (EarthlingEntity old : level.getEntitiesOfClass(EarthlingEntity.class, new AABB(fBase).inflate(12))) {
            old.discard();
        }
        if (entityId >= 0 && level.getEntity(entityId) instanceof EarthlingEntity prev) {
            prev.discard();
        }
        entityId = -1;
        fishingBobberObserved = false;

        // Carve 7x2x7 open-water pond at z = 1..7, x = -3..3
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = 1; dz <= 7; dz++) {
                level.setBlockAndUpdate(fBase.offset(dx, -3, dz), Blocks.STONE.defaultBlockState());
                level.setBlockAndUpdate(fBase.offset(dx, -2, dz), Blocks.WATER.defaultBlockState());
                level.setBlockAndUpdate(fBase.offset(dx, -1, dz), Blocks.WATER.defaultBlockState());
            }
        }
        // Build oak plank pier edge at z = 0
        for (int dx = -2; dx <= 2; dx++) {
            level.setBlockAndUpdate(fBase.offset(dx, -1, 0), Blocks.OAK_PLANKS.defaultBlockState());
        }

        activeChestPos = fBase.offset(-2, 0, -1);
        level.setBlockAndUpdate(activeChestPos, Blocks.CHEST.defaultBlockState());
        if (level.getBlockEntity(activeChestPos) instanceof ChestBlockEntity cbe) {
            cbe.clearContent();
            ItemStack rod = new ItemStack(Items.FISHING_ROD);
            var lureHolder = level.registryAccess()
                    .lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
                    .getOrThrow(net.minecraft.world.item.enchantment.Enchantments.LURE);
            var luckHolder = level.registryAccess()
                    .lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
                    .getOrThrow(net.minecraft.world.item.enchantment.Enchantments.LUCK_OF_THE_SEA);
            rod.enchant(lureHolder, 3);
            rod.enchant(luckHolder, 3);
            cbe.setItem(0, rod);
            cbe.setChanged();
        }

        EarthlingEntity e = resetEarthlingAt(level, player, fBase.offset(0, 0, -1), activeChestPos);
        if (e == null) return;
        e.setNoAi(false);
        e.applyMovementAndDefenseTiers(3, 0);
        e.setActiveWorkRole(com.greenmine.hearthling.settlement.WorkAreaType.FISHING);
        TaskSettings s = e.getTaskSettings();
        s.setMode(EarthlingTaskMode.FISH);
        s.setBaseRadius(10);
        s.setTaskRunning(true);
        e.applyTaskSettings(s);

        level.setBlockAndUpdate(fBase.offset(1, 0, -1), Blocks.TORCH.defaultBlockState());
        player.teleportTo(level, fBase.getX() - 3.6, fBase.getY() + 1.8, fBase.getZ() + 4.4, -140.0F, 18.0F);
    }

    private static void logFishingResults(MinecraftServer server) {
        ServerLevel level = server.overworld();
        boolean rodEquipped = false;
        boolean bobberNow = false;
        String posStr = "missing";
        String bobberStr = "none";
        if (entityId >= 0 && level.getEntity(entityId) instanceof EarthlingEntity e) {
            rodEquipped = e.getMainHandItem().getItem() instanceof net.minecraft.world.item.FishingRodItem;
            bobberNow = e.isFishingBobberActive();
            posStr = String.format(java.util.Locale.ROOT, "(%.2f,%.2f,%.2f)", e.getX(), e.getY(), e.getZ());
            bobberStr = String.format(java.util.Locale.ROOT, "(%.2f,%.2f,%.2f)",
                    e.getFishingBobberPos().x, e.getFishingBobberPos().y, e.getFishingBobberPos().z);
        }
        int totalCatches = 0;
        if (level.getBlockEntity(activeChestPos) instanceof ChestBlockEntity cbe) {
            for (int i = 0; i < cbe.getContainerSize(); i++) {
                ItemStack st = cbe.getItem(i);
                if (!st.isEmpty() && !(st.getItem() instanceof net.minecraft.world.item.FishingRodItem)) {
                    totalCatches += st.getCount();
                }
            }
        }
        LOGGER.info("SIM_VERIFY_FISHING: rodEquipped={}, bobberActive={}, bobberObserved={}, totalCatches={}, pos={}, bobber={}",
                rodEquipped, bobberNow, fishingBobberObserved || bobberNow, totalCatches, posStr, bobberStr);
    }
}

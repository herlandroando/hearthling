package com.greenmine.hearthling.client;

import com.greenmine.hearthling.client.gui.LinkedChestScreen;
import com.greenmine.hearthling.client.gui.RemoteStorageScreen;
import com.greenmine.hearthling.earthling.EarthlingActionAnim;
import com.greenmine.hearthling.earthling.sim.SimActivity;
import com.greenmine.hearthling.earthling.task.EarthlingWorkState;
import com.greenmine.hearthling.entity.EarthlingEntity;
import com.greenmine.hearthling.entity.enemy.HollowHuskEntity;
import com.greenmine.hearthling.entity.enemy.HollowMysticEntity;
import com.greenmine.hearthling.inventory.LinkedChestMenu;
import com.greenmine.hearthling.inventory.RemoteStorageMenu;
import com.greenmine.hearthling.registry.ModEntities;
import com.greenmine.hearthling.registry.ModItems;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Automated in-game visual & functional verification harness for Earthling QOL animations
 * and the Open Chest 1-slot undoable Trash Bin. Active ONLY when -Dhearthling.qolVerify=true.
 */
public final class QolVisualVerifier {
    private static final Logger LOGGER = LoggerFactory.getLogger("AstralQolVerify");
    private static final boolean ENABLED = Boolean.getBoolean("hearthling.qolVerify");

    private static int tick = 0;
    private static int entityId = -1;
    private static BlockPos stageOrigin = null;
    private static BlockPos chestPos = null;

    private QolVisualVerifier() {}

    public static void onClientTick(Minecraft mc) {
        if (!ENABLED || mc.player == null || mc.level == null) return;
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null) return;

        tick++;

        if (tick == 35) {
            server.execute(() -> setupStage(server, mc.player.getUUID()));
        } else if (tick == 50) {
            server.execute(() -> triggerEatPose(server));
        } else if (tick == 60) {
            Screenshot.grab(mc.gameDirectory, "ss_qol_01_eat.png", mc.getMainRenderTarget(), m -> {});
        } else if (tick == 66) {
            server.execute(() -> triggerConfusedPose(server));
        } else if (tick == 82) {
            Screenshot.grab(mc.gameDirectory, "ss_qol_02_confused.png", mc.getMainRenderTarget(), m -> {});
        } else if (tick == 88) {
            server.execute(() -> triggerHappyPose(server));
        } else if (tick == 98) {
            Screenshot.grab(mc.gameDirectory, "ss_qol_03_happy.png", mc.getMainRenderTarget(), m -> {});
        } else if (tick == 104) {
            server.execute(() -> triggerRestingPose(server));
        } else if (tick == 124) {
            Screenshot.grab(mc.gameDirectory, "ss_qol_04_resting.png", mc.getMainRenderTarget(), m -> {});
        } else if (tick == 130) {
            server.execute(() -> triggerCarryOrbPose(server));
        } else if (tick == 144) {
            Screenshot.grab(mc.gameDirectory, "ss_qol_05_carry_orb.png", mc.getMainRenderTarget(), m -> {});
        } else if (tick == 150) {
            server.execute(() -> openLinkedChest(server, mc.player.getUUID()));
        } else if (tick == 164) {
            if (mc.screen instanceof LinkedChestScreen) {
                Screenshot.grab(mc.gameDirectory, "ss_qol_06_chest_trash_empty.png", mc.getMainRenderTarget(), m -> {});
                testTrashBinClientInteraction(mc);
            } else {
                LOGGER.warn("QOL_VERIFY_CHEST: Expected LinkedChestScreen, got {}", mc.screen);
            }
        } else if (tick == 176) {
            Screenshot.grab(mc.gameDirectory, "ss_qol_07_chest_trash_buffered.png", mc.getMainRenderTarget(), m -> {});
            verifyTrashRescueAndEmpty(mc);
        } else if (tick == 180) {
            if (mc.screen instanceof LinkedChestScreen screen) {
                LOGGER.info("QOL_VERIFY_TRASH_EMPTY_SYNCED: clearedAfterEmpty={}",
                        !screen.getMenu().getTrashHelper().hasBufferedItem());
            }
        } else if (tick == 186) {
            mc.setScreen(null);
            server.execute(() -> openRemoteStorageScreen(server, mc.player.getUUID()));
        } else if (tick == 200) {
            if (mc.screen instanceof RemoteStorageScreen) {
                if (mc.gameMode != null) {
                    RemoteStorageMenu rsm = ((RemoteStorageScreen) mc.screen).getMenu();
                    int chestSlot = 0;
                    int trashSlot = rsm.getTrashHelper().getTrashSlotIndex();
                    mc.gameMode.handleInventoryMouseClick(rsm.containerId, chestSlot, 0, ClickType.PICKUP, mc.player);
                    mc.gameMode.handleInventoryMouseClick(rsm.containerId, trashSlot, 0, ClickType.PICKUP, mc.player);
                }
            }
        } else if (tick == 208) {
            Screenshot.grab(mc.gameDirectory, "ss_qol_08_remote_storage_trash.png", mc.getMainRenderTarget(), m -> {});
            mc.setScreen(null);
        } else if (tick == 216) {
            server.execute(() -> stageEarthlingTool(server, mc.player.getUUID(), new ItemStack(Items.IRON_PICKAXE), false, false, false, false, 150.0F));
        } else if (tick == 228) {
            Screenshot.grab(mc.gameDirectory, "ss_qol_09_earthling_pickaxe.png", mc.getMainRenderTarget(), m -> {});
        } else if (tick == 232) {
            server.execute(() -> stageEarthlingTool(server, mc.player.getUUID(), new ItemStack(Items.IRON_SWORD), true, false, false, false, 150.0F));
        } else if (tick == 235) {
            Screenshot.grab(mc.gameDirectory, "ss_qol_10_earthling_sword_swing.png", mc.getMainRenderTarget(), m -> {});
        } else if (tick == 240) {
            server.execute(() -> stageEarthlingTool(server, mc.player.getUUID(), new ItemStack(Items.BOW), false, true, false, false, 145.0F));
        } else if (tick == 254) {
            Screenshot.grab(mc.gameDirectory, "ss_qol_11_earthling_bow.png", mc.getMainRenderTarget(), m -> {});
        } else if (tick == 258) {
            server.execute(() -> stageEarthlingTool(server, mc.player.getUUID(), new ItemStack(Items.FISHING_ROD), false, false, true, false, 140.0F));
        } else if (tick == 272) {
            Screenshot.grab(mc.gameDirectory, "ss_qol_12_earthling_fishing.png", mc.getMainRenderTarget(), m -> {});
        } else if (tick == 276) {
            server.execute(() -> stageEarthlingTool(server, mc.player.getUUID(), new ItemStack(ModItems.MYSTIC_STAFF.get()), false, false, false, true, 155.0F));
        } else if (tick == 290) {
            Screenshot.grab(mc.gameDirectory, "ss_qol_13_earthling_staff.png", mc.getMainRenderTarget(), m -> {});
        } else if (tick == 296) {
            server.execute(() -> stageHusksLineup(server, mc.player.getUUID(), false));
        } else if (tick == 312) {
            Screenshot.grab(mc.gameDirectory, "ss_qol_14_husk_lineup.png", mc.getMainRenderTarget(), m -> {});
        } else if (tick == 316) {
            server.execute(() -> stageHusksLineup(server, mc.player.getUUID(), true));
        } else if (tick == 320) {
            Screenshot.grab(mc.gameDirectory, "ss_qol_15_husk_swing.png", mc.getMainRenderTarget(), m -> {});
        } else if (tick == 328) {
            mc.stop();
        }
    }

    private static void setupStage(MinecraftServer server, java.util.UUID playerUuid) {
        ServerPlayer player = server.getPlayerList().getPlayer(playerUuid);
        if (player == null) return;
        ServerLevel level = player.serverLevel();

        for (EarthlingEntity existing : level.getEntitiesOfClass(EarthlingEntity.class, player.getBoundingBox().inflate(128))) {
            existing.discard();
        }

        stageOrigin = new BlockPos(120, 120, 120);
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -3; dz <= 6; dz++) {
                for (int dy = -1; dy <= 5; dy++) {
                    BlockPos p = stageOrigin.offset(dx, dy, dz);
                    if (dy == -1) {
                        level.setBlockAndUpdate(p, (Math.abs(dx + dz) % 3 == 0) ? Blocks.MOSS_BLOCK.defaultBlockState() : Blocks.STONE.defaultBlockState());
                    } else if (dy == 5 || Math.abs(dx) == 4 || dz == 6) {
                        level.setBlockAndUpdate(p, Blocks.STONE_BRICKS.defaultBlockState());
                    } else {
                        level.setBlockAndUpdate(p, Blocks.AIR.defaultBlockState());
                    }
                }
            }
        }
        level.setBlockAndUpdate(stageOrigin.offset(-2, 0, 3), Blocks.LANTERN.defaultBlockState());
        level.setBlockAndUpdate(stageOrigin.offset(2, 0, 3), Blocks.LANTERN.defaultBlockState());
        level.setBlockAndUpdate(stageOrigin.offset(2, 0, 2), Blocks.CAMPFIRE.defaultBlockState());

        chestPos = stageOrigin.offset(-2, 0, 1);
        level.setBlockAndUpdate(chestPos, Blocks.CHEST.defaultBlockState());
        BlockEntity be = level.getBlockEntity(chestPos);
        if (be instanceof ChestBlockEntity cbe) {
            cbe.setItem(0, new ItemStack(Items.COBBLESTONE, 16));
            cbe.setItem(1, new ItemStack(Items.DIRT, 12));
            cbe.setItem(2, new ItemStack(Items.RAW_IRON, 8));
            cbe.setChanged();
        }

        // Camera close-up facing the Earthling cleanly
        player.teleportTo(level, stageOrigin.getX() + 0.5, stageOrigin.getY(), stageOrigin.getZ() - 0.15, 0.0F, 8.0F);
        player.setYHeadRot(0.0F);

        EarthlingEntity e = ModEntities.EARTHLING.get().create(level);
        if (e != null) {
            e.setOwnerUuid(player.getUUID());
            e.getEarthlingInventory().getHandler().setStackInSlot(0, new ItemStack(Items.IRON_PICKAXE));
            e.syncHeldTool();
            e.setLinkedChest(chestPos, level.dimension().location().toString());
            e.moveTo(stageOrigin.getX() + 0.5, stageOrigin.getY(), stageOrigin.getZ() + 2.25, 180.0F, 0.0F);
            e.setYBodyRot(180.0F);
            e.setYHeadRot(180.0F);
            level.addFreshEntity(e);
            entityId = e.getId();
        }
    }

    private static EarthlingEntity findEntity(MinecraftServer server) {
        if (entityId < 0) return null;
        if (server.overworld().getEntity(entityId) instanceof EarthlingEntity e) {
            return e;
        }
        return null;
    }

    private static void facePlayer(EarthlingEntity e) {
        if (stageOrigin == null) return;
        e.getNavigation().stop();
        e.setYBodyRot(180.0F);
        e.setYHeadRot(180.0F);
        e.setXRot(0.0F);
        e.getLookControl().setLookAt(stageOrigin.getX() + 0.5, stageOrigin.getY() + 1.2, stageOrigin.getZ() - 0.15);
    }

    private static void triggerEatPose(MinecraftServer server) {
        EarthlingEntity e = findEntity(server);
        if (e == null) return;
        facePlayer(e);
        e.setWorkState(EarthlingWorkState.IDLE);
        e.setSimActivity(SimActivity.NONE);
        e.restoreMoodAndHeal(20.0F, 2.0F, true);
        e.triggerActionAnim(EarthlingActionAnim.EAT, new ItemStack(Items.APPLE));
    }

    private static void triggerConfusedPose(MinecraftServer server) {
        EarthlingEntity e = findEntity(server);
        if (e == null) return;
        facePlayer(e);
        e.clearActionAnim();
        e.setSimActivity(SimActivity.NONE);
        e.setWorkState(EarthlingWorkState.PAUSED_NO_TOOL);
        e.triggerActionAnim(EarthlingActionAnim.CONFUSED, ItemStack.EMPTY);
    }

    private static void triggerHappyPose(MinecraftServer server) {
        EarthlingEntity e = findEntity(server);
        if (e == null) return;
        facePlayer(e);
        e.setSimActivity(SimActivity.NONE);
        e.setWorkState(EarthlingWorkState.COMPLETED);
        e.triggerActionAnim(EarthlingActionAnim.HAPPY, ItemStack.EMPTY);
    }

    private static void triggerRestingPose(MinecraftServer server) {
        EarthlingEntity e = findEntity(server);
        if (e == null) return;
        facePlayer(e);
        e.clearActionAnim();
        e.setWorkState(EarthlingWorkState.RESTING);
        e.setSimActivity(SimActivity.RESTING);
    }

    private static void triggerCarryOrbPose(MinecraftServer server) {
        EarthlingEntity e = findEntity(server);
        if (e == null) return;
        facePlayer(e);
        e.clearActionAnim();
        e.setWorkState(EarthlingWorkState.WORKING);
        e.setSimActivity(SimActivity.TRANSPORTING_MOB);
    }

    private static void stageEarthlingTool(MinecraftServer server, java.util.UUID playerUuid,
                                           ItemStack item, boolean swingNow, boolean guardBow,
                                           boolean fishingCast, boolean staffCast, float bodyYaw) {
        ServerPlayer player = server.getPlayerList().getPlayer(playerUuid);
        EarthlingEntity e = findEntity(server);
        if (player == null || e == null || stageOrigin == null) return;
        ServerLevel level = player.serverLevel();

        e.clearActionAnim();
        e.setWorkState(EarthlingWorkState.IDLE);
        e.setSimActivity(SimActivity.NONE);
        e.setGuardAlertTicks(guardBow ? 100 : 0);
        e.getNavigation().stop();
        e.getEarthlingInventory().getHandler().setStackInSlot(0, item.copy());
        e.getEarthlingInventory().setActiveToolSlot(0);
        e.syncHeldTool();
        e.moveTo(stageOrigin.getX() + 0.5, stageOrigin.getY(), stageOrigin.getZ() + 2.1, bodyYaw, 0.0F);
        e.setYBodyRot(bodyYaw);
        e.setYHeadRot(bodyYaw);
        e.setYRot(bodyYaw);

        if (fishingCast) {
            e.setFishingBobber(true, stageOrigin.getX() + 2.1, stageOrigin.getY() + 0.15, stageOrigin.getZ() + 0.3);
        } else {
            e.setFishingBobber(false, 0, 0, 0);
        }
        if (staffCast) {
            e.triggerActionAnim(EarthlingActionAnim.CAST, ItemStack.EMPTY);
        }
        if (swingNow) {
            e.swing(InteractionHand.MAIN_HAND);
        }

        // Crisp close-up framing of upper body + right hand fist grip
        player.teleportTo(level, stageOrigin.getX() + 0.5, stageOrigin.getY() + 0.0, stageOrigin.getZ() + 0.05, 0.0F, 12.0F);
        player.setYHeadRot(0.0F);
        player.setYRot(0.0F);
    }

    private static void stageHusksLineup(MinecraftServer server, java.util.UUID playerUuid, boolean swingWeapons) {
        ServerPlayer player = server.getPlayerList().getPlayer(playerUuid);
        if (player == null || stageOrigin == null) return;
        ServerLevel level = player.serverLevel();

        if (!swingWeapons) {
            EarthlingEntity e = findEntity(server);
            if (e != null) {
                e.discard();
                entityId = -1;
            }
            for (HollowHuskEntity old : level.getEntitiesOfClass(HollowHuskEntity.class, player.getBoundingBox().inflate(64))) {
                old.discard();
            }
            // Clear campfire so the Hollow Mystic stands cleanly on stone
            level.setBlockAndUpdate(stageOrigin.offset(2, 0, 2), Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(stageOrigin.offset(2, 0, 3), Blocks.AIR.defaultBlockState());

            // Unarmed walking staff Husk
            HollowHuskEntity staffWalker = ModEntities.HOLLOW_HUSK.get().create(level);
            if (staffWalker != null) {
                staffWalker.setNoAi(true);
                staffWalker.applyUpgradeTiers(1, 1, 1, true);
                staffWalker.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
                staffWalker.moveTo(stageOrigin.getX() - 1.35, stageOrigin.getY(), stageOrigin.getZ() + 2.7, 155.0F, 0.0F);
                staffWalker.setYBodyRot(155.0F);
                staffWalker.setYHeadRot(155.0F);
                level.addFreshEntity(staffWalker);
            }

            // Iron Sword Husk
            HollowHuskEntity swordHusk = ModEntities.HOLLOW_HUSK.get().create(level);
            if (swordHusk != null) {
                swordHusk.setNoAi(true);
                swordHusk.applyUpgradeTiers(2, 2, 2, true);
                swordHusk.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
                swordHusk.moveTo(stageOrigin.getX() - 0.1, stageOrigin.getY(), stageOrigin.getZ() + 2.5, 155.0F, 0.0F);
                swordHusk.setYBodyRot(155.0F);
                swordHusk.setYHeadRot(155.0F);
                level.addFreshEntity(swordHusk);
            }

            // Iron Axe Husk
            HollowHuskEntity axeHusk = ModEntities.HOLLOW_HUSK.get().create(level);
            if (axeHusk != null) {
                axeHusk.setNoAi(true);
                axeHusk.applyUpgradeTiers(2, 2, 2, true);
                axeHusk.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_AXE));
                axeHusk.moveTo(stageOrigin.getX() + 1.05, stageOrigin.getY(), stageOrigin.getZ() + 2.5, 155.0F, 0.0F);
                axeHusk.setYBodyRot(155.0F);
                axeHusk.setYHeadRot(155.0F);
                level.addFreshEntity(axeHusk);
            }

            // Hollow Mystic holding Mystic Staff
            HollowMysticEntity mystic = ModEntities.HOLLOW_MYSTIC.get().create(level);
            if (mystic != null) {
                mystic.setNoAi(true);
                mystic.initSpawnLoadout(level, 2.0F, false);
                mystic.moveTo(stageOrigin.getX() + 2.25, stageOrigin.getY(), stageOrigin.getZ() + 2.7, 160.0F, 0.0F);
                mystic.setYBodyRot(160.0F);
                mystic.setYHeadRot(160.0F);
                level.addFreshEntity(mystic);
            }

            player.teleportTo(level, stageOrigin.getX() + 0.45, stageOrigin.getY() + 0.05, stageOrigin.getZ() - 0.45, 0.0F, 10.0F);
            player.setYHeadRot(0.0F);
            player.setYRot(0.0F);
        } else {
            for (HollowHuskEntity h : level.getEntitiesOfClass(HollowHuskEntity.class, player.getBoundingBox().inflate(16))) {
                if (!h.getMainHandItem().isEmpty()) {
                    h.swing(InteractionHand.MAIN_HAND);
                }
            }
        }
    }

    private static void openLinkedChest(MinecraftServer server, java.util.UUID playerUuid) {
        ServerPlayer player = server.getPlayerList().getPlayer(playerUuid);
        EarthlingEntity e = findEntity(server);
        if (player == null || e == null) return;
        e.openLinkedChestFor(player);
    }

    private static void testTrashBinClientInteraction(Minecraft mc) {
        if (!(mc.screen instanceof LinkedChestScreen screen) || mc.gameMode == null || mc.player == null) return;
        LinkedChestMenu menu = screen.getMenu();
        int trashIdx = menu.getTrashHelper().getTrashSlotIndex();

        // Pick up cobblestone from chest slot 0 and drop into Trash Slot
        mc.gameMode.handleInventoryMouseClick(menu.containerId, 0, 0, ClickType.PICKUP, mc.player);
        mc.gameMode.handleInventoryMouseClick(menu.containerId, trashIdx, 0, ClickType.PICKUP, mc.player);

        LOGGER.info("QOL_VERIFY_TRASH_STEP1: buffered={}, item={}",
                menu.getTrashHelper().hasBufferedItem(),
                menu.getTrashHelper().getBufferedItem().getItem());
    }

    private static void verifyTrashRescueAndEmpty(Minecraft mc) {
        if (!(mc.screen instanceof LinkedChestScreen screen) || mc.gameMode == null || mc.player == null) return;
        LinkedChestMenu menu = screen.getMenu();
        int trashIdx = menu.getTrashHelper().getTrashSlotIndex();

        // Rescue with empty cursor back to chest slot 0
        mc.gameMode.handleInventoryMouseClick(menu.containerId, trashIdx, 0, ClickType.PICKUP, mc.player);
        boolean rescued = !menu.getTrashHelper().hasBufferedItem() && !menu.getCarried().isEmpty();
        mc.gameMode.handleInventoryMouseClick(menu.containerId, 0, 0, ClickType.PICKUP, mc.player);

        // Move dirt from slot 1 into trash, then click Empty button
        mc.gameMode.handleInventoryMouseClick(menu.containerId, 1, 0, ClickType.PICKUP, mc.player);
        mc.gameMode.handleInventoryMouseClick(menu.containerId, trashIdx, 0, ClickType.PICKUP, mc.player);
        boolean bufferedBeforeEmpty = menu.getTrashHelper().hasBufferedItem();
        mc.gameMode.handleInventoryButtonClick(menu.containerId, LinkedChestMenu.BTN_EMPTY_TRASH);
        boolean clearedAfterEmpty = !menu.getTrashHelper().hasBufferedItem();

        LOGGER.info("QOL_VERIFY_TRASH_BIN: rescued={}, bufferedBeforeEmpty={}, clearedAfterEmpty={}",
                rescued, bufferedBeforeEmpty, clearedAfterEmpty);
    }

    private static void openRemoteStorageScreen(MinecraftServer server, java.util.UUID playerUuid) {
        ServerPlayer player = server.getPlayerList().getPlayer(playerUuid);
        if (player == null || chestPos == null) return;
        ServerLevel level = player.serverLevel();
        BlockEntity be = level.getBlockEntity(chestPos);
        if (be == null) return;
        IItemHandler itemHandler = level.getCapability(Capabilities.ItemHandler.BLOCK, chestPos, null);
        if (itemHandler == null) return;
        int totalSlots = itemHandler.getSlots();
        int visibleSlots = Math.min(RemoteStorageMenu.PAGE_SIZE, Math.max(9, ((totalSlots + 8) / 9) * 9));
        player.openMenu(
                new SimpleMenuProvider(
                        (id, inv, p) -> RemoteStorageMenu.createServer(id, inv, level, chestPos, itemHandler),
                        Component.translatable("gui.hearthling.linked_chest")
                ),
                buf -> {
                    buf.writeVarInt(visibleSlots);
                    buf.writeVarInt(totalSlots);
                    buf.writeBlockPos(chestPos);
                }
        );
    }
}

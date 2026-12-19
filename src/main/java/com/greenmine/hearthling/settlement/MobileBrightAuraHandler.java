package com.greenmine.hearthling.settlement;

import com.greenmine.hearthling.config.EarthlingServerConfig;
import com.greenmine.hearthling.entity.EarthlingEntity;
import com.greenmine.hearthling.entity.EarthlingInventory;
import com.greenmine.hearthling.item.BrightTorchItemHelper;
import com.greenmine.hearthling.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Handles mobile Bright Torch fuel consumption (player offhand & Earthling inventory)
 * without any hostile mob scanning or pathfinding taunt.
 */
public final class MobileBrightAuraHandler {
    private static final int CHECK_INTERVAL_TICKS = 100; // 5 seconds

    private MobileBrightAuraHandler() {}

    @SubscribeEvent
    public static void onPlayerTickPost(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (player.isSpectator() || !player.isAlive()) return;
        if (player.tickCount % CHECK_INTERVAL_TICKS != 0) return;

        ItemStack offhand = player.getOffhandItem();
        if (!offhand.is(ModItems.BRIGHT_TORCH.get())) return;
        if (BrightTorchItemHelper.isExtinguished(offhand)) return;

        ServerLevel level = player.serverLevel();
        level.sendParticles(
                ParticleTypes.END_ROD,
                player.getX(),
                player.getY() + 1.0,
                player.getZ(),
                2,
                0.28,
                0.22,
                0.28,
                0.01
        );

        if (player.isCreative()) return;
        if (!shouldDrainThisInterval(player.tickCount)) return;

        int fuel = BrightTorchItemHelper.getFuel(offhand);
        if (offhand.getCount() > 1) {
            ItemStack burning = offhand.split(1);
            BrightTorchItemHelper.setFuel(burning, Math.max(0, fuel - 1));
            if (!player.getInventory().add(burning)) {
                player.drop(burning, false);
            }
            player.setItemInHand(InteractionHand.OFF_HAND, offhand);
        } else {
            int nextFuel = Math.max(0, fuel - 1);
            BrightTorchItemHelper.setFuel(offhand, nextFuel);
            if (nextFuel == 0) {
                level.playSound(null, player.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.7f, 1.0f);
                player.displayClientMessage(Component.translatable("msg.hearthling.mobile_bright_torch_extinguished"), true);
            }
        }
    }

    public static void tickEarthlingMobileTorch(ServerLevel level, EarthlingEntity earthling) {
        if (level == null || earthling == null || !earthling.isAlive()) return;
        if ((earthling.tickCount + Math.max(0, earthling.getId())) % CHECK_INTERVAL_TICKS != 0) return;

        EarthlingInventory inv = earthling.getEarthlingInventory();
        int activeSlot = findFirstLitTorchSlot(inv);
        if (activeSlot < 0) {
            // Try recharging an extinguished Bright Torch using Coal/Charcoal in inventory or linked chest
            int emptySlot = findFirstExtinguishedTorchSlot(inv);
            if (emptySlot >= 0) {
                tryRechargeTorchSlot(level, earthling, inv, emptySlot);
            }
            return;
        }

        level.sendParticles(
                ParticleTypes.END_ROD,
                earthling.getX(),
                earthling.getY() + 0.85,
                earthling.getZ(),
                2,
                0.22,
                0.2,
                0.22,
                0.01
        );

        if (!shouldDrainThisInterval(earthling.tickCount)) return;

        ItemStack stack = inv.getHandler().getStackInSlot(activeSlot);
        int fuel = BrightTorchItemHelper.getFuel(stack);
        if (stack.getCount() > 1) {
            ItemStack burning = stack.split(1);
            BrightTorchItemHelper.setFuel(burning, Math.max(0, fuel - 1));
            inv.getHandler().setStackInSlot(activeSlot, stack);
            ItemStack leftover = inv.insertItem(burning);
            if (!leftover.isEmpty()) {
                earthling.spawnAtLocation(leftover);
            }
        } else {
            int nextFuel = Math.max(0, fuel - 1);
            BrightTorchItemHelper.setFuel(stack, nextFuel);
            inv.getHandler().setStackInSlot(activeSlot, stack);
            if (nextFuel <= 0) {
                if (!tryRechargeTorchSlot(level, earthling, inv, activeSlot)) {
                    level.playSound(null, earthling.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.NEUTRAL, 0.6f, 1.0f);
                    earthling.showSpeechBubble("My torch burned out!", EarthlingEntity.SpeechStyle.SCARED_BLUE, 60);
                }
            }
        }
    }

    private static boolean shouldDrainThisInterval(int tickCount) {
        int burnSeconds = EarthlingServerConfig.getMobileBrightTorchBurnSecondsPerHp();
        int intervalsPerHp = Math.max(1, (burnSeconds * 20) / CHECK_INTERVAL_TICKS);
        return (tickCount / CHECK_INTERVAL_TICKS) % intervalsPerHp == 0;
    }

    private static int findFirstLitTorchSlot(EarthlingInventory inv) {
        for (int i = 0; i < EarthlingInventory.SLOT_COUNT; i++) {
            ItemStack s = inv.getHandler().getStackInSlot(i);
            if (s.is(ModItems.BRIGHT_TORCH.get()) && BrightTorchItemHelper.getFuel(s) > 0) {
                return i;
            }
        }
        return -1;
    }

    private static int findFirstExtinguishedTorchSlot(EarthlingInventory inv) {
        for (int i = 0; i < EarthlingInventory.SLOT_COUNT; i++) {
            ItemStack s = inv.getHandler().getStackInSlot(i);
            if (s.is(ModItems.BRIGHT_TORCH.get()) && BrightTorchItemHelper.getFuel(s) <= 0) {
                return i;
            }
        }
        return -1;
    }

    private static boolean tryRechargeTorchSlot(ServerLevel level, EarthlingEntity earthling, EarthlingInventory inv, int torchSlot) {
        ServerLevel chestLevel = earthling.resolveLinkedChestLevel(level.getServer());
        BlockPos chestPos = earthling.getLinkedChestPos();
        ItemStack coal = inv.extractOne(BrightTorchItemHelper::isCoalFuel, chestLevel, chestPos);
        if (coal.isEmpty()) return false;

        ItemStack torchStack = inv.getHandler().getStackInSlot(torchSlot);
        if (torchStack.isEmpty() || !torchStack.is(ModItems.BRIGHT_TORCH.get())) return false;
        if (torchStack.getCount() > 1) {
            ItemStack relit = torchStack.split(1);
            BrightTorchItemHelper.setFuel(relit, 20);
            inv.getHandler().setStackInSlot(torchSlot, torchStack);
            ItemStack leftover = inv.insertItem(relit);
            if (!leftover.isEmpty()) {
                earthling.spawnAtLocation(leftover);
            }
        } else {
            BrightTorchItemHelper.setFuel(torchStack, 20);
            inv.getHandler().setStackInSlot(torchSlot, torchStack);
        }
        level.playSound(null, earthling.blockPosition(), SoundEvents.FIRECHARGE_USE, SoundSource.NEUTRAL, 0.5f, 1.3f);
        return true;
    }
}

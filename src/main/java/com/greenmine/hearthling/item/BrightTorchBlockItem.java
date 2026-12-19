package com.greenmine.hearthling.item;

import com.greenmine.hearthling.settlement.BrightAuraService;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

import java.util.List;

/**
 * BlockItem for Bright Torch that tracks mobile fuel (0..40) in CUSTOM_DATA
 * while keeping full-fuel torches stackable up to 16.
 */
public final class BrightTorchBlockItem extends BlockItem {
    public BrightTorchBlockItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        InteractionHand otherHand = hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        ItemStack other = player.getItemInHand(otherHand);

        if (BrightTorchItemHelper.hasPartialOrEmptyFuel(stack) && BrightTorchItemHelper.isCoalFuel(other)) {
            if (!level.isClientSide) {
                int nextFuel = Math.min(BrightTorchItemHelper.MAX_FUEL, BrightTorchItemHelper.getFuel(stack) + 20);
                if (stack.getCount() > 1) {
                    ItemStack recharged = stack.split(1);
                    BrightTorchItemHelper.setFuel(recharged, nextFuel);
                    if (!player.getInventory().add(recharged)) {
                        player.drop(recharged, false);
                    }
                } else {
                    BrightTorchItemHelper.setFuel(stack, nextFuel);
                }
                if (!player.isCreative()) {
                    other.shrink(1);
                }
                level.playSound(null, player.blockPosition(), SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 0.6f, 1.3f);
                player.displayClientMessage(Component.translatable("msg.hearthling.bright_torch_repaired",
                        nextFuel, BrightTorchItemHelper.MAX_FUEL), true);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }

        return super.use(level, player, hand);
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return BrightTorchItemHelper.hasPartialOrEmptyFuel(stack);
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        int fuel = BrightTorchItemHelper.getFuel(stack);
        return Math.round(13.0F * fuel / (float) BrightTorchItemHelper.MAX_FUEL);
    }

    @Override
    public int getBarColor(ItemStack stack) {
        int fuel = BrightTorchItemHelper.getFuel(stack);
        if (fuel <= 0) return 0xFF5555;
        if (fuel <= BrightTorchItemHelper.MAX_FUEL / 4) return 0xFF9933;
        return 0xFFE066;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        int fuel = BrightTorchItemHelper.getFuel(stack);
        if (fuel <= 0) {
            tooltip.add(Component.translatable("tooltip.hearthling.bright_torch.extinguished")
                    .withStyle(ChatFormatting.RED));
        } else {
            tooltip.add(Component.translatable("tooltip.hearthling.bright_torch.fuel", fuel, BrightTorchItemHelper.MAX_FUEL)
                    .withStyle(ChatFormatting.GOLD));
            tooltip.add(Component.translatable("tooltip.hearthling.bright_torch.aura",
                    BrightAuraService.BRIGHT_TORCH_RADIUS, BrightAuraService.BRIGHT_TORCH_Y_RADIUS)
                    .withStyle(ChatFormatting.AQUA));
        }
    }
}

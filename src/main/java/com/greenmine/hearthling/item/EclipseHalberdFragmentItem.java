package com.greenmine.hearthling.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/**
 * Rare weapon fragment occasionally dropped by Eclipse Wardens,
 * reserved for a future Void Halberd weapon recipe.
 */
public final class EclipseHalberdFragmentItem extends Item {
    public EclipseHalberdFragmentItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.hearthling.eclipse_halberd_fragment.desc").withStyle(ChatFormatting.LIGHT_PURPLE));
        tooltip.add(Component.translatable("tooltip.hearthling.eclipse_halberd_fragment.hint").withStyle(ChatFormatting.GRAY));
    }
}

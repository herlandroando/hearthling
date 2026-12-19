package com.greenmine.hearthling.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/**
 * Relic dropped by Eclipse Wardens. Four Eclipse Sigils are used to forge
 * the Void Crack Catalyst (Milestone 3).
 */
public final class EclipseSigilItem extends Item {
    public EclipseSigilItem(Properties properties) {
        super(properties);
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.hearthling.eclipse_sigil.desc").withStyle(ChatFormatting.LIGHT_PURPLE));
        tooltip.add(Component.translatable("tooltip.hearthling.eclipse_sigil.hint").withStyle(ChatFormatting.GRAY));
    }
}

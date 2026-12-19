package com.greenmine.hearthling.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/**
 * Rare thread harvested when severing The Void Weaver's Area Weave Bind.
 * Reserved as a crafting reagent for future recipes.
 */
public final class VoidStringItem extends Item {
    public VoidStringItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.hearthling.void_string.desc").withStyle(ChatFormatting.LIGHT_PURPLE));
        tooltip.add(Component.translatable("tooltip.hearthling.void_string.hint").withStyle(ChatFormatting.GRAY));
    }
}

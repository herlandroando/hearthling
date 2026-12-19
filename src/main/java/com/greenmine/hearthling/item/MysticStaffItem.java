package com.greenmine.hearthling.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/**
 * Unbreakable catalyst staff required by Mystic Earthlings.
 * Stores Arcane Charge (0..100) and Reserve Overflow (0..900) fueled by Copper/Bronze and optional catalysts.
 */
public final class MysticStaffItem extends Item {
    public MysticStaffItem(Properties properties) {
        super(properties);
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return true;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        int charge = MysticStaffHelper.getCharge(stack);
        return Math.round(13.0F * charge / (float) MysticStaffHelper.MAX_CHARGE);
    }

    @Override
    public int getBarColor(ItemStack stack) {
        int charge = MysticStaffHelper.getCharge(stack);
        if (charge <= 0) return 0x6B4C7A;
        return charge >= 50 ? 0xB36BFF : 0xE08B55;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        int charge = MysticStaffHelper.getCharge(stack);
        int reserve = MysticStaffHelper.getReserve(stack);
        if (reserve > 0) {
            tooltip.add(Component.literal("Arcane Charge: " + charge + "/" + MysticStaffHelper.MAX_CHARGE
                    + " (+" + reserve + " Reserve)").withStyle(ChatFormatting.LIGHT_PURPLE));
        } else {
            tooltip.add(Component.literal("Arcane Charge: " + charge + "/" + MysticStaffHelper.MAX_CHARGE)
                    .withStyle(charge > 0 ? ChatFormatting.LIGHT_PURPLE : ChatFormatting.GRAY));
        }
        tooltip.add(Component.literal("Required catalyst for Mystic Earthlings").withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.literal("Fueled by Copper/Bronze (2 Ingots = 100 Charge)").withStyle(ChatFormatting.GOLD));
    }
}

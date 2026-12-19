package com.greenmine.hearthling.item;

import com.greenmine.hearthling.block.HearthlingTotemBlock;
import com.greenmine.hearthling.settlement.TotemRitualService;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;

import java.util.List;

/**
 * Guaranteed drop from The Void Weaver. Offered at a Hearthling Totem to awaken the
 * settlement (Inner Hearth + Eternal Flame), and spent 1 per Earthling for Tier 5 Infusions.
 */
public final class HearthCoreItem extends Item {
    public HearthCoreItem(Properties properties) {
        super(properties);
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        BlockPos pos = ctx.getClickedPos();
        if (!(ctx.getLevel().getBlockState(pos).getBlock() instanceof HearthlingTotemBlock)) {
            return InteractionResult.PASS;
        }
        if (ctx.getLevel().isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (!(ctx.getLevel() instanceof ServerLevel sl) || !(ctx.getPlayer() instanceof ServerPlayer sp)) {
            return InteractionResult.PASS;
        }
        Component feedback = TotemRitualService.awakenTotemWithHearthCore(sl, sp, pos);
        sp.displayClientMessage(feedback, false);
        return InteractionResult.CONSUME;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.hearthling.hearth_core.desc").withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable("tooltip.hearthling.hearth_core.hint").withStyle(ChatFormatting.GRAY));
    }
}

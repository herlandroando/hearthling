package com.greenmine.hearthling.item;

import com.greenmine.hearthling.settlement.PlayerSettlement;
import com.greenmine.hearthling.settlement.SettlementSavedData;
import com.greenmine.hearthling.settlement.VoidCrackValidator;
import com.greenmine.hearthling.settlement.VoidPalaceGenerator;
import com.greenmine.hearthling.settlement.VoidPalaceSavedData;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Relic crafted from 4 Eclipse Sigils. Tears open an open-sky Void Crack far from home,
 * unleashes a Chaos Surge, and raises an Ascending Staircase to the Void Weaver's Palace.
 */
public final class VoidCrackCatalystItem extends Item {
    private record PendingCrack(long tick, BlockPos pos) {}

    private static final Map<UUID, PendingCrack> PENDING_CONFIRMATIONS = new ConcurrentHashMap<>();

    public VoidCrackCatalystItem(Properties properties) {
        super(properties);
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        if (ctx.getLevel().isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (!(ctx.getLevel() instanceof ServerLevel sl) || !(ctx.getPlayer() instanceof ServerPlayer sp)) {
            return InteractionResult.PASS;
        }

        BlockPos targetPos = ctx.getClickedPos().above();
        String dim = sl.dimension().location().toString();
        boolean canSeeSky = sl.canSeeSky(targetPos);
        int maxBuildHeight = sl.getMaxBuildHeight();

        // Validate against all settlements so no player's home Totem or Bright Torch is endangered
        SettlementSavedData data = SettlementSavedData.get(sl.getServer());
        VoidCrackValidator.ValidationResult result = VoidCrackValidator.validatePlacement(
                canSeeSky, targetPos.getY(), maxBuildHeight, null, dim, targetPos);
        if (result.isAllowed()) {
            for (PlayerSettlement ps : data.getAllSettlements()) {
                VoidCrackValidator.ValidationResult check = VoidCrackValidator.validatePlacement(
                        canSeeSky, targetPos.getY(), maxBuildHeight, ps, dim, targetPos);
                if (!check.isAllowed()) {
                    result = check;
                    break;
                }
            }
        }

        if (result.isAllowed() && VoidPalaceSavedData.get(sl.getServer()).hasPalaceNear(
                dim, targetPos, VoidCrackValidator.MIN_PALACE_SPACING)) {
            result = new VoidCrackValidator.ValidationResult(
                    VoidCrackValidator.ResultKind.TOO_CLOSE_TO_ACTIVE_PALACE,
                    0, VoidCrackValidator.MIN_PALACE_SPACING);
        }

        if (!result.isAllowed()) {
            PENDING_CONFIRMATIONS.remove(sp.getUUID());
            Component msg = switch (result.kind()) {
                case NOT_OPEN_SKY -> Component.translatable("msg.hearthling.void_crack_need_open_sky");
                case INSUFFICIENT_HEADROOM -> Component.translatable("msg.hearthling.void_crack_need_headroom",
                        VoidCrackValidator.MIN_SKY_HEADROOM);
                case TOO_CLOSE_TO_TOTEM -> Component.translatable("msg.hearthling.void_crack_too_close_totem",
                        result.actualDistance(), result.requiredDistance());
                case TOO_CLOSE_TO_OUTPOST -> Component.translatable("msg.hearthling.void_crack_too_close_outpost",
                        result.actualDistance(), result.requiredDistance());
                case TOO_CLOSE_TO_ACTIVE_PALACE -> Component.translatable("msg.hearthling.void_crack_too_close_palace");
                case OK -> Component.empty();
            };
            sp.displayClientMessage(msg, true);
            sl.playSound(null, targetPos, SoundEvents.AMETHYST_CLUSTER_HIT, SoundSource.PLAYERS, 0.8f, 0.5f);
            return InteractionResult.FAIL;
        }

        long now = sl.getGameTime();
        PendingCrack pending = PENDING_CONFIRMATIONS.get(sp.getUUID());
        if (pending == null || !VoidCrackValidator.isConfirmationValid(pending.tick(), now, pending.pos(), targetPos)) {
            PENDING_CONFIRMATIONS.put(sp.getUUID(), new PendingCrack(now, targetPos));
            sp.displayClientMessage(Component.translatable("msg.hearthling.void_crack_confirm"), false);
            sl.playSound(null, targetPos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0f, 0.75f);
            return InteractionResult.SUCCESS;
        }

        PENDING_CONFIRMATIONS.remove(sp.getUUID());
        if (!sp.isCreative()) {
            ctx.getItemInHand().shrink(1);
        }
        VoidPalaceGenerator.startVoidCrackRitual(sl, sp, targetPos, sp.getDirection());
        sp.displayClientMessage(Component.translatable("msg.hearthling.void_crack_cracking"), false);
        return InteractionResult.CONSUME;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.hearthling.void_crack_catalyst.desc").withStyle(ChatFormatting.LIGHT_PURPLE));
        tooltip.add(Component.translatable("tooltip.hearthling.void_crack_catalyst.warn").withStyle(ChatFormatting.RED));
    }
}

package com.greenmine.hearthling.item;

import com.greenmine.hearthling.settlement.NightUmbralRaidHandler;
import com.greenmine.hearthling.settlement.NightUmbralRaidHandler.IncenseTriggerOutcome;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * Channeled consumable that shifts daytime (or near-dawn night) to night, immediately triggers
 * the settlement's next Umbral raid wave without stacking, and restores the prior dayTime once
 * the raid finishes.
 */
public final class UmbralIncenseItem extends Item {
    public static final int USE_DURATION_TICKS = 30;
    public static final int USE_COOLDOWN_TICKS = 20;

    public UmbralIncenseItem(Properties properties) {
        super(properties);
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return USE_DURATION_TICKS;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.BOW;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide) {
            return ItemUtils.startUsingInstantly(level, player, hand);
        }
        if (!(level instanceof ServerLevel sl) || !(player instanceof ServerPlayer sp)) {
            return InteractionResultHolder.pass(stack);
        }

        Component error = NightUmbralRaidHandler.validateIncenseUse(sl, sp);
        if (error != null) {
            sp.displayClientMessage(error, true);
            sl.playSound(null, sp.blockPosition(), SoundEvents.AMETHYST_CLUSTER_HIT, SoundSource.PLAYERS, 0.6F, 0.6F);
            return InteractionResultHolder.fail(stack);
        }

        sl.playSound(null, sp.blockPosition(), SoundEvents.FLINTANDSTEEL_USE, SoundSource.PLAYERS, 0.65F, 0.85F);
        return ItemUtils.startUsingInstantly(level, player, hand);
    }

    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remainingUseDuration) {
        if (level instanceof ServerLevel sl && remainingUseDuration % 4 == 0) {
            sl.sendParticles(ParticleTypes.WITCH,
                    entity.getX(), entity.getY() + 1.25D, entity.getZ(),
                    3, 0.2D, 0.15D, 0.2D, 0.02D);
            sl.sendParticles(ParticleTypes.SMOKE,
                    entity.getX(), entity.getY() + 1.35D, entity.getZ(),
                    2, 0.15D, 0.15D, 0.15D, 0.01D);
        }
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        if (!(level instanceof ServerLevel sl) || !(entity instanceof ServerPlayer sp)) {
            return stack;
        }

        IncenseTriggerOutcome outcome = NightUmbralRaidHandler.tryTriggerRaidFromIncense(sl, sp);
        if (!outcome.success()) {
            sp.displayClientMessage(outcome.message(), true);
            sl.playSound(null, sp.blockPosition(), SoundEvents.AMETHYST_CLUSTER_HIT, SoundSource.PLAYERS, 0.6F, 0.6F);
            return stack;
        }

        sl.sendParticles(ParticleTypes.WITCH,
                sp.getX(), sp.getY() + 1.1D, sp.getZ(),
                24, 0.45D, 0.55D, 0.45D, 0.06D);
        sl.sendParticles(ParticleTypes.LARGE_SMOKE,
                sp.getX(), sp.getY() + 1.2D, sp.getZ(),
                12, 0.35D, 0.35D, 0.35D, 0.02D);
        sl.playSound(null, sp.blockPosition(), SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 0.7F, 0.75F);
        sl.playSound(null, sp.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.9F, 0.7F);

        sp.getCooldowns().addCooldown(this, USE_COOLDOWN_TICKS);
        if (!sp.isCreative()) {
            stack.shrink(1);
        }
        sp.displayClientMessage(Component.translatable(
                outcome.shiftedTime()
                        ? "msg.hearthling.incense_lit_shifted"
                        : "msg.hearthling.incense_lit_night"
        ), true);
        return stack;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.hearthling.umbral_incense.desc").withStyle(ChatFormatting.LIGHT_PURPLE));
        tooltip.add(Component.translatable("tooltip.hearthling.umbral_incense.restore").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.hearthling.umbral_incense.nostack").withStyle(ChatFormatting.DARK_GRAY));
    }
}

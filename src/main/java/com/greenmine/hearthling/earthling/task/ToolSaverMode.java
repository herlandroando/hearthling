package com.greenmine.hearthling.earthling.task;

import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShearsItem;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.item.TridentItem;

/**
 * Controls when an Earthling preserves tools/weapons at 1 remaining durability instead of breaking them.
 */
public enum ToolSaverMode {
    VALUABLE("tool_saver.hearthling.valuable", "Saver: Val"),
    ENCHANTED_ONLY("tool_saver.hearthling.enchanted_only", "Saver: Ench"),
    OFF("tool_saver.hearthling.off", "Saver: Off");

    private final String translationKey;
    private final String shortLabel;

    ToolSaverMode(String translationKey, String shortLabel) {
        this.translationKey = translationKey;
        this.shortLabel = shortLabel;
    }

    public String getTranslationKey() {
        return translationKey;
    }

    public String getShortLabel() {
        return shortLabel;
    }

    public ToolSaverMode next() {
        ToolSaverMode[] vals = values();
        return vals[(ordinal() + 1) % vals.length];
    }

    public static ToolSaverMode byIndex(int idx) {
        ToolSaverMode[] vals = values();
        if (idx < 0 || idx >= vals.length) return VALUABLE;
        return vals[idx];
    }

    public static boolean isProtected(ItemStack stack, ToolSaverMode mode) {
        if (stack == null || stack.isEmpty() || !stack.isDamageableItem()) {
            return false;
        }
        return shouldProtect(
                mode,
                stack.getMaxDamage(),
                stack.getDamageValue(),
                stack.isEnchanted(),
                isValuableTier(stack)
        );
    }

    public static boolean qualifiesForMode(ItemStack stack, ToolSaverMode mode) {
        if (stack == null || stack.isEmpty() || !stack.isDamageableItem() || mode == null || mode == OFF) {
            return false;
        }
        return switch (mode) {
            case VALUABLE -> stack.isEnchanted() || isValuableTier(stack);
            case ENCHANTED_ONLY -> stack.isEnchanted();
            case OFF -> false;
        };
    }

    public static boolean shouldProtect(
            ToolSaverMode mode,
            int maxDamage,
            int damageValue,
            boolean enchanted,
            boolean ironOrBetterTier
    ) {
        if (mode == null || mode == OFF || maxDamage <= 1) {
            return false;
        }
        int remaining = maxDamage - damageValue;
        if (remaining > 1) {
            return false;
        }
        return switch (mode) {
            case VALUABLE -> enchanted || ironOrBetterTier;
            case ENCHANTED_ONLY -> enchanted;
            case OFF -> false;
        };
    }

    public static boolean isValuableTier(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        if (stack.getItem() instanceof TridentItem || stack.getItem() instanceof FishingRodItem) {
            return true;
        }
        if (stack.getItem() instanceof TieredItem tiered) {
            Tier tier = tiered.getTier();
            return tier.getUses() >= 250 || tier.getAttackDamageBonus() >= 2.0f;
        }
        if (stack.getItem() instanceof BowItem || stack.getItem() instanceof CrossbowItem || stack.getItem() instanceof ShearsItem) {
            return stack.isEnchanted();
        }
        return false;
    }
}

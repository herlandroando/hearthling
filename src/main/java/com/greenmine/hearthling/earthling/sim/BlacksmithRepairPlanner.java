package com.greenmine.hearthling.earthling.sim;

import com.greenmine.hearthling.earthling.task.ToolSaverMode;
import com.greenmine.hearthling.settlement.BlacksmithMaterialFilter;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ShearsItem;

/**
 * Pure repair eligibility, threshold, durability-step, and material-matching helpers
 * shared between Blacksmith Anvil repairs and the Earthling Anvil station tray.
 */
public final class BlacksmithRepairPlanner {
    private BlacksmithRepairPlanner() {}

    /**
     * Returns true when {@code stack} is a damaged item at or past the 25% damage threshold,
     * has at most 2 durability remaining, or is protected by {@link ToolSaverMode}.
     */
    public static boolean needsRepair(ItemStack stack, ToolSaverMode saverMode) {
        if (stack == null || stack.isEmpty() || !stack.isDamageableItem() || !stack.isDamaged()) {
            return false;
        }
        return needsRepair(
                stack.getMaxDamage(),
                stack.getDamageValue(),
                ToolSaverMode.isProtected(stack, saverMode)
        );
    }

    /**
     * Pure-math variant of {@link #needsRepair(ItemStack, ToolSaverMode)} for unit tests.
     */
    public static boolean needsRepair(int maxDamage, int damageValue, boolean toolSaverProtected) {
        if (maxDamage <= 0 || damageValue <= 0) {
            return false;
        }
        if (toolSaverProtected) {
            return true;
        }
        int remaining = maxDamage - damageValue;
        return remaining <= 2 || damageValue >= computeRepairStep(maxDamage);
    }

    /**
     * Returns the durability restored per single repair material unit (25% of max durability, min 1).
     */
    public static int computeRepairStep(int maxDamage) {
        return Math.max(1, maxDamage / 4);
    }

    /**
     * Returns the number of repair material units (up to 4) needed to fully repair {@code damageValue}.
     */
    public static int computeMaxRepairUnits(int maxDamage, int damageValue) {
        if (maxDamage <= 0 || damageValue <= 0) {
            return 0;
        }
        int step = computeRepairStep(maxDamage);
        return Math.min(4, Math.max(1, (int) Math.ceil((double) damageValue / step)));
    }

    /**
     * Checks vanilla {@code isValidRepairItem} first, then falls back to sensible materials
     * for Earthling role tools (iron ingot for Shears; string for Bow, Crossbow, Fishing Rod).
     */
    public static boolean isValidRepairMaterial(ItemStack tool, ItemStack candidate) {
        if (tool == null || tool.isEmpty() || candidate == null || candidate.isEmpty()) {
            return false;
        }
        if (tool.getItem().isValidRepairItem(tool, candidate)) {
            return true;
        }
        if (tool.getItem() instanceof ShearsItem) {
            return candidate.is(Items.IRON_INGOT);
        }
        if (tool.getItem() instanceof BowItem
                || tool.getItem() instanceof CrossbowItem
                || tool.getItem() instanceof FishingRodItem) {
            return candidate.is(Items.STRING);
        }
        return false;
    }

    /**
     * Returns true when {@code tool}'s resolved material tier is allowed by {@code filter}.
     */
    public static boolean isTierAllowed(ItemStack tool, BlacksmithMaterialFilter filter) {
        if (tool == null || tool.isEmpty()) {
            return false;
        }
        BlacksmithMaterialFilter effective = filter != null ? filter : BlacksmithMaterialFilter.DEFAULT;
        if (effective.isEmpty()) {
            return false;
        }
        ResourceLocation key = BuiltInRegistries.ITEM.getKey(tool.getItem());
        String id = key != null ? key.toString() : "";
        return effective.allowsTier(BlacksmithNeedPlanner.resolveMaterialTier(id));
    }
}

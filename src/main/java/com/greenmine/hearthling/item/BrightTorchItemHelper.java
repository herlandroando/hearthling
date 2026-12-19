package com.greenmine.hearthling.item;

import com.greenmine.hearthling.settlement.BrightTorchRecord;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;

/**
 * Pure helper for reading/writing Bright Torch fuel (0..40) on ItemStacks via DataComponents.CUSTOM_DATA,
 * preserving stackability (up to 16) for fresh full-fuel torches.
 */
public final class BrightTorchItemHelper {
    public static final int MAX_FUEL = BrightTorchRecord.DEFAULT_MAX_HP;
    public static final String TAG_FUEL = "HearthlingTorchFuel";

    private BrightTorchItemHelper() {}

    public static boolean isCoalFuel(ItemStack stack) {
        return stack != null && !stack.isEmpty() && (stack.is(Items.COAL) || stack.is(Items.CHARCOAL));
    }

    public static int getFuel(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return 0;
        CustomData custom = stack.get(DataComponents.CUSTOM_DATA);
        if (custom == null) return MAX_FUEL;
        CompoundTag tag = custom.copyTag();
        if (!tag.contains(TAG_FUEL)) return MAX_FUEL;
        return Math.max(0, Math.min(MAX_FUEL, tag.getInt(TAG_FUEL)));
    }

    public static boolean isExtinguished(ItemStack stack) {
        return getFuel(stack) <= 0;
    }

    public static void setFuel(ItemStack stack, int fuel) {
        if (stack == null || stack.isEmpty()) return;
        int clamped = Math.max(0, Math.min(MAX_FUEL, fuel));
        if (clamped >= MAX_FUEL) {
            CustomData custom = stack.get(DataComponents.CUSTOM_DATA);
            if (custom != null) {
                CompoundTag tag = custom.copyTag();
                tag.remove(TAG_FUEL);
                if (tag.isEmpty()) {
                    stack.remove(DataComponents.CUSTOM_DATA);
                } else {
                    stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
                }
            }
            return;
        }
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putInt(TAG_FUEL, clamped));
    }

    public static boolean hasPartialOrEmptyFuel(ItemStack stack) {
        return stack != null && !stack.isEmpty() && getFuel(stack) < MAX_FUEL;
    }
}

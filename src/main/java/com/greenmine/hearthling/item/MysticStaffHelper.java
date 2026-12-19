package com.greenmine.hearthling.item;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/**
 * Pure helper for reading/writing Arcane Charge (0..100) and Reserve Overflow (0..900)
 * on {@link MysticStaffItem} stacks via {@link DataComponents#CUSTOM_DATA}.
 */
public final class MysticStaffHelper {
    public static final int MAX_CHARGE = 100;
    public static final int MAX_RESERVE = 900;
    public static final String TAG_CHARGE = "HearthlingArcaneCharge";
    public static final String TAG_RESERVE = "HearthlingArcaneReserve";

    private MysticStaffHelper() {}

    public static int getCharge(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return 0;
        CustomData custom = stack.get(DataComponents.CUSTOM_DATA);
        if (custom == null) return 0;
        CompoundTag tag = custom.copyTag();
        if (!tag.contains(TAG_CHARGE)) return 0;
        return Math.max(0, Math.min(MAX_CHARGE, tag.getInt(TAG_CHARGE)));
    }

    public static int getReserve(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return 0;
        CustomData custom = stack.get(DataComponents.CUSTOM_DATA);
        if (custom == null) return 0;
        CompoundTag tag = custom.copyTag();
        if (!tag.contains(TAG_RESERVE)) return 0;
        return Math.max(0, Math.min(MAX_RESERVE, tag.getInt(TAG_RESERVE)));
    }

    public static int getTotalPool(ItemStack stack) {
        return getCharge(stack) + getReserve(stack);
    }

    public static void setChargeAndReserve(ItemStack stack, int charge, int reserve) {
        if (stack == null || stack.isEmpty()) return;
        int clampedCharge = Math.max(0, Math.min(MAX_CHARGE, charge));
        int clampedReserve = Math.max(0, Math.min(MAX_RESERVE, reserve));
        // Automatically promote from reserve if charge < MAX_CHARGE
        if (clampedCharge < MAX_CHARGE && clampedReserve > 0) {
            int pull = Math.min(MAX_CHARGE - clampedCharge, clampedReserve);
            clampedCharge += pull;
            clampedReserve -= pull;
        }
        if (clampedCharge <= 0 && clampedReserve <= 0) {
            CustomData custom = stack.get(DataComponents.CUSTOM_DATA);
            if (custom != null) {
                CompoundTag tag = custom.copyTag();
                tag.remove(TAG_CHARGE);
                tag.remove(TAG_RESERVE);
                if (tag.isEmpty()) {
                    stack.remove(DataComponents.CUSTOM_DATA);
                } else {
                    stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
                }
            }
            return;
        }
        final int finalCharge = clampedCharge;
        final int finalReserve = clampedReserve;
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            tag.putInt(TAG_CHARGE, finalCharge);
            if (finalReserve > 0) {
                tag.putInt(TAG_RESERVE, finalReserve);
            } else {
                tag.remove(TAG_RESERVE);
            }
        });
    }

    /**
     * Adds {@code amount} Arcane Charge to the staff, overflowing into the reserve buffer
     * so high-value items (e.g., Copper Blocks) are not wasted.
     *
     * @return actual amount added
     */
    public static int addCharge(ItemStack stack, int amount) {
        if (stack == null || stack.isEmpty() || amount <= 0) return 0;
        int[] res = computeAddToPool(getCharge(stack), getReserve(stack), amount);
        if (res[2] <= 0) return 0;
        setChargeAndReserve(stack, res[0], res[1]);
        return res[2];
    }

    /**
     * Pure pool math for adding charge + reserve overflow: returns {@code [newCharge, newReserve, added]}.
     */
    public static int[] computeAddToPool(int charge, int reserve, int amount) {
        if (amount <= 0) return new int[]{Math.max(0, Math.min(MAX_CHARGE, charge)), Math.max(0, Math.min(MAX_RESERVE, reserve)), 0};
        int curCharge = Math.max(0, Math.min(MAX_CHARGE, charge));
        int curReserve = Math.max(0, Math.min(MAX_RESERVE, reserve));
        int curTotal = curCharge + curReserve;
        int maxTotal = MAX_CHARGE + MAX_RESERVE;
        int actualAdd = Math.min(amount, maxTotal - curTotal);
        if (actualAdd <= 0) return new int[]{curCharge, curReserve, 0};
        int newTotal = curTotal + actualAdd;
        int newCharge = Math.min(MAX_CHARGE, newTotal);
        int newReserve = Math.max(0, newTotal - newCharge);
        return new int[]{newCharge, newReserve, actualAdd};
    }

    /**
     * Consumes {@code cost} Arcane Charge from the staff and tops up the active bar from reserve.
     *
     * @return true if enough charge was available and consumed
     */
    public static boolean consumeCharge(ItemStack stack, int cost) {
        if (stack == null || stack.isEmpty() || cost <= 0) return false;
        int[] res = computeConsumeFromPool(getCharge(stack), getReserve(stack), cost);
        if (res == null) return false;
        setChargeAndReserve(stack, res[0], res[1]);
        return true;
    }

    /**
     * Pure pool math for consuming charge and promoting reserve: returns {@code [newCharge, newReserve]} or {@code null} if insufficient.
     */
    public static int[] computeConsumeFromPool(int charge, int reserve, int cost) {
        if (cost <= 0) return null;
        int curTotal = Math.max(0, charge) + Math.max(0, reserve);
        if (curTotal < cost) return null;
        int newTotal = curTotal - cost;
        int newCharge = Math.min(MAX_CHARGE, newTotal);
        int newReserve = Math.max(0, newTotal - newCharge);
        return new int[]{newCharge, newReserve};
    }

    public static boolean canAcceptAmountWithoutMajorWaste(ItemStack stack, int amount) {
        if (stack == null || stack.isEmpty() || amount <= 0) return false;
        int total = getTotalPool(stack);
        int cap = MAX_CHARGE + MAX_RESERVE;
        int space = cap - total;
        return space >= Math.min(amount, Math.max(1, amount / 2));
    }
}

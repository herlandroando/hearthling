package com.greenmine.hearthling.earthling.task;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.Locale;

/**
 * Pure, unit-testable balance rules for Copper Drill Boost:
 * consumes refined Copper Ingots (32 charges) or Copper Blocks (288 charges) to boost
 * the miner's active mining tool with 2.5x breaking speed, 50% durability preservation,
 * and up to 2 extra connected ore-vein burst breaks per ore mined.
 */
public final class CopperDrillLogic {
    public static final int INGOT_CHARGE = 32;
    public static final int BLOCK_CHARGE = 288;
    public static final int MAX_DRILL_CHARGE = 288;
    public static final float DRILL_SPEED_MULTIPLIER = 2.5F;
    public static final double DURABILITY_SAVE_CHANCE = 0.50D;
    public static final int MAX_ORE_BURST_EXTRA = 2;

    public static final TagKey<Item> TAG_INGOTS_COPPER = ItemTags.create(ResourceLocation.fromNamespaceAndPath("c", "ingots/copper"));
    public static final TagKey<Item> TAG_BLOCKS_COPPER = ItemTags.create(ResourceLocation.fromNamespaceAndPath("c", "storage_blocks/copper"));

    public enum DrillFuelKind {
        NONE(0),
        COPPER_INGOT(INGOT_CHARGE),
        COPPER_BLOCK(BLOCK_CHARGE);

        private final int chargeValue;

        DrillFuelKind(int chargeValue) {
            this.chargeValue = chargeValue;
        }

        public int getChargeValue() {
            return chargeValue;
        }
    }

    private CopperDrillLogic() {}

    public static DrillFuelKind classifyFuel(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return DrillFuelKind.NONE;
        }
        if (stack.is(Items.COPPER_INGOT) || stack.is(TAG_INGOTS_COPPER)) {
            return DrillFuelKind.COPPER_INGOT;
        }
        if (stack.is(Items.COPPER_BLOCK) || stack.is(TAG_BLOCKS_COPPER)) {
            return DrillFuelKind.COPPER_BLOCK;
        }
        ResourceLocation key = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return classifyFuelById(key != null ? key.toString() : "");
    }

    public static DrillFuelKind classifyFuelById(String itemId) {
        if (itemId == null || itemId.isBlank()) {
            return DrillFuelKind.NONE;
        }
        String id = itemId.toLowerCase(Locale.ROOT);
        if (id.equals("minecraft:copper_ingot") || id.endsWith(":copper_ingot")) {
            return DrillFuelKind.COPPER_INGOT;
        }
        if (id.equals("minecraft:copper_block") || id.endsWith(":copper_block")) {
            return DrillFuelKind.COPPER_BLOCK;
        }
        return DrillFuelKind.NONE;
    }

    public static boolean shouldPreserveDurability(double randomRoll) {
        return randomRoll >= 0.0D && randomRoll < DURABILITY_SAVE_CHANCE;
    }

    public static int computeMaxOreBurstExtras(int remainingCharge) {
        if (remainingCharge <= 0) {
            return 0;
        }
        return Math.min(MAX_ORE_BURST_EXTRA, remainingCharge);
    }
}

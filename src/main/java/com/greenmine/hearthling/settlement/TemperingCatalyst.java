package com.greenmine.hearthling.settlement;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Catalyst material applied on the Earthling Anvil (fueled by Coal/Charcoal)
 * to grant distinct Hearth-Forged tempering stats to repaired or crafted tools/gear.
 */
public enum TemperingCatalyst {
    AUTO("auto", "Auto (Any)", 0xFFC0B8D4),
    COPPER("copper", "Copper (Durability +30%)", 0xFFD97B48),
    REDSTONE("redstone", "Redstone (Speed +25%)", 0xFFE84855),
    AMETHYST("amethyst", "Amethyst (Power +2.0)", 0xFFC77DFF),
    LAPIS("lapis", "Lapis (XP/Luck +25%)", 0xFF3B82F6);

    private final String id;
    private final String displayLabel;
    private final int color;

    TemperingCatalyst(String id, String displayLabel, int color) {
        this.id = id;
        this.displayLabel = displayLabel;
        this.color = color;
    }

    public String getId() {
        return id;
    }

    public String getDisplayLabel() {
        return displayLabel;
    }

    public int getColor() {
        return color;
    }

    public Item getCatalystItem() {
        return switch (this) {
            case COPPER -> Items.COPPER_INGOT;
            case REDSTONE -> Items.REDSTONE;
            case AMETHYST -> Items.AMETHYST_SHARD;
            case LAPIS -> Items.LAPIS_LAZULI;
            case AUTO -> Items.AIR;
        };
    }

    public boolean matchesItem(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        if (this == AUTO) {
            return fromItem(stack) != null;
        }
        return stack.is(getCatalystItem());
    }

    public static TemperingCatalyst fromItem(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        if (stack.is(Items.COPPER_INGOT)) return COPPER;
        if (stack.is(Items.REDSTONE)) return REDSTONE;
        if (stack.is(Items.AMETHYST_SHARD)) return AMETHYST;
        if (stack.is(Items.LAPIS_LAZULI)) return LAPIS;
        return null;
    }

    public static boolean isForgeFuel(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        return stack.is(Items.COAL) || stack.is(Items.CHARCOAL);
    }

    public static TemperingCatalyst byNameOrDefault(String name, TemperingCatalyst fallback) {
        if (name == null || name.isBlank()) return fallback;
        for (TemperingCatalyst c : values()) {
            if (c.name().equalsIgnoreCase(name.trim()) || c.id.equalsIgnoreCase(name.trim())) {
                return c;
            }
        }
        return fallback;
    }

    public TemperingCatalyst next() {
        TemperingCatalyst[] vals = values();
        return vals[(this.ordinal() + 1) % vals.length];
    }
}

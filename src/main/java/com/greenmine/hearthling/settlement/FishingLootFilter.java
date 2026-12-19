package com.greenmine.hearthling.settlement;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;

import java.util.Locale;
import java.util.Set;

/**
 * Catch keep/discard filter for a {@link WorkAreaType#FISHING} Work Area.
 */
public enum FishingLootFilter {
    ALL("All", "All"),
    FISH_AND_TREASURE("Fish & Treasure", "Fish+Tr"),
    FISH_ONLY("Fish Only", "Fish");

    public enum CatchCategory {
        FISH,
        TREASURE,
        JUNK
    }

    private static final Set<String> KNOWN_FISH_IDS = Set.of(
            "minecraft:cod",
            "minecraft:salmon",
            "minecraft:tropical_fish",
            "minecraft:pufferfish"
    );

    private static final Set<String> KNOWN_JUNK_IDS = Set.of(
            "minecraft:lily_pad",
            "minecraft:bowl",
            "minecraft:leather",
            "minecraft:leather_boots",
            "minecraft:rotten_flesh",
            "minecraft:stick",
            "minecraft:string",
            "minecraft:potion",
            "minecraft:bone",
            "minecraft:ink_sac",
            "minecraft:tripwire_hook",
            "minecraft:bamboo"
    );

    private static final Set<String> KNOWN_TREASURE_IDS = Set.of(
            "minecraft:enchanted_book",
            "minecraft:name_tag",
            "minecraft:nautilus_shell",
            "minecraft:saddle",
            "minecraft:bow",
            "minecraft:fishing_rod"
    );

    private final String displayName;
    private final String shortLabel;

    FishingLootFilter(String displayName, String shortLabel) {
        this.displayName = displayName;
        this.shortLabel = shortLabel;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getShortLabel() {
        return shortLabel;
    }

    public FishingLootFilter next() {
        FishingLootFilter[] vals = values();
        return vals[(ordinal() + 1) % vals.length];
    }

    public boolean allowsCategory(CatchCategory category) {
        if (category == null) return false;
        return switch (this) {
            case ALL -> true;
            case FISH_AND_TREASURE -> category == CatchCategory.FISH || category == CatchCategory.TREASURE;
            case FISH_ONLY -> category == CatchCategory.FISH;
        };
    }

    public boolean allowsCatch(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        if (this == ALL) return true;
        return allowsCategory(classifyCatch(stack));
    }

    public static CatchCategory classifyCatch(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return CatchCategory.JUNK;
        if (stack.is(ItemTags.FISHES)) {
            return CatchCategory.FISH;
        }
        ResourceLocation key = BuiltInRegistries.ITEM.getKey(stack.getItem());
        String id = key != null ? key.toString() : "";
        boolean enchanted = stack.isEnchanted() || stack.has(DataComponents.STORED_ENCHANTMENTS);
        boolean isFood = stack.has(DataComponents.FOOD);
        return classifyCatchByFacts(id, enchanted, isFood);
    }

    /**
     * Pure classification helper usable in unit tests without live registries.
     */
    public static CatchCategory classifyCatchByFacts(String itemId, boolean enchanted, boolean isFood) {
        String id = itemId == null ? "" : itemId.trim().toLowerCase(Locale.ROOT);
        if (id.isEmpty()) return CatchCategory.JUNK;
        if (KNOWN_FISH_IDS.contains(id) || id.endsWith("_fish") || id.contains("salmon") || id.contains("cod")) {
            return CatchCategory.FISH;
        }
        if (KNOWN_TREASURE_IDS.contains(id) || enchanted) {
            return CatchCategory.TREASURE;
        }
        if (KNOWN_JUNK_IDS.contains(id)) {
            return CatchCategory.JUNK;
        }
        // Modded fish/seafood foods default to FISH; unknown non-food items default to TREASURE if not junk
        return isFood ? CatchCategory.FISH : CatchCategory.TREASURE;
    }

    public static FishingLootFilter byNameOrDefault(String name, FishingLootFilter fallback) {
        if (name == null || name.isBlank()) return fallback;
        try {
            return valueOf(name.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ignored) {
            return fallback;
        }
    }
}

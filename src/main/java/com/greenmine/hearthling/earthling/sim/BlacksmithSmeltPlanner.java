package com.greenmine.hearthling.earthling.sim;

import com.greenmine.hearthling.settlement.CookItemFilter;

import java.util.Locale;
import java.util.Set;

/**
 * Pure smelting-eligibility planner for Blacksmith Earthlings.
 * Rejects food recipes (owned by Cook) and applies safe default ore/metal smelting
 * unless the player configures an explicit Smelt whitelist or blacklist.
 */
public final class BlacksmithSmeltPlanner {
    private static final Set<String> NON_ORE_DEFAULT_SKIP_OUTPUTS = Set.of(
            "minecraft:charcoal",
            "minecraft:stone",
            "minecraft:smooth_stone",
            "minecraft:deepslate",
            "minecraft:glass",
            "minecraft:terracotta",
            "minecraft:brick",
            "minecraft:nether_brick",
            "minecraft:sponge",
            "minecraft:lime_dye",
            "minecraft:green_dye",
            "minecraft:popped_chorus_fruit"
    );

    private BlacksmithSmeltPlanner() {}

    public static boolean shouldSmelt(
            CookItemFilter filter,
            String inputId,
            String outputId,
            Set<String> inputTagIds,
            Set<String> outputTagIds,
            boolean isFoodInput,
            boolean isFoodOutput
    ) {
        if (isFoodInput || isFoodOutput) {
            return false;
        }
        String normIn = normalize(inputId);
        String normOut = normalize(outputId);
        if (normIn.isEmpty() || normOut.isEmpty()) {
            return false;
        }

        if (filter != null && filter.isExplicitWhitelist()) {
            return filter.matchesOutputItemId(normOut);
        }

        if (filter != null && filter.isBlacklist() && !filter.matchesOutputItemId(normOut)) {
            return false;
        }

        return isDefaultSafeNonFoodSmelt(normIn, normOut, inputTagIds, outputTagIds);
    }

    /**
     * In default "Any" mode, automatically smelts ores, raw metals, ancient debris,
     * and modded ingot/nugget smelting recipes while leaving building blocks and logs untouched.
     */
    public static boolean isDefaultSafeNonFoodSmelt(
            String inputId,
            String outputId,
            Set<String> inputTagIds,
            Set<String> outputTagIds
    ) {
        String normIn = normalize(inputId);
        String normOut = normalize(outputId);
        if (normIn.isEmpty() || normOut.isEmpty()) {
            return false;
        }
        if (NON_ORE_DEFAULT_SKIP_OUTPUTS.contains(normOut)) {
            return false;
        }
        String outPath = stripNamespace(normOut);
        if (outPath.startsWith("cracked_") || outPath.endsWith("_terracotta") || outPath.endsWith("_glass")) {
            return false;
        }

        if (hasAnyTag(inputTagIds, "c:ores", "c:raw_materials",
                "minecraft:iron_ores", "minecraft:gold_ores", "minecraft:copper_ores",
                "minecraft:coal_ores", "minecraft:diamond_ores", "minecraft:emerald_ores",
                "minecraft:lapis_ores", "minecraft:redstone_ores")) {
            return true;
        }
        if (hasAnyTag(outputTagIds, "c:ingots", "c:nuggets", "c:gems")) {
            return true;
        }

        String inPath = stripNamespace(normIn);
        if (inPath.startsWith("raw_") || inPath.endsWith("_ore") || normIn.equals("minecraft:ancient_debris")) {
            return true;
        }
        if (outPath.endsWith("_ingot") || outPath.endsWith("_nugget") || normOut.equals("minecraft:netherite_scrap")) {
            return true;
        }
        return false;
    }

    private static boolean hasAnyTag(Set<String> tags, String... candidates) {
        if (tags == null || tags.isEmpty()) return false;
        for (String c : candidates) {
            if (tags.contains(c)) return true;
        }
        return false;
    }

    private static String normalize(String id) {
        return id == null ? "" : id.trim().toLowerCase(Locale.ROOT);
    }

    private static String stripNamespace(String id) {
        int colon = id.indexOf(':');
        return colon >= 0 ? id.substring(colon + 1) : id;
    }
}

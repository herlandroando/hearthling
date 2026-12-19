package com.greenmine.hearthling.client.gui;

import com.greenmine.hearthling.earthling.sim.BlacksmithSmeltPlanner;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Client-side catalog of non-food smelting and blasting output items
 * discovered dynamically from the active RecipeManager for Blacksmith Smelt filtering.
 */
public final class BlacksmithCatalogHelper {
    private static RecipeManager cachedRecipeManager = null;
    private static int cachedRecipeCount = -1;
    private static List<CookCatalogHelper.CatalogEntry> cachedAllEntries = null;

    private BlacksmithCatalogHelper() {}

    public static void clearCache() {
        cachedRecipeManager = null;
        cachedRecipeCount = -1;
        cachedAllEntries = null;
    }

    public static List<CookCatalogHelper.CatalogEntry> buildCatalog(String searchQuery) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return List.of();
        RecipeManager mgr = mc.level.getRecipeManager();
        int totalRecipes = mgr.getRecipes().size();

        if (cachedAllEntries == null || cachedRecipeManager != mgr || cachedRecipeCount != totalRecipes) {
            var registries = mc.level.registryAccess();
            Map<String, CookCatalogHelper.CatalogEntry> dedup = new LinkedHashMap<>();
            Set<String> defaultOreOutputs = new HashSet<>();

            for (RecipeHolder<?> holder : mgr.getRecipes()) {
                Recipe<?> recipe = holder.value();
                RecipeType<?> type = recipe.getType();
                if (type != RecipeType.SMELTING && type != RecipeType.BLASTING) continue;
                ItemStack result = recipe.getResultItem(registries);
                if (result.isEmpty() || result.has(DataComponents.FOOD)) continue;
                ResourceLocation key = BuiltInRegistries.ITEM.getKey(result.getItem());
                if (key == null) continue;
                String itemId = key.toString();

                Set<String> outTags = new HashSet<>();
                result.getTags().forEach(tk -> outTags.add(tk.location().toString()));
                if (BlacksmithSmeltPlanner.isDefaultSafeNonFoodSmelt("minecraft:raw_placeholder", itemId, Set.of(), outTags)) {
                    defaultOreOutputs.add(itemId);
                }

                if (dedup.containsKey(itemId)) continue;
                String name = result.getHoverName().getString();
                dedup.put(itemId, new CookCatalogHelper.CatalogEntry(
                        itemId, result.copyWithCount(1), name, false, defaultOreOutputs.contains(itemId)));
            }

            List<CookCatalogHelper.CatalogEntry> base = new ArrayList<>(dedup.values());
            // Re-sync default-ore marker (in case a non-ore recipe came before an ore recipe) and sort ores/ingots first
            List<CookCatalogHelper.CatalogEntry> tagged = new ArrayList<>(base.size());
            for (CookCatalogHelper.CatalogEntry entry : base) {
                boolean isDefaultOre = defaultOreOutputs.contains(entry.itemId());
                tagged.add(new CookCatalogHelper.CatalogEntry(
                        entry.itemId(), entry.stack(), entry.displayName(), false, isDefaultOre));
            }
            tagged.sort(Comparator.comparing((CookCatalogHelper.CatalogEntry e) -> !e.isCrafted())
                    .thenComparing(CookCatalogHelper.CatalogEntry::displayName, String.CASE_INSENSITIVE_ORDER));
            cachedAllEntries = List.copyOf(tagged);
            cachedRecipeManager = mgr;
            cachedRecipeCount = totalRecipes;
        }

        String q = searchQuery == null ? "" : searchQuery.trim().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) {
            return cachedAllEntries;
        }
        List<CookCatalogHelper.CatalogEntry> out = new ArrayList<>();
        for (CookCatalogHelper.CatalogEntry entry : cachedAllEntries) {
            if (entry.displayName().toLowerCase(Locale.ROOT).contains(q)
                    || entry.itemId().toLowerCase(Locale.ROOT).contains(q)) {
                out.add(entry);
            }
        }
        return out;
    }
}

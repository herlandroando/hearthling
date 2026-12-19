package com.greenmine.hearthling.client.gui;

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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Client-side catalog of cookable, cutting-board, and craftable food output items
 * discovered dynamically from the active RecipeManager (vanilla + modded).
 */
public final class CookCatalogHelper {
    public record CatalogEntry(String itemId, ItemStack stack, String displayName, boolean isFood, boolean isCrafted) {}

    private static RecipeManager cachedRecipeManager = null;
    private static int cachedRecipeCount = -1;
    private static List<CatalogEntry> cachedAllEntries = null;

    private CookCatalogHelper() {}

    public static void clearCache() {
        cachedRecipeManager = null;
        cachedRecipeCount = -1;
        cachedAllEntries = null;
    }

    public static List<CatalogEntry> buildCatalog(String searchQuery, boolean foodOnly) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return List.of();
        RecipeManager mgr = mc.level.getRecipeManager();
        int totalRecipes = mgr.getRecipes().size();

        if (cachedAllEntries == null || cachedRecipeManager != mgr || cachedRecipeCount != totalRecipes) {
            var registries = mc.level.registryAccess();
            Map<String, CatalogEntry> dedup = new LinkedHashMap<>();

            // Pass 1: Food smelting, smoking, campfire, cooking pots, skillets, cutting boards
            for (RecipeHolder<?> holder : mgr.getRecipes()) {
                Recipe<?> recipe = holder.value();
                if (!isCookOrPrepRecipeType(recipe.getType())) continue;
                ItemStack result = recipe.getResultItem(registries);
                if (result.isEmpty() || !result.has(DataComponents.FOOD)) continue;
                addCatalogEntry(dedup, result, false);
            }

            // Pass 2: Crafting Table food recipes (e.g. Bread, Cookie, Pumpkin Pie, modded dishes)
            for (RecipeHolder<?> holder : mgr.getRecipes()) {
                Recipe<?> recipe = holder.value();
                if (recipe.getType() != RecipeType.CRAFTING || recipe.isSpecial()) continue;
                ItemStack result = recipe.getResultItem(registries);
                if (result.isEmpty() || !result.has(DataComponents.FOOD)) continue;
                addCatalogEntry(dedup, result, true);
            }

            List<CatalogEntry> base = new ArrayList<>(dedup.values());
            base.sort(Comparator.comparing(CatalogEntry::displayName, String.CASE_INSENSITIVE_ORDER));
            cachedAllEntries = List.copyOf(base);
            cachedRecipeManager = mgr;
            cachedRecipeCount = totalRecipes;
        }

        String q = searchQuery == null ? "" : searchQuery.trim().toLowerCase(Locale.ROOT);
        List<CatalogEntry> out = new ArrayList<>();
        for (CatalogEntry entry : cachedAllEntries) {
            if (foodOnly && !entry.isFood()) continue;
            if (q.isEmpty()
                    || entry.displayName().toLowerCase(Locale.ROOT).contains(q)
                    || entry.itemId().toLowerCase(Locale.ROOT).contains(q)) {
                out.add(entry);
            }
        }
        return out;
    }

    private static void addCatalogEntry(Map<String, CatalogEntry> dedup, ItemStack result, boolean isCrafted) {
        if (result.isEmpty()) return;
        boolean isFood = result.has(DataComponents.FOOD);
        ResourceLocation key = BuiltInRegistries.ITEM.getKey(result.getItem());
        if (key == null) return;
        String itemId = key.toString();
        if (dedup.containsKey(itemId)) return;

        String name = result.getHoverName().getString();
        dedup.put(itemId, new CatalogEntry(itemId, result.copyWithCount(1), name, isFood, isCrafted));
    }

    private static boolean isCookOrPrepRecipeType(RecipeType<?> type) {
        if (type == RecipeType.SMELTING
                || type == RecipeType.SMOKING
                || type == RecipeType.CAMPFIRE_COOKING) {
            return true;
        }
        ResourceLocation typeId = BuiltInRegistries.RECIPE_TYPE.getKey(type);
        if (typeId == null || "minecraft".equals(typeId.getNamespace())) {
            return false;
        }
        String path = typeId.getPath().toLowerCase(Locale.ROOT);
        return path.contains("cooking")
                || path.contains("cutting")
                || path.contains("baking")
                || path.contains("roasting")
                || path.contains("frying")
                || path.contains("smoking")
                || path.contains("grill");
    }
}

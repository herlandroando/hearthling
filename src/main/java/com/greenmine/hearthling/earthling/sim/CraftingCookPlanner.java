package com.greenmine.hearthling.earthling.sim;

import com.greenmine.hearthling.earthling.task.TaskSettings;
import com.greenmine.hearthling.entity.EarthlingEntity;
import com.greenmine.hearthling.entity.EarthlingInventory;
import com.greenmine.hearthling.settlement.CookItemFilter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Predicate;

/**
 * Handles autonomous Crafting Table food recipes ({@link RecipeType#CRAFTING}) for Cook Earthlings,
 * including reversible-cycle detection, high-value/hazard guardrails, and rollback-safe extraction.
 */
public final class CraftingCookPlanner {
    private static final TagKey<Block> COMMON_CRAFTING_TABLES_TAG =
            BlockTags.create(ResourceLocation.fromNamespaceAndPath("c", "player_workstations/crafting_tables"));
    private static final TagKey<Item> TAG_GOLD_INGOTS =
            ItemTags.create(ResourceLocation.fromNamespaceAndPath("c", "ingots/gold"));
    private static final TagKey<Item> TAG_GOLD_NUGGETS =
            ItemTags.create(ResourceLocation.fromNamespaceAndPath("c", "nuggets/gold"));
    private static final TagKey<Item> TAG_GOLD_STORAGE =
            ItemTags.create(ResourceLocation.fromNamespaceAndPath("c", "storage_blocks/gold"));
    private static final TagKey<Item> TAG_GEMS =
            ItemTags.create(ResourceLocation.fromNamespaceAndPath("c", "gems"));
    private static final TagKey<Item> TAG_NETHERITE_INGOTS =
            ItemTags.create(ResourceLocation.fromNamespaceAndPath("c", "ingots/netherite"));

    private static final Set<String> GUARDED_HAZARD_OR_VALUABLE_OUTPUT_IDS = Set.of(
            "minecraft:golden_apple",
            "minecraft:enchanted_golden_apple",
            "minecraft:golden_carrot",
            "minecraft:suspicious_stew",
            "minecraft:pufferfish",
            "minecraft:rotten_flesh",
            "minecraft:spider_eye",
            "minecraft:poisonous_potato"
    );

    private static final Set<String> PRECIOUS_INGREDIENT_IDS = Set.of(
            "minecraft:gold_ingot",
            "minecraft:gold_nugget",
            "minecraft:gold_block",
            "minecraft:raw_gold",
            "minecraft:diamond",
            "minecraft:diamond_block",
            "minecraft:emerald",
            "minecraft:emerald_block",
            "minecraft:netherite_ingot",
            "minecraft:netherite_scrap",
            "minecraft:netherite_block",
            "minecraft:nether_star",
            "minecraft:totem_of_undying",
            "minecraft:ghast_tear"
    );

    public record CraftCandidate(
            RecipeHolder<CraftingRecipe> holder,
            ItemStack result,
            NonNullList<Ingredient> ingredients,
            boolean guardedHighValueOrHazard
    ) {}

    private record CraftingFoodCache(int totalRecipeCount, List<CraftCandidate> candidates) {}

    private static final Map<RecipeManager, CraftingFoodCache> CRAFTING_FOOD_CACHE =
            Collections.synchronizedMap(new WeakHashMap<>());

    private CraftingCookPlanner() {}

    public static boolean isCraftingTableState(BlockState state) {
        if (state == null || state.isAir()) return false;
        if (state.is(Blocks.CRAFTING_TABLE) || state.is(COMMON_CRAFTING_TABLES_TAG)) {
            return true;
        }
        ResourceLocation key = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        if (key == null || "minecraft".equals(key.getNamespace())) {
            return false;
        }
        String path = key.getPath().toLowerCase(Locale.ROOT);
        return path.equals("crafting_table") || path.endsWith("_crafting_table");
    }

    public static boolean hasCraftableFoodFromPool(
            ServerLevel level,
            CookItemFilter filter,
            List<ItemStack> availablePool
    ) {
        return findCraftableRecipeFromPool(level, filter, availablePool) != null;
    }

    public static CraftCandidate findCraftableRecipeFromPool(
            ServerLevel level,
            CookItemFilter filter,
            List<ItemStack> availablePool
    ) {
        if (level == null || availablePool == null || availablePool.isEmpty()) return null;
        CookItemFilter effectiveFilter = filter != null ? filter : CookItemFilter.ANY;
        boolean explicitWhitelist = effectiveFilter.isExplicitWhitelist();

        for (CraftCandidate candidate : getFoodCraftingCandidates(level)) {
            if (!effectiveFilter.matchesOutputStack(candidate.result())) {
                continue;
            }
            if (!explicitWhitelist && candidate.guardedHighValueOrHazard()) {
                continue;
            }
            List<ItemStack> matchedSlots = matchAllFromPool(availablePool, candidate.ingredients());
            if (matchedSlots == null) {
                continue;
            }
            CraftingRecipe recipe = candidate.holder().value();
            CraftingInput testInput = buildCraftingInput(recipe, matchedSlots);
            if (!recipe.matches(testInput, level)) {
                continue;
            }
            return candidate;
        }
        return null;
    }

    public static boolean executeCraftAtTable(
            ServerLevel level,
            EarthlingEntity earthling,
            TaskSettings settings,
            CookItemFilter filter,
            BlockPos tablePos
    ) {
        if (level == null || earthling == null || settings == null || tablePos == null) return false;
        if (!isCraftingTableState(level.getBlockState(tablePos))) return false;
        if (!earthling.ensureStorageReadyForHarvest(settings)) return false;

        EarthlingInventory inv = earthling.getEarthlingInventory();
        ServerLevel chestLevel = earthling.resolveLinkedChestLevel(level.getServer());
        BlockPos chestPos = earthling.getLinkedChestPos();
        CookItemFilter effectiveFilter = filter != null ? filter : CookItemFilter.ANY;

        List<ItemStack> availablePool = CookingController.collectCookAvailablePool(level, earthling, inv, chestLevel, chestPos);
        CraftCandidate candidate = findCraftableRecipeFromPool(level, effectiveFilter, availablePool);
        if (candidate == null) return false;

        CraftingRecipe recipe = candidate.holder().value();
        NonNullList<Ingredient> ingredients = candidate.ingredients();
        List<ItemStack> slotStacks = new ArrayList<>(ingredients.size());
        List<ItemStack> consumed = new ArrayList<>();

        for (Ingredient ing : ingredients) {
            if (ing.isEmpty()) {
                slotStacks.add(ItemStack.EMPTY);
                continue;
            }
            ItemStack extracted = CookingController.extractCookOne(level, earthling, ing::test, inv, chestLevel, chestPos);
            if (extracted.isEmpty()) {
                if (!consumed.isEmpty()) {
                    earthling.routeDropsToChestOrGround(level, tablePos.above(), consumed);
                }
                return false;
            }
            consumed.add(extracted.copy());
            slotStacks.add(extracted);
        }

        CraftingInput input = buildCraftingInput(recipe, slotStacks);
        if (!recipe.matches(input, level)) {
            earthling.routeDropsToChestOrGround(level, tablePos.above(), consumed);
            return false;
        }

        ItemStack crafted = recipe.assemble(input, level.registryAccess());
        if (crafted.isEmpty()) {
            crafted = candidate.result().copy();
        }
        if (crafted.isEmpty()) {
            earthling.routeDropsToChestOrGround(level, tablePos.above(), consumed);
            return false;
        }

        List<ItemStack> outputs = new ArrayList<>();
        outputs.add(crafted);
        NonNullList<ItemStack> remainders = recipe.getRemainingItems(input);
        for (ItemStack rem : remainders) {
            if (!rem.isEmpty()) {
                outputs.add(rem);
            }
        }

        earthling.swing(InteractionHand.MAIN_HAND);
        level.playSound(null, tablePos, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.7f, 1.15f);
        level.sendParticles(ParticleTypes.HAPPY_VILLAGER,
                tablePos.getX() + 0.5, tablePos.getY() + 1.05, tablePos.getZ() + 0.5,
                3, 0.2, 0.15, 0.2, 0.02);
        earthling.routeDropsToChestOrGround(level, tablePos.above(), outputs);
        return true;
    }

    static CraftingInput buildCraftingInput(CraftingRecipe recipe, List<ItemStack> slotStacks) {
        if (recipe instanceof ShapedRecipe shaped) {
            int w = Math.max(1, shaped.getWidth());
            int h = Math.max(1, shaped.getHeight());
            int expected = w * h;
            List<ItemStack> grid = new ArrayList<>(expected);
            for (int i = 0; i < expected; i++) {
                grid.add(i < slotStacks.size() ? slotStacks.get(i) : ItemStack.EMPTY);
            }
            return CraftingInput.of(w, h, grid);
        }
        List<ItemStack> compact = new ArrayList<>();
        for (ItemStack s : slotStacks) {
            if (!s.isEmpty()) {
                compact.add(s);
            }
        }
        int count = compact.size();
        int width = count <= 1 ? 1 : (count <= 4 ? 2 : 3);
        int height = count <= 1 ? 1 : (count <= 2 ? 1 : (count <= 4 ? 2 : (count <= 6 ? 2 : 3)));
        while (width * height < count) {
            height++;
        }
        List<ItemStack> padded = new ArrayList<>(width * height);
        for (int i = 0; i < width * height; i++) {
            padded.add(i < compact.size() ? compact.get(i) : ItemStack.EMPTY);
        }
        return CraftingInput.of(width, height, padded);
    }

    private static List<CraftCandidate> getFoodCraftingCandidates(ServerLevel level) {
        RecipeManager mgr = level.getRecipeManager();
        int totalCount = mgr.getRecipes().size();
        synchronized (CRAFTING_FOOD_CACHE) {
            CraftingFoodCache cached = CRAFTING_FOOD_CACHE.get(mgr);
            if (cached != null && cached.totalRecipeCount() == totalCount) {
                return cached.candidates();
            }
        }

        var registries = level.registryAccess();
        List<RecipeHolder<CraftingRecipe>> rawFoodRecipes = new ArrayList<>();
        Map<Item, Set<Item>> singleFoodInputToOutputs = new HashMap<>();

        for (RecipeHolder<CraftingRecipe> holder : mgr.getAllRecipesFor(RecipeType.CRAFTING)) {
            CraftingRecipe recipe = holder.value();
            if (recipe.isSpecial()) continue;
            ItemStack result = recipe.getResultItem(registries);
            if (result.isEmpty() || !result.has(DataComponents.FOOD)) continue;
            NonNullList<Ingredient> ingredients = recipe.getIngredients();
            if (ingredients.isEmpty() || ingredients.size() > 9) continue;

            boolean hasAnyNonEmpty = false;
            for (Ingredient ing : ingredients) {
                if (!ing.isEmpty()) {
                    hasAnyNonEmpty = true;
                    break;
                }
            }
            if (!hasAnyNonEmpty) continue;

            rawFoodRecipes.add(holder);
            Item singleFoodIn = resolveUniformSingleFoodInput(ingredients);
            if (singleFoodIn != null && singleFoodIn != result.getItem()) {
                singleFoodInputToOutputs
                        .computeIfAbsent(singleFoodIn, k -> new HashSet<>())
                        .add(result.getItem());
            }
        }

        List<CraftCandidate> built = new ArrayList<>();
        for (RecipeHolder<CraftingRecipe> holder : rawFoodRecipes) {
            CraftingRecipe recipe = holder.value();
            ItemStack result = recipe.getResultItem(registries);
            NonNullList<Ingredient> ingredients = recipe.getIngredients();

            Item singleFoodIn = resolveUniformSingleFoodInput(ingredients);
            if (singleFoodIn != null && isReversibleFoodPair(singleFoodInputToOutputs, singleFoodIn, result.getItem())) {
                continue;
            }

            boolean guarded = isGuardedHighValueOrHazard(result, ingredients);
            built.add(new CraftCandidate(holder, result.copy(), ingredients, guarded));
        }

        List<CraftCandidate> immutable = List.copyOf(built);
        synchronized (CRAFTING_FOOD_CACHE) {
            CRAFTING_FOOD_CACHE.put(mgr, new CraftingFoodCache(totalCount, immutable));
        }
        return immutable;
    }

    /**
     * Pure-logic check for reversible food-to-food conversion pairs (e.g. 1 pie &lt;-&gt; 4 slices)
     * so Earthlings never loop infinitely against the linked chest.
     */
    public static <T> boolean isReversibleFoodPair(Map<T, Set<T>> foodInputToOutputs, T inputItem, T outputItem) {
        if (foodInputToOutputs == null || inputItem == null || outputItem == null) return false;
        if (inputItem.equals(outputItem)) return true;
        Set<T> reverseOutputs = foodInputToOutputs.get(outputItem);
        return reverseOutputs != null && reverseOutputs.contains(inputItem);
    }

    private static Item resolveUniformSingleFoodInput(NonNullList<Ingredient> ingredients) {
        Item common = null;
        for (Ingredient ing : ingredients) {
            if (ing.isEmpty()) continue;
            ItemStack[] options = ing.getItems();
            if (options.length != 1) return null;
            ItemStack opt = options[0];
            if (opt.isEmpty() || !opt.has(DataComponents.FOOD)) return null;
            if (common == null) {
                common = opt.getItem();
            } else if (common != opt.getItem()) {
                return null;
            }
        }
        return common;
    }

    public static boolean isGuardedHighValueOrHazard(ItemStack result, List<Ingredient> ingredients) {
        if (result == null || result.isEmpty()) return true;
        ResourceLocation outKey = BuiltInRegistries.ITEM.getKey(result.getItem());
        String outId = outKey != null ? outKey.toString() : "";

        boolean hasHarmfulEffect = false;
        FoodProperties food = result.get(DataComponents.FOOD);
        if (food != null) {
            for (FoodProperties.PossibleEffect eff : food.effects()) {
                if (eff.effect() != null
                        && eff.effect().getEffect().value().getCategory() == MobEffectCategory.HARMFUL) {
                    hasHarmfulEffect = true;
                    break;
                }
            }
        }

        boolean hasPreciousIngredient = false;
        if (ingredients != null) {
            for (Ingredient ing : ingredients) {
                if (ing == null || ing.isEmpty()) continue;
                for (ItemStack opt : ing.getItems()) {
                    if (isPreciousIngredientStack(opt)) {
                        hasPreciousIngredient = true;
                        break;
                    }
                }
                if (hasPreciousIngredient) break;
            }
        }
        return isGuardedHighValueOrHazardIds(outId, hasHarmfulEffect, hasPreciousIngredient);
    }

    /**
     * Pure-logic guardrail evaluation testable without Minecraft registry bootstrap.
     */
    public static boolean isGuardedHighValueOrHazardIds(
            String outputItemId,
            boolean hasHarmfulEffect,
            boolean hasPreciousIngredient
    ) {
        if (hasHarmfulEffect || hasPreciousIngredient) return true;
        if (outputItemId == null || outputItemId.isBlank()) return true;
        return GUARDED_HAZARD_OR_VALUABLE_OUTPUT_IDS.contains(outputItemId.trim().toLowerCase(Locale.ROOT));
    }

    public static boolean isPreciousIngredientId(String itemId, Set<String> tagIds) {
        if (itemId != null && PRECIOUS_INGREDIENT_IDS.contains(itemId.trim().toLowerCase(Locale.ROOT))) {
            return true;
        }
        if (tagIds != null) {
            return tagIds.contains("c:ingots/gold")
                    || tagIds.contains("c:nuggets/gold")
                    || tagIds.contains("c:storage_blocks/gold")
                    || tagIds.contains("c:gems")
                    || tagIds.contains("c:ingots/netherite");
        }
        return false;
    }

    private static boolean isPreciousIngredientStack(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        if (stack.is(TAG_GOLD_INGOTS)
                || stack.is(TAG_GOLD_NUGGETS)
                || stack.is(TAG_GOLD_STORAGE)
                || stack.is(TAG_GEMS)
                || stack.is(TAG_NETHERITE_INGOTS)) {
            return true;
        }
        ResourceLocation key = BuiltInRegistries.ITEM.getKey(stack.getItem());
        String id = key != null ? key.toString() : "";
        return isPreciousIngredientId(id, null);
    }

    static List<ItemStack> matchAllFromPool(List<ItemStack> availablePool, NonNullList<Ingredient> ingredients) {
        List<ItemStack> simulated = new ArrayList<>(availablePool.size());
        for (ItemStack s : availablePool) {
            if (!s.isEmpty()) {
                simulated.add(s.copy());
            }
        }
        List<ItemStack> matchedSlots = new ArrayList<>(ingredients.size());
        for (Ingredient ing : ingredients) {
            if (ing.isEmpty()) {
                matchedSlots.add(ItemStack.EMPTY);
                continue;
            }
            ItemStack taken = consumeFirstMatching(simulated, ing::test);
            if (taken.isEmpty()) {
                return null;
            }
            matchedSlots.add(taken);
        }
        return matchedSlots;
    }

    private static ItemStack consumeFirstMatching(List<ItemStack> pool, Predicate<ItemStack> matcher) {
        for (ItemStack st : pool) {
            if (!st.isEmpty() && matcher.test(st)) {
                ItemStack single = st.copyWithCount(1);
                st.shrink(1);
                return single;
            }
        }
        return ItemStack.EMPTY;
    }
}

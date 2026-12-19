package com.greenmine.hearthling.earthling.sim;

import com.greenmine.hearthling.settlement.CookItemFilter;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class CraftingCookPlannerTest {

    @Test
    void highValueAndHazardGuardrailsBlockUnlessExplicitlyWhitelisted() {
        assertTrue(CraftingCookPlanner.isGuardedHighValueOrHazardIds("minecraft:golden_apple", false, false));
        assertTrue(CraftingCookPlanner.isGuardedHighValueOrHazardIds("minecraft:enchanted_golden_apple", false, false));
        assertTrue(CraftingCookPlanner.isGuardedHighValueOrHazardIds("minecraft:golden_carrot", false, false));
        assertTrue(CraftingCookPlanner.isGuardedHighValueOrHazardIds("minecraft:suspicious_stew", false, false));
        assertTrue(CraftingCookPlanner.isGuardedHighValueOrHazardIds("mod:poison_cookie", true, false));
        assertTrue(CraftingCookPlanner.isGuardedHighValueOrHazardIds("mod:gilded_treat", false, true));

        assertFalse(CraftingCookPlanner.isGuardedHighValueOrHazardIds("minecraft:bread", false, false));
        assertFalse(CraftingCookPlanner.isGuardedHighValueOrHazardIds("minecraft:pumpkin_pie", false, false));
        assertFalse(CraftingCookPlanner.isGuardedHighValueOrHazardIds("minecraft:cookie", false, false));

        assertTrue(CraftingCookPlanner.isPreciousIngredientId("minecraft:gold_ingot", Set.of()));
        assertTrue(CraftingCookPlanner.isPreciousIngredientId("mod:ruby", Set.of("c:gems")));
        assertFalse(CraftingCookPlanner.isPreciousIngredientId("minecraft:wheat", Set.of("c:crops/wheat")));

        CookItemFilter whitelist = CookItemFilter.ofWhitelist(List.of("minecraft:golden_carrot"));
        assertTrue(whitelist.isExplicitWhitelist());
        assertTrue(whitelist.matchesOutputItemId("minecraft:golden_carrot"));

        CookItemFilter denyBread = CookItemFilter.ofBlacklist(List.of("minecraft:bread"));
        assertFalse(denyBread.isExplicitWhitelist());
        assertFalse(denyBread.matchesOutputItemId("minecraft:bread"));
        assertTrue(denyBread.matchesOutputItemId("minecraft:cookie"));
    }

    @Test
    void reversibleFoodPairDetectionCatchesCycles() {
        Map<String, Set<String>> edges = Map.of(
                "mod:pie", Set.of("mod:pie_slice"),
                "mod:pie_slice", Set.of("mod:pie"),
                "mod:dough", Set.of("mod:toast")
        );

        assertTrue(CraftingCookPlanner.isReversibleFoodPair(edges, "mod:pie", "mod:pie_slice"));
        assertTrue(CraftingCookPlanner.isReversibleFoodPair(edges, "mod:pie_slice", "mod:pie"));
        assertFalse(CraftingCookPlanner.isReversibleFoodPair(edges, "mod:dough", "mod:toast"));
    }

    @Test
    void configurableFuelRulesDefaultToCoalAndCharcoalAndProtectGear() {
        List<String> defaultRules = List.of("minecraft:coal", "minecraft:charcoal");

        assertTrue(CookingController.isSafeFuelMatch(
                defaultRules, "minecraft:coal", Set.of("minecraft:coals"), false, false, 1600));
        assertTrue(CookingController.isSafeFuelMatch(
                defaultRules, "minecraft:charcoal", Set.of("minecraft:coals"), false, false, 1600));

        assertFalse(CookingController.isSafeFuelMatch(
                defaultRules, "minecraft:oak_planks", Set.of("minecraft:planks"), false, false, 300));
        assertFalse(CookingController.isSafeFuelMatch(
                defaultRules, "minecraft:wooden_pickaxe", Set.of(), false, true, 200));
        assertFalse(CookingController.isSafeFuelMatch(
                defaultRules, "minecraft:coal_block", Set.of(), false, false, 16000));

        // Broad #tag allows safe non-food, non-gear fuels while still blocking tools/armor/food
        List<String> tagRules = List.of("#minecraft:coals", "#minecraft:planks", "#mod:burnables");
        assertTrue(CookingController.isSafeFuelMatch(
                tagRules, "minecraft:oak_planks", Set.of("minecraft:planks"), false, false, 300));
        assertFalse(CookingController.isSafeFuelMatch(
                tagRules, "minecraft:wooden_sword", Set.of("mod:burnables"), false, true, 200));
        assertFalse(CookingController.isSafeFuelMatch(
                tagRules, "mod:spicy_berry", Set.of("mod:burnables"), true, false, 100));

        // Exact item ID explicitly configured by user overrides tag-level guard, while burnTime <= 0 still rejected
        List<String> explicitRules = List.of("minecraft:blaze_rod");
        assertTrue(CookingController.isSafeFuelMatch(
                explicitRules, "minecraft:blaze_rod", Set.of(), false, false, 2400));
        assertFalse(CookingController.isSafeFuelMatch(
                explicitRules, "minecraft:blaze_rod", Set.of(), false, false, 0));

        // Empty list disables auto-fueling
        assertFalse(CookingController.isSafeFuelMatch(
                List.of(), "minecraft:coal", Set.of("minecraft:coals"), false, false, 1600));
    }

    @Test
    void pantryPoolMergeAndRecipeIngredientMatchingPreserveSlotLayout() {
        List<ItemStack> pool = new ArrayList<>();
        CookingController.mergeStackIntoPool(pool, new ItemStack(Items.WHEAT, 2), 64);
        CookingController.mergeStackIntoPool(pool, new ItemStack(Items.WHEAT, 2), 64);
        CookingController.mergeStackIntoPool(pool, new ItemStack(Items.PUMPKIN, 1), 64);
        assertEquals(2, pool.size());
        assertEquals(4, pool.get(0).getCount());

        NonNullList<Ingredient> ingredients = NonNullList.of(
                Ingredient.EMPTY,
                Ingredient.of(Items.WHEAT),
                Ingredient.EMPTY,
                Ingredient.of(Items.WHEAT),
                Ingredient.of(Items.PUMPKIN)
        );
        List<ItemStack> matched = CraftingCookPlanner.matchAllFromPool(pool, ingredients);
        assertNotNull(matched);
        assertEquals(4, matched.size());
        assertTrue(matched.get(0).is(Items.WHEAT));
        assertTrue(matched.get(1).isEmpty());
        assertTrue(matched.get(2).is(Items.WHEAT));
        assertTrue(matched.get(3).is(Items.PUMPKIN));

        // Insufficient ingredients must return null without mutating original pool
        assertEquals(4, pool.get(0).getCount());
        NonNullList<Ingredient> tooManyWheat = NonNullList.of(
                Ingredient.EMPTY,
                Ingredient.of(Items.WHEAT),
                Ingredient.of(Items.WHEAT),
                Ingredient.of(Items.WHEAT),
                Ingredient.of(Items.WHEAT),
                Ingredient.of(Items.WHEAT)
        );
        assertNull(CraftingCookPlanner.matchAllFromPool(pool, tooManyWheat));
    }
}

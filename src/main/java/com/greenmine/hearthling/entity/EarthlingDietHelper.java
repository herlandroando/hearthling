package com.greenmine.hearthling.entity;

import com.greenmine.hearthling.earthling.task.DietMode;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;

import java.util.Optional;

/**
 * Classifies foods (vanilla and modded) and enforces per-Earthling {@link DietMode} rules.
 */
public final class EarthlingDietHelper {
    public enum FoodCategory {
        READY_TO_EAT,
        RAW_COOKABLE,
        HARMFUL,
        NOT_FOOD
    }

    private EarthlingDietHelper() {}

    public static boolean isHarmfulFood(FoodProperties props) {
        if (props == null) return false;
        for (FoodProperties.PossibleEffect possible : props.effects()) {
            MobEffectInstance inst = possible.effect();
            if (inst != null && !inst.getEffect().value().isBeneficial()) {
                return true;
            }
        }
        return false;
    }

    public static int countBeneficialEffects(FoodProperties props) {
        if (props == null) return 0;
        int count = 0;
        for (FoodProperties.PossibleEffect possible : props.effects()) {
            MobEffectInstance inst = possible.effect();
            if (inst != null && inst.getEffect().value().isBeneficial()) {
                count++;
            }
        }
        return count;
    }

    public static boolean hasBeneficialBuff(FoodProperties props) {
        return !isHarmfulFood(props) && countBeneficialEffects(props) > 0;
    }

    public static boolean isCookableRawFood(Level level, ItemStack stack) {
        if (level == null || stack == null || stack.isEmpty() || !stack.has(DataComponents.FOOD)) {
            return false;
        }
        RecipeManager mgr = level.getRecipeManager();
        if (hasFoodOutputRecipe(level, mgr, RecipeType.SMOKING, stack)) return true;
        if (hasFoodOutputRecipe(level, mgr, RecipeType.CAMPFIRE_COOKING, stack)) return true;
        return hasFoodOutputRecipe(level, mgr, RecipeType.SMELTING, stack);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static boolean hasFoodOutputRecipe(
            Level level,
            RecipeManager mgr,
            RecipeType<? extends AbstractCookingRecipe> recipeType,
            ItemStack input
    ) {
        Optional<RecipeHolder<AbstractCookingRecipe>> opt = mgr.getRecipeFor(
                (RecipeType) recipeType,
                new SingleRecipeInput(input.copyWithCount(1)),
                level
        );
        if (opt.isEmpty()) return false;
        ItemStack result = opt.get().value().getResultItem(level.registryAccess());
        return !result.isEmpty() && result.has(DataComponents.FOOD);
    }

    public static FoodCategory classify(Level level, ItemStack stack) {
        if (stack == null || stack.isEmpty()) return FoodCategory.NOT_FOOD;
        FoodProperties props = stack.get(DataComponents.FOOD);
        if (props == null) return FoodCategory.NOT_FOOD;
        if (isHarmfulFood(props)) return FoodCategory.HARMFUL;
        if (isCookableRawFood(level, stack)) return FoodCategory.RAW_COOKABLE;
        return FoodCategory.READY_TO_EAT;
    }

    public static boolean canEat(DietMode mode, FoodCategory category) {
        return priorityFor(mode, category) >= 0;
    }

    /**
     * Returns selection priority (lower = preferred), or -1 if disallowed by {@code mode}.
     */
    public static int priorityFor(DietMode mode, FoodCategory category) {
        if (category == null || category == FoodCategory.NOT_FOOD) return -1;
        DietMode effective = mode == null ? DietMode.COOKED_ONLY : mode;
        return switch (effective) {
            case COOKED_ONLY -> category == FoodCategory.READY_TO_EAT ? 0 : -1;
            case PREFER_COOKED -> switch (category) {
                case READY_TO_EAT -> 0;
                case RAW_COOKABLE -> 1;
                case HARMFUL, NOT_FOOD -> -1;
            };
            case ANY_FOOD -> switch (category) {
                case READY_TO_EAT -> 0;
                case RAW_COOKABLE -> 1;
                case HARMFUL -> 2;
                case NOT_FOOD -> -1;
            };
        };
    }

    public static boolean isFoodAllowed(Level level, ItemStack stack, DietMode mode) {
        return canEat(mode, classify(level, stack));
    }
}

package com.greenmine.hearthling.earthling.sim;

import com.greenmine.hearthling.earthling.task.TaskSettings;
import com.greenmine.hearthling.earthling.task.ToolSaverMode;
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
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CampfireCookingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import java.util.function.Predicate;

/**
 * Zero-dependency compatibility layer for modded cooking stations & recipes
 * (Farmer's Delight Cooking Pot, Skillet, Stove, Cutting Board, Delight addons, Alex's Mobs).
 */
public final class ModdedCookCompatHelper {
    public enum StationKind {
        NONE,
        COOKING_POT,
        SKILLET_OR_STOVE,
        CUTTING_BOARD
    }

    private static final ResourceLocation FD_HEAT_SOURCES_TAG = ResourceLocation.fromNamespaceAndPath("farmersdelight", "heat_sources");
    private static final ResourceLocation COMMON_KNIVES_TAG = ResourceLocation.fromNamespaceAndPath("c", "tools/knife");
    private static final ResourceLocation FD_KNIVES_TAG = ResourceLocation.fromNamespaceAndPath("farmersdelight", "tools/knives");

    private record RecipeKeywordCache(int totalRecipeCount, Map<String, List<RecipeHolder<?>>> byKeyword) {}
    private record DemandedPotKey(boolean allowNonFood, CookItemFilter filter) {}
    private record DemandedPotCache(int totalRecipeCount, Map<DemandedPotKey, List<Ingredient>> byFilter) {}

    private static final Map<RecipeManager, RecipeKeywordCache> RECIPE_KEYWORD_CACHE =
            Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<RecipeManager, DemandedPotCache> DEMANDED_POT_INGREDIENTS_CACHE =
            Collections.synchronizedMap(new WeakHashMap<>());

    private ModdedCookCompatHelper() {}

    public static StationKind classifyStation(BlockEntity be, BlockState state) {
        if (be == null || state == null) return StationKind.NONE;
        ResourceLocation blockKey = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        String path = blockKey != null ? blockKey.getPath().toLowerCase(Locale.ROOT) : "";
        String cls = be.getClass().getSimpleName().toLowerCase(Locale.ROOT);

        if (cls.contains("cuttingboard") || path.contains("cutting_board")) {
            return StationKind.CUTTING_BOARD;
        }
        if (cls.contains("cookingpot") || cls.contains("copperpot")
                || path.contains("cooking_pot") || path.contains("copper_pot")) {
            return StationKind.COOKING_POT;
        }
        if (cls.contains("skillet") || cls.contains("stove")
                || path.contains("skillet") || path.equals("stove") || path.endsWith("_stove")) {
            return StationKind.SKILLET_OR_STOVE;
        }
        return StationKind.NONE;
    }

    public static boolean isStationHeated(ServerLevel level, BlockPos pos, BlockEntity be) {
        if (level == null || pos == null) return false;
        if (be != null) {
            Boolean reflected = invokeBooleanMethod(be, "isHeated");
            if (reflected != null) {
                return reflected;
            }
        }
        BlockState state = level.getBlockState(pos);
        if (state.hasProperty(BlockStateProperties.LIT)) {
            return state.getValue(BlockStateProperties.LIT);
        }
        BlockState below = level.getBlockState(pos.below());
        if (below.is(BlockTags.create(FD_HEAT_SOURCES_TAG))) {
            if (below.hasProperty(BlockStateProperties.LIT)) {
                return below.getValue(BlockStateProperties.LIT);
            }
            return true;
        }
        if (below.getBlock() instanceof CampfireBlock) {
            return below.getValue(CampfireBlock.LIT);
        }
        if (below.hasProperty(BlockStateProperties.LIT)) {
            return below.getValue(BlockStateProperties.LIT);
        }
        return below.is(Blocks.MAGMA_BLOCK) || below.is(Blocks.FIRE) || below.is(Blocks.SOUL_FIRE) || below.is(Blocks.LAVA);
    }

    public static boolean isToolSafeToUse(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        if (!stack.isDamageableItem()) return true;
        return stack.getDamageValue() < (stack.getMaxDamage() - 1);
    }

    // --- Collection ---

    public static boolean hasCollectableOutput(ServerLevel level, BlockPos pos, BlockEntity be, StationKind kind) {
        if (level == null || pos == null || be == null) return false;
        if (kind == StationKind.COOKING_POT) {
            IItemHandler handler = resolveItemHandler(level, pos, be);
            if (handler == null) return false;
            int outSlot = resolvePotOutputSlot(handler);
            return outSlot >= 0 && !handler.getStackInSlot(outSlot).isEmpty();
        }
        if (kind == StationKind.SKILLET_OR_STOVE || kind == StationKind.CUTTING_BOARD) {
            AABB dropBox = new AABB(pos).inflate(2.5, 2.0, 2.5);
            return !level.getEntitiesOfClass(ItemEntity.class, dropBox,
                    it -> it.isAlive() && !it.getItem().isEmpty() && it.getItem().has(DataComponents.FOOD)).isEmpty();
        }
        return false;
    }

    public static boolean collectOutput(ServerLevel level, EarthlingEntity earthling, TaskSettings settings, BlockPos pos, BlockEntity be, StationKind kind) {
        if (kind == StationKind.COOKING_POT) {
            IItemHandler handler = resolveItemHandler(level, pos, be);
            if (handler == null) return false;
            int outSlot = resolvePotOutputSlot(handler);
            if (outSlot < 0) return false;
            ItemStack out = handler.getStackInSlot(outSlot);
            if (out.isEmpty()) return false;
            if (!earthling.ensureStorageReadyForHarvest(settings)) return false;

            ItemStack extracted = handler.extractItem(outSlot, out.getCount(), false);
            if (extracted.isEmpty()) return false;
            be.setChanged();
            earthling.swing(InteractionHand.MAIN_HAND);
            level.playSound(null, pos, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.7f, 1.15f);
            earthling.routeDropsToChestOrGround(level, pos.above(), List.of(extracted));
            return true;
        }
        if (kind == StationKind.SKILLET_OR_STOVE || kind == StationKind.CUTTING_BOARD) {
            if (!earthling.ensureStorageReadyForHarvest(settings)) return false;
            AABB dropBox = new AABB(pos).inflate(2.5, 2.0, 2.5);
            List<ItemEntity> drops = level.getEntitiesOfClass(ItemEntity.class, dropBox,
                    it -> it.isAlive() && !it.getItem().isEmpty() && it.getItem().has(DataComponents.FOOD));
            if (drops.isEmpty()) return false;
            List<ItemStack> collected = new ArrayList<>();
            for (ItemEntity ie : drops) {
                collected.add(ie.getItem().copy());
                ie.discard();
            }
            earthling.swing(InteractionHand.MAIN_HAND);
            level.playSound(null, pos, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.7f, 1.2f);
            earthling.routeDropsToChestOrGround(level, pos.above(), collected);
            return true;
        }
        return false;
    }

    // --- Loading & Prepping ---

    public static boolean canLoadOrPrepStation(
            ServerLevel level,
            BlockPos pos,
            BlockEntity be,
            StationKind kind,
            TaskSettings settings,
            CookItemFilter filter,
            EarthlingInventory inv,
            ServerLevel chestLevel,
            BlockPos chestPos
    ) {
        if (level == null || pos == null || be == null || inv == null) return false;
        List<ItemStack> availablePool = inv.collectAvailableItemPool(chestLevel, chestPos, 64);
        return canLoadOrPrepStationWithPool(level, pos, be, kind, settings, filter, availablePool);
    }

    public static boolean canLoadOrPrepStationWithPool(
            ServerLevel level,
            BlockPos pos,
            BlockEntity be,
            StationKind kind,
            TaskSettings settings,
            CookItemFilter filter,
            List<ItemStack> availablePool
    ) {
        if (level == null || pos == null || be == null || availablePool == null || availablePool.isEmpty()) return false;
        CookItemFilter effectiveFilter = filter != null ? filter : CookItemFilter.ANY;
        boolean allowNonFood = settings != null && settings.isCookAllowNonFood();

        return switch (kind) {
            case COOKING_POT -> canLoadCookingPot(level, pos, be, allowNonFood, effectiveFilter, availablePool);
            case SKILLET_OR_STOVE -> canLoadSkilletOrStove(level, pos, be, allowNonFood, effectiveFilter, availablePool);
            case CUTTING_BOARD -> canPrepCuttingBoard(level, pos, be, allowNonFood, effectiveFilter, availablePool);
            default -> false;
        };
    }

    public static boolean executeLoadOrPrepStation(
            ServerLevel level,
            EarthlingEntity earthling,
            TaskSettings settings,
            CookItemFilter filter,
            BlockPos pos,
            BlockEntity be,
            StationKind kind
    ) {
        if (level == null || earthling == null || pos == null || be == null) return false;
        EarthlingInventory inv = earthling.getEarthlingInventory();
        ServerLevel chestLevel = earthling.resolveLinkedChestLevel(level.getServer());
        BlockPos chestPos = earthling.getLinkedChestPos();
        CookItemFilter effectiveFilter = filter != null ? filter : CookItemFilter.ANY;
        boolean allowNonFood = settings != null && settings.isCookAllowNonFood();

        return switch (kind) {
            case COOKING_POT -> executeLoadCookingPot(level, earthling, pos, be, allowNonFood, effectiveFilter, inv, chestLevel, chestPos);
            case SKILLET_OR_STOVE -> executeLoadSkilletOrStove(level, earthling, pos, be, allowNonFood, effectiveFilter, inv, chestLevel, chestPos);
            case CUTTING_BOARD -> executePrepCuttingBoard(level, earthling, pos, be, allowNonFood, effectiveFilter, inv, chestLevel, chestPos);
            default -> false;
        };
    }

    // --- Cooking Pot ---

    private static boolean canLoadCookingPot(
            ServerLevel level,
            BlockPos pos,
            BlockEntity be,
            boolean allowNonFood,
            CookItemFilter filter,
            List<ItemStack> availablePool
    ) {
        if (!isStationHeated(level, pos, be)) return false;
        IItemHandler handler = resolveItemHandler(level, pos, be);
        if (handler == null || handler.getSlots() < 7) return false;

        int inputSlots = Math.min(6, handler.getSlots());
        for (int i = 0; i < inputSlots; i++) {
            if (!handler.getStackInSlot(i).isEmpty()) {
                return false; // Wait for current pot batch to finish
            }
        }
        return findCraftablePotRecipeFromPool(level, handler, allowNonFood, filter, availablePool) != null;
    }

    private static boolean executeLoadCookingPot(
            ServerLevel level,
            EarthlingEntity earthling,
            BlockPos pos,
            BlockEntity be,
            boolean allowNonFood,
            CookItemFilter filter,
            EarthlingInventory inv,
            ServerLevel chestLevel,
            BlockPos chestPos
    ) {
        if (!isStationHeated(level, pos, be)) return false;
        IItemHandler handler = resolveItemHandler(level, pos, be);
        if (handler == null || handler.getSlots() < 7) return false;

        int inputSlots = Math.min(6, handler.getSlots());
        for (int i = 0; i < inputSlots; i++) {
            if (!handler.getStackInSlot(i).isEmpty()) return false;
        }

        PotRecipeMatch match = findCraftablePotRecipe(level, earthling, handler, allowNonFood, filter, inv, chestLevel, chestPos);
        if (match == null) return false;

        boolean didWork = false;
        for (int i = 0; i < match.ingredients.size() && i < inputSlots; i++) {
            Ingredient ing = match.ingredients.get(i);
            ItemStack extracted = CookingController.extractCookOne(level, earthling, ing::test, inv, chestLevel, chestPos);
            if (!extracted.isEmpty()) {
                ItemStack leftover = handler.insertItem(i, extracted, false);
                if (!leftover.isEmpty()) {
                    earthling.routeDropsToChestOrGround(level, pos.above(), List.of(leftover));
                }
                didWork = true;
            }
        }

        if (!match.container.isEmpty()) {
            int containerSlot = resolvePotContainerSlot(handler);
            if (containerSlot >= 0 && handler.getStackInSlot(containerSlot).isEmpty()) {
                ItemStack containerStack = CookingController.extractCookOne(
                        level,
                        earthling,
                        s -> ItemStack.isSameItem(s, match.container),
                        inv,
                        chestLevel,
                        chestPos
                );
                if (!containerStack.isEmpty()) {
                    ItemStack leftover = handler.insertItem(containerSlot, containerStack, false);
                    if (!leftover.isEmpty()) {
                        earthling.routeDropsToChestOrGround(level, pos.above(), List.of(leftover));
                    }
                    didWork = true;
                }
            }
        }

        if (didWork) {
            be.setChanged();
            earthling.swing(InteractionHand.MAIN_HAND);
            level.sendParticles(ParticleTypes.SMOKE, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5,
                    4, 0.15, 0.1, 0.15, 0.01);
        }
        return didWork;
    }

    private record PotRecipeMatch(NonNullList<Ingredient> ingredients, ItemStack container, ItemStack result) {}

    private static PotRecipeMatch findCraftablePotRecipe(
            ServerLevel level,
            EarthlingEntity earthling,
            IItemHandler handler,
            boolean allowNonFood,
            CookItemFilter filter,
            EarthlingInventory inv,
            ServerLevel chestLevel,
            BlockPos chestPos
    ) {
        List<ItemStack> availablePool = CookingController.collectCookAvailablePool(level, earthling, inv, chestLevel, chestPos);
        return findCraftablePotRecipeFromPool(level, handler, allowNonFood, filter, availablePool);
    }

    private static PotRecipeMatch findCraftablePotRecipeFromPool(
            ServerLevel level,
            IItemHandler handler,
            boolean allowNonFood,
            CookItemFilter filter,
            List<ItemStack> availablePool
    ) {
        int containerSlot = resolvePotContainerSlot(handler);
        ItemStack existingContainer = containerSlot >= 0 ? handler.getStackInSlot(containerSlot) : ItemStack.EMPTY;

        for (RecipeHolder<?> holder : findRecipesByTypeKeyword(level.getRecipeManager(), "cooking")) {
            Recipe<?> recipe = holder.value();
            ItemStack result = recipe.getResultItem(level.registryAccess());
            if (result.isEmpty()) continue;
            if (!filter.matchesOutputStack(result)) continue;
            if (!allowNonFood && !filter.isExplicitWhitelist() && !result.has(DataComponents.FOOD)) continue;

            NonNullList<Ingredient> ingredients = recipe.getIngredients();
            if (ingredients.isEmpty() || ingredients.size() > 6) continue;

            ItemStack requiredContainer = resolveOutputContainer(recipe);
            List<ItemStack> simulatedPool = copyPool(availablePool);

            boolean allIngredientsFound = true;
            for (Ingredient ing : ingredients) {
                if (ing.isEmpty()) continue;
                if (!consumeFromPool(simulatedPool, ing::test)) {
                    allIngredientsFound = false;
                    break;
                }
            }
            if (!allIngredientsFound) continue;

            if (!requiredContainer.isEmpty()) {
                boolean containerAlreadyInPot = !existingContainer.isEmpty() && ItemStack.isSameItem(existingContainer, requiredContainer);
                if (!containerAlreadyInPot && !consumeFromPool(simulatedPool, s -> ItemStack.isSameItem(s, requiredContainer))) {
                    continue;
                }
            }
            return new PotRecipeMatch(ingredients, requiredContainer, result);
        }
        return null;
    }

    // --- Skillet / Stove ---

    private static boolean canLoadSkilletOrStove(
            ServerLevel level,
            BlockPos pos,
            BlockEntity be,
            boolean allowNonFood,
            CookItemFilter filter,
            List<ItemStack> availablePool
    ) {
        if (!isStationHeated(level, pos, be)) return false;
        IItemHandler handler = resolveItemHandler(level, pos, be);
        if (handler == null || !hasEmptySlot(handler)) return false;

        for (ItemStack stack : availablePool) {
            if (!stack.isEmpty() && hasSingleCookRecipe(level, stack, allowNonFood, filter)) {
                return true;
            }
        }
        return false;
    }

    private static boolean executeLoadSkilletOrStove(
            ServerLevel level,
            EarthlingEntity earthling,
            BlockPos pos,
            BlockEntity be,
            boolean allowNonFood,
            CookItemFilter filter,
            EarthlingInventory inv,
            ServerLevel chestLevel,
            BlockPos chestPos
    ) {
        if (!isStationHeated(level, pos, be)) return false;
        IItemHandler handler = resolveItemHandler(level, pos, be);
        if (handler == null || !hasEmptySlot(handler)) return false;

        ItemStack raw = CookingController.extractCookOne(
                level,
                earthling,
                stack -> hasSingleCookRecipe(level, stack, allowNonFood, filter),
                inv,
                chestLevel,
                chestPos
        );
        if (raw.isEmpty()) return false;

        ItemStack leftover = insertIntoFirstEmptySlot(handler, raw);
        if (!leftover.isEmpty()) {
            earthling.routeDropsToChestOrGround(level, pos.above(), List.of(leftover));
            return false;
        }
        be.setChanged();
        earthling.swing(InteractionHand.MAIN_HAND);
        level.playSound(null, pos, SoundEvents.CAMPFIRE_CRACKLE, SoundSource.BLOCKS, 0.7f, 1.1f);
        return true;
    }

    // --- Cutting Board (Smart Demand + Safe Tool) ---

    private static boolean canPrepCuttingBoard(
            ServerLevel level,
            BlockPos pos,
            BlockEntity be,
            boolean allowNonFood,
            CookItemFilter filter,
            List<ItemStack> availablePool
    ) {
        IItemHandler handler = resolveItemHandler(level, pos, be);
        if (handler == null || handler.getSlots() < 1) return false;
        ItemStack boardItem = handler.getStackInSlot(0);

        if (!boardItem.isEmpty()) {
            CuttingMatch match = findCuttingRecipeForInput(level, boardItem, allowNonFood, filter);
            return match != null && hasSafeToolInPool(match.tool, availablePool);
        }

        for (RecipeHolder<?> holder : findRecipesByTypeKeyword(level.getRecipeManager(), "cutting")) {
            Recipe<?> recipe = holder.value();
            if (recipe.getIngredients().isEmpty()) continue;
            ItemStack result = recipe.getResultItem(level.registryAccess());
            if (result.isEmpty()) continue;
            if (!isCuttingResultDemanded(level, result, allowNonFood, filter)) continue;
            Ingredient inputIng = recipe.getIngredients().get(0);
            Ingredient toolIng = resolveCuttingTool(recipe);
            if (hasMatchingInPool(availablePool, inputIng::test)
                    && hasSafeToolInPool(toolIng, availablePool)) {
                return true;
            }
        }
        return false;
    }

    private static boolean executePrepCuttingBoard(
            ServerLevel level,
            EarthlingEntity earthling,
            BlockPos pos,
            BlockEntity be,
            boolean allowNonFood,
            CookItemFilter filter,
            EarthlingInventory inv,
            ServerLevel chestLevel,
            BlockPos chestPos
    ) {
        IItemHandler handler = resolveItemHandler(level, pos, be);
        if (handler == null || handler.getSlots() < 1) return false;
        ItemStack boardItem = handler.getStackInSlot(0);

        if (boardItem.isEmpty()) {
            for (RecipeHolder<?> holder : findRecipesByTypeKeyword(level.getRecipeManager(), "cutting")) {
                Recipe<?> recipe = holder.value();
                if (recipe.getIngredients().isEmpty()) continue;
                ItemStack result = recipe.getResultItem(level.registryAccess());
                if (result.isEmpty() || !isCuttingResultDemanded(level, result, allowNonFood, filter)) continue;
                Ingredient inputIng = recipe.getIngredients().get(0);
                Ingredient toolIng = resolveCuttingTool(recipe);
                if (!hasSafeTool(toolIng, inv, chestLevel, chestPos)) continue;

                ItemStack raw = CookingController.extractCookOne(level, earthling, inputIng::test, inv, chestLevel, chestPos);
                if (!raw.isEmpty()) {
                    ItemStack leftover = handler.insertItem(0, raw, false);
                    if (!leftover.isEmpty()) {
                        earthling.routeDropsToChestOrGround(level, pos.above(), List.of(leftover));
                        return false;
                    }
                    be.setChanged();
                    earthling.swing(InteractionHand.MAIN_HAND);
                    return true;
                }
            }
            return false;
        }

        CuttingMatch match = findCuttingRecipeForInput(level, boardItem, allowNonFood, filter);
        if (match == null) return false;

        int toolSlot = inv.ensureToolMatching(
                s -> isToolSafeToUse(s) && matchesCuttingTool(s, match.tool),
                ToolSaverMode.VALUABLE,
                chestLevel,
                chestPos
        );
        if (toolSlot < 0) return false;
        ItemStack toolStack = inv.getHandler().getStackInSlot(toolSlot);
        if (!isToolSafeToUse(toolStack)) return false;

        boolean processed = invokeCuttingBoardProcess(be, toolStack);
        if (!processed) {
            ItemStack removed = handler.extractItem(0, 1, false);
            if (removed.isEmpty()) return false;
            earthling.routeDropsToChestOrGround(level, pos.above(), List.of(match.result.copy()));
        }
        inv.damageToolInSlot(toolSlot, 1, earthling, ToolSaverMode.VALUABLE);
        be.setChanged();
        earthling.swing(InteractionHand.MAIN_HAND);
        level.playSound(null, pos, SoundEvents.SHEEP_SHEAR, SoundSource.BLOCKS, 0.7f, 1.15f);
        return true;
    }

    private record CuttingMatch(Ingredient tool, ItemStack result) {}

    private static CuttingMatch findCuttingRecipeForInput(
            ServerLevel level,
            ItemStack input,
            boolean allowNonFood,
            CookItemFilter filter
    ) {
        if (input == null || input.isEmpty()) return null;
        for (RecipeHolder<?> holder : findRecipesByTypeKeyword(level.getRecipeManager(), "cutting")) {
            Recipe<?> recipe = holder.value();
            if (recipe.getIngredients().isEmpty()) continue;
            if (!recipe.getIngredients().get(0).test(input)) continue;
            ItemStack result = recipe.getResultItem(level.registryAccess());
            if (result.isEmpty()) continue;
            if (!isCuttingResultDemanded(level, result, allowNonFood, filter)) continue;
            return new CuttingMatch(resolveCuttingTool(recipe), result);
        }
        return null;
    }

    public static boolean isCuttingResultDemanded(
            ServerLevel level,
            ItemStack cutResult,
            boolean allowNonFood,
            CookItemFilter filter
    ) {
        if (cutResult == null || cutResult.isEmpty()) return false;
        CookItemFilter effectiveFilter = filter != null ? filter : CookItemFilter.ANY;
        if (effectiveFilter.isExplicitWhitelist() && effectiveFilter.matchesOutputStack(cutResult)) {
            return true;
        }
        if (cutResult.has(DataComponents.FOOD) && effectiveFilter.matchesOutputStack(cutResult)) {
            return true;
        }
        for (Ingredient ing : getDemandedPotIngredients(level, allowNonFood, effectiveFilter)) {
            if (ing.test(cutResult)) {
                return true;
            }
        }
        return false;
    }

    private static List<Ingredient> getDemandedPotIngredients(
            ServerLevel level,
            boolean allowNonFood,
            CookItemFilter filter
    ) {
        RecipeManager mgr = level.getRecipeManager();
        int totalCount = mgr.getRecipes().size();
        DemandedPotKey key = new DemandedPotKey(allowNonFood, filter);
        synchronized (DEMANDED_POT_INGREDIENTS_CACHE) {
            DemandedPotCache cache = DEMANDED_POT_INGREDIENTS_CACHE.get(mgr);
            if (cache != null && cache.totalRecipeCount() == totalCount) {
                List<Ingredient> hit = cache.byFilter().get(key);
                if (hit != null) {
                    return hit;
                }
            } else {
                cache = new DemandedPotCache(totalCount, new HashMap<>());
                DEMANDED_POT_INGREDIENTS_CACHE.put(mgr, cache);
            }
            List<Ingredient> demanded = new ArrayList<>();
            for (RecipeHolder<?> holder : findRecipesByTypeKeyword(mgr, "cooking")) {
                Recipe<?> potRecipe = holder.value();
                ItemStack potOut = potRecipe.getResultItem(level.registryAccess());
                if (potOut.isEmpty() || !filter.matchesOutputStack(potOut)) continue;
                if (!allowNonFood && !filter.isExplicitWhitelist() && !potOut.has(DataComponents.FOOD)) continue;
                for (Ingredient ing : potRecipe.getIngredients()) {
                    if (!ing.isEmpty()) {
                        demanded.add(ing);
                    }
                }
            }
            List<Ingredient> immutable = List.copyOf(demanded);
            cache.byFilter().put(key, immutable);
            return immutable;
        }
    }

    // --- Shared Helpers ---

    private static boolean hasSingleCookRecipe(ServerLevel level, ItemStack stack, boolean allowNonFood, CookItemFilter filter) {
        if (stack == null || stack.isEmpty()) return false;
        RecipeManager mgr = level.getRecipeManager();
        Optional<RecipeHolder<CampfireCookingRecipe>> camp = mgr.getRecipeFor(
                RecipeType.CAMPFIRE_COOKING, new SingleRecipeInput(stack.copyWithCount(1)), level);
        if (camp.isPresent()) {
            ItemStack res = camp.get().value().getResultItem(level.registryAccess());
            if (filter.matchesOutputStack(res)
                    && (allowNonFood || filter.isExplicitWhitelist() || stack.has(DataComponents.FOOD) || res.has(DataComponents.FOOD))) {
                return true;
            }
        }
        Optional<RecipeHolder<SmeltingRecipe>> smelt = mgr.getRecipeFor(
                RecipeType.SMELTING, new SingleRecipeInput(stack.copyWithCount(1)), level);
        if (smelt.isPresent()) {
            ItemStack res = smelt.get().value().getResultItem(level.registryAccess());
            return filter.matchesOutputStack(res)
                    && (allowNonFood || filter.isExplicitWhitelist() || stack.has(DataComponents.FOOD) || res.has(DataComponents.FOOD));
        }
        return false;
    }

    private static IItemHandler resolveItemHandler(ServerLevel level, BlockPos pos, BlockEntity be) {
        IItemHandler cap = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, null);
        if (cap != null) return cap;
        try {
            Method m = be.getClass().getMethod("getInventory");
            Object res = m.invoke(be);
            if (res instanceof IItemHandler ih) return ih;
        } catch (Throwable ignored) {}
        return null;
    }

    private static int resolvePotOutputSlot(IItemHandler handler) {
        int slots = handler.getSlots();
        if (slots >= 9) return 8;
        if (slots >= 7) return slots - 1;
        return -1;
    }

    private static int resolvePotContainerSlot(IItemHandler handler) {
        int slots = handler.getSlots();
        if (slots >= 9) return 7;
        return -1;
    }

    private static boolean hasEmptySlot(IItemHandler handler) {
        for (int i = 0; i < handler.getSlots(); i++) {
            if (handler.getStackInSlot(i).isEmpty()) return true;
        }
        return false;
    }

    private static ItemStack insertIntoFirstEmptySlot(IItemHandler handler, ItemStack stack) {
        for (int i = 0; i < handler.getSlots(); i++) {
            if (handler.getStackInSlot(i).isEmpty()) {
                return handler.insertItem(i, stack, false);
            }
        }
        return stack;
    }

    private static List<RecipeHolder<?>> findRecipesByTypeKeyword(RecipeManager mgr, String keyword) {
        int totalCount = mgr.getRecipes().size();
        synchronized (RECIPE_KEYWORD_CACHE) {
            RecipeKeywordCache cache = RECIPE_KEYWORD_CACHE.get(mgr);
            if (cache != null && cache.totalRecipeCount() == totalCount) {
                List<RecipeHolder<?>> hit = cache.byKeyword().get(keyword);
                if (hit != null) {
                    return hit;
                }
            } else {
                cache = new RecipeKeywordCache(totalCount, new HashMap<>());
                RECIPE_KEYWORD_CACHE.put(mgr, cache);
            }
            List<RecipeHolder<?>> out = new ArrayList<>();
            for (RecipeHolder<?> holder : mgr.getRecipes()) {
                ResourceLocation typeId = BuiltInRegistries.RECIPE_TYPE.getKey(holder.value().getType());
                if (typeId == null) continue;
                if ("minecraft".equals(typeId.getNamespace())) continue;
                if (typeId.getPath().toLowerCase(Locale.ROOT).contains(keyword)) {
                    out.add(holder);
                }
            }
            List<RecipeHolder<?>> immutable = List.copyOf(out);
            cache.byKeyword().put(keyword, immutable);
            return immutable;
        }
    }

    private static ItemStack resolveOutputContainer(Recipe<?> recipe) {
        try {
            Method m = recipe.getClass().getMethod("getOutputContainer");
            Object res = m.invoke(recipe);
            if (res instanceof ItemStack st) return st;
        } catch (Throwable ignored) {}
        return ItemStack.EMPTY;
    }

    private static Ingredient resolveCuttingTool(Recipe<?> recipe) {
        try {
            Method m = recipe.getClass().getMethod("getTool");
            Object res = m.invoke(recipe);
            if (res instanceof Ingredient ing) return ing;
        } catch (Throwable ignored) {}
        return Ingredient.EMPTY;
    }

    private static boolean matchesCuttingTool(ItemStack stack, Ingredient toolIng) {
        if (stack == null || stack.isEmpty()) return false;
        if (toolIng != null && !toolIng.isEmpty()) {
            return toolIng.test(stack);
        }
        return stack.is(ItemTags.create(COMMON_KNIVES_TAG))
                || stack.is(ItemTags.create(FD_KNIVES_TAG))
                || stack.is(ItemTags.AXES);
    }

    private static boolean hasSafeTool(Ingredient toolIng, EarthlingInventory inv, ServerLevel chestLevel, BlockPos chestPos) {
        return inv.hasMatching(s -> isToolSafeToUse(s) && matchesCuttingTool(s, toolIng), chestLevel, chestPos);
    }

    private static boolean hasSafeToolInPool(Ingredient toolIng, List<ItemStack> pool) {
        return hasMatchingInPool(pool, s -> isToolSafeToUse(s) && matchesCuttingTool(s, toolIng));
    }

    private static boolean hasMatchingInPool(List<ItemStack> pool, Predicate<ItemStack> matcher) {
        for (ItemStack s : pool) {
            if (!s.isEmpty() && matcher.test(s)) {
                return true;
            }
        }
        return false;
    }

    private static boolean invokeCuttingBoardProcess(BlockEntity be, ItemStack toolStack) {
        try {
            Method m = be.getClass().getMethod("processStoredItemUsingTool", ItemStack.class, Player.class);
            Object res = m.invoke(be, toolStack, null);
            return res instanceof Boolean b && b;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static Boolean invokeBooleanMethod(Object target, String methodName) {
        try {
            Method m = target.getClass().getMethod(methodName);
            Object res = m.invoke(target);
            if (res instanceof Boolean b) return b;
        } catch (Throwable ignored) {}
        return null;
    }

    private static List<ItemStack> copyPool(List<ItemStack> pool) {
        if (pool == null || pool.isEmpty()) return Collections.emptyList();
        List<ItemStack> copy = new ArrayList<>(pool.size());
        for (ItemStack s : pool) {
            copy.add(s.copy());
        }
        return copy;
    }

    private static boolean consumeFromPool(List<ItemStack> pool, Predicate<ItemStack> matcher) {
        for (ItemStack st : pool) {
            if (!st.isEmpty() && matcher.test(st)) {
                st.shrink(1);
                return true;
            }
        }
        return false;
    }
}

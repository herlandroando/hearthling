package com.greenmine.hearthling.earthling.sim;

import com.greenmine.hearthling.block.entity.WorkStationBlockEntity;
import com.greenmine.hearthling.config.EarthlingServerConfig;
import com.greenmine.hearthling.earthling.task.MysticMagicLogic;
import com.greenmine.hearthling.earthling.task.TaskSettings;
import com.greenmine.hearthling.entity.EarthlingEntity;
import com.greenmine.hearthling.entity.EarthlingInventory;
import com.greenmine.hearthling.item.MobCaptureOrbItem;
import com.greenmine.hearthling.settlement.ChunkBlockEntityScanner;
import com.greenmine.hearthling.settlement.CookItemFilter;
import com.greenmine.hearthling.settlement.StationCopperBoostLogic;
import com.greenmine.hearthling.settlement.WorkArea;
import com.greenmine.hearthling.settlement.WorkAreaType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.CampfireCookingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlastFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.level.block.entity.SmokerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Handles autonomous food cooking across Smokers, Food Furnaces, Campfires,
 * Crafting Tables (food recipes), and modded cooking stations.
 * Non-food smelting and Blast Furnaces are handled separately by {@link BlacksmithController}.
 */
public final class CookingController {
    public enum CookActionType {
        COLLECT_OUTPUT,
        COLLECT_CAMPFIRE_DROPS,
        LOAD_STATION,
        PREP_CUTTING_BOARD,
        CRAFT_FOOD
    }

    public record CookTarget(BlockPos pos, CookActionType actionType, double distSq) {}

    private record CompiledFuelRules(List<String> sourceRules, Set<Item> exactItems, Set<TagKey<Item>> itemTags) {}
    private static volatile CompiledFuelRules cachedFuelRules = null;

    private CookingController() {}

    public static CookTarget findCollectTarget(
            ServerLevel level,
            EarthlingEntity earthling,
            BlockPos origin,
            int radius
    ) {
        return findCollectTarget(level, earthling, origin, radius, null);
    }

    public static CookTarget findCollectTarget(
            ServerLevel level,
            EarthlingEntity earthling,
            BlockPos origin,
            int radius,
            Predicate<BlockPos> skipPos
    ) {
        if (level == null || earthling == null || origin == null) return null;
        final CookTarget[] best = new CookTarget[1];

        int minY = Math.max(level.getMinBuildHeight(), origin.getY() - 4);
        int maxY = Math.min(level.getMaxBuildHeight() - 1, origin.getY() + 4);
        long radiusSq = (long) radius * radius;
        BlockPos linkedChest = earthling.getLinkedChestPos();

        ChunkBlockEntityScanner.forEachInBox(
                level,
                origin.getX() - radius, minY, origin.getZ() - radius,
                origin.getX() + radius, maxY, origin.getZ() + radius,
                (pos, be) -> {
                    if (skipPos != null && skipPos.test(pos)) return;
                    long dx = (long) pos.getX() - origin.getX();
                    long dz = (long) pos.getZ() - origin.getZ();
                    if (dx * dx + dz * dz > radiusSq) return;

                    double d = earthling.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
                    if (best[0] != null && d >= best[0].distSq()) return;

                    if (be instanceof AbstractFurnaceBlockEntity furnace) {
                        if (be instanceof BlastFurnaceBlockEntity) return;
                        RecipeType<? extends AbstractCookingRecipe> rType = resolveFurnaceRecipeType(furnace);
                        ItemStack out = furnace.getItem(2);
                        ItemStack inputSlot = furnace.getItem(0);
                        ItemStack fuelSlot = furnace.getItem(1);
                        boolean hasFoodOut = !out.isEmpty() && (be instanceof SmokerBlockEntity || out.has(DataComponents.FOOD));
                        boolean hasResidualFuel = !fuelSlot.isEmpty() && fuelSlot.getBurnTime(rType) <= 0
                                && (be instanceof SmokerBlockEntity || inputSlot.isEmpty() || inputSlot.has(DataComponents.FOOD));
                        if (hasFoodOut || hasResidualFuel) {
                            best[0] = new CookTarget(pos.immutable(), CookActionType.COLLECT_OUTPUT, d);
                        }
                    } else if (be instanceof CampfireBlockEntity && linkedChest != null) {
                        AABB dropBox = new AABB(pos).inflate(2.5, 2.0, 2.5);
                        List<ItemEntity> drops = level.getEntitiesOfClass(ItemEntity.class, dropBox,
                                it -> it.isAlive() && !it.getItem().isEmpty() && it.getItem().has(DataComponents.FOOD));
                        if (!drops.isEmpty()) {
                            best[0] = new CookTarget(pos.immutable(), CookActionType.COLLECT_CAMPFIRE_DROPS, d);
                        }
                    } else {
                        ModdedCookCompatHelper.StationKind kind = ModdedCookCompatHelper.classifyStation(be, level.getBlockState(pos));
                        if (kind != ModdedCookCompatHelper.StationKind.NONE
                                && ModdedCookCompatHelper.hasCollectableOutput(level, pos, be, kind)) {
                            best[0] = new CookTarget(pos.immutable(), CookActionType.COLLECT_OUTPUT, d);
                        }
                    }
                }
        );
        return best[0];
    }

    public static CookTarget findLoadTarget(
            ServerLevel level,
            EarthlingEntity earthling,
            TaskSettings settings,
            BlockPos origin,
            int radius
    ) {
        return findLoadTarget(level, earthling, settings, origin, radius, null);
    }

    public static CookTarget findLoadTarget(
            ServerLevel level,
            EarthlingEntity earthling,
            TaskSettings settings,
            BlockPos origin,
            int radius,
            Predicate<BlockPos> skipPos
    ) {
        if (level == null || earthling == null || settings == null || origin == null) return null;

        EarthlingInventory inv = earthling.getEarthlingInventory();
        ServerLevel chestLevel = earthling.resolveLinkedChestLevel(level.getServer());
        BlockPos chestPos = earthling.getLinkedChestPos();
        CookItemFilter cookFilter = earthling.getEffectiveCookItemFilter();
        List<ItemStack> availablePool = collectCookAvailablePool(level, earthling, inv, chestLevel, chestPos);
        if (availablePool.isEmpty()) return null;

        final CookTarget[] best = new CookTarget[1];
        int minY = Math.max(level.getMinBuildHeight(), origin.getY() - 4);
        int maxY = Math.min(level.getMaxBuildHeight() - 1, origin.getY() + 4);
        long radiusSq = (long) radius * radius;
        java.util.Map<RecipeType<?>, Boolean> emptyFurnaceInputCache = new java.util.HashMap<>();
        final Boolean[] campfireReadyCache = new Boolean[1];

        ChunkBlockEntityScanner.forEachInBox(
                level,
                origin.getX() - radius, minY, origin.getZ() - radius,
                origin.getX() + radius, maxY, origin.getZ() + radius,
                (pos, be) -> {
                    if (skipPos != null && skipPos.test(pos)) return;
                    long dx = (long) pos.getX() - origin.getX();
                    long dz = (long) pos.getZ() - origin.getZ();
                    if (dx * dx + dz * dz > radiusSq) return;

                    double d = earthling.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
                    if (best[0] != null && d >= best[0].distSq()) return;

                    if (be instanceof AbstractFurnaceBlockEntity furnace) {
                        if (be instanceof BlastFurnaceBlockEntity) return;
                        RecipeType<? extends AbstractCookingRecipe> rType = resolveFurnaceRecipeType(furnace);
                        if (canLoadFurnaceFromPool(level, furnace, rType, cookFilter, availablePool, emptyFurnaceInputCache)) {
                            best[0] = new CookTarget(pos.immutable(), CookActionType.LOAD_STATION, d);
                        }
                    } else if (be instanceof CampfireBlockEntity campfire) {
                        BlockState state = level.getBlockState(pos);
                        if (canLoadCampfireFromPool(level, state, campfire, cookFilter, availablePool, campfireReadyCache)) {
                            best[0] = new CookTarget(pos.immutable(), CookActionType.LOAD_STATION, d);
                        }
                    } else {
                        ModdedCookCompatHelper.StationKind kind = ModdedCookCompatHelper.classifyStation(be, level.getBlockState(pos));
                        if (kind != ModdedCookCompatHelper.StationKind.NONE
                                && ModdedCookCompatHelper.canLoadOrPrepStationWithPool(
                                        level, pos, be, kind, settings, cookFilter, availablePool)) {
                            CookActionType act = kind == ModdedCookCompatHelper.StationKind.CUTTING_BOARD
                                    ? CookActionType.PREP_CUTTING_BOARD
                                    : CookActionType.LOAD_STATION;
                            best[0] = new CookTarget(pos.immutable(), act, d);
                        }
                    }
                }
        );

        if (minY <= maxY && CraftingCookPlanner.hasCraftableFoodFromPool(level, cookFilter, availablePool)) {
            CookTarget tableTarget = findNearestCraftingTableTarget(level, earthling, origin, radius, minY, maxY, best[0], skipPos);
            if (tableTarget != null) {
                best[0] = tableTarget;
            }
        }
        return best[0];
    }

    /**
     * Collects available cooking ingredients and fuel across Earthling inventory, linked chests,
     * and the active Kitchen Hearth Pantry buffer (if assigned to a COOK WorkArea).
     */
    public static List<ItemStack> collectCookAvailablePool(
            ServerLevel level,
            EarthlingEntity earthling,
            EarthlingInventory inv,
            ServerLevel chestLevel,
            BlockPos chestPos
    ) {
        List<ItemStack> base = inv != null ? inv.collectAvailableItemPool(chestLevel, chestPos, 64) : List.of();
        List<ItemStack> pool = new ArrayList<>(base.size() + WorkStationBlockEntity.BUFFER_SLOTS);
        for (ItemStack s : base) {
            if (!s.isEmpty()) {
                pool.add(s.copy());
            }
        }
        WorkStationBlockEntity pantry = resolveKitchenPantry(level, earthling);
        if (pantry != null) {
            ItemStackHandler handler = pantry.getBuffer();
            int cap = 64 + WorkStationBlockEntity.BUFFER_SLOTS;
            for (int i = 0; i < WorkStationBlockEntity.BUFFER_SLOTS; i++) {
                mergeStackIntoPool(pool, handler.getStackInSlot(i), cap);
            }
        }
        return pool;
    }

    /**
     * Extracts 1 item matching {@code matcher} from Earthling inventory, linked chests, or
     * the active Kitchen Hearth Pantry buffer.
     */
    public static ItemStack extractCookOne(
            ServerLevel level,
            EarthlingEntity earthling,
            Predicate<ItemStack> matcher,
            EarthlingInventory inv,
            ServerLevel chestLevel,
            BlockPos chestPos
    ) {
        if (matcher == null) return ItemStack.EMPTY;
        if (inv != null) {
            ItemStack fromInvOrChest = inv.extractOne(matcher, chestLevel, chestPos);
            if (!fromInvOrChest.isEmpty()) {
                return fromInvOrChest;
            }
        }
        WorkStationBlockEntity pantry = resolveKitchenPantry(level, earthling);
        if (pantry != null) {
            ItemStackHandler handler = pantry.getBuffer();
            for (int i = 0; i < WorkStationBlockEntity.BUFFER_SLOTS; i++) {
                ItemStack s = handler.getStackInSlot(i);
                if (!s.isEmpty() && matcher.test(s)) {
                    ItemStack extracted = handler.extractItem(i, 1, false);
                    if (!extracted.isEmpty()) {
                        return extracted;
                    }
                }
            }
        }
        return ItemStack.EMPTY;
    }

    public static void mergeStackIntoPool(List<ItemStack> pool, ItemStack stack, int maxEntries) {
        if (pool == null || stack == null || stack.isEmpty()) return;
        for (ItemStack existing : pool) {
            if (ItemStack.isSameItemSameComponents(existing, stack)) {
                int cap = Math.max(64, existing.getMaxStackSize());
                if (existing.getCount() < cap) {
                    existing.setCount(Math.min(cap, existing.getCount() + stack.getCount()));
                }
                return;
            }
        }
        if (pool.size() < maxEntries) {
            pool.add(stack.copy());
        }
    }

    private static WorkStationBlockEntity resolveKitchenPantry(ServerLevel level, EarthlingEntity earthling) {
        if (level == null || earthling == null) return null;
        WorkArea activeArea = earthling.resolveCurrentWorkArea(level);
        if (activeArea == null || activeArea.getType() != WorkAreaType.COOK || !activeArea.hasStationPos()) {
            return null;
        }
        BlockPos st = activeArea.getStationPos();
        if (st == null || !level.isLoaded(st)) return null;
        return level.getBlockEntity(st) instanceof WorkStationBlockEntity ws ? ws : null;
    }

    private static CookTarget findNearestCraftingTableTarget(
            ServerLevel level,
            EarthlingEntity earthling,
            BlockPos origin,
            int radius,
            int minY,
            int maxY,
            CookTarget currentBest,
            Predicate<BlockPos> skipPos
    ) {
        int minX = origin.getX() - radius;
        int maxX = origin.getX() + radius;
        int minZ = origin.getZ() - radius;
        int maxZ = origin.getZ() + radius;
        long radiusSq = (long) radius * radius;
        int minCx = minX >> 4;
        int maxCx = maxX >> 4;
        int minCz = minZ >> 4;
        int maxCz = maxZ >> 4;
        int minSecIdx = Math.max(0, level.getSectionIndex(minY));
        int maxSecIdx = Math.min(level.getSectionsCount() - 1, level.getSectionIndex(maxY));

        CookTarget best = currentBest;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

        for (int cz = minCz; cz <= maxCz; cz++) {
            int chunkZStart = Math.max(minZ, cz << 4);
            int chunkZEnd = Math.min(maxZ, (cz << 4) + 15);
            for (int cx = minCx; cx <= maxCx; cx++) {
                ChunkAccess chunk = level.getChunk(cx, cz, ChunkStatus.FULL, false);
                if (chunk == null) continue;
                int chunkXStart = Math.max(minX, cx << 4);
                int chunkXEnd = Math.min(maxX, (cx << 4) + 15);

                for (int secIdx = minSecIdx; secIdx <= maxSecIdx; secIdx++) {
                    LevelChunkSection section = chunk.getSection(secIdx);
                    if (section == null || section.hasOnlyAir() || !section.maybeHas(CraftingCookPlanner::isCraftingTableState)) {
                        continue;
                    }
                    int secMinY = level.getSectionYFromSectionIndex(secIdx) << 4;
                    int yStart = Math.max(minY, secMinY);
                    int yEnd = Math.min(maxY, secMinY + 15);

                    for (int wz = chunkZStart; wz <= chunkZEnd; wz++) {
                        long dz = (long) wz - origin.getZ();
                        int lz = wz & 15;
                        for (int wx = chunkXStart; wx <= chunkXEnd; wx++) {
                            long dx = (long) wx - origin.getX();
                            if (dx * dx + dz * dz > radiusSq) continue;
                            int lx = wx & 15;
                            for (int y = yStart; y <= yEnd; y++) {
                                BlockState state = section.getBlockState(lx, y & 15, lz);
                                if (!CraftingCookPlanner.isCraftingTableState(state)) continue;
                                cursor.set(wx, y, wz);
                                if (skipPos != null && skipPos.test(cursor)) continue;
                                double d = earthling.distanceToSqr(wx + 0.5, y + 0.5, wz + 0.5);
                                if (best == null || d < best.distSq()) {
                                    best = new CookTarget(cursor.immutable(), CookActionType.CRAFT_FOOD, d);
                                }
                            }
                        }
                    }
                }
            }
        }
        return best == currentBest ? null : best;
    }

    public static boolean executeTarget(
            ServerLevel level,
            EarthlingEntity earthling,
            TaskSettings settings,
            CookTarget target
    ) {
        if (target == null || !level.isLoaded(target.pos())) return false;
        BlockPos pos = target.pos();
        if (target.actionType() == CookActionType.CRAFT_FOOD) {
            return CraftingCookPlanner.executeCraftAtTable(
                    level, earthling, settings, earthling.getEffectiveCookItemFilter(), pos);
        }
        BlockEntity be = level.getBlockEntity(pos);
        EarthlingInventory inv = earthling.getEarthlingInventory();
        ServerLevel chestLevel = earthling.resolveLinkedChestLevel(level.getServer());
        BlockPos chestPos = earthling.getLinkedChestPos();

        if (target.actionType() == CookActionType.COLLECT_OUTPUT) {
            if (!(be instanceof AbstractFurnaceBlockEntity furnace) || be instanceof BlastFurnaceBlockEntity) {
                if (be != null && !(be instanceof BlastFurnaceBlockEntity)) {
                    ModdedCookCompatHelper.StationKind kind = ModdedCookCompatHelper.classifyStation(be, level.getBlockState(pos));
                    if (kind != ModdedCookCompatHelper.StationKind.NONE) {
                        return ModdedCookCompatHelper.collectOutput(level, earthling, settings, pos, be, kind);
                    }
                }
                return false;
            }
            RecipeType<? extends AbstractCookingRecipe> rType = resolveFurnaceRecipeType(furnace);
            ItemStack out = furnace.getItem(2);
            ItemStack inputSlot = furnace.getItem(0);
            ItemStack fuelSlot = furnace.getItem(1);
            boolean canTakeOut = !out.isEmpty() && (be instanceof SmokerBlockEntity || out.has(DataComponents.FOOD));
            boolean hasResidualFuel = !fuelSlot.isEmpty() && fuelSlot.getBurnTime(rType) <= 0
                    && (be instanceof SmokerBlockEntity || inputSlot.isEmpty() || inputSlot.has(DataComponents.FOOD));
            if (!canTakeOut && !hasResidualFuel) return false;
            if (!earthling.ensureStorageReadyForHarvest(settings)) return false;

            List<ItemStack> collected = new ArrayList<>();
            boolean copperBoosted = StationCopperBoostService.tryConsumeBoostCharge(level, earthling, pos);
            if (canTakeOut) {
                ItemStack taken = furnace.removeItem(2, out.getCount());
                collected.add(taken);
                if (earthling.hasMysticFortuneHasteBuff() && taken.getMaxStackSize() > 1) {
                    int bonus = MysticMagicLogic.rollBonusDropCount(0.25D, 1, level.random.nextDouble());
                    if (bonus > 0) {
                        collected.add(taken.copyWithCount(bonus));
                    }
                }
                if (copperBoosted && taken.getMaxStackSize() > 1
                        && StationCopperBoostLogic.rollChance(StationCopperBoostLogic.COOK_BONUS_OUTPUT_CHANCE, level.random.nextDouble())) {
                    collected.add(taken.copyWithCount(1));
                }
            }
            if (hasResidualFuel) {
                collected.add(furnace.removeItem(1, fuelSlot.getCount()));
            }
            furnace.setChanged();
            earthling.swing(InteractionHand.MAIN_HAND);
            level.playSound(null, pos, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.7f, 1.15f);
            earthling.routeDropsToChestOrGround(level, pos.above(), collected);
            return true;
        }

        if (target.actionType() == CookActionType.COLLECT_CAMPFIRE_DROPS) {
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

        // LOAD_STATION / PREP_CUTTING_BOARD
        CookItemFilter cookFilter = earthling.getEffectiveCookItemFilter();
        if (be instanceof AbstractFurnaceBlockEntity furnace && !(be instanceof BlastFurnaceBlockEntity)) {
            RecipeType<? extends AbstractCookingRecipe> rType = resolveFurnaceRecipeType(furnace);
            boolean didWork = false;

            ItemStack inputSlot = furnace.getItem(0);
            if (inputSlot.isEmpty() || inputSlot.getCount() < Math.min(8, inputSlot.getMaxStackSize())) {
                ItemStack raw = extractCookOne(level, earthling, stack -> {
                    if (!inputSlot.isEmpty() && !ItemStack.isSameItemSameComponents(inputSlot, stack)) return false;
                    return hasValidFoodRecipe(level, rType, stack, cookFilter);
                }, inv, chestLevel, chestPos);
                if (!raw.isEmpty()) {
                    if (inputSlot.isEmpty()) {
                        furnace.setItem(0, raw);
                    } else {
                        inputSlot.grow(1);
                        furnace.setItem(0, inputSlot);
                    }
                    didWork = true;
                }
            }

            ItemStack fuelSlot = furnace.getItem(1);
            boolean hasActiveOrQueuedInput = !furnace.getItem(0).isEmpty()
                    && (be instanceof SmokerBlockEntity || furnace.getItem(0).has(DataComponents.FOOD));
            boolean fuelSlotUsable = fuelSlot.isEmpty() || (fuelSlot.getBurnTime(rType) > 0 && fuelSlot.getCount() < 4);
            if (hasActiveOrQueuedInput && fuelSlotUsable) {
                ItemStack fuel = extractCookOne(level, earthling, stack -> {
                    if (!fuelSlot.isEmpty() && !ItemStack.isSameItemSameComponents(fuelSlot, stack)) return false;
                    return isSafeFuel(stack, rType);
                }, inv, chestLevel, chestPos);
                if (!fuel.isEmpty()) {
                    if (fuelSlot.isEmpty()) {
                        furnace.setItem(1, fuel);
                    } else {
                        fuelSlot.grow(1);
                        furnace.setItem(1, fuelSlot);
                    }
                    didWork = true;
                }
            }

            if (didWork) {
                if (StationCopperBoostService.tryConsumeBoostCharge(level, earthling, pos)) {
                    StationCopperBoostService.applyFurnaceCopperSurge(
                            level, pos, furnace, StationCopperBoostLogic.COOK_FURNACE_PROGRESS_BOOST);
                }
                furnace.setChanged();
                earthling.swing(InteractionHand.MAIN_HAND);
                level.sendParticles(ParticleTypes.SMOKE, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5,
                        4, 0.15, 0.1, 0.15, 0.01);
            }
            return didWork;
        }

        if (be instanceof CampfireBlockEntity campfire) {
            BlockState state = level.getBlockState(pos);
            if (!(state.getBlock() instanceof CampfireBlock) || !state.getValue(CampfireBlock.LIT)) {
                return false;
            }
            boolean hasEmptySlot = false;
            for (ItemStack slot : campfire.getItems()) {
                if (slot.isEmpty()) {
                    hasEmptySlot = true;
                    break;
                }
            }
            if (!hasEmptySlot) return false;

            ItemStack raw = extractCookOne(
                    level,
                    earthling,
                    stack -> findCampfireRecipe(level, stack, cookFilter).isPresent(),
                    inv,
                    chestLevel,
                    chestPos
            );
            if (raw.isEmpty()) return false;

            Optional<RecipeHolder<CampfireCookingRecipe>> recipe = findCampfireRecipe(level, raw, cookFilter);
            if (recipe.isPresent() && campfire.placeFood(earthling, raw, recipe.get().value().getCookingTime())) {
                StationCopperBoostService.tryConsumeBoostCharge(level, earthling, pos);
                earthling.swing(InteractionHand.MAIN_HAND);
                level.playSound(null, pos, SoundEvents.CAMPFIRE_CRACKLE, SoundSource.BLOCKS, 0.7f, 1.1f);
                return true;
            }
        } else if (be != null) {
            ModdedCookCompatHelper.StationKind kind = ModdedCookCompatHelper.classifyStation(be, level.getBlockState(pos));
            if (kind != ModdedCookCompatHelper.StationKind.NONE) {
                return ModdedCookCompatHelper.executeLoadOrPrepStation(level, earthling, settings, cookFilter, pos, be, kind);
            }
        }
        return false;
    }

    private static RecipeType<? extends AbstractCookingRecipe> resolveFurnaceRecipeType(AbstractFurnaceBlockEntity furnace) {
        if (furnace instanceof SmokerBlockEntity) return RecipeType.SMOKING;
        return RecipeType.SMELTING;
    }

    private static boolean canLoadFurnaceFromPool(
            ServerLevel level,
            AbstractFurnaceBlockEntity furnace,
            RecipeType<? extends AbstractCookingRecipe> rType,
            CookItemFilter cookFilter,
            List<ItemStack> availablePool,
            java.util.Map<RecipeType<?>, Boolean> emptyInputCache
    ) {
        ItemStack inputSlot = furnace.getItem(0);
        if (inputSlot.isEmpty()) {
            Boolean cached = emptyInputCache.get(rType);
            if (cached == null) {
                boolean any = false;
                for (ItemStack stack : availablePool) {
                    if (hasValidFoodRecipe(level, rType, stack, cookFilter)) {
                        any = true;
                        break;
                    }
                }
                emptyInputCache.put(rType, any);
                cached = any;
            }
            if (cached) return true;
        } else if (inputSlot.getCount() < Math.min(8, inputSlot.getMaxStackSize())) {
            for (ItemStack stack : availablePool) {
                if (ItemStack.isSameItemSameComponents(inputSlot, stack)
                        && hasValidFoodRecipe(level, rType, stack, cookFilter)) {
                    return true;
                }
            }
        }

        ItemStack fuelSlot = furnace.getItem(1);
        boolean fuelSlotUsable = fuelSlot.isEmpty() || (fuelSlot.getBurnTime(rType) > 0 && fuelSlot.getCount() < 4);
        boolean hasFoodInput = !inputSlot.isEmpty()
                && (furnace instanceof SmokerBlockEntity || inputSlot.has(DataComponents.FOOD));
        if (hasFoodInput && fuelSlotUsable) {
            for (ItemStack stack : availablePool) {
                if (!fuelSlot.isEmpty() && !ItemStack.isSameItemSameComponents(fuelSlot, stack)) continue;
                if (isSafeFuel(stack, rType)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean canLoadCampfireFromPool(
            ServerLevel level,
            BlockState state,
            CampfireBlockEntity campfire,
            CookItemFilter cookFilter,
            List<ItemStack> availablePool,
            Boolean[] campfireReadyCache
    ) {
        if (!(state.getBlock() instanceof CampfireBlock) || !state.getValue(CampfireBlock.LIT)) {
            return false;
        }
        boolean hasEmpty = false;
        for (ItemStack slot : campfire.getItems()) {
            if (slot.isEmpty()) {
                hasEmpty = true;
                break;
            }
        }
        if (!hasEmpty) return false;
        if (campfireReadyCache[0] == null) {
            boolean any = false;
            for (ItemStack stack : availablePool) {
                if (findCampfireRecipe(level, stack, cookFilter).isPresent()) {
                    any = true;
                    break;
                }
            }
            campfireReadyCache[0] = any;
        }
        return campfireReadyCache[0];
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static boolean hasValidFoodRecipe(
            ServerLevel level,
            RecipeType<? extends AbstractCookingRecipe> recipeType,
            ItemStack input,
            CookItemFilter cookFilter
    ) {
        if (input == null || input.isEmpty()) return false;
        RecipeManager mgr = level.getRecipeManager();
        Optional<RecipeHolder<AbstractCookingRecipe>> opt = mgr.getRecipeFor(
                (RecipeType) recipeType,
                new SingleRecipeInput(input.copyWithCount(1)),
                level
        );
        if (opt.isEmpty()) return false;
        ItemStack result = opt.get().value().getResultItem(level.registryAccess());
        boolean isFood = input.has(DataComponents.FOOD) || (!result.isEmpty() && result.has(DataComponents.FOOD));
        if (!isFood) {
            return false;
        }
        return cookFilter == null || cookFilter.matchesOutputStack(result);
    }

    private static Optional<RecipeHolder<CampfireCookingRecipe>> findCampfireRecipe(
            ServerLevel level,
            ItemStack input,
            CookItemFilter cookFilter
    ) {
        if (input == null || input.isEmpty()) return Optional.empty();
        Optional<RecipeHolder<CampfireCookingRecipe>> opt = level.getRecipeManager().getRecipeFor(
                RecipeType.CAMPFIRE_COOKING,
                new SingleRecipeInput(input.copyWithCount(1)),
                level
        );
        if (opt.isEmpty()) return Optional.empty();
        if (cookFilter != null && !cookFilter.matchesOutputStack(opt.get().value().getResultItem(level.registryAccess()))) {
            return Optional.empty();
        }
        return opt;
    }

    public static boolean isSafeFuel(ItemStack stack, RecipeType<? extends AbstractCookingRecipe> recipeType) {
        if (stack == null || stack.isEmpty()) return false;
        if (stack.getBurnTime(recipeType) <= 0) return false;

        List<String> rules = EarthlingServerConfig.getAllowedFurnaceFuels();
        if (rules.isEmpty()) return false;

        CompiledFuelRules compiled = getOrCompileFuelRules(rules);
        if (compiled.exactItems().contains(stack.getItem())) {
            return true;
        }
        for (TagKey<Item> tag : compiled.itemTags()) {
            if (stack.is(tag)) {
                return !stack.has(DataComponents.FOOD) && !isProtectedGearOrTool(stack);
            }
        }
        return false;
    }

    /**
     * Pure-logic fuel rule matcher used for unit testing without Minecraft registry bootstrap.
     */
    public static boolean isSafeFuelMatch(
            List<String> rules,
            String itemId,
            Set<String> itemTagIds,
            boolean isFood,
            boolean isProtectedGear,
            int burnTime
    ) {
        if (burnTime <= 0 || rules == null || rules.isEmpty()) return false;
        String normId = itemId == null ? "" : itemId.trim().toLowerCase(Locale.ROOT);
        if (normId.isEmpty()) return false;

        boolean matchesTag = false;
        for (String raw : rules) {
            if (raw == null || raw.isBlank()) continue;
            String entry = raw.trim().toLowerCase(Locale.ROOT);
            if (entry.startsWith("#") || entry.startsWith("tag:")) {
                String tagName = entry.startsWith("#") ? entry.substring(1) : entry.substring(4);
                if (itemTagIds != null && itemTagIds.contains(tagName)) {
                    matchesTag = true;
                }
            } else {
                String id = entry.startsWith("item:") ? entry.substring(5) : entry;
                if (id.equals(normId)) {
                    return true;
                }
            }
        }
        return matchesTag && !isFood && !isProtectedGear;
    }

    private static boolean isProtectedGearOrTool(ItemStack stack) {
        if (stack.isDamageableItem()) return true;
        Item item = stack.getItem();
        return item instanceof TieredItem
                || item instanceof ArmorItem
                || item instanceof BowItem
                || item instanceof CrossbowItem
                || item instanceof ShieldItem
                || item instanceof FishingRodItem
                || item instanceof MobCaptureOrbItem;
    }

    private static CompiledFuelRules getOrCompileFuelRules(List<String> rules) {
        CompiledFuelRules current = cachedFuelRules;
        if (current != null && current.sourceRules().equals(rules)) {
            return current;
        }
        Set<Item> exact = new HashSet<>();
        Set<TagKey<Item>> tags = new HashSet<>();
        for (String raw : rules) {
            if (raw == null || raw.isBlank()) continue;
            String entry = raw.trim().toLowerCase(Locale.ROOT);
            if (entry.startsWith("#") || entry.startsWith("tag:")) {
                String tagStr = entry.startsWith("#") ? entry.substring(1) : entry.substring(4);
                ResourceLocation rl = ResourceLocation.tryParse(tagStr);
                if (rl != null) {
                    tags.add(ItemTags.create(rl));
                }
            } else {
                String idStr = entry.startsWith("item:") ? entry.substring(5) : entry;
                ResourceLocation rl = ResourceLocation.tryParse(idStr);
                if (rl != null && BuiltInRegistries.ITEM.containsKey(rl)) {
                    Item it = BuiltInRegistries.ITEM.get(rl);
                    if (it != null && it != Items.AIR) {
                        exact.add(it);
                    }
                }
            }
        }
        CompiledFuelRules next = new CompiledFuelRules(List.copyOf(rules), Set.copyOf(exact), Set.copyOf(tags));
        cachedFuelRules = next;
        return next;
    }
}

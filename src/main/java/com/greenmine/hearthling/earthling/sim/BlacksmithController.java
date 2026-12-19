package com.greenmine.hearthling.earthling.sim;

import com.greenmine.hearthling.block.entity.WorkStationBlockEntity;
import com.greenmine.hearthling.earthling.sim.BlacksmithNeedPlanner.NeedKind;
import com.greenmine.hearthling.earthling.task.EarthlingTaskMode;
import com.greenmine.hearthling.earthling.task.MysticMagicLogic;
import com.greenmine.hearthling.earthling.task.TaskSettings;
import com.greenmine.hearthling.earthling.task.ToolSaverMode;
import com.greenmine.hearthling.entity.EarthlingEntity;
import com.greenmine.hearthling.entity.EarthlingInventory;
import com.greenmine.hearthling.registry.ModBlocks;
import com.greenmine.hearthling.settlement.BlacksmithMaterialFilter;
import com.greenmine.hearthling.settlement.ChunkBlockEntityScanner;
import com.greenmine.hearthling.settlement.CookItemFilter;
import com.greenmine.hearthling.settlement.EarthlingRecord;
import com.greenmine.hearthling.settlement.GuardDutyMode;
import com.greenmine.hearthling.settlement.PlayerSettlement;
import com.greenmine.hearthling.settlement.StationCopperBoostLogic;
import com.greenmine.hearthling.settlement.WorkArea;
import com.greenmine.hearthling.settlement.WorkAreaType;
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
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.item.ShearsItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlastFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.SmokerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.Predicate;

/**
 * Handles autonomous Blacksmith chores inside a Work Area:
 * non-food smelting (Furnaces & Blast Furnaces), Anvil unit-repair of damaged gear,
 * and demand-driven Crafting Table fabrication of tools, weapons, and torches needed by settlement Earthlings.
 */
public final class BlacksmithController {
    public enum BlacksmithActionType {
        COLLECT_SMELTED,
        REPAIR_GEAR,
        CRAFT_NEEDED_GEAR,
        LOAD_SMELTING
    }

    public record BlacksmithTarget(
            BlockPos pos,
            BlacksmithActionType actionType,
            double distSq,
            UUID beneficiaryEarthlingId,
            NeedKind plannedNeed
    ) {
        public BlacksmithTarget(BlockPos pos, BlacksmithActionType actionType, double distSq) {
            this(pos, actionType, distSq, null, null);
        }
    }

    private record CraftingOutputCache(
            int totalRecipeCount,
            Map<String, List<RecipeHolder<CraftingRecipe>>> byOutputId
    ) {}

    private static final Map<RecipeManager, CraftingOutputCache> CRAFTING_OUTPUT_CACHE =
            Collections.synchronizedMap(new WeakHashMap<>());

    private BlacksmithController() {}

    public static BlacksmithTarget findCollectTarget(
            ServerLevel level,
            EarthlingEntity earthling,
            BlockPos origin,
            int radius
    ) {
        return findCollectTarget(level, earthling, origin, radius, null);
    }

    public static BlacksmithTarget findCollectTarget(
            ServerLevel level,
            EarthlingEntity earthling,
            BlockPos origin,
            int radius,
            Predicate<BlockPos> skipPos
    ) {
        if (level == null || earthling == null || origin == null) return null;
        final BlacksmithTarget[] best = new BlacksmithTarget[1];

        int minY = Math.max(level.getMinBuildHeight(), origin.getY() - 4);
        int maxY = Math.min(level.getMaxBuildHeight() - 1, origin.getY() + 4);
        long radiusSq = (long) radius * radius;

        ChunkBlockEntityScanner.forEachInBox(
                level,
                origin.getX() - radius, minY, origin.getZ() - radius,
                origin.getX() + radius, maxY, origin.getZ() + radius,
                (pos, be) -> {
                    if (skipPos != null && skipPos.test(pos)) return;
                    if (!(be instanceof AbstractFurnaceBlockEntity furnace) || be instanceof SmokerBlockEntity) return;
                    long dx = (long) pos.getX() - origin.getX();
                    long dz = (long) pos.getZ() - origin.getZ();
                    if (dx * dx + dz * dz > radiusSq) return;

                    double d = earthling.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
                    if (best[0] != null && d >= best[0].distSq()) return;

                    RecipeType<? extends AbstractCookingRecipe> rType = resolveFurnaceRecipeType(furnace);
                    ItemStack out = furnace.getItem(2);
                    ItemStack inputSlot = furnace.getItem(0);
                    ItemStack fuelSlot = furnace.getItem(1);
                    boolean isBlast = be instanceof BlastFurnaceBlockEntity;
                    boolean hasNonFoodOut = !out.isEmpty() && (isBlast || !out.has(DataComponents.FOOD));
                    boolean hasResidualFuel = !fuelSlot.isEmpty() && fuelSlot.getBurnTime(rType) <= 0
                            && (isBlast || inputSlot.isEmpty() || !inputSlot.has(DataComponents.FOOD));
                    if (hasNonFoodOut || hasResidualFuel) {
                        best[0] = new BlacksmithTarget(pos.immutable(), BlacksmithActionType.COLLECT_SMELTED, d);
                    }
                }
        );
        return best[0];
    }

    public static boolean isAnvilBlock(BlockState state) {
        return state != null && (state.is(BlockTags.ANVIL) || state.is(ModBlocks.EARTHLING_ANVIL.get()));
    }

    public static BlacksmithTarget findRepairTarget(
            ServerLevel level,
            EarthlingEntity earthling,
            BlockPos origin,
            int radius
    ) {
        return findRepairTarget(level, earthling, origin, radius, null);
    }

    public static BlacksmithTarget findRepairTarget(
            ServerLevel level,
            EarthlingEntity earthling,
            BlockPos origin,
            int radius,
            Predicate<BlockPos> skipPos
    ) {
        if (level == null || earthling == null || origin == null) return null;

        // Check Earthling Anvil station tray (only when repair material or fuel+catalyst are available)
        WorkArea activeArea = earthling.resolveCurrentWorkArea(level);
        if (activeArea != null && activeArea.hasStationPos()) {
            BlockPos st = activeArea.getStationPos();
            if ((skipPos == null || !skipPos.test(st))
                    && BlacksmithTemperingLogic.hasActionableAnvilStationWork(level, earthling, activeArea)) {
                double d = earthling.distanceToSqr(st.getX() + 0.5, st.getY() + 0.5, st.getZ() + 0.5);
                return new BlacksmithTarget(st, BlacksmithActionType.REPAIR_GEAR, d);
            }
        }

        if (activeArea != null && activeArea.getType() == WorkAreaType.BLACKSMITH && !activeArea.isAutoRepairEnabled()) {
            return null;
        }

        BlockPos anvilPos = resolveRepairAnvilPos(level, earthling, origin, radius, activeArea, skipPos);
        if (anvilPos == null) return null;

        List<ItemStack> materialPool = collectRepairMaterialPool(level, earthling, anvilPos);
        if (materialPool.isEmpty()) return null;

        BlacksmithMaterialFilter matFilter = earthling.getEffectiveBlacksmithMaterialFilter();
        RepairCandidate candidate = findRepairCandidate(level, earthling, materialPool, matFilter, null);
        if (candidate == null) {
            return null;
        }

        double d = earthling.distanceToSqr(anvilPos.getX() + 0.5, anvilPos.getY() + 0.5, anvilPos.getZ() + 0.5);
        return new BlacksmithTarget(anvilPos, BlacksmithActionType.REPAIR_GEAR, d, candidate.beneficiaryId(), null);
    }

    public static BlacksmithTarget findCraftTarget(
            ServerLevel level,
            EarthlingEntity earthling,
            BlockPos origin,
            int radius
    ) {
        return findCraftTarget(level, earthling, origin, radius, null);
    }

    public static BlacksmithTarget findCraftTarget(
            ServerLevel level,
            EarthlingEntity earthling,
            BlockPos origin,
            int radius,
            Predicate<BlockPos> skipPos
    ) {
        if (level == null || earthling == null || origin == null) return null;
        com.greenmine.hearthling.settlement.WorkArea activeArea = earthling.resolveCurrentWorkArea(level);
        if (activeArea != null && !activeArea.isAutoCraftQuotasEnabled()) {
            return null;
        }
        EarthlingInventory inv = earthling.getEarthlingInventory();
        ServerLevel chestLevel = earthling.resolveLinkedChestLevel(level.getServer());
        BlockPos chestPos = earthling.getLinkedChestPos();
        List<ItemStack> pool = inv.collectAvailableItemPool(chestLevel, chestPos, 64);
        if (pool.isEmpty()) return null;

        CraftPlan plan = findFirstNeededCraftPlan(level, earthling, pool);
        if (plan == null) return null;

        BlockPos tablePos = findNearestBlockMatching(level, earthling, origin, radius,
                CraftingCookPlanner::isCraftingTableState, skipPos);
        if (tablePos == null) return null;
        double d = earthling.distanceToSqr(tablePos.getX() + 0.5, tablePos.getY() + 0.5, tablePos.getZ() + 0.5);
        return new BlacksmithTarget(tablePos, BlacksmithActionType.CRAFT_NEEDED_GEAR, d,
                plan.beneficiaryId(), plan.needKind());
    }

    public static BlacksmithTarget findLoadTarget(
            ServerLevel level,
            EarthlingEntity earthling,
            BlockPos origin,
            int radius
    ) {
        return findLoadTarget(level, earthling, origin, radius, null);
    }

    public static BlacksmithTarget findLoadTarget(
            ServerLevel level,
            EarthlingEntity earthling,
            BlockPos origin,
            int radius,
            Predicate<BlockPos> skipPos
    ) {
        if (level == null || earthling == null || origin == null) return null;

        EarthlingInventory inv = earthling.getEarthlingInventory();
        ServerLevel chestLevel = earthling.resolveLinkedChestLevel(level.getServer());
        BlockPos chestPos = earthling.getLinkedChestPos();
        CookItemFilter smeltFilter = earthling.getEffectiveSmeltItemFilter();
        List<ItemStack> availablePool = inv.collectAvailableItemPool(chestLevel, chestPos, 64);
        if (availablePool.isEmpty()) return null;

        final BlacksmithTarget[] best = new BlacksmithTarget[1];
        int minY = Math.max(level.getMinBuildHeight(), origin.getY() - 4);
        int maxY = Math.min(level.getMaxBuildHeight() - 1, origin.getY() + 4);
        long radiusSq = (long) radius * radius;
        Map<RecipeType<?>, Boolean> emptyInputCache = new HashMap<>();

        ChunkBlockEntityScanner.forEachInBox(
                level,
                origin.getX() - radius, minY, origin.getZ() - radius,
                origin.getX() + radius, maxY, origin.getZ() + radius,
                (pos, be) -> {
                    if (skipPos != null && skipPos.test(pos)) return;
                    if (!(be instanceof AbstractFurnaceBlockEntity furnace) || be instanceof SmokerBlockEntity) return;
                    long dx = (long) pos.getX() - origin.getX();
                    long dz = (long) pos.getZ() - origin.getZ();
                    if (dx * dx + dz * dz > radiusSq) return;

                    double d = earthling.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
                    if (best[0] != null && d >= best[0].distSq()) return;

                    RecipeType<? extends AbstractCookingRecipe> rType = resolveFurnaceRecipeType(furnace);
                    if (canLoadFurnaceFromPool(level, furnace, rType, smeltFilter, availablePool, emptyInputCache)) {
                        best[0] = new BlacksmithTarget(pos.immutable(), BlacksmithActionType.LOAD_SMELTING, d);
                    }
                }
        );
        return best[0];
    }

    public static boolean executeTarget(
            ServerLevel level,
            EarthlingEntity earthling,
            TaskSettings settings,
            BlacksmithTarget target
    ) {
        if (target == null || !level.isLoaded(target.pos())) return false;
        return switch (target.actionType()) {
            case COLLECT_SMELTED -> executeCollectSmelted(level, earthling, settings, target.pos());
            case REPAIR_GEAR -> {
                WorkArea activeArea = earthling.resolveCurrentWorkArea(level);
                if (activeArea != null && activeArea.hasStationPos()
                        && BlacksmithTemperingLogic.executeAnvilStationWork(level, earthling, activeArea)) {
                    yield true;
                }
                yield executeRepairAtAnvil(level, earthling, settings, target);
            }
            case CRAFT_NEEDED_GEAR -> executeCraftAtTable(level, earthling, settings, target);
            case LOAD_SMELTING -> executeLoadSmelting(level, earthling, target.pos());
        };
    }

    private static boolean executeCollectSmelted(
            ServerLevel level,
            EarthlingEntity earthling,
            TaskSettings settings,
            BlockPos pos
    ) {
        if (!(level.getBlockEntity(pos) instanceof AbstractFurnaceBlockEntity furnace)
                || furnace instanceof SmokerBlockEntity) {
            return false;
        }
        RecipeType<? extends AbstractCookingRecipe> rType = resolveFurnaceRecipeType(furnace);
        ItemStack out = furnace.getItem(2);
        ItemStack inputSlot = furnace.getItem(0);
        ItemStack fuelSlot = furnace.getItem(1);
        boolean isBlast = furnace instanceof BlastFurnaceBlockEntity;
        boolean canTakeOut = !out.isEmpty() && (isBlast || !out.has(DataComponents.FOOD));
        boolean hasResidualFuel = !fuelSlot.isEmpty() && fuelSlot.getBurnTime(rType) <= 0
                && (isBlast || inputSlot.isEmpty() || !inputSlot.has(DataComponents.FOOD));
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
                    && StationCopperBoostLogic.rollChance(StationCopperBoostLogic.BLACKSMITH_BONUS_OUTPUT_CHANCE, level.random.nextDouble())) {
                collected.add(taken.copyWithCount(1));
            }
        }
        if (hasResidualFuel) {
            collected.add(furnace.removeItem(1, fuelSlot.getCount()));
        }
        furnace.setChanged();
        earthling.swing(InteractionHand.MAIN_HAND);
        level.playSound(null, pos, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.7f, 1.1f);
        earthling.routeDropsToChestOrGround(level, pos.above(), collected);
        return true;
    }

    private static boolean executeLoadSmelting(
            ServerLevel level,
            EarthlingEntity earthling,
            BlockPos pos
    ) {
        if (!(level.getBlockEntity(pos) instanceof AbstractFurnaceBlockEntity furnace)
                || furnace instanceof SmokerBlockEntity) {
            return false;
        }
        EarthlingInventory inv = earthling.getEarthlingInventory();
        ServerLevel chestLevel = earthling.resolveLinkedChestLevel(level.getServer());
        BlockPos chestPos = earthling.getLinkedChestPos();
        CookItemFilter smeltFilter = earthling.getEffectiveSmeltItemFilter();
        RecipeType<? extends AbstractCookingRecipe> rType = resolveFurnaceRecipeType(furnace);
        boolean didWork = false;

        ItemStack inputSlot = furnace.getItem(0);
        if (inputSlot.isEmpty() || inputSlot.getCount() < Math.min(8, inputSlot.getMaxStackSize())) {
            ItemStack raw = inv.extractOne(stack -> {
                if (!inputSlot.isEmpty() && !ItemStack.isSameItemSameComponents(inputSlot, stack)) return false;
                return hasValidNonFoodRecipe(level, rType, stack, smeltFilter);
            }, chestLevel, chestPos);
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
        ItemStack activeInput = furnace.getItem(0);
        boolean hasNonFoodInput = !activeInput.isEmpty()
                && (furnace instanceof BlastFurnaceBlockEntity || !activeInput.has(DataComponents.FOOD));
        boolean fuelSlotUsable = fuelSlot.isEmpty() || (fuelSlot.getBurnTime(rType) > 0 && fuelSlot.getCount() < 4);
        if (hasNonFoodInput && fuelSlotUsable) {
            ItemStack fuel = inv.extractOne(stack -> {
                if (!fuelSlot.isEmpty() && !ItemStack.isSameItemSameComponents(fuelSlot, stack)) return false;
                return CookingController.isSafeFuel(stack, rType);
            }, chestLevel, chestPos);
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
                        level, pos, furnace, StationCopperBoostLogic.BLACKSMITH_FURNACE_PROGRESS_BOOST);
            }
            furnace.setChanged();
            earthling.swing(InteractionHand.MAIN_HAND);
            level.sendParticles(ParticleTypes.SMOKE, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5,
                    4, 0.15, 0.1, 0.15, 0.01);
        }
        return didWork;
    }

    private static boolean executeRepairAtAnvil(
            ServerLevel level,
            EarthlingEntity earthling,
            TaskSettings settings,
            BlacksmithTarget target
    ) {
        BlockPos anvilPos = target.pos();
        if (!isAnvilBlock(level.getBlockState(anvilPos))) return false;

        List<ItemStack> materialPool = collectRepairMaterialPool(level, earthling, anvilPos);
        if (materialPool.isEmpty()) return false;

        BlacksmithMaterialFilter matFilter = earthling.getEffectiveBlacksmithMaterialFilter();
        RepairCandidate candidate = findRepairCandidate(
                level, earthling, materialPool, matFilter, target.beneficiaryEarthlingId());
        if (candidate == null) return false;

        boolean returnsToBlacksmithChestOnly = candidate.beneficiaryId() == null && !candidate.fromInventory();
        if (returnsToBlacksmithChestOnly && !earthling.ensureStorageReadyForHarvest(settings)) {
            return false;
        }

        EarthlingEntity owner = resolveCandidateOwner(level, earthling, candidate);
        if (owner == null) return false;

        EarthlingInventory ownerInv = owner.getEarthlingInventory();
        ItemStack extractedTool = ItemStack.EMPTY;
        int sourceSlot = -1;
        if (candidate.fromInventory()) {
            EarthlingInventory.ExtractedSlotItem extractedSlotItem = ownerInv.extractMatchingFromInventorySlot(
                    s -> ItemStack.isSameItemSameComponents(s, candidate.sampleTool()));
            if (extractedSlotItem != null) {
                sourceSlot = extractedSlotItem.slot();
                extractedTool = extractedSlotItem.stack();
                owner.syncHeldTool();
            }
        } else {
            ServerLevel ownerChestLevel = owner.resolveLinkedChestLevel(level.getServer());
            BlockPos ownerChestPos = owner.getLinkedChestPos();
            extractedTool = ownerInv.extractOneFromChestPoolOnly(
                    s -> ItemStack.isSameItemSameComponents(s, candidate.sampleTool()),
                    ownerChestLevel, ownerChestPos);
        }
        if (extractedTool.isEmpty()) return false;

        int maxUnits = BlacksmithRepairPlanner.computeMaxRepairUnits(
                extractedTool.getMaxDamage(), extractedTool.getDamageValue());
        int step = BlacksmithRepairPlanner.computeRepairStep(extractedTool.getMaxDamage());
        int unitsUsed = 0;
        ItemStack lastRefundableMat = ItemStack.EMPTY;
        for (int u = 0; u < maxUnits && extractedTool.isDamaged(); u++) {
            ItemStack repairMat = consumeOneRepairMaterial(level, earthling, anvilPos, extractedTool);
            if (repairMat.isEmpty()) break;
            lastRefundableMat = repairMat;
            int heal = Math.min(extractedTool.getDamageValue(), step);
            extractedTool.setDamageValue(extractedTool.getDamageValue() - heal);
            unitsUsed++;
        }

        EarthlingEntity deliveryOwner = candidate.beneficiaryId() != null ? owner : null;
        if (unitsUsed <= 0) {
            deliverRepairedTool(level, earthling, anvilPos, extractedTool, deliveryOwner, candidate.fromInventory(), sourceSlot);
            return false;
        }
        if (StationCopperBoostService.tryConsumeBoostCharge(level, earthling, anvilPos)
                && !lastRefundableMat.isEmpty()
                && StationCopperBoostLogic.rollChance(StationCopperBoostLogic.BLACKSMITH_FLUX_REFUND_CHANCE, level.random.nextDouble())) {
            earthling.routeDropsToChestOrGround(level, anvilPos.above(), List.of(lastRefundableMat.copyWithCount(1)));
        }

        earthling.swing(InteractionHand.MAIN_HAND);
        level.playSound(null, anvilPos, SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 0.7f, 1.0f);
        level.sendParticles(ParticleTypes.CRIT, anvilPos.getX() + 0.5, anvilPos.getY() + 1.05, anvilPos.getZ() + 0.5,
                6, 0.15, 0.1, 0.15, 0.02);
        deliverRepairedTool(level, earthling, anvilPos, extractedTool, deliveryOwner, candidate.fromInventory(), sourceSlot);
        return true;
    }

    private static void deliverRepairedTool(
            ServerLevel level,
            EarthlingEntity blacksmith,
            BlockPos anvilPos,
            ItemStack tool,
            EarthlingEntity owner,
            boolean preferOwnerSlot,
            int sourceSlot
    ) {
        if (tool == null || tool.isEmpty()) return;
        if (owner != null && owner.isAlive()) {
            ItemStack remaining = owner.getEarthlingInventory().insertIntoSlotOrInventory(
                    preferOwnerSlot ? sourceSlot : -1, tool);
            if (remaining.isEmpty()) {
                owner.syncHeldTool();
                return;
            }
            ServerLevel ownerChestLevel = owner.resolveLinkedChestLevel(level.getServer());
            BlockPos ownerChestPos = owner.getLinkedChestPos();
            ServerLevel searchLevel = ownerChestLevel != null ? ownerChestLevel : level;
            List<ItemStack> toStore = List.of(remaining);
            BlockPos dest = EarthlingInventory.findAvailableDropChest(
                    searchLevel,
                    ownerChestPos,
                    owner.resolveCurrentWorkArea(level),
                    owner.getExtraCandidateChests(searchLevel),
                    toStore
            );
            if (dest != null && EarthlingInventory.insertDropsIntoChest(searchLevel, dest, toStore)) {
                return;
            }
            blacksmith.routeDropsToChestOrGround(level, anvilPos.above(), toStore);
            return;
        }
        blacksmith.routeDropsToChestOrGround(level, anvilPos.above(), List.of(tool));
    }

    private static boolean executeCraftAtTable(
            ServerLevel level,
            EarthlingEntity earthling,
            TaskSettings settings,
            BlacksmithTarget target
    ) {
        BlockPos tablePos = target.pos();
        if (!CraftingCookPlanner.isCraftingTableState(level.getBlockState(tablePos))) return false;
        if (!earthling.ensureStorageReadyForHarvest(settings)) return false;

        EarthlingInventory inv = earthling.getEarthlingInventory();
        ServerLevel chestLevel = earthling.resolveLinkedChestLevel(level.getServer());
        BlockPos chestPos = earthling.getLinkedChestPos();
        List<ItemStack> pool = inv.collectAvailableItemPool(chestLevel, chestPos, 64);
        if (pool.isEmpty()) return false;

        CraftPlan plan = findFirstNeededCraftPlan(level, earthling, pool);
        if (plan == null) return false;

        RecipeHolder<CraftingRecipe> holder = plan.recipe();
        NonNullList<Ingredient> ingredients = holder.value().getIngredients();
        List<ItemStack> extracted = new ArrayList<>();
        for (Ingredient ing : ingredients) {
            if (ing.isEmpty()) {
                extracted.add(ItemStack.EMPTY);
                continue;
            }
            ItemStack taken = inv.extractOne(ing::test, chestLevel, chestPos);
            if (taken.isEmpty()) {
                rollbackExtracted(earthling, level, tablePos, extracted);
                return false;
            }
            extracted.add(taken);
        }

        CraftingInput input = buildCraftingInput(holder.value(), extracted);
        if (!holder.value().matches(input, level)) {
            rollbackExtracted(earthling, level, tablePos, extracted);
            return false;
        }
        ItemStack result = holder.value().assemble(input, level.registryAccess());
        if (result.isEmpty()) {
            rollbackExtracted(earthling, level, tablePos, extracted);
            return false;
        }

        List<ItemStack> outputs = new ArrayList<>();
        outputs.add(result);
        NonNullList<ItemStack> remainders = holder.value().getRemainingItems(input);
        for (ItemStack rem : remainders) {
            if (!rem.isEmpty()) {
                outputs.add(rem);
            }
        }
        if (StationCopperBoostService.tryConsumeBoostCharge(level, earthling, tablePos)
                && StationCopperBoostLogic.rollChance(StationCopperBoostLogic.BLACKSMITH_FLUX_REFUND_CHANCE, level.random.nextDouble())) {
            for (ItemStack ingUsed : extracted) {
                if (!ingUsed.isEmpty()) {
                    outputs.add(ingUsed.copyWithCount(1));
                    break;
                }
            }
        }

        earthling.swing(InteractionHand.MAIN_HAND);
        level.playSound(null, tablePos, SoundEvents.VILLAGER_WORK_TOOLSMITH, SoundSource.BLOCKS, 0.7f, 1.0f);
        level.sendParticles(ParticleTypes.HAPPY_VILLAGER, tablePos.getX() + 0.5, tablePos.getY() + 1.05, tablePos.getZ() + 0.5,
                4, 0.2, 0.1, 0.2, 0.01);
        deliverGearToBeneficiaryOrForge(level, earthling, tablePos, outputs, plan.beneficiaryId());
        return true;
    }

    private static void deliverGearToBeneficiaryOrForge(
            ServerLevel level,
            EarthlingEntity blacksmith,
            BlockPos workPos,
            List<ItemStack> items,
            UUID beneficiaryId
    ) {
        if (items == null || items.isEmpty()) return;
        List<ItemStack> remaining = new ArrayList<>();
        for (ItemStack s : items) {
            if (!s.isEmpty()) remaining.add(s.copy());
        }
        if (remaining.isEmpty()) return;

        if (beneficiaryId != null) {
            Entity entity = level.getEntity(beneficiaryId);
            if (entity instanceof EarthlingEntity target && target.isAlive()) {
                ServerLevel targetChestLevel = target.resolveLinkedChestLevel(level.getServer());
                BlockPos targetChestPos = target.getLinkedChestPos();
                ServerLevel searchLevel = targetChestLevel != null ? targetChestLevel : level;
                BlockPos dest = EarthlingInventory.findAvailableDropChest(
                        searchLevel,
                        targetChestPos,
                        target.resolveCurrentWorkArea(level),
                        target.getExtraCandidateChests(searchLevel),
                        remaining
                );
                if (dest != null && EarthlingInventory.insertDropsIntoChest(searchLevel, dest, remaining)) {
                    return;
                }
                // Fallback to beneficiary's own inventory before dumping to Blacksmith chest
                List<ItemStack> leftovers = new ArrayList<>();
                for (ItemStack item : remaining) {
                    ItemStack rem = target.getEarthlingInventory().insertItem(item);
                    if (!rem.isEmpty()) {
                        leftovers.add(rem);
                    }
                }
                if (leftovers.isEmpty()) {
                    return;
                }
                remaining = leftovers;
            }
        }

        blacksmith.routeDropsToChestOrGround(level, workPos.above(), remaining);
    }

    private static void rollbackExtracted(EarthlingEntity earthling, ServerLevel level, BlockPos pos, List<ItemStack> extracted) {
        List<ItemStack> restore = new ArrayList<>();
        for (ItemStack s : extracted) {
            if (!s.isEmpty()) restore.add(s);
        }
        if (!restore.isEmpty()) {
            earthling.routeDropsToChestOrGround(level, pos.above(), restore);
        }
    }

    private record CraftPlan(
            UUID beneficiaryId,
            NeedKind needKind,
            RecipeHolder<CraftingRecipe> recipe
    ) {}

    private static CraftPlan findFirstNeededCraftPlan(
            ServerLevel level,
            EarthlingEntity blacksmith,
            List<ItemStack> availablePool
    ) {
        PlayerSettlement settlement = blacksmith.resolveOwnerSettlement(level);
        if (settlement == null) return null;
        BlacksmithMaterialFilter matFilter = blacksmith.getEffectiveBlacksmithMaterialFilter();

        for (EarthlingRecord rec : settlement.getEarthlings()) {
            if (rec == null || rec.getStatus() != EarthlingRecord.Status.ACTIVE || rec.getActiveEntityId() == null) {
                continue;
            }
            Entity ent = level.getEntity(rec.getActiveEntityId());
            if (!(ent instanceof EarthlingEntity target) || !target.isAlive()) continue;

            TaskSettings tSettings = target.getTaskSettings();
            WorkAreaType activeRole = target.getActiveWorkRole();
            boolean hasMineGate = !rec.getAssignedMineGateIds().isEmpty();
            boolean guardDuty = rec.getGuardDutyMode() != GuardDutyMode.NONE;
            List<NeedKind> needs = BlacksmithNeedPlanner.computeRoleNeeds(
                    activeRole,
                    tSettings.getMode(),
                    hasMineGate,
                    guardDuty,
                    tSettings.isPlaceTorches()
            );
            if (needs.isEmpty()) continue;

            EarthlingInventory targetInv = target.getEarthlingInventory();
            ServerLevel targetChestLevel = target.resolveLinkedChestLevel(level.getServer());
            BlockPos targetChestPos = target.getLinkedChestPos();
            List<ItemStack> targetPool = targetInv.collectAvailableItemPool(targetChestLevel, targetChestPos, 64);
            ToolSaverMode saverMode = tSettings.getToolSaverMode();

            for (NeedKind need : needs) {
                if (hasUsableNeedInPool(targetPool, need, saverMode)) {
                    continue;
                }
                if (!canBeneficiaryReceiveCraftedGear(level, target, need)) {
                    continue;
                }
                List<String> candidates = BlacksmithNeedPlanner.candidateOutputIdsFor(need, matFilter);
                for (String outputId : candidates) {
                    RecipeHolder<CraftingRecipe> recipe = findCraftableRecipeForOutput(level, outputId, availablePool);
                    if (recipe != null) {
                        return new CraftPlan(target.getUUID(), need, recipe);
                    }
                }
            }
        }
        return null;
    }

    private static boolean canBeneficiaryReceiveCraftedGear(
            ServerLevel level,
            EarthlingEntity target,
            NeedKind need
    ) {
        EarthlingInventory targetInv = target.getEarthlingInventory();
        for (int i = 0; i < EarthlingInventory.SLOT_COUNT; i++) {
            ItemStack s = targetInv.getHandler().getStackInSlot(i);
            if (s.isEmpty()) return true;
            if (need == NeedKind.TORCH && s.is(Items.TORCH) && s.getCount() + 4 <= s.getMaxStackSize()) {
                return true;
            }
        }
        ServerLevel targetChestLevel = target.resolveLinkedChestLevel(level.getServer());
        BlockPos targetChestPos = target.getLinkedChestPos();
        ServerLevel searchLevel = targetChestLevel != null ? targetChestLevel : level;
        return EarthlingInventory.findAvailableDropChest(
                searchLevel,
                targetChestPos,
                target.resolveCurrentWorkArea(level),
                target.getExtraCandidateChests(searchLevel),
                List.of()
        ) != null;
    }

    private static boolean hasUsableNeedInPool(List<ItemStack> pool, NeedKind need, ToolSaverMode saverMode) {
        if (need == NeedKind.TORCH) {
            int count = 0;
            for (ItemStack s : pool) {
                if (s.is(Items.TORCH) || s.is(Items.SOUL_TORCH)) {
                    count += s.getCount();
                    if (count >= 8) return true;
                }
            }
            return false;
        }
        for (ItemStack s : pool) {
            if (s.isEmpty() || ToolSaverMode.isProtected(s, saverMode)) continue;
            boolean match = switch (need) {
                case PICKAXE -> s.getItem() instanceof PickaxeItem;
                case AXE -> s.getItem() instanceof AxeItem;
                case HOE -> s.getItem() instanceof HoeItem;
                case SHEARS -> s.getItem() instanceof ShearsItem;
                case BUCKET -> s.getItem() instanceof BucketItem;
                case SWORD -> s.getItem() instanceof SwordItem;
                case BOW -> s.getItem() instanceof BowItem;
                case FISHING_ROD -> s.getItem() instanceof net.minecraft.world.item.FishingRodItem;
                case TORCH -> false;
            };
            if (match) return true;
        }
        return false;
    }

    private static RecipeHolder<CraftingRecipe> findCraftableRecipeForOutput(
            ServerLevel level,
            String outputId,
            List<ItemStack> availablePool
    ) {
        Map<String, List<RecipeHolder<CraftingRecipe>>> byOut = getCraftingRecipesByOutput(level);
        List<RecipeHolder<CraftingRecipe>> recipes = byOut.get(outputId);
        if (recipes == null || recipes.isEmpty()) return null;

        for (RecipeHolder<CraftingRecipe> holder : recipes) {
            List<ItemStack> matchedSlots = matchAllFromPool(availablePool, holder.value().getIngredients());
            if (matchedSlots == null) continue;
            CraftingInput testInput = buildCraftingInput(holder.value(), matchedSlots);
            if (holder.value().matches(testInput, level)) {
                return holder;
            }
        }
        return null;
    }

    private static Map<String, List<RecipeHolder<CraftingRecipe>>> getCraftingRecipesByOutput(ServerLevel level) {
        RecipeManager mgr = level.getRecipeManager();
        int totalCount = mgr.getRecipes().size();
        synchronized (CRAFTING_OUTPUT_CACHE) {
            CraftingOutputCache cached = CRAFTING_OUTPUT_CACHE.get(mgr);
            if (cached != null && cached.totalRecipeCount() == totalCount) {
                return cached.byOutputId();
            }
        }

        var registries = level.registryAccess();
        Map<String, List<RecipeHolder<CraftingRecipe>>> map = new HashMap<>();
        for (RecipeHolder<CraftingRecipe> holder : mgr.getAllRecipesFor(RecipeType.CRAFTING)) {
            CraftingRecipe recipe = holder.value();
            if (recipe.isSpecial()) continue;
            ItemStack result = recipe.getResultItem(registries);
            if (result.isEmpty()) continue;
            NonNullList<Ingredient> ings = recipe.getIngredients();
            if (ings.isEmpty() || ings.size() > 9) continue;
            ResourceLocation key = BuiltInRegistries.ITEM.getKey(result.getItem());
            if (key == null) continue;
            map.computeIfAbsent(key.toString().toLowerCase(Locale.ROOT), k -> new ArrayList<>()).add(holder);
        }

        Map<String, List<RecipeHolder<CraftingRecipe>>> immutable = new HashMap<>(map.size());
        for (Map.Entry<String, List<RecipeHolder<CraftingRecipe>>> e : map.entrySet()) {
            immutable.put(e.getKey(), List.copyOf(e.getValue()));
        }
        Map<String, List<RecipeHolder<CraftingRecipe>>> frozen = Collections.unmodifiableMap(immutable);
        synchronized (CRAFTING_OUTPUT_CACHE) {
            CRAFTING_OUTPUT_CACHE.put(mgr, new CraftingOutputCache(totalCount, frozen));
        }
        return frozen;
    }

    private record RepairCandidate(
            UUID beneficiaryId,
            boolean fromInventory,
            ItemStack sampleTool
    ) {}

    private static BlockPos resolveRepairAnvilPos(
            ServerLevel level,
            EarthlingEntity earthling,
            BlockPos origin,
            int radius,
            WorkArea activeArea,
            Predicate<BlockPos> skipPos
    ) {
        if (activeArea != null && activeArea.hasStationPos()) {
            BlockPos st = activeArea.getStationPos();
            if ((skipPos == null || !skipPos.test(st))
                    && level.isLoaded(st)
                    && isAnvilBlock(level.getBlockState(st))) {
                return st;
            }
        }
        return findNearestBlockMatching(level, earthling, origin, radius, BlacksmithController::isAnvilBlock, skipPos);
    }

    private static List<ItemStack> collectRepairMaterialPool(
            ServerLevel level,
            EarthlingEntity blacksmith,
            BlockPos anvilPos
    ) {
        EarthlingInventory inv = blacksmith.getEarthlingInventory();
        ServerLevel chestLevel = blacksmith.resolveLinkedChestLevel(level.getServer());
        BlockPos chestPos = blacksmith.getLinkedChestPos();
        List<ItemStack> pool = new ArrayList<>(inv.collectAvailableItemPool(chestLevel, chestPos, 64));

        if (anvilPos != null && level.isLoaded(anvilPos)
                && level.getBlockEntity(anvilPos) instanceof WorkStationBlockEntity stationBe
                && stationBe.getStationType() == WorkAreaType.BLACKSMITH) {
            ItemStackHandler buffer = stationBe.getBuffer();
            for (int i = 0; i < WorkStationBlockEntity.BUFFER_SLOTS; i++) {
                ItemStack s = buffer.getStackInSlot(i);
                if (!s.isEmpty()) {
                    pool.add(s.copy());
                }
            }
        }
        return pool;
    }

    private static ItemStack consumeOneRepairMaterial(
            ServerLevel level,
            EarthlingEntity blacksmith,
            BlockPos anvilPos,
            ItemStack tool
    ) {
        if (anvilPos != null && level.isLoaded(anvilPos)
                && level.getBlockEntity(anvilPos) instanceof WorkStationBlockEntity stationBe
                && stationBe.getStationType() == WorkAreaType.BLACKSMITH) {
            ItemStackHandler buffer = stationBe.getBuffer();
            for (int i = 0; i < WorkStationBlockEntity.BUFFER_SLOTS; i++) {
                ItemStack s = buffer.getStackInSlot(i);
                if (!s.isEmpty() && BlacksmithRepairPlanner.isValidRepairMaterial(tool, s)) {
                    ItemStack extracted = buffer.extractItem(i, 1, false);
                    if (!extracted.isEmpty()) return extracted;
                }
            }
        }
        EarthlingInventory inv = blacksmith.getEarthlingInventory();
        ServerLevel chestLevel = blacksmith.resolveLinkedChestLevel(level.getServer());
        BlockPos chestPos = blacksmith.getLinkedChestPos();
        return inv.extractOne(
                mat -> BlacksmithRepairPlanner.isValidRepairMaterial(tool, mat),
                chestLevel, chestPos
        );
    }

    private static EarthlingEntity resolveCandidateOwner(
            ServerLevel level,
            EarthlingEntity blacksmith,
            RepairCandidate candidate
    ) {
        if (candidate.beneficiaryId() == null || candidate.beneficiaryId().equals(blacksmith.getUUID())) {
            return blacksmith;
        }
        Entity ent = level.getEntity(candidate.beneficiaryId());
        return (ent instanceof EarthlingEntity target && target.isAlive()) ? target : null;
    }

    private static RepairCandidate findRepairCandidate(
            ServerLevel level,
            EarthlingEntity blacksmith,
            List<ItemStack> materialPool,
            BlacksmithMaterialFilter matFilter,
            UUID preferredBeneficiaryId
    ) {
        if (materialPool.isEmpty()) return null;
        BlacksmithMaterialFilter effective = matFilter != null ? matFilter : BlacksmithMaterialFilter.DEFAULT;
        if (effective.isEmpty()) return null;

        if (preferredBeneficiaryId != null) {
            Entity ent = level.getEntity(preferredBeneficiaryId);
            if (ent instanceof EarthlingEntity preferred && preferred.isAlive()) {
                RepairCandidate pref = findRepairCandidateOnEarthling(level, preferred, materialPool, effective);
                if (pref != null) return pref;
            }
        }

        PlayerSettlement settlement = blacksmith.resolveOwnerSettlement(level);
        List<EarthlingEntity> activeMembers = new ArrayList<>();
        if (settlement != null) {
            for (EarthlingRecord rec : settlement.getEarthlings()) {
                if (rec == null || rec.getStatus() != EarthlingRecord.Status.ACTIVE || rec.getActiveEntityId() == null) {
                    continue;
                }
                Entity ent = level.getEntity(rec.getActiveEntityId());
                if (ent instanceof EarthlingEntity member && member.isAlive()) {
                    activeMembers.add(member);
                }
            }
        }
        if (!activeMembers.contains(blacksmith)) {
            activeMembers.add(blacksmith);
        }

        // 1. Live tools inside active settlement Earthlings' 12-slot inventories
        for (EarthlingEntity member : activeMembers) {
            ItemStack tool = findFirstRepairableInInventory(member, materialPool, effective);
            if (!tool.isEmpty()) {
                return new RepairCandidate(member.getUUID(), true, tool);
            }
        }

        // 2. Tools in Blacksmith's own linked chest pool (returned to Blacksmith chest)
        EarthlingInventory smithInv = blacksmith.getEarthlingInventory();
        ServerLevel smithChestLevel = blacksmith.resolveLinkedChestLevel(level.getServer());
        BlockPos smithChestPos = blacksmith.getLinkedChestPos();
        List<ItemStack> smithChestPool = smithInv.collectChestPoolOnly(smithChestLevel, smithChestPos, 64);
        ItemStack smithChestTool = findFirstRepairableInPool(
                smithChestPool, effective, blacksmith.getTaskSettings().getToolSaverMode(), materialPool);
        if (!smithChestTool.isEmpty()) {
            return new RepairCandidate(null, false, smithChestTool);
        }

        // 3. Tools in other settlement Earthlings' linked chests
        for (EarthlingEntity member : activeMembers) {
            if (member == blacksmith) continue;
            EarthlingInventory memberInv = member.getEarthlingInventory();
            ServerLevel memberChestLevel = member.resolveLinkedChestLevel(level.getServer());
            BlockPos memberChestPos = member.getLinkedChestPos();
            List<ItemStack> memberChestPool = memberInv.collectChestPoolOnly(memberChestLevel, memberChestPos, 64);
            ItemStack tool = findFirstRepairableInPool(
                    memberChestPool, effective, member.getTaskSettings().getToolSaverMode(), materialPool);
            if (!tool.isEmpty()) {
                return new RepairCandidate(member.getUUID(), false, tool);
            }
        }
        return null;
    }

    private static RepairCandidate findRepairCandidateOnEarthling(
            ServerLevel level,
            EarthlingEntity member,
            List<ItemStack> materialPool,
            BlacksmithMaterialFilter matFilter
    ) {
        ItemStack invTool = findFirstRepairableInInventory(member, materialPool, matFilter);
        if (!invTool.isEmpty()) {
            return new RepairCandidate(member.getUUID(), true, invTool);
        }
        EarthlingInventory memberInv = member.getEarthlingInventory();
        ServerLevel memberChestLevel = member.resolveLinkedChestLevel(level.getServer());
        BlockPos memberChestPos = member.getLinkedChestPos();
        List<ItemStack> chestPool = memberInv.collectChestPoolOnly(memberChestLevel, memberChestPos, 64);
        ItemStack chestTool = findFirstRepairableInPool(
                chestPool, matFilter, member.getTaskSettings().getToolSaverMode(), materialPool);
        if (!chestTool.isEmpty()) {
            return new RepairCandidate(member.getUUID(), false, chestTool);
        }
        return null;
    }

    private static ItemStack findFirstRepairableInInventory(
            EarthlingEntity member,
            List<ItemStack> materialPool,
            BlacksmithMaterialFilter matFilter
    ) {
        ItemStackHandler handler = member.getEarthlingInventory().getHandler();
        ToolSaverMode saverMode = member.getTaskSettings().getToolSaverMode();
        for (int i = 0; i < EarthlingInventory.SLOT_COUNT; i++) {
            ItemStack tool = handler.getStackInSlot(i);
            if (isRepairableToolWithMaterials(tool, matFilter, saverMode, materialPool)) {
                return tool;
            }
        }
        return ItemStack.EMPTY;
    }

    private static ItemStack findFirstRepairableInPool(
            List<ItemStack> toolPool,
            BlacksmithMaterialFilter matFilter,
            ToolSaverMode saverMode,
            List<ItemStack> materialPool
    ) {
        for (ItemStack tool : toolPool) {
            if (isRepairableToolWithMaterials(tool, matFilter, saverMode, materialPool)) {
                return tool;
            }
        }
        return ItemStack.EMPTY;
    }

    private static boolean isRepairableToolWithMaterials(
            ItemStack tool,
            BlacksmithMaterialFilter matFilter,
            ToolSaverMode saverMode,
            List<ItemStack> materialPool
    ) {
        if (!BlacksmithRepairPlanner.needsRepair(tool, saverMode)) return false;
        if (!BlacksmithRepairPlanner.isTierAllowed(tool, matFilter)) return false;
        for (ItemStack mat : materialPool) {
            if (BlacksmithRepairPlanner.isValidRepairMaterial(tool, mat)) {
                return true;
            }
        }
        return false;
    }

    private static RecipeType<? extends AbstractCookingRecipe> resolveFurnaceRecipeType(AbstractFurnaceBlockEntity furnace) {
        if (furnace instanceof BlastFurnaceBlockEntity) return RecipeType.BLASTING;
        return RecipeType.SMELTING;
    }

    private static boolean canLoadFurnaceFromPool(
            ServerLevel level,
            AbstractFurnaceBlockEntity furnace,
            RecipeType<? extends AbstractCookingRecipe> rType,
            CookItemFilter smeltFilter,
            List<ItemStack> availablePool,
            Map<RecipeType<?>, Boolean> emptyInputCache
    ) {
        ItemStack inputSlot = furnace.getItem(0);
        if (inputSlot.isEmpty()) {
            Boolean cached = emptyInputCache.get(rType);
            if (cached == null) {
                boolean any = false;
                for (ItemStack stack : availablePool) {
                    if (hasValidNonFoodRecipe(level, rType, stack, smeltFilter)) {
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
                        && hasValidNonFoodRecipe(level, rType, stack, smeltFilter)) {
                    return true;
                }
            }
        }

        ItemStack fuelSlot = furnace.getItem(1);
        boolean fuelSlotUsable = fuelSlot.isEmpty() || (fuelSlot.getBurnTime(rType) > 0 && fuelSlot.getCount() < 4);
        boolean hasNonFoodInput = !inputSlot.isEmpty()
                && (furnace instanceof BlastFurnaceBlockEntity || !inputSlot.has(DataComponents.FOOD));
        if (hasNonFoodInput && fuelSlotUsable) {
            for (ItemStack stack : availablePool) {
                if (!fuelSlot.isEmpty() && !ItemStack.isSameItemSameComponents(fuelSlot, stack)) continue;
                if (CookingController.isSafeFuel(stack, rType)) {
                    return true;
                }
            }
        }
        return false;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static boolean hasValidNonFoodRecipe(
            ServerLevel level,
            RecipeType<? extends AbstractCookingRecipe> recipeType,
            ItemStack input,
            CookItemFilter smeltFilter
    ) {
        if (input == null || input.isEmpty()) return false;
        if (input.has(DataComponents.FOOD)) return false;

        RecipeManager mgr = level.getRecipeManager();
        Optional<RecipeHolder<AbstractCookingRecipe>> opt = mgr.getRecipeFor(
                (RecipeType) recipeType,
                new SingleRecipeInput(input.copyWithCount(1)),
                level
        );
        if (opt.isEmpty()) return false;
        ItemStack result = opt.get().value().getResultItem(level.registryAccess());
        if (result.isEmpty() || result.has(DataComponents.FOOD)) return false;

        ResourceLocation inKey = BuiltInRegistries.ITEM.getKey(input.getItem());
        ResourceLocation outKey = BuiltInRegistries.ITEM.getKey(result.getItem());
        String inId = inKey != null ? inKey.toString() : "";
        String outId = outKey != null ? outKey.toString() : "";

        Set<String> inTags = collectTagIds(input);
        Set<String> outTags = collectTagIds(result);
        return BlacksmithSmeltPlanner.shouldSmelt(smeltFilter, inId, outId, inTags, outTags, false, false);
    }

    private static Set<String> collectTagIds(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return Set.of();
        Set<String> tags = new HashSet<>();
        stack.getTags().forEach(tk -> tags.add(tk.location().toString()));
        return tags;
    }

    private static BlockPos findNearestBlockMatching(
            ServerLevel level,
            EarthlingEntity earthling,
            BlockPos origin,
            int radius,
            Predicate<BlockState> matcher,
            Predicate<BlockPos> skipPos
    ) {
        int minY = Math.max(level.getMinBuildHeight(), origin.getY() - 4);
        int maxY = Math.min(level.getMaxBuildHeight() - 1, origin.getY() + 4);
        if (minY > maxY) return null;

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

        BlockPos best = null;
        double bestDistSq = Double.MAX_VALUE;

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
                    if (section == null || section.hasOnlyAir() || !section.maybeHas(matcher)) {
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
                                if (!matcher.test(state)) continue;
                                BlockPos candidate = new BlockPos(wx, y, wz);
                                if (skipPos != null && skipPos.test(candidate)) continue;
                                double d = earthling.distanceToSqr(wx + 0.5, y + 0.5, wz + 0.5);
                                if (d < bestDistSq) {
                                    bestDistSq = d;
                                    best = candidate;
                                }
                            }
                        }
                    }
                }
            }
        }
        return best;
    }

    private static CraftingInput buildCraftingInput(CraftingRecipe recipe, List<ItemStack> slotStacks) {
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
            if (!s.isEmpty()) compact.add(s);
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

    private static List<ItemStack> matchAllFromPool(List<ItemStack> availablePool, NonNullList<Ingredient> ingredients) {
        List<ItemStack> simulated = new ArrayList<>(availablePool.size());
        for (ItemStack s : availablePool) {
            if (!s.isEmpty()) simulated.add(s.copy());
        }
        List<ItemStack> matchedSlots = new ArrayList<>(ingredients.size());
        for (Ingredient ing : ingredients) {
            if (ing.isEmpty()) {
                matchedSlots.add(ItemStack.EMPTY);
                continue;
            }
            ItemStack matched = ItemStack.EMPTY;
            for (ItemStack st : simulated) {
                if (!st.isEmpty() && ing.test(st)) {
                    matched = st.copyWithCount(1);
                    st.shrink(1);
                    break;
                }
            }
            if (matched.isEmpty()) return null;
            matchedSlots.add(matched);
        }
        return matchedSlots;
    }
}

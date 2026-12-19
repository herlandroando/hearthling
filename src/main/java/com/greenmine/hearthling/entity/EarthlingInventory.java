package com.greenmine.hearthling.entity;

import com.greenmine.hearthling.earthling.sim.CraftingCookPlanner;
import com.greenmine.hearthling.earthling.sim.ModdedCookCompatHelper;
import com.greenmine.hearthling.earthling.sim.StoragePlanner;
import com.greenmine.hearthling.earthling.task.CopperDrillLogic;
import com.greenmine.hearthling.settlement.StationCopperBoostLogic;
import com.greenmine.hearthling.earthling.task.DietMode;
import com.greenmine.hearthling.earthling.task.ToolSaverMode;
import com.greenmine.hearthling.item.BrightTorchItemHelper;
import com.greenmine.hearthling.registry.ModItems;
import com.greenmine.hearthling.settlement.ChunkBlockEntityScanner;
import com.greenmine.hearthling.settlement.WorkArea;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.TorchBlock;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.ChiseledBookShelfBlockEntity;
import net.minecraft.world.level.block.entity.CrafterBlockEntity;
import net.minecraft.world.level.block.entity.DecoratedPotBlockEntity;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.level.block.entity.DropperBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * 12-slot Tooling & Supplies inventory for an Earthling.
 * Harvested/mined items are routed directly to the Linked Chest rather than stored here.
 */
public final class EarthlingInventory {
    public static final int SLOT_COUNT = 12;
    private static final long CANDIDATE_CHEST_CACHE_TTL_TICKS = 40L;
    private static final TagKey<Block> COMMON_SHULKER_BOXES_TAG =
            BlockTags.create(ResourceLocation.fromNamespaceAndPath("c", "shulker_boxes"));
    private static final List<String> DISALLOWED_STORAGE_TOKENS = List.of(
            "cutting_board", "cuttingboard", "crafting", "crafter",
            "workbench", "worktable", "cooking_pot", "copper_pot",
            "skillet", "stove", "furnace", "smelter", "kiln",
            "anvil", "millstone", "basin", "depot", "chute",
            "hopper", "pedestal", "platter", "plate", "tray"
    );

    private final ItemStackHandler handler;
    private int activeToolSlot = -1;
    private Runnable onChangeCallback;
    private Supplier<List<BlockPos>> extraStorageChestsSupplier;
    private ServerLevel cachedChestPoolLevel;
    private BlockPos cachedChestPoolPrimary;
    private long cachedChestPoolTick = Long.MIN_VALUE;
    private List<BlockPos> cachedChestPool = List.of();

    public EarthlingInventory() {
        this.handler = new ItemStackHandler(SLOT_COUNT) {
            @Override
            protected void onContentsChanged(int slot) {
                if (onChangeCallback != null) {
                    onChangeCallback.run();
                }
            }
        };
    }

    public void setOnChangeCallback(Runnable callback) {
        this.onChangeCallback = callback;
    }

    public void setExtraStorageChestsSupplier(Supplier<List<BlockPos>> supplier) {
        this.extraStorageChestsSupplier = supplier;
        invalidateChestPoolCache();
    }

    public void invalidateChestPoolCache() {
        this.cachedChestPoolLevel = null;
        this.cachedChestPoolPrimary = null;
        this.cachedChestPoolTick = Long.MIN_VALUE;
        this.cachedChestPool = List.of();
    }

    public ItemStackHandler getHandler() {
        return handler;
    }

    public int getActiveToolSlot() {
        return activeToolSlot;
    }

    public boolean hasItem(Item item) {
        if (item == null) return false;
        for (int i = 0; i < SLOT_COUNT; i++) {
            ItemStack stack = handler.getStackInSlot(i);
            if (!stack.isEmpty() && stack.is(item)) {
                return true;
            }
        }
        return false;
    }

    public void setActiveToolSlot(int slot) {
        this.activeToolSlot = (slot >= 0 && slot < SLOT_COUNT) ? slot : -1;
    }

    public ItemStack getActiveTool() {
        if (activeToolSlot >= 0 && activeToolSlot < SLOT_COUNT) {
            ItemStack current = handler.getStackInSlot(activeToolSlot);
            if (!current.isEmpty()) {
                return current;
            }
        }
        // Fallback: auto-display the first mining/chopping/digging tool when idle
        for (int i = 0; i < SLOT_COUNT; i++) {
            ItemStack s = handler.getStackInSlot(i);
            if (!s.isEmpty() && (s.getItem() instanceof net.minecraft.world.item.TieredItem || s.getDestroySpeed(net.minecraft.world.level.block.Blocks.STONE.defaultBlockState()) > 1.0f)) {
                activeToolSlot = i;
                return s;
            }
        }
        return ItemStack.EMPTY;
    }

    /**
     * Selects the fastest valid tool from the 12 tooling slots for breaking {@code state}.
     * Returns true if the Earthling can harvest this block (either with a matching tool or if no tool is required),
     * or false if a tool is required for drops and none is available.
     */
    public boolean ensureBestToolFor(BlockState state) {
        return ensureBestToolFor(state, ToolSaverMode.OFF, null, null);
    }

    /**
     * Selects the fastest valid non-protected tool from the 12 tooling slots for breaking {@code state},
     * or auto-pulls a replacement from the Linked Chest if needed (swapping out protected 1-durability tools if full).
     */
    public boolean ensureBestToolFor(BlockState state, ToolSaverMode saverMode, ServerLevel chestLevel, BlockPos chestPos) {
        boolean requiresTool = state.requiresCorrectToolForDrops()
                || state.is(BlockTags.MINEABLE_WITH_PICKAXE);

        int bestSlot = findBestToolSlotInternal(state, saverMode);
        if (bestSlot >= 0) {
            this.activeToolSlot = bestSlot;
            return true;
        }

        // Try auto-pulling a fresh usable tool from the Linked Chest (or multi-chest pool)
        if (chestLevel != null && chestPos != null) {
            ItemStack pulled = extractBestToolFromChestPool(chestLevel, chestPos, state, saverMode);
            if (!pulled.isEmpty()) {
                int placedSlot = insertPulledToolOrSwapProtected(pulled, saverMode, chestLevel, chestPos);
                if (placedSlot >= 0) {
                    this.activeToolSlot = placedSlot;
                    return true;
                }
                // Could not store in internal slots; return to chest
                insertDropsIntoChest(chestLevel, chestPos, List.of(pulled));
            }
        }

        // If block strictly requires a tool (stone/ores/deepslate/wood etc.), pause when missing tool
        if (requiresTool) {
            this.activeToolSlot = -1;
            return false;
        }

        // Soft blocks like dirt/sand/leaves can still be dug by hand or with any held shovel if present
        return true;
    }

    private int findBestToolSlotInternal(BlockState state, ToolSaverMode saverMode) {
        int bestSlot = -1;
        float bestSpeed = 1.0f;
        for (int i = 0; i < SLOT_COUNT; i++) {
            ItemStack stack = handler.getStackInSlot(i);
            if (stack.isEmpty() || ToolSaverMode.isProtected(stack, saverMode)) continue;

            float speed = stack.getDestroySpeed(state);
            boolean correct = stack.isCorrectToolForDrops(state);
            if (correct || speed > 1.0f) {
                float score = speed + (correct ? 100.0f : 0.0f);
                if (score > bestSpeed) {
                    bestSpeed = score;
                    bestSlot = i;
                }
            }
        }
        return bestSlot;
    }

    /**
     * Non-mutating check mirroring {@link #ensureToolMatching} to verify a matching usable tool exists
     * locally or can be pulled from the Linked Chest into a free/swappable slot.
     */
    public boolean canEnsureToolMatching(Predicate<ItemStack> matcher, ToolSaverMode saverMode, ServerLevel chestLevel, BlockPos chestPos) {
        for (int i = 0; i < SLOT_COUNT; i++) {
            ItemStack stack = handler.getStackInSlot(i);
            if (!stack.isEmpty() && matcher.test(stack) && !ToolSaverMode.isProtected(stack, saverMode)) {
                return true;
            }
        }
        if (chestLevel == null || chestPos == null) {
            return false;
        }
        boolean hasSlotSpace = false;
        for (int i = 0; i < SLOT_COUNT; i++) {
            ItemStack existing = handler.getStackInSlot(i);
            if (existing.isEmpty()
                    || (ToolSaverMode.isProtected(existing, saverMode) && canChestAccept(chestLevel, chestPos, List.of(existing)))) {
                hasSlotSpace = true;
                break;
            }
        }
        if (!hasSlotSpace) {
            return false;
        }
        return hasMatchingInChestPool(chestLevel, chestPos,
                s -> matcher.test(s) && !ToolSaverMode.isProtected(s, saverMode));
    }

    /**
     * Ensures a usable (non-protected) tool matching {@code matcher} is in the 12 slots,
     * auto-pulling from the Linked Chest if necessary. Returns the slot index, or -1 if unavailable.
     */
    public int ensureToolMatching(Predicate<ItemStack> matcher, ToolSaverMode saverMode, ServerLevel chestLevel, BlockPos chestPos) {
        for (int i = 0; i < SLOT_COUNT; i++) {
            ItemStack stack = handler.getStackInSlot(i);
            if (!stack.isEmpty() && matcher.test(stack) && !ToolSaverMode.isProtected(stack, saverMode)) {
                return i;
            }
        }
        if (chestLevel != null && chestPos != null) {
            ItemStack pulled = extractOneFromChestPool(chestLevel, chestPos,
                    s -> matcher.test(s) && !ToolSaverMode.isProtected(s, saverMode));
            if (!pulled.isEmpty()) {
                int placed = insertPulledToolOrSwapProtected(pulled, saverMode, chestLevel, chestPos);
                if (placed >= 0) {
                    return placed;
                }
                insertDropsIntoChest(chestLevel, chestPos, List.of(pulled));
            }
        }
        return -1;
    }

    /**
     * Ensures at least one arrow stack exists in internal slots, pulling a stack from Linked Chest if empty.
     */
    public int ensureArrowsAvailable(ServerLevel chestLevel, BlockPos chestPos) {
        int existing = findSlot(s -> s.getItem() instanceof ArrowItem);
        if (existing >= 0) return existing;
        if (chestLevel == null || chestPos == null) return -1;

        ItemStack pulled = extractStackFromChestPool(chestLevel, chestPos, s -> s.getItem() instanceof ArrowItem, 64);
        if (pulled.isEmpty()) return -1;
        ItemStack rem = insertItem(pulled);
        if (!rem.isEmpty()) {
            insertDropsIntoChest(chestLevel, chestPos, List.of(rem));
        }
        return findSlot(s -> s.getItem() instanceof ArrowItem);
    }

    private int insertPulledToolOrSwapProtected(ItemStack pulled, ToolSaverMode saverMode, ServerLevel chestLevel, BlockPos chestPos) {
        for (int i = 0; i < SLOT_COUNT; i++) {
            if (handler.getStackInSlot(i).isEmpty()) {
                handler.setStackInSlot(i, pulled);
                return i;
            }
        }
        // If all 12 slots are full, swap a saved 1-durability tool back into the Linked Chest
        for (int i = 0; i < SLOT_COUNT; i++) {
            ItemStack existing = handler.getStackInSlot(i);
            if (ToolSaverMode.isProtected(existing, saverMode) && canChestAccept(chestLevel, chestPos, List.of(existing))) {
                if (insertDropsIntoChest(chestLevel, chestPos, List.of(existing.copy()))) {
                    handler.setStackInSlot(i, pulled);
                    return i;
                }
            }
        }
        return -1;
    }

    /**
     * Finds and consumes 1 edible item from the 12 tooling slots, respecting {@code dietMode}.
     */
    public FoodConsumedResult tryConsumeFood() {
        return tryConsumeFood((Level) null, DietMode.ANY_FOOD);
    }

    public FoodConsumedResult tryConsumeFood(Level level, DietMode dietMode) {
        int bestSlot = findBestFoodSlot(level, dietMode);
        if (bestSlot >= 0) {
            ItemStack stack = handler.getStackInSlot(bestSlot);
            FoodConsumedResult result = buildConsumedResult(stack, stack.copyWithCount(1), false);
            if (result.consumed()) {
                stack.shrink(1);
                handler.setStackInSlot(bestSlot, stack.isEmpty() ? ItemStack.EMPTY : stack);
                return result;
            }
        }
        boolean blocked = hasBlockedFood(level, dietMode);
        return new FoodConsumedResult(false, 0.0f, 0.0f, ItemStack.EMPTY, false, blocked);
    }

    public FoodConsumedResult tryConsumeFood(ServerLevel chestLevel, BlockPos chestPos) {
        return tryConsumeFood(chestLevel, chestLevel, chestPos, DietMode.ANY_FOOD);
    }

    public FoodConsumedResult tryConsumeFood(
            ServerLevel earthlingLevel,
            ServerLevel chestLevel,
            BlockPos chestPos,
            DietMode dietMode
    ) {
        Level evalLevel = earthlingLevel != null ? earthlingLevel : chestLevel;
        FoodConsumedResult local = tryConsumeFood(evalLevel, dietMode);
        if (local.consumed()) {
            return local;
        }
        DietMode effectiveMode = dietMode == null ? DietMode.COOKED_ONLY : dietMode;
        // Single-pass chest-pool scan: find best-priority allowed food while tracking any diet-blocked food
        return tryConsumeFoodFromChestPool(evalLevel, chestLevel, chestPos, effectiveMode, local.blockedByDiet());
    }

    private FoodConsumedResult tryConsumeFoodFromChestPool(
            Level evalLevel,
            ServerLevel chestLevel,
            BlockPos primaryChestPos,
            DietMode effectiveMode,
            boolean localBlocked
    ) {
        BlockPos bestChest = null;
        int bestSlot = -1;
        int bestPriority = Integer.MAX_VALUE;
        boolean chestBlocked = false;

        for (BlockPos chestPos : resolveCandidateChests(chestLevel, primaryChestPos)) {
            if (!chestLevel.isLoaded(chestPos)) continue;
            BlockEntity be = chestLevel.getBlockEntity(chestPos);
            if (be == null) continue;

            Container container = resolveChestContainer(chestLevel, chestPos, be);
            if (container != null) {
                for (int i = 0; i < container.getContainerSize(); i++) {
                    ItemStack stack = container.getItem(i);
                    if (stack.isEmpty() || !stack.has(DataComponents.FOOD)) continue;
                    int p = EarthlingDietHelper.priorityFor(effectiveMode, EarthlingDietHelper.classify(evalLevel, stack));
                    if (p < 0) {
                        chestBlocked = true;
                        continue;
                    }
                    if (p < bestPriority) {
                        bestPriority = p;
                        bestChest = chestPos;
                        bestSlot = i;
                        if (bestPriority == 0) break;
                    }
                }
            } else {
                IItemHandler itemHandler = chestLevel.getCapability(Capabilities.ItemHandler.BLOCK, chestPos, null);
                if (itemHandler != null) {
                    for (int i = 0; i < itemHandler.getSlots(); i++) {
                        ItemStack stack = itemHandler.getStackInSlot(i);
                        if (stack.isEmpty() || !stack.has(DataComponents.FOOD)) continue;
                        int p = EarthlingDietHelper.priorityFor(effectiveMode, EarthlingDietHelper.classify(evalLevel, stack));
                        if (p < 0) {
                            chestBlocked = true;
                            continue;
                        }
                        if (p < bestPriority) {
                            bestPriority = p;
                            bestChest = chestPos;
                            bestSlot = i;
                            if (bestPriority == 0) break;
                        }
                    }
                }
            }
            if (bestPriority == 0) break;
        }

        if (bestChest != null && bestSlot >= 0) {
            ItemStack extracted = extractOneFromChestSlot(chestLevel, bestChest, bestSlot);
            if (!extracted.isEmpty()) {
                return buildConsumedResult(extracted, extracted.copyWithCount(1), false);
            }
        }
        return new FoodConsumedResult(false, 0.0f, 0.0f, ItemStack.EMPTY, false, localBlocked || chestBlocked);
    }

    private static ItemStack extractOneFromChestSlot(ServerLevel chestLevel, BlockPos chestPos, int slot) {
        if (chestLevel == null || chestPos == null || !chestLevel.isLoaded(chestPos)) return ItemStack.EMPTY;
        BlockEntity be = chestLevel.getBlockEntity(chestPos);
        if (be == null) return ItemStack.EMPTY;
        Container container = resolveChestContainer(chestLevel, chestPos, be);
        if (container != null) {
            if (slot >= 0 && slot < container.getContainerSize() && !container.getItem(slot).isEmpty()) {
                ItemStack extracted = container.removeItem(slot, 1);
                if (!extracted.isEmpty()) {
                    container.setChanged();
                    be.setChanged();
                    return extracted;
                }
            }
            return ItemStack.EMPTY;
        }
        IItemHandler itemHandler = chestLevel.getCapability(Capabilities.ItemHandler.BLOCK, chestPos, null);
        if (itemHandler != null && slot >= 0 && slot < itemHandler.getSlots()) {
            ItemStack extracted = itemHandler.extractItem(slot, 1, false);
            if (!extracted.isEmpty()) {
                be.setChanged();
                return extracted;
            }
        }
        return ItemStack.EMPTY;
    }

    /**
     * Returns the best tooling slot index matching {@code dietMode}, or -1 if none qualifies.
     */
    public int findBestFoodSlot(Level level, DietMode dietMode) {
        DietMode effectiveMode = dietMode == null ? DietMode.COOKED_ONLY : dietMode;
        int bestSlot = -1;
        int bestPriority = Integer.MAX_VALUE;
        for (int i = 0; i < SLOT_COUNT; i++) {
            ItemStack stack = handler.getStackInSlot(i);
            if (stack.isEmpty() || !stack.has(DataComponents.FOOD)) continue;
            int priority = EarthlingDietHelper.priorityFor(effectiveMode, EarthlingDietHelper.classify(level, stack));
            if (priority >= 0 && priority < bestPriority) {
                bestPriority = priority;
                bestSlot = i;
                if (bestPriority == 0) break;
            }
        }
        return bestSlot;
    }

    /**
     * Returns true if any tooling slot holds a food item rejected by {@code dietMode}.
     */
    public boolean hasBlockedFood(Level level, DietMode dietMode) {
        DietMode effectiveMode = dietMode == null ? DietMode.COOKED_ONLY : dietMode;
        for (int i = 0; i < SLOT_COUNT; i++) {
            ItemStack stack = handler.getStackInSlot(i);
            if (!stack.isEmpty() && stack.has(DataComponents.FOOD)
                    && !EarthlingDietHelper.isFoodAllowed(level, stack, effectiveMode)) {
                return true;
            }
        }
        return false;
    }

    private static FoodConsumedResult buildConsumedResult(ItemStack source, ItemStack consumedCopy, boolean blocked) {
        FoodProperties props = source.get(DataComponents.FOOD);
        if (props == null) {
            return new FoodConsumedResult(false, 0.0f, 0.0f, ItemStack.EMPTY, false, blocked);
        }
        float satMod = props.saturation() / Math.max(1.0F, props.nutrition() * 2.0F);
        int beneficialCount = EarthlingDietHelper.countBeneficialEffects(props);
        boolean allowOvercharge = !EarthlingDietHelper.isHarmfulFood(props) && beneficialCount > 0;
        float moodGain = EarthlingMood.computeFoodMoodGain(props.nutrition(), satMod, beneficialCount);
        float heal = Math.max(1.0f, props.nutrition() * 0.5f);
        return new FoodConsumedResult(true, moodGain, heal, consumedCopy, allowOvercharge, false);
    }

    public record FoodConsumedResult(
            boolean consumed,
            float moodGain,
            float healAmount,
            ItemStack consumedStack,
            boolean allowsOvercharge,
            boolean blockedByDiet
    ) {
        public FoodConsumedResult(boolean consumed, float moodGain, float healAmount) {
            this(consumed, moodGain, healAmount, ItemStack.EMPTY, false, false);
        }

        public FoodConsumedResult(boolean consumed, float moodGain, float healAmount, ItemStack consumedStack) {
            this(consumed, moodGain, healAmount, consumedStack, false, false);
        }
    }

    private static boolean isTorchStack(ItemStack stack) {
        if (stack.isEmpty()) return false;
        return stack.is(Items.TORCH) || stack.is(Items.SOUL_TORCH)
                || (stack.getItem() instanceof BlockItem bi && bi.getBlock() instanceof TorchBlock);
    }

    /**
     * Consumes 1 torch from the 12 tooling slots if available.
     */
    public ItemStack consumeTorch() {
        for (int i = 0; i < SLOT_COUNT; i++) {
            ItemStack stack = handler.getStackInSlot(i);
            if (isTorchStack(stack)) {
                ItemStack single = stack.copyWithCount(1);
                stack.shrink(1);
                handler.setStackInSlot(i, stack.isEmpty() ? ItemStack.EMPTY : stack);
                return single;
            }
        }
        return ItemStack.EMPTY;
    }

    public ItemStack consumeTorch(ServerLevel chestLevel, BlockPos chestPos) {
        ItemStack local = consumeTorch();
        if (!local.isEmpty()) {
            return local;
        }
        return extractOneFromChestPool(chestLevel, chestPos, EarthlingInventory::isTorchStack);
    }

    public boolean hasLitBrightTorch() {
        for (int i = 0; i < SLOT_COUNT; i++) {
            ItemStack s = handler.getStackInSlot(i);
            if (s.is(ModItems.BRIGHT_TORCH.get()) && BrightTorchItemHelper.getFuel(s) > 0) {
                return true;
            }
        }
        return false;
    }

    public boolean ensureLitBrightTorch(ServerLevel chestLevel, BlockPos chestPos) {
        if (hasLitBrightTorch()) {
            return true;
        }
        // Recharge an extinguished Bright Torch in inventory using Coal/Charcoal
        for (int i = 0; i < SLOT_COUNT; i++) {
            ItemStack s = handler.getStackInSlot(i);
            if (!s.is(ModItems.BRIGHT_TORCH.get()) || BrightTorchItemHelper.getFuel(s) > 0) continue;
            ItemStack coal = extractOne(BrightTorchItemHelper::isCoalFuel, chestLevel, chestPos);
            if (coal.isEmpty()) break;
            if (s.getCount() > 1) {
                ItemStack relit = s.split(1);
                BrightTorchItemHelper.setFuel(relit, 20);
                handler.setStackInSlot(i, s);
                insertItem(relit);
            } else {
                BrightTorchItemHelper.setFuel(s, 20);
                handler.setStackInSlot(i, s);
            }
            return true;
        }
        // Pull a lit Bright Torch from Linked Chest if inventory has space
        if (chestLevel != null && chestPos != null) {
            ItemStack probe = new ItemStack(ModItems.BRIGHT_TORCH.get(), 1);
            if (ItemHandlerHelper.insertItemStacked(handler, probe, true).isEmpty()) {
                ItemStack pulled = extractOneFromChestPool(chestLevel, chestPos,
                        s -> s.is(ModItems.BRIGHT_TORCH.get()) && BrightTorchItemHelper.getFuel(s) > 0);
                if (!pulled.isEmpty()) {
                    insertItem(pulled);
                    return hasLitBrightTorch();
                }
            }
        }
        return false;
    }

    public int consumeCopperDrillFuel(ServerLevel chestLevel, BlockPos chestPos) {
        ItemStack ingot = extractOne(
                s -> CopperDrillLogic.classifyFuel(s) == CopperDrillLogic.DrillFuelKind.COPPER_INGOT,
                chestLevel, chestPos);
        if (!ingot.isEmpty()) {
            return CopperDrillLogic.INGOT_CHARGE;
        }
        ItemStack block = extractOne(
                s -> CopperDrillLogic.classifyFuel(s) == CopperDrillLogic.DrillFuelKind.COPPER_BLOCK,
                chestLevel, chestPos);
        if (!block.isEmpty()) {
            return CopperDrillLogic.BLOCK_CHARGE;
        }
        return 0;
    }

    /**
     * Finds and consumes 1 block item matching the predicate from the 12 tooling slots.
     */
    public Block consumeBlockForPlacement(Predicate<Block> filter) {
        for (int i = 0; i < SLOT_COUNT; i++) {
            ItemStack stack = handler.getStackInSlot(i);
            if (stack.isEmpty() || !(stack.getItem() instanceof BlockItem blockItem)) continue;
            Block block = blockItem.getBlock();
            if (block == Blocks.AIR) continue;
            if (filter.test(block)) {
                stack.shrink(1);
                handler.setStackInSlot(i, stack.isEmpty() ? ItemStack.EMPTY : stack);
                return block;
            }
        }
        return null;
    }

    public Block consumeBlockForPlacement(Predicate<Block> filter, ServerLevel chestLevel, BlockPos chestPos) {
        Block local = consumeBlockForPlacement(filter);
        if (local != null) {
            return local;
        }
        ItemStack fromChest = extractOneFromChestPool(chestLevel, chestPos,
                stack -> stack.getItem() instanceof BlockItem bi && bi.getBlock() != Blocks.AIR && filter.test(bi.getBlock()));
        if (!fromChest.isEmpty() && fromChest.getItem() instanceof BlockItem bi) {
            return bi.getBlock();
        }
        return null;
    }

    public static boolean isSafeFillerBlock(Block b) {
        if (b == null || b == Blocks.AIR) return false;
        if (b instanceof TorchBlock || b instanceof StairBlock || b instanceof EntityBlock || b instanceof FallingBlock) {
            return false;
        }
        BlockState def = b.defaultBlockState();
        if (def.is(Tags.Blocks.ORES) || def.is(Tags.Blocks.STORAGE_BLOCKS)) {
            return false;
        }
        return def.blocksMotion() && def.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
    }

    public static boolean isPreferredFillerBlock(Block b) {
        return b == Blocks.COBBLESTONE
                || b == Blocks.COBBLED_DEEPSLATE
                || b == Blocks.DIRT
                || b == Blocks.COARSE_DIRT
                || b == Blocks.STONE
                || b == Blocks.DEEPSLATE
                || b == Blocks.NETHERRACK
                || b == Blocks.TUFF
                || b == Blocks.ANDESITE
                || b == Blocks.DIORITE
                || b == Blocks.GRANITE
                || b == Blocks.SANDSTONE
                || b == Blocks.RED_SANDSTONE
                || b == Blocks.BASALT
                || b == Blocks.BLACKSTONE;
    }

    public Block consumeFillerBlock() {
        Block preferred = consumeBlockForPlacement(b -> isPreferredFillerBlock(b) && isSafeFillerBlock(b));
        if (preferred != null) return preferred;
        return consumeBlockForPlacement(EarthlingInventory::isSafeFillerBlock);
    }

    public Block consumeFillerBlock(ServerLevel chestLevel, BlockPos chestPos) {
        Block local = consumeFillerBlock();
        if (local != null) {
            return local;
        }
        ItemStack preferred = extractOneFromChestPool(chestLevel, chestPos,
                stack -> stack.getItem() instanceof BlockItem bi && isPreferredFillerBlock(bi.getBlock()) && isSafeFillerBlock(bi.getBlock()));
        if (!preferred.isEmpty() && preferred.getItem() instanceof BlockItem bi) {
            return bi.getBlock();
        }
        ItemStack fallback = extractOneFromChestPool(chestLevel, chestPos,
                stack -> stack.getItem() instanceof BlockItem bi && isSafeFillerBlock(bi.getBlock()));
        if (!fallback.isEmpty() && fallback.getItem() instanceof BlockItem bi) {
            return bi.getBlock();
        }
        return null;
    }

    public Block consumeStairBlock() {
        return consumeBlockForPlacement(b -> b instanceof StairBlock);
    }

    public Block consumeStairBlock(ServerLevel chestLevel, BlockPos chestPos) {
        return consumeBlockForPlacement(b -> b instanceof StairBlock, chestLevel, chestPos);
    }

    public boolean hasStairAvailable(ServerLevel chestLevel, BlockPos chestPos) {
        for (int i = 0; i < SLOT_COUNT; i++) {
            ItemStack s = handler.getStackInSlot(i);
            if (!s.isEmpty() && s.getItem() instanceof BlockItem bi && bi.getBlock() instanceof StairBlock) {
                return true;
            }
        }
        return hasMatchingInChestPool(chestLevel, chestPos,
                s -> s.getItem() instanceof BlockItem bi && bi.getBlock() instanceof StairBlock);
    }

    public int findSlot(Predicate<ItemStack> matcher) {
        for (int i = 0; i < SLOT_COUNT; i++) {
            ItemStack stack = handler.getStackInSlot(i);
            if (!stack.isEmpty() && matcher.test(stack)) {
                return i;
            }
        }
        return -1;
    }

    public boolean hasMatching(Predicate<ItemStack> matcher, ServerLevel chestLevel, BlockPos chestPos) {
        if (findSlot(matcher) >= 0) {
            return true;
        }
        return hasMatchingInChestPool(chestLevel, chestPos, matcher);
    }

    public List<ItemStack> collectMatchingSamples(Predicate<ItemStack> matcher, ServerLevel chestLevel, BlockPos chestPos, int maxSamples) {
        List<ItemStack> samples = new ArrayList<>();
        java.util.Set<net.minecraft.world.item.Item> seenItems = new java.util.HashSet<>();
        for (int i = 0; i < SLOT_COUNT && samples.size() < maxSamples; i++) {
            ItemStack stack = handler.getStackInSlot(i);
            if (!stack.isEmpty() && matcher.test(stack) && seenItems.add(stack.getItem())) {
                samples.add(stack.copyWithCount(1));
            }
        }
        if (samples.size() < maxSamples) {
            for (BlockPos pos : resolveCandidateChests(chestLevel, chestPos)) {
                collectMatchingSamplesInChest(chestLevel, pos, matcher, seenItems, samples, maxSamples);
                if (samples.size() >= maxSamples) break;
            }
        }
        return samples;
    }

    /** Result of extracting a single item directly from one of the 12 internal tooling slots. */
    public record ExtractedSlotItem(int slot, ItemStack stack) {}

    public ExtractedSlotItem extractMatchingFromInventorySlot(Predicate<ItemStack> matcher) {
        if (matcher == null) return null;
        for (int i = 0; i < SLOT_COUNT; i++) {
            ItemStack stack = handler.getStackInSlot(i);
            if (!stack.isEmpty() && matcher.test(stack)) {
                ItemStack single = stack.copyWithCount(1);
                stack.shrink(1);
                handler.setStackInSlot(i, stack.isEmpty() ? ItemStack.EMPTY : stack);
                return new ExtractedSlotItem(i, single);
            }
        }
        return null;
    }

    public ItemStack extractOneFromChestPoolOnly(Predicate<ItemStack> matcher, ServerLevel chestLevel, BlockPos chestPos) {
        if (matcher == null) return ItemStack.EMPTY;
        return extractOneFromChestPool(chestLevel, chestPos, matcher);
    }

    public ItemStack extractOne(Predicate<ItemStack> matcher, ServerLevel chestLevel, BlockPos chestPos) {
        ExtractedSlotItem fromInv = extractMatchingFromInventorySlot(matcher);
        if (fromInv != null) {
            return fromInv.stack();
        }
        return extractOneFromChestPool(chestLevel, chestPos, matcher);
    }

    public ItemStack insertItem(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return ItemStack.EMPTY;
        return ItemHandlerHelper.insertItemStacked(handler, stack.copy(), false);
    }

    /**
     * Restores {@code stack} directly into {@code preferredSlot} if empty, otherwise inserts into any available slot.
     * Returns any leftover stack that did not fit.
     */
    public ItemStack insertIntoSlotOrInventory(int preferredSlot, ItemStack stack) {
        if (stack == null || stack.isEmpty()) return ItemStack.EMPTY;
        if (preferredSlot >= 0 && preferredSlot < SLOT_COUNT && handler.getStackInSlot(preferredSlot).isEmpty()) {
            handler.setStackInSlot(preferredSlot, stack.copy());
            return ItemStack.EMPTY;
        }
        return insertItem(stack);
    }

    public void damageToolInSlot(int slot, int amount, LivingEntity user) {
        damageToolInSlot(slot, amount, user, ToolSaverMode.OFF);
    }

    public void damageToolInSlot(int slot, int amount, LivingEntity user, ToolSaverMode saverMode) {
        if (slot < 0 || slot >= SLOT_COUNT || amount <= 0) return;
        if (user instanceof EarthlingEntity earthling
                && earthling.hasActiveStationCopperBoost()
                && StationCopperBoostLogic.shouldPreserveDurability(earthling.level().random.nextDouble())) {
            return;
        }
        ItemStack stack = handler.getStackInSlot(slot);
        if (stack.isEmpty() || !stack.isDamageableItem()) return;
        damageStackSafely(stack, amount, user, saverMode);
        handler.setStackInSlot(slot, stack.isEmpty() ? ItemStack.EMPTY : stack);
    }

    public static void damageStackSafely(ItemStack stack, int amount, LivingEntity user, ToolSaverMode saverMode) {
        if (stack == null || stack.isEmpty() || !stack.isDamageableItem() || amount <= 0) return;
        if (ToolSaverMode.qualifiesForMode(stack, saverMode) && stack.getMaxDamage() > 1) {
            int maxSafeDamage = stack.getMaxDamage() - 1;
            if (stack.getDamageValue() + amount >= stack.getMaxDamage()) {
                stack.setDamageValue(maxSafeDamage);
                return;
            }
        }
        if (user != null) {
            stack.hurtAndBreak(amount, user, EquipmentSlot.MAINHAND);
        } else {
            stack.setDamageValue(stack.getDamageValue() + amount);
            if (stack.getDamageValue() >= stack.getMaxDamage()) {
                stack.shrink(1);
            }
        }
    }

    public static Container resolveChestContainer(Level level, BlockPos pos, BlockEntity be) {
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof ChestBlock chestBlock) {
            Container doubleOrSingle = ChestBlock.getContainer(chestBlock, state, level, pos, true);
            if (doubleOrSingle != null) return doubleOrSingle;
        }
        if (be instanceof ChestBlockEntity cbe) return cbe;
        if (be instanceof Container c) return c;
        return null;
    }

    /**
     * Collects a deduplicated item pool (aggregating stack counts per identical item+components)
     * across internal slots and candidate chests in a single pass for fast station/recipe checks.
     */
    public List<ItemStack> collectAvailableItemPool(ServerLevel chestLevel, BlockPos primaryChestPos, int maxEntries) {
        List<ItemStack> pool = new ArrayList<>();
        for (int i = 0; i < SLOT_COUNT; i++) {
            addToItemPool(pool, handler.getStackInSlot(i), maxEntries);
        }
        appendChestPoolEntries(pool, chestLevel, primaryChestPos, maxEntries);
        return pool;
    }

    /**
     * Collects a deduplicated item pool from candidate chests only (excluding the 12 internal tooling slots).
     */
    public List<ItemStack> collectChestPoolOnly(ServerLevel chestLevel, BlockPos primaryChestPos, int maxEntries) {
        List<ItemStack> pool = new ArrayList<>();
        appendChestPoolEntries(pool, chestLevel, primaryChestPos, maxEntries);
        return pool;
    }

    private void appendChestPoolEntries(List<ItemStack> pool, ServerLevel chestLevel, BlockPos primaryChestPos, int maxEntries) {
        for (BlockPos chestPos : resolveCandidateChests(chestLevel, primaryChestPos)) {
            if (!chestLevel.isLoaded(chestPos)) continue;
            BlockEntity be = chestLevel.getBlockEntity(chestPos);
            if (be == null) continue;
            Container container = resolveChestContainer(chestLevel, chestPos, be);
            if (container != null) {
                for (int i = 0; i < container.getContainerSize(); i++) {
                    addToItemPool(pool, container.getItem(i), maxEntries);
                }
            } else {
                IItemHandler itemHandler = chestLevel.getCapability(Capabilities.ItemHandler.BLOCK, chestPos, null);
                if (itemHandler != null) {
                    for (int i = 0; i < itemHandler.getSlots(); i++) {
                        addToItemPool(pool, itemHandler.getStackInSlot(i), maxEntries);
                    }
                }
            }
        }
    }

    private static void addToItemPool(List<ItemStack> pool, ItemStack stack, int maxEntries) {
        if (stack == null || stack.isEmpty()) return;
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

    private List<BlockPos> resolveCandidateChests(ServerLevel chestLevel, BlockPos primaryChestPos) {
        if (chestLevel == null) return List.of();
        long now = chestLevel.getGameTime();
        if (cachedChestPoolLevel == chestLevel
                && Objects.equals(cachedChestPoolPrimary, primaryChestPos)
                && now >= cachedChestPoolTick
                && (now - cachedChestPoolTick) < CANDIDATE_CHEST_CACHE_TTL_TICKS) {
            return cachedChestPool;
        }

        Set<BlockPos> candidates = new LinkedHashSet<>();
        if (primaryChestPos != null) {
            candidates.add(primaryChestPos);
            BlockPos min = primaryChestPos.offset(-6, -3, -6);
            BlockPos max = primaryChestPos.offset(6, 3, 6);
            ChunkBlockEntityScanner.forEachInBox(chestLevel, min, max, (pos, be) -> {
                if (!pos.equals(primaryChestPos) && isEligibleStorageContainer(chestLevel, pos, be)) {
                    candidates.add(pos.immutable());
                }
            });
        }
        if (extraStorageChestsSupplier != null) {
            List<BlockPos> extra = extraStorageChestsSupplier.get();
            if (extra != null) {
                for (BlockPos pos : extra) {
                    if (pos != null && chestLevel.isLoaded(pos)) {
                        candidates.add(pos);
                    }
                }
            }
        }
        List<BlockPos> resolved = List.copyOf(candidates);
        cachedChestPoolLevel = chestLevel;
        cachedChestPoolPrimary = primaryChestPos != null ? primaryChestPos.immutable() : null;
        cachedChestPoolTick = now;
        cachedChestPool = resolved;
        return resolved;
    }

    private boolean hasMatchingInChestPool(ServerLevel chestLevel, BlockPos primaryChestPos, Predicate<ItemStack> matcher) {
        for (BlockPos pos : resolveCandidateChests(chestLevel, primaryChestPos)) {
            if (hasMatchingInChest(chestLevel, pos, matcher)) {
                return true;
            }
        }
        return false;
    }

    private ItemStack extractBestToolFromChestPool(ServerLevel chestLevel, BlockPos primaryChestPos, BlockState state, ToolSaverMode saverMode) {
        for (BlockPos pos : resolveCandidateChests(chestLevel, primaryChestPos)) {
            ItemStack pulled = extractBestToolFromChest(chestLevel, pos, state, saverMode);
            if (!pulled.isEmpty()) {
                return pulled;
            }
        }
        return ItemStack.EMPTY;
    }

    private ItemStack extractStackFromChestPool(ServerLevel chestLevel, BlockPos primaryChestPos, Predicate<ItemStack> matcher, int maxCount) {
        for (BlockPos pos : resolveCandidateChests(chestLevel, primaryChestPos)) {
            ItemStack pulled = extractStackFromChest(chestLevel, pos, matcher, maxCount);
            if (!pulled.isEmpty()) {
                return pulled;
            }
        }
        return ItemStack.EMPTY;
    }

    private ItemStack extractOneFromChestPool(ServerLevel chestLevel, BlockPos primaryChestPos, Predicate<ItemStack> matcher) {
        for (BlockPos pos : resolveCandidateChests(chestLevel, primaryChestPos)) {
            ItemStack pulled = extractOneFromChest(chestLevel, pos, matcher);
            if (!pulled.isEmpty()) {
                return pulled;
            }
        }
        return ItemStack.EMPTY;
    }

    private static boolean hasMatchingInChest(ServerLevel chestLevel, BlockPos chestPos, Predicate<ItemStack> matcher) {
        if (chestLevel == null || chestPos == null || !chestLevel.isLoaded(chestPos)) return false;
        BlockEntity be = chestLevel.getBlockEntity(chestPos);
        if (be == null) return false;

        Container container = resolveChestContainer(chestLevel, chestPos, be);
        if (container != null) {
            for (int i = 0; i < container.getContainerSize(); i++) {
                ItemStack s = container.getItem(i);
                if (!s.isEmpty() && matcher.test(s)) return true;
            }
            return false;
        }
        IItemHandler itemHandler = chestLevel.getCapability(Capabilities.ItemHandler.BLOCK, chestPos, null);
        if (itemHandler != null) {
            for (int i = 0; i < itemHandler.getSlots(); i++) {
                ItemStack s = itemHandler.getStackInSlot(i);
                if (!s.isEmpty() && matcher.test(s)) return true;
            }
        }
        return false;
    }

    private static void collectMatchingSamplesInChest(
            ServerLevel chestLevel,
            BlockPos chestPos,
            Predicate<ItemStack> matcher,
            java.util.Set<net.minecraft.world.item.Item> seenItems,
            List<ItemStack> out,
            int maxSamples
    ) {
        if (chestLevel == null || chestPos == null || !chestLevel.isLoaded(chestPos)) return;
        BlockEntity be = chestLevel.getBlockEntity(chestPos);
        if (be == null) return;
        Container container = resolveChestContainer(chestLevel, chestPos, be);
        if (container != null) {
            for (int i = 0; i < container.getContainerSize() && out.size() < maxSamples; i++) {
                ItemStack s = container.getItem(i);
                if (!s.isEmpty() && matcher.test(s) && seenItems.add(s.getItem())) {
                    out.add(s.copyWithCount(1));
                }
            }
            return;
        }
        IItemHandler itemHandler = chestLevel.getCapability(Capabilities.ItemHandler.BLOCK, chestPos, null);
        if (itemHandler != null) {
            for (int i = 0; i < itemHandler.getSlots() && out.size() < maxSamples; i++) {
                ItemStack s = itemHandler.getStackInSlot(i);
                if (!s.isEmpty() && matcher.test(s) && seenItems.add(s.getItem())) {
                    out.add(s.copyWithCount(1));
                }
            }
        }
    }
    private static ItemStack extractBestToolFromChest(ServerLevel chestLevel, BlockPos chestPos, BlockState state, ToolSaverMode saverMode) {
        if (chestLevel == null || chestPos == null || !chestLevel.isLoaded(chestPos)) return ItemStack.EMPTY;
        BlockEntity be = chestLevel.getBlockEntity(chestPos);
        if (be == null) return ItemStack.EMPTY;

        int bestIdx = -1;
        float bestScore = 1.0f;

        Container container = resolveChestContainer(chestLevel, chestPos, be);
        if (container != null) {
            for (int i = 0; i < container.getContainerSize(); i++) {
                ItemStack stack = container.getItem(i);
                if (stack.isEmpty() || ToolSaverMode.isProtected(stack, saverMode)) continue;
                float speed = stack.getDestroySpeed(state);
                boolean correct = stack.isCorrectToolForDrops(state);
                if (correct || speed > 1.0f) {
                    float score = speed + (correct ? 100.0f : 0.0f);
                    if (score > bestScore) {
                        bestScore = score;
                        bestIdx = i;
                    }
                }
            }
            if (bestIdx >= 0) {
                ItemStack extracted = container.removeItem(bestIdx, 1);
                if (!extracted.isEmpty()) {
                    container.setChanged();
                    be.setChanged();
                    return extracted;
                }
            }
            return ItemStack.EMPTY;
        }

        IItemHandler itemHandler = chestLevel.getCapability(Capabilities.ItemHandler.BLOCK, chestPos, null);
        if (itemHandler != null) {
            for (int i = 0; i < itemHandler.getSlots(); i++) {
                ItemStack stack = itemHandler.getStackInSlot(i);
                if (stack.isEmpty() || ToolSaverMode.isProtected(stack, saverMode)) continue;
                float speed = stack.getDestroySpeed(state);
                boolean correct = stack.isCorrectToolForDrops(state);
                if (correct || speed > 1.0f) {
                    float score = speed + (correct ? 100.0f : 0.0f);
                    if (score > bestScore) {
                        bestScore = score;
                        bestIdx = i;
                    }
                }
            }
            if (bestIdx >= 0) {
                ItemStack extracted = itemHandler.extractItem(bestIdx, 1, false);
                if (!extracted.isEmpty()) {
                    be.setChanged();
                    return extracted;
                }
            }
        }
        return ItemStack.EMPTY;
    }

    private static ItemStack extractStackFromChest(ServerLevel chestLevel, BlockPos chestPos, Predicate<ItemStack> matcher, int maxCount) {
        if (chestLevel == null || chestPos == null || !chestLevel.isLoaded(chestPos)) {
            return ItemStack.EMPTY;
        }
        BlockEntity be = chestLevel.getBlockEntity(chestPos);
        if (be == null) return ItemStack.EMPTY;

        Container container = resolveChestContainer(chestLevel, chestPos, be);
        if (container != null) {
            for (int i = 0; i < container.getContainerSize(); i++) {
                ItemStack stack = container.getItem(i);
                if (!stack.isEmpty() && matcher.test(stack)) {
                    int take = Math.min(maxCount, stack.getCount());
                    ItemStack extracted = container.removeItem(i, take);
                    if (!extracted.isEmpty()) {
                        container.setChanged();
                        be.setChanged();
                        return extracted;
                    }
                }
            }
            return ItemStack.EMPTY;
        }

        IItemHandler itemHandler = chestLevel.getCapability(Capabilities.ItemHandler.BLOCK, chestPos, null);
        if (itemHandler != null) {
            for (int i = 0; i < itemHandler.getSlots(); i++) {
                ItemStack stack = itemHandler.getStackInSlot(i);
                if (!stack.isEmpty() && matcher.test(stack)) {
                    ItemStack extracted = itemHandler.extractItem(i, Math.min(maxCount, stack.getCount()), false);
                    if (!extracted.isEmpty()) {
                        be.setChanged();
                        return extracted;
                    }
                }
            }
        }
        return ItemStack.EMPTY;
    }

    private static ItemStack extractOneFromChest(ServerLevel chestLevel, BlockPos chestPos, Predicate<ItemStack> matcher) {
        if (chestLevel == null || chestPos == null || !chestLevel.isLoaded(chestPos)) {
            return ItemStack.EMPTY;
        }
        BlockEntity be = chestLevel.getBlockEntity(chestPos);
        if (be == null) {
            return ItemStack.EMPTY;
        }

        Container container = resolveChestContainer(chestLevel, chestPos, be);
        if (container != null) {
            for (int i = 0; i < container.getContainerSize(); i++) {
                ItemStack stack = container.getItem(i);
                if (!stack.isEmpty() && matcher.test(stack)) {
                    ItemStack extracted = container.removeItem(i, 1);
                    if (!extracted.isEmpty()) {
                        container.setChanged();
                        be.setChanged();
                        return extracted;
                    }
                }
            }
            return ItemStack.EMPTY;
        }

        IItemHandler itemHandler = chestLevel.getCapability(Capabilities.ItemHandler.BLOCK, chestPos, null);
        if (itemHandler != null) {
            for (int i = 0; i < itemHandler.getSlots(); i++) {
                ItemStack stack = itemHandler.getStackInSlot(i);
                if (!stack.isEmpty() && matcher.test(stack)) {
                    ItemStack extracted = itemHandler.extractItem(i, 1, false);
                    if (!extracted.isEmpty()) {
                        be.setChanged();
                        return extracted;
                    }
                }
            }
        }
        return ItemStack.EMPTY;
    }

    public boolean hasAnySolidBlock() {
        for (int i = 0; i < SLOT_COUNT; i++) {
            ItemStack stack = handler.getStackInSlot(i);
            if (!stack.isEmpty() && stack.getItem() instanceof BlockItem bi) {
                Block b = bi.getBlock();
                if (b != Blocks.AIR && !(b instanceof net.minecraft.world.level.block.TorchBlock)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Checks whether the Linked Chest at {@code chestPos} can accept typical block drops.
     */
    public static boolean canChestAccept(Level level, BlockPos chestPos, List<ItemStack> sampleDrops) {
        if (level == null || chestPos == null || !level.isLoaded(chestPos)) {
            return false;
        }
        BlockEntity be = level.getBlockEntity(chestPos);
        if (be == null) return false;
        if (level instanceof ServerLevel sl && !isEligibleStorageContainer(sl, chestPos, be)) {
            return false;
        }

        if (level.getBlockState(chestPos).getBlock() instanceof ChestBlock || be instanceof ChestBlockEntity) {
            Container container = resolveChestContainer(level, chestPos, be);
            if (container != null) {
                return canContainerAccept(container, sampleDrops);
            }
        }

        IItemHandler chestHandler = level.getCapability(Capabilities.ItemHandler.BLOCK, chestPos, null);
        if (chestHandler != null) {
            if (sampleDrops == null || sampleDrops.isEmpty()) {
                for (int i = 0; i < chestHandler.getSlots(); i++) {
                    ItemStack existing = chestHandler.getStackInSlot(i);
                    if (existing.isEmpty()
                            || existing.getCount() < Math.min(chestHandler.getSlotLimit(i), existing.getMaxStackSize())) {
                        return true;
                    }
                }
                return false;
            }
            for (ItemStack drop : sampleDrops) {
                if (drop.isEmpty()) continue;
                ItemStack rem = ItemHandlerHelper.insertItemStacked(chestHandler, drop.copy(), true);
                if (!rem.isEmpty()) {
                    return false;
                }
            }
            return true;
        }

        if (be instanceof Container container) {
            return canContainerAccept(container, sampleDrops);
        }
        return false;
    }

    private static boolean canContainerAccept(Container container, List<ItemStack> sampleDrops) {
        if (sampleDrops == null || sampleDrops.isEmpty()) {
            for (int i = 0; i < container.getContainerSize(); i++) {
                ItemStack existing = container.getItem(i);
                if (existing.isEmpty() || existing.getCount() < Math.min(container.getMaxStackSize(), existing.getMaxStackSize())) {
                    return true;
                }
            }
            return false;
        }
        int emptySlots = 0;
        for (int i = 0; i < container.getContainerSize(); i++) {
            if (container.getItem(i).isEmpty()) emptySlots++;
        }
        for (ItemStack drop : sampleDrops) {
            if (drop.isEmpty()) continue;
            int remaining = drop.getCount();
            for (int i = 0; i < container.getContainerSize() && remaining > 0; i++) {
                ItemStack slot = container.getItem(i);
                if (!slot.isEmpty() && ItemStack.isSameItemSameComponents(slot, drop)) {
                    int space = Math.min(container.getMaxStackSize(), slot.getMaxStackSize()) - slot.getCount();
                    if (space > 0) remaining -= space;
                }
            }
            if (remaining > 0) {
                int neededSlots = (int) Math.ceil(remaining / (double) Math.max(1, Math.min(container.getMaxStackSize(), drop.getMaxStackSize())));
                if (emptySlots < neededSlots) return false;
                emptySlots -= neededSlots;
            }
        }
        return true;
    }

    /**
     * Inserts harvested drops directly into the Linked Chest.
     * Returns true if all drops fit cleanly, or false if the chest could not fit all items.
     */
    public static boolean insertDropsIntoChest(ServerLevel chestLevel, BlockPos chestPos, List<ItemStack> drops) {
        if (drops == null || drops.isEmpty()) return true;
        if (chestLevel == null || chestPos == null || !chestLevel.isLoaded(chestPos)) {
            return false;
        }
        BlockEntity be = chestLevel.getBlockEntity(chestPos);
        if (be == null) return false;

        if (chestLevel.getBlockState(chestPos).getBlock() instanceof ChestBlock || be instanceof ChestBlockEntity) {
            Container container = resolveChestContainer(chestLevel, chestPos, be);
            if (container != null) {
                boolean allFit = true;
                for (ItemStack drop : drops) {
                    if (drop.isEmpty()) continue;
                    ItemStack remaining = insertIntoVanillaContainer(container, drop.copy());
                    if (!remaining.isEmpty()) {
                        allFit = false;
                        Block.popResource(chestLevel, chestPos.above(), remaining);
                    }
                }
                container.setChanged();
                be.setChanged();
                return allFit;
            }
        }

        IItemHandler chestHandler = chestLevel.getCapability(Capabilities.ItemHandler.BLOCK, chestPos, null);
        if (chestHandler != null) {
            boolean allFit = true;
            for (ItemStack drop : drops) {
                if (drop.isEmpty()) continue;
                ItemStack rem = ItemHandlerHelper.insertItemStacked(chestHandler, drop.copy(), false);
                if (!rem.isEmpty()) {
                    allFit = false;
                    Block.popResource(chestLevel, chestPos.above(), rem);
                }
            }
            be.setChanged();
            return allFit;
        }

        if (be instanceof Container container) {
            boolean allFit = true;
            for (ItemStack drop : drops) {
                if (drop.isEmpty()) continue;
                ItemStack remaining = insertIntoVanillaContainer(container, drop.copy());
                if (!remaining.isEmpty()) {
                    allFit = false;
                    Block.popResource(chestLevel, chestPos.above(), remaining);
                }
            }
            be.setChanged();
            return allFit;
        }
        return false;
    }

    /**
     * Returns the primary chest if it can accept {@code sampleDrops}, or scans nearby/area storage containers
     * for overflow before giving up. Returns null if no container can accept the items.
     */
    public static BlockPos findAvailableDropChest(
            ServerLevel chestLevel,
            BlockPos primaryChestPos,
            WorkArea activeArea,
            List<ItemStack> sampleDrops
    ) {
        return findAvailableDropChest(chestLevel, primaryChestPos, activeArea, List.of(), sampleDrops);
    }

    public static BlockPos findAvailableDropChest(
            ServerLevel chestLevel,
            BlockPos primaryChestPos,
            WorkArea activeArea,
            List<BlockPos> extraChests,
            List<ItemStack> sampleDrops
    ) {
        return findAvailableDropChestExcluding(chestLevel, primaryChestPos, activeArea, extraChests, sampleDrops, Set.of());
    }

    public static BlockPos findAvailableDropChestExcluding(
            ServerLevel chestLevel,
            BlockPos primaryChestPos,
            WorkArea activeArea,
            List<BlockPos> extraChests,
            List<ItemStack> sampleDrops,
            Set<BlockPos> excludedPositions
    ) {
        if (chestLevel == null) {
            return null;
        }
        Set<BlockPos> excluded = excludedPositions != null ? excludedPositions : Set.of();
        BlockPos canonicalPrimary = primaryChestPos != null ? StoragePlanner.canonicalChestPos(chestLevel, primaryChestPos) : null;

        if (canonicalPrimary != null && !excluded.contains(canonicalPrimary)
                && chestLevel.isLoaded(canonicalPrimary)
                && canChestAccept(chestLevel, canonicalPrimary, sampleDrops)) {
            return canonicalPrimary;
        }

        // Scan 6-block radius around the primary Linked Chest for overflow storage
        if (canonicalPrimary != null && chestLevel.isLoaded(canonicalPrimary)) {
            BlockPos best = findOverflowChestInBox(
                    chestLevel,
                    canonicalPrimary,
                    canonicalPrimary.offset(-6, -3, -6),
                    canonicalPrimary.offset(6, 3, 6),
                    sampleDrops,
                    excluded
            );
            if (best != null) {
                return best;
            }
        }

        // Also scan inside/bordering the active Work Area if provided
        if (activeArea != null && activeArea.getDimension().equals(chestLevel.dimension().location().toString())) {
            BlockPos anchor = canonicalPrimary != null ? canonicalPrimary : activeArea.getCenter();
            BlockPos inArea = findOverflowChestInBox(
                    chestLevel,
                    anchor,
                    activeArea.getMinPos().offset(-3, -2, -3),
                    activeArea.getMaxPos().offset(3, 3, 3),
                    sampleDrops,
                    excluded
            );
            if (inArea != null) {
                return inArea;
            }
        }

        // Also check settlement Storage / assigned Work Area chests if provided
        if (extraChests != null) {
            for (BlockPos extra : extraChests) {
                if (extra == null || !chestLevel.isLoaded(extra)) continue;
                BlockPos canonicalExtra = StoragePlanner.canonicalChestPos(chestLevel, extra);
                if (canonicalExtra.equals(canonicalPrimary) || excluded.contains(canonicalExtra)) continue;
                BlockEntity be = chestLevel.getBlockEntity(canonicalExtra);
                if (isEligibleStorageContainer(chestLevel, canonicalExtra, be)
                        && canChestAccept(chestLevel, canonicalExtra, sampleDrops)) {
                    return canonicalExtra;
                }
            }
        }
        return null;
    }

    private static BlockPos findOverflowChestInBox(
            ServerLevel level,
            BlockPos anchorPos,
            BlockPos min,
            BlockPos max,
            List<ItemStack> sampleDrops,
            Set<BlockPos> excluded
    ) {
        final BlockPos[] best = new BlockPos[1];
        final double[] bestDistSq = {Double.MAX_VALUE};
        ChunkBlockEntityScanner.forEachInBox(level, min, max, (pos, be) -> {
            if (!isEligibleStorageContainer(level, pos, be)) return;
            BlockPos canonical = StoragePlanner.canonicalChestPos(level, pos);
            if (canonical.equals(anchorPos) || excluded.contains(canonical)) return;
            if (canChestAccept(level, canonical, sampleDrops)) {
                double d = canonical.distSqr(anchorPos);
                if (d < bestDistSq[0]) {
                    bestDistSq[0] = d;
                    best[0] = canonical;
                }
            }
        });
        return best[0];
    }

    public static boolean isEligibleStorageContainer(ServerLevel level, BlockPos pos, BlockEntity be) {
        if (level == null || pos == null || be == null) return false;
        if (be instanceof AbstractFurnaceBlockEntity
                || be instanceof CampfireBlockEntity
                || be instanceof HopperBlockEntity
                || be instanceof BrewingStandBlockEntity
                || be instanceof DispenserBlockEntity
                || be instanceof DropperBlockEntity
                || be instanceof CrafterBlockEntity
                || be instanceof ChiseledBookShelfBlockEntity
                || be instanceof DecoratedPotBlockEntity
                || be instanceof LecternBlockEntity
                || be instanceof JukeboxBlockEntity
                || be instanceof BeehiveBlockEntity) {
            return false;
        }
        BlockState state = level.getBlockState(pos);
        if (ModdedCookCompatHelper.classifyStation(be, state) != ModdedCookCompatHelper.StationKind.NONE
                || CraftingCookPlanner.isCraftingTableState(state)) {
            return false;
        }
        Block block = state.getBlock();
        boolean isVanillaStorage = block instanceof ChestBlock
                || block instanceof BarrelBlock
                || block instanceof ShulkerBoxBlock
                || be instanceof ChestBlockEntity
                || be instanceof BarrelBlockEntity
                || be instanceof ShulkerBoxBlockEntity;
        boolean hasStorageTag = state.is(Tags.Blocks.CHESTS)
                || state.is(Tags.Blocks.BARRELS)
                || state.is(BlockTags.SHULKER_BOXES)
                || state.is(COMMON_SHULKER_BOXES_TAG);
        boolean hasContainerOrHandler = be instanceof Container
                || level.getCapability(Capabilities.ItemHandler.BLOCK, pos, null) != null;
        ResourceLocation blockKey = BuiltInRegistries.BLOCK.getKey(block);
        String blockId = blockKey != null ? blockKey.toString() : "";
        return isEligibleStorageBlock(
                blockId,
                be.getClass().getSimpleName(),
                isVanillaStorage,
                hasStorageTag,
                hasContainerOrHandler
        );
    }

    /**
     * Pure storage-eligibility predicate: accepts only Chests, Barrels, and Shulker Boxes
     * (by vanilla class or storage block tag) while guarding against workstations/machines.
     */
    public static boolean isEligibleStorageBlock(
            String blockId,
            String beClassName,
            boolean isVanillaChestBarrelShulker,
            boolean hasStorageTag,
            boolean hasContainerOrHandler
    ) {
        if (!hasContainerOrHandler) return false;
        if (!isVanillaChestBarrelShulker && !hasStorageTag) return false;
        return !hasDisallowedStorageToken(blockId) && !hasDisallowedStorageToken(beClassName);
    }

    private static boolean hasDisallowedStorageToken(String raw) {
        if (raw == null || raw.isBlank()) return false;
        String lower = raw.toLowerCase(Locale.ROOT);
        for (String token : DISALLOWED_STORAGE_TOKENS) {
            if (lower.contains(token)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Inserts drops into the primary chest or nearby overflow containers without spilling on the ground if space exists.
     */
    public static boolean insertDropsWithOverflow(
            ServerLevel chestLevel,
            BlockPos primaryChestPos,
            WorkArea activeArea,
            List<ItemStack> drops
    ) {
        return insertDropsWithOverflow(chestLevel, primaryChestPos, activeArea, List.of(), drops);
    }

    public static boolean insertDropsWithOverflow(
            ServerLevel chestLevel,
            BlockPos primaryChestPos,
            WorkArea activeArea,
            List<BlockPos> extraChests,
            List<ItemStack> drops
    ) {
        if (drops == null || drops.isEmpty()) return true;
        if (chestLevel == null) {
            return false;
        }
        List<ItemStack> pending = new ArrayList<>();
        for (ItemStack d : drops) {
            if (!d.isEmpty()) pending.add(d.copy());
        }
        if (pending.isEmpty()) return true;

        Set<BlockPos> tried = new HashSet<>();
        BlockPos canonicalPrimary = primaryChestPos != null ? StoragePlanner.canonicalChestPos(chestLevel, primaryChestPos) : null;
        if (canonicalPrimary != null && chestLevel.isLoaded(canonicalPrimary)
                && isEligibleStorageContainer(chestLevel, canonicalPrimary, chestLevel.getBlockEntity(canonicalPrimary))) {
            tried.add(canonicalPrimary);
            pending = insertPartialWithoutPop(chestLevel, canonicalPrimary, pending);
            if (pending.isEmpty()) return true;
        }

        // Route remaining items across available overflow chests (track item count, not stack count)
        for (int attempt = 0; attempt < 16 && !pending.isEmpty(); attempt++) {
            BlockPos overflow = findAvailableDropChestExcluding(
                    chestLevel, primaryChestPos, activeArea, extraChests, List.of(pending.get(0)), tried);
            if (overflow == null) {
                overflow = findAvailableDropChestExcluding(
                        chestLevel, primaryChestPos, activeArea, extraChests, List.of(), tried);
            }
            if (overflow == null || !tried.add(overflow.immutable())) {
                break;
            }
            int beforeTotal = countTotalItems(pending);
            pending = insertPartialWithoutPop(chestLevel, overflow, pending);
            if (pending.isEmpty()) {
                return true;
            }
            // Even if nothing fit for pending.get(0) (e.g. non-stackable), keep tried so next hop tries another chest
            if (countTotalItems(pending) == beforeTotal && overflow.equals(primaryChestPos)) {
                break;
            }
        }

        if (pending.isEmpty()) {
            return true;
        }
        BlockPos popPos = primaryChestPos != null
                ? primaryChestPos.above()
                : (activeArea != null ? activeArea.getCenter().above() : null);
        if (popPos != null) {
            for (ItemStack rem : pending) {
                if (!rem.isEmpty()) {
                    Block.popResource(chestLevel, popPos, rem);
                }
            }
        }
        return false;
    }

    private static int countTotalItems(List<ItemStack> stacks) {
        int total = 0;
        for (ItemStack s : stacks) {
            if (s != null && !s.isEmpty()) {
                total += s.getCount();
            }
        }
        return total;
    }

    private static List<ItemStack> insertPartialWithoutPop(ServerLevel chestLevel, BlockPos chestPos, List<ItemStack> drops) {
        List<ItemStack> leftovers = new ArrayList<>();
        if (!chestLevel.isLoaded(chestPos)) return drops;
        BlockEntity be = chestLevel.getBlockEntity(chestPos);
        if (be == null) return drops;

        if (chestLevel.getBlockState(chestPos).getBlock() instanceof ChestBlock || be instanceof ChestBlockEntity) {
            Container container = resolveChestContainer(chestLevel, chestPos, be);
            if (container != null) {
                for (ItemStack drop : drops) {
                    if (drop.isEmpty()) continue;
                    ItemStack remaining = insertIntoVanillaContainer(container, drop.copy());
                    if (!remaining.isEmpty()) {
                        leftovers.add(remaining);
                    }
                }
                container.setChanged();
                be.setChanged();
                return leftovers;
            }
        }

        IItemHandler chestHandler = chestLevel.getCapability(Capabilities.ItemHandler.BLOCK, chestPos, null);
        if (chestHandler != null) {
            for (ItemStack drop : drops) {
                if (drop.isEmpty()) continue;
                ItemStack rem = ItemHandlerHelper.insertItemStacked(chestHandler, drop.copy(), false);
                if (!rem.isEmpty()) {
                    leftovers.add(rem);
                }
            }
            be.setChanged();
            return leftovers;
        }

        if (be instanceof Container container) {
            for (ItemStack drop : drops) {
                if (drop.isEmpty()) continue;
                ItemStack remaining = insertIntoVanillaContainer(container, drop.copy());
                if (!remaining.isEmpty()) {
                    leftovers.add(remaining);
                }
            }
            be.setChanged();
            return leftovers;
        }
        return drops;
    }

    public static ItemStack insertIntoVanillaContainer(Container container, ItemStack stack) {
        for (int i = 0; i < container.getContainerSize() && !stack.isEmpty(); i++) {
            ItemStack slot = container.getItem(i);
            if (!slot.isEmpty() && ItemStack.isSameItemSameComponents(slot, stack)) {
                int space = Math.min(container.getMaxStackSize(), slot.getMaxStackSize()) - slot.getCount();
                if (space > 0) {
                    int move = Math.min(space, stack.getCount());
                    slot.grow(move);
                    stack.shrink(move);
                }
            }
        }
        for (int i = 0; i < container.getContainerSize() && !stack.isEmpty(); i++) {
            if (container.getItem(i).isEmpty() && container.canPlaceItem(i, stack)) {
                int move = Math.min(container.getMaxStackSize(), stack.getCount());
                container.setItem(i, stack.split(move));
            }
        }
        return stack;
    }

    public CompoundTag serializeNBT(HolderLookup.Provider registries) {
        CompoundTag tag = handler.serializeNBT(registries);
        tag.putInt("ActiveToolSlot", activeToolSlot);
        return tag;
    }

    public void deserializeNBT(HolderLookup.Provider registries, CompoundTag tag) {
        if (tag == null) return;
        handler.deserializeNBT(registries, tag);
        activeToolSlot = tag.contains("ActiveToolSlot") ? tag.getInt("ActiveToolSlot") : -1;
    }
}

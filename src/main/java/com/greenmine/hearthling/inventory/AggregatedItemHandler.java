package com.greenmine.hearthling.inventory;

import com.greenmine.hearthling.earthling.sim.StoragePlanner;
import com.greenmine.hearthling.entity.EarthlingInventory;
import com.greenmine.hearthling.settlement.ChestGroup;
import com.greenmine.hearthling.settlement.ChunkBlockEntityScanner;
import com.greenmine.hearthling.settlement.PlayerSettlement;
import com.greenmine.hearthling.settlement.WorkArea;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
import net.neoforged.neoforge.items.ItemHandlerHelper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Composite NeoForge IItemHandler aggregating all vanilla & modded storage containers
 * inside an Inventory Shelf's Storage Area (plus manually linked external chests/groups)
 * into a single unified inventory, with category-aware smart sorting.
 */
public final class AggregatedItemHandler implements IItemHandlerModifiable {
    public record ContainerEntry(BlockPos pos, IItemHandler handler, int startSlot, int slotCount) {}

    private final List<ContainerEntry> entries;
    private final int totalSlots;

    public AggregatedItemHandler(List<ContainerEntry> entries) {
        this.entries = entries != null ? List.copyOf(entries) : List.of();
        int sum = 0;
        for (ContainerEntry e : this.entries) {
            sum += e.slotCount();
        }
        this.totalSlots = sum;
    }

    /**
     * Discovers all eligible vanilla and modded IItemHandler containers inside the Storage Area
     * (using chunk-level BlockEntity scanning) plus any linked chests or chest groups.
     */
    public static AggregatedItemHandler discoverForStorageArea(
            ServerLevel level,
            PlayerSettlement settlement,
            WorkArea area
    ) {
        if (level == null || area == null) return new AggregatedItemHandler(List.of());
        Set<BlockPos> discovered = new LinkedHashSet<>();

        if (area.isAreaConfigured()) {
            BlockPos min = area.getMinPos();
            BlockPos max = area.getMaxPos();
            ChunkBlockEntityScanner.forEachInBox(
                    level,
                    min.getX(), min.getY(), min.getZ(),
                    max.getX(), max.getY(), max.getZ(),
                    (pos, be) -> {
                        if (EarthlingInventory.isEligibleStorageContainer(level, pos, be)) {
                            discovered.add(StoragePlanner.canonicalChestPos(level, pos));
                        }
                    }
            );
        }

        // Also include manually linked chests & chest groups
        for (BlockPos p : area.getLinkedChestPositions()) {
            if (level.isLoaded(p)) {
                BlockEntity be = level.getBlockEntity(p);
                if (EarthlingInventory.isEligibleStorageContainer(level, p, be)) {
                    discovered.add(StoragePlanner.canonicalChestPos(level, p));
                }
            }
        }
        if (settlement != null) {
            for (UUID gid : area.getLinkedChestGroupIds()) {
                ChestGroup group = settlement.getChestGroup(gid);
                if (group == null) continue;
                for (BlockPos p : group.getChestPositions()) {
                    if (level.isLoaded(p)) {
                        BlockEntity be = level.getBlockEntity(p);
                        if (EarthlingInventory.isEligibleStorageContainer(level, p, be)) {
                            discovered.add(StoragePlanner.canonicalChestPos(level, p));
                        }
                    }
                }
            }
        }

        List<BlockPos> sortedPositions = new ArrayList<>(discovered);
        BlockPos anchor = area.hasStationPos() ? area.getStationPos() : area.getCenter();
        sortedPositions.sort(Comparator.comparingDouble(p -> p.distSqr(anchor)));

        List<ContainerEntry> entries = new ArrayList<>();
        int cursor = 0;
        for (BlockPos pos : sortedPositions) {
            IItemHandler handler = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, null);
            if (handler == null || handler.getSlots() <= 0) continue;
            int count = handler.getSlots();
            entries.add(new ContainerEntry(pos, handler, cursor, count));
            cursor += count;
        }
        return new AggregatedItemHandler(entries);
    }

    public List<ContainerEntry> getEntries() {
        return Collections.unmodifiableList(entries);
    }

    public int getContainerCount() {
        return entries.size();
    }

    private ContainerEntry resolveEntry(int slot) {
        for (ContainerEntry e : entries) {
            if (slot >= e.startSlot() && slot < e.startSlot() + e.slotCount()) {
                return e;
            }
        }
        return null;
    }

    @Override
    public int getSlots() {
        return totalSlots;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        ContainerEntry e = resolveEntry(slot);
        if (e == null) return ItemStack.EMPTY;
        return e.handler().getStackInSlot(slot - e.startSlot());
    }

    @Override
    public void setStackInSlot(int slot, ItemStack stack) {
        ContainerEntry e = resolveEntry(slot);
        if (e != null && e.handler() instanceof IItemHandlerModifiable mod) {
            mod.setStackInSlot(slot - e.startSlot(), stack);
        }
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        ContainerEntry e = resolveEntry(slot);
        if (e == null) return stack;
        return e.handler().insertItem(slot - e.startSlot(), stack, simulate);
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        ContainerEntry e = resolveEntry(slot);
        if (e == null) return ItemStack.EMPTY;
        return e.handler().extractItem(slot - e.startSlot(), amount, simulate);
    }

    @Override
    public int getSlotLimit(int slot) {
        ContainerEntry e = resolveEntry(slot);
        return e != null ? e.handler().getSlotLimit(slot - e.startSlot()) : 64;
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        ContainerEntry e = resolveEntry(slot);
        return e != null && e.handler().isItemValid(slot - e.startSlot(), stack);
    }

    /**
     * Consolidates partial stacks and smart-sorts items across all aggregated containers
     * using manual category overrides first, then automatic category grouping (Ores, Food, Wood, Blocks, etc.).
     */
    public int consolidateAndSmartSort(WorkArea area) {
        if (entries.isEmpty()) return 0;

        // 1. Extract all stacks from modifiable/extractable slots
        List<ItemStack> allStacks = new ArrayList<>();
        for (ContainerEntry e : entries) {
            for (int i = 0; i < e.slotCount(); i++) {
                ItemStack s = e.handler().getStackInSlot(i);
                if (!s.isEmpty()) {
                    ItemStack extracted = e.handler().extractItem(i, s.getCount(), false);
                    if (!extracted.isEmpty()) {
                        mergeIntoList(allStacks, extracted);
                    }
                }
            }
        }
        if (allStacks.isEmpty()) return 0;

        // 2. Sort stacks by category, then item ID, then descending count
        allStacks.sort(Comparator
                .comparing((ItemStack s) -> StoragePlanner.categorizeItem(s).ordinal())
                .thenComparing(StoragePlanner::resolveItemId)
                .thenComparing(Comparator.comparingInt(ItemStack::getCount).reversed()));

        // 3. Assign categories to containers: manual overrides first, then auto-assign by dominant category volume
        Map<BlockPos, StoragePlanner.StorageCategory> overrides =
                area != null ? area.getChestCategoryOverrides() : Map.of();
        Map<StoragePlanner.StorageCategory, List<ContainerEntry>> byCategory = new EnumMap<>(StoragePlanner.StorageCategory.class);
        List<ContainerEntry> unassigned = new ArrayList<>();
        for (ContainerEntry e : entries) {
            StoragePlanner.StorageCategory forced = overrides.get(e.pos());
            if (forced != null) {
                byCategory.computeIfAbsent(forced, k -> new ArrayList<>()).add(e);
            } else {
                unassigned.add(e);
            }
        }

        // Count stacks per category to auto-allocate unassigned chests cleanly
        Map<StoragePlanner.StorageCategory, Integer> catCounts = new EnumMap<>(StoragePlanner.StorageCategory.class);
        for (ItemStack s : allStacks) {
            StoragePlanner.StorageCategory cat = StoragePlanner.categorizeItem(s);
            catCounts.merge(cat, 1, Integer::sum);
        }
        List<StoragePlanner.StorageCategory> presentCats = new ArrayList<>(catCounts.keySet());
        presentCats.sort(Comparator.comparingInt((StoragePlanner.StorageCategory c) -> catCounts.getOrDefault(c, 0)).reversed());

        int uIdx = 0;
        for (StoragePlanner.StorageCategory cat : presentCats) {
            if (byCategory.containsKey(cat)) continue;
            if (uIdx < unassigned.size()) {
                byCategory.computeIfAbsent(cat, k -> new ArrayList<>()).add(unassigned.get(uIdx++));
            }
        }
        List<ContainerEntry> overflow = new ArrayList<>();
        while (uIdx < unassigned.size()) {
            overflow.add(unassigned.get(uIdx++));
        }

        // 4. Re-insert every stack into its preferred category container(s), falling back to overflow/any
        int placed = 0;
        for (ItemStack stack : allStacks) {
            StoragePlanner.StorageCategory cat = StoragePlanner.categorizeItem(stack);
            ItemStack rem = stack;
            List<ContainerEntry> preferred = byCategory.getOrDefault(cat, List.of());
            for (ContainerEntry target : preferred) {
                rem = ItemHandlerHelper.insertItemStacked(target.handler(), rem, false);
                if (rem.isEmpty()) break;
            }
            if (!rem.isEmpty()) {
                for (ContainerEntry target : overflow) {
                    rem = ItemHandlerHelper.insertItemStacked(target.handler(), rem, false);
                    if (rem.isEmpty()) break;
                }
            }
            if (!rem.isEmpty()) {
                for (ContainerEntry target : entries) {
                    rem = ItemHandlerHelper.insertItemStacked(target.handler(), rem, false);
                    if (rem.isEmpty()) break;
                }
            }
            placed++;
        }
        return placed;
    }

    private static void mergeIntoList(List<ItemStack> list, ItemStack incoming) {
        ItemStack rem = incoming.copy();
        for (ItemStack existing : list) {
            if (ItemStack.isSameItemSameComponents(existing, rem)) {
                int max = existing.getMaxStackSize();
                int space = max - existing.getCount();
                if (space > 0) {
                    int add = Math.min(space, rem.getCount());
                    existing.grow(add);
                    rem.shrink(add);
                    if (rem.isEmpty()) return;
                }
            }
        }
        if (!rem.isEmpty()) {
            list.add(rem);
        }
    }
}

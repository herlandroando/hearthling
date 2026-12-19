package com.greenmine.hearthling.earthling.sim;

import com.greenmine.hearthling.earthling.task.EarthlingWorkState;
import com.greenmine.hearthling.earthling.task.TaskSettings;
import com.greenmine.hearthling.entity.EarthlingEntity;
import com.greenmine.hearthling.entity.EarthlingInventory;
import com.greenmine.hearthling.settlement.ChunkBlockEntityScanner;
import com.greenmine.hearthling.settlement.PlayerSettlement;
import com.greenmine.hearthling.settlement.WorkArea;
import com.greenmine.hearthling.settlement.WorkAreaChestResolver;
import com.greenmine.hearthling.settlement.WorkAreaType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.Nameable;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Handles autonomous multi-chest storage management:
 * 1. Delivers hauled items to the best matching storage chest (Item Frame > existing item > category > space).
 * 2. Picks up loose drops in the Storage Zone/radius.
 * 3. Collects items from Input/Dropoff chests and external settlement Work Area chests (with supply protection).
 * 4. Consolidates split partial stacks and misplaced items across storage chests.
 */
public final class StorageController {
    public static final int MAX_HAUL_STACKS = 6;

    public enum TargetType {
        DELIVER_HAUL,
        PICKUP_DROP,
        EXTRACT_SOURCE,
        CONSOLIDATE
    }

    public record StorageTarget(
            TargetType type,
            BlockPos pos,
            UUID dropEntityId,
            String consolidateItemId,
            WorkAreaType sourceAreaType,
            double distSq
    ) {}

    private record ZoneScan(
            List<StoragePlanner.ChestDescriptor> storageDescriptors,
            List<SourceChestCandidate> sourceChests,
            Map<String, StoragePlanner.StorageCategory> categoryLookup
    ) {}

    private record SourceChestCandidate(
            BlockPos pos,
            WorkAreaType areaType,
            double distSq
    ) {}

    private record CachedZoneScan(long tick, ServerLevel level, BlockPos origin, int radius, UUID areaId, ZoneScan scan) {}
    private static final long ZONE_SCAN_CACHE_TTL_TICKS = 12L;
    private static final Map<EarthlingEntity, CachedZoneScan> ZONE_SCAN_CACHE =
            java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    private StorageController() {}

    public static StorageTarget findNextTarget(
            ServerLevel level,
            EarthlingEntity earthling,
            TaskSettings settings,
            BlockPos origin,
            int radius
    ) {
        if (level == null || earthling == null || settings == null || origin == null) return null;

        WorkArea activeArea = earthling.resolveCurrentWorkArea(level);
        ZoneScan scan = scanStorageEnvironment(level, earthling, settings, origin, radius, activeArea);

        // 1. Always deliver carried haul buffer first
        List<ItemStack> carried = earthling.getCarriedStorageItems();
        if (!carried.isEmpty()) {
            for (ItemStack stack : carried) {
                if (stack.isEmpty()) continue;
                String itemId = StoragePlanner.resolveItemId(stack);
                StoragePlanner.StorageCategory cat = StoragePlanner.categorizeItem(stack);
                StoragePlanner.ChestDescriptor dest = StoragePlanner.selectBestDestinationChest(
                        scan.storageDescriptors(), itemId, cat, null);
                if (dest != null) {
                    return new StorageTarget(
                            TargetType.DELIVER_HAUL,
                            dest.pos(),
                            null,
                            itemId,
                            null,
                            earthling.distanceToSqr(dest.pos().getX() + 0.5, dest.pos().getY() + 0.5, dest.pos().getZ() + 0.5)
                    );
                }
            }
            if (!scan.storageDescriptors().isEmpty()) {
                earthling.setWorkState(EarthlingWorkState.PAUSED_CHEST_FULL);
                earthling.notifyOwnerThrottled("msg.hearthling.alert.chest_full", EarthlingWorkState.PAUSED_CHEST_FULL);
            }
            return null;
        }

        if (scan.storageDescriptors().isEmpty()) {
            return null;
        }

        // 2. Pick up loose drops inside Storage Zone / radius
        if (settings.isStoragePickUpDrops()) {
            AABB dropBox = buildScanAabb(origin, radius, activeArea);
            ItemEntity bestDrop = null;
            double bestDistSq = Double.MAX_VALUE;
            for (ItemEntity itemEntity : level.getEntitiesOfClass(ItemEntity.class, dropBox,
                    e -> e.isAlive() && !e.getItem().isEmpty() && !e.hasPickUpDelay())) {
                ItemStack stack = itemEntity.getItem();
                String itemId = StoragePlanner.resolveItemId(stack);
                StoragePlanner.StorageCategory cat = StoragePlanner.categorizeItem(stack);
                if (StoragePlanner.selectBestDestinationChest(scan.storageDescriptors(), itemId, cat, null) == null) {
                    continue;
                }
                double d = earthling.distanceToSqr(itemEntity);
                if (d < bestDistSq) {
                    bestDistSq = d;
                    bestDrop = itemEntity;
                }
            }
            if (bestDrop != null) {
                return new StorageTarget(
                        TargetType.PICKUP_DROP,
                        bestDrop.blockPosition(),
                        bestDrop.getUUID(),
                        "",
                        null,
                        bestDistSq
                );
            }
        }

        // 3. Collect from Input / Dropoff chests and external Work Area chests
        SourceChestCandidate bestSource = null;
        for (SourceChestCandidate src : scan.sourceChests()) {
            if (hasMovableItemForStorage(level, src.pos(), src.areaType(), scan.storageDescriptors())) {
                if (bestSource == null || src.distSq() < bestSource.distSq()) {
                    bestSource = src;
                }
            }
        }
        if (bestSource != null) {
            return new StorageTarget(
                    TargetType.EXTRACT_SOURCE,
                    bestSource.pos(),
                    null,
                    "",
                    bestSource.areaType(),
                    bestSource.distSq()
            );
        }

        // 4. Consolidate partial stacks & relocate misplaced items within storage chests
        if (settings.isStorageConsolidate()) {
            StoragePlanner.ConsolidationMove move = StoragePlanner.findConsolidationMove(
                    scan.storageDescriptors(), scan.categoryLookup());
            if (move != null) {
                double d = earthling.distanceToSqr(move.sourcePos().getX() + 0.5, move.sourcePos().getY() + 0.5, move.sourcePos().getZ() + 0.5);
                return new StorageTarget(
                        TargetType.CONSOLIDATE,
                        move.sourcePos(),
                        null,
                        move.itemId(),
                        null,
                        d
                );
            }
        }

        return null;
    }

    public static boolean executeTarget(
            ServerLevel level,
            EarthlingEntity earthling,
            TaskSettings settings,
            StorageTarget target
    ) {
        if (level == null || earthling == null || target == null) return false;

        boolean ok = switch (target.type()) {
            case DELIVER_HAUL -> executeDeliverHaul(level, earthling, target.pos());
            case PICKUP_DROP -> executePickupDrop(level, earthling, settings, target);
            case EXTRACT_SOURCE -> executeExtractSource(level, earthling, settings, target);
            case CONSOLIDATE -> executeConsolidateExtract(level, earthling, target);
        };
        if (ok) {
            ZONE_SCAN_CACHE.remove(earthling);
        }
        return ok;
    }

    private static boolean executeDeliverHaul(ServerLevel level, EarthlingEntity earthling, BlockPos chestPos) {
        List<ItemStack> carried = earthling.getCarriedStorageItems();
        if (carried.isEmpty() || !level.isLoaded(chestPos)) return false;

        BlockEntity be = level.getBlockEntity(chestPos);
        if (!EarthlingInventory.isEligibleStorageContainer(level, chestPos, be)) return false;

        List<ItemStack> remaining = new ArrayList<>();
        boolean insertedAny = false;

        for (ItemStack stack : carried) {
            if (stack.isEmpty()) continue;
            ItemStack rem = insertIntoChest(level, chestPos, be, stack.copy());
            if (rem.getCount() < stack.getCount()) {
                insertedAny = true;
            }
            if (!rem.isEmpty()) {
                remaining.add(rem);
            }
        }

        earthling.setCarriedStorageItems(remaining);
        if (insertedAny) {
            earthling.swing(InteractionHand.MAIN_HAND);
            level.playSound(null, chestPos, SoundEvents.CHEST_CLOSE, SoundSource.BLOCKS, 0.5f, 1.05f);
            StationCopperBoostService.tryConsumeBoostCharge(level, earthling, chestPos);
            if (remaining.isEmpty() && level.random.nextInt(4) == 0) {
                earthling.showSpeechBubble("Sorted into storage!", EarthlingEntity.SpeechStyle.NORMAL, 55);
            }
            return true;
        }
        return false;
    }

    private static boolean executePickupDrop(
            ServerLevel level,
            EarthlingEntity earthling,
            TaskSettings settings,
            StorageTarget target
    ) {
        WorkArea activeArea = earthling.resolveCurrentWorkArea(level);
        BlockPos origin = earthling.getWorkOrigin();
        int radius = settings != null ? settings.getBaseRadius() : 16;
        ZoneScan scan = scanStorageEnvironment(level, earthling, settings, origin, radius, activeArea);

        AABB pickupBox = new AABB(target.pos()).inflate(2.5);
        List<ItemEntity> drops = level.getEntitiesOfClass(ItemEntity.class, pickupBox,
                e -> e.isAlive() && !e.getItem().isEmpty());
        if (drops.isEmpty()) return false;

        int maxStacks = earthling.getEffectiveMaxHaulStacks();
        boolean pickedAny = false;
        for (ItemEntity itemEntity : drops) {
            if (earthling.getCarriedStorageItems().size() >= maxStacks) break;
            ItemStack stack = itemEntity.getItem();
            String itemId = StoragePlanner.resolveItemId(stack);
            StoragePlanner.StorageCategory cat = StoragePlanner.categorizeItem(stack);
            if (StoragePlanner.selectBestDestinationChest(scan.storageDescriptors(), itemId, cat, null) == null) {
                continue;
            }
            if (earthling.addCarriedStorageStack(stack.copy())) {
                itemEntity.discard();
                pickedAny = true;
            }
        }
        if (pickedAny) {
            earthling.swing(InteractionHand.MAIN_HAND);
            level.playSound(null, earthling.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.6f, 1.1f);
        }
        return pickedAny;
    }

    private static boolean executeExtractSource(
            ServerLevel level,
            EarthlingEntity earthling,
            TaskSettings settings,
            StorageTarget target
    ) {
        BlockPos srcPos = target.pos();
        if (!level.isLoaded(srcPos)) return false;
        BlockEntity be = level.getBlockEntity(srcPos);
        if (!EarthlingInventory.isEligibleStorageContainer(level, srcPos, be)) return false;

        WorkArea activeArea = earthling.resolveCurrentWorkArea(level);
        ZoneScan scan = scanStorageEnvironment(level, earthling, settings, earthling.getWorkOrigin(),
                settings != null ? settings.getBaseRadius() : 16, activeArea);
        if (scan.storageDescriptors().isEmpty()) return false;

        boolean extractedAny = extractBatch(level, srcPos, be, earthling, earthling.getEffectiveMaxHaulStacks(), stack -> {
            if (target.sourceAreaType() != null && StoragePlanner.isProtectedSupplyForWorkArea(target.sourceAreaType(), stack)) {
                return false;
            }
            String id = StoragePlanner.resolveItemId(stack);
            StoragePlanner.StorageCategory cat = StoragePlanner.categorizeItem(stack);
            return StoragePlanner.selectBestDestinationChest(scan.storageDescriptors(), id, cat, srcPos) != null;
        });

        if (extractedAny) {
            earthling.swing(InteractionHand.MAIN_HAND);
            level.playSound(null, srcPos, SoundEvents.CHEST_OPEN, SoundSource.BLOCKS, 0.5f, 1.0f);
        }
        return extractedAny;
    }

    private static boolean executeConsolidateExtract(
            ServerLevel level,
            EarthlingEntity earthling,
            StorageTarget target
    ) {
        BlockPos srcPos = target.pos();
        if (!level.isLoaded(srcPos)) return false;
        BlockEntity be = level.getBlockEntity(srcPos);
        if (!EarthlingInventory.isEligibleStorageContainer(level, srcPos, be)) return false;

        String wantedId = target.consolidateItemId();
        boolean extractedAny = extractBatch(level, srcPos, be, earthling, earthling.getEffectiveMaxHaulStacks(), stack ->
                wantedId == null || wantedId.isEmpty() || StoragePlanner.resolveItemId(stack).equals(wantedId));

        if (extractedAny) {
            earthling.swing(InteractionHand.MAIN_HAND);
            level.playSound(null, srcPos, SoundEvents.CHEST_OPEN, SoundSource.BLOCKS, 0.45f, 1.15f);
        }
        return extractedAny;
    }

    private static ZoneScan scanStorageEnvironment(
            ServerLevel level,
            EarthlingEntity earthling,
            TaskSettings settings,
            BlockPos origin,
            int radius,
            WorkArea activeArea
    ) {
        long now = level.getGameTime();
        UUID areaId = activeArea != null ? activeArea.getId() : null;
        CachedZoneScan cached = ZONE_SCAN_CACHE.get(earthling);
        if (cached != null
                && cached.level() == level
                && cached.radius() == radius
                && java.util.Objects.equals(cached.origin(), origin)
                && java.util.Objects.equals(cached.areaId(), areaId)
                && now >= cached.tick()
                && (now - cached.tick()) < ZONE_SCAN_CACHE_TTL_TICKS) {
            return cached.scan();
        }

        Map<BlockPos, StoragePlanner.ChestDescriptor> storageMap = new LinkedHashMap<>();
        List<SourceChestCandidate> sources = new ArrayList<>();
        Map<String, StoragePlanner.StorageCategory> categoryLookup = new HashMap<>();

        String dimId = level.dimension().location().toString();
        BlockPos earthlingLinkedChest = earthling.getLinkedChestPos();
        BlockPos canonicalLinked = (earthlingLinkedChest != null && dimId.equals(earthling.getLinkedChestDim()))
                ? StoragePlanner.canonicalChestPos(level, earthlingLinkedChest)
                : null;

        PlayerSettlement settlement = earthling.resolveOwnerSettlement(level);
        // Collect Storage Work Areas if activeArea is null so standalone/Base Sim still respects Storage zones
        List<BlockPos> scanPositions = discoverZoneChestPositions(level, settlement, origin, radius, activeArea);
        Set<BlockPos> seen = new HashSet<>();

        for (BlockPos rawPos : scanPositions) {
            BlockPos pos = StoragePlanner.canonicalChestPos(level, rawPos);
            if (!seen.add(pos) || !level.isLoaded(pos)) continue;

            BlockEntity be = level.getBlockEntity(pos);
            if (!EarthlingInventory.isEligibleStorageContainer(level, pos, be)) continue;

            String customName = (be instanceof Nameable nameable && nameable.hasCustomName())
                    ? nameable.getCustomName().getString()
                    : "";
            boolean insideActiveArea = isInsideWorkAreaMargin(activeArea, pos, dimId, 3, 2, 3);
            boolean isLinkedInput = StoragePlanner.shouldTreatLinkedChestAsInput(
                    activeArea != null ? activeArea.getType() : null,
                    insideActiveArea,
                    canonicalLinked != null && canonicalLinked.equals(pos)
            );
            StoragePlanner.ChestRole role = StoragePlanner.classifyChestRole(isLinkedInput, false, customName);
            double distSq = earthling.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);

            if (role == StoragePlanner.ChestRole.INPUT) {
                sources.add(new SourceChestCandidate(pos, null, distSq));
            } else {
                StoragePlanner.ChestDescriptor desc = buildChestDescriptor(level, pos, be, role, distSq, categoryLookup, activeArea);
                if (desc != null) {
                    storageMap.put(pos, desc);
                }
            }
        }

        // Also scan other settlement Work Area chests as external INPUT sources (with Smart Supply Protection)
        if (settings != null && settings.isStorageCollectWorkChests()) {
            if (settlement != null) {
                for (WorkArea area : settlement.getWorkAreas()) {
                    if (area.getType() == WorkAreaType.STORAGE) continue;
                    if (!dimId.equals(area.getDimension())) continue;
                    if (activeArea != null && area.getId().equals(activeArea.getId())) continue;

                    for (BlockPos areaChest : findWorkAreaChestPositions(level, settlement, area)) {
                        BlockPos canonical = StoragePlanner.canonicalChestPos(level, areaChest);
                        if (storageMap.containsKey(canonical) || !seen.add(canonical)) continue;
                        if (!level.isLoaded(canonical)) continue;

                        BlockEntity be = level.getBlockEntity(canonical);
                        if (!EarthlingInventory.isEligibleStorageContainer(level, canonical, be)) continue;

                        double distSq = earthling.distanceToSqr(canonical.getX() + 0.5, canonical.getY() + 0.5, canonical.getZ() + 0.5);
                        sources.add(new SourceChestCandidate(canonical, area.getType(), distSq));
                    }
                }
            }
        }

        ZoneScan result = new ZoneScan(new ArrayList<>(storageMap.values()), sources, categoryLookup);
        ZONE_SCAN_CACHE.put(earthling, new CachedZoneScan(now, level, origin.immutable(), radius, areaId, result));
        return result;
    }

    private static List<BlockPos> discoverZoneChestPositions(
            ServerLevel level,
            PlayerSettlement settlement,
            BlockPos origin,
            int radius,
            WorkArea activeArea
    ) {
        List<BlockPos> found = new ArrayList<>();
        if (activeArea != null && activeArea.getDimension().equals(level.dimension().location().toString())) {
            found.addAll(WorkAreaChestResolver.resolveAreaExplicitChests(settlement, activeArea));
        }
        BlockPos min;
        BlockPos max;
        if (activeArea != null && activeArea.getDimension().equals(level.dimension().location().toString())) {
            min = activeArea.getMinPos().offset(-3, -2, -3);
            max = activeArea.getMaxPos().offset(3, 3, 3);
        } else {
            min = origin.offset(-radius, -4, -radius);
            max = origin.offset(radius, 4, radius);
        }

        ChunkBlockEntityScanner.forEachInBox(level, min, max, (pos, be) -> {
            if (EarthlingInventory.isEligibleStorageContainer(level, pos, be)) {
                found.add(pos.immutable());
            }
        });
        return found;
    }

    private static List<BlockPos> findWorkAreaChestPositions(ServerLevel level, PlayerSettlement settlement, WorkArea area) {
        List<BlockPos> explicit = WorkAreaChestResolver.resolveAreaExplicitChests(settlement, area);
        if (!explicit.isEmpty()) {
            return explicit;
        }
        BlockPos min = area.getMinPos().offset(-3, -2, -3);
        BlockPos max = area.getMaxPos().offset(3, 3, 3);
        Set<BlockPos> found = new java.util.LinkedHashSet<>();
        ChunkBlockEntityScanner.forEachInBox(level, min, max, (pos, be) -> {
            if (EarthlingInventory.isEligibleStorageContainer(level, pos, be)) {
                found.add(StoragePlanner.canonicalChestPos(level, pos));
            }
        });
        return new ArrayList<>(found);
    }

    private static boolean isInsideWorkAreaMargin(WorkArea area, BlockPos pos, String dimId, int mx, int my, int mz) {
        if (area == null || pos == null || dimId == null || !dimId.equals(area.getDimension())) {
            return false;
        }
        BlockPos min = area.getMinPos();
        BlockPos max = area.getMaxPos();
        return pos.getX() >= min.getX() - mx && pos.getX() <= max.getX() + mx
                && pos.getY() >= min.getY() - my && pos.getY() <= max.getY() + my
                && pos.getZ() >= min.getZ() - mz && pos.getZ() <= max.getZ() + mz;
    }

    private static StoragePlanner.ChestDescriptor buildChestDescriptor(
            ServerLevel level,
            BlockPos pos,
            BlockEntity be,
            StoragePlanner.ChestRole role,
            double distSq,
            Map<String, StoragePlanner.StorageCategory> categoryLookup,
            WorkArea activeArea
    ) {
        Set<String> framedItems = StoragePlanner.collectAttachedFrameItemIds(level, pos);
        Set<StoragePlanner.StorageCategory> framedCategories = new HashSet<>();
        for (String fid : framedItems) {
            StoragePlanner.StorageCategory fc = StoragePlanner.categorizeByItemId(fid, false, false, false);
            framedCategories.add(fc);
        }
        if (activeArea != null) {
            StoragePlanner.StorageCategory override = activeArea.getChestCategoryOverrides().get(pos);
            if (override != null) {
                framedCategories.add(override);
            }
        }

        Map<String, Integer> itemCounts = new HashMap<>();
        Map<String, Integer> partialStackCounts = new HashMap<>();
        Set<StoragePlanner.StorageCategory> presentCategories = new HashSet<>();
        int emptySlots = 0;

        Container container = resolvePreferredContainer(level, pos, be);
        if (container != null) {
            for (int i = 0; i < container.getContainerSize(); i++) {
                ItemStack s = container.getItem(i);
                if (s.isEmpty()) {
                    emptySlots++;
                    continue;
                }
                String id = StoragePlanner.resolveItemId(s);
                StoragePlanner.StorageCategory cat = StoragePlanner.categorizeItem(s);
                categoryLookup.put(id, cat);
                presentCategories.add(cat);
                itemCounts.merge(id, s.getCount(), Integer::sum);
                if (s.getCount() < Math.min(container.getMaxStackSize(), s.getMaxStackSize())) {
                    partialStackCounts.merge(id, 1, Integer::sum);
                }
            }
        } else {
            IItemHandler handler = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, null);
            if (handler == null) return null;
            for (int i = 0; i < handler.getSlots(); i++) {
                ItemStack s = handler.getStackInSlot(i);
                if (s.isEmpty()) {
                    emptySlots++;
                    continue;
                }
                String id = StoragePlanner.resolveItemId(s);
                StoragePlanner.StorageCategory cat = StoragePlanner.categorizeItem(s);
                categoryLookup.put(id, cat);
                presentCategories.add(cat);
                itemCounts.merge(id, s.getCount(), Integer::sum);
                if (s.getCount() < Math.min(handler.getSlotLimit(i), s.getMaxStackSize())) {
                    partialStackCounts.merge(id, 1, Integer::sum);
                }
            }
        }

        return new StoragePlanner.ChestDescriptor(
                pos,
                role,
                framedItems,
                framedCategories,
                itemCounts,
                partialStackCounts,
                presentCategories,
                emptySlots,
                distSq
        );
    }

    private static boolean hasMovableItemForStorage(
            ServerLevel level,
            BlockPos srcPos,
            WorkAreaType sourceAreaType,
            List<StoragePlanner.ChestDescriptor> destinations
    ) {
        if (!level.isLoaded(srcPos)) return false;
        BlockEntity be = level.getBlockEntity(srcPos);
        if (be == null) return false;

        Container container = resolvePreferredContainer(level, srcPos, be);
        if (container != null) {
            for (int i = 0; i < container.getContainerSize(); i++) {
                ItemStack s = container.getItem(i);
                if (s.isEmpty()) continue;
                if (sourceAreaType != null && StoragePlanner.isProtectedSupplyForWorkArea(sourceAreaType, s)) continue;
                String id = StoragePlanner.resolveItemId(s);
                StoragePlanner.StorageCategory cat = StoragePlanner.categorizeItem(s);
                if (StoragePlanner.selectBestDestinationChest(destinations, id, cat, srcPos) != null) {
                    return true;
                }
            }
            return false;
        }

        IItemHandler handler = level.getCapability(Capabilities.ItemHandler.BLOCK, srcPos, null);
        if (handler != null) {
            for (int i = 0; i < handler.getSlots(); i++) {
                ItemStack s = handler.getStackInSlot(i);
                if (s.isEmpty()) continue;
                if (sourceAreaType != null && StoragePlanner.isProtectedSupplyForWorkArea(sourceAreaType, s)) continue;
                String id = StoragePlanner.resolveItemId(s);
                StoragePlanner.StorageCategory cat = StoragePlanner.categorizeItem(s);
                if (StoragePlanner.selectBestDestinationChest(destinations, id, cat, srcPos) != null) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean extractBatch(
            ServerLevel level,
            BlockPos srcPos,
            BlockEntity be,
            EarthlingEntity earthling,
            int maxStacks,
            java.util.function.Predicate<ItemStack> filter
    ) {
        boolean any = false;
        Container container = resolvePreferredContainer(level, srcPos, be);
        if (container != null) {
            for (int i = 0; i < container.getContainerSize() && earthling.getCarriedStorageItems().size() < maxStacks; i++) {
                ItemStack stack = container.getItem(i);
                if (stack.isEmpty() || !filter.test(stack)) continue;
                ItemStack taken = container.removeItem(i, stack.getCount());
                if (!taken.isEmpty()) {
                    earthling.addCarriedStorageStack(taken);
                    any = true;
                }
            }
            if (any) {
                container.setChanged();
                be.setChanged();
            }
            return any;
        }

        IItemHandler handler = level.getCapability(Capabilities.ItemHandler.BLOCK, srcPos, null);
        if (handler != null) {
            for (int i = 0; i < handler.getSlots() && earthling.getCarriedStorageItems().size() < maxStacks; i++) {
                ItemStack stack = handler.getStackInSlot(i);
                if (stack.isEmpty() || !filter.test(stack)) continue;
                ItemStack taken = handler.extractItem(i, stack.getCount(), false);
                if (!taken.isEmpty()) {
                    earthling.addCarriedStorageStack(taken);
                    any = true;
                }
            }
            if (any) {
                be.setChanged();
            }
        }
        return any;
    }

    private static ItemStack insertIntoChest(ServerLevel level, BlockPos pos, BlockEntity be, ItemStack stack) {
        Container container = resolvePreferredContainer(level, pos, be);
        if (container != null) {
            ItemStack rem = EarthlingInventory.insertIntoVanillaContainer(container, stack);
            container.setChanged();
            be.setChanged();
            return rem;
        }
        IItemHandler handler = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, null);
        if (handler != null) {
            ItemStack rem = ItemHandlerHelper.insertItemStacked(handler, stack, false);
            be.setChanged();
            return rem;
        }
        return stack;
    }

    private static Container resolvePreferredContainer(ServerLevel level, BlockPos pos, BlockEntity be) {
        if (level.getBlockState(pos).getBlock() instanceof ChestBlock || be instanceof ChestBlockEntity || be instanceof Container) {
            return EarthlingInventory.resolveChestContainer(level, pos, be);
        }
        return null;
    }

    private static AABB buildScanAabb(BlockPos origin, int radius, WorkArea activeArea) {
        if (activeArea != null) {
            return new AABB(activeArea.getMinPos()).minmax(new AABB(activeArea.getMaxPos())).inflate(1.5);
        }
        return new AABB(origin).inflate(radius, 4.0, radius);
    }
}

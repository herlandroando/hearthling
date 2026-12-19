package com.greenmine.hearthling.earthling.sim;

import com.greenmine.hearthling.item.MysticStaffItem;
import com.greenmine.hearthling.settlement.WorkAreaType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BrushItem;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.FlintAndSteelItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.ShearsItem;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.Tags;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Pure storage classification, sorting priority cascade, supply protection,
 * and anti-ping-pong consolidation planner for multi-chest storage management.
 */
public final class StoragePlanner {
    public enum StorageCategory {
        ORES_MINERALS,
        CROPS_FOOD,
        WOOD_NATURE,
        STONE_BLOCKS,
        MOB_LOOT,
        REDSTONE_UTILITY,
        TOOLS_GEAR,
        MISC
    }

    public enum ChestRole {
        INPUT,
        STORAGE,
        OVERFLOW
    }

    public record ChestDescriptor(
            BlockPos pos,
            ChestRole role,
            Set<String> framedItemIds,
            Set<StorageCategory> framedCategories,
            Map<String, Integer> itemCounts,
            Map<String, Integer> partialStackCounts,
            Set<StorageCategory> presentCategories,
            int emptySlots,
            double distSq
    ) {
        public boolean canAccept(String itemId) {
            if (emptySlots > 0) return true;
            return partialStackCounts != null && partialStackCounts.getOrDefault(itemId, 0) > 0;
        }
    }

    public record ConsolidationMove(
            BlockPos sourcePos,
            BlockPos targetPos,
            String itemId
    ) {}

    private StoragePlanner() {}

    public static String resolveItemId(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return "";
        ResourceLocation rl = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return rl != null ? rl.toString() : "";
    }

    public static StorageCategory categorizeItem(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return StorageCategory.MISC;
        String id = resolveItemId(stack);
        if (isGearStack(stack)) return StorageCategory.TOOLS_GEAR;
        if (stack.is(Tags.Items.ORES)
                || stack.is(Tags.Items.INGOTS)
                || stack.is(Tags.Items.GEMS)
                || stack.is(Tags.Items.RAW_MATERIALS)
                || stack.is(Tags.Items.NUGGETS)
                || stack.is(Tags.Items.DUSTS)) {
            return StorageCategory.ORES_MINERALS;
        }
        if (stack.has(DataComponents.FOOD)
                || stack.is(Tags.Items.CROPS)
                || stack.is(Tags.Items.SEEDS)) {
            return StorageCategory.CROPS_FOOD;
        }
        if (stack.is(ItemTags.LOGS)
                || stack.is(ItemTags.PLANKS)
                || stack.is(ItemTags.SAPLINGS)
                || stack.is(ItemTags.LEAVES)
                || stack.is(ItemTags.FLOWERS)) {
            return StorageCategory.WOOD_NATURE;
        }
        if (stack.is(Tags.Items.COBBLESTONES)
                || stack.is(Tags.Items.STONES)
                || stack.is(Tags.Items.SANDS)
                || stack.is(Tags.Items.GRAVELS)
                || stack.is(ItemTags.STONE_BRICKS)) {
            return StorageCategory.STONE_BLOCKS;
        }
        boolean isBlock = stack.getItem() instanceof BlockItem;
        return categorizeByItemId(id, stack.has(DataComponents.FOOD), isGearStack(stack), isBlock);
    }

    /**
     * Pure ID-based fallback categorizer usable in unit tests without full registry bootstrap.
     */
    public static StorageCategory categorizeByItemId(String itemId, boolean isFood, boolean isGear, boolean isBlock) {
        if (isGear) return StorageCategory.TOOLS_GEAR;
        String id = itemId == null ? "" : itemId.toLowerCase(Locale.ROOT);
        int colon = id.indexOf(':');
        String path = colon >= 0 ? id.substring(colon + 1) : id;

        if (path.contains("ore") || path.contains("ingot") || path.contains("raw_")
                || path.contains("nugget") || path.equals("diamond") || path.equals("emerald")
                || path.equals("coal") || path.equals("charcoal") || path.equals("amethyst_shard")
                || path.equals("quartz") || path.equals("lapis_lazuli") || path.equals("ancient_debris")
                || path.equals("netherite_scrap")) {
            return StorageCategory.ORES_MINERALS;
        }
        if (path.contains("redstone") || path.contains("repeater") || path.contains("comparator")
                || path.contains("piston") || path.contains("hopper") || path.contains("rail")
                || path.contains("observer") || path.contains("dropper") || path.contains("dispenser")
                || path.equals("torch") || path.equals("soul_torch") || path.equals("lantern")) {
            return StorageCategory.REDSTONE_UTILITY;
        }
        if (isFood || path.contains("seed") || path.equals("wheat") || path.equals("sugar_cane")
                || path.equals("nether_wart") || path.equals("cocoa_beans") || path.equals("pumpkin")
                || path.equals("melon") || path.equals("hay_block") || path.equals("egg")) {
            return StorageCategory.CROPS_FOOD;
        }
        if (path.contains("log") || path.contains("wood") || path.contains("plank")
                || path.contains("sapling") || path.contains("leaves") || path.contains("propagule")
                || path.equals("stick") || path.equals("bamboo") || path.equals("moss_block")
                || path.equals("vine")) {
            return StorageCategory.WOOD_NATURE;
        }
        if (path.equals("bone") || path.equals("rotten_flesh") || path.equals("string")
                || path.equals("gunpowder") || path.equals("spider_eye") || path.equals("ender_pearl")
                || path.equals("blaze_rod") || path.equals("slime_ball") || path.equals("feather")
                || path.equals("leather") || path.contains("wool") || path.equals("arrow")
                || path.equals("ghast_tear") || path.equals("phantom_membrane")) {
            return StorageCategory.MOB_LOOT;
        }
        if (isBlock || path.contains("stone") || path.contains("cobble") || path.contains("deepslate")
                || path.contains("dirt") || path.contains("sand") || path.contains("gravel")
                || path.contains("brick") || path.contains("netherrack") || path.contains("tuff")
                || path.contains("granite") || path.contains("diorite") || path.contains("andesite")
                || path.contains("terracotta") || path.contains("concrete") || path.contains("glass")) {
            return StorageCategory.STONE_BLOCKS;
        }
        if (path.contains("pickaxe") || path.contains("axe") || path.contains("shovel")
                || path.contains("hoe") || path.contains("sword") || path.contains("bow")
                || path.contains("helmet") || path.contains("chestplate") || path.contains("leggings")
                || path.contains("boots") || path.contains("shield") || path.contains("shears")
                || path.contains("capture_orb")) {
            return StorageCategory.TOOLS_GEAR;
        }
        return StorageCategory.MISC;
    }

    public static boolean isGearStack(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        Item item = stack.getItem();
        return item instanceof TieredItem
                || item instanceof ProjectileWeaponItem
                || item instanceof ArmorItem
                || item instanceof ShieldItem
                || item instanceof ShearsItem
                || item instanceof FlintAndSteelItem
                || item instanceof FishingRodItem
                || item instanceof BrushItem
                || item instanceof MysticStaffItem
                || stack.isDamageableItem()
                || resolveItemId(stack).endsWith("mob_capture_orb")
                || resolveItemId(stack).endsWith("mystic_staff");
    }

    public static boolean isInputChestName(String customName) {
        if (customName == null || customName.isBlank()) return false;
        String lower = customName.trim().toLowerCase(Locale.ROOT);
        return lower.contains("input")
                || lower.contains("inbox")
                || lower.contains("dropoff")
                || lower.contains("drop-off")
                || lower.contains("dump");
    }

    public static boolean isOverflowChestName(String customName) {
        if (customName == null || customName.isBlank()) return false;
        String lower = customName.trim().toLowerCase(Locale.ROOT);
        return lower.contains("overflow") || lower.contains("misc");
    }

    public static ChestRole classifyChestRole(boolean isStorageManagerLinkedChest, boolean isExternalWorkAreaChest, String customName) {
        if (isExternalWorkAreaChest || isStorageManagerLinkedChest || isInputChestName(customName)) {
            return ChestRole.INPUT;
        }
        if (isOverflowChestName(customName)) {
            return ChestRole.OVERFLOW;
        }
        return ChestRole.STORAGE;
    }

    /**
     * Prevents an auto-linked chest inside a {@link WorkAreaType#STORAGE} zone from being forced
     * into {@link ChestRole#INPUT} unless it is explicitly named as an input/dropoff chest.
     */
    public static boolean shouldTreatLinkedChestAsInput(
            WorkAreaType activeAreaType,
            boolean insideActiveArea,
            boolean matchesEarthlingLinkedChest
    ) {
        if (!matchesEarthlingLinkedChest) return false;
        return !(activeAreaType == WorkAreaType.STORAGE && insideActiveArea);
    }

    /**
     * Smart Supply Protection for external Work Area chests: prevents the Storage Manager from stealing
     * tools, seeds, saplings, fuel, raw cookables, barn supplies, torches, or building blocks.
     */
    public static boolean isProtectedSupplyForWorkArea(WorkAreaType areaType, ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        if (isGearStack(stack)) return true;

        String id = resolveItemId(stack);
        boolean isFood = stack.has(DataComponents.FOOD);
        boolean isSeedItem = SeedCompatHelper.isCandidateSeedStack(stack);
        boolean isSapling = stack.is(ItemTags.SAPLINGS) || stack.is(Items.MANGROVE_PROPAGULE);
        boolean isFuel = stack.getBurnTime(null) > 0;
        boolean isTorch = stack.is(Items.TORCH) || stack.is(Items.SOUL_TORCH);
        boolean isSolidBlock = stack.getItem() instanceof BlockItem bi
                && bi.getBlock().defaultBlockState().blocksMotion();

        return isProtectedSupplyByFacts(areaType, id, true, isSeedItem, isSapling, isFuel, isFood, isTorch, isSolidBlock);
    }

    public static boolean isProtectedSupplyByFacts(
            WorkAreaType areaType,
            String itemId,
            boolean alreadyCheckedGear,
            boolean isSeedItem,
            boolean isSapling,
            boolean isFuel,
            boolean isFood,
            boolean isTorch,
            boolean isSolidBlock
    ) {
        String id = itemId == null ? "" : itemId.toLowerCase(Locale.ROOT);
        if (!alreadyCheckedGear) {
            if (id.contains("pickaxe") || id.contains("axe") || id.contains("shovel")
                    || id.contains("hoe") || id.contains("sword") || id.contains("bow")
                    || id.contains("shears") || id.contains("shield") || id.contains("capture_orb")
                    || id.contains("fishing_rod")) {
                return true;
            }
        }
        if (areaType == null) return false;

        return switch (areaType) {
            case FARM -> isSeedItem
                    || id.equals("minecraft:bone_meal")
                    || id.equals("minecraft:nether_wart")
                    || id.equals("minecraft:cocoa_beans")
                    || id.endsWith("_seeds");
            case FORESTRY -> isSapling
                    || id.equals("minecraft:bone_meal")
                    || id.endsWith("_sapling")
                    || id.equals("minecraft:mangrove_propagule");
            case COOK -> {
                if (isFuel || id.equals("minecraft:coal") || id.equals("minecraft:charcoal")
                        || id.equals("minecraft:blaze_rod") || id.equals("minecraft:lava_bucket")) {
                    yield true;
                }
                // Protect raw meats/potatoes waiting to be cooked, while letting ores go to Blacksmith & meals go to Storage
                if (id.equals("minecraft:beef")
                        || id.equals("minecraft:porkchop") || id.equals("minecraft:chicken")
                        || id.equals("minecraft:mutton") || id.equals("minecraft:rabbit")
                        || id.equals("minecraft:cod") || id.equals("minecraft:salmon")
                        || id.equals("minecraft:potato") || id.equals("minecraft:kelp")) {
                    yield true;
                }
                yield false;
            }
            case BLACKSMITH -> {
                if (isFuel || id.equals("minecraft:coal") || id.equals("minecraft:charcoal")
                        || id.equals("minecraft:blaze_rod") || id.equals("minecraft:lava_bucket")) {
                    yield true;
                }
                if (id.startsWith("minecraft:raw_") || id.endsWith("_ore")
                        || id.equals("minecraft:ancient_debris")
                        || id.endsWith("_ingot") || id.endsWith("_nugget")
                        || id.equals("minecraft:stick") || id.equals("minecraft:cobblestone")
                        || id.equals("minecraft:diamond") || id.equals("minecraft:netherite_scrap")) {
                    yield true;
                }
                yield false;
            }
            case BARN -> id.equals("minecraft:bucket")
                    || id.equals("minecraft:wheat")
                    || id.equals("minecraft:carrot")
                    || id.equals("minecraft:potato")
                    || id.equals("minecraft:beetroot")
                    || id.equals("minecraft:wheat_seeds")
                    || id.equals("minecraft:hay_block");
            case BUILDING -> isTorch || isFood || isSolidBlock
                    || id.equals("minecraft:torch") || id.equals("minecraft:soul_torch");
            case GUARD -> isFood || id.equals("minecraft:arrow") || id.endsWith("_arrow");
            case STORAGE -> false;
            case SHRINE -> id.equals("minecraft:copper_ingot")
                    || id.equals("minecraft:raw_copper")
                    || id.equals("minecraft:copper_block")
                    || id.contains("copper_ingot")
                    || id.contains("bronze_ingot")
                    || id.equals("minecraft:amethyst_shard")
                    || id.equals("minecraft:redstone")
                    || id.equals("minecraft:lapis_lazuli")
                    || id.equals("minecraft:gold_ingot");
            case FISHING -> id.contains("fishing_rod");
        };
    }

    /**
     * Priority cascade for choosing where an item should be stored among candidate storage chests:
     * 1 = Attached Item Frame exact item match
     * 2 = Chest already containing this item
     * 3 = Chest with matching framed or present StorageCategory
     * 4 = Non-empty normal storage chest with free slots
     * 5 = Empty normal storage chest (preserved until needed)
     * 6 = Named Overflow / Misc chest
     */
    public static int tierForItem(ChestDescriptor chest, String itemId, StorageCategory category) {
        if (chest == null || chest.role() == ChestRole.INPUT) return 999;
        if (chest.framedItemIds() != null && chest.framedItemIds().contains(itemId)) {
            return 1;
        }
        if (chest.itemCounts() != null && chest.itemCounts().getOrDefault(itemId, 0) > 0) {
            return 2;
        }
        boolean framedCatMatch = chest.framedCategories() != null && chest.framedCategories().contains(category);
        boolean presentCatMatch = chest.role() == ChestRole.STORAGE
                && chest.presentCategories() != null && chest.presentCategories().contains(category);
        if (framedCatMatch || presentCatMatch) {
            return 3;
        }
        if (chest.role() == ChestRole.STORAGE) {
            boolean isEmpty = chest.itemCounts() == null || chest.itemCounts().isEmpty();
            return isEmpty ? 5 : 4;
        }
        return 6;
    }

    public static ChestDescriptor selectBestDestinationChest(
            List<ChestDescriptor> chests,
            String itemId,
            StorageCategory category,
            BlockPos excludedSourcePos
    ) {
        if (chests == null || chests.isEmpty()) return null;
        ChestDescriptor best = null;
        int bestTier = Integer.MAX_VALUE;
        boolean bestHasPartial = false;

        for (ChestDescriptor chest : chests) {
            if (chest.role() == ChestRole.INPUT) continue;
            if (excludedSourcePos != null && excludedSourcePos.equals(chest.pos())) continue;
            if (!chest.canAccept(itemId)) continue;

            int tier = tierForItem(chest, itemId, category);
            boolean hasPartial = chest.partialStackCounts() != null && chest.partialStackCounts().getOrDefault(itemId, 0) > 0;

            if (best == null
                    || tier < bestTier
                    || (tier == bestTier && hasPartial && !bestHasPartial)
                    || (tier == bestTier && hasPartial == bestHasPartial && chest.distSq() < best.distSq())) {
                best = chest;
                bestTier = tier;
                bestHasPartial = hasPartial;
            }
        }
        return best;
    }

    /**
     * Finds a strictly improving consolidation or partial-stack-merge move inside storage chests,
     * guaranteed not to ping-pong between equal-priority chests.
     */
    public static ConsolidationMove findConsolidationMove(
            List<ChestDescriptor> chests,
            Map<String, StorageCategory> categoryLookup
    ) {
        if (chests == null || chests.size() < 2) return null;

        List<ChestDescriptor> storageOnly = new ArrayList<>();
        for (ChestDescriptor c : chests) {
            if (c.role() != ChestRole.INPUT) {
                storageOnly.add(c);
            }
        }
        storageOnly.sort(Comparator.comparingDouble(ChestDescriptor::distSq));

        for (ChestDescriptor src : storageOnly) {
            if (src.itemCounts() == null || src.itemCounts().isEmpty()) continue;

            for (Map.Entry<String, Integer> entry : src.itemCounts().entrySet()) {
                String itemId = entry.getKey();
                int srcTotal = entry.getValue();
                if (srcTotal <= 0) continue;
                // Never move items out of a chest explicitly framed for that item unless merging into another framed chest
                boolean srcFramedForItem = src.framedItemIds() != null && src.framedItemIds().contains(itemId);
                StorageCategory cat = categoryLookup.getOrDefault(itemId, StorageCategory.MISC);
                int srcTier = tierForItem(src, itemId, cat);

                // 1. Strictly higher-priority destination (e.g., move from generic/overflow into Item-Frame or matching chest)
                if (!srcFramedForItem) {
                    ChestDescriptor better = null;
                    int betterTier = srcTier;
                    for (ChestDescriptor dst : storageOnly) {
                        if (dst.pos().equals(src.pos()) || !dst.canAccept(itemId)) continue;
                        int dstTier = tierForItem(dst, itemId, cat);
                        // Avoid splitting a category chest (tier 2) into a tier 2 unless merging partials (handled below)
                        if (dstTier < betterTier && !(srcTier == 2 && dstTier == 2)) {
                            betterTier = dstTier;
                            better = dst;
                        }
                    }
                    if (better != null) {
                        return new ConsolidationMove(src.pos(), better.pos(), itemId);
                    }
                }

                // 2. Merge split partial stacks across two chests that both hold partial stacks of the same item
                int srcPartials = src.partialStackCounts() != null ? src.partialStackCounts().getOrDefault(itemId, 0) : 0;
                if (srcPartials <= 0) continue;
                for (ChestDescriptor dst : storageOnly) {
                    if (dst.pos().equals(src.pos())) continue;
                    int dstPartials = dst.partialStackCounts() != null ? dst.partialStackCounts().getOrDefault(itemId, 0) : 0;
                    if (dstPartials <= 0) continue;

                    int dstTotal = dst.itemCounts().getOrDefault(itemId, 0);
                    int dstTier = tierForItem(dst, itemId, cat);
                    if (dstTier > srcTier) continue;

                    boolean dstWins = dstTier < srcTier
                            || dstTotal > srcTotal
                            || (dstTotal == srcTotal && compareBlockPos(dst.pos(), src.pos()) < 0);
                    if (dstWins) {
                        return new ConsolidationMove(src.pos(), dst.pos(), itemId);
                    }
                }
            }
        }
        return null;
    }

    public static int compareBlockPos(BlockPos a, BlockPos b) {
        int cmp = Integer.compare(a.getX(), b.getX());
        if (cmp != 0) return cmp;
        cmp = Integer.compare(a.getY(), b.getY());
        if (cmp != 0) return cmp;
        return Integer.compare(a.getZ(), b.getZ());
    }

    /**
     * Collapses a double chest's two block halves into one deterministic canonical BlockPos.
     */
    public static BlockPos canonicalChestPos(Level level, BlockPos pos) {
        if (level == null || pos == null) return pos;
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof ChestBlock && state.hasProperty(ChestBlock.TYPE)) {
            ChestType type = state.getValue(ChestBlock.TYPE);
            if (type != ChestType.SINGLE) {
                Direction dir = ChestBlock.getConnectedDirection(state);
                BlockPos other = pos.relative(dir);
                if (level.getBlockState(other).getBlock() == state.getBlock()) {
                    return compareBlockPos(pos, other) <= 0 ? pos.immutable() : other.immutable();
                }
            }
        }
        return pos.immutable();
    }

    public static List<BlockPos> getChestBlockPositions(Level level, BlockPos canonicalPos) {
        if (level == null || canonicalPos == null) return List.of();
        BlockState state = level.getBlockState(canonicalPos);
        if (state.getBlock() instanceof ChestBlock && state.hasProperty(ChestBlock.TYPE)) {
            ChestType type = state.getValue(ChestBlock.TYPE);
            if (type != ChestType.SINGLE) {
                Direction dir = ChestBlock.getConnectedDirection(state);
                BlockPos other = canonicalPos.relative(dir);
                if (level.getBlockState(other).getBlock() == state.getBlock()) {
                    return List.of(canonicalPos.immutable(), other.immutable());
                }
            }
        }
        return List.of(canonicalPos.immutable());
    }

    public static Set<String> collectAttachedFrameItemIds(Level level, BlockPos canonicalChestPos) {
        Set<String> result = new HashSet<>();
        for (BlockPos blockPos : getChestBlockPositions(level, canonicalChestPos)) {
            AABB box = new AABB(blockPos).inflate(0.85);
            for (ItemFrame frame : level.getEntitiesOfClass(ItemFrame.class, box)) {
                BlockPos attachedBlock = frame.getPos().relative(frame.getDirection().getOpposite());
                if (attachedBlock.equals(blockPos)) {
                    ItemStack displayed = frame.getItem();
                    if (!displayed.isEmpty()) {
                        String id = resolveItemId(displayed);
                        if (!id.isEmpty()) {
                            result.add(id);
                        }
                    }
                }
            }
        }
        return result;
    }

    public static StorageCategory dominantCategory(Map<String, Integer> itemCounts, Map<String, StorageCategory> categories) {
        if (itemCounts == null || itemCounts.isEmpty()) return null;
        int[] totals = new int[StorageCategory.values().length];
        for (Map.Entry<String, Integer> e : itemCounts.entrySet()) {
            StorageCategory c = categories.getOrDefault(e.getKey(), StorageCategory.MISC);
            totals[c.ordinal()] += Math.max(1, e.getValue());
        }
        StorageCategory best = null;
        int bestCount = 0;
        for (StorageCategory c : StorageCategory.values()) {
            if (totals[c.ordinal()] > bestCount) {
                bestCount = totals[c.ordinal()];
                best = c;
            }
        }
        return best;
    }
}

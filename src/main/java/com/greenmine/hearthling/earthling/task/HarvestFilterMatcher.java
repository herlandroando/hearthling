package com.greenmine.hearthling.earthling.task;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Compiled whitelist matcher for Earthling harvest filtering.
 * Supports "block:<id>", "item:<id>", and "tag:<id>" entries.
 * When active, broken blocks/drops not matching any rule are voided instead of stored or dropped.
 */
public final class HarvestFilterMatcher {
    private final Set<Block> allowedBlocks;
    private final Set<Item> allowedItems;
    private final Set<TagKey<Block>> blockTags;
    private final Set<TagKey<Item>> itemTags;

    private HarvestFilterMatcher(
            Set<Block> allowedBlocks,
            Set<Item> allowedItems,
            Set<TagKey<Block>> blockTags,
            Set<TagKey<Item>> itemTags
    ) {
        this.allowedBlocks = allowedBlocks;
        this.allowedItems = allowedItems;
        this.blockTags = blockTags;
        this.itemTags = itemTags;
    }

    public static HarvestFilterMatcher empty() {
        return new HarvestFilterMatcher(Set.of(), Set.of(), Set.of(), Set.of());
    }

    public static HarvestFilterMatcher compile(List<String> rules) {
        if (rules == null || rules.isEmpty()) {
            return empty();
        }
        Set<Block> blocks = new HashSet<>();
        Set<Item> items = new HashSet<>();
        Set<TagKey<Block>> bTags = new HashSet<>();
        Set<TagKey<Item>> iTags = new HashSet<>();

        for (String raw : rules) {
            if (raw == null || raw.isBlank()) continue;
            String entry = raw.trim();
            if (entry.startsWith("tag:")) {
                ResourceLocation rl = ResourceLocation.tryParse(entry.substring(4));
                if (rl == null) continue;
                TagKey<Block> bKey = TagKey.create(Registries.BLOCK, rl);
                TagKey<Item> iKey = TagKey.create(Registries.ITEM, rl);
                bTags.add(bKey);
                iTags.add(iKey);
                for (Holder<Block> holder : BuiltInRegistries.BLOCK.getTagOrEmpty(bKey)) {
                    Block b = holder.value();
                    if (b != null && b != Blocks.AIR) {
                        blocks.add(b);
                        Item asItem = b.asItem();
                        if (asItem != Items.AIR) items.add(asItem);
                    }
                }
                for (Holder<Item> holder : BuiltInRegistries.ITEM.getTagOrEmpty(iKey)) {
                    Item it = holder.value();
                    if (it != null && it != Items.AIR) {
                        items.add(it);
                    }
                }
            } else if (entry.startsWith("item:")) {
                ResourceLocation rl = ResourceLocation.tryParse(entry.substring(5));
                if (rl != null && BuiltInRegistries.ITEM.containsKey(rl)) {
                    Item it = BuiltInRegistries.ITEM.get(rl);
                    if (it != null && it != Items.AIR) {
                        items.add(it);
                        Block b = Block.byItem(it);
                        if (b != Blocks.AIR) {
                            blocks.add(b);
                            ResourceLocation blockRl = BuiltInRegistries.BLOCK.getKey(b);
                            if (blockRl != null) {
                                addEquivalentBlocks(blockRl.toString(), blocks, items);
                            }
                        }
                    }
                }
            } else {
                String idStr = entry.startsWith("block:") ? entry.substring(6) : entry;
                ResourceLocation rl = ResourceLocation.tryParse(idStr);
                if (rl == null) continue;
                addEquivalentBlocks(idStr, blocks, items);
                if (BuiltInRegistries.ITEM.containsKey(rl)) {
                    Item it = BuiltInRegistries.ITEM.get(rl);
                    if (it != null && it != Items.AIR) {
                        items.add(it);
                    }
                }
            }
        }

        return new HarvestFilterMatcher(
                Collections.unmodifiableSet(blocks),
                Collections.unmodifiableSet(items),
                Collections.unmodifiableSet(bTags),
                Collections.unmodifiableSet(iTags)
        );
    }

    /**
     * Pure-logic rule string matching helper (used for unit testing without registry bootstrap).
     */
    public static boolean matchesIdRules(List<String> rules, String blockId, String itemId, Set<String> tagIds) {
        if (rules == null || rules.isEmpty()) {
            return false;
        }
        for (String raw : rules) {
            if (raw == null || raw.isBlank()) continue;
            String entry = raw.trim();
            if (entry.startsWith("tag:")) {
                String t = entry.substring(4);
                if (tagIds != null && tagIds.contains(t)) return true;
            } else if (entry.startsWith("item:")) {
                String i = entry.substring(5);
                if (i.equals(itemId)) return true;
            } else {
                String id = entry.startsWith("block:") ? entry.substring(6) : entry;
                if (id.equals(blockId) || id.equals(itemId)) return true;
                for (String eq : MiningTaskPlanner.getEquivalentVeinBlockIds(id)) {
                    if (eq.equals(blockId) || eq.equals(itemId)) return true;
                }
            }
        }
        return false;
    }

    private static void addEquivalentBlocks(String blockId, Set<Block> blocks, Set<Item> items) {
        for (String candidateId : MiningTaskPlanner.getEquivalentVeinBlockIds(blockId)) {
            ResourceLocation rl = ResourceLocation.tryParse(candidateId);
            if (rl != null && BuiltInRegistries.BLOCK.containsKey(rl)) {
                Block b = BuiltInRegistries.BLOCK.get(rl);
                if (b != null && b != Blocks.AIR) {
                    blocks.add(b);
                    Item asItem = b.asItem();
                    if (asItem != Items.AIR) items.add(asItem);
                }
            }
        }
    }

    public Set<Block> getAllowedBlocks() {
        return allowedBlocks;
    }

    public boolean isEmpty() {
        return allowedBlocks.isEmpty() && allowedItems.isEmpty() && blockTags.isEmpty() && itemTags.isEmpty();
    }

    public boolean matchesBlock(BlockState state) {
        if (state == null || state.isAir()) return false;
        if (allowedBlocks.contains(state.getBlock())) return true;
        for (TagKey<Block> tag : blockTags) {
            if (state.is(tag)) return true;
        }
        return false;
    }

    public boolean matchesDropItem(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        if (allowedItems.contains(stack.getItem())) return true;
        for (TagKey<Item> tag : itemTags) {
            if (stack.is(tag)) return true;
        }
        return false;
    }

    public boolean matchesBlockOrDrops(BlockState brokenState, List<ItemStack> drops) {
        if (matchesBlock(brokenState)) {
            return true;
        }
        if (drops != null) {
            for (ItemStack drop : drops) {
                if (matchesDropItem(drop)) {
                    return true;
                }
            }
        }
        return false;
    }
}

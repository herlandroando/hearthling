package com.greenmine.hearthling.settlement;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * Filter specifying which cooked/smelted/prepared output item IDs an Earthling
 * should cook (whitelist or blacklist). Empty item set in WHITELIST mode represents ANY.
 */
public final class CookItemFilter {
    public enum FilterMode {
        WHITELIST,
        BLACKLIST
    }

    public static final CookItemFilter ANY = new CookItemFilter(Set.of(), FilterMode.WHITELIST);

    private final Set<String> itemIds;
    private final FilterMode mode;

    private CookItemFilter(Set<String> itemIds, FilterMode mode) {
        this.mode = mode != null ? mode : FilterMode.WHITELIST;
        if (itemIds == null || itemIds.isEmpty()) {
            this.itemIds = Set.of();
        } else {
            Set<String> normalized = new LinkedHashSet<>();
            for (String id : itemIds) {
                String norm = normalizeId(id);
                if (!norm.isEmpty()) {
                    normalized.add(norm);
                }
            }
            this.itemIds = Collections.unmodifiableSet(normalized);
        }
    }

    public static CookItemFilter of(Collection<String> itemIds, FilterMode mode) {
        FilterMode effectiveMode = mode != null ? mode : FilterMode.WHITELIST;
        if ((itemIds == null || itemIds.isEmpty()) && effectiveMode == FilterMode.WHITELIST) {
            return ANY;
        }
        Set<String> cleaned = new LinkedHashSet<>();
        if (itemIds != null) {
            for (String id : itemIds) {
                String norm = normalizeId(id);
                if (!norm.isEmpty()) {
                    cleaned.add(norm);
                }
            }
        }
        if (cleaned.isEmpty() && effectiveMode == FilterMode.WHITELIST) {
            return ANY;
        }
        return new CookItemFilter(cleaned, effectiveMode);
    }

    public static CookItemFilter ofWhitelist(Collection<String> itemIds) {
        return of(itemIds, FilterMode.WHITELIST);
    }

    public static CookItemFilter ofBlacklist(Collection<String> itemIds) {
        return of(itemIds, FilterMode.BLACKLIST);
    }

    public boolean isAny() {
        return itemIds.isEmpty();
    }

    /**
     * Returns true only when the filter is in WHITELIST mode with at least one explicit item ID.
     */
    public boolean isExplicitWhitelist() {
        return !itemIds.isEmpty() && mode == FilterMode.WHITELIST;
    }

    public FilterMode getMode() {
        return mode;
    }

    public boolean isBlacklist() {
        return mode == FilterMode.BLACKLIST;
    }

    public Set<String> getItemIds() {
        return itemIds;
    }

    public boolean containsItemId(String itemId) {
        String norm = normalizeId(itemId);
        return !norm.isEmpty() && itemIds.contains(norm);
    }

    public CookItemFilter withToggledItemId(String itemId) {
        String norm = normalizeId(itemId);
        if (norm.isEmpty()) return this;
        Set<String> next = new LinkedHashSet<>(itemIds);
        if (!next.remove(norm)) {
            next.add(norm);
        }
        return of(next, mode);
    }

    public CookItemFilter withMode(FilterMode nextMode) {
        FilterMode effective = nextMode != null ? nextMode : FilterMode.WHITELIST;
        if (effective == this.mode) return this;
        return of(itemIds, effective);
    }

    public boolean matchesOutputItemId(String itemId) {
        String norm = normalizeId(itemId);
        if (norm.isEmpty()) return false;
        if (itemIds.isEmpty()) return true;
        boolean listed = itemIds.contains(norm);
        return mode == FilterMode.BLACKLIST ? !listed : listed;
    }

    public boolean matchesOutputStack(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        if (itemIds.isEmpty()) return true;
        ResourceLocation key = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (key == null) return false;
        return matchesOutputItemId(key.toString());
    }

    public String getDisplayName() {
        return getDisplayName("Any Dish");
    }

    public String getDisplayName(String emptyLabel) {
        if (itemIds.isEmpty()) {
            return (emptyLabel == null || emptyLabel.isBlank()) ? "Any" : emptyLabel;
        }
        String prefix = mode == FilterMode.BLACKLIST ? "No " : "";
        String firstId = itemIds.iterator().next();
        String firstLabel = resolveItemLabel(firstId);
        int extra = itemIds.size() - 1;
        return prefix + (extra > 0 ? (firstLabel + " +" + extra) : firstLabel);
    }

    public ListTag toNbtList() {
        ListTag list = new ListTag();
        for (String id : itemIds) {
            list.add(StringTag.valueOf(id));
        }
        return list;
    }

    public static CookItemFilter fromNbtList(ListTag list, boolean isBlacklist) {
        FilterMode mode = isBlacklist ? FilterMode.BLACKLIST : FilterMode.WHITELIST;
        if (list == null || list.isEmpty()) {
            return mode == FilterMode.BLACKLIST ? new CookItemFilter(Set.of(), FilterMode.BLACKLIST) : ANY;
        }
        Set<String> ids = new LinkedHashSet<>();
        for (int i = 0; i < list.size(); i++) {
            String norm = normalizeId(list.getString(i));
            if (!norm.isEmpty()) {
                ids.add(norm);
            }
        }
        return of(ids, mode);
    }

    private static String resolveItemLabel(String itemId) {
        ResourceLocation rl = ResourceLocation.tryParse(itemId);
        if (rl != null) {
            Item item = BuiltInRegistries.ITEM.get(rl);
            if (item != Items.AIR) {
                return item.getDescription().getString();
            }
            return rl.getPath().replace('_', ' ');
        }
        return itemId;
    }

    private static String normalizeId(String raw) {
        if (raw == null) return "";
        String trimmed = raw.trim().toLowerCase(Locale.ROOT);
        if (trimmed.isEmpty()) return "";
        ResourceLocation rl = ResourceLocation.tryParse(trimmed);
        return rl != null ? rl.toString() : "";
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof CookItemFilter other)) return false;
        return mode == other.mode && Objects.equals(itemIds, other.itemIds);
    }

    @Override
    public int hashCode() {
        return Objects.hash(itemIds, mode);
    }

    @Override
    public String toString() {
        return "CookItemFilter[mode=" + mode + ", ids=" + itemIds + "]";
    }
}

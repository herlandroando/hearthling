package com.greenmine.hearthling.settlement;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Per-Farm Work Area crop/seed filter specifying which seed item ID(s) an Earthling
 * should plant in that zone. Empty set represents ANY plantable seed (vanilla or modded).
 */
public final class FarmCropFilter {
    public static final FarmCropFilter ANY = new FarmCropFilter(Set.of());
    public static final FarmCropFilter WHEAT = ofSingleSeed("minecraft:wheat_seeds");
    public static final FarmCropFilter CARROTS = ofSingleSeed("minecraft:carrot");
    public static final FarmCropFilter POTATOES = ofSingleSeed("minecraft:potato");
    public static final FarmCropFilter BEETROOT = ofSingleSeed("minecraft:beetroot_seeds");
    public static final FarmCropFilter MELON = ofSingleSeed("minecraft:melon_seeds");
    public static final FarmCropFilter PUMPKIN = ofSingleSeed("minecraft:pumpkin_seeds");
    public static final FarmCropFilter SUGAR_CANE = ofSingleSeed("minecraft:sugar_cane");
    public static final FarmCropFilter NETHER_WART = ofSingleSeed("minecraft:nether_wart");
    public static final FarmCropFilter SWEET_BERRIES = ofSingleSeed("minecraft:sweet_berries");

    private static final Map<String, FarmCropFilter> LEGACY_BY_NAME = Map.of(
            "ANY", ANY,
            "WHEAT", WHEAT,
            "CARROTS", CARROTS,
            "POTATOES", POTATOES,
            "BEETROOT", BEETROOT,
            "MELON", MELON,
            "PUMPKIN", PUMPKIN,
            "SUGAR_CANE", SUGAR_CANE,
            "NETHER_WART", NETHER_WART,
            "SWEET_BERRIES", SWEET_BERRIES
    );

    private final Set<String> allowedSeedItemIds;

    private FarmCropFilter(Set<String> allowedSeedItemIds) {
        if (allowedSeedItemIds == null || allowedSeedItemIds.isEmpty()) {
            this.allowedSeedItemIds = Set.of();
        } else {
            Set<String> normalized = new LinkedHashSet<>();
            for (String id : allowedSeedItemIds) {
                String norm = normalizeId(id);
                if (!norm.isEmpty()) {
                    normalized.add(norm);
                }
            }
            this.allowedSeedItemIds = Collections.unmodifiableSet(normalized);
        }
    }

    public static FarmCropFilter ofSingleSeed(String itemId) {
        String norm = normalizeId(itemId);
        return norm.isEmpty() ? ANY : new FarmCropFilter(Set.of(norm));
    }

    public static FarmCropFilter ofSeedIds(Collection<String> itemIds) {
        if (itemIds == null || itemIds.isEmpty()) {
            return ANY;
        }
        Set<String> cleaned = new LinkedHashSet<>();
        for (String id : itemIds) {
            String norm = normalizeId(id);
            if (!norm.isEmpty()) {
                cleaned.add(norm);
            }
        }
        return cleaned.isEmpty() ? ANY : new FarmCropFilter(cleaned);
    }

    public boolean isAny() {
        return allowedSeedItemIds.isEmpty();
    }

    public Set<String> getAllowedSeedItemIds() {
        return allowedSeedItemIds;
    }

    public boolean containsSeedId(String itemId) {
        String norm = normalizeId(itemId);
        return !norm.isEmpty() && allowedSeedItemIds.contains(norm);
    }

    public FarmCropFilter withToggledSeedId(String itemId) {
        String norm = normalizeId(itemId);
        if (norm.isEmpty()) return this;
        Set<String> next = new LinkedHashSet<>(allowedSeedItemIds);
        if (!next.remove(norm)) {
            next.add(norm);
        }
        return next.isEmpty() ? ANY : new FarmCropFilter(next);
    }

    public boolean matchesSeedItemId(String itemId) {
        String norm = normalizeId(itemId);
        if (norm.isEmpty()) return false;
        if (isAny()) return true;
        return allowedSeedItemIds.contains(norm);
    }

    public String getDisplayName() {
        if (isAny()) {
            return "Any Seed";
        }
        String firstId = allowedSeedItemIds.iterator().next();
        String firstLabel = resolveSeedLabel(firstId);
        int extra = allowedSeedItemIds.size() - 1;
        return extra > 0 ? (firstLabel + " +" + extra) : firstLabel;
    }

    public static String resolveSeedLabel(String itemId) {
        String norm = normalizeId(itemId);
        if (norm.isEmpty()) return "Unknown";
        try {
            ResourceLocation rl = ResourceLocation.tryParse(norm);
            if (rl != null && BuiltInRegistries.ITEM.containsKey(rl)) {
                Item item = BuiltInRegistries.ITEM.get(rl);
                if (item != Items.AIR) {
                    return item.getDescription().getString();
                }
            }
        } catch (Throwable ignored) {
            // Pure unit test environment without registry bootstrap
        }
        int colon = norm.indexOf(':');
        String path = colon >= 0 ? norm.substring(colon + 1) : norm;
        String[] parts = path.split("_");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p.isEmpty()) continue;
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1));
        }
        return sb.isEmpty() ? norm : sb.toString();
    }

    public ListTag toNbtList() {
        ListTag list = new ListTag();
        for (String id : allowedSeedItemIds) {
            list.add(StringTag.valueOf(id));
        }
        return list;
    }

    public static FarmCropFilter fromNbtList(ListTag list) {
        if (list == null || list.isEmpty()) {
            return ANY;
        }
        Set<String> ids = new LinkedHashSet<>();
        for (int i = 0; i < list.size(); i++) {
            String s = normalizeId(list.getString(i));
            if (!s.isEmpty()) {
                ids.add(s);
            }
        }
        return ids.isEmpty() ? ANY : new FarmCropFilter(ids);
    }

    public static FarmCropFilter byNameOrAny(String name) {
        if (name == null || name.isBlank()) return ANY;
        String trimmed = name.trim();
        FarmCropFilter legacy = LEGACY_BY_NAME.get(trimmed.toUpperCase(Locale.ROOT));
        if (legacy != null) {
            return legacy;
        }
        if (trimmed.contains(":")) {
            return ofSingleSeed(trimmed);
        }
        return ANY;
    }

    public String toLegacyNameOrEmpty() {
        if (isAny()) return "ANY";
        for (Map.Entry<String, FarmCropFilter> entry : LEGACY_BY_NAME.entrySet()) {
            if (entry.getValue().equals(this)) {
                return entry.getKey();
            }
        }
        return "";
    }

    private static String normalizeId(String itemId) {
        if (itemId == null) return "";
        return itemId.trim().toLowerCase(Locale.ROOT);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof FarmCropFilter other)) return false;
        return Objects.equals(allowedSeedItemIds, other.allowedSeedItemIds);
    }

    @Override
    public int hashCode() {
        return Objects.hash(allowedSeedItemIds);
    }

    @Override
    public String toString() {
        return isAny() ? "ANY" : allowedSeedItemIds.toString();
    }
}

package com.greenmine.hearthling.settlement;

import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;

import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * Multi-select material-tier filter controlling which materials a Blacksmith Earthling
 * may consume for demand-driven crafting and Anvil repairs.
 */
public final class BlacksmithMaterialFilter {
    public enum MaterialTier {
        WOOD("Wood"),
        STONE("Stone"),
        IRON("Iron"),
        GOLD("Gold"),
        DIAMOND("Diamond"),
        NETHERITE("Netherite"),
        MODDED("Modded");

        private final String label;

        MaterialTier(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }

        public static MaterialTier byNameOrNull(String raw) {
            if (raw == null || raw.isBlank()) return null;
            try {
                return valueOf(raw.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ignored) {
                return null;
            }
        }
    }

    public static final BlacksmithMaterialFilter DEFAULT =
            new BlacksmithMaterialFilter(EnumSet.of(MaterialTier.STONE, MaterialTier.IRON));

    public static final BlacksmithMaterialFilter NONE =
            new BlacksmithMaterialFilter(EnumSet.noneOf(MaterialTier.class));

    private final Set<MaterialTier> allowedTiers;

    private BlacksmithMaterialFilter(Set<MaterialTier> tiers) {
        if (tiers == null || tiers.isEmpty()) {
            this.allowedTiers = Collections.emptySet();
        } else {
            this.allowedTiers = Collections.unmodifiableSet(EnumSet.copyOf(tiers));
        }
    }

    public static BlacksmithMaterialFilter of(Collection<MaterialTier> tiers) {
        if (tiers == null || tiers.isEmpty()) {
            return NONE;
        }
        EnumSet<MaterialTier> set = EnumSet.noneOf(MaterialTier.class);
        for (MaterialTier t : tiers) {
            if (t != null) set.add(t);
        }
        return set.isEmpty() ? NONE : new BlacksmithMaterialFilter(set);
    }

    public boolean isEmpty() {
        return allowedTiers.isEmpty();
    }

    public boolean allowsTier(MaterialTier tier) {
        return tier != null && allowedTiers.contains(tier);
    }

    public Set<MaterialTier> getAllowedTiers() {
        return allowedTiers;
    }

    public BlacksmithMaterialFilter withToggled(MaterialTier tier) {
        if (tier == null) return this;
        EnumSet<MaterialTier> next = allowedTiers.isEmpty()
                ? EnumSet.noneOf(MaterialTier.class)
                : EnumSet.copyOf(allowedTiers);
        if (!next.remove(tier)) {
            next.add(tier);
        }
        return of(next);
    }

    public String getShortLabel() {
        if (allowedTiers.isEmpty()) {
            return "None";
        }
        if (allowedTiers.size() == MaterialTier.values().length) {
            return "All";
        }
        if (allowedTiers.size() == 1) {
            return allowedTiers.iterator().next().getLabel();
        }
        return allowedTiers.size() + "/" + MaterialTier.values().length;
    }

    public String getDisplayName() {
        if (allowedTiers.isEmpty()) {
            return "None (Smelt Only)";
        }
        StringBuilder sb = new StringBuilder();
        for (MaterialTier t : MaterialTier.values()) {
            if (!allowedTiers.contains(t)) continue;
            if (sb.length() > 0) sb.append(", ");
            sb.append(t.getLabel());
        }
        return sb.toString();
    }

    public ListTag toNbtList() {
        ListTag list = new ListTag();
        for (MaterialTier t : MaterialTier.values()) {
            if (allowedTiers.contains(t)) {
                list.add(StringTag.valueOf(t.name()));
            }
        }
        return list;
    }

    public static BlacksmithMaterialFilter fromNbtList(ListTag list) {
        if (list == null) {
            return DEFAULT;
        }
        EnumSet<MaterialTier> set = EnumSet.noneOf(MaterialTier.class);
        for (int i = 0; i < list.size(); i++) {
            MaterialTier tier = MaterialTier.byNameOrNull(list.getString(i));
            if (tier != null) {
                set.add(tier);
            }
        }
        return of(set);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof BlacksmithMaterialFilter other)) return false;
        return Objects.equals(allowedTiers, other.allowedTiers);
    }

    @Override
    public int hashCode() {
        return Objects.hash(allowedTiers);
    }

    @Override
    public String toString() {
        return "BlacksmithMaterialFilter" + allowedTiers;
    }
}

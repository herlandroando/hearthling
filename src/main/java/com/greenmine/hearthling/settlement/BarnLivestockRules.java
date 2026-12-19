package com.greenmine.hearthling.settlement;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Pure-logic data model, NBT serialization, and gating helpers for Barn Trough
 * per-species livestock harvesting, breeding, culling, caps, and live pen stats.
 */
public final class BarnLivestockRules {
    private BarnLivestockRules() {}

    /**
     * Per-species configuration inside a Barn WorkArea.
     * {@code maxCapOverride == 0} means inherit the Barn's global {@code livestockMaxPerSpecies}.
     */
    public record BarnMobRule(
            boolean harvestEnabled,
            boolean breedEnabled,
            boolean cullEnabled,
            int maxCapOverride
    ) {
        public static final BarnMobRule DEFAULT = new BarnMobRule(true, true, true, 0);

        public BarnMobRule {
            maxCapOverride = maxCapOverride <= 0 ? 0 : clampCap(maxCapOverride);
        }

        public boolean isDefault() {
            return harvestEnabled && breedEnabled && cullEnabled && maxCapOverride == 0;
        }

        public int effectiveCap(int barnDefaultCap) {
            return maxCapOverride > 0 ? clampCap(maxCapOverride) : clampCap(barnDefaultCap);
        }

        public BarnMobRule withHarvestEnabled(boolean enabled) {
            return new BarnMobRule(enabled, breedEnabled, cullEnabled, maxCapOverride);
        }

        public BarnMobRule withBreedEnabled(boolean enabled) {
            return new BarnMobRule(harvestEnabled, enabled, cullEnabled, maxCapOverride);
        }

        public BarnMobRule withCullEnabled(boolean enabled) {
            return new BarnMobRule(harvestEnabled, breedEnabled, enabled, maxCapOverride);
        }

        public BarnMobRule withMaxCapOverride(int cap) {
            return new BarnMobRule(harvestEnabled, breedEnabled, cullEnabled, cap);
        }

        public CompoundTag toNbt(String entityId) {
            CompoundTag tag = new CompoundTag();
            tag.putString("EntityId", normalizeEntityId(entityId));
            tag.putBoolean("Harvest", harvestEnabled);
            tag.putBoolean("Breed", breedEnabled);
            tag.putBoolean("Cull", cullEnabled);
            tag.putInt("Cap", maxCapOverride);
            return tag;
        }

        public static BarnMobRule fromNbt(CompoundTag tag) {
            if (tag == null) return DEFAULT;
            boolean harvest = !tag.contains("Harvest") || tag.getBoolean("Harvest");
            boolean breed = !tag.contains("Breed") || tag.getBoolean("Breed");
            boolean cull = !tag.contains("Cull") || tag.getBoolean("Cull");
            int cap = tag.contains("Cap") ? tag.getInt("Cap") : 0;
            return new BarnMobRule(harvest, breed, cull, cap);
        }
    }

    /**
     * Live server-computed pen statistics for a single species inside a Barn area.
     */
    public record BarnSpeciesSummary(
            String entityId,
            String displayName,
            int totalCount,
            int adultCount,
            int babyCount,
            int readyHarvestCount,
            int breedReadyCount,
            int injuredCount
    ) {
        public BarnSpeciesSummary {
            entityId = normalizeEntityId(entityId);
            displayName = displayName != null && !displayName.isBlank() ? displayName : entityId;
            totalCount = Math.max(0, totalCount);
            adultCount = Math.max(0, adultCount);
            babyCount = Math.max(0, babyCount);
            readyHarvestCount = Math.max(0, readyHarvestCount);
            breedReadyCount = Math.max(0, breedReadyCount);
            injuredCount = Math.max(0, injuredCount);
        }

        public CompoundTag toNbt() {
            CompoundTag tag = new CompoundTag();
            tag.putString("EntityId", entityId);
            tag.putString("Name", displayName);
            tag.putInt("Total", totalCount);
            tag.putInt("Adults", adultCount);
            tag.putInt("Babies", babyCount);
            tag.putInt("ReadyHarvest", readyHarvestCount);
            tag.putInt("BreedReady", breedReadyCount);
            tag.putInt("Injured", injuredCount);
            return tag;
        }

        public static BarnSpeciesSummary fromNbt(CompoundTag tag) {
            if (tag == null) return new BarnSpeciesSummary("", "", 0, 0, 0, 0, 0, 0);
            return new BarnSpeciesSummary(
                    tag.getString("EntityId"),
                    tag.getString("Name"),
                    tag.getInt("Total"),
                    tag.getInt("Adults"),
                    tag.getInt("Babies"),
                    tag.getInt("ReadyHarvest"),
                    tag.getInt("BreedReady"),
                    tag.getInt("Injured")
            );
        }
    }

    public record BarnPenStats(
            boolean areaConfigured,
            int totalAnimals,
            int totalAdults,
            int totalBabies,
            int totalReadyHarvest,
            int totalInjured,
            List<BarnSpeciesSummary> species
    ) {
        public static final BarnPenStats EMPTY = new BarnPenStats(false, 0, 0, 0, 0, 0, List.of());

        public static BarnPenStats fromSummaryTag(CompoundTag summaryTag) {
            if (summaryTag == null || summaryTag.isEmpty()) return EMPTY;
            boolean configured = summaryTag.getBoolean("PenAreaConfigured");
            int total = summaryTag.getInt("PenTotalAnimals");
            int adults = summaryTag.getInt("PenTotalAdults");
            int babies = summaryTag.getInt("PenTotalBabies");
            int ready = summaryTag.getInt("PenReadyHarvest");
            int injured = summaryTag.getInt("PenInjured");
            List<BarnSpeciesSummary> list = new ArrayList<>();
            if (summaryTag.contains("PenSpecies", Tag.TAG_LIST)) {
                ListTag speciesTag = summaryTag.getList("PenSpecies", Tag.TAG_COMPOUND);
                for (int i = 0; i < speciesTag.size(); i++) {
                    BarnSpeciesSummary entry = BarnSpeciesSummary.fromNbt(speciesTag.getCompound(i));
                    if (!entry.entityId().isEmpty()) {
                        list.add(entry);
                    }
                }
            }
            return new BarnPenStats(configured, total, adults, babies, ready, injured, List.copyOf(list));
        }
    }

    public static String normalizeEntityId(String entityId) {
        return entityId == null ? "" : entityId.trim().toLowerCase(Locale.ROOT);
    }

    public static int clampCap(int cap) {
        return Math.max(2, Math.min(64, cap));
    }

    public static boolean canHarvestSpecies(boolean masterHarvestEnabled, BarnMobRule rule) {
        if (!masterHarvestEnabled) return false;
        return rule == null || rule.harvestEnabled();
    }

    public static boolean canBreedSpeciesRule(BarnMobRule rule) {
        return rule == null || rule.breedEnabled();
    }

    public static boolean canCullSpecies(boolean masterHarvestEnabled, boolean globalAutoCull, BarnMobRule rule) {
        if (!masterHarvestEnabled || !globalAutoCull) return false;
        return rule == null || rule.cullEnabled();
    }

    public static AABB computeScanAabb(WorkArea activeArea, BlockPos origin, int radius) {
        if (activeArea != null && activeArea.isAreaConfigured()) {
            return new AABB(activeArea.getMinPos()).minmax(new AABB(activeArea.getMaxPos())).inflate(1.5);
        }
        BlockPos center = origin != null ? origin : BlockPos.ZERO;
        return new AABB(center).inflate(Math.max(4, radius), 4.0, Math.max(4, radius));
    }

    public static ListTag serializeRules(Map<String, BarnMobRule> rules) {
        ListTag list = new ListTag();
        if (rules == null || rules.isEmpty()) return list;
        for (Map.Entry<String, BarnMobRule> entry : rules.entrySet()) {
            String key = normalizeEntityId(entry.getKey());
            BarnMobRule rule = entry.getValue();
            if (key.isEmpty() || rule == null || rule.isDefault()) continue;
            list.add(rule.toNbt(key));
        }
        return list;
    }

    public static Map<String, BarnMobRule> deserializeRules(ListTag list) {
        Map<String, BarnMobRule> loaded = new LinkedHashMap<>();
        if (list == null) return loaded;
        for (int i = 0; i < list.size(); i++) {
            CompoundTag item = list.getCompound(i);
            String key = normalizeEntityId(item.getString("EntityId"));
            if (key.isEmpty()) continue;
            BarnMobRule rule = BarnMobRule.fromNbt(item);
            if (!rule.isDefault()) {
                loaded.put(key, rule);
            }
        }
        return loaded;
    }
}

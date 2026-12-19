package com.greenmine.hearthling.settlement;

import com.greenmine.hearthling.earthling.sim.LivestockController;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Server-side aggregator that scans a Barn WorkArea and populates live Pen statistics
 * onto {@code stationSummaryNbt} for {@code WorkStationScreen} and {@code StationOverlayPickers}.
 */
public final class BarnPenSummaryHelper {
    private static final int DEFAULT_UNCONFIGURED_RADIUS = 12;

    private BarnPenSummaryHelper() {}

    private static final class MutableSpeciesStats {
        final String entityId;
        final String displayName;
        int total;
        int adults;
        int babies;
        int readyHarvest;
        int breedReady;
        int injured;

        MutableSpeciesStats(String entityId, String displayName) {
            this.entityId = entityId;
            this.displayName = displayName;
        }

        BarnLivestockRules.BarnSpeciesSummary toSummary() {
            return new BarnLivestockRules.BarnSpeciesSummary(
                    entityId, displayName, total, adults, babies, readyHarvest, breedReady, injured
            );
        }
    }

    public static void appendBarnSummary(ServerLevel level, WorkArea area, BlockPos stationPos, CompoundTag summaryTag) {
        if (level == null || area == null || area.getType() != WorkAreaType.BARN || summaryTag == null) return;

        BlockPos origin = stationPos != null ? stationPos : area.getStationPos();
        if (origin == null) origin = area.getCenter();
        AABB box = BarnLivestockRules.computeScanAabb(area, origin, DEFAULT_UNCONFIGURED_RADIUS);
        List<Animal> animals = level.getEntitiesOfClass(Animal.class, box, Animal::isAlive);

        Map<String, MutableSpeciesStats> grouped = new LinkedHashMap<>();
        int totalAdults = 0;
        int totalBabies = 0;
        int totalReadyHarvest = 0;
        int totalInjured = 0;

        for (Animal animal : animals) {
            ResourceLocation key = BuiltInRegistries.ENTITY_TYPE.getKey(animal.getType());
            if (key == null) continue;
            String entityId = BarnLivestockRules.normalizeEntityId(key.toString());
            String displayName = animal.getType().getDescription().getString();
            MutableSpeciesStats stats = grouped.computeIfAbsent(
                    entityId,
                    id -> new MutableSpeciesStats(id, displayName)
            );
            stats.total++;
            if (animal.isBaby()) {
                stats.babies++;
                totalBabies++;
            } else {
                stats.adults++;
                totalAdults++;
                if (LivestockController.isAnimalReadyForHarvest(level, animal)) {
                    stats.readyHarvest++;
                    totalReadyHarvest++;
                }
                if (animal.getAge() == 0 && animal.canFallInLove() && !animal.isInLove()) {
                    stats.breedReady++;
                }
            }
            if (animal.getHealth() + 0.5F < animal.getMaxHealth()) {
                stats.injured++;
                totalInjured++;
            }
        }

        List<BarnLivestockRules.BarnSpeciesSummary> sorted = new ArrayList<>(grouped.size());
        for (MutableSpeciesStats m : grouped.values()) {
            sorted.add(m.toSummary());
        }
        sorted.sort(Comparator.comparingInt(BarnLivestockRules.BarnSpeciesSummary::totalCount).reversed()
                .thenComparing(BarnLivestockRules.BarnSpeciesSummary::displayName, String.CASE_INSENSITIVE_ORDER));

        summaryTag.putBoolean("PenAreaConfigured", area.isAreaConfigured());
        summaryTag.putInt("PenTotalAnimals", animals.size());
        summaryTag.putInt("PenTotalAdults", totalAdults);
        summaryTag.putInt("PenTotalBabies", totalBabies);
        summaryTag.putInt("PenReadyHarvest", totalReadyHarvest);
        summaryTag.putInt("PenInjured", totalInjured);

        ListTag speciesList = new ListTag();
        for (BarnLivestockRules.BarnSpeciesSummary s : sorted) {
            speciesList.add(s.toNbt());
        }
        summaryTag.put("PenSpecies", speciesList);
    }
}

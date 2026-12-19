package com.greenmine.hearthling.earthling.sim;

import com.greenmine.hearthling.block.entity.WorkStationBlockEntity;
import com.greenmine.hearthling.entity.EarthlingEntity;
import com.greenmine.hearthling.entity.EarthlingInventory;
import com.greenmine.hearthling.settlement.WorkArea;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.ComposterBlock;
import net.neoforged.neoforge.common.Tags;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Pure & live composting logic for Farmer Tool Block (seed/crop overflow -> Bone Meal)
 * and Lumberjack Stump (sapling overflow -> Bone Meal).
 */
public final class FarmerCompostLogic {
    private FarmerCompostLogic() {}

    public static int computeExcessCount(int currentTotal, int maxReserve) {
        return Math.max(0, currentTotal - Math.max(1, maxReserve));
    }

    public static boolean shouldPauseHarvestForCap(boolean smartHarvestCapEnabled, int currentCropCount, int maxCropCap) {
        return smartHarvestCapEnabled && currentCropCount >= Math.max(16, maxCropCap);
    }

    public static boolean isCompostableSeed(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        if (stack.is(Tags.Items.SEEDS)) return true;
        return ComposterBlock.COMPOSTABLES.containsKey(stack.getItem())
                && StoragePlanner.resolveItemId(stack).contains("seed");
    }

    public static boolean isCompostableCrop(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        if (isCompostableSeed(stack)) return false;
        return stack.is(Tags.Items.CROPS) || ComposterBlock.COMPOSTABLES.containsKey(stack.getItem());
    }

    public static boolean isCompostableSapling(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        return stack.is(ItemTags.SAPLINGS) && ComposterBlock.COMPOSTABLES.containsKey(stack.getItem());
    }

    public record OverflowCandidate(String itemId, int excessCount) {}

    private record StationOverflowPlan(
            WorkStationBlockEntity stationBe,
            BlockPos stationPos,
            EarthlingInventory inv,
            ServerLevel chestLevel,
            BlockPos chestPos,
            OverflowCandidate candidate
    ) {}

    /**
     * Pure helper returning the first seed or crop item ID exceeding its reserve/storage cap, or null.
     */
    public static OverflowCandidate findOverflowCandidate(
            List<ItemStack> items,
            boolean doSeeds,
            int maxSeedReserve,
            boolean doCrops,
            int maxCropCap
    ) {
        if ((!doSeeds && !doCrops) || items == null || items.isEmpty()) return null;
        Map<String, Integer> counts = new HashMap<>();
        for (ItemStack s : items) {
            if (s == null || s.isEmpty()) continue;
            counts.merge(StoragePlanner.resolveItemId(s), s.getCount(), Integer::sum);
        }
        for (ItemStack s : items) {
            if (s == null || s.isEmpty()) continue;
            String id = StoragePlanner.resolveItemId(s);
            int total = counts.getOrDefault(id, 0);
            if (doSeeds && isCompostableSeed(s)) {
                int ex = computeExcessCount(total, maxSeedReserve);
                if (ex > 0) {
                    return new OverflowCandidate(id, ex);
                }
            } else if (doCrops && isCompostableCrop(s)) {
                int ex = computeExcessCount(total, maxCropCap);
                if (ex > 0) {
                    return new OverflowCandidate(id, ex);
                }
            }
        }
        return null;
    }

    /**
     * Returns true when the Farmer Tool Block (and linked storage) currently hold surplus seeds/crops
     * above the configured reserve/cap that can be composted into Bone Meal.
     */
    public static boolean hasCompostableOverflow(
            ServerLevel level,
            EarthlingEntity earthling,
            WorkArea area
    ) {
        return resolveStationOverflowPlan(level, earthling, area) != null;
    }

    private static StationOverflowPlan resolveStationOverflowPlan(
            ServerLevel level,
            EarthlingEntity earthling,
            WorkArea area
    ) {
        if (level == null || earthling == null || area == null || !area.hasStationPos()) return null;
        BlockPos stationPos = area.getStationPos();
        if (!level.isLoaded(stationPos)) return null;
        if (!(level.getBlockEntity(stationPos) instanceof WorkStationBlockEntity stationBe)) return null;

        boolean doSeeds = area.isCompostExcessSeeds();
        boolean doCrops = area.isCompostExcessCrops();
        if (!doSeeds && !doCrops) return null;

        EarthlingInventory inv = earthling.getEarthlingInventory();
        ServerLevel chestLevel = earthling.resolveLinkedChestLevel(level.getServer());
        BlockPos chestPos = earthling.getLinkedChestPos();

        // Snapshot available items once (respects server-tick performance invariants)
        List<ItemStack> pool = inv.collectAvailableItemPool(chestLevel, chestPos, 64);
        List<ItemStack> combined = new java.util.ArrayList<>(pool);
        for (int i = 0; i < WorkStationBlockEntity.BUFFER_SLOTS; i++) {
            ItemStack s = stationBe.getBuffer().getStackInSlot(i);
            if (!s.isEmpty()) {
                combined.add(s);
            }
        }

        OverflowCandidate candidate = findOverflowCandidate(
                combined,
                doSeeds,
                area.getMaxSeedReservePerType(),
                doCrops,
                area.getMaxCropStorageCap()
        );
        if (candidate == null) return null;
        return new StationOverflowPlan(stationBe, stationPos, inv, chestLevel, chestPos, candidate);
    }

    /**
     * Checks whether the Farmer Tool Block (or linked storage) has surplus seeds/crops above the configured cap,
     * and if so composts up to 7 excess items into Bone Meal via the station's built-in composter bin.
     *
     * @return true if any excess items were composted
     */
    public static boolean tryCompostOverflowAtStation(
            ServerLevel level,
            EarthlingEntity earthling,
            WorkArea area
    ) {
        StationOverflowPlan plan = resolveStationOverflowPlan(level, earthling, area);
        if (plan == null) return false;

        WorkStationBlockEntity stationBe = plan.stationBe();
        BlockPos stationPos = plan.stationPos();
        EarthlingInventory inv = plan.inv();
        ServerLevel chestLevel = plan.chestLevel();
        BlockPos chestPos = plan.chestPos();
        final String finalTargetId = plan.candidate().itemId();
        int toCompost = Math.min(plan.candidate().excessCount(), 7);
        int consumed = 0;
        // Prefer extracting excess directly from station buffer first, then Earthling/linked chest
        for (int i = 0; i < WorkStationBlockEntity.BUFFER_SLOTS && consumed < toCompost; i++) {
            ItemStack slotStack = stationBe.getBuffer().getStackInSlot(i);
            if (!slotStack.isEmpty() && finalTargetId.equals(StoragePlanner.resolveItemId(slotStack))) {
                int take = Math.min(toCompost - consumed, slotStack.getCount());
                ItemStack ext = stationBe.getBuffer().extractItem(i, take, false);
                consumed += ext.getCount();
            }
        }
        while (consumed < toCompost) {
            ItemStack extracted = inv.extractOne(s -> finalTargetId.equals(StoragePlanner.resolveItemId(s)), chestLevel, chestPos);
            if (extracted.isEmpty()) break;
            consumed++;
        }
        if (consumed <= 0) return false;

        int boneMealProduced = stationBe.addCompostCharge(consumed);
        if (boneMealProduced > 0) {
            ItemStack rem = stationBe.insertIntoBuffer(new ItemStack(Items.BONE_MEAL, boneMealProduced));
            if (!rem.isEmpty()) {
                earthling.routeDropsToChestOrGround(level, stationPos.above(), List.of(rem));
            }
            level.playSound(null, stationPos, SoundEvents.COMPOSTER_READY, SoundSource.BLOCKS, 0.7F, 1.1F);
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER,
                    stationPos.getX() + 0.5, stationPos.getY() + 1.0, stationPos.getZ() + 0.5,
                    6, 0.3, 0.25, 0.3, 0.02);
        } else {
            level.playSound(null, stationPos, SoundEvents.COMPOSTER_FILL_SUCCESS, SoundSource.BLOCKS, 0.5F, 1.0F);
        }
        return true;
    }

    /**
     * Optional Forestry Stump helper: composts excess saplings above maxSaplingReserve into Bone Meal.
     */
    public static boolean tryCompostExcessSaplings(
            ServerLevel level,
            EarthlingEntity earthling,
            WorkArea area
    ) {
        if (level == null || earthling == null || area == null || !area.hasStationPos()) return false;
        if (!area.isCompostExcessSaplings()) return false;
        BlockPos stationPos = area.getStationPos();
        if (!level.isLoaded(stationPos)) return false;
        if (!(level.getBlockEntity(stationPos) instanceof WorkStationBlockEntity stationBe)) return false;

        EarthlingInventory inv = earthling.getEarthlingInventory();
        ServerLevel chestLevel = earthling.resolveLinkedChestLevel(level.getServer());
        BlockPos chestPos = earthling.getLinkedChestPos();

        List<ItemStack> pool = inv.collectAvailableItemPool(chestLevel, chestPos, 64);
        Map<String, Integer> counts = new HashMap<>();
        for (ItemStack s : pool) {
            if (!s.isEmpty() && isCompostableSapling(s)) {
                counts.merge(StoragePlanner.resolveItemId(s), s.getCount(), Integer::sum);
            }
        }
        String targetId = null;
        int excess = 0;
        for (Map.Entry<String, Integer> e : counts.entrySet()) {
            int ex = computeExcessCount(e.getValue(), area.getMaxSaplingReserve());
            if (ex > 0) {
                targetId = e.getKey();
                excess = ex;
                break;
            }
        }
        if (targetId == null || excess <= 0) return false;
        final String finalTargetId = targetId;
        int consumed = 0;
        for (int i = 0; i < Math.min(excess, 7); i++) {
            if (inv.extractOne(s -> finalTargetId.equals(StoragePlanner.resolveItemId(s)), chestLevel, chestPos).isEmpty()) break;
            consumed++;
        }
        if (consumed <= 0) return false;
        int boneMealProduced = stationBe.addCompostCharge(consumed);
        if (boneMealProduced > 0) {
            ItemStack rem = stationBe.insertIntoBuffer(new ItemStack(Items.BONE_MEAL, boneMealProduced));
            if (!rem.isEmpty()) {
                earthling.routeDropsToChestOrGround(level, stationPos.above(), List.of(rem));
            }
            level.playSound(null, stationPos, SoundEvents.COMPOSTER_READY, SoundSource.BLOCKS, 0.7F, 1.1F);
        }
        return true;
    }
}

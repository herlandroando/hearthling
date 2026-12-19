package com.greenmine.hearthling.earthling.task;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Queue;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Planner for "Mine" tasks:
 * 1) X-Ray Ore Hunter (matches synced Astral Reveal rules around origin/player and digs safe path to reach ores),
 * 2) Target Vein flood-fill, and
 * 3) Quarry WxHxD excavation.
 */
public final class MiningTaskPlanner {
    private static final int MAX_VEIN_BLOCKS = 64;

    private MiningTaskPlanner() {}

    public static List<PlanStep> planQuarry(BlockPos origin, Direction forward, int width, int height, int depth) {
        if (origin == null) return List.of();
        Direction dir = (forward != null && forward.getAxis().isHorizontal()) ? forward : Direction.NORTH;
        Direction right = dir.getClockWise();
        int w = Math.max(1, Math.min(16, width));
        int h = Math.max(1, Math.min(16, height));
        int d = Math.max(1, Math.min(32, depth));
        int minLat = -(w - 1) / 2;
        int maxLat = minLat + w - 1;

        List<PlanStep> steps = new ArrayList<>(w * h * d);
        int layerIndex = 0;
        for (int ly = h - 1; ly >= 0; ly--, layerIndex++) {
            boolean reverseDepth = (layerIndex % 2 == 1);
            for (int dStep = 0; dStep < d; dStep++) {
                int ld = reverseDepth ? (d - 1 - dStep) : dStep;
                boolean reverseLat = (dStep % 2 == 1);
                for (int latStep = 0; latStep < w; latStep++) {
                    int lat = reverseLat ? (maxLat - latStep) : (minLat + latStep);
                    BlockPos pos = origin.relative(dir, ld).relative(right, lat).above(ly);
                    steps.add(PlanStep.breakBlock(pos));
                }
            }
        }
        return steps;
    }

    /**
     * Plans a top-down snake excavation inside an exact Work Area bounding box [minPos..maxPos],
     * starting from the highest Y layer that still has breakable blocks so boxes taller than 24
     * blocks (e.g. Y=0..-40) excavate completely across consecutive batches.
     */
    public static List<PlanStep> planBoxNextBatch(Level level, BlockPos minPos, BlockPos maxPos) {
        if (minPos == null || maxPos == null) return List.of();
        int minX = Math.min(minPos.getX(), maxPos.getX());
        int maxX = Math.max(minPos.getX(), maxPos.getX());
        int minY = Math.min(minPos.getY(), maxPos.getY());
        int maxY = Math.max(minPos.getY(), maxPos.getY());
        int minZ = Math.min(minPos.getZ(), maxPos.getZ());
        int maxZ = Math.max(minPos.getZ(), maxPos.getZ());

        if (level == null) {
            if ((maxX - minX + 1) > 32) maxX = minX + 31;
            if ((maxY - minY + 1) > 24) minY = maxY - 23;
            if ((maxZ - minZ + 1) > 32) maxZ = minZ + 31;
            return planBoxBatchWindow(minX, maxX, minY, maxY, minZ, maxZ);
        }

        int worldMinY = Math.max(level.getMinBuildHeight() + 1, minY);
        int worldMaxY = Math.min(level.getMaxBuildHeight() - 2, maxY);
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        int activeTopY = Integer.MIN_VALUE;
        int seedX = minX;
        int seedZ = minZ;

        outer:
        for (int y = worldMaxY; y >= worldMinY; y--) {
            for (int z = minZ; z <= maxZ; z++) {
                for (int x = minX; x <= maxX; x++) {
                    cursor.set(x, y, z);
                    if (!level.isLoaded(cursor)) continue;
                    BlockState st = level.getBlockState(cursor);
                    if (!st.isAir() && st.getFluidState().isEmpty() && st.getDestroySpeed(level, cursor) >= 0) {
                        activeTopY = y;
                        seedX = x;
                        seedZ = z;
                        break outer;
                    }
                }
            }
        }
        if (activeTopY == Integer.MIN_VALUE) {
            return List.of();
        }

        int winMinX = minX;
        int winMaxX = maxX;
        if ((winMaxX - winMinX + 1) > 32) {
            winMinX = Math.max(minX, Math.min(maxX - 31, seedX));
            winMaxX = winMinX + 31;
        }
        int winMinZ = minZ;
        int winMaxZ = maxZ;
        if ((winMaxZ - winMinZ + 1) > 32) {
            winMinZ = Math.max(minZ, Math.min(maxZ - 31, seedZ));
            winMaxZ = winMinZ + 31;
        }
        int winMinY = Math.max(worldMinY, activeTopY - 23);
        return planBoxBatchWindow(winMinX, winMaxX, winMinY, activeTopY, winMinZ, winMaxZ);
    }

    /**
     * Plans a top-down snake excavation inside an exact Work Area bounding box [minPos..maxPos].
     */
    public static List<PlanStep> planBox(BlockPos minPos, BlockPos maxPos) {
        if (minPos == null || maxPos == null) return List.of();
        int minX = Math.min(minPos.getX(), maxPos.getX());
        int maxX = Math.max(minPos.getX(), maxPos.getX());
        int minY = Math.min(minPos.getY(), maxPos.getY());
        int maxY = Math.max(minPos.getY(), maxPos.getY());
        int minZ = Math.min(minPos.getZ(), maxPos.getZ());
        int maxZ = Math.max(minPos.getZ(), maxPos.getZ());

        // Guard against massive accidental boxes in one batch
        if ((maxX - minX + 1) > 32) maxX = minX + 31;
        if ((maxY - minY + 1) > 24) minY = maxY - 23;
        if ((maxZ - minZ + 1) > 32) maxZ = minZ + 31;

        return planBoxBatchWindow(minX, maxX, minY, maxY, minZ, maxZ);
    }

    private static List<PlanStep> planBoxBatchWindow(int minX, int maxX, int minY, int maxY, int minZ, int maxZ) {
        List<PlanStep> steps = new ArrayList<>();
        int layerIndex = 0;
        for (int y = maxY; y >= minY; y--, layerIndex++) {
            boolean reverseZ = (layerIndex % 2 == 1);
            int zCount = maxZ - minZ + 1;
            for (int zi = 0; zi < zCount; zi++) {
                int z = reverseZ ? (maxZ - zi) : (minZ + zi);
                boolean reverseX = (zi % 2 == 1);
                int xCount = maxX - minX + 1;
                for (int xi = 0; xi < xCount; xi++) {
                    int x = reverseX ? (maxX - xi) : (minX + xi);
                    steps.add(PlanStep.breakBlock(new BlockPos(x, y, z)));
                }
            }
        }
        return steps;
    }

    public static List<PlanStep> planTargetVein(Level level, BlockPos startPos, String blockIdOverride) {
        if (level == null || startPos == null || !level.isLoaded(startPos)) return List.of();

        Set<Block> targetBlocks = resolveTargetVeinBlocks(level, startPos, blockIdOverride);
        if (targetBlocks.isEmpty()) {
            return List.of();
        }

        return floodFillBlocks(level, startPos, targetBlocks, MAX_VEIN_BLOCKS, startPos);
    }

    /**
     * Returns equivalent block IDs for ore families (e.g. minecraft:iron_ore <-> minecraft:deepslate_iron_ore).
     */
    public static List<String> getEquivalentVeinBlockIds(String blockId) {
        if (blockId == null || blockId.isBlank()) {
            return List.of();
        }
        String trimmed = blockId.trim();
        int colon = trimmed.indexOf(':');
        if (colon <= 0 || colon >= trimmed.length() - 1) {
            return List.of(trimmed);
        }
        String ns = trimmed.substring(0, colon);
        String path = trimmed.substring(colon + 1);
        Set<String> ids = new LinkedHashSet<>();
        ids.add(trimmed);
        if (path.startsWith("deepslate_")) {
            ids.add(ns + ":" + path.substring("deepslate_".length()));
        } else if (path.contains("ore")) {
            ids.add(ns + ":deepslate_" + path);
        }
        return List.copyOf(ids);
    }

    public static Set<Block> resolveTargetVeinBlocks(Level level, BlockPos fallbackPos, String blockIdOverride) {
        Set<Block> result = new HashSet<>();
        if (blockIdOverride != null && !blockIdOverride.isBlank()) {
            for (String candidateId : getEquivalentVeinBlockIds(blockIdOverride)) {
                ResourceLocation rl = ResourceLocation.tryParse(candidateId);
                if (rl != null && BuiltInRegistries.BLOCK.containsKey(rl)) {
                    Block b = BuiltInRegistries.BLOCK.get(rl);
                    if (b != null && b != Blocks.AIR) {
                        result.add(b);
                    }
                }
            }
        }
        if (result.isEmpty() && level != null && fallbackPos != null && level.isLoaded(fallbackPos)) {
            BlockState atOrigin = level.getBlockState(fallbackPos);
            if (!atOrigin.isAir()) {
                Block primary = atOrigin.getBlock();
                ResourceLocation rl = BuiltInRegistries.BLOCK.getKey(primary);
                if (rl != null) {
                    for (String candidateId : getEquivalentVeinBlockIds(rl.toString())) {
                        ResourceLocation altRl = ResourceLocation.tryParse(candidateId);
                        if (altRl != null && BuiltInRegistries.BLOCK.containsKey(altRl)) {
                            Block b = BuiltInRegistries.BLOCK.get(altRl);
                            if (b != null && b != Blocks.AIR) {
                                result.add(b);
                            }
                        }
                    }
                }
                result.add(primary);
            }
        }
        return result;
    }

    /**
     * Finds the nearest vein matching {@code blockIdOverride} (including deepslate/normal ore pairs)
     * across {@code radius} around {@code center}, skipping {@code blacklisted} positions,
     * and generates a walkable path/tunnel + vein steps.
     */
    public static List<PlanStep> planNextTargetVeinInArea(
            Level level,
            BlockPos entityPos,
            BlockPos center,
            int radius,
            String blockIdOverride,
            Set<BlockPos> blacklisted,
            Predicate<BlockPos> canWalkDirectly
    ) {
        return planNextTargetVeinInArea(level, entityPos, center, radius, blockIdOverride, blacklisted, canWalkDirectly, null);
    }

    public static List<PlanStep> planNextTargetVeinInArea(
            Level level,
            BlockPos entityPos,
            BlockPos center,
            int radius,
            String blockIdOverride,
            Set<BlockPos> blacklisted,
            Predicate<BlockPos> canWalkDirectly,
            BlockPos linkedChestPos
    ) {
        if (level == null || entityPos == null || center == null) {
            return List.of();
        }
        Set<Block> targets = resolveTargetVeinBlocks(level, center, blockIdOverride);
        if (targets.isEmpty()) {
            return List.of();
        }
        return planNextMatchingVein(level, entityPos, center, radius, targets::contains, blacklisted, canWalkDirectly, linkedChestPos);
    }

    public static Set<Block> compileRules(List<String> serializedRules) {
        Set<Block> matched = new HashSet<>();
        List<String> effective = (serializedRules == null || serializedRules.isEmpty())
                ? List.of("tag:c:ores")
                : serializedRules;
        for (String entry : effective) {
            if (entry == null || entry.isBlank()) continue;
            if (entry.startsWith("tag:")) {
                String tagStr = entry.substring(4);
                if ("forge:ores".equals(tagStr)) {
                    tagStr = "c:ores";
                }
                ResourceLocation rl = ResourceLocation.tryParse(tagStr);
                if (rl != null) {
                    TagKey<Block> key = TagKey.create(Registries.BLOCK, rl);
                    for (Holder<Block> holder : BuiltInRegistries.BLOCK.getTagOrEmpty(key)) {
                        Block b = holder.value();
                        if (b != null && b != Blocks.AIR) matched.add(b);
                    }
                }
            } else {
                String blockId = entry.startsWith("block:") ? entry.substring(6) : entry;
                ResourceLocation rl = ResourceLocation.tryParse(blockId);
                if (rl != null && BuiltInRegistries.BLOCK.containsKey(rl)) {
                    Block b = BuiltInRegistries.BLOCK.get(rl);
                    if (b != null && b != Blocks.AIR) matched.add(b);
                }
            }
        }
        return matched;
    }

    /**
     * Finds the nearest ore matching {@code targets} within {@code radius} around {@code center}
     * and generates a safe walkable tunnel + connected vein steps to mine it.
     */
    public static List<PlanStep> planNextXrayOreVein(
            Level level,
            BlockPos entityPos,
            BlockPos center,
            int radius,
            Set<Block> targets
    ) {
        return planNextXrayOreVein(level, entityPos, center, radius, targets, Set.of(), null);
    }

    public static List<PlanStep> planNextXrayOreVein(
            Level level,
            BlockPos entityPos,
            BlockPos center,
            int radius,
            Set<Block> targets,
            Set<BlockPos> blacklisted,
            Predicate<BlockPos> canWalkDirectly
    ) {
        return planNextXrayOreVein(level, entityPos, center, radius, targets, blacklisted, canWalkDirectly, null);
    }

    public static List<PlanStep> planNextXrayOreVein(
            Level level,
            BlockPos entityPos,
            BlockPos center,
            int radius,
            Set<Block> targets,
            Set<BlockPos> blacklisted,
            Predicate<BlockPos> canWalkDirectly,
            BlockPos linkedChestPos
    ) {
        if (level == null || entityPos == null || center == null || targets == null || targets.isEmpty()) {
            return List.of();
        }
        return planNextMatchingVein(level, entityPos, center, radius, targets::contains, blacklisted, canWalkDirectly, linkedChestPos);
    }

    public record BoundedOrePlanResult(
            List<PlanStep> steps,
            BlockPos nearestUnreachableOre,
            boolean anyOreFound,
            boolean blockedByProtectedZone
    ) {
        public BoundedOrePlanResult(List<PlanStep> steps, BlockPos nearestUnreachableOre, boolean anyOreFound) {
            this(steps, nearestUnreachableOre, anyOreFound, false);
        }
    }

    public static boolean hasAnyMatchingOreInBounds(
            Level level,
            BlockPos minPos,
            BlockPos maxPos,
            Set<Block> targets,
            Set<BlockPos> blacklisted
    ) {
        if (level == null || minPos == null || maxPos == null || targets == null || targets.isEmpty()) {
            return false;
        }
        return !collectOreCandidatesInBounds(
                level, minPos, minPos, maxPos, targets::contains, blacklisted, null, true).isEmpty();
    }

    /**
     * Scans strictly inside [minPos..maxPos] across the full Y range for matching ores and plans
     * a walkable path + connected vein steps (capped to bounds). If ores exist in bounds but cannot
     * be reached via local A*, returns {@code nearestUnreachableOre} so an access way can be carved.
     */
    public static BoundedOrePlanResult planNextXrayOreVeinInBounds(
            Level level,
            BlockPos entityPos,
            BlockPos minPos,
            BlockPos maxPos,
            Set<Block> targets,
            Set<BlockPos> blacklisted,
            Predicate<BlockPos> canWalkDirectly,
            BlockPos linkedChestPos
    ) {
        if (level == null || entityPos == null || minPos == null || maxPos == null
                || targets == null || targets.isEmpty()) {
            return new BoundedOrePlanResult(List.of(), null, false);
        }
        List<OreCandidate> candidates = collectOreCandidatesInBounds(
                level, entityPos, minPos, maxPos, targets::contains, blacklisted, linkedChestPos, false);
        if (candidates.isEmpty()) {
            return new BoundedOrePlanResult(List.of(), null, false);
        }

        sortAndScoreExposedCandidates(level, candidates);
        MiningPathfinder.WorldView worldView = MiningPathfinder.WorldView.fromLevel(level, linkedChestPos);
        List<PlanStep> plan = buildOrePlanFromCandidates(
                level, worldView, entityPos, candidates, canWalkDirectly, 1400, 900, minPos, maxPos);
        if (!plan.isEmpty()) {
            return new BoundedOrePlanResult(plan, null, true);
        }
        return new BoundedOrePlanResult(List.of(), candidates.get(0).pos(), true);
    }

    public static BoundedOrePlanResult peekNextMineGateOreTarget(
            Level level,
            BlockPos entityPos,
            com.greenmine.hearthling.settlement.MineShaftGateRecord gate,
            com.greenmine.hearthling.settlement.PlayerSettlement settlement,
            String dimension,
            java.util.Collection<com.greenmine.hearthling.settlement.BrightAuraService.MobileAuraSource> mobileAuras,
            MineSafetyRules.Context safetyContext,
            Set<Block> targets,
            Set<BlockPos> blacklisted,
            BlockPos linkedChestPos,
            boolean carrierHasMobileTorch
    ) {
        if (level == null || entityPos == null || gate == null || targets == null || targets.isEmpty()) {
            return new BoundedOrePlanResult(List.of(), null, false);
        }
        BlockPos minPos = gate.getOreScanMinPos();
        BlockPos maxPos = gate.getOreScanMaxPos();
        List<OreCandidate> rawCandidates = collectOreCandidatesInBounds(
                level, entityPos, minPos, maxPos, targets::contains, blacklisted, linkedChestPos, false);
        if (rawCandidates.isEmpty()) {
            return new BoundedOrePlanResult(List.of(), null, false);
        }
        SafeOreFilterResult filtered = filterSafeLitOreCandidates(
                rawCandidates, entityPos, settlement, dimension, mobileAuras, safetyContext,
                -1, carrierHasMobileTorch);
        if (filtered.safeCandidates().isEmpty()) {
            return new BoundedOrePlanResult(List.of(), null, false, filtered.sawProtectedZoneOre());
        }
        sortAndScoreExposedCandidates(level, filtered.safeCandidates());
        return new BoundedOrePlanResult(List.of(), filtered.safeCandidates().get(0).pos(), true, filtered.sawProtectedZoneOre());
    }

    /**
     * Scans strictly inside a Mine Shaft Gate's mining cylinder (strictly below {@code gatePos.getY()}),
     * enforcing {@link MineSafetyRules} and Bright Aura coverage so miners never break into
     * homes, cave bases, barns, or farms, nor wander into unlit darkness.
     */
    public static BoundedOrePlanResult planNextMineGateOreVein(
            Level level,
            BlockPos entityPos,
            com.greenmine.hearthling.settlement.MineShaftGateRecord gate,
            com.greenmine.hearthling.settlement.PlayerSettlement settlement,
            String dimension,
            java.util.Collection<com.greenmine.hearthling.settlement.BrightAuraService.MobileAuraSource> mobileAuras,
            MineSafetyRules.Context safetyContext,
            Set<Block> targets,
            Set<BlockPos> blacklisted,
            Predicate<BlockPos> canWalkDirectly,
            BlockPos linkedChestPos,
            int maxVerticalOffsetFromEntity
    ) {
        return planNextMineGateOreVein(
                level, entityPos, gate, settlement, dimension, mobileAuras,
                safetyContext, targets, blacklisted, canWalkDirectly, linkedChestPos,
                maxVerticalOffsetFromEntity, false);
    }

    public static BoundedOrePlanResult planNextMineGateOreVein(
            Level level,
            BlockPos entityPos,
            com.greenmine.hearthling.settlement.MineShaftGateRecord gate,
            com.greenmine.hearthling.settlement.PlayerSettlement settlement,
            String dimension,
            java.util.Collection<com.greenmine.hearthling.settlement.BrightAuraService.MobileAuraSource> mobileAuras,
            MineSafetyRules.Context safetyContext,
            Set<Block> targets,
            Set<BlockPos> blacklisted,
            Predicate<BlockPos> canWalkDirectly,
            BlockPos linkedChestPos,
            int maxVerticalOffsetFromEntity,
            boolean carrierHasMobileTorch
    ) {
        if (gate == null) {
            return new BoundedOrePlanResult(List.of(), null, false);
        }
        return planBoundedSafeLitOreVein(
                level, entityPos, gate.getOreScanMinPos(), gate.getOreScanMaxPos(),
                settlement, dimension, mobileAuras, safetyContext,
                targets, blacklisted, canWalkDirectly, linkedChestPos,
                maxVerticalOffsetFromEntity, carrierHasMobileTorch
        );
    }

    /**
     * Scans active Bright Aura bounds around a roaming miner outside her Mine Shaft Gate zone,
     * keeping Layers 2 & 3 safety rules and Bright Aura coverage strictly enforced.
     */
    public static BoundedOrePlanResult planNextRoamingOreVein(
            Level level,
            BlockPos entityPos,
            RoamingMinePlanner.Box scanBounds,
            com.greenmine.hearthling.settlement.PlayerSettlement settlement,
            String dimension,
            java.util.Collection<com.greenmine.hearthling.settlement.BrightAuraService.MobileAuraSource> mobileAuras,
            MineSafetyRules.Context gateLessSafetyContext,
            Set<Block> targets,
            Set<BlockPos> blacklisted,
            Predicate<BlockPos> canWalkDirectly,
            BlockPos linkedChestPos
    ) {
        if (scanBounds == null) {
            return new BoundedOrePlanResult(List.of(), null, false);
        }
        BlockPos minPos = new BlockPos(scanBounds.minX(), scanBounds.minY(), scanBounds.minZ());
        BlockPos maxPos = new BlockPos(scanBounds.maxX(), scanBounds.maxY(), scanBounds.maxZ());
        return planBoundedSafeLitOreVein(
                level, entityPos, minPos, maxPos,
                settlement, dimension, mobileAuras, gateLessSafetyContext,
                targets, blacklisted, canWalkDirectly, linkedChestPos, -1, false
        );
    }

    private static BoundedOrePlanResult planBoundedSafeLitOreVein(
            Level level,
            BlockPos entityPos,
            BlockPos minPos,
            BlockPos maxPos,
            com.greenmine.hearthling.settlement.PlayerSettlement settlement,
            String dimension,
            java.util.Collection<com.greenmine.hearthling.settlement.BrightAuraService.MobileAuraSource> mobileAuras,
            MineSafetyRules.Context safetyContext,
            Set<Block> targets,
            Set<BlockPos> blacklisted,
            Predicate<BlockPos> canWalkDirectly,
            BlockPos linkedChestPos,
            int maxVerticalOffsetFromEntity,
            boolean carrierHasMobileTorch
    ) {
        if (level == null || entityPos == null || minPos == null || maxPos == null
                || targets == null || targets.isEmpty()) {
            return new BoundedOrePlanResult(List.of(), null, false);
        }
        List<OreCandidate> rawCandidates = collectOreCandidatesInBounds(
                level, entityPos, minPos, maxPos, targets::contains, blacklisted, linkedChestPos, false);
        if (rawCandidates.isEmpty()) {
            return new BoundedOrePlanResult(List.of(), null, false);
        }

        SafeOreFilterResult filtered = filterSafeLitOreCandidates(
                rawCandidates, entityPos, settlement, dimension, mobileAuras, safetyContext,
                maxVerticalOffsetFromEntity, carrierHasMobileTorch);
        List<OreCandidate> safeCandidates = filtered.safeCandidates();
        boolean sawProtectedZoneOre = filtered.sawProtectedZoneOre();
        if (safeCandidates.isEmpty()) {
            return new BoundedOrePlanResult(List.of(), null, false, sawProtectedZoneOre);
        }

        sortAndScoreExposedCandidates(level, safeCandidates);
        MiningPathfinder.WorldView worldView = MiningPathfinder.WorldView.fromLevelForMineGate(
                level, linkedChestPos, safetyContext, settlement, dimension, mobileAuras, carrierHasMobileTorch);
        List<PlanStep> plan = buildOrePlanFromCandidates(
                level, worldView, entityPos, safeCandidates, canWalkDirectly, 2400, 1600, minPos, maxPos);
        if (!plan.isEmpty()) {
            List<PlanStep> safeSteps = new ArrayList<>(plan.size());
            for (PlanStep step : plan) {
                boolean stepSafe = carrierHasMobileTorch
                        ? MineSafetyRules.isPositionSafeForMining(safetyContext, step.pos())
                        : MineSafetyRules.isPositionSafeAndLit(safetyContext, settlement, dimension, step.pos(), mobileAuras);
                if (stepSafe) {
                    safeSteps.add(step);
                }
            }
            if (!safeSteps.isEmpty()) {
                return new BoundedOrePlanResult(safeSteps, null, true, false);
            }
        }
        return new BoundedOrePlanResult(List.of(), safeCandidates.get(0).pos(), true, sawProtectedZoneOre);
    }

    private record SafeOreFilterResult(List<OreCandidate> safeCandidates, boolean sawProtectedZoneOre) {}

    private static SafeOreFilterResult filterSafeLitOreCandidates(
            List<OreCandidate> rawCandidates,
            BlockPos entityPos,
            com.greenmine.hearthling.settlement.PlayerSettlement settlement,
            String dimension,
            java.util.Collection<com.greenmine.hearthling.settlement.BrightAuraService.MobileAuraSource> mobileAuras,
            MineSafetyRules.Context safetyContext,
            int maxVerticalOffsetFromEntity,
            boolean carrierHasMobileTorch
    ) {
        boolean sawProtectedZoneOre = false;
        List<OreCandidate> safeCandidates = new ArrayList<>();
        for (OreCandidate c : rawCandidates) {
            if (maxVerticalOffsetFromEntity > 0
                    && Math.abs(c.pos().getY() - entityPos.getY()) > maxVerticalOffsetFromEntity) {
                continue;
            }
            boolean safe = carrierHasMobileTorch
                    ? MineSafetyRules.isPositionSafeForMining(safetyContext, c.pos())
                    : MineSafetyRules.isPositionSafeAndLit(safetyContext, settlement, dimension, c.pos(), mobileAuras);
            if (!safe) {
                if (MineSafetyRules.isBlockedOnlyByProtectedZone(safetyContext, c.pos())
                        && (carrierHasMobileTorch || settlement == null || dimension == null
                        || com.greenmine.hearthling.settlement.BrightAuraService.isInsideBrightAura(
                        settlement, dimension, c.pos(), mobileAuras))) {
                    sawProtectedZoneOre = true;
                }
                continue;
            }
            safeCandidates.add(c);
        }
        return new SafeOreFilterResult(safeCandidates, sawProtectedZoneOre);
    }

    private record OreCandidate(BlockPos pos, double distSq, double score) {}

    private static List<OreCandidate> collectOreCandidatesInBounds(
            Level level,
            BlockPos entityPos,
            BlockPos minPos,
            BlockPos maxPos,
            Predicate<Block> blockMatcher,
            Set<BlockPos> blacklisted,
            BlockPos linkedChestPos,
            boolean stopOnFirst
    ) {
        int minX = Math.min(minPos.getX(), maxPos.getX());
        int maxX = Math.max(minPos.getX(), maxPos.getX());
        int minY = Math.max(level.getMinBuildHeight() + 1, Math.min(minPos.getY(), maxPos.getY()));
        int maxY = Math.min(level.getMaxBuildHeight() - 2, Math.max(minPos.getY(), maxPos.getY()));
        int minZ = Math.min(minPos.getZ(), maxPos.getZ());
        int maxZ = Math.max(minPos.getZ(), maxPos.getZ());
        if (minY > maxY) {
            return List.of();
        }

        int minCx = minX >> 4;
        int maxCx = maxX >> 4;
        int minCz = minZ >> 4;
        int maxCz = maxZ >> 4;
        int minSecIdx = Math.max(0, level.getSectionIndex(minY));
        int maxSecIdx = Math.min(level.getSectionsCount() - 1, level.getSectionIndex(maxY));
        Predicate<BlockState> sectionPredicate = state -> !state.isAir() && blockMatcher.test(state.getBlock());
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        List<OreCandidate> candidates = new ArrayList<>();

        for (int cz = minCz; cz <= maxCz; cz++) {
            int chunkZStart = Math.max(minZ, cz << 4);
            int chunkZEnd = Math.min(maxZ, (cz << 4) + 15);
            for (int cx = minCx; cx <= maxCx; cx++) {
                ChunkAccess chunk = level.getChunk(cx, cz, ChunkStatus.FULL, false);
                if (chunk == null) continue;

                int chunkXStart = Math.max(minX, cx << 4);
                int chunkXEnd = Math.min(maxX, (cx << 4) + 15);
                for (int secIdx = minSecIdx; secIdx <= maxSecIdx; secIdx++) {
                    LevelChunkSection section = chunk.getSection(secIdx);
                    if (section == null || section.hasOnlyAir() || !section.maybeHas(sectionPredicate)) {
                        continue;
                    }
                    int secMinY = level.getSectionYFromSectionIndex(secIdx) << 4;
                    int yStart = Math.max(minY, secMinY);
                    int yEnd = Math.min(maxY, secMinY + 15);

                    for (int wz = chunkZStart; wz <= chunkZEnd; wz++) {
                        int lz = wz & 15;
                        for (int wx = chunkXStart; wx <= chunkXEnd; wx++) {
                            int lx = wx & 15;
                            for (int y = yStart; y <= yEnd; y++) {
                                BlockState state = section.getBlockState(lx, y & 15, lz);
                                if (state.isAir() || !blockMatcher.test(state.getBlock())) continue;

                                cursor.set(wx, y, wz);
                                if (blacklisted != null && blacklisted.contains(cursor)) continue;
                                if (linkedChestPos != null && linkedChestPos.equals(cursor)) continue;
                                if (state.getDestroySpeed(level, cursor) < 0) continue;

                                BlockPos immutablePos = cursor.immutable();
                                double dSq = immutablePos.distSqr(entityPos);
                                double vertPenalty = Math.abs(y - entityPos.getY()) * 2.5;
                                candidates.add(new OreCandidate(immutablePos, dSq, dSq + vertPenalty));
                                if (stopOnFirst) {
                                    return candidates;
                                }
                            }
                        }
                    }
                }
            }
        }
        return candidates;
    }

    private static void sortAndScoreExposedCandidates(Level level, List<OreCandidate> candidates) {
        candidates.sort(Comparator.comparingDouble(OreCandidate::score));
        int exposeBonusCount = Math.min(16, candidates.size());
        for (int i = 0; i < exposeBonusCount; i++) {
            OreCandidate c = candidates.get(i);
            if (hasExposedFace(level, c.pos)) {
                candidates.set(i, new OreCandidate(c.pos, c.distSq, c.score - 6.0));
            }
        }
        if (exposeBonusCount > 1) {
            candidates.subList(0, exposeBonusCount).sort(Comparator.comparingDouble(OreCandidate::score));
        }
    }

    private static List<PlanStep> buildOrePlanFromCandidates(
            Level level,
            MiningPathfinder.WorldView worldView,
            BlockPos entityPos,
            List<OreCandidate> candidates,
            Predicate<BlockPos> canWalkDirectly,
            int primaryBudget,
            int bridgeBudget,
            BlockPos boundMin,
            BlockPos boundMax
    ) {
        int limit1 = Math.min(12, candidates.size());
        BlockPos chosenOre = null;
        BlockPos arrivalPos = entityPos;
        List<PlanStep> approachSteps = List.of();

        for (int i = 0; i < limit1; i++) {
            OreCandidate c = candidates.get(i);
            boolean directWalk = c.distSq <= 256.0
                    && canWalkDirectly != null
                    && canWalkDirectly.test(c.pos)
                    && hasExposedFace(level, c.pos);
            boolean closeVisible = c.distSq <= 6.25 && MiningPathfinder.hasClearSightline(worldView, entityPos.above(), c.pos);
            if (closeVisible || directWalk || isReachableViaOpenCaveAir(level, entityPos, c.pos)) {
                chosenOre = c.pos;
                arrivalPos = entityPos;
                approachSteps = List.of();
                break;
            }
            MiningPathfinder.PathResult res = MiningPathfinder.findPathSteps(
                    worldView, entityPos, c.pos, false, primaryBudget);
            if (res.found()) {
                chosenOre = c.pos;
                arrivalPos = res.arrivalPos();
                approachSteps = res.steps();
                break;
            }
        }

        if (chosenOre == null) {
            int limit2 = Math.min(8, candidates.size());
            for (int i = 0; i < limit2; i++) {
                OreCandidate c = candidates.get(i);
                MiningPathfinder.PathResult res = MiningPathfinder.findPathSteps(
                        worldView, entityPos, c.pos, true, bridgeBudget);
                if (res.found()) {
                    chosenOre = c.pos;
                    arrivalPos = res.arrivalPos();
                    approachSteps = res.steps();
                    break;
                }
            }
        }

        if (chosenOre == null) {
            return List.of();
        }
        List<PlanStep> steps = new ArrayList<>(approachSteps);
        Block oreBlock = level.getBlockState(chosenOre).getBlock();
        ResourceLocation oreRl = BuiltInRegistries.BLOCK.getKey(oreBlock);
        Set<Block> veinGroup = oreRl != null ? resolveTargetVeinBlocks(level, chosenOre, oreRl.toString()) : Set.of(oreBlock);
        List<PlanStep> vein = floodFillBlocks(level, chosenOre, veinGroup, MAX_VEIN_BLOCKS, arrivalPos, boundMin, boundMax);
        Set<BlockPos> seen = new HashSet<>();
        for (PlanStep s : steps) {
            seen.add(s.pos());
        }
        for (PlanStep v : vein) {
            if (seen.add(v.pos())) {
                steps.add(v);
            }
        }
        return steps;
    }

    private static List<PlanStep> planNextMatchingVein(
            Level level,
            BlockPos entityPos,
            BlockPos center,
            int radius,
            Predicate<Block> blockMatcher,
            Set<BlockPos> blacklisted,
            Predicate<BlockPos> canWalkDirectly,
            BlockPos linkedChestPos
    ) {
        int r = Math.max(4, Math.min(48, radius));
        int[] shells = (r > 24)
                ? new int[]{12, 24, r}
                : (r > 12 ? new int[]{12, r} : new int[]{r});

        MiningPathfinder.WorldView worldView = null;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        int prevShellR = -1;
        Predicate<BlockState> sectionPredicate = state -> !state.isAir() && blockMatcher.test(state.getBlock());

        for (int shellR : shells) {
            int minY = Math.max(level.getMinBuildHeight() + 1, center.getY() - shellR);
            int maxY = Math.min(level.getMaxBuildHeight() - 2, center.getY() + shellR);
            int shellRSq = shellR * shellR;
            int prevShellRSq = prevShellR < 0 ? -1 : prevShellR * prevShellR;
            List<OreCandidate> candidates = new ArrayList<>();

            int minX = center.getX() - shellR;
            int maxX = center.getX() + shellR;
            int minZ = center.getZ() - shellR;
            int maxZ = center.getZ() + shellR;
            int minCx = minX >> 4;
            int maxCx = maxX >> 4;
            int minCz = minZ >> 4;
            int maxCz = maxZ >> 4;
            int minSecIdx = Math.max(0, level.getSectionIndex(minY));
            int maxSecIdx = Math.min(level.getSectionsCount() - 1, level.getSectionIndex(maxY));

            for (int cz = minCz; cz <= maxCz; cz++) {
                int chunkZStart = Math.max(minZ, cz << 4);
                int chunkZEnd = Math.min(maxZ, (cz << 4) + 15);
                for (int cx = minCx; cx <= maxCx; cx++) {
                    ChunkAccess chunk = level.getChunk(cx, cz, ChunkStatus.FULL, false);
                    if (chunk == null) continue;

                    int chunkXStart = Math.max(minX, cx << 4);
                    int chunkXEnd = Math.min(maxX, (cx << 4) + 15);
                    for (int secIdx = minSecIdx; secIdx <= maxSecIdx; secIdx++) {
                        LevelChunkSection section = chunk.getSection(secIdx);
                        if (section == null || section.hasOnlyAir() || !section.maybeHas(sectionPredicate)) {
                            continue;
                        }
                        int secMinY = level.getSectionYFromSectionIndex(secIdx) << 4;
                        int yStart = Math.max(minY, secMinY);
                        int yEnd = Math.min(maxY, secMinY + 15);

                        for (int wz = chunkZStart; wz <= chunkZEnd; wz++) {
                            int dz = wz - center.getZ();
                            int lz = wz & 15;
                            for (int wx = chunkXStart; wx <= chunkXEnd; wx++) {
                                int dx = wx - center.getX();
                                int horizSq = dx * dx + dz * dz;
                                if (horizSq > shellRSq) continue;
                                int lx = wx & 15;
                                boolean inInnerXZ = prevShellRSq >= 0 && horizSq <= prevShellRSq;

                                for (int y = yStart; y <= yEnd; y++) {
                                    if (inInnerXZ && Math.abs(y - center.getY()) <= prevShellR) {
                                        continue;
                                    }
                                    BlockState state = section.getBlockState(lx, y & 15, lz);
                                    if (state.isAir() || !blockMatcher.test(state.getBlock())) continue;

                                    cursor.set(wx, y, wz);
                                    if (blacklisted != null && blacklisted.contains(cursor)) continue;
                                    if (linkedChestPos != null && linkedChestPos.equals(cursor)) continue;
                                    if (state.getDestroySpeed(level, cursor) < 0) continue;

                                    BlockPos immutablePos = cursor.immutable();
                                    double dSq = immutablePos.distSqr(entityPos);
                                    double vertPenalty = Math.abs(y - entityPos.getY()) * 2.5;
                                    double score = dSq + vertPenalty;
                                    candidates.add(new OreCandidate(immutablePos, dSq, score));
                                }
                            }
                        }
                    }
                }
            }

            prevShellR = shellR;
            if (candidates.isEmpty()) {
                continue;
            }

            sortAndScoreExposedCandidates(level, candidates);

            if (worldView == null) {
                worldView = MiningPathfinder.WorldView.fromLevel(level, linkedChestPos);
            }
            List<PlanStep> steps = buildOrePlanFromCandidates(
                    level, worldView, entityPos, candidates, canWalkDirectly, 650, 450, null, null);
            if (!steps.isEmpty()) {
                return steps;
            }
        }

        return List.of();
    }

    private static boolean hasExposedFace(Level level, BlockPos pos) {
        for (Direction d : Direction.values()) {
            BlockPos adj = pos.relative(d);
            if (level.isLoaded(adj) && !level.getBlockState(adj).blocksMotion()) {
                return true;
            }
        }
        return false;
    }

    private static List<PlanStep> floodFillBlocks(Level level, BlockPos start, Set<Block> targetBlocks, int limit, BlockPos anchorPos) {
        return floodFillBlocks(level, start, targetBlocks, limit, anchorPos, null, null);
    }

    private static List<PlanStep> floodFillBlocks(
            Level level,
            BlockPos start,
            Set<Block> targetBlocks,
            int limit,
            BlockPos anchorPos,
            BlockPos boundMin,
            BlockPos boundMax
    ) {
        int bMinX = boundMin != null && boundMax != null ? Math.min(boundMin.getX(), boundMax.getX()) : Integer.MIN_VALUE;
        int bMaxX = boundMin != null && boundMax != null ? Math.max(boundMin.getX(), boundMax.getX()) : Integer.MAX_VALUE;
        int bMinY = boundMin != null && boundMax != null ? Math.min(boundMin.getY(), boundMax.getY()) : Integer.MIN_VALUE;
        int bMaxY = boundMin != null && boundMax != null ? Math.max(boundMin.getY(), boundMax.getY()) : Integer.MAX_VALUE;
        int bMinZ = boundMin != null && boundMax != null ? Math.min(boundMin.getZ(), boundMax.getZ()) : Integer.MIN_VALUE;
        int bMaxZ = boundMin != null && boundMax != null ? Math.max(boundMin.getZ(), boundMax.getZ()) : Integer.MAX_VALUE;

        List<BlockPos> found = new ArrayList<>();
        Set<BlockPos> visited = new HashSet<>();
        Queue<BlockPos> queue = new ArrayDeque<>();
        queue.add(start);
        visited.add(start);

        while (!queue.isEmpty() && found.size() < limit) {
            BlockPos cur = queue.poll();
            if (cur.getX() < bMinX || cur.getX() > bMaxX
                    || cur.getY() < bMinY || cur.getY() > bMaxY
                    || cur.getZ() < bMinZ || cur.getZ() > bMaxZ) {
                continue;
            }
            if (!level.isLoaded(cur)) continue;
            BlockState st = level.getBlockState(cur);
            if (!targetBlocks.contains(st.getBlock())) continue;
            found.add(cur);

            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    for (int dx = -1; dx <= 1; dx++) {
                        if (dx == 0 && dy == 0 && dz == 0) continue;
                        BlockPos next = cur.offset(dx, dy, dz);
                        if (visited.add(next)) {
                            queue.add(next);
                        }
                    }
                }
            }
        }

        BlockPos ref = anchorPos != null ? anchorPos : start;
        BlockPos underfoot = ref.below();
        found.sort(Comparator
                .comparingInt((BlockPos p) -> p.equals(underfoot) ? 1 : 0)
                .thenComparingDouble(p -> p.distSqr(ref)));
        List<PlanStep> steps = new ArrayList<>(found.size());
        for (BlockPos p : found) {
            steps.add(PlanStep.breakBlock(p));
        }
        return steps;
    }

    /**
     * Checks if {@code orePos} is an exposed cave wall/ceiling ore reachable via open air and Golem Lift,
     * avoiding unnecessary cobblestone sky-bridges.
     */
    public static boolean isReachableViaOpenCaveAir(Level level, BlockPos entityPos, BlockPos orePos) {
        if (level == null || entityPos == null || orePos == null) return false;
        boolean hasExposedAirFace = false;
        for (Direction d : Direction.values()) {
            BlockPos adj = orePos.relative(d);
            if (level.isLoaded(adj) && !level.getBlockState(adj).blocksMotion()) {
                hasExposedAirFace = true;
                break;
            }
        }
        if (!hasExposedAirFace) {
            return false;
        }

        // Verify a mostly open-air vertical/diagonal approach beneath the ore
        boolean hasOpenAirColumn = false;
        BlockPos belowOre = orePos.below();
        if (level.isLoaded(belowOre) && !level.getBlockState(belowOre).blocksMotion()) {
            hasOpenAirColumn = true;
        }
        return isOpenAirCaveCandidate(entityPos, orePos, hasExposedAirFace, hasOpenAirColumn);
    }

    /**
     * Pure-logic predicate for open-air cave Golem Lift eligibility (used by unit tests).
     */
    public static boolean isOpenAirCaveCandidate(
            BlockPos entityPos,
            BlockPos orePos,
            boolean hasExposedAirFace,
            boolean hasOpenAirColumn
    ) {
        if (entityPos == null || orePos == null || !hasExposedAirFace || !hasOpenAirColumn) {
            return false;
        }
        int dx = orePos.getX() - entityPos.getX();
        int dy = orePos.getY() - entityPos.getY();
        int dz = orePos.getZ() - entityPos.getZ();
        double horizDist = Math.hypot(dx, dz);
        return horizDist <= 9.5 && dy >= -2 && dy <= 9;
    }
}

package com.greenmine.hearthling.earthling.sim;

import com.greenmine.hearthling.earthling.task.EarthlingWorkState;
import com.greenmine.hearthling.earthling.task.MysticMagicLogic;
import com.greenmine.hearthling.earthling.task.TaskSettings;
import com.greenmine.hearthling.earthling.task.ToolSaverMode;
import com.greenmine.hearthling.entity.EarthlingEntity;
import com.greenmine.hearthling.entity.EarthlingInventory;
import com.greenmine.hearthling.settlement.StationCopperBoostLogic;
import com.greenmine.hearthling.settlement.WorkArea;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;

/**
 * Handles autonomous forestry: safely identifies natural trees (logs attached to non-persistent leaves),
 * fells logs top-down with an Axe (Tool Saver + Linked Chest pull), collects nearby drops,
 * and automatically replants matching saplings on fertile soil.
 */
public final class ForestryController {
    public record ForestryTarget(BlockPos logPos, String logBlockId, boolean isBaseOverSoil, double distSq) {}

    private static final int MAX_CLUSTER_LOGS = 96;
    private static final Map<String, String> LOG_TO_SAPLING = Map.ofEntries(
            Map.entry("minecraft:oak_log", "minecraft:oak_sapling"),
            Map.entry("minecraft:oak_wood", "minecraft:oak_sapling"),
            Map.entry("minecraft:spruce_log", "minecraft:spruce_sapling"),
            Map.entry("minecraft:spruce_wood", "minecraft:spruce_sapling"),
            Map.entry("minecraft:birch_log", "minecraft:birch_sapling"),
            Map.entry("minecraft:birch_wood", "minecraft:birch_sapling"),
            Map.entry("minecraft:jungle_log", "minecraft:jungle_sapling"),
            Map.entry("minecraft:jungle_wood", "minecraft:jungle_sapling"),
            Map.entry("minecraft:acacia_log", "minecraft:acacia_sapling"),
            Map.entry("minecraft:acacia_wood", "minecraft:acacia_sapling"),
            Map.entry("minecraft:dark_oak_log", "minecraft:dark_oak_sapling"),
            Map.entry("minecraft:dark_oak_wood", "minecraft:dark_oak_sapling"),
            Map.entry("minecraft:mangrove_log", "minecraft:mangrove_propagule"),
            Map.entry("minecraft:mangrove_wood", "minecraft:mangrove_propagule"),
            Map.entry("minecraft:cherry_log", "minecraft:cherry_sapling"),
            Map.entry("minecraft:cherry_wood", "minecraft:cherry_sapling")
    );

    private ForestryController() {}

    /**
     * Pure safety predicate: only natural trees (with at least 2 non-persistent leaf blocks) may be felled,
     * protecting wooden houses, pillars, and player builds.
     */
    public static boolean isNaturalTree(int nonPersistentLeafCount) {
        return nonPersistentLeafCount >= 2;
    }

    /**
     * Pure helper mapping a log block ID to its matching sapling item ID, or null if unknown.
     */
    public static String resolveSaplingIdForLog(String logBlockId) {
        if (logBlockId == null || logBlockId.isBlank()) return null;
        String direct = LOG_TO_SAPLING.get(logBlockId);
        if (direct != null) return direct;
        if (logBlockId.endsWith("_log")) {
            return logBlockId.substring(0, logBlockId.length() - 4) + "_sapling";
        }
        return null;
    }

    public static ForestryTarget findNextTarget(
            ServerLevel level,
            EarthlingEntity earthling,
            TaskSettings settings,
            BlockPos origin,
            int radius
    ) {
        if (level == null || earthling == null || settings == null || origin == null) return null;

        WorkArea activeArea = earthling.resolveCurrentWorkArea(level);
        int minY = activeArea != null
                ? Math.max(level.getMinBuildHeight(), activeArea.getMinPos().getY() - 1)
                : Math.max(level.getMinBuildHeight(), origin.getY() - 4);
        int maxY = activeArea != null
                ? Math.min(level.getMaxBuildHeight() - 1, Math.max(activeArea.getMaxPos().getY() + 14, origin.getY() + 14))
                : Math.min(level.getMaxBuildHeight() - 1, origin.getY() + 16);

        int minX = origin.getX() - radius;
        int maxX = origin.getX() + radius;
        int minZ = origin.getZ() - radius;
        int maxZ = origin.getZ() + radius;
        if (minY > maxY) {
            return null;
        }
        int radiusSq = radius * radius;
        int minCx = minX >> 4;
        int maxCx = maxX >> 4;
        int minCz = minZ >> 4;
        int maxCz = maxZ >> 4;
        int minSecIdx = Math.max(0, level.getSectionIndex(minY));
        int maxSecIdx = Math.min(level.getSectionsCount() - 1, level.getSectionIndex(maxY));
        java.util.function.Predicate<BlockState> logSectionPred = s -> !s.isAir() && s.is(BlockTags.LOGS);

        Set<BlockPos> checkedTreeLogs = new HashSet<>();
        ForestryTarget best = null;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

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
                    if (section == null || section.hasOnlyAir() || !section.maybeHas(logSectionPred)) {
                        continue;
                    }
                    int secMinY = level.getSectionYFromSectionIndex(secIdx) << 4;
                    int yStart = Math.max(minY, secMinY);
                    int yEnd = Math.min(maxY, secMinY + 15);

                    for (int wz = chunkZStart; wz <= chunkZEnd; wz++) {
                        int dz = wz - origin.getZ();
                        int lz = wz & 15;
                        for (int wx = chunkXStart; wx <= chunkXEnd; wx++) {
                            int dx = wx - origin.getX();
                            if (dx * dx + dz * dz > radiusSq) continue;
                            if (activeArea != null && !activeArea.containsXZ(wx, wz)) continue;
                            int lx = wx & 15;

                            for (int y = yStart; y <= yEnd; y++) {
                                BlockState state = section.getBlockState(lx, y & 15, lz);
                                if (!state.is(BlockTags.LOGS)) continue;

                                cursor.set(wx, y, wz);
                                BlockPos immutable = cursor.immutable();
                                if (checkedTreeLogs.contains(immutable)) continue;

                                TreeAnalysis tree = analyzeTreeCluster(level, immutable, checkedTreeLogs);
                                if (!isNaturalTree(tree.naturalLeafCount())) continue;

                                // Pick highest log first so canopies fall cleanly without leaving floating wood,
                                // tie-broken by closest horizontal distance
                                for (BlockPos logPos : tree.logs()) {
                                    if (activeArea != null && !activeArea.containsXZ(logPos.getX(), logPos.getZ())) continue;
                                    double dSq = earthling.distanceToSqr(logPos.getX() + 0.5, logPos.getY() + 0.5, logPos.getZ() + 0.5);
                                    boolean baseOverSoil = isPlantableSoil(level.getBlockState(logPos.below()));
                                    if (best == null || isBetterChopCandidate(logPos, dSq, best)) {
                                        ResourceLocation rl = BuiltInRegistries.BLOCK.getKey(level.getBlockState(logPos).getBlock());
                                        best = new ForestryTarget(logPos, rl != null ? rl.toString() : "", baseOverSoil, dSq);
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        if (best == null && activeArea != null && activeArea.isCompostExcessSaplings()) {
            FarmerCompostLogic.tryCompostExcessSaplings(level, earthling, activeArea);
        }
        return best;
    }

    private static boolean isBetterChopCandidate(BlockPos candidate, double candidateDistSq, ForestryTarget currentBest) {
        // Chop higher logs in the same nearby range first; otherwise pick nearest
        if (Math.abs(candidate.getX() - currentBest.logPos().getX()) <= 3
                && Math.abs(candidate.getZ() - currentBest.logPos().getZ()) <= 3) {
            if (candidate.getY() != currentBest.logPos().getY()) {
                return candidate.getY() > currentBest.logPos().getY();
            }
        }
        return candidateDistSq < currentBest.distSq();
    }

    private record TreeAnalysis(List<BlockPos> logs, int naturalLeafCount) {}

    private static TreeAnalysis analyzeTreeCluster(ServerLevel level, BlockPos start, Set<BlockPos> globalVisited) {
        List<BlockPos> logs = new ArrayList<>();
        Set<BlockPos> localVisited = new HashSet<>();
        Queue<BlockPos> queue = new ArrayDeque<>();
        queue.add(start);
        localVisited.add(start);

        int naturalLeaves = 0;
        Set<BlockPos> countedLeaves = new HashSet<>();

        while (!queue.isEmpty() && logs.size() < MAX_CLUSTER_LOGS) {
            BlockPos pos = queue.poll();
            logs.add(pos);
            globalVisited.add(pos);

            // Check 26-connected neighbors for logs & adjacent natural leaves
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        if (dx == 0 && dy == 0 && dz == 0) continue;
                        BlockPos n = pos.offset(dx, dy, dz);
                        if (!level.isLoaded(n)) continue;
                        BlockState st = level.getBlockState(n);
                        if (st.is(BlockTags.LOGS)) {
                            if (localVisited.add(n)) {
                                queue.add(n);
                            }
                        } else if (st.is(BlockTags.LEAVES) && countedLeaves.add(n)) {
                            boolean persistent = st.hasProperty(LeavesBlock.PERSISTENT) && st.getValue(LeavesBlock.PERSISTENT);
                            if (!persistent) {
                                naturalLeaves++;
                            }
                        }
                    }
                }
            }
        }
        return new TreeAnalysis(logs, naturalLeaves);
    }

    public static boolean executeTarget(
            ServerLevel level,
            EarthlingEntity earthling,
            TaskSettings settings,
            ForestryTarget target
    ) {
        if (target == null || !level.isLoaded(target.logPos())) return false;
        BlockPos pos = target.logPos();
        BlockState state = level.getBlockState(pos);
        if (!state.is(BlockTags.LOGS)) return false;

        if (!earthling.ensureStorageReadyForHarvest(settings)) return false;

        EarthlingInventory inv = earthling.getEarthlingInventory();
        ServerLevel chestLevel = earthling.resolveLinkedChestLevel(level.getServer());
        BlockPos chestPos = earthling.getLinkedChestPos();
        ToolSaverMode saver = settings.getToolSaverMode();

        int axeSlot = inv.ensureToolMatching(s -> s.getItem() instanceof AxeItem, saver, chestLevel, chestPos);
        if (axeSlot < 0) {
            earthling.syncInventoryToClient();
            earthling.setWorkState(EarthlingWorkState.PAUSED_NO_TOOL);
            earthling.notifyOwnerThrottled("msg.hearthling.alert.no_tool", EarthlingWorkState.PAUSED_NO_TOOL);
            return false;
        }
        inv.setActiveToolSlot(axeSlot);
        earthling.syncHeldTool();

        ItemStack axe = inv.getHandler().getStackInSlot(axeSlot);
        List<ItemStack> drops = Block.getDrops(state, level, pos, level.getBlockEntity(pos), earthling, axe);
        level.destroyBlock(pos, false, earthling);
        earthling.swing(InteractionHand.MAIN_HAND);
        inv.damageToolInSlot(axeSlot, 1, earthling, saver);

        // Collect nearby fallen saplings/apples/sticks around the tree base too
        AABB pickupBox = new AABB(pos).inflate(3.5, 4.0, 3.5);
        List<ItemEntity> groundItems = level.getEntitiesOfClass(ItemEntity.class, pickupBox, ItemEntity::isAlive);
        List<ItemStack> allDrops = new ArrayList<>(drops);
        for (ItemEntity ie : groundItems) {
            if (!ie.getItem().isEmpty()) {
                allDrops.add(ie.getItem().copy());
            }
            ie.discard();
        }
        if (StationCopperBoostService.tryConsumeBoostCharge(level, earthling, pos)) {
            cleaveConnectedCopperLogs(level, earthling, pos, axe, allDrops);
        }
        earthling.syncHeldTool();

        // Replant sapling if this was the base log sitting on fertile soil
        if (isPlantableSoil(level.getBlockState(pos.below())) && level.getBlockState(pos).isAir()) {
            tryReplantSapling(level, earthling, pos, target.logBlockId(), allDrops, chestLevel, chestPos);
        }

        if ((earthling.hasMysticHarvestFlockBuff() || earthling.hasMysticFortuneHasteBuff()) && !allDrops.isEmpty()) {
            int bonus = MysticMagicLogic.rollBonusDropCount(0.35D, 1, level.random.nextDouble());
            if (bonus > 0) {
                ItemStack first = allDrops.get(0);
                if (!first.isEmpty() && first.getMaxStackSize() > 1) {
                    allDrops.add(first.copyWithCount(bonus));
                }
            }
        }

        earthling.routeDropsToChestOrGround(level, pos, allDrops);
        return true;
    }

    private static void cleaveConnectedCopperLogs(
            ServerLevel level,
            EarthlingEntity earthling,
            BlockPos origin,
            ItemStack axe,
            List<ItemStack> allDrops
    ) {
        WorkArea area = earthling.resolveCurrentWorkArea(level);
        int maxExtras = StationCopperBoostLogic.computeMaxForestryExtras(area != null ? area.getCopperCharge() : 0);
        if (maxExtras <= 0) return;

        Queue<BlockPos> queue = new ArrayDeque<>();
        Set<BlockPos> visited = new HashSet<>();
        visited.add(origin);
        queue.add(origin);
        int broken = 0;

        while (!queue.isEmpty() && broken < maxExtras) {
            BlockPos cur = queue.poll();
            for (int dy = -1; dy <= 1 && broken < maxExtras; dy++) {
                for (int dx = -1; dx <= 1 && broken < maxExtras; dx++) {
                    for (int dz = -1; dz <= 1 && broken < maxExtras; dz++) {
                        if (dx == 0 && dy == 0 && dz == 0) continue;
                        BlockPos next = cur.offset(dx, dy, dz);
                        if (!visited.add(next) || !level.isLoaded(next)) continue;
                        BlockState nextState = level.getBlockState(next);
                        if (!nextState.is(BlockTags.LOGS)) continue;
                        List<ItemStack> extraDrops = Block.getDrops(
                                nextState, level, next, level.getBlockEntity(next), earthling, axe);
                        level.destroyBlock(next, false, earthling);
                        allDrops.addAll(extraDrops);
                        StationCopperBoostService.tryConsumeBoostCharge(level, earthling, next);
                        broken++;
                        queue.add(next);
                    }
                }
            }
        }
    }

    private static void tryReplantSapling(
            ServerLevel level,
            EarthlingEntity earthling,
            BlockPos pos,
            String logBlockId,
            List<ItemStack> collectedDrops,
            ServerLevel chestLevel,
            BlockPos chestPos
    ) {
        String desiredSaplingId = resolveSaplingIdForLog(logBlockId);
        Item desiredItem = resolveSaplingItem(desiredSaplingId);

        ItemStack sapling = ItemStack.EMPTY;
        if (desiredItem != null) {
            sapling = takeMatchingFromDrops(collectedDrops, s -> s.is(desiredItem));
            if (sapling.isEmpty()) {
                sapling = earthling.getEarthlingInventory().extractOne(s -> s.is(desiredItem), chestLevel, chestPos);
            }
        }
        if (sapling.isEmpty()) {
            sapling = takeMatchingFromDrops(collectedDrops, s -> s.is(ItemTags.SAPLINGS));
        }
        if (sapling.isEmpty()) {
            sapling = earthling.getEarthlingInventory().extractOne(s -> s.is(ItemTags.SAPLINGS), chestLevel, chestPos);
        }

        if (!sapling.isEmpty() && sapling.getItem() instanceof BlockItem bi) {
            BlockState plantState = bi.getBlock().defaultBlockState();
            if (plantState.canSurvive(level, pos)) {
                level.setBlock(pos, plantState, Block.UPDATE_ALL);
                SoundType st = plantState.getSoundType(level, pos, earthling);
                level.playSound(null, pos, st.getPlaceSound(), SoundSource.BLOCKS, 0.7f, 1.0f);
            }
        }
    }

    private static ItemStack takeMatchingFromDrops(List<ItemStack> drops, java.util.function.Predicate<ItemStack> matcher) {
        for (int i = 0; i < drops.size(); i++) {
            ItemStack s = drops.get(i);
            if (!s.isEmpty() && matcher.test(s)) {
                ItemStack one = s.copyWithCount(1);
                s.shrink(1);
                if (s.isEmpty()) {
                    drops.remove(i);
                }
                return one;
            }
        }
        return ItemStack.EMPTY;
    }

    private static Item resolveSaplingItem(String id) {
        if (id == null || id.isBlank()) return null;
        ResourceLocation rl = ResourceLocation.tryParse(id);
        return (rl != null && BuiltInRegistries.ITEM.containsKey(rl)) ? BuiltInRegistries.ITEM.get(rl) : null;
    }

    private static boolean isPlantableSoil(BlockState below) {
        return below.is(BlockTags.DIRT) || below.is(Blocks.GRASS_BLOCK) || below.is(Blocks.MOSS_BLOCK);
    }
}

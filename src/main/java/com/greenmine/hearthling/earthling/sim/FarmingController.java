package com.greenmine.hearthling.earthling.sim;

import com.greenmine.hearthling.earthling.task.MysticMagicLogic;
import com.greenmine.hearthling.earthling.task.TaskSettings;
import com.greenmine.hearthling.earthling.task.ToolSaverMode;
import com.greenmine.hearthling.entity.EarthlingEntity;
import com.greenmine.hearthling.entity.EarthlingInventory;
import com.greenmine.hearthling.settlement.FarmCropFilter;
import com.greenmine.hearthling.settlement.StationCopperBoostLogic;
import com.greenmine.hearthling.settlement.WorkArea;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.AttachedStemBlock;
import net.minecraft.world.level.block.BambooStalkBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.PumpkinBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.SugarCaneBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.SpecialPlantable;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.function.Predicate;

/**
 * Handles autonomous farming across vanilla and modded crops:
 * mature crop harvest + replant, right-click bush/vine harvest, stem/tall crops,
 * sweet berries, optional bone meal acceleration, and optional auto-tilling.
 */
public final class FarmingController {
    public enum FarmActionType {
        HARVEST_REPLANT,
        HARVEST_BERRY,
        HARVEST_BLOCK_CROP,
        PLANT_SEED,
        BONEMEAL,
        TILL_SOIL,
        COMPOST_OVERFLOW
    }

    public record FarmTarget(BlockPos pos, FarmActionType actionType, double distSq) {}

    private FarmingController() {}

    public static FarmTarget findNextTarget(
            ServerLevel level,
            EarthlingEntity earthling,
            TaskSettings settings,
            BlockPos origin,
            int radius
    ) {
        return findNextTarget(level, earthling, settings, origin, radius, null);
    }

    public static FarmTarget findNextTarget(
            ServerLevel level,
            EarthlingEntity earthling,
            TaskSettings settings,
            BlockPos origin,
            int radius,
            Predicate<BlockPos> skipPos
    ) {
        if (level == null || earthling == null || settings == null || origin == null) return null;

        EarthlingInventory inv = earthling.getEarthlingInventory();
        ServerLevel chestLevel = earthling.resolveLinkedChestLevel(level.getServer());
        BlockPos chestPos = earthling.getLinkedChestPos();
        boolean hasBoneMeal = settings.isFarmUseBoneMeal()
                && inv.hasMatching(s -> s.is(Items.BONE_MEAL), chestLevel, chestPos);
        FarmCropFilter cropFilter = earthling.getActiveFarmCropFilter();
        WorkArea activeArea = earthling.resolveCurrentWorkArea(level);
        List<ItemStack> seedSamples = inv.collectMatchingSamples(
                s -> SeedCompatHelper.matchesSeedFilter(s, cropFilter),
                chestLevel,
                chestPos,
                16
        );
        boolean hasSeed = !seedSamples.isEmpty();
        boolean wantTill = settings.isFarmAutoTill() || (activeArea != null && activeArea.isSmartHydrationEnabled());
        boolean hasHoe = wantTill
                && inv.canEnsureToolMatching(s -> s.getItem() instanceof HoeItem, settings.getToolSaverMode(), chestLevel, chestPos);

        FarmTarget bestHarvest = null;
        FarmTarget bestPlant = null;
        FarmTarget bestBonemeal = null;
        FarmTarget bestTill = null;

        int minX = origin.getX() - radius;
        int maxX = origin.getX() + radius;
        int minY = Math.max(level.getMinBuildHeight(), origin.getY() - 4);
        int maxY = Math.min(level.getMaxBuildHeight() - 1, origin.getY() + 4);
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
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos waterScratch = new BlockPos.MutableBlockPos();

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
                    if (section == null || section.hasOnlyAir()) continue;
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
                                if (state.isAir()) continue;

                                cursor.set(wx, y, wz);
                                double distSq = earthling.distanceToSqr(wx + 0.5, y + 0.5, wz + 0.5);
                                Block block = state.getBlock();

                                if (bestHarvest == null || distSq < bestHarvest.distSq()) {
                                    if (isHarvestableReplantCrop(block, state) && !isSkipped(skipPos, cursor)) {
                                        bestHarvest = new FarmTarget(cursor.immutable(), FarmActionType.HARVEST_REPLANT, distSq);
                                        continue;
                                    }
                                    if (block instanceof SweetBerryBushBlock && state.getValue(SweetBerryBushBlock.AGE) >= 3
                                            && !isSkipped(skipPos, cursor)) {
                                        bestHarvest = new FarmTarget(cursor.immutable(), FarmActionType.HARVEST_BERRY, distSq);
                                        continue;
                                    }
                                    if (isHarvestableBlockOrTallCrop(level, cursor, block)) {
                                        BlockPos targetPos = resolveTallTopPos(level, cursor, block);
                                        if (!isSkipped(skipPos, targetPos)) {
                                            double tDistSq = earthling.distanceToSqr(targetPos.getX() + 0.5, targetPos.getY() + 0.5, targetPos.getZ() + 0.5);
                                            if (bestHarvest == null || tDistSq < bestHarvest.distSq()) {
                                                bestHarvest = new FarmTarget(targetPos, FarmActionType.HARVEST_BLOCK_CROP, tDistSq);
                                            }
                                        }
                                        continue;
                                    }
                                }

                                if (bestHarvest != null) {
                                    continue;
                                }

                                boolean checkPlant = hasSeed && (bestPlant == null || distSq < bestPlant.distSq());
                                boolean checkTill = hasHoe && bestPlant == null && bestBonemeal == null
                                        && (bestTill == null || distSq < bestTill.distSq());
                                if (checkPlant || checkTill) {
                                    boolean tillableHere = hasHoe && isTillableSoilNearWater(level, cursor, state, waterScratch);
                                    if (checkPlant && canPlantAnySampleHere(level, cursor, state, seedSamples, tillableHere)) {
                                        BlockPos plantPos = cursor.above().immutable();
                                        if (!isSkipped(skipPos, plantPos)) {
                                            bestPlant = new FarmTarget(plantPos, FarmActionType.PLANT_SEED, distSq);
                                        }
                                        continue;
                                    }
                                    if (checkTill && tillableHere && !isSkipped(skipPos, cursor)) {
                                        bestTill = new FarmTarget(cursor.immutable(), FarmActionType.TILL_SOIL, distSq);
                                        continue;
                                    }
                                }

                                if (bestPlant == null && hasBoneMeal
                                        && (bestBonemeal == null || distSq < bestBonemeal.distSq())
                                        && !isSkipped(skipPos, cursor)
                                        && isBonemealCandidate(level, cursor, block, state)) {
                                    bestBonemeal = new FarmTarget(cursor.immutable(), FarmActionType.BONEMEAL, distSq);
                                }
                            }
                        }
                    }
                }
            }
        }

        if (bestHarvest != null) return bestHarvest;
        if (bestPlant != null) return bestPlant;
        if (bestBonemeal != null) return bestBonemeal;
        if (bestTill != null) return bestTill;

        // Farmer Tool Block: compost excess seeds/crops into Bone Meal only when surplus actually exists
        if (activeArea != null && activeArea.hasStationPos()
                && (activeArea.isCompostExcessSeeds() || activeArea.isCompostExcessCrops())) {
            BlockPos st = activeArea.getStationPos();
            if (!isSkipped(skipPos, st) && FarmerCompostLogic.hasCompostableOverflow(level, earthling, activeArea)) {
                double d = earthling.distanceToSqr(st.getX() + 0.5, st.getY() + 0.5, st.getZ() + 0.5);
                return new FarmTarget(st, FarmActionType.COMPOST_OVERFLOW, d);
            }
        }
        return null;
    }

    private static boolean isSkipped(Predicate<BlockPos> skipPos, BlockPos pos) {
        return skipPos != null && skipPos.test(pos);
    }

    private static boolean canPlantAnySampleHere(
            ServerLevel level,
            BlockPos soilPos,
            BlockState soilState,
            List<ItemStack> seedSamples,
            boolean preferTillingFirst
    ) {
        if (preferTillingFirst && !SeedCompatHelper.isFarmlandSoil(soilState)) {
            // Let Auto-Till prepare dirt/grass into farmland first unless none of our seeds use farmland
            return false;
        }
        boolean allowNonFarmland = !preferTillingFirst;
        for (ItemStack sample : seedSamples) {
            if (SeedCompatHelper.canPlantSeedOnSoil(level, soilPos, soilState, sample, allowNonFarmland)) {
                return true;
            }
        }
        return false;
    }

    public static boolean executeTarget(
            ServerLevel level,
            EarthlingEntity earthling,
            TaskSettings settings,
            FarmTarget target
    ) {
        if (target == null || !level.isLoaded(target.pos())) return false;
        if (target.actionType() == FarmActionType.COMPOST_OVERFLOW) {
            WorkArea area = earthling.resolveCurrentWorkArea(level);
            return FarmerCompostLogic.tryCompostOverflowAtStation(level, earthling, area);
        }
        BlockPos pos = target.pos();
        BlockState state = level.getBlockState(pos);
        EarthlingInventory inv = earthling.getEarthlingInventory();
        ServerLevel chestLevel = earthling.resolveLinkedChestLevel(level.getServer());
        BlockPos chestPos = earthling.getLinkedChestPos();

        switch (target.actionType()) {
            case HARVEST_REPLANT -> {
                if (!isHarvestableReplantCrop(state.getBlock(), state)) return false;
                if (!earthling.ensureStorageReadyForHarvest(settings)) return false;

                // Try right-click harvest first for perennial / vine / bush modded crops
                if (SeedCompatHelper.isGenericModCrop(state.getBlock(), state)
                        && tryRightClickHarvest(level, earthling, pos, state)) {
                    return true;
                }

                List<ItemStack> drops = Block.getDrops(state, level, pos, level.getBlockEntity(pos), earthling, ItemStack.EMPTY);
                BlockState replantState = resolveReplantState(state);
                Item seedItem = resolveSeedItem(level, pos, state);

                level.destroyBlock(pos, false, earthling);
                earthling.swing(InteractionHand.MAIN_HAND);

                boolean replanted = false;
                if (seedItem != null && consumeSeedFromDrops(drops, seedItem)) {
                    replanted = true;
                } else if (seedItem != null) {
                    ItemStack extracted = inv.extractOne(s -> s.is(seedItem), chestLevel, chestPos);
                    if (!extracted.isEmpty()) {
                        replanted = true;
                    }
                }
                if (replanted && replantState != null && replantState.canSurvive(level, pos)) {
                    level.setBlock(pos, replantState, Block.UPDATE_ALL);
                }

                maybeAddMysticHarvestBonus(level, earthling, drops);
                boolean copperBoosted = StationCopperBoostService.tryConsumeBoostCharge(level, earthling, pos);
                if (copperBoosted) {
                    applyCopperFarmBonus(level, pos, drops);
                }
                earthling.routeDropsToChestOrGround(level, pos, drops);
                return true;
            }
            case HARVEST_BERRY -> {
                if (!(state.getBlock() instanceof SweetBerryBushBlock) || state.getValue(SweetBerryBushBlock.AGE) < 3) {
                    return false;
                }
                if (!earthling.ensureStorageReadyForHarvest(settings)) return false;
                if (tryRightClickHarvest(level, earthling, pos, state)) {
                    StationCopperBoostService.tryConsumeBoostCharge(level, earthling, pos);
                    return true;
                }
                int count = 2 + level.random.nextInt(2);
                if (earthling.hasMysticHarvestFlockBuff()) {
                    count += MysticMagicLogic.rollBonusDropCount(0.35D, 1, level.random.nextDouble());
                }
                if (StationCopperBoostService.tryConsumeBoostCharge(level, earthling, pos)
                        && StationCopperBoostLogic.rollChance(StationCopperBoostLogic.FARM_BONUS_DROP_CHANCE, level.random.nextDouble())) {
                    count += 1;
                }
                level.setBlock(pos, state.setValue(SweetBerryBushBlock.AGE, 1), Block.UPDATE_CLIENTS);
                level.playSound(null, pos, SoundEvents.SWEET_BERRY_BUSH_PICK_BERRIES, SoundSource.BLOCKS, 0.9f, 1.0f);
                earthling.swing(InteractionHand.MAIN_HAND);
                earthling.routeDropsToChestOrGround(level, pos, List.of(new ItemStack(Items.SWEET_BERRIES, count)));
                return true;
            }
            case HARVEST_BLOCK_CROP -> {
                if (!isHarvestableBlockOrTallCrop(level, pos, state.getBlock())) return false;
                if (!earthling.ensureStorageReadyForHarvest(settings)) return false;
                List<ItemStack> drops = Block.getDrops(state, level, pos, level.getBlockEntity(pos), earthling, ItemStack.EMPTY);
                level.destroyBlock(pos, false, earthling);
                earthling.swing(InteractionHand.MAIN_HAND);
                maybeAddMysticHarvestBonus(level, earthling, drops);
                if (StationCopperBoostService.tryConsumeBoostCharge(level, earthling, pos)) {
                    applyCopperFarmBonus(level, pos, drops);
                }
                earthling.routeDropsToChestOrGround(level, pos, drops);
                return true;
            }
            case PLANT_SEED -> {
                BlockPos soilPos = pos.below();
                BlockState soilState = level.getBlockState(soilPos);
                if (!level.getBlockState(pos).isAir()) {
                    return false;
                }
                FarmCropFilter cropFilter = earthling.getActiveFarmCropFilter();
                ItemStack seed = inv.extractOne(
                        s -> SeedCompatHelper.matchesSeedFilter(s, cropFilter)
                                && SeedCompatHelper.canPlantSeedOnSoil(level, soilPos, soilState, s, true),
                        chestLevel,
                        chestPos
                );
                if (seed.isEmpty()) return false;
                if (!plantSeedStack(level, earthling, pos, seed)) {
                    inv.insertItem(seed);
                    return false;
                }
                if (StationCopperBoostService.tryConsumeBoostCharge(level, earthling, pos)) {
                    pulseCopperGrowthSparkNearby(level, pos);
                }
                if (level.random.nextInt(5) == 0) {
                    String cropLabel = cropFilter.isAny() ? "crops" : cropFilter.getDisplayName();
                    earthling.showSpeechBubble("Planting " + cropLabel + "...", EarthlingEntity.SpeechStyle.NORMAL, 60);
                }
                return true;
            }
            case BONEMEAL -> {
                if (!isBonemealCandidate(level, pos, state.getBlock(), state)) return false;
                ItemStack meal = inv.extractOne(s -> s.is(Items.BONE_MEAL), chestLevel, chestPos);
                if (meal.isEmpty()) return false;
                if (state.getBlock() instanceof BonemealableBlock growable
                        && growable.isValidBonemealTarget(level, pos, state)) {
                    if (growable.isBonemealSuccess(level, level.random, pos, state)) {
                        growable.performBonemeal(level, level.random, pos, state);
                    }
                    level.levelEvent(1505, pos, 0);
                    earthling.swing(InteractionHand.MAIN_HAND);
                    return true;
                }
                return false;
            }
            case TILL_SOIL -> {
                if (!isTillableSoilNearWater(level, pos, state)) return false;
                int hoeSlot = inv.ensureToolMatching(s -> s.getItem() instanceof HoeItem, settings.getToolSaverMode(), chestLevel, chestPos);
                if (hoeSlot < 0) return false;
                inv.setActiveToolSlot(hoeSlot);
                earthling.syncHeldTool();

                level.setBlock(pos, Blocks.FARMLAND.defaultBlockState(), Block.UPDATE_ALL);
                BlockState farmlandState = level.getBlockState(pos);
                SoundType st = farmlandState.getSoundType(level, pos, earthling);
                level.playSound(null, pos, SoundEvents.HOE_TILL, SoundSource.BLOCKS, 0.9f, st.getPitch());
                earthling.swing(InteractionHand.MAIN_HAND);
                inv.damageToolInSlot(hoeSlot, 1, earthling, settings.getToolSaverMode());
                earthling.syncHeldTool();

                // Plant a filter-matching seed if available in inventory/chest
                BlockPos above = pos.above();
                if (level.getBlockState(above).isAir()) {
                    FarmCropFilter cropFilter = earthling.getActiveFarmCropFilter();
                    ItemStack seed = inv.extractOne(
                            s -> SeedCompatHelper.matchesSeedFilter(s, cropFilter)
                                    && SeedCompatHelper.canPlantSeedOnSoil(level, pos, farmlandState, s, false),
                            chestLevel,
                            chestPos
                    );
                    if (!seed.isEmpty() && !plantSeedStack(level, earthling, above, seed)) {
                        inv.insertItem(seed);
                    }
                }
                return true;
            }
        }
        return false;
    }

    private static boolean tryRightClickHarvest(
            ServerLevel level,
            EarthlingEntity earthling,
            BlockPos pos,
            BlockState beforeState
    ) {
        FakePlayer fakePlayer = FakePlayerFactory.getMinecraft(level);
        fakePlayer.setPos(earthling.getX(), earthling.getY(), earthling.getZ());
        AABB searchBox = new AABB(pos).inflate(1.25);
        List<ItemEntity> preExisting = level.getEntitiesOfClass(ItemEntity.class, searchBox);
        java.util.Set<java.util.UUID> preIds = new java.util.HashSet<>();
        for (ItemEntity ie : preExisting) {
            preIds.add(ie.getUUID());
        }

        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        InteractionResult result = beforeState.useWithoutItem(level, fakePlayer, hit);
        BlockState afterState = level.getBlockState(pos);
        boolean stateChanged = !afterState.equals(beforeState);
        if (!result.consumesAction() && !stateChanged) {
            return false;
        }

        List<ItemStack> harvested = new ArrayList<>();
        for (ItemEntity ie : level.getEntitiesOfClass(ItemEntity.class, searchBox)) {
            if (preIds.contains(ie.getUUID())) continue;
            ItemStack item = ie.getItem();
            if (!item.isEmpty()) {
                harvested.add(item.copy());
            }
            ie.discard();
        }
        if (!stateChanged && harvested.isEmpty()) {
            return false;
        }
        if (!harvested.isEmpty()) {
            earthling.routeDropsToChestOrGround(level, pos, harvested);
        }
        earthling.swing(InteractionHand.MAIN_HAND);
        return true;
    }

    private static boolean plantSeedStack(ServerLevel level, EarthlingEntity earthling, BlockPos plantPos, ItemStack seed) {
        if (seed == null || seed.isEmpty() || !level.getBlockState(plantPos).isAir()) return false;
        if (seed.getItem() instanceof SpecialPlantable sp) {
            if (!sp.canPlacePlantAtPosition(seed, level, plantPos, Direction.UP)) return false;
            sp.spawnPlantAtPosition(seed, level, plantPos, Direction.UP);
            BlockState placed = level.getBlockState(plantPos);
            SoundType st = placed.getSoundType(level, plantPos, earthling);
            level.playSound(null, plantPos, st.getPlaceSound(), SoundSource.BLOCKS, 0.8f, 1.0f);
            earthling.swing(InteractionHand.MAIN_HAND);
            return true;
        }
        if (seed.getItem() instanceof BlockItem bi) {
            BlockState plantState = bi.getBlock().defaultBlockState();
            if (!plantState.canSurvive(level, plantPos)) return false;
            level.setBlock(plantPos, plantState, Block.UPDATE_ALL);
            SoundType st = plantState.getSoundType(level, plantPos, earthling);
            level.playSound(null, plantPos, st.getPlaceSound(), SoundSource.BLOCKS, 0.8f, 1.0f);
            earthling.swing(InteractionHand.MAIN_HAND);
            return true;
        }
        FakePlayer fakePlayer = FakePlayerFactory.getMinecraft(level);
        fakePlayer.setPos(earthling.getX(), earthling.getY(), earthling.getZ());
        ItemStack prevHand = fakePlayer.getItemInHand(InteractionHand.MAIN_HAND);
        fakePlayer.setItemInHand(InteractionHand.MAIN_HAND, seed);
        try {
            BlockPos soilPos = plantPos.below();
            BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(soilPos).add(0, 0.5, 0), Direction.UP, soilPos, false);
            InteractionResult res = seed.useOn(new UseOnContext(level, fakePlayer, InteractionHand.MAIN_HAND, seed, hit));
            if (res.consumesAction() || !level.getBlockState(plantPos).isAir()) {
                earthling.swing(InteractionHand.MAIN_HAND);
                return true;
            }
            return false;
        } finally {
            fakePlayer.setItemInHand(InteractionHand.MAIN_HAND, prevHand);
        }
    }

    private static boolean isHarvestableReplantCrop(Block block, BlockState state) {
        if (block instanceof CropBlock crop) {
            return crop.isMaxAge(state);
        }
        if (block instanceof NetherWartBlock) {
            return state.getValue(NetherWartBlock.AGE) >= NetherWartBlock.MAX_AGE;
        }
        if (block instanceof CocoaBlock) {
            return state.getValue(CocoaBlock.AGE) >= CocoaBlock.MAX_AGE;
        }
        if (SeedCompatHelper.isGenericModCrop(block, state)) {
            IntegerProperty ageProp = SeedCompatHelper.findAgeProperty(state);
            return ageProp != null && state.getValue(ageProp) >= SeedCompatHelper.getMaxAge(ageProp);
        }
        return false;
    }

    private static boolean isHarvestableBlockOrTallCrop(ServerLevel level, BlockPos pos, Block block) {
        if (block instanceof SugarCaneBlock || block instanceof BambooStalkBlock) {
            return level.getBlockState(pos.below()).is(block);
        }
        if (block == Blocks.MELON || block instanceof PumpkinBlock) {
            for (Direction dir : Direction.Plane.HORIZONTAL) {
                Block adj = level.getBlockState(pos.relative(dir)).getBlock();
                if (adj instanceof StemBlock || adj instanceof AttachedStemBlock) {
                    return true;
                }
            }
        }
        return false;
    }

    private static BlockPos resolveTallTopPos(ServerLevel level, BlockPos pos, Block block) {
        if (!(block instanceof SugarCaneBlock || block instanceof BambooStalkBlock)) {
            return pos.immutable();
        }
        BlockPos.MutableBlockPos top = pos.mutable();
        int safety = 0;
        while (safety++ < 16 && level.getBlockState(top.above()).is(block)) {
            top.move(Direction.UP);
        }
        return top.immutable();
    }

    private static boolean isBonemealCandidate(ServerLevel level, BlockPos pos, Block block, BlockState state) {
        if (block instanceof CropBlock crop && !crop.isMaxAge(state)) {
            return crop.isValidBonemealTarget(level, pos, state);
        }
        if (block instanceof SweetBerryBushBlock bush && state.getValue(SweetBerryBushBlock.AGE) < 3) {
            return bush.isValidBonemealTarget(level, pos, state);
        }
        if (SeedCompatHelper.isGenericModCrop(block, state) && block instanceof BonemealableBlock growable) {
            IntegerProperty ageProp = SeedCompatHelper.findAgeProperty(state);
            if (ageProp != null && state.getValue(ageProp) < SeedCompatHelper.getMaxAge(ageProp)) {
                return growable.isValidBonemealTarget(level, pos, state);
            }
        }
        return false;
    }

    private static boolean isTillableSoilNearWater(ServerLevel level, BlockPos pos, BlockState state) {
        return isTillableSoilNearWater(level, pos, state, new BlockPos.MutableBlockPos());
    }

    private static boolean isTillableSoilNearWater(
            ServerLevel level,
            BlockPos pos,
            BlockState state,
            BlockPos.MutableBlockPos check
    ) {
        Block block = state.getBlock();
        if (block != Blocks.DIRT && block != Blocks.GRASS_BLOCK && block != Blocks.DIRT_PATH) {
            return false;
        }
        check.set(pos.getX(), pos.getY() + 1, pos.getZ());
        if (!level.getBlockState(check).isAir()) {
            return false;
        }
        int px = pos.getX();
        int py = pos.getY();
        int pz = pos.getZ();
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                for (int dy = 0; dy <= 1; dy++) {
                    check.set(px + dx, py + dy, pz + dz);
                    if (level.isLoaded(check) && level.getFluidState(check).is(FluidTags.WATER)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static BlockState resolveReplantState(BlockState state) {
        Block block = state.getBlock();
        if (block instanceof CropBlock crop) {
            return crop.getStateForAge(0);
        }
        if (block instanceof NetherWartBlock) {
            return Blocks.NETHER_WART.defaultBlockState();
        }
        if (block instanceof CocoaBlock) {
            return state.setValue(CocoaBlock.AGE, 0);
        }
        if (SeedCompatHelper.isGenericModCrop(block, state)) {
            IntegerProperty ageProp = SeedCompatHelper.findAgeProperty(state);
            if (ageProp != null) {
                return state.setValue(ageProp, SeedCompatHelper.getMinAge(ageProp));
            }
        }
        return null;
    }

    private static Item resolveSeedItem(ServerLevel level, BlockPos pos, BlockState state) {
        Block block = state.getBlock();
        if (block instanceof NetherWartBlock) return Items.NETHER_WART;
        if (block instanceof CocoaBlock) return Items.COCOA_BEANS;
        ItemStack clone = block.getCloneItemStack(level, pos, state);
        if (!clone.isEmpty()) return clone.getItem();
        Item asItem = block.asItem();
        return asItem != Items.AIR ? asItem : null;
    }

    private static boolean consumeSeedFromDrops(List<ItemStack> drops, Item seedItem) {
        Iterator<ItemStack> it = drops.iterator();
        while (it.hasNext()) {
            ItemStack drop = it.next();
            if (!drop.isEmpty() && drop.is(seedItem)) {
                drop.shrink(1);
                if (drop.isEmpty()) {
                    it.remove();
                }
                return true;
            }
        }
        return false;
    }

    private static void maybeAddMysticHarvestBonus(ServerLevel level, EarthlingEntity earthling, List<ItemStack> drops) {
        if (!earthling.hasMysticHarvestFlockBuff() || drops == null || drops.isEmpty()) return;
        int bonus = MysticMagicLogic.rollBonusDropCount(0.35D, 1, level.random.nextDouble());
        if (bonus <= 0) return;
        ItemStack first = drops.get(0);
        if (!first.isEmpty() && first.getMaxStackSize() > 1) {
            drops.add(first.copyWithCount(bonus));
        }
    }

    private static void applyCopperFarmBonus(ServerLevel level, BlockPos pos, List<ItemStack> drops) {
        if (drops != null && !drops.isEmpty()
                && StationCopperBoostLogic.rollChance(StationCopperBoostLogic.FARM_BONUS_DROP_CHANCE, level.random.nextDouble())) {
            ItemStack first = drops.get(0);
            if (!first.isEmpty() && first.getMaxStackSize() > 1) {
                drops.add(first.copyWithCount(1));
            }
        }
        pulseCopperGrowthSparkNearby(level, pos);
    }

    private static void pulseCopperGrowthSparkNearby(ServerLevel level, BlockPos center) {
        for (BlockPos candidate : BlockPos.betweenClosed(center.offset(-2, 0, -2), center.offset(2, 0, 2))) {
            BlockState st = level.getBlockState(candidate);
            if (st.getBlock() instanceof BonemealableBlock growable
                    && (st.getBlock() instanceof CropBlock || st.getBlock() instanceof StemBlock)
                    && growable.isValidBonemealTarget(level, candidate, st)) {
                growable.performBonemeal(level, level.random, candidate, st);
                level.levelEvent(1505, candidate, 0);
                break;
            }
        }
    }
}

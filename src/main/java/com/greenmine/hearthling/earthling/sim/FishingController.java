package com.greenmine.hearthling.earthling.sim;

import com.greenmine.hearthling.earthling.EarthlingActionAnim;
import com.greenmine.hearthling.earthling.task.EarthlingWorkState;
import com.greenmine.hearthling.earthling.task.TaskSettings;
import com.greenmine.hearthling.earthling.task.ToolSaverMode;
import com.greenmine.hearthling.entity.EarthlingEntity;
import com.greenmine.hearthling.entity.EarthlingInventory;
import com.greenmine.hearthling.settlement.FishingLootFilter;
import com.greenmine.hearthling.settlement.FishingLootFilter.CatchCategory;
import com.greenmine.hearthling.settlement.StationCopperBoostLogic;
import com.greenmine.hearthling.settlement.WorkArea;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Handles autonomous Fisherman chores inside a Fishing Work Area (or manual FISH mode):
 * equips a Fishing Rod (Tool Saver + Linked Chest pull), locates a dry shore/dock spot facing
 * water (preferring open water for Treasure), casts a synced bobber, waits for bites scaled by
 * Lure/Haste/rain, rolls vanilla/modded fishing loot tables, applies {@link FishingLootFilter},
 * and deposits catches into the linked chest.
 */
public final class FishingController {
    public record FishingTarget(BlockPos standPos, BlockPos waterPos, boolean openWater, double distSq) {}

    private static final int MAX_WATER_CANDIDATES = 128;
    private static final int RECAST_PAUSE_TICKS = 12;
    private static final int[][] SHORE_OFFSETS = buildShoreOffsets();

    private boolean casting = false;
    private int biteTicksRemaining = 0;
    private int recastCooldownTicks = 0;
    private BlockPos activeStandPos = null;
    private BlockPos activeWaterPos = null;

    private static int[][] buildShoreOffsets() {
        List<int[]> list = new ArrayList<>();
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                int distSq = dx * dx + dz * dz;
                if (distSq >= 4 && distSq <= 20) {
                    list.add(new int[]{dx, dz, distSq});
                }
            }
        }
        list.sort(java.util.Comparator.comparingInt(a -> a[2]));
        int[][] out = new int[list.size()][2];
        for (int i = 0; i < list.size(); i++) {
            out[i][0] = list.get(i)[0];
            out[i][1] = list.get(i)[1];
        }
        return out;
    }

    public void reset(EarthlingEntity earthling) {
        casting = false;
        biteTicksRemaining = 0;
        recastCooldownTicks = 0;
        activeStandPos = null;
        activeWaterPos = null;
        if (earthling != null) {
            earthling.clearFishingBobber();
        }
    }

    public boolean isCasting() {
        return casting;
    }

    public static boolean hasFishableSpot(ServerLevel level, EarthlingEntity earthling, BlockPos origin, int radius) {
        return findNextTarget(level, earthling, origin, radius) != null;
    }

    /**
     * Finds the highest-scoring (standPos, waterPos) pair within the active Fishing Work Area
     * (or around {@code origin} within {@code radius}).
     */
    public static FishingTarget findNextTarget(
            ServerLevel level,
            EarthlingEntity earthling,
            BlockPos origin,
            int radius
    ) {
        if (level == null || earthling == null || origin == null) return null;

        WorkArea activeArea = earthling.resolveCurrentWorkArea(level);
        int minX = activeArea != null ? activeArea.getMinPos().getX() : origin.getX() - radius;
        int maxX = activeArea != null ? activeArea.getMaxPos().getX() : origin.getX() + radius;
        int minY = activeArea != null
                ? Math.max(level.getMinBuildHeight() + 1, activeArea.getMinPos().getY() - 1)
                : Math.max(level.getMinBuildHeight() + 1, origin.getY() - 4);
        int maxY = activeArea != null
                ? Math.min(level.getMaxBuildHeight() - 3, activeArea.getMaxPos().getY() + 2)
                : Math.min(level.getMaxBuildHeight() - 3, origin.getY() + 4);
        int minZ = activeArea != null ? activeArea.getMinPos().getZ() : origin.getZ() - radius;
        int maxZ = activeArea != null ? activeArea.getMaxPos().getZ() : origin.getZ() + radius;
        if (minX > maxX || minY > maxY || minZ > maxZ) return null;

        // Collect water surface blocks via non-blocking chunk section queries
        List<BlockPos> waterSurfaces = new ArrayList<>();
        int minCx = minX >> 4;
        int maxCx = maxX >> 4;
        int minCz = minZ >> 4;
        int maxCz = maxZ >> 4;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

        outer:
        for (int cx = minCx; cx <= maxCx; cx++) {
            for (int cz = minCz; cz <= maxCz; cz++) {
                ChunkAccess chunk = level.getChunk(cx, cz, ChunkStatus.FULL, false);
                if (chunk == null) continue;
                int cMinX = Math.max(minX, cx << 4);
                int cMaxX = Math.min(maxX, (cx << 4) + 15);
                int cMinZ = Math.max(minZ, cz << 4);
                int cMaxZ = Math.min(maxZ, (cz << 4) + 15);

                int minSec = level.getSectionIndex(minY);
                int maxSec = level.getSectionIndex(maxY);
                for (int secIdx = minSec; secIdx <= maxSec; secIdx++) {
                    LevelChunkSection section = chunk.getSection(secIdx);
                    if (section.hasOnlyAir()) continue;
                    int secMinY = Math.max(minY, level.getSectionYFromSectionIndex(secIdx) << 4);
                    int secMaxY = Math.min(maxY, (level.getSectionYFromSectionIndex(secIdx) << 4) + 15);
                    for (int y = secMaxY; y >= secMinY; y--) {
                        for (int x = cMinX; x <= cMaxX; x++) {
                            for (int z = cMinZ; z <= cMaxZ; z++) {
                                cursor.set(x, y, z);
                                if (!isWaterSurfaceBlock(level, cursor)) continue;
                                waterSurfaces.add(cursor.immutable());
                                if (waterSurfaces.size() >= MAX_WATER_CANDIDATES) {
                                    break outer;
                                }
                            }
                        }
                    }
                }
            }
        }

        if (waterSurfaces.isEmpty()) return null;

        // Sort closest to Earthling first and evaluate candidate shore blocks
        BlockPos ePos = earthling.blockPosition();
        waterSurfaces.sort(java.util.Comparator.comparingDouble(p -> p.distSqr(ePos)));

        FishingTarget best = null;
        double bestScore = Double.NEGATIVE_INFINITY;
        int evaluatedWater = 0;

        for (BlockPos waterPos : waterSurfaces) {
            if (++evaluatedWater > 36 && best != null && best.openWater()) {
                break;
            }
            boolean openWater = FishingPlanner.isOpenWaterVolume(
                    waterPos,
                    p -> level.getFluidState(p).is(FluidTags.WATER),
                    p -> isOpenAboveWater(level, p)
            );
            int waterNeighbors = countHorizontalWaterNeighbors(level, waterPos);

            for (int[] off : SHORE_OFFSETS) {
                int sx = waterPos.getX() + off[0];
                int sz = waterPos.getZ() + off[1];
                boolean insideZone = activeArea == null || isWithinAreaMargin(activeArea, sx, sz, 0);
                if (activeArea != null && !insideZone && !isWithinAreaMargin(activeArea, sx, sz, 3)) {
                    continue;
                }

                for (int dy = 2; dy >= -1; dy--) {
                    BlockPos standCandidate = new BlockPos(sx, waterPos.getY() + dy, sz);
                    if (!isStandableDrySpot(level, standCandidate)) continue;
                    if (!hasClearCastLineOfSight(level, earthling, standCandidate, waterPos)) continue;

                    double distSq = standCandidate.distSqr(ePos);
                    double score = FishingPlanner.scoreFishingSpot(distSq, insideZone, openWater, waterNeighbors);
                    if (score > bestScore) {
                        bestScore = score;
                        best = new FishingTarget(standCandidate, waterPos, openWater, distSq);
                    }
                    break;
                }
            }
        }

        return best;
    }

    /**
     * Executes one server tick of fishing once the Earthling has reached {@code target.standPos()}.
     * Returns {@code true} when a catch cycle completes (so mood drain is applied).
     */
    public boolean tickFishing(
            ServerLevel level,
            EarthlingEntity earthling,
            TaskSettings settings,
            FishingTarget target
    ) {
        if (level == null || earthling == null || settings == null || target == null) {
            reset(earthling);
            return false;
        }

        if (!isWaterSurfaceBlock(level, target.waterPos()) || !isStandableDrySpot(level, target.standPos())) {
            reset(earthling);
            return false;
        }

        EarthlingInventory inv = earthling.getEarthlingInventory();
        ServerLevel chestLevel = earthling.resolveLinkedChestLevel(level.getServer());
        BlockPos chestPos = earthling.getLinkedChestPos();
        ToolSaverMode saver = settings.getToolSaverMode();

        int rodSlot = inv.ensureToolMatching(s -> s.getItem() instanceof FishingRodItem, saver, chestLevel, chestPos);
        if (rodSlot < 0) {
            reset(earthling);
            earthling.syncInventoryToClient();
            earthling.setWorkState(EarthlingWorkState.PAUSED_NO_TOOL);
            earthling.notifyOwnerThrottled("msg.hearthling.alert.no_tool", EarthlingWorkState.PAUSED_NO_TOOL);
            return false;
        }
        inv.setActiveToolSlot(rodSlot);
        earthling.syncHeldTool();

        if (!earthling.ensureStorageReadyForHarvest(settings)) {
            reset(earthling);
            return false;
        }

        earthling.setSimActivity(SimActivity.FISHING);
        earthling.setWorkState(EarthlingWorkState.WORKING);
        Vec3 waterCenter = Vec3.atCenterOf(target.waterPos());
        earthling.getLookControl().setLookAt(waterCenter.x, waterCenter.y + 0.35D, waterCenter.z);

        if (recastCooldownTicks > 0) {
            recastCooldownTicks--;
            return false;
        }

        if (!casting || !target.standPos().equals(activeStandPos) || !target.waterPos().equals(activeWaterPos)) {
            startCast(level, earthling, target, inv.getHandler().getStackInSlot(rodSlot));
            return false;
        }

        // Keep bobber synced in case it drifted or cleared
        if (!earthling.isFishingBobberActive()) {
            earthling.setFishingBobber(true, waterCenter.x, target.waterPos().getY() + 0.90D, waterCenter.z);
        }

        // Bite anticipation splash particles near bobber
        if (biteTicksRemaining <= 35 && biteTicksRemaining % 5 == 0) {
            double bx = waterCenter.x + (level.random.nextDouble() - 0.5D) * 0.25D;
            double by = target.waterPos().getY() + 0.95D;
            double bz = waterCenter.z + (level.random.nextDouble() - 0.5D) * 0.25D;
            level.sendParticles(ParticleTypes.SPLASH, bx, by, bz, 3, 0.08D, 0.05D, 0.08D, 0.02D);
        }

        if (--biteTicksRemaining > 0) {
            return false;
        }

        // Bite! Reel in catch
        ItemStack rodStack = inv.getHandler().getStackInSlot(rodSlot);
        completeCatch(level, earthling, settings, target, inv, rodSlot, rodStack, saver);
        return true;
    }

    private void startCast(ServerLevel level, EarthlingEntity earthling, FishingTarget target, ItemStack rod) {
        activeStandPos = target.standPos();
        activeWaterPos = target.waterPos();
        casting = true;

        StationCopperBoostService.isStationBoostReady(level, earthling, earthling.resolveCurrentWorkArea(level));
        int lure = getEnchantLevel(level, rod, Enchantments.LURE);
        boolean raining = level.isRainingAt(target.waterPos().above());
        boolean skyExposed = level.canSeeSky(target.waterPos().above());
        biteTicksRemaining = FishingPlanner.computeBiteTicks(
                lure,
                earthling.getWorkSpeedMultiplier(),
                raining,
                skyExposed,
                level.random.nextDouble()
        );

        earthling.setFishingBobber(
                true,
                target.waterPos().getX() + 0.5D,
                target.waterPos().getY() + 0.90D,
                target.waterPos().getZ() + 0.5D
        );
        earthling.triggerActionAnim(EarthlingActionAnim.CAST, ItemStack.EMPTY);
        earthling.swing(InteractionHand.MAIN_HAND);
        level.playSound(null, earthling.blockPosition(), SoundEvents.FISHING_BOBBER_THROW,
                SoundSource.NEUTRAL, 0.6F, 0.4F / (level.random.nextFloat() * 0.4F + 0.8F));
    }

    private void completeCatch(
            ServerLevel level,
            EarthlingEntity earthling,
            TaskSettings settings,
            FishingTarget target,
            EarthlingInventory inv,
            int rodSlot,
            ItemStack rod,
            ToolSaverMode saver
    ) {
        int luckOfSea = getEnchantLevel(level, rod, Enchantments.LUCK_OF_THE_SEA);
        double luckAttr = earthling.getAttribute(Attributes.LUCK) != null
                ? earthling.getAttributeValue(Attributes.LUCK)
                : 0.0D;
        boolean copperBoosted = StationCopperBoostService.tryConsumeBoostCharge(level, earthling, target.waterPos());
        float luck = FishingPlanner.computeFishingLuck(
                luckOfSea,
                luckAttr,
                earthling.hasMysticFortuneHasteBuff()
        );
        if (copperBoosted) {
            luck += StationCopperBoostLogic.FISHING_BONUS_LUCK;
        }

        CatchCategory pool = FishingPlanner.selectLootPool(target.openWater(), luck, level.random.nextDouble());
        List<ItemStack> rolled = rollFishingTable(level, earthling, target.waterPos(), rod, luck, pool);

        FishingLootFilter filter = earthling.getActiveFishingLootFilter();
        List<ItemStack> kept = new ArrayList<>();
        boolean gotTreasure = pool == CatchCategory.TREASURE;
        for (ItemStack stack : rolled) {
            if (stack == null || stack.isEmpty()) continue;
            if (filter.allowsCatch(stack)) {
                kept.add(stack);
                if (FishingLootFilter.classifyCatch(stack) == CatchCategory.TREASURE) {
                    gotTreasure = true;
                }
            }
        }
        if (copperBoosted && !kept.isEmpty()
                && StationCopperBoostLogic.rollChance(StationCopperBoostLogic.FISHING_DOUBLE_CATCH_CHANCE, level.random.nextDouble())) {
            ItemStack bonusCatch = kept.get(0);
            if (!bonusCatch.isEmpty() && bonusCatch.getMaxStackSize() > 1) {
                kept.add(bonusCatch.copyWithCount(1));
            }
        }

        if (!kept.isEmpty()) {
            earthling.routeDropsToChestOrGround(level, target.standPos(), kept);
        }

        double bx = target.waterPos().getX() + 0.5D;
        double by = target.waterPos().getY() + 0.95D;
        double bz = target.waterPos().getZ() + 0.5D;
        level.sendParticles(ParticleTypes.SPLASH, bx, by, bz, 8, 0.18D, 0.12D, 0.18D, 0.05D);
        earthling.swing(InteractionHand.MAIN_HAND);
        level.playSound(null, earthling.blockPosition(), SoundEvents.FISHING_BOBBER_RETRIEVE,
                SoundSource.NEUTRAL, 0.85F, 0.95F + level.random.nextFloat() * 0.2F);

        if (gotTreasure && !kept.isEmpty()) {
            earthling.triggerActionAnim(EarthlingActionAnim.HAPPY, kept.get(0));
            earthling.showSpeechBubble("Ooh, treasure!", EarthlingEntity.SpeechStyle.NORMAL, 55);
            level.playSound(null, earthling.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP,
                    SoundSource.NEUTRAL, 0.65F, 1.25F);
        }

        inv.damageToolInSlot(rodSlot, 1, earthling, saver);
        earthling.syncHeldTool();

        casting = false;
        biteTicksRemaining = 0;
        recastCooldownTicks = copperBoosted
                ? StationCopperBoostLogic.FISHING_BOOSTED_RECAST_TICKS
                : RECAST_PAUSE_TICKS;
        earthling.clearFishingBobber();
    }

    private static List<ItemStack> rollFishingTable(
            ServerLevel level,
            EarthlingEntity earthling,
            BlockPos waterPos,
            ItemStack rod,
            float luck,
            CatchCategory pool
    ) {
        ResourceKey<LootTable> tableKey = switch (pool) {
            case TREASURE -> BuiltInLootTables.FISHING_TREASURE;
            case JUNK -> BuiltInLootTables.FISHING_JUNK;
            case FISH -> BuiltInLootTables.FISHING_FISH;
        };
        LootParams params = new LootParams.Builder(level)
                .withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(waterPos))
                .withParameter(LootContextParams.TOOL, rod.isEmpty() ? ItemStack.EMPTY : rod.copy())
                .withParameter(LootContextParams.THIS_ENTITY, earthling)
                .withLuck(luck)
                .create(LootContextParamSets.FISHING);

        LootTable table = level.getServer().reloadableRegistries().getLootTable(tableKey);
        List<ItemStack> items = table.getRandomItems(params);
        if (items.isEmpty()) {
            LootTable fallback = level.getServer().reloadableRegistries().getLootTable(BuiltInLootTables.FISHING);
            items = fallback.getRandomItems(params);
        }
        return items;
    }

    private static int getEnchantLevel(ServerLevel level, ItemStack stack, ResourceKey<net.minecraft.world.item.enchantment.Enchantment> key) {
        if (level == null || stack == null || stack.isEmpty()) return 0;
        return level.registryAccess()
                .registryOrThrow(Registries.ENCHANTMENT)
                .getHolder(key)
                .map(holder -> EnchantmentHelper.getItemEnchantmentLevel(holder, stack))
                .orElse(0);
    }

    private static boolean isWaterSurfaceBlock(ServerLevel level, BlockPos pos) {
        if (!level.isLoaded(pos)) return false;
        if (!level.getFluidState(pos).is(FluidTags.WATER)) return false;
        return isOpenAboveWater(level, pos.above());
    }

    private static boolean isOpenAboveWater(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.isAir() || state.is(Blocks.LILY_PAD);
    }

    private static int countHorizontalWaterNeighbors(ServerLevel level, BlockPos pos) {
        int count = 0;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) continue;
                if (level.getFluidState(pos.offset(dx, 0, dz)).is(FluidTags.WATER)) {
                    count++;
                }
            }
        }
        return count;
    }

    private static boolean isWithinAreaMargin(WorkArea area, int x, int z, int margin) {
        return x >= area.getMinPos().getX() - margin && x <= area.getMaxPos().getX() + margin
                && z >= area.getMinPos().getZ() - margin && z <= area.getMaxPos().getZ() + margin;
    }

    private static boolean isStandableDrySpot(ServerLevel level, BlockPos pos) {
        if (!level.isLoaded(pos)) return false;
        if (!level.getFluidState(pos).isEmpty()) return false;
        BlockState at = level.getBlockState(pos);
        BlockState above = level.getBlockState(pos.above());
        if (at.blocksMotion() || above.blocksMotion()) return false;
        if (!level.getFluidState(pos.above()).isEmpty()) return false;
        if (at.is(Blocks.FIRE) || at.is(Blocks.SOUL_FIRE) || at.is(Blocks.CACTUS) || at.is(Blocks.SWEET_BERRY_BUSH)) {
            return false;
        }
        BlockPos belowPos = pos.below();
        BlockState below = level.getBlockState(belowPos);
        if (!below.blocksMotion()) return false;
        return !below.is(Blocks.MAGMA_BLOCK) && !below.is(Blocks.CAMPFIRE) && !below.is(Blocks.SOUL_CAMPFIRE);
    }

    private static boolean hasClearCastLineOfSight(
            ServerLevel level,
            EarthlingEntity earthling,
            BlockPos standPos,
            BlockPos waterPos
    ) {
        Vec3 from = new Vec3(standPos.getX() + 0.5D, standPos.getY() + 1.25D, standPos.getZ() + 0.5D);
        Vec3 to = new Vec3(waterPos.getX() + 0.5D, waterPos.getY() + 1.05D, waterPos.getZ() + 0.5D);
        HitResult hit = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, earthling));
        return hit.getType() == HitResult.Type.MISS
                || hit.getLocation().distanceToSqr(to) <= 1.2D;
    }
}

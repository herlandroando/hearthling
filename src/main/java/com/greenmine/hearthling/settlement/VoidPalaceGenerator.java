package com.greenmine.hearthling.settlement;

import com.greenmine.hearthling.block.BrightTorchBlock;
import com.greenmine.hearthling.block.HearthlingTotemBlock;
import com.greenmine.hearthling.block.MineShaftGateBlock;
import com.greenmine.hearthling.entity.boss.VoidWeaverEntity;
import com.greenmine.hearthling.entity.enemy.HollowHuskEntity;
import com.greenmine.hearthling.entity.enemy.HollowMysticEntity;
import com.greenmine.hearthling.entity.enemy.UmbralWispEntity;
import com.greenmine.hearthling.item.RuneStoneItem;
import com.greenmine.hearthling.registry.ModBlocks;
import com.greenmine.hearthling.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Materializes the Void Crack ground crater, Void Chaos Surge, Earthling-navigable
 * 6-wide Ascending Staircase, and floating Void Weaver's Grand Citadel in a ServerLevel—either
 * progressively over a 10-second (200-tick) sky-cracking ritual or immediately for test harnesses.
 */
public final class VoidPalaceGenerator {
    private static final int CRATER_END_TICK = 75;
    private static final int STAIR_END_TICK = 145;
    private static final int CITADEL_END_TICK = VoidPalaceSavedData.RITUAL_DURATION_TICKS; // 200

    public static final class RitualRuntime {
        final VoidPalaceBlueprint.PalacePlan plan;
        final List<VoidPalaceBlueprint.Placement> craterBatch;
        final List<VoidPalaceBlueprint.Placement> stairBatch;
        final List<VoidPalaceBlueprint.Placement> citadelBatch;
        final List<BlockPos> placedElevated = new ArrayList<>();
        int craterCursor = 0;
        int stairCursor = 0;
        int citadelCursor = 0;

        RitualRuntime(
                VoidPalaceBlueprint.PalacePlan plan,
                List<VoidPalaceBlueprint.Placement> craterBatch,
                List<VoidPalaceBlueprint.Placement> stairBatch,
                List<VoidPalaceBlueprint.Placement> citadelBatch
        ) {
            this.plan = plan;
            this.craterBatch = craterBatch;
            this.stairBatch = stairBatch;
            this.citadelBatch = citadelBatch;
        }
    }

    private VoidPalaceGenerator() {}

    /**
     * Starts the 10-second (200-tick) Void Crack sky-shattering & staged emergence ritual.
     */
    public static VoidPalaceBlueprint.PalacePlan startVoidCrackRitual(
            ServerLevel level,
            @Nullable ServerPlayer player,
            BlockPos riftBase,
            Direction forward
    ) {
        VoidPalaceBlueprint.PalacePlan plan = VoidPalaceBlueprint.generate(riftBase, forward);
        String dim = level.dimension().location().toString();
        UUID activatorId = player != null ? player.getUUID() : null;
        VoidPalaceSavedData saved = VoidPalaceSavedData.get(level.getServer());
        VoidPalaceSavedData.ActivePalace palace = saved.registerRitualPalace(
                dim, plan, level.getGameTime(), activatorId);
        palace.setRuntime(buildRuntime(plan));

        // Initial sky-fracture audio & crater shockwave burst
        level.playSound(null, riftBase, SoundEvents.END_PORTAL_SPAWN, SoundSource.AMBIENT, 1.5f, 0.55f);
        level.playSound(null, riftBase, SoundEvents.GLASS_BREAK, SoundSource.BLOCKS, 1.4f, 0.65f);
        level.sendParticles(ParticleTypes.REVERSE_PORTAL,
                riftBase.getX() + 0.5, riftBase.getY() + 1.5, riftBase.getZ() + 0.5,
                80, 3.0, 2.0, 3.0, 0.14);
        level.sendParticles(ParticleTypes.WITCH,
                riftBase.getX() + 0.5, riftBase.getY() + 1.2, riftBase.getZ() + 0.5,
                50, 2.4, 1.2, 2.4, 0.10);

        saved.broadcastSyncToDimension(level.getServer(), dim);
        return plan;
    }

    /**
     * Advances a cracking Void Palace ritual by one server tick, progressively building the
     * crater (0-3.75s), 6-wide ascending staircase (3.75-7.25s), and floating Grand Citadel (7.25-10s).
     */
    public static boolean tickRitualStep(
            MinecraftServer server,
            ServerLevel level,
            VoidPalaceSavedData.ActivePalace palace
    ) {
        if (palace.isRitualComplete()) return false;

        RitualRuntime rt = palace.getRuntime();
        if (rt == null) {
            VoidPalaceBlueprint.PalacePlan plan = VoidPalaceBlueprint.generate(
                    palace.getRiftBase(), palace.getForward());
            rt = buildRuntime(plan);
            palace.setRuntime(rt);
        }

        int nextTick = palace.getRitualElapsedTicks() + 1;
        palace.setRitualElapsedTicks(nextTick);
        BlockPos riftBase = rt.plan.riftBase();

        // Stage 1: Ground Void Crater & Obsidian Rift Spikes (ticks 1..75)
        if (nextTick <= CRATER_END_TICK || rt.craterCursor < rt.craterBatch.size()) {
            float frac = Math.min(1.0F, nextTick / (float) CRATER_END_TICK);
            int target = Math.min(rt.craterBatch.size(), Math.round(frac * rt.craterBatch.size()));
            rt.craterCursor = placeBatchRange(level, rt.craterBatch, rt.craterCursor, target,
                    rt.plan.forward(), riftBase, rt.placedElevated, true);
        }

        // Stage 2: 6-Wide Ascending Staircase & Gothic Support Piers (ticks 76..145)
        if (nextTick > CRATER_END_TICK) {
            float frac = Math.min(1.0F, (nextTick - CRATER_END_TICK) / (float) (STAIR_END_TICK - CRATER_END_TICK));
            int target = Math.min(rt.stairBatch.size(), Math.round(frac * rt.stairBatch.size()));
            rt.stairCursor = placeBatchRange(level, rt.stairBatch, rt.stairCursor, target,
                    rt.plan.forward(), riftBase, rt.placedElevated, true);
        }

        // Stage 3: Floating Island & Grand Citadel + Side Turrets + Central Spire (ticks 146..200)
        if (nextTick > STAIR_END_TICK) {
            float frac = Math.min(1.0F, (nextTick - STAIR_END_TICK) / (float) (CITADEL_END_TICK - STAIR_END_TICK));
            int target = Math.min(rt.citadelBatch.size(), Math.round(frac * rt.citadelBatch.size()));
            rt.citadelCursor = placeBatchRange(level, rt.citadelBatch, rt.citadelCursor, target,
                    rt.plan.forward(), riftBase, rt.placedElevated, false);
        }

        // Escalating ritual sound & ambient bursts every 15 ticks
        if (nextTick % 15 == 0 && nextTick < CITADEL_END_TICK) {
            float pitch = 0.55F + (nextTick / (float) CITADEL_END_TICK) * 0.75F;
            level.playSound(null, riftBase, SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.BLOCKS, 1.3F, pitch);
            if (nextTick % 30 == 0) {
                level.playSound(null, rt.plan.palaceCenter(), SoundEvents.RESPAWN_ANCHOR_CHARGE,
                        SoundSource.AMBIENT, 1.1F, pitch);
            }
            level.sendParticles(ParticleTypes.WITCH,
                    riftBase.getX() + 0.5, riftBase.getY() + 1.5, riftBase.getZ() + 0.5,
                    22, 3.5, 1.5, 3.5, 0.08);
        }

        if (nextTick >= CITADEL_END_TICK) {
            // Flush any straggler placements deterministically
            rt.craterCursor = placeBatchRange(level, rt.craterBatch, rt.craterCursor, rt.craterBatch.size(),
                    rt.plan.forward(), riftBase, rt.placedElevated, false);
            rt.stairCursor = placeBatchRange(level, rt.stairBatch, rt.stairCursor, rt.stairBatch.size(),
                    rt.plan.forward(), riftBase, rt.placedElevated, false);
            rt.citadelCursor = placeBatchRange(level, rt.citadelBatch, rt.citadelCursor, rt.citadelBatch.size(),
                    rt.plan.forward(), riftBase, rt.placedElevated, false);

            finalizeOpenedPalace(server, level, palace, rt);
        }

        return true;
    }

    /**
     * Immediate one-shot generation (used by unit/automated fast setups if needed).
     */
    public static VoidPalaceBlueprint.PalacePlan openVoidCrack(
            ServerLevel level,
            @Nullable ServerPlayer player,
            BlockPos riftBase,
            Direction forward
    ) {
        VoidPalaceBlueprint.PalacePlan plan = VoidPalaceBlueprint.generate(riftBase, forward);
        List<BlockPos> placedElevated = new ArrayList<>();

        for (VoidPalaceBlueprint.Placement p : plan.placements()) {
            BlockPos pos = p.pos();
            BlockState existing = level.getBlockState(pos);
            if (isProtectedBlock(existing)) {
                continue;
            }
            BlockState target = toBlockState(p.role(), plan.forward());
            if (target.isAir() && existing.isAir()) {
                continue;
            }
            level.setBlock(pos, target, Block.UPDATE_ALL);
            if (p.role() != VoidPalaceBlueprint.BlockRole.AIR && pos.getY() > riftBase.getY()) {
                placedElevated.add(pos);
            }
        }

        placedElevated.sort(Comparator.comparingInt((BlockPos pos) -> pos.getY()).reversed());
        String dim = level.dimension().location().toString();
        VoidPalaceSavedData saved = VoidPalaceSavedData.get(level.getServer());
        saved.registerPalace(dim, plan, level.getGameTime(), placedElevated);
        saved.broadcastSyncToDimension(level.getServer(), dim);

        playCompletionEffectsAndSpawn(level, player, plan);
        return plan;
    }

    private static void finalizeOpenedPalace(
            MinecraftServer server,
            ServerLevel level,
            VoidPalaceSavedData.ActivePalace palace,
            RitualRuntime rt
    ) {
        rt.placedElevated.sort(Comparator.comparingInt((BlockPos pos) -> pos.getY()).reversed());
        palace.markRitualComplete(rt.placedElevated);

        ServerPlayer activator = palace.getActivatorPlayerId() != null
                ? server.getPlayerList().getPlayer(palace.getActivatorPlayerId()) : null;
        playCompletionEffectsAndSpawn(level, activator, rt.plan);
        if (activator != null) {
            activator.displayClientMessage(
                    net.minecraft.network.chat.Component.translatable("msg.hearthling.void_crack_opened"), false);
        }

        VoidPalaceSavedData.get(server).broadcastSyncToDimension(server, palace.getDimension());
    }

    private static void playCompletionEffectsAndSpawn(
            ServerLevel level,
            @Nullable ServerPlayer player,
            VoidPalaceBlueprint.PalacePlan plan
    ) {
        BlockPos riftBase = plan.riftBase();
        BlockPos palaceCenter = plan.palaceCenter();

        level.playSound(null, riftBase, SoundEvents.END_PORTAL_SPAWN, SoundSource.AMBIENT, 1.6f, 0.7f);
        level.playSound(null, palaceCenter, SoundEvents.TRIDENT_THUNDER.value(), SoundSource.HOSTILE, 1.5f, 0.75f);
        level.sendParticles(ParticleTypes.REVERSE_PORTAL,
                riftBase.getX() + 0.5, riftBase.getY() + 1.5, riftBase.getZ() + 0.5,
                72, 3.0, 2.0, 3.0, 0.14);
        level.sendParticles(ParticleTypes.WITCH,
                palaceCenter.getX() + 0.5, palaceCenter.getY() + 3.0, palaceCenter.getZ() + 0.5,
                80, 6.0, 3.0, 6.0, 0.12);

        spawnInitialChaosSurge(level, riftBase);
        spawnPalaceBoss(level, plan);

        if (player != null) {
            SettlementSavedData data = SettlementSavedData.get(level.getServer());
            PlayerSettlement settlement = data.getOrCreate(player.getUUID());
            settlement.getChronicle().recordVoidCrackOpened();
            data.setDirty();
            RuneStoneItem.syncSettlementSnapshot(player);
        }
    }

    private static RitualRuntime buildRuntime(VoidPalaceBlueprint.PalacePlan plan) {
        BlockPos origin = plan.riftBase();
        Direction f = plan.forward();

        List<VoidPalaceBlueprint.Placement> crater = new ArrayList<>();
        List<VoidPalaceBlueprint.Placement> stairs = new ArrayList<>();
        List<VoidPalaceBlueprint.Placement> citadel = new ArrayList<>();

        for (VoidPalaceBlueprint.Placement p : plan.placements()) {
            switch (VoidPalaceBlueprint.classifyRitualStage(p, plan)) {
                case CRATER -> crater.add(p);
                case STAIRCASE -> stairs.add(p);
                case CITADEL -> citadel.add(p);
            }
        }

        // Crater: AIR clears first, then radial spread outward & Y ascending
        crater.sort(Comparator
                .comparingInt((VoidPalaceBlueprint.Placement p) -> p.role() == VoidPalaceBlueprint.BlockRole.AIR ? 0 : 1)
                .thenComparingInt(p -> p.pos().getY())
                .thenComparingDouble(p -> p.pos().distSqr(origin)));

        // Staircase: climb bottom-to-top, clearing AIR before placing steps
        stairs.sort(Comparator
                .comparingInt((VoidPalaceBlueprint.Placement p) -> p.pos().getY())
                .thenComparingInt(p -> (p.pos().getX() - origin.getX()) * f.getStepX()
                        + (p.pos().getZ() - origin.getZ()) * f.getStepZ())
                .thenComparingInt(p -> p.role() == VoidPalaceBlueprint.BlockRole.AIR ? 0 : 1));

        // Citadel: island underbelly up through towers & spire, clearing AIR per level first
        citadel.sort(Comparator
                .comparingInt((VoidPalaceBlueprint.Placement p) -> p.pos().getY())
                .thenComparingInt(p -> p.role() == VoidPalaceBlueprint.BlockRole.AIR ? 0 : 1));

        return new RitualRuntime(plan, crater, stairs, citadel);
    }

    private static int placeBatchRange(
            ServerLevel level,
            List<VoidPalaceBlueprint.Placement> list,
            int startIdx,
            int endIdx,
            Direction forward,
            BlockPos riftBase,
            List<BlockPos> placedElevated,
            boolean emitFrontierSpark
    ) {
        int lastPlacedY = Integer.MIN_VALUE;
        for (int i = startIdx; i < endIdx; i++) {
            VoidPalaceBlueprint.Placement p = list.get(i);
            BlockPos pos = p.pos();
            BlockState existing = level.getBlockState(pos);
            if (isProtectedBlock(existing)) {
                continue;
            }
            BlockState target = toBlockState(p.role(), forward);
            if (target.isAir() && existing.isAir()) {
                continue;
            }
            level.setBlock(pos, target, Block.UPDATE_ALL);
            if (p.role() != VoidPalaceBlueprint.BlockRole.AIR && pos.getY() > riftBase.getY()) {
                placedElevated.add(pos);
            }
            if (emitFrontierSpark && p.role() != VoidPalaceBlueprint.BlockRole.AIR && pos.getY() != lastPlacedY) {
                lastPlacedY = pos.getY();
                level.sendParticles(ParticleTypes.REVERSE_PORTAL,
                        pos.getX() + 0.5, pos.getY() + 0.8, pos.getZ() + 0.5,
                        2, 0.25, 0.25, 0.25, 0.04);
            }
        }
        return endIdx;
    }

    private static void spawnInitialChaosSurge(ServerLevel level, BlockPos riftBase) {
        for (int i = 0; i < 2; i++) {
            UmbralWispEntity wisp = ModEntities.UMBRAL_WISP.get().create(level);
            if (wisp != null) {
                double ox = (i == 0 ? -3.0 : 3.0);
                wisp.moveTo(riftBase.getX() + 0.5 + ox, riftBase.getY() + 2.0, riftBase.getZ() + 0.5, 0.0F, 0.0F);
                level.addFreshEntity(wisp);
            }
        }
        HollowHuskEntity husk = ModEntities.HOLLOW_HUSK.get().create(level);
        if (husk != null) {
            husk.moveTo(riftBase.getX() + 0.5, riftBase.getY() + 1.0, riftBase.getZ() + 2.5, 0.0F, 0.0F);
            husk.initSpawnLoadout(level, level.getCurrentDifficultyAt(riftBase).getEffectiveDifficulty(), true);
            level.addFreshEntity(husk);
        }
        HollowMysticEntity mystic = ModEntities.HOLLOW_MYSTIC.get().create(level);
        if (mystic != null) {
            mystic.moveTo(riftBase.getX() - 2.0, riftBase.getY() + 1.0, riftBase.getZ() + 3.5, 0.0F, 0.0F);
            mystic.initSpawnLoadout(level, level.getCurrentDifficultyAt(riftBase).getEffectiveDifficulty(), true);
            level.addFreshEntity(mystic);
        }
    }

    /**
     * Spawns The Void Weaver perched inside the Citadel courtyard altar, waiting for intruders.
     */
    private static void spawnPalaceBoss(ServerLevel level, VoidPalaceBlueprint.PalacePlan plan) {
        VoidWeaverEntity boss = ModEntities.VOID_WEAVER.get().create(level);
        if (boss != null) {
            BlockPos pos = plan.bossSpawnPos();
            boss.setAnchorPos(pos);
            boss.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5,
                    plan.forward().getOpposite().toYRot(), 0.0F);
            boss.setPersistenceRequired();
            level.addFreshEntity(boss);
        }
    }

    private static boolean isProtectedBlock(BlockState state) {
        Block block = state.getBlock();
        return block instanceof HearthlingTotemBlock
                || block instanceof BrightTorchBlock
                || block instanceof MineShaftGateBlock
                || block instanceof ChestBlock;
    }

    private static BlockState toBlockState(VoidPalaceBlueprint.BlockRole role, Direction forward) {
        return switch (role) {
            case AIR -> Blocks.AIR.defaultBlockState();
            case OBSIDIAN -> Blocks.OBSIDIAN.defaultBlockState();
            case CRYING_OBSIDIAN -> Blocks.CRYING_OBSIDIAN.defaultBlockState();
            case DEEPSLATE_BRICKS -> Blocks.DEEPSLATE_BRICKS.defaultBlockState();
            case DEEPSLATE_BRICK_STAIRS -> Blocks.DEEPSLATE_BRICK_STAIRS.defaultBlockState()
                    .setValue(StairBlock.FACING, forward);
            case DEEPSLATE_TILES -> Blocks.DEEPSLATE_TILES.defaultBlockState();
            case DEEPSLATE_TILE_STAIRS -> Blocks.DEEPSLATE_TILE_STAIRS.defaultBlockState()
                    .setValue(StairBlock.FACING, forward);
            case DEEPSLATE_TILE_WALL -> Blocks.DEEPSLATE_TILE_WALL.defaultBlockState();
            case COBBLED_DEEPSLATE -> Blocks.COBBLED_DEEPSLATE.defaultBlockState();
            case POLISHED_BLACKSTONE_BRICKS -> Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
            case POLISHED_BLACKSTONE_BRICK_STAIRS -> Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS.defaultBlockState()
                    .setValue(StairBlock.FACING, forward);
            case POLISHED_BLACKSTONE_BRICK_WALL -> Blocks.POLISHED_BLACKSTONE_BRICK_WALL.defaultBlockState();
            case POLISHED_BLACKSTONE_BRICK_SLAB -> Blocks.POLISHED_BLACKSTONE_BRICK_SLAB.defaultBlockState();
            case AMETHYST_BLOCK -> Blocks.AMETHYST_BLOCK.defaultBlockState();
            case AMETHYST_CLUSTER -> Blocks.AMETHYST_CLUSTER.defaultBlockState();
            case PURPLE_STAINED_GLASS -> Blocks.PURPLE_STAINED_GLASS.defaultBlockState();
            case MAGENTA_STAINED_GLASS -> Blocks.MAGENTA_STAINED_GLASS.defaultBlockState();
            case SOUL_LANTERN -> Blocks.SOUL_LANTERN.defaultBlockState();
            case CHAIN -> Blocks.CHAIN.defaultBlockState();
            case END_ROD -> Blocks.END_ROD.defaultBlockState();
            case RIFT_VEIN_STONE -> ModBlocks.RIFT_VEIN_STONE.get().defaultBlockState();
            case VOID_RUNE_PILLAR -> ModBlocks.VOID_RUNE_PILLAR.get().defaultBlockState();
        };
    }
}

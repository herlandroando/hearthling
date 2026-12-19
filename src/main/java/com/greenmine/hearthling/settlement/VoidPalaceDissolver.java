package com.greenmine.hearthling.settlement;

import com.greenmine.hearthling.block.BrightTorchBlock;
import com.greenmine.hearthling.block.HearthlingTotemBlock;
import com.greenmine.hearthling.block.MineShaftGateBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Drives active 10-second Void Crack emergence rituals, dissolves conquered Void Weaver
 * Grand Citadels top-to-bottom after the post-victory grace timer, and syncs active
 * palaces to players on login / dimension change.
 */
public final class VoidPalaceDissolver {
    private static final int TICK_INTERVAL = 4;
    private static final int MAX_BLOCKS_PER_STEP = 128;

    private VoidPalaceDissolver() {}

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            VoidPalaceSavedData.get(sp.server).syncToPlayer(sp);
        }
    }

    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            VoidPalaceSavedData.get(sp.server).syncToPlayer(sp);
        }
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        VoidPalaceSavedData data = VoidPalaceSavedData.get(server);
        List<VoidPalaceSavedData.ActivePalace> palaces = data.getActivePalaces();
        if (palaces.isEmpty()) {
            return;
        }

        boolean changed = false;
        Set<String> dimsNeedingSync = new HashSet<>();

        // 1. Every tick: advance any active 10-second sky-cracking rituals
        for (VoidPalaceSavedData.ActivePalace palace : List.copyOf(palaces)) {
            if (palace.isRitualComplete()) continue;
            ServerLevel level = resolveLevel(server, palace.getDimension());
            if (level == null) continue;
            if (VoidPalaceGenerator.tickRitualStep(server, level, palace)) {
                changed = true;
            }
        }

        // 2. Every TICK_INTERVAL ticks: dissolve conquered palaces top-to-bottom
        if (server.getTickCount() % TICK_INTERVAL == 0) {
            for (VoidPalaceSavedData.ActivePalace palace : palaces) {
                if (!palace.isRitualComplete() || !palace.isDissolving()) continue;
                ServerLevel level = resolveLevel(server, palace.getDimension());
                if (level == null) continue;
                if (level.getGameTime() < palace.getDissolveReadyTick()) continue;

                List<BlockPos> queue = palace.getDissolveQueue();
                int removedThisStep = 0;
                while (!queue.isEmpty() && removedThisStep < MAX_BLOCKS_PER_STEP) {
                    BlockPos pos = queue.remove(0);
                    changed = true;
                    if (!level.isLoaded(pos)) {
                        continue;
                    }
                    BlockState state = level.getBlockState(pos);
                    if (state.isAir() || isProtectedSettlementBlock(state)) {
                        continue;
                    }
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                    if (removedThisStep % 6 == 0) {
                        level.sendParticles(ParticleTypes.WITCH,
                                pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                                2, 0.2, 0.2, 0.2, 0.01);
                    }
                    removedThisStep++;
                }
                if (queue.isEmpty()) {
                    dimsNeedingSync.add(palace.getDimension());
                }
            }
        }

        if (changed) {
            if (data.removeEmptyPalaces()) {
                for (String dim : dimsNeedingSync) {
                    data.broadcastSyncToDimension(server, dim);
                }
            }
            data.setDirty();
        }
    }

    private static ServerLevel resolveLevel(MinecraftServer server, String dimension) {
        ResourceLocation dimLoc = ResourceLocation.tryParse(dimension);
        if (dimLoc == null) return null;
        ResourceKey<Level> key = ResourceKey.create(Registries.DIMENSION, dimLoc);
        return server.getLevel(key);
    }

    private static boolean isProtectedSettlementBlock(BlockState state) {
        Block block = state.getBlock();
        return block instanceof HearthlingTotemBlock
                || block instanceof BrightTorchBlock
                || block instanceof MineShaftGateBlock
                || block instanceof ChestBlock;
    }
}

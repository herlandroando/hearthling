package com.greenmine.hearthling.settlement;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;

import java.util.function.BiConsumer;

/**
 * Iterates loaded {@link LevelChunk#getBlockEntities()} inside a bounding box so chest,
 * furnace, and campfire discovery scales with actual block entities rather than empty volume.
 */
public final class ChunkBlockEntityScanner {
    private ChunkBlockEntityScanner() {}

    public static void forEachInBox(
            Level level,
            BlockPos min,
            BlockPos max,
            BiConsumer<BlockPos, BlockEntity> visitor
    ) {
        if (level == null || min == null || max == null || visitor == null) return;
        forEachInBox(level, min.getX(), min.getY(), min.getZ(), max.getX(), max.getY(), max.getZ(), visitor);
    }

    public static void forEachInBox(
            Level level,
            int minX, int minY, int minZ,
            int maxX, int maxY, int maxZ,
            BiConsumer<BlockPos, BlockEntity> visitor
    ) {
        if (level == null || visitor == null) return;
        int loX = Math.min(minX, maxX);
        int hiX = Math.max(minX, maxX);
        int loY = Math.min(minY, maxY);
        int hiY = Math.max(minY, maxY);
        int loZ = Math.min(minZ, maxZ);
        int hiZ = Math.max(minZ, maxZ);

        int minCx = loX >> 4;
        int maxCx = hiX >> 4;
        int minCz = loZ >> 4;
        int maxCz = hiZ >> 4;

        for (int cz = minCz; cz <= maxCz; cz++) {
            for (int cx = minCx; cx <= maxCx; cx++) {
                ChunkAccess chunk = level.getChunk(cx, cz, ChunkStatus.FULL, false);
                if (!(chunk instanceof LevelChunk lc)) continue;
                for (var entry : lc.getBlockEntities().entrySet()) {
                    BlockPos pos = entry.getKey();
                    if (pos.getX() >= loX && pos.getX() <= hiX
                            && pos.getY() >= loY && pos.getY() <= hiY
                            && pos.getZ() >= loZ && pos.getZ() <= hiZ) {
                        BlockEntity be = entry.getValue();
                        if (be != null && !be.isRemoved()) {
                            visitor.accept(pos, be);
                        }
                    }
                }
            }
        }
    }
}

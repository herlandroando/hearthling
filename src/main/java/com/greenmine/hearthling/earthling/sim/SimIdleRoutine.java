package com.greenmine.hearthling.earthling.sim;

import com.greenmine.hearthling.config.EarthlingServerConfig;
import com.greenmine.hearthling.earthling.task.EarthlingWorkState;
import com.greenmine.hearthling.entity.EarthlingEntity;
import com.greenmine.hearthling.settlement.ChunkBlockEntityScanner;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Sim idle routine when chores are caught up: seeks a cozy lit campfire to rest and gently
 * recover Mood, or leisurely wanders near Work Origin.
 */
public final class SimIdleRoutine {
    private int wanderCooldown = 40;
    private BlockPos wanderTarget = null;
    private int campfireScanCooldown = 0;
    private BlockPos cachedCampfire = null;

    public void reset() {
        wanderCooldown = 20;
        wanderTarget = null;
        campfireScanCooldown = 0;
        cachedCampfire = null;
    }

    public void tick(ServerLevel level, EarthlingEntity earthling, BlockPos origin, int radius) {
        earthling.setSimActivity(SimActivity.RESTING);
        earthling.setWorkState(EarthlingWorkState.RESTING);

        if (--campfireScanCooldown <= 0) {
            campfireScanCooldown = 80;
            cachedCampfire = findNearestLitCampfire(level, earthling, origin, Math.min(radius, 16));
        }

        if (cachedCampfire != null && level.isLoaded(cachedCampfire)) {
            BlockState cfState = level.getBlockState(cachedCampfire);
            if (!(cfState.getBlock() instanceof CampfireBlock) || !cfState.getValue(CampfireBlock.LIT)) {
                cachedCampfire = null;
            }
        }

        if (cachedCampfire != null) {
            double distSq = earthling.distanceToSqr(
                    cachedCampfire.getX() + 0.5,
                    cachedCampfire.getY() + 0.5,
                    cachedCampfire.getZ() + 0.5
            );
            earthling.getLookControl().setLookAt(
                    cachedCampfire.getX() + 0.5,
                    cachedCampfire.getY() + 0.6,
                    cachedCampfire.getZ() + 0.5
            );
            if (distSq > 10.24) {
                if (earthling.getNavigation().isDone()) {
                    earthling.getNavigation().moveTo(
                            cachedCampfire.getX() + 0.5,
                            cachedCampfire.getY(),
                            cachedCampfire.getZ() + 0.5,
                            0.95
                    );
                }
            } else {
                earthling.getNavigation().stop();
                float recoverPerTick = EarthlingServerConfig.SIM_REST_MOOD_RECOVERY_PER_SECOND.get().floatValue() / 20.0f;
                if (recoverPerTick > 0.0f && earthling.getMood() < 100.0f) {
                    earthling.setMood(earthling.getMood() + recoverPerTick);
                    if (level.getGameTime() % 30L == 0L) {
                        level.sendParticles(ParticleTypes.HAPPY_VILLAGER,
                                earthling.getX(), earthling.getY() + 1.1, earthling.getZ(),
                                2, 0.2, 0.15, 0.2, 0.01);
                    }
                }
            }
            return;
        }

        // Gentle base stroll around Work Origin
        if (--wanderCooldown <= 0 || wanderTarget == null) {
            wanderCooldown = 100 + level.random.nextInt(60);
            int rx = level.random.nextInt(13) - 6;
            int rz = level.random.nextInt(13) - 6;
            BlockPos candidate = origin.offset(rx, 0, rz);
            if (level.isLoaded(candidate)) {
                wanderTarget = candidate;
                earthling.getNavigation().moveTo(candidate.getX() + 0.5, candidate.getY(), candidate.getZ() + 0.5, 0.85);
            }
        }
    }

    private static BlockPos findNearestLitCampfire(ServerLevel level, EarthlingEntity earthling, BlockPos origin, int radius) {
        final BlockPos[] best = new BlockPos[1];
        final double[] bestDistSq = {Double.MAX_VALUE};
        int minY = Math.max(level.getMinBuildHeight(), origin.getY() - 4);
        int maxY = Math.min(level.getMaxBuildHeight() - 1, origin.getY() + 4);
        long radiusSq = (long) radius * radius;

        ChunkBlockEntityScanner.forEachInBox(
                level,
                origin.getX() - radius, minY, origin.getZ() - radius,
                origin.getX() + radius, maxY, origin.getZ() + radius,
                (pos, be) -> {
                    if (!(be instanceof CampfireBlockEntity)) return;
                    long dx = (long) pos.getX() - origin.getX();
                    long dz = (long) pos.getZ() - origin.getZ();
                    if (dx * dx + dz * dz > radiusSq) return;
                    BlockState state = level.getBlockState(pos);
                    if (state.getBlock() instanceof CampfireBlock && state.getValue(CampfireBlock.LIT)) {
                        double d = earthling.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
                        if (d < bestDistSq[0]) {
                            bestDistSq[0] = d;
                            best[0] = pos.immutable();
                        }
                    }
                }
        );
        return best[0];
    }
}

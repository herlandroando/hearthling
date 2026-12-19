package com.greenmine.hearthling.block;

import com.greenmine.hearthling.entity.EarthlingEntity;
import com.greenmine.hearthling.entity.enemy.EclipseWardenEntity;
import com.greenmine.hearthling.entity.enemy.HollowHuskEntity;
import com.greenmine.hearthling.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.AABB;

import java.util.List;

/**
 * Temporary cobbled-deepslate & amethyst siege staircase placed by Umbral ground enemies
 * when scaling open-top walls. Auto-crumbles cleanly once combat moves away.
 */
public final class UmbralSiegeStairBlock extends StairBlock {
    private static final int INITIAL_TICK_DELAY = 90;
    private static final int EXTEND_TICK_DELAY = 45;

    public UmbralSiegeStairBlock() {
        super(
                Blocks.COBBLED_DEEPSLATE.defaultBlockState(),
                BlockBehaviour.Properties.of()
                        .mapColor(MapColor.DEEPSLATE)
                        .sound(SoundType.DEEPSLATE)
                        .strength(0.55F, 1.0F)
                        .noLootTable()
                        .randomTicks()
        );
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (!level.isClientSide && !state.is(oldState.getBlock())) {
            level.scheduleTick(pos, this, INITIAL_TICK_DELAY);
        }
    }

    @Override
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        checkOrCrumble(level, pos);
    }

    @Override
    public void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        checkOrCrumble(level, pos);
    }

    private void checkOrCrumble(ServerLevel level, BlockPos pos) {
        List<LivingEntity> climbers = level.getEntitiesOfClass(
                LivingEntity.class,
                new AABB(pos).inflate(1.35, 1.6, 1.35),
                e -> e.isAlive() && (e instanceof HollowHuskEntity || e instanceof EclipseWardenEntity || e instanceof EarthlingEntity)
        );
        if (!climbers.isEmpty()) {
            level.scheduleTick(pos, this, EXTEND_TICK_DELAY);
            return;
        }
        crumble(level, pos);
    }

    /**
     * Crumbles a temporary siege stair block into deepslate & amethyst dust particles.
     */
    public static void crumble(ServerLevel level, BlockPos pos) {
        if (level == null || pos == null || !level.isLoaded(pos)) return;
        if (!level.getBlockState(pos).is(ModBlocks.UMBRAL_SIEGE_STAIR.get())) return;
        level.removeBlock(pos, false);
        level.sendParticles(
                new BlockParticleOption(ParticleTypes.BLOCK, Blocks.COBBLED_DEEPSLATE.defaultBlockState()),
                pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                10, 0.25, 0.25, 0.25, 0.06
        );
        level.sendParticles(
                ParticleTypes.WITCH,
                pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                4, 0.2, 0.2, 0.2, 0.02
        );
        level.playSound(null, pos, SoundEvents.DEEPSLATE_BREAK, SoundSource.BLOCKS, 0.45F, 1.15F);
    }
}

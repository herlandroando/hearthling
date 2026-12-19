package com.greenmine.hearthling.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;

/**
 * Carved dark obsidian/deepslate pillar engraved with glowing amethyst void runes,
 * lining the Void Palace's ascending staircase and gothic gatehouse.
 */
public final class VoidRunePillarBlock extends RotatedPillarBlock {
    public VoidRunePillarBlock() {
        super(BlockBehaviour.Properties.of()
                .mapColor(MapColor.COLOR_PURPLE)
                .sound(SoundType.BASALT)
                .strength(4.5F, 1200.0F)
                .lightLevel(state -> 11));
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (random.nextInt(8) == 0) {
            level.addParticle(
                    ParticleTypes.ENCHANT,
                    pos.getX() + 0.5 + (random.nextDouble() - 0.5) * 1.1,
                    pos.getY() + 0.5 + (random.nextDouble() - 0.5) * 0.8,
                    pos.getZ() + 0.5 + (random.nextDouble() - 0.5) * 1.1,
                    0.0, 0.04, 0.0
            );
        }
    }
}

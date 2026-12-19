package com.greenmine.hearthling.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;

/**
 * Permanent fractured obsidian/deepslate block laced with glowing violet rift veins,
 * used in the Void Crack crater floor and altar inlays.
 */
public final class RiftVeinStoneBlock extends Block {
    public RiftVeinStoneBlock() {
        super(BlockBehaviour.Properties.of()
                .mapColor(MapColor.COLOR_PURPLE)
                .sound(SoundType.DEEPSLATE)
                .strength(4.5F, 1200.0F)
                .lightLevel(state -> 9));
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (random.nextInt(5) == 0) {
            level.addParticle(
                    random.nextBoolean() ? ParticleTypes.PORTAL : ParticleTypes.WITCH,
                    pos.getX() + 0.15 + random.nextDouble() * 0.7,
                    pos.getY() + 1.03,
                    pos.getZ() + 0.15 + random.nextDouble() * 0.7,
                    0.0, 0.035, 0.0
            );
        }
    }
}

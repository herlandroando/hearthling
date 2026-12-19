package com.greenmine.hearthling.block;

import com.greenmine.hearthling.entity.EarthlingEntity;
import com.greenmine.hearthling.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.AABB;

import java.util.List;

/**
 * Temporary mossy cobblestone stepping-stone pillar popped up under an Earthling's boots.
 * Self-crumbles into stone and moss dust particles shortly after use so caves stay uncluttered.
 */
public final class EarthenPillarBlock extends Block {
    public static final IntegerProperty AGE = IntegerProperty.create("age", 0, 3);

    public EarthenPillarBlock() {
        super(BlockBehaviour.Properties.of()
                .mapColor(MapColor.COLOR_GREEN)
                .sound(SoundType.MOSS)
                .strength(0.35F, 1.0F)
                .noLootTable()
                .randomTicks());
        this.registerDefaultState(this.stateDefinition.any().setValue(AGE, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(AGE);
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (!level.isClientSide && !state.is(oldState.getBlock())) {
            level.scheduleTick(pos, this, 45);
        }
    }

    @Override
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        advanceOrCrumble(state, level, pos);
    }

    @Override
    public void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        advanceOrCrumble(state, level, pos);
    }

    private void advanceOrCrumble(BlockState state, ServerLevel level, BlockPos pos) {
        int age = state.getValue(AGE);
        List<EarthlingEntity> users = level.getEntitiesOfClass(
                EarthlingEntity.class,
                new AABB(pos).inflate(0.65, 1.4, 0.65)
        );
        if (!users.isEmpty() && age < 2) {
            level.scheduleTick(pos, this, 30);
            return;
        }
        if (age < 3) {
            level.setBlock(pos, state.setValue(AGE, age + 1), Block.UPDATE_CLIENTS);
            level.scheduleTick(pos, this, 20);
        } else {
            crumble(level, pos);
        }
    }

    /**
     * Crumbles a temporary pillar block into mossy cobblestone and spore particles.
     */
    public static void crumble(ServerLevel level, BlockPos pos) {
        if (level == null || pos == null || !level.isLoaded(pos)) return;
        if (!level.getBlockState(pos).is(ModBlocks.EARTHEN_PILLAR.get())) return;
        level.removeBlock(pos, false);
        level.sendParticles(
                new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MOSSY_COBBLESTONE.defaultBlockState()),
                pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                12, 0.25, 0.25, 0.25, 0.06
        );
        level.sendParticles(
                ParticleTypes.COMPOSTER,
                pos.getX() + 0.5, pos.getY() + 0.6, pos.getZ() + 0.5,
                4, 0.22, 0.2, 0.22, 0.02
        );
        level.playSound(null, pos, SoundEvents.MOSS_BREAK, SoundSource.BLOCKS, 0.45F, 1.1F);
    }
}

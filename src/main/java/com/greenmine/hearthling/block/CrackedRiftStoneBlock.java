package com.greenmine.hearthling.block;

import com.greenmine.hearthling.block.entity.CrackedRiftStoneBlockEntity;
import com.greenmine.hearthling.entity.enemy.AmethystCrystalEntity;
import com.greenmine.hearthling.entity.enemy.EclipseWardenEntity;
import com.greenmine.hearthling.registry.ModBlockEntities;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.MapColor;

/**
 * Temporary fractured void-stone ground block created by the Eclipse Warden's Rift Slam.
 * Glows brighter through {@link #STAGE} 0..3 as its countdown ticks toward closure,
 * then seals and restores the original ground block underneath.
 */
public final class CrackedRiftStoneBlock extends BaseEntityBlock {
    public static final MapCodec<CrackedRiftStoneBlock> CODEC = simpleCodec(p -> new CrackedRiftStoneBlock());
    public static final IntegerProperty STAGE = IntegerProperty.create("stage", 0, 3);

    public CrackedRiftStoneBlock() {
        super(BlockBehaviour.Properties.of()
                .mapColor(MapColor.COLOR_PURPLE)
                .sound(SoundType.DEEPSLATE)
                .strength(-1.0F, 3600000.0F)
                .noLootTable()
                .lightLevel(state -> 4 + state.getValue(STAGE) * 3));
        this.registerDefaultState(this.stateDefinition.any().setValue(STAGE, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(STAGE);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new CrackedRiftStoneBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide) return null;
        return createTickerHelper(type, ModBlockEntities.CRACKED_RIFT_STONE.get(), CrackedRiftStoneBlockEntity::serverTick);
    }

    @Override
    public void stepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
        super.stepOn(level, pos, state, entity);
        if (!level.isClientSide && entity instanceof LivingEntity living
                && !(living instanceof EclipseWardenEntity)
                && !(living instanceof AmethystCrystalEntity)
                && level.getGameTime() % 10L == 0L) {
            living.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20, 0, false, false, false));
        }
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        int stage = state.getValue(STAGE);
        if (random.nextInt(Math.max(1, 4 - stage)) == 0) {
            level.addParticle(
                    stage >= 2 ? ParticleTypes.WITCH : ParticleTypes.PORTAL,
                    pos.getX() + 0.2 + random.nextDouble() * 0.6,
                    pos.getY() + 1.02,
                    pos.getZ() + 0.2 + random.nextDouble() * 0.6,
                    0.0, 0.04 + stage * 0.015, 0.0
            );
        }
    }
}

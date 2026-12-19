package com.greenmine.hearthling.block.entity;

import com.greenmine.hearthling.block.CrackedRiftStoneBlock;
import com.greenmine.hearthling.entity.enemy.EclipseWardenLogic;
import com.greenmine.hearthling.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.UUID;

/**
 * Tracks the original {@link BlockState} and countdown timer for a {@link CrackedRiftStoneBlock}.
 * Automatically advances crack glow stages and seals/restores the original block when the countdown reaches zero.
 */
public final class CrackedRiftStoneBlockEntity extends BlockEntity {
    private BlockState originalState = Blocks.STONE.defaultBlockState();
    private int remainingTicks = EclipseWardenLogic.RIFT_DURATION_NORMAL_TICKS;
    private int totalTicks = EclipseWardenLogic.RIFT_DURATION_NORMAL_TICKS;
    private UUID wardenUuid;

    public CrackedRiftStoneBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.CRACKED_RIFT_STONE.get(), pos, state);
    }

    public void initializeRift(BlockState originalState, int durationTicks, UUID wardenUuid) {
        this.originalState = originalState != null ? originalState : Blocks.STONE.defaultBlockState();
        this.totalTicks = Math.max(20, durationTicks);
        this.remainingTicks = this.totalTicks;
        this.wardenUuid = wardenUuid;
        setChanged();
    }

    public BlockState getOriginalState() {
        return originalState;
    }

    public int getRemainingTicks() {
        return remainingTicks;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, CrackedRiftStoneBlockEntity be) {
        if (!(level instanceof ServerLevel sl)) return;
        if (be.totalTicks <= 0) {
            be.closeAndRestore(sl, pos);
            return;
        }

        // If the owning Eclipse Warden is dead/removed, accelerate closing smoothly
        if (be.wardenUuid != null && sl.getGameTime() % 10L == 0L) {
            Entity warden = sl.getEntity(be.wardenUuid);
            if (warden == null || !warden.isAlive()) {
                be.remainingTicks = Math.min(be.remainingTicks, 10);
            }
        }

        be.remainingTicks--;

        int targetStage = EclipseWardenLogic.computeCrackStage(be.remainingTicks, be.totalTicks);
        if (state.hasProperty(CrackedRiftStoneBlock.STAGE) && state.getValue(CrackedRiftStoneBlock.STAGE) != targetStage) {
            sl.setBlock(pos, state.setValue(CrackedRiftStoneBlock.STAGE, targetStage), Block.UPDATE_CLIENTS);
        }

        if (be.remainingTicks > 0 && be.remainingTicks <= 30 && be.remainingTicks % 10 == 0) {
            sl.sendParticles(ParticleTypes.WITCH, pos.getX() + 0.5, pos.getY() + 1.05, pos.getZ() + 0.5,
                    3, 0.22, 0.05, 0.22, 0.02);
            if ((Math.abs(pos.hashCode()) % 3) == 0) {
                sl.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.35F, 1.25F);
            }
        }

        if (be.remainingTicks <= 0) {
            be.closeAndRestore(sl, pos);
        } else if (be.remainingTicks % 10 == 0) {
            be.setChanged();
        }
    }

    private void closeAndRestore(ServerLevel sl, BlockPos pos) {
        BlockState restore = (this.originalState != null && !(this.originalState.getBlock() instanceof CrackedRiftStoneBlock))
                ? this.originalState
                : Blocks.STONE.defaultBlockState();
        sl.setBlock(pos, restore, Block.UPDATE_ALL);
        sl.sendParticles(
                new BlockParticleOption(ParticleTypes.BLOCK, restore),
                pos.getX() + 0.5, pos.getY() + 1.02, pos.getZ() + 0.5,
                8, 0.25, 0.08, 0.25, 0.04
        );
        if ((Math.abs(pos.hashCode()) % 2) == 0) {
            sl.playSound(null, pos, SoundEvents.DEEPSLATE_PLACE, SoundSource.BLOCKS, 0.55F, 0.90F);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("OriginalState", NbtUtils.writeBlockState(this.originalState));
        tag.putInt("RemainingTicks", this.remainingTicks);
        tag.putInt("TotalTicks", this.totalTicks);
        if (this.wardenUuid != null) {
            tag.putUUID("WardenUuid", this.wardenUuid);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("OriginalState")) {
            this.originalState = NbtUtils.readBlockState(registries.lookupOrThrow(Registries.BLOCK), tag.getCompound("OriginalState"));
        }
        this.remainingTicks = Math.max(0, tag.getInt("RemainingTicks"));
        this.totalTicks = Math.max(1, tag.getInt("TotalTicks"));
        if (tag.hasUUID("WardenUuid")) {
            this.wardenUuid = tag.getUUID("WardenUuid");
        }
    }
}

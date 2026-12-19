package com.greenmine.hearthling.block;

import com.greenmine.hearthling.block.entity.BrightTorchBlockEntity;
import com.greenmine.hearthling.item.BrightTorchItemHelper;
import com.greenmine.hearthling.item.RuneStoneItem;
import com.greenmine.hearthling.registry.ModBlockEntities;
import com.greenmine.hearthling.registry.ModItems;
import com.greenmine.hearthling.settlement.BrightTorchRecord;
import com.greenmine.hearthling.settlement.PlayerSettlement;
import com.greenmine.hearthling.settlement.SettlementSavedData;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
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
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.List;

/**
 * Bright Torch outpost block (24-block XZ / ±12 Y Bright Aura, 40 HP fuel).
 * Burns fuel slowly over time and shrinks aura radius as fuel drops.
 * Extinguishes in-place at 0 HP (triggering a Shadow Surge if unguarded)
 * and is refueled/relit using Coal or Charcoal.
 */
public final class BrightTorchBlock extends BaseEntityBlock {
    public static final MapCodec<BrightTorchBlock> CODEC = simpleCodec(p -> new BrightTorchBlock());
    public static final BooleanProperty LIT = BlockStateProperties.LIT;
    private static final VoxelShape SHAPE = Block.box(2.0D, 0.0D, 2.0D, 14.0D, 24.0D, 14.0D);

    public BrightTorchBlock() {
        super(BlockBehaviour.Properties.of()
                .mapColor(MapColor.GOLD)
                .strength(1.5F, 3.0F)
                .sound(SoundType.WOOD)
                .lightLevel(state -> state.getValue(LIT) ? 15 : 0)
                .noOcclusion());
        this.registerDefaultState(this.stateDefinition.any().setValue(LIT, true));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(LIT);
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
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPE;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new BrightTorchBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide) return null;
        return createTickerHelper(type, ModBlockEntities.BRIGHT_TORCH.get(), BrightTorchBlockEntity::serverTick);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level.isClientSide || !(placer instanceof ServerPlayer sp)) return;

        ServerLevel sl = (ServerLevel) level;
        int initialFuel = stack.isEmpty() ? BrightTorchRecord.DEFAULT_MAX_HP : BrightTorchItemHelper.getFuel(stack);

        SettlementSavedData data = SettlementSavedData.get(sl.getServer());
        PlayerSettlement settlement = data.getOrCreate(sp.getUUID());
        String dim = sl.dimension().location().toString();
        BrightTorchRecord rec = settlement.registerBrightTorch(dim, pos);
        rec.setHp(initialFuel);
        if (initialFuel <= 0 && state.getValue(LIT)) {
            sl.setBlock(pos, state.setValue(LIT, false), Block.UPDATE_ALL);
        }
        if (sl.getBlockEntity(pos) instanceof BrightTorchBlockEntity be) {
            be.setOwnerUuid(sp.getUUID());
            be.setLastKnownFuel(initialFuel);
        }
        data.setDirty();
        RuneStoneItem.syncSettlementSnapshot(sp);

        sp.displayClientMessage(Component.translatable("msg.hearthling.bright_torch_placed",
                rec.getEffectiveRadius(), Math.round(rec.getHp())), true);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack held, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide) return ItemInteractionResult.SUCCESS;
        if (!(player instanceof ServerPlayer sp)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        ServerLevel sl = (ServerLevel) level;
        String dim = sl.dimension().location().toString();

        SettlementSavedData data = SettlementSavedData.get(sl.getServer());
        SettlementSavedData.TorchOwnerMatch match = data.findBrightTorchAt(dim, pos);
        if (match == null) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;

        BrightTorchRecord rec = match.torch();
        if (BrightTorchItemHelper.isCoalFuel(held) && rec.getHp() < rec.getMaxHp()) {
            boolean wasExtinguished = rec.isDestroyed() || !state.getValue(LIT);
            rec.heal(20.0f);
            if (wasExtinguished) {
                sl.setBlock(pos, state.setValue(LIT, true), Block.UPDATE_ALL);
            }
            if (sl.getBlockEntity(pos) instanceof BrightTorchBlockEntity be) {
                be.setLastKnownFuel(Math.round(rec.getHp()));
            }
            if (!sp.isCreative()) {
                held.shrink(1);
            }
            data.setDirty();
            RuneStoneItem.syncSettlementSnapshot(sp);
            sl.sendParticles(ParticleTypes.FLAME, pos.getX() + 0.5, pos.getY() + 1.55, pos.getZ() + 0.5,
                    12, 0.25, 0.25, 0.25, 0.02);
            sl.sendParticles(ParticleTypes.END_ROD, pos.getX() + 0.5, pos.getY() + 1.65, pos.getZ() + 0.5,
                    6, 0.25, 0.2, 0.25, 0.03);
            sl.playSound(null, pos, SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, 0.6f, 1.3f);
            sp.displayClientMessage(Component.translatable("msg.hearthling.bright_torch_repaired",
                    Math.round(rec.getHp()), Math.round(rec.getMaxHp())), true);
            return ItemInteractionResult.CONSUME;
        }

        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (!(player instanceof ServerPlayer sp)) return InteractionResult.PASS;
        ServerLevel sl = (ServerLevel) level;
        String dim = sl.dimension().location().toString();

        SettlementSavedData data = SettlementSavedData.get(sl.getServer());
        SettlementSavedData.TorchOwnerMatch match = data.findBrightTorchAt(dim, pos);
        if (match == null) return InteractionResult.PASS;

        BrightTorchRecord rec = match.torch();
        if (rec.isDestroyed() || !state.getValue(LIT)) {
            sp.displayClientMessage(Component.translatable("msg.hearthling.bright_torch_extinguished_status"), true);
        } else {
            sp.displayClientMessage(Component.translatable("msg.hearthling.bright_torch_status",
                    Math.round(rec.getHp()), Math.round(rec.getMaxHp()), rec.getEffectiveRadius()), true);
        }
        return InteractionResult.CONSUME;
    }

    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder builder) {
        ItemStack drop = new ItemStack(ModItems.BRIGHT_TORCH.get());
        BlockEntity be = builder.getOptionalParameter(LootContextParams.BLOCK_ENTITY);
        if (be instanceof BrightTorchBlockEntity torchBe) {
            BrightTorchItemHelper.setFuel(drop, torchBe.getLastKnownFuel());
        } else if (!state.getValue(LIT)) {
            BrightTorchItemHelper.setFuel(drop, 0);
        }
        return List.of(drop);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (!state.is(newState.getBlock()) && level instanceof ServerLevel sl) {
            String dim = sl.dimension().location().toString();
            SettlementSavedData data = SettlementSavedData.get(sl.getServer());
            SettlementSavedData.TorchOwnerMatch match = data.findBrightTorchAt(dim, pos);
            if (match != null) {
                match.settlement().removeBrightTorchAt(dim, pos);
                data.setDirty();
                ServerPlayer owner = sl.getServer().getPlayerList().getPlayer(match.settlement().getOwnerUuid());
                if (owner != null) {
                    RuneStoneItem.syncSettlementSnapshot(owner);
                }
            }
        }
        super.onRemove(state, level, pos, newState, isMoving);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!state.getValue(LIT)) return;
        double x = pos.getX() + 0.5;
        double y = pos.getY() + 1.58;
        double z = pos.getZ() + 0.5;
        level.addParticle(ParticleTypes.FLAME, x, y, z, 0.0, 0.015, 0.0);
        if (random.nextInt(3) == 0) {
            level.addParticle(ParticleTypes.END_ROD, x + (random.nextDouble() - 0.5) * 0.45, y + 0.12,
                    z + (random.nextDouble() - 0.5) * 0.45, 0.0, 0.015, 0.0);
        }
    }
}

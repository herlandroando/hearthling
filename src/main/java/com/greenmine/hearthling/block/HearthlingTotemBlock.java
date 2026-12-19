package com.greenmine.hearthling.block;

import com.mojang.serialization.MapCodec;
import com.greenmine.hearthling.block.entity.HearthlingTotemBlockEntity;
import com.greenmine.hearthling.item.RuneStoneItem;
import com.greenmine.hearthling.network.S2COpenTotemScreenPacket;
import com.greenmine.hearthling.settlement.PlayerSettlement;
import com.greenmine.hearthling.settlement.SettlementSavedData;
import com.greenmine.hearthling.settlement.TotemRitualService;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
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
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.UUID;

/**
 * Single placeable Hearthling Totem block (1 per player).
 * Projects a 64-block Bright Aura and serves as the hub for summoning,
 * naming, respawning (1 Amethyst Shard), and HP Crystal Infusion.
 */
public final class HearthlingTotemBlock extends BaseEntityBlock {
    public static final MapCodec<HearthlingTotemBlock> CODEC = simpleCodec(p -> new HearthlingTotemBlock());
    private static final VoxelShape SHAPE = Block.box(1.0D, 0.0D, 1.0D, 15.0D, 22.0D, 15.0D);

    public HearthlingTotemBlock() {
        super(BlockBehaviour.Properties.of()
                .mapColor(MapColor.COLOR_PURPLE)
                .strength(3.5F, 6.0F)
                .sound(SoundType.AMETHYST)
                .lightLevel(state -> 15)
                .noOcclusion());
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPE;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new HearthlingTotemBlockEntity(pos, state);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level.isClientSide || !(placer instanceof ServerPlayer sp)) return;

        ServerLevel sl = (ServerLevel) level;
        SettlementSavedData data = SettlementSavedData.get(sl.getServer());
        PlayerSettlement settlement = data.getOrCreate(sp.getUUID());
        String dim = sl.dimension().location().toString();

        if (!settlement.tryPlaceTotem(dim, pos)) {
            BlockPos existing = settlement.getTotemPos();
            sp.displayClientMessage(Component.translatable("msg.hearthling.totem_already_placed",
                    existing.getX(), existing.getY(), existing.getZ()), true);
            sl.removeBlock(pos, false);
            if (!sp.isCreative()) {
                ItemStack refund = new ItemStack(this.asItem());
                if (!sp.getInventory().add(refund)) {
                    sp.drop(refund, false);
                }
            }
            return;
        }

        if (sl.getBlockEntity(pos) instanceof HearthlingTotemBlockEntity be) {
            be.setOwnerUuid(sp.getUUID());
        }
        data.setDirty();
        RuneStoneItem.syncSettlementSnapshot(sp);
        sp.displayClientMessage(Component.translatable("msg.hearthling.totem_placed",
                pos.getX(), pos.getY(), pos.getZ()), true);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (!(player instanceof ServerPlayer sp)) return InteractionResult.PASS;
        ServerLevel sl = (ServerLevel) level;

        UUID ownerId = null;
        if (sl.getBlockEntity(pos) instanceof HearthlingTotemBlockEntity be) {
            ownerId = be.getOwnerUuid();
        }
        if (ownerId != null && !ownerId.equals(sp.getUUID())) {
            sp.displayClientMessage(Component.translatable("msg.hearthling.not_your_totem"), true);
            return InteractionResult.FAIL;
        }

        SettlementSavedData data = SettlementSavedData.get(sl.getServer());
        PlayerSettlement settlement = data.getOrCreate(sp.getUUID());
        if (!settlement.hasPlacedTotem()) {
            settlement.tryPlaceTotem(sl.dimension().location().toString(), pos);
            data.setDirty();
        }

        PacketDistributor.sendToPlayer(
                sp,
                new S2COpenTotemScreenPacket(pos, settlement.toNbt())
        );
        return InteractionResult.CONSUME;
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (!state.is(newState.getBlock()) && level instanceof ServerLevel sl) {
            UUID ownerId = null;
            if (sl.getBlockEntity(pos) instanceof HearthlingTotemBlockEntity be) {
                ownerId = be.getOwnerUuid();
            }
            if (ownerId == null) {
                PlayerSettlement ps = SettlementSavedData.get(sl.getServer())
                        .findOwnerOfTotem(sl.dimension().location().toString(), pos);
                if (ps != null) ownerId = ps.getOwnerUuid();
            }
            if (ownerId != null) {
                TotemRitualService.recallAllForTotemBreak(sl, ownerId);
                ServerPlayer owner = sl.getServer().getPlayerList().getPlayer(ownerId);
                if (owner != null) {
                    RuneStoneItem.syncSettlementSnapshot(owner);
                }
            }
        }
        super.onRemove(state, level, pos, newState, isMoving);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (random.nextInt(2) == 0) {
            double angle = random.nextDouble() * Math.PI * 2.0;
            double radius = 0.35 + random.nextDouble() * 0.45;
            double x = pos.getX() + 0.5 + Math.cos(angle) * radius;
            double y = pos.getY() + 2.15 + random.nextDouble() * 0.95;
            double z = pos.getZ() + 0.5 + Math.sin(angle) * radius;
            level.addParticle(ParticleTypes.END_ROD, x, y, z, 0.0, 0.02, 0.0);
        }
        if (random.nextInt(4) == 0) {
            double fx = pos.getX() + 0.5 + (random.nextDouble() - 0.5) * 0.25;
            double fy = pos.getY() + 1.35 + random.nextDouble() * 0.15;
            double fz = pos.getZ() + 0.5 + (random.nextDouble() - 0.5) * 0.25;
            level.addParticle(ParticleTypes.FLAME, fx, fy, fz, 0.0, 0.015, 0.0);
        }
    }
}

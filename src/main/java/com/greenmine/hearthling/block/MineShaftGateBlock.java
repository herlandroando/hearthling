package com.greenmine.hearthling.block;

import com.greenmine.hearthling.block.entity.MineShaftGateBlockEntity;
import com.greenmine.hearthling.entity.EarthlingEntity;
import com.greenmine.hearthling.item.RuneStoneItem;
import com.greenmine.hearthling.network.S2COpenMineGateScreenPacket;
import com.greenmine.hearthling.registry.ModBlockEntities;
import com.greenmine.hearthling.registry.ModItems;
import com.greenmine.hearthling.settlement.EarthlingRecord;
import com.greenmine.hearthling.settlement.MineShaftGateRecord;
import com.greenmine.hearthling.settlement.MineShaftRopeService;
import com.greenmine.hearthling.settlement.PlayerSettlement;
import com.greenmine.hearthling.settlement.SettlementSavedData;
import com.greenmine.hearthling.settlement.TotemRitualService;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * Placeable Mine Shaft Gate marker block.
 * Anchors a straight 1-3 wide stair-mining descent behind the gate down to {@code targetY}
 * (default -58) anywhere in the world, while miners require a lit Bright Torch to work safely.
 */
public final class MineShaftGateBlock extends BaseEntityBlock {
    public static final MapCodec<MineShaftGateBlock> CODEC = simpleCodec(p -> new MineShaftGateBlock());
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    private static final VoxelShape SHAPE = Block.box(0.0D, 0.0D, 0.0D, 16.0D, 4.0D, 16.0D);

    public MineShaftGateBlock() {
        super(BlockBehaviour.Properties.of()
                .mapColor(MapColor.DEEPSLATE)
                .strength(3.0F, 6.0F)
                .sound(SoundType.STONE)
                .lightLevel(state -> 8)
                .noOcclusion());
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return this.defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rot) {
        return state.setValue(FACING, rot.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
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
        return new MineShaftGateBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, ModBlockEntities.MINE_SHAFT_GATE.get(), MineShaftGateBlockEntity::serverTick);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level.isClientSide || !(placer instanceof ServerPlayer sp)) return;

        ServerLevel sl = (ServerLevel) level;
        SettlementSavedData data = SettlementSavedData.get(sl.getServer());
        PlayerSettlement settlement = data.getOrCreate(sp.getUUID());
        String dim = sl.dimension().location().toString();

        Component itemCustomName = stack != null ? stack.get(DataComponents.CUSTOM_NAME) : null;
        String customStr = itemCustomName != null ? itemCustomName.getString().trim() : "";
        boolean hasCustom = !customStr.isBlank();
        String defaultName = hasCustom ? customStr : generateUniqueGateName(settlement);
        MineShaftGateRecord gate = settlement.registerMineShaftGate(dim, pos, defaultName);
        if (state.hasProperty(FACING)) {
            gate.setDescentDirection(state.getValue(FACING).getOpposite());
        }
        if (sl.getBlockEntity(pos) instanceof MineShaftGateBlockEntity be) {
            be.setOwnerUuid(sp.getUUID());
            be.setGateId(gate.getId());
            be.setGateName(gate.getName(), hasCustom);
        }
        data.setDirty();
        RuneStoneItem.syncSettlementSnapshot(sp);
        sp.displayClientMessage(Component.translatable("msg.hearthling.mine_gate_placed",
                gate.getName(), pos.getX(), pos.getY(), pos.getZ()), true);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (!(player instanceof ServerPlayer sp)) return InteractionResult.PASS;
        ServerLevel sl = (ServerLevel) level;

        UUID ownerId = null;
        if (sl.getBlockEntity(pos) instanceof MineShaftGateBlockEntity be) {
            ownerId = be.getOwnerUuid();
        }
        if (ownerId != null && !ownerId.equals(sp.getUUID())) {
            sp.displayClientMessage(Component.translatable("msg.hearthling.not_your_mine_gate"), true);
            return InteractionResult.FAIL;
        }

        SettlementSavedData data = SettlementSavedData.get(sl.getServer());
        PlayerSettlement settlement = data.getOrCreate(sp.getUUID());
        String dim = sl.dimension().location().toString();
        MineShaftGateRecord gate = settlement.findMineShaftGateAt(dim, pos);
        if (gate == null) {
            gate = settlement.registerMineShaftGate(dim, pos, generateUniqueGateName(settlement));
            if (state.hasProperty(FACING)) {
                gate.setDescentDirection(state.getValue(FACING).getOpposite());
            }
            if (sl.getBlockEntity(pos) instanceof MineShaftGateBlockEntity be) {
                be.setOwnerUuid(sp.getUUID());
                be.setGateId(gate.getId());
                be.setGateName(gate.getName(), false);
            }
            data.setDirty();
        } else {
            if (sl.getBlockEntity(pos) instanceof MineShaftGateBlockEntity be
                    && !gate.getName().equals(be.getGateName())) {
                be.setGateName(gate.getName(), be.isCustomNamed());
            }
            if (state.hasProperty(FACING)) {
                Direction expected = state.getValue(FACING).getOpposite();
                if (gate.getDescentDirection() != expected) {
                    gate.setDescentDirection(expected);
                    data.setDirty();
                }
            }
        }

        if (sp.isShiftKeyDown() && gate.isRopeShaft()) {
            MineShaftRopeService.startPlayerRopeRide(sl, sp, gate, pos, true);
            return InteractionResult.CONSUME;
        }

        PacketDistributor.sendToPlayer(
                sp,
                new S2COpenMineGateScreenPacket(pos, gate.getId(), settlement.toNbt(), "")
        );
        return InteractionResult.CONSUME;
    }

    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder builder) {
        ItemStack drop = new ItemStack(ModItems.MINE_SHAFT_GATE.get());
        BlockEntity be = builder.getOptionalParameter(LootContextParams.BLOCK_ENTITY);
        if (be instanceof MineShaftGateBlockEntity gateBe && gateBe.isCustomNamed()) {
            drop.set(DataComponents.CUSTOM_NAME, Component.literal(gateBe.getGateName()));
        }
        return List.of(drop);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (!state.is(newState.getBlock()) && level instanceof ServerLevel sl) {
            String dim = sl.dimension().location().toString();
            SettlementSavedData data = SettlementSavedData.get(sl.getServer());
            SettlementSavedData.GateOwnerMatch match = data.findMineShaftGateAt(dim, pos);
            if (match != null) {
                MineShaftRopeService.clearShaftRopes(sl, match.gate());
                UUID removedGateId = match.gate().getId();
                PlayerSettlement settlement = match.settlement();
                settlement.deleteMineShaftGate(removedGateId);
                data.setDirty();

                for (EarthlingRecord rec : settlement.getEarthlings()) {
                    if (rec.getStatus() != EarthlingRecord.Status.ACTIVE || rec.getActiveEntityId() == null) continue;
                    EarthlingEntity entity = TotemRitualService.findActiveEntity(sl.getServer(), rec.getActiveEntityId());
                    if (entity != null && entity.level() == sl) {
                        entity.onMineGateRemoved(removedGateId);
                    }
                }
                ServerPlayer owner = sl.getServer().getPlayerList().getPlayer(settlement.getOwnerUuid());
                if (owner != null) {
                    RuneStoneItem.syncSettlementSnapshot(owner);
                }
            }
        }
        super.onRemove(state, level, pos, newState, isMoving);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (random.nextInt(4) == 0) {
            double x = pos.getX() + 0.5 + (random.nextDouble() - 0.5) * 0.5;
            double y = pos.getY() + 2.45 + random.nextDouble() * 0.25;
            double z = pos.getZ() + 0.5 + (random.nextDouble() - 0.5) * 0.5;
            level.addParticle(ParticleTypes.END_ROD, x, y, z, 0.0, 0.015, 0.0);
        }
        if (random.nextInt(5) == 0) {
            Direction facing = state.hasProperty(FACING) ? state.getValue(FACING) : Direction.NORTH;
            Direction right = facing.getClockWise();
            double lx = pos.getX() + 0.5 + right.getStepX() * 0.78;
            double ly = pos.getY() + 1.45;
            double lz = pos.getZ() + 0.5 + right.getStepZ() * 0.78;
            level.addParticle(ParticleTypes.FLAME, lx, ly, lz, 0.0, 0.008, 0.0);
        }
    }

    private static String generateUniqueGateName(PlayerSettlement settlement) {
        Set<String> used = new HashSet<>();
        for (MineShaftGateRecord g : settlement.getMineShaftGates()) {
            if (g.getName() != null) {
                used.add(g.getName().trim().toLowerCase(Locale.ROOT));
            }
        }
        String base = "Mine Gate";
        if (!used.contains(base.toLowerCase(Locale.ROOT))) {
            return base;
        }
        int idx = 2;
        while (used.contains((base + " " + idx).toLowerCase(Locale.ROOT))) {
            idx++;
        }
        return base + " " + idx;
    }
}

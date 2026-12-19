package com.greenmine.hearthling.block;

import com.greenmine.hearthling.block.entity.WorkStationBlockEntity;
import com.greenmine.hearthling.item.RuneStoneItem;
import com.greenmine.hearthling.network.S2COpenWorkStationScreenPacket;
import com.greenmine.hearthling.settlement.PlayerSettlement;
import com.greenmine.hearthling.settlement.SettlementSavedData;
import com.greenmine.hearthling.settlement.WorkArea;
import com.greenmine.hearthling.settlement.WorkAreaType;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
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
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.EnumMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Placeable Job Working Object block for all 10 non-mining Earthling jobs.
 * Each placed block anchors exactly 1 WorkArea (configured in-world via 3D selection)
 * and may be placed anywhere in the world.
 */
public final class WorkStationBlock extends BaseEntityBlock {
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public static final MapCodec<WorkStationBlock> CODEC = RecordCodecBuilder.mapCodec(inst -> inst.group(
            Codec.STRING.fieldOf("station_type").forGetter(b -> b.stationType.name())
    ).apply(inst, name -> new WorkStationBlock(WorkAreaType.byNameOrDefault(name, WorkAreaType.FARM))));

    private static final Map<WorkAreaType, VoxelShape[]> ROTATED_SHAPES = buildRotatedShapes();

    private static Map<WorkAreaType, VoxelShape[]> buildRotatedShapes() {
        EnumMap<WorkAreaType, VoxelShape[]> map = new EnumMap<>(WorkAreaType.class);
        for (WorkAreaType type : WorkAreaType.values()) {
            VoxelShape north = northShapeFor(type);
            VoxelShape[] byDir = new VoxelShape[4];
            for (Direction dir : Direction.Plane.HORIZONTAL) {
                byDir[dir.get2DDataValue()] = rotateShapeHorizontal(dir, north);
            }
            map.put(type, byDir);
        }
        return map;
    }

    private static VoxelShape northShapeFor(WorkAreaType type) {
        return switch (type) {
            case STORAGE -> Shapes.or(
                    Block.box(1.0, 0.0, 1.5, 15.0, 15.0, 15.0),
                    Block.box(0.5, 15.0, 1.5, 15.5, 16.0, 15.5)
            );
            case FARM -> Shapes.or(
                    Block.box(1.0, 0.0, 2.0, 15.0, 11.0, 14.0),
                    Block.box(1.5, 11.0, 2.5, 14.5, 14.0, 12.5)
            );
            case BLACKSMITH -> Shapes.or(
                    Block.box(1.0, 0.0, 1.0, 15.0, 3.0, 15.0),
                    Block.box(4.5, 3.0, 4.0, 13.5, 10.0, 12.5),
                    Block.box(1.0, 10.0, 4.0, 14.2, 14.5, 12.2)
            );
            case BARN -> Block.box(1.0, 0.0, 1.0, 15.0, 12.0, 14.8);
            case COOK -> Shapes.or(
                    Block.box(0.5, 0.0, 1.0, 15.5, 16.5, 15.2),
                    Block.box(4.0, 16.5, 8.0, 12.0, 23.5, 14.5)
            );
            case FORESTRY -> Shapes.or(
                    Block.box(1.0, 0.0, 1.5, 15.0, 5.6, 14.5),
                    Block.box(2.5, 3.5, 3.0, 12.0, 11.5, 13.0),
                    Block.box(4.5, 11.5, 7.0, 14.0, 14.5, 9.0)
            );
            case FISHING -> Shapes.or(
                    Block.box(1.0, 0.0, 3.5, 12.5, 6.4, 12.5),
                    Block.box(5.0, 2.5, 5.0, 11.0, 22.5, 11.0),
                    Block.box(6.2, 12.7, 0.8, 9.8, 20.6, 5.5)
            );
            case GUARD -> Shapes.or(
                    Block.box(2.0, 0.0, 2.0, 14.0, 4.5, 14.0),
                    Block.box(4.5, 4.5, 4.4, 11.5, 18.0, 11.5),
                    Block.box(3.5, 18.0, 3.5, 12.5, 23.0, 12.5)
            );
            case SHRINE -> Shapes.or(
                    Block.box(1.0, 0.0, 1.0, 15.0, 2.5, 15.0),
                    Block.box(2.0, 2.5, 2.0, 14.0, 12.5, 14.0),
                    Block.box(5.5, 12.5, 6.8, 10.5, 21.5, 11.8)
            );
            case BUILDING -> Shapes.or(
                    Block.box(1.5, 0.0, 2.0, 14.5, 12.0, 14.0),
                    Block.box(0.5, 11.0, 1.0, 15.5, 17.0, 15.0)
            );
        };
    }

    /**
     * Rotates a north-facing VoxelShape (0..16 pixel coords) to the given horizontal facing,
     * matching blockstate Y rotations (north=0, east=90, south=180, west=270).
     */
    public static VoxelShape rotateShapeHorizontal(Direction facing, VoxelShape northShape) {
        if (facing == null || facing == Direction.NORTH || facing.getAxis().isVertical()) {
            return northShape;
        }
        VoxelShape[] buffer = new VoxelShape[]{Shapes.empty()};
        northShape.forAllBoxes((minX, minY, minZ, maxX, maxY, maxZ) -> {
            double rMinX, rMaxX, rMinZ, rMaxZ;
            switch (facing) {
                case EAST -> {
                    rMinX = 1.0D - maxZ;
                    rMaxX = 1.0D - minZ;
                    rMinZ = minX;
                    rMaxZ = maxX;
                }
                case SOUTH -> {
                    rMinX = 1.0D - maxX;
                    rMaxX = 1.0D - minX;
                    rMinZ = 1.0D - maxZ;
                    rMaxZ = 1.0D - minZ;
                }
                case WEST -> {
                    rMinX = minZ;
                    rMaxX = maxZ;
                    rMinZ = 1.0D - maxX;
                    rMaxZ = 1.0D - minX;
                }
                default -> {
                    rMinX = minX;
                    rMaxX = maxX;
                    rMinZ = minZ;
                    rMaxZ = maxZ;
                }
            }
            buffer[0] = Shapes.or(buffer[0], Shapes.box(rMinX, minY, rMinZ, rMaxX, maxY, rMaxZ));
        });
        return buffer[0];
    }

    public static VoxelShape shapeFor(WorkAreaType type, Direction facing) {
        WorkAreaType resolved = type != null ? type : WorkAreaType.FARM;
        Direction dir = (facing != null && facing.getAxis().isHorizontal()) ? facing : Direction.NORTH;
        VoxelShape[] arr = ROTATED_SHAPES.get(resolved);
        return arr != null ? arr[dir.get2DDataValue()] : Shapes.block();
    }

    private final WorkAreaType stationType;

    public WorkStationBlock(WorkAreaType stationType) {
        super(propertiesFor(stationType));
        this.stationType = stationType != null ? stationType : WorkAreaType.FARM;
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    private static BlockBehaviour.Properties propertiesFor(WorkAreaType type) {
        BlockBehaviour.Properties props = BlockBehaviour.Properties.of()
                .strength(2.5F, 6.0F)
                .noOcclusion();
        return switch (type) {
            case BLACKSMITH -> props.mapColor(MapColor.METAL).sound(SoundType.ANVIL);
            case SHRINE -> props.mapColor(MapColor.COLOR_PURPLE).sound(SoundType.AMETHYST).lightLevel(s -> 9);
            case COOK -> props.mapColor(MapColor.STONE).sound(SoundType.STONE).lightLevel(s -> 11);
            case GUARD -> props.mapColor(MapColor.WOOD).sound(SoundType.WOOD).lightLevel(s -> 8);
            case FISHING -> props.mapColor(MapColor.WOOD).sound(SoundType.WOOD).lightLevel(s -> 10);
            default -> props.mapColor(MapColor.WOOD).sound(SoundType.WOOD);
        };
    }

    public WorkAreaType getStationType() {
        return stationType;
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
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
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        Direction facing = state.hasProperty(FACING) ? state.getValue(FACING) : Direction.NORTH;
        return shapeFor(stationType, facing);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        Direction facing = state.hasProperty(FACING) ? state.getValue(FACING) : Direction.NORTH;
        switch (stationType) {
            case COOK -> {
                if (random.nextFloat() < 0.35F) {
                    double[] chim = rotateUnitOffset(facing, 0.5D, 0.70D);
                    level.addParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE,
                            pos.getX() + chim[0] + (random.nextDouble() - 0.5D) * 0.12D,
                            pos.getY() + 1.48D,
                            pos.getZ() + chim[1] + (random.nextDouble() - 0.5D) * 0.12D,
                            0.0D, 0.025D, 0.0D);
                }
                if (random.nextFloat() < 0.25F) {
                    double[] fire = rotateUnitOffset(facing, 0.5D, 0.32D);
                    level.addParticle(ParticleTypes.SMALL_FLAME,
                            pos.getX() + fire[0] + (random.nextDouble() - 0.5D) * 0.14D,
                            pos.getY() + 0.36D,
                            pos.getZ() + fire[1] + (random.nextDouble() - 0.5D) * 0.10D,
                            0.0D, 0.008D, 0.0D);
                }
            }
            case GUARD -> {
                if (random.nextFloat() < 0.30F) {
                    level.addParticle(ParticleTypes.SMALL_FLAME,
                            pos.getX() + 0.5D + (random.nextDouble() - 0.5D) * 0.18D,
                            pos.getY() + 1.42D,
                            pos.getZ() + 0.5D + (random.nextDouble() - 0.5D) * 0.18D,
                            0.0D, 0.012D, 0.0D);
                }
                if (random.nextFloat() < 0.15F) {
                    level.addParticle(ParticleTypes.SMOKE,
                            pos.getX() + 0.5D, pos.getY() + 1.50D, pos.getZ() + 0.5D,
                            0.0D, 0.02D, 0.0D);
                }
            }
            case FISHING -> {
                if (random.nextFloat() < 0.18F) {
                    double[] lantern = rotateUnitOffset(facing, 0.5D, 0.16D);
                    level.addParticle(ParticleTypes.SMALL_FLAME,
                            pos.getX() + lantern[0],
                            pos.getY() + 0.95D,
                            pos.getZ() + lantern[1],
                            0.0D, 0.004D, 0.0D);
                }
            }
            case SHRINE -> {
                if (random.nextFloat() < 0.25F) {
                    double[] crys = rotateUnitOffset(facing, 0.5D, 0.58D);
                    level.addParticle(ParticleTypes.ENCHANT,
                            pos.getX() + crys[0] + (random.nextDouble() - 0.5D) * 0.45D,
                            pos.getY() + 1.35D + random.nextDouble() * 0.25D,
                            pos.getZ() + crys[1] + (random.nextDouble() - 0.5D) * 0.45D,
                            (random.nextDouble() - 0.5D) * 0.05D, 0.04D, (random.nextDouble() - 0.5D) * 0.05D);
                }
            }
            default -> { }
        }
    }

    private static double[] rotateUnitOffset(Direction facing, double northX, double northZ) {
        return switch (facing) {
            case EAST -> new double[]{1.0D - northZ, northX};
            case SOUTH -> new double[]{1.0D - northX, 1.0D - northZ};
            case WEST -> new double[]{northZ, 1.0D - northX};
            default -> new double[]{northX, northZ};
        };
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        WorkStationBlockEntity be = new WorkStationBlockEntity(pos, state);
        be.setStationType(stationType);
        return be;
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
        String defaultName = hasCustom ? customStr : generateUniqueStationName(settlement, stationType);
        WorkArea area = settlement.registerStationWorkArea(stationType, dim, pos, defaultName);
        if (sl.getBlockEntity(pos) instanceof WorkStationBlockEntity be) {
            be.setOwnerUuid(sp.getUUID());
            be.setWorkAreaId(area.getId());
            be.setStationType(stationType);
            be.setStationName(area.getName(), hasCustom);
        }
        data.setDirty();
        RuneStoneItem.syncSettlementSnapshot(sp);
        String hint = stationType == WorkAreaType.BUILDING
                ? " placed! Right-click to pick a Blueprint & place it in 3D."
                : " placed! Right-click to configure and Set Area in 3D.";
        sp.displayClientMessage(Component.literal(area.getName() + hint), true);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (!(player instanceof ServerPlayer sp)) return InteractionResult.PASS;
        ServerLevel sl = (ServerLevel) level;

        UUID ownerId = null;
        WorkStationBlockEntity stationBe = null;
        if (sl.getBlockEntity(pos) instanceof WorkStationBlockEntity be) {
            stationBe = be;
            ownerId = be.getOwnerUuid();
        }
        if (ownerId != null && !ownerId.equals(sp.getUUID())) {
            sp.displayClientMessage(Component.literal("This job station belongs to another player."), true);
            return InteractionResult.FAIL;
        }

        SettlementSavedData data = SettlementSavedData.get(sl.getServer());
        PlayerSettlement settlement = data.getOrCreate(sp.getUUID());
        String dim = sl.dimension().location().toString();
        WorkArea area = settlement.findWorkAreaByStationPos(dim, pos);
        if (area == null) {
            area = settlement.registerStationWorkArea(stationType, dim, pos, generateUniqueStationName(settlement, stationType));
            if (stationBe != null) {
                stationBe.setOwnerUuid(sp.getUUID());
                stationBe.setWorkAreaId(area.getId());
                stationBe.setStationType(stationType);
                stationBe.setStationName(area.getName(), false);
            }
            data.setDirty();
        } else if (stationBe != null && !area.getName().equals(stationBe.getStationName())) {
            stationBe.setStationName(area.getName(), stationBe.isCustomNamed());
        }

        // For Inventory Shelf: normal right-click opens unified storage if area is configured;
        // shift-right-click (or unconfigured area) opens the station config screen.
        if (stationType == WorkAreaType.STORAGE && area.isAreaConfigured() && !sp.isShiftKeyDown()) {
            if (com.greenmine.hearthling.inventory.UnifiedStorageMenu.openForStation(sp, sl, area, pos)) {
                return InteractionResult.CONSUME;
            }
        }

        net.minecraft.nbt.CompoundTag summary = stationBe != null ? stationBe.toUiSummaryTag() : new net.minecraft.nbt.CompoundTag();
        if (area.getType() == WorkAreaType.BARN) {
            com.greenmine.hearthling.settlement.BarnPenSummaryHelper.appendBarnSummary(sl, area, pos, summary);
        }

        PacketDistributor.sendToPlayer(
                sp,
                new S2COpenWorkStationScreenPacket(
                        pos,
                        area.getId(),
                        settlement.toNbt(),
                        summary,
                        ""
                )
        );
        return InteractionResult.CONSUME;
    }

    @Override
    protected java.util.List<ItemStack> getDrops(BlockState state, LootParams.Builder builder) {
        java.util.List<ItemStack> drops = super.getDrops(state, builder);
        BlockEntity be = builder.getOptionalParameter(LootContextParams.BLOCK_ENTITY);
        if (be instanceof WorkStationBlockEntity ws && ws.isCustomNamed()) {
            for (ItemStack drop : drops) {
                if (drop.is(this.asItem())) {
                    drop.set(DataComponents.CUSTOM_NAME, Component.literal(ws.getStationName()));
                }
            }
        }
        return drops;
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (!state.is(newState.getBlock()) && level instanceof ServerLevel sl) {
            if (sl.getBlockEntity(pos) instanceof WorkStationBlockEntity be) {
                be.dropContents(sl, pos);
            }
            String dim = sl.dimension().location().toString();
            SettlementSavedData data = SettlementSavedData.get(sl.getServer());
            SettlementSavedData.StationOwnerMatch match = data.findWorkStationAt(dim, pos);
            if (match != null) {
                PlayerSettlement settlement = match.settlement();
                settlement.deleteWorkArea(match.area().getId());
                data.setDirty();
                ServerPlayer owner = sl.getServer().getPlayerList().getPlayer(settlement.getOwnerUuid());
                if (owner != null) {
                    RuneStoneItem.syncSettlementSnapshot(owner);
                }
            }
        }
        super.onRemove(state, level, pos, newState, isMoving);
    }

    public static String defaultStationTitle(WorkAreaType type) {
        return switch (type) {
            case STORAGE -> "Inventory Shelf";
            case FARM -> "Farmer Tool Block";
            case BLACKSMITH -> "Earthling Anvil";
            case BARN -> "Barn Trough";
            case COOK -> "Kitchen Hearth";
            case FORESTRY -> "Lumberjack Stump";
            case FISHING -> "Angler Dock Post";
            case GUARD -> "Guard Watch Post";
            case SHRINE -> "Mystic Altar";
            case BUILDING -> "Drafting Table";
        };
    }

    private static String generateUniqueStationName(PlayerSettlement settlement, WorkAreaType type) {
        Set<String> used = new HashSet<>();
        for (WorkArea a : settlement.getWorkAreas()) {
            if (a.getName() != null) {
                used.add(a.getName().trim().toLowerCase(Locale.ROOT));
            }
        }
        String base = defaultStationTitle(type);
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

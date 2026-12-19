package com.greenmine.hearthling.registry;

import com.greenmine.hearthling.HearthlingMod;
import com.greenmine.hearthling.block.entity.BrightTorchBlockEntity;
import com.greenmine.hearthling.block.entity.CrackedRiftStoneBlockEntity;
import com.greenmine.hearthling.block.entity.HearthlingTotemBlockEntity;
import com.greenmine.hearthling.block.entity.MineShaftGateBlockEntity;
import com.greenmine.hearthling.block.entity.WorkStationBlockEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModBlockEntities {
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, HearthlingMod.MOD_ID);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<HearthlingTotemBlockEntity>> HEARTHLING_TOTEM =
            BLOCK_ENTITIES.register("hearthling_totem",
                    () -> BlockEntityType.Builder.of(HearthlingTotemBlockEntity::new, ModBlocks.HEARTHLING_TOTEM.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BrightTorchBlockEntity>> BRIGHT_TORCH =
            BLOCK_ENTITIES.register("bright_torch",
                    () -> BlockEntityType.Builder.of(BrightTorchBlockEntity::new, ModBlocks.BRIGHT_TORCH.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MineShaftGateBlockEntity>> MINE_SHAFT_GATE =
            BLOCK_ENTITIES.register("mine_shaft_gate",
                    () -> BlockEntityType.Builder.of(MineShaftGateBlockEntity::new, ModBlocks.MINE_SHAFT_GATE.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CrackedRiftStoneBlockEntity>> CRACKED_RIFT_STONE =
            BLOCK_ENTITIES.register("cracked_rift_stone",
                    () -> BlockEntityType.Builder.of(CrackedRiftStoneBlockEntity::new, ModBlocks.CRACKED_RIFT_STONE.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<WorkStationBlockEntity>> WORK_STATION =
            BLOCK_ENTITIES.register("work_station",
                    () -> BlockEntityType.Builder.of(
                            WorkStationBlockEntity::new,
                            ModBlocks.INVENTORY_SHELF.get(),
                            ModBlocks.FARMER_TOOL_BLOCK.get(),
                            ModBlocks.EARTHLING_ANVIL.get(),
                            ModBlocks.BARN_TROUGH.get(),
                            ModBlocks.KITCHEN_HEARTH.get(),
                            ModBlocks.LUMBERJACK_STUMP.get(),
                            ModBlocks.ANGLER_DOCK_POST.get(),
                            ModBlocks.GUARD_WATCH_POST.get(),
                            ModBlocks.MYSTIC_ALTAR.get(),
                            ModBlocks.BUILDER_DRAFTING_TABLE.get()
                    ).build(null));

    private ModBlockEntities() {}
}

package com.greenmine.hearthling.registry;

import com.greenmine.hearthling.HearthlingMod;
import com.greenmine.hearthling.block.BrightTorchBlock;
import com.greenmine.hearthling.block.CrackedRiftStoneBlock;
import com.greenmine.hearthling.block.EarthenPillarBlock;
import com.greenmine.hearthling.block.HearthlingTotemBlock;
import com.greenmine.hearthling.block.MineShaftGateBlock;
import com.greenmine.hearthling.block.MineShaftRopeBlock;
import com.greenmine.hearthling.block.RiftVeinStoneBlock;
import com.greenmine.hearthling.block.UmbralSiegeStairBlock;
import com.greenmine.hearthling.block.VoidRunePillarBlock;
import com.greenmine.hearthling.block.WorkStationBlock;
import com.greenmine.hearthling.settlement.WorkAreaType;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Block registry for Hearthling blocks: Hearthling Totem, Bright Torch, and Earthen Stepping Pillar.
 */
public final class ModBlocks {
    public static final DeferredRegister.Blocks BLOCKS =
            DeferredRegister.createBlocks(HearthlingMod.MOD_ID);

    public static final DeferredBlock<Block> HEARTHLING_TOTEM = BLOCKS.register(
            "hearthling_totem",
            HearthlingTotemBlock::new
    );

    public static final DeferredBlock<Block> BRIGHT_TORCH = BLOCKS.register(
            "bright_torch",
            BrightTorchBlock::new
    );

    public static final DeferredBlock<Block> EARTHEN_PILLAR = BLOCKS.register(
            "earthen_pillar",
            EarthenPillarBlock::new
    );

    public static final DeferredBlock<Block> UMBRAL_SIEGE_STAIR = BLOCKS.register(
            "umbral_siege_stair",
            UmbralSiegeStairBlock::new
    );

    public static final DeferredBlock<Block> MINE_SHAFT_GATE = BLOCKS.register(
            "mine_shaft_gate",
            MineShaftGateBlock::new
    );

    public static final DeferredBlock<Block> MINE_SHAFT_ROPE = BLOCKS.register(
            "mine_shaft_rope",
            MineShaftRopeBlock::new
    );

    public static final DeferredBlock<Block> CRACKED_RIFT_STONE = BLOCKS.register(
            "cracked_rift_stone",
            CrackedRiftStoneBlock::new
    );

    public static final DeferredBlock<Block> RIFT_VEIN_STONE = BLOCKS.register(
            "rift_vein_stone",
            RiftVeinStoneBlock::new
    );

    public static final DeferredBlock<Block> VOID_RUNE_PILLAR = BLOCKS.register(
            "void_rune_pillar",
            VoidRunePillarBlock::new
    );

    public static final DeferredBlock<Block> INVENTORY_SHELF = BLOCKS.register(
            "inventory_shelf",
            () -> new WorkStationBlock(WorkAreaType.STORAGE)
    );
    public static final DeferredBlock<Block> FARMER_TOOL_BLOCK = BLOCKS.register(
            "farmer_tool_block",
            () -> new WorkStationBlock(WorkAreaType.FARM)
    );
    public static final DeferredBlock<Block> EARTHLING_ANVIL = BLOCKS.register(
            "earthling_anvil",
            () -> new WorkStationBlock(WorkAreaType.BLACKSMITH)
    );
    public static final DeferredBlock<Block> BARN_TROUGH = BLOCKS.register(
            "barn_trough",
            () -> new WorkStationBlock(WorkAreaType.BARN)
    );
    public static final DeferredBlock<Block> KITCHEN_HEARTH = BLOCKS.register(
            "kitchen_hearth",
            () -> new WorkStationBlock(WorkAreaType.COOK)
    );
    public static final DeferredBlock<Block> LUMBERJACK_STUMP = BLOCKS.register(
            "lumberjack_stump",
            () -> new WorkStationBlock(WorkAreaType.FORESTRY)
    );
    public static final DeferredBlock<Block> ANGLER_DOCK_POST = BLOCKS.register(
            "angler_dock_post",
            () -> new WorkStationBlock(WorkAreaType.FISHING)
    );
    public static final DeferredBlock<Block> GUARD_WATCH_POST = BLOCKS.register(
            "guard_watch_post",
            () -> new WorkStationBlock(WorkAreaType.GUARD)
    );
    public static final DeferredBlock<Block> MYSTIC_ALTAR = BLOCKS.register(
            "mystic_altar",
            () -> new WorkStationBlock(WorkAreaType.SHRINE)
    );
    public static final DeferredBlock<Block> BUILDER_DRAFTING_TABLE = BLOCKS.register(
            "builder_drafting_table",
            () -> new WorkStationBlock(WorkAreaType.BUILDING)
    );

    private ModBlocks() {}
}

package com.greenmine.hearthling.earthling.task;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * Single atomic world operation produced by an Earthling task planner.
 */
public record PlanStep(
        BlockPos pos,
        ActionType action,
        Direction facing,
        MaterialHint materialHint
) {
    public enum ActionType {
        BREAK,
        PLACE_SOLID,
        PLACE_STAIR,
        PLACE_TORCH,
        PLACE_BUILDING_BLOCK
    }

    public enum MaterialHint {
        ANY_SOLID,
        STONE_OR_COBBLESTONE,
        WOOD_OR_PLANK,
        STAIR,
        GLASS,
        TORCH
    }

    public static PlanStep breakBlock(BlockPos pos) {
        return new PlanStep(pos, ActionType.BREAK, Direction.NORTH, MaterialHint.ANY_SOLID);
    }

    public static PlanStep placeSolid(BlockPos pos) {
        return new PlanStep(pos, ActionType.PLACE_SOLID, Direction.NORTH, MaterialHint.ANY_SOLID);
    }

    public static PlanStep placeStair(BlockPos pos, Direction facing) {
        return new PlanStep(pos, ActionType.PLACE_STAIR, facing, MaterialHint.STAIR);
    }

    public static PlanStep placeTorch(BlockPos pos) {
        return new PlanStep(pos, ActionType.PLACE_TORCH, Direction.UP, MaterialHint.TORCH);
    }

    public static PlanStep placeBuilding(BlockPos pos, Direction facing, MaterialHint hint) {
        return new PlanStep(pos, ActionType.PLACE_BUILDING_BLOCK, facing, hint);
    }
}

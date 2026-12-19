package com.greenmine.hearthling.earthling.mobility;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.PathfindingContext;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;

/**
 * Ground navigation for Earthlings that treats FenceGateBlocks and hand-openable DoorBlocks
 * as passable doorways so A* pathfinding routes through barn gates and doors instead of
 * getting stuck behind fenced enclosures.
 */
public final class EarthlingGroundNavigation extends GroundPathNavigation {
    public EarthlingGroundNavigation(Mob mob, Level level) {
        super(mob, level);
        this.setCanOpenDoors(true);
        this.setCanPassDoors(true);
    }

    @Override
    protected PathFinder createPathFinder(int maxVisitedNodes) {
        this.nodeEvaluator = new EarthlingNodeEvaluator();
        this.nodeEvaluator.setCanPassDoors(true);
        this.nodeEvaluator.setCanOpenDoors(true);
        return new PathFinder(this.nodeEvaluator, maxVisitedNodes);
    }

    private static final class EarthlingNodeEvaluator extends WalkNodeEvaluator {
        private final BlockPos.MutableBlockPos mutablePos = new BlockPos.MutableBlockPos();

        @Override
        public PathType getPathType(PathfindingContext context, int x, int y, int z) {
            mutablePos.set(x, y, z);
            BlockState state = context.getBlockState(mutablePos);
            if (state.getBlock() instanceof FenceGateBlock) {
                return state.getValue(FenceGateBlock.OPEN) ? PathType.DOOR_OPEN : PathType.DOOR_WOOD_CLOSED;
            }
            if (state.getBlock() instanceof DoorBlock door && door.type().canOpenByHand()) {
                return state.getValue(DoorBlock.OPEN) ? PathType.DOOR_OPEN : PathType.DOOR_WOOD_CLOSED;
            }
            return super.getPathType(context, x, y, z);
        }
    }
}

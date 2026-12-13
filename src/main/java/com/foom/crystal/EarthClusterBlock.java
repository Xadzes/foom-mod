package com.foom.crystal;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

final class EarthClusterBlock extends ElementalClusterBlock {
    private static final VoxelShape TERRACES = Shapes.or(box(0.7, 0, 0.6, 15.5, 3.2, 15.7),
            box(1.0, 3.2, 1.4, 14.5, 6.4, 12.2), box(2.2, 6.4, 1.9, 12.7, 9.5, 8.6),
            box(4, 6.4, 7, 12, 10.5, 12), box(5, 9.5, 2, 12, 13.5, 8));

    EarthClusterBlock() {
        super(CrystalClusterEffects.EARTH);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return TERRACES;
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        BlockPos floor = pos.below();
        return level.getBlockState(floor).isFaceSturdy(level, floor, Direction.UP);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction side, BlockState neighbor, LevelAccessor level,
                                     BlockPos pos, BlockPos neighborPos) {
        return side == Direction.DOWN && !canSurvive(state, level, pos) ? Blocks.AIR.defaultBlockState()
                : super.updateShape(state, side, neighbor, level, pos, neighborPos);
    }
}

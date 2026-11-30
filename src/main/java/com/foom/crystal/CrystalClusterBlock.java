package com.foom.crystal;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

final class CrystalClusterBlock extends Block {
    private static final VoxelShape SHAPE = Shapes.or(box(1.4, 0, 2.2, 14.8, 2.9, 14.4),
            box(3.3, 2.9, 5.3, 11.4, 7.6, 12.2),
            box(8.6, 2.9, 5.2, 14.2, 11.3, 10.1), box(11.9, 11.3, 5.9, 14.9, 13.5, 8.8));

    CrystalClusterBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }
}

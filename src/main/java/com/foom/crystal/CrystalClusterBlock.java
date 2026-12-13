package com.foom.crystal;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

final class CrystalClusterBlock extends ElementalClusterBlock {
    // Both ether varieties share the crossed prisms. Floating chips are decorative.
    private static final VoxelShape SHAPE = Shapes.or(box(1, 0, 1, 15, 3, 15),
            box(5, 3, 5, 12, 9, 12), box(2, 6, 8, 8, 11, 12),
            box(8, 9, 4, 14, 14.5, 9));

    CrystalClusterBlock(CrystalClusterEffects effects) {
        super(effects);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }
}

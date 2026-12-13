package com.foom.crystal;

import com.foom.client.CrystalClusterVisuals;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AmethystClusterBlock;
import net.minecraft.world.level.block.state.BlockState;

final class WaterClusterBlock extends AmethystClusterBlock {
    WaterClusterBlock() {
        super(15, 0.5F, CrystalClusterEffects.WATER.properties());
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (level.isClientSide()) {
            CrystalClusterVisuals.animate(level, pos, state.getValue(FACING), CrystalClusterEffects.WATER, random);
            CrystalClusterVisuals.animateWater(level, pos, state.getValue(FACING), state.getValue(WATERLOGGED), random);
        }
    }
}

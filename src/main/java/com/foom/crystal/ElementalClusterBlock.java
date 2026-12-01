package com.foom.crystal;

import com.foom.client.CrystalClusterVisuals;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

abstract class ElementalClusterBlock extends Block {
    private final CrystalClusterEffects effects;

    ElementalClusterBlock(CrystalClusterEffects effects) {
        super(effects.properties());
        this.effects = effects;
    }

    Direction growthDirection(BlockState state) {
        return Direction.UP;
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (level.isClientSide()) CrystalClusterVisuals.animate(level, pos, growthDirection(state), effects, random);
    }
}

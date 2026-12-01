package com.foom.world;

import com.foom.crystal.CrystalRegistry;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

final class AscendedEtherClusterFeature extends Feature<NoneFeatureConfiguration> {
    AscendedEtherClusterFeature() {
        super(NoneFeatureConfiguration.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        var level = context.level();
        var pos = context.origin();
        if (!OuterEndHabitat.contains(level, pos) || level.isOutsideBuildHeight(pos)
                || !level.isEmptyBlock(pos) || !level.getBlockState(pos.below()).is(Blocks.END_STONE)) return false;
        return level.setBlock(pos, CrystalRegistry.ASCENDED_ETHER_CLUSTER.get().defaultBlockState(), 2);
    }
}

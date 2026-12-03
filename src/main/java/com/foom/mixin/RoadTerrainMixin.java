package com.foom.mixin;

import com.foom.road.RoadTerrain;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LevelChunk.class)
abstract class RoadTerrainMixin {
    @Inject(method = "setBlockState", at = @At("RETURN"))
    private void foom$invalidateRoadColumn(BlockPos pos, BlockState state, boolean moving,
                                         CallbackInfoReturnable<BlockState> callback) {
        if (callback.getReturnValue() != null) RoadTerrain.invalidate((LevelChunk) (Object) this, pos);
    }
}

package com.foom.mixin;

import com.foom.entity.Crystallix;
import com.foom.world.WildlifeSpawnDiagnostics;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.EntityType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(NaturalSpawner.class)
abstract class NaturalSpawnerMixin {
    @ModifyExpressionValue(
            method = "spawnCategoryForPosition(Lnet/minecraft/world/entity/MobCategory;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/chunk/ChunkAccess;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/NaturalSpawner$SpawnPredicate;Lnet/minecraft/world/level/NaturalSpawner$AfterSpawnCallback;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/NaturalSpawner;getMobForSpawn(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/EntityType;)Lnet/minecraft/world/entity/Mob;"))
    private static Mob foom$rememberPlannedPackSize(Mob mob, @Local(index = 18) int groupSize) {
        // Vanilla 1.21.1 stores the rolled pack-attempt count here, before checking individual positions.
        if (mob instanceof Crystallix crystallix) {
            crystallix.setPlannedNaturalPackSize(groupSize);
        }
        return mob;
    }

    @WrapOperation(method = "isValidSpawnPostitionForType", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/SpawnPlacements;isSpawnPositionOk(Lnet/minecraft/world/entity/EntityType;Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;)Z"))
    private static boolean foom$countTerrainRejection(EntityType<?> type, LevelReader level, BlockPos pos,
                                                        Operation<Boolean> original) {
        boolean allowed = original.call(type, level, pos);
        if (!allowed) WildlifeSpawnDiagnostics.reject(type, "surface_or_fluid");
        return allowed;
    }

    @WrapOperation(method = "isValidSpawnPostitionForType", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;noCollision(Lnet/minecraft/world/phys/AABB;)Z"))
    private static boolean foom$countCollisionRejection(ServerLevel level, AABB box, Operation<Boolean> original,
            @Local(argsOnly = true) MobSpawnSettings.SpawnerData data) {
        boolean allowed = original.call(level, box);
        if (!allowed) WildlifeSpawnDiagnostics.reject(data.type, "collision");
        return allowed;
    }
}

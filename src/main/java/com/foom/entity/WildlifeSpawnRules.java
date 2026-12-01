package com.foom.entity;

import com.foom.world.OuterEndHabitat;
import com.foom.world.WildlifeSpawnDiagnostics;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;

public final class WildlifeSpawnRules {
    public static boolean foom(EntityType<? extends Caterpillar> type, ServerLevelAccessor level,
                               MobSpawnType reason, BlockPos pos, RandomSource random) {
        var floor = level.getBlockState(pos.below());
        if (level.getLevel().dimension().equals(Level.END)) {
            return (floor.is(Blocks.END_STONE) && OuterEndHabitat.contains(level, pos)) || reject(type, "end_habitat");
        }
        if (!floor.is(BlockTags.ANIMALS_SPAWNABLE_ON) && !floor.is(Blocks.PODZOL)
                && !floor.is(Blocks.ROOTED_DIRT) && !floor.is(Blocks.MOSS_BLOCK)) return reject(type, "soil");
        return level.getRawBrightness(pos, 0) > 8 || reject(type, "light");
    }

    public static boolean groundCrystallix(EntityType<Crystallix> type, ServerLevelAccessor level,
                                          MobSpawnType reason, BlockPos pos, RandomSource random) {
        if (reason != MobSpawnType.NATURAL) return Monster.checkMonsterSpawnRules(type, level, reason, pos, random);
        if (level.getDifficulty() == Difficulty.PEACEFUL) return reject(type, "difficulty");
        if (level.getBrightness(LightLayer.BLOCK, pos) > 0) return reject(type, "block_light");
        if (level.getMaxLocalRawBrightness(pos) > 7) return reject(type, "daylight");
        return Mob.checkMobSpawnRules(type, level, reason, pos, random) || reject(type, "difficulty");
    }

    private static boolean reject(EntityType<?> type, String reason) {
        WildlifeSpawnDiagnostics.reject(type, reason);
        return false;
    }

    private WildlifeSpawnRules() {}
}

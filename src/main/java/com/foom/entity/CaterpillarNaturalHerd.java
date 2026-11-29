package com.foom.entity;

import com.foom.Foom;
import java.util.ArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;

final class CaterpillarNaturalHerd {
    private static final int SPAWN_AREA_CHUNKS = 17 * 17;

    private CaterpillarNaturalHerd() {}

    static void trySpawn(Caterpillar leader, ServerLevel level, int packSize) {
        if (packSize <= 1) return;
        if (!level.getEntitiesOfClass(Caterpillar.class, leader.getBoundingBox().inflate(12),
                nearby -> nearby != leader && nearby.isAlive() && nearby.isTame() == leader.isTame()
                        && !(nearby instanceof BoneGuardianFoom)).isEmpty()) {
            return;
        }
        var snapshot = level.getChunkSource().getLastSpawnState();
        if (snapshot == null) return;
        var category = MobCategory.CREATURE;
        int limit = category.getMaxInstancesPerChunk() * snapshot.getSpawnableChunkCount() / SPAWN_AREA_CHUNKS;
        if (snapshot.getMobCategoryCounts().getInt(category) + packSize > limit) return;

        int remaining = packSize - 1;
        int angleOffset = leader.getRandom().nextInt(8);
        var positions = new ArrayList<BlockPos>();
        for (int index = 0; index < 8 && remaining > 0; index++) {
            double angle = (angleOffset + index) * Math.PI / 4.0;
            int dx = (int) Math.round(2.5 * Math.cos(angle));
            int dz = (int) Math.round(2.5 * Math.sin(angle));
            for (int height : new int[]{0, 1, -1}) {
                BlockPos pos = leader.blockPosition().offset(dx, height, dz);
                if (!valid(level, leader, pos)) continue;
                boolean separated = true;
                for (BlockPos existing : positions) {
                    if (existing.distSqr(pos) < 4) {
                        separated = false;
                        break;
                    }
                }
                if (!separated) continue;
                positions.add(pos);
                if (addSibling(level, leader, pos)) remaining--;
                if (remaining == 0) break;
            }
        }
    }

    private static boolean valid(ServerLevel level, Caterpillar leader, BlockPos pos) {
        if (!level.hasChunksAt(pos.offset(-2, 0, -2), pos.offset(2, 0, 2))
                || !level.getWorldBorder().isWithinBounds(pos)
                || !SpawnPlacements.isSpawnPositionOk(Foom.CATERPILLAR.get(), level, pos)
                || !SpawnPlacements.checkSpawnRules(Foom.CATERPILLAR.get(), level,
                        MobSpawnType.NATURAL, pos, leader.getRandom())) {
            return false;
        }
        Vec3 center = Vec3.atBottomCenterOf(pos);
        var box = Foom.CATERPILLAR.get().getSpawnAABB(center.x, center.y, center.z);
        BlockState ground = level.getBlockState(pos.below());
        return level.getWorldBorder().isWithinBounds(box)
                && level.noCollision(box)
                && !level.containsAnyLiquid(box)
                && !ground.isAir();
    }

    private static boolean addSibling(ServerLevel level, Caterpillar leader, BlockPos pos) {
        Caterpillar sibling = Foom.CATERPILLAR.get().create(level);
        if (sibling == null) return false;
        Vec3 center = Vec3.atBottomCenterOf(pos);
        sibling.moveTo(center.x, center.y, center.z, leader.getYRot(), 0);
        if (!EventHooks.checkSpawnPosition(sibling, level, MobSpawnType.NATURAL)) return false;
        EventHooks.finalizeMobSpawn(sibling, level, level.getCurrentDifficultyAt(pos),
                MobSpawnType.SPAWN_EGG, null);
        sibling.clearPendingNaturalPack();
        if (sibling.isSpawnCancelled()) return false;
        return level.addFreshEntity(sibling);
    }
}

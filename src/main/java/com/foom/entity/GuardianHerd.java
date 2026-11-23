package com.foom.entity;

import com.foom.Foom;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

final class GuardianHerd {
    private GuardianHerd() {}

    static boolean spawnNear(Caterpillar leader, ServerLevel level) {
        if (!level.getEntitiesOfClass(BoneGuardianFoom.class, leader.getBoundingBox().inflate(12),
                guardian -> guardian.isAlive() && !guardian.isTame()).isEmpty()) {
            return false;
        }
        var type = Foom.BONE_GUARDIAN_FOOM.get();
        int angleOffset = leader.getRandom().nextInt(8);
        for (int index = 0; index < 8; index++) {
            double angle = (angleOffset + index) * Math.PI / 4.0;
            for (int height : new int[]{0, 1, -1}) {
                BlockPos pos = leader.blockPosition().offset((int) Math.round(6 * Math.cos(angle)), height,
                        (int) Math.round(6 * Math.sin(angle)));
                if (!level.hasChunksAt(pos.offset(-2, 0, -2), pos.offset(2, 0, 2))
                        || !level.getWorldBorder().isWithinBounds(pos)
                        || !SpawnPlacements.isSpawnPositionOk(type, level, pos)
                        || !SpawnPlacements.checkSpawnRules(type, level, MobSpawnType.NATURAL, pos, leader.getRandom())) {
                    continue;
                }
                Vec3 center = Vec3.atBottomCenterOf(pos);
                var box = type.getSpawnAABB(center.x, center.y, center.z);
                if (!level.noCollision(box) || !level.getEntities(leader, box).isEmpty()) {
                    continue;
                }
                BoneGuardianFoom guardian = type.create(level);
                if (guardian == null) {
                    return false;
                }
                guardian.moveTo(center.x, center.y, center.z, leader.getYRot(), 0);
                guardian.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), MobSpawnType.NATURAL, null);
                guardian.joinHerd(leader);
                return level.addFreshEntity(guardian);
            }
        }
        return false;
    }

    static final class Follow extends Goal {
        private final BoneGuardianFoom guardian;
        private LivingEntity leader;
        private int nextPath;

        Follow(BoneGuardianFoom guardian) {
            this.guardian = guardian;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            if (guardian.isVehicle() || guardian.isOrderedToSit()) {
                return false;
            }
            leader = guardian.leader();
            return hasLeader() && guardian.distanceToSqr(leader) > 36.0;
        }

        @Override
        public boolean canContinueToUse() {
            return !guardian.isVehicle() && !guardian.isOrderedToSit() && hasLeader()
                    && guardian.distanceToSqr(leader) > 16.0;
        }

        private boolean hasLeader() {
            return leader != null && leader.isAlive() && leader.level() == guardian.level() && !leader.isSpectator();
        }

        @Override
        public void stop() {
            leader = null;
            nextPath = 0;
            if (!guardian.isVehicle()) {
                guardian.getNavigation().stop();
            }
        }

        @Override
        public void tick() {
            guardian.getLookControl().setLookAt(leader);
            if (--nextPath <= 0) {
                nextPath = adjustedTickDelay(12);
                var pos = leader.blockPosition();
                if (guardian.level().hasChunkAt(pos)) {
                    guardian.getNavigation().moveTo(leader, 1.0);
                }
            }
        }
    }
}

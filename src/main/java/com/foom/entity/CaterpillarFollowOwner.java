package com.foom.entity;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class CaterpillarFollowOwner {
    private static final double START_DISTANCE_SQR = 6.5 * 6.5;
    private static final double STOP_DISTANCE_SQR = 3.5 * 3.5;
    private static final double TELEPORT_DISTANCE_SQR = 14.0 * 14.0;

    private CaterpillarFollowOwner() {}

    static final class GoalImpl extends Goal {
        private final Caterpillar mount;
        private long nextPathTick;
        private long nextTeleportCheck;

        GoalImpl(Caterpillar mount) {
            this.mount = mount;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            Player owner = owner();
            return owner != null && !blocked(owner) && mount.distanceToSqr(owner) > START_DISTANCE_SQR;
        }

        @Override
        public boolean canContinueToUse() {
            Player owner = owner();
            return owner != null && !blocked(owner) && mount.distanceToSqr(owner) > STOP_DISTANCE_SQR;
        }

        @Override
        public void stop() {
            mount.getNavigation().stop();
            nextPathTick = 0;
            nextTeleportCheck = 0;
        }

        @Override
        public void tick() {
            Player owner = owner();
            if (owner == null) {
                stop();
                return;
            }
            double distanceSqr = mount.distanceToSqr(owner);
            mount.getLookControl().setLookAt(owner);
            if (mount.level() instanceof ServerLevel level) {
                if (distanceSqr > TELEPORT_DISTANCE_SQR && level.getGameTime() >= nextTeleportCheck) {
                    nextTeleportCheck = level.getGameTime() + 20;
                    teleportNear(level, owner);
                    return;
                }
            }
            if (distanceSqr <= STOP_DISTANCE_SQR) {
                mount.getNavigation().stop();
                return;
            }
            long now = mount.level().getGameTime();
            if (now >= nextPathTick) {
                nextPathTick = now + 10;
                double speed = distanceSqr > 100.0 ? 1.2 : distanceSqr > 36.0 ? 1.05 : 1.0;
                mount.getNavigation().moveTo(owner, speed);
            }
        }

        private Player owner() {
            if (!mount.isTame() || !(mount.getOwner() instanceof Player player)) {
                return null;
            }
            if (mount.level() != player.level() || player.isRemoved() || !player.isAlive() || player.isSpectator()) {
                return null;
            }
            return player;
        }

        private boolean blocked(Player owner) {
            return mount.isVehicle() || mount.isLeashed() || mount.isOrderedToSit()
                    || mount.isInLove() || mount.hasContractCargo() || mount.defense().hasThreat()
                    || mount.getTarget() != null || mount.isDeadOrDying() || mount.isInSittingPose();
        }

        private void teleportNear(ServerLevel level, Player owner) {
            Vec3 facing = owner.getForward().multiply(1, 0, 1);
            if (facing.lengthSqr() < 0.001) {
                facing = Vec3.directionFromRotation(0, owner.getYRot());
            } else {
                facing = facing.normalize();
            }
            Vec3 behind = owner.position().subtract(facing.scale(4.0));
            for (int radius = 0; radius <= 3; radius++) {
                for (int dx = -radius; dx <= radius; dx++) {
                    for (int dz = -radius; dz <= radius; dz++) {
                        if (Math.abs(dx) + Math.abs(dz) != radius) continue;
                        int baseX = Mth.floor(behind.x) + dx;
                        int baseZ = Mth.floor(behind.z) + dz;
                        for (int dy = 2; dy >= -2; dy--) {
                            BlockPos pos = new BlockPos(baseX, Mth.floor(owner.getY()) + dy, baseZ);
                            Vec3 candidate = Vec3.atBottomCenterOf(pos);
                            if (canTeleportTo(level, candidate, owner)) {
                                float yaw = (float) (Mth.atan2(owner.getZ() - candidate.z,
                                        owner.getX() - candidate.x) * Mth.RAD_TO_DEG - 90.0F);
                                mount.getNavigation().stop();
                                mount.moveTo(candidate.x, candidate.y, candidate.z, yaw, 0.0F);
                                mount.resetTrailHistory();
                                mount.fallDistance = 0.0F;
                                return;
                            }
                        }
                    }
                }
            }
        }

        private boolean canTeleportTo(ServerLevel level, Vec3 candidate, Player owner) {
            BlockPos feet = BlockPos.containing(candidate);
            if (!level.hasChunkAt(feet) || !level.getBlockState(feet.below()).isFaceSturdy(
                    level, feet.below(), Direction.UP)) {
                return false;
            }
            if (level.containsAnyLiquid(mount.getBoundingBox().move(candidate.subtract(mount.position())))) {
                return false;
            }

            float yaw = (float) (Mth.atan2(owner.getZ() - candidate.z,
                    owner.getX() - candidate.x) * Mth.RAD_TO_DEG - 90.0F);
            mount.setYRot(yaw);
            mount.setYHeadRot(yaw);
            mount.refreshDimensions();

            AABB head = mount.getDimensions(Pose.STANDING).makeBoundingBox(candidate);
            if (!level.noCollision(mount, head) || level.containsAnyLiquid(head)
                    || level.getEntities(mount, head, entity -> entity != owner).iterator().hasNext()) {
                return false;
            }
            for (int segment = 0; segment < mount.getSegmentCount(); segment++) {
                Vec3 position = candidate.add(CaterpillarTrail.behind(yaw, mount.segmentSpacing(segment)));
                AABB segmentBox = mount.getDimensions(Pose.STANDING).makeBoundingBox(position)
                        .inflate((mount.segmentSize(segment) - 1.0F) * 0.5F);
                if (!level.noCollision(mount, segmentBox) || level.containsAnyLiquid(segmentBox)
                        || level.getEntities(mount, segmentBox, entity -> entity != owner).iterator().hasNext()) {
                    return false;
                }
            }
            return true;
        }
    }
}

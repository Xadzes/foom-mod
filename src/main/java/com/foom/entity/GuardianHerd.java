package com.foom.entity;

import java.util.EnumSet;
import java.util.function.Supplier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;

final class GuardianHerd {
    private GuardianHerd() {}

    static boolean spawnNear(Caterpillar leader, net.minecraft.server.level.ServerLevel level) {
        return CaterpillarNaturalHerd.spawnGuardian(leader, level);
    }

    static final class Follow extends Goal {
        private final Caterpillar follower;
        private final Supplier<LivingEntity> anchor;
        private LivingEntity leader;
        private int nextPath;

        Follow(BoneGuardianFoom guardian) {
            this(guardian, () -> guardian.isTame() ? null : guardian.leader());
        }

        Follow(Caterpillar follower, Supplier<LivingEntity> anchor) {
            this.follower = follower;
            this.anchor = anchor;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            if (follower.isVehicle() || follower.isOrderedToSit()) {
                return false;
            }
            leader = anchor.get();
            return hasLeader() && follower.distanceToSqr(leader) > 36.0;
        }

        @Override
        public boolean canContinueToUse() {
            return !follower.isVehicle() && !follower.isOrderedToSit() && hasLeader()
                    && follower.distanceToSqr(leader) > 16.0;
        }

        private boolean hasLeader() {
            return leader != null && leader.isAlive() && leader.level() == follower.level() && !leader.isSpectator();
        }

        @Override
        public void stop() {
            leader = null;
            nextPath = 0;
            if (!follower.isVehicle()) {
                follower.getNavigation().stop();
            }
        }

        @Override
        public void tick() {
            follower.getLookControl().setLookAt(leader);
            if (--nextPath <= 0) {
                nextPath = adjustedTickDelay(12);
                var pos = leader.blockPosition();
                if (follower.level().hasChunkAt(pos)) {
                    follower.getNavigation().moveTo(leader, 1.0);
                }
            }
        }
    }
}

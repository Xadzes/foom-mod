package com.foom.entity;

import com.foom.item.CargoModuleItem.Type;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

final class CaterpillarFlight {
    private CaterpillarFlight() {}

    static boolean eligible(Caterpillar mount) {
        if (!mount.genome().supports(CaterpillarAbility.WINGS) || mount.isInLiquid()) return false;
        for (int part = 0; part < mount.getSegmentCount(); part++) {
            Type cargo = mount.getCargoModuleType(part);
            if (cargo != null && cargo != Type.WOOD) return false;
        }
        return true;
    }

    static boolean ridden(Caterpillar mount, net.minecraft.world.entity.LivingEntity rider, Vec3 input) {
        double rise = -Mth.sin(rider.getXRot() * Mth.DEG_TO_RAD) * input.z * 0.27;
        if (mount.onGround() && rise <= 0.03) return false;
        if (mount.isControlledByLocalInstance()) {
            Vec3 horizontal = new Vec3(input.x, 0, input.z).yRot(-rider.getYRot() * Mth.DEG_TO_RAD)
                    .scale(CaterpillarStats.naturalFlightSpeed());
            Vec3 desired = horizontal.add(0, input.horizontalDistanceSqr() < 0.001 ? -0.09 : rise, 0);
            if (input.z > 0 && Math.abs(input.x) < 0.01 && !room(mount, desired.scale(2))) {
                if (rise >= 0 && room(mount, new Vec3(0, 0.55, 0))) desired = new Vec3(0, 0.20, 0);
                else if (room(mount, desired.yRot(0.48F).scale(2))) desired = desired.yRot(0.48F);
                else if (room(mount, desired.yRot(-0.48F).scale(2))) desired = desired.yRot(-0.48F);
            }
            move(mount, desired);
        }
        mount.resetFallDistance();
        mount.calculateEntityAnimation(false);
        return true;
    }

    static void move(Caterpillar mount, Vec3 desired) {
        Vec3 velocity = mount.getDeltaMovement().lerp(desired, 0.22);
        double speed = CaterpillarStats.naturalFlightSpeed();
        double horizontal = velocity.horizontalDistance();
        if (horizontal > speed) velocity = new Vec3(velocity.x * speed / horizontal, velocity.y, velocity.z * speed / horizontal);
        velocity = new Vec3(velocity.x, Mth.clamp(velocity.y, -0.27, 0.27), velocity.z);
        mount.move(MoverType.SELF, velocity);
        mount.setDeltaMovement(mount.onGround() ? Vec3.ZERO : velocity);
        mount.resetFallDistance();
    }

    private static boolean room(Caterpillar mount, Vec3 shift) {
        var swept = mount.getBoundingBox().expandTowards(shift).deflate(0.04);
        return mount.level().hasChunksAt(BlockPos.containing(swept.minX, swept.minY, swept.minZ),
                BlockPos.containing(swept.maxX, swept.maxY, swept.maxZ))
                && !mount.level().getBlockCollisions(mount, swept).iterator().hasNext();
    }

    // The End flight stays within two blocks of launch. The extra margin covers drift while braking.
    static boolean hasEndLandingArea(Level level, BlockPos launch) {
        int radius = 4;
        if (!level.hasChunksAt(launch.offset(-radius, -2, -radius), launch.offset(radius, 0, radius))) return false;
        for (BlockPos column : BlockPos.betweenClosed(launch.offset(-radius, 0, -radius), launch.offset(radius, 0, radius))) {
            BlockPos floor = column.below();
            if (level.isEmptyBlock(floor)) floor = floor.below();
            if (!level.getBlockState(floor).isFaceSturdy(level, floor, Direction.UP)) return false;
        }
        return true;
    }

    static final class Wander extends Goal {
        private final Caterpillar mount;
        private Vec3 launch;
        private Vec3 waypoint;
        private int ticks;
        private boolean endFlight;

        Wander(Caterpillar mount) {
            this.mount = mount;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            return eligible(mount) && mount.onGround() && available()
                    && mount.getRandom().nextInt(reducedTickDelay(420)) == 0
                    && room(mount, new Vec3(0, 2.5, 0))
                    && (!mount.level().dimension().equals(Level.END) || hasEndLandingArea(mount.level(), mount.blockPosition()));
        }

        private boolean available() {
            return !mount.isVehicle() && !mount.isOrderedToSit() && !mount.isInLove() && !mount.defense().hasThreat()
                    && !mount.hasContractCargo() && mount.pettingAge(0) >= Caterpillar.PETTING_TICKS
                    && (mount.getOwner() == null || mount.distanceToSqr(mount.getOwner()) < 144);
        }

        @Override
        public boolean canContinueToUse() {
            return eligible(mount) && available() && ticks < 150 && (ticks < 15 || !mount.onGround());
        }

        @Override public boolean requiresUpdateEveryTick() { return true; }

        @Override
        public void start() {
            launch = mount.position();
            endFlight = mount.level().dimension().equals(Level.END);
            waypoint = launch.add(0, endFlight ? 2 : 3, 0);
            ticks = 0;
            mount.getNavigation().stop();
            mount.setAutonomousFlightInput(new Vec3(0, 0.23, 0));
        }

        @Override
        public void stop() {
            mount.setAutonomousFlightInput(null);
            mount.resetFallDistance();
            mount.setDeltaMovement(Vec3.ZERO);
        }

        @Override
        public void tick() {
            if (++ticks >= 100) {
                Vec3 toward = launch.subtract(mount.position()).multiply(1, 0, 1);
                Vec3 desired = toward.lengthSqr() < 0.4 ? new Vec3(0, -0.18, 0)
                        : toward.normalize().scale(0.24).add(0, -0.12, 0);
                mount.setAutonomousFlightInput(room(mount, desired.multiply(4, 0, 4)) ? desired : new Vec3(0, -0.18, 0));
                return;
            }
            if (ticks > 14 && (ticks % 12 == 0 || mount.distanceToSqr(waypoint) < 1)) chooseWaypoint();
            Vec3 offset = waypoint.subtract(mount.position());
            Vec3 step = offset.normalize().scale(0.26);
            if (room(mount, step.scale(4))) {
                mount.getLookControl().setLookAt(waypoint.x, waypoint.y, waypoint.z);
                if (step.horizontalDistanceSqr() > 0.002) {
                    mount.setYRot(Mth.approachDegrees(mount.getYRot(),
                            (float) (Mth.atan2(-step.x, step.z) * Mth.RAD_TO_DEG), 10));
                }
                mount.setAutonomousFlightInput(step);
            } else {
                mount.setAutonomousFlightInput(Vec3.ZERO);
                chooseWaypoint();
            }
        }

        private void chooseWaypoint() {
            int range = endFlight ? 2 : 6;
            for (int attempt = 0; attempt < 5; attempt++) {
                Vec3 candidate = launch.add(mount.getRandom().nextInt(2 * range + 1) - range,
                        endFlight ? 2 : 2.5 + mount.getRandom().nextDouble() * 3,
                        mount.getRandom().nextInt(2 * range + 1) - range);
                if (room(mount, candidate.subtract(mount.position()))) {
                    waypoint = candidate;
                    return;
                }
            }
        }
    }
}

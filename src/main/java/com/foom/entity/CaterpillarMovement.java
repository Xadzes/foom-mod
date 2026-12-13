package com.foom.entity;

import java.util.List;
import java.util.SortedSet;
import java.util.TreeSet;
import javax.annotation.Nullable;

import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

final class CaterpillarMovement {
    private static final double EPSILON = 1.0E-6;
    private static final double LAND_RISE_PER_TICK = 0.306;
    private static final double WATER_RISE_PER_TICK = 0.24;
    private static final double WATER_CLIMB_HEIGHT = 3.0;
    private final Caterpillar caterpillar;
    private Climb climb;

    private record Climb(double top, double maxRise, double speed, Vec3 direction) {}

    CaterpillarMovement(Caterpillar caterpillar) {
        this.caterpillar = caterpillar;
    }

    Vec3 riddenInput(Player rider) {
        float forward = rider.zza < 0.0F ? rider.zza * 0.35F : rider.zza;
        if (caterpillar.usesAquaticRiding()) return CaterpillarSwimming.input(rider, rider.xxa * 0.5F, forward);
        return new Vec3(rider.xxa * 0.5F, 0.0, forward).scale(caterpillar.abilities().preparingJump() ? 0.24 : 1);
    }

    float riddenSpeed(Player rider) {
        return (float) caterpillar.getAttributeValue(Attributes.MOVEMENT_SPEED)
                * (caterpillar.powered(CaterpillarElement.LIGHTNING) ? 1.65F : 1)
                * (caterpillar.staminaState().canSprint(rider) ? CaterpillarStats.sprintMultiplier(caterpillar.genome()) : 1);
    }

    Vec3 npcInput(@Nullable Vec3 waypoint) {
        if (waypoint == null) return Vec3.ZERO;
        Vec3 delta = waypoint.subtract(caterpillar.position());
        double distance = delta.horizontalDistance();
        if (distance < 0.18) return Vec3.ZERO;
        float yaw = (float) Math.toDegrees(Math.atan2(-delta.x, delta.z));
        caterpillar.setYRot(yaw);
        caterpillar.setYBodyRot(yaw);
        caterpillar.setYHeadRot(yaw);
        caterpillar.setSpeed((float) caterpillar.getAttributeValue(Attributes.MOVEMENT_SPEED) * 0.8F);
        return new Vec3(0, 0, Math.min(1.0, distance * 2.5));
    }

    Vec3 check(MoverType type, Vec3 requested) {
        AABB body = caterpillar.getBoundingBox();
        AABB rider = riderBox();
        Vec3 bodyMove = resolveBody(body, requested);
        Vec3 groundMove = resolveRider(body, rider, bodyMove);

        boolean inWater = caterpillar.isInWater() && !caterpillar.isInLava();
        if (type == MoverType.SELF && caterpillar.isControlledByLocalInstance() && (inWater || !caterpillar.isInLiquid())) {
            Vec3 horizontal = new Vec3(requested.x, 0, requested.z);
            if (climb != null && horizontal.normalize().dot(climb.direction()) < 0.7) {
                climb = null;
            }
            boolean diving = inWater && caterpillar.usesAquaticRiding() && requested.y < -0.04;
            if (diving) climb = null;
            if (climb == null && !diving && (inWater || caterpillar.onGround() && requested.y <= 0.0)
                    && groundMove.horizontalDistanceSqr() + EPSILON < requested.horizontalDistanceSqr()
                    && !hitsBarrier(body, horizontal)) {
                double maxRise = inWater ? WATER_CLIMB_HEIGHT : caterpillar.maxUpStep();
                startClimb(body, rider, groundMove, horizontal, maxRise, inWater ? WATER_RISE_PER_TICK : LAND_RISE_PER_TICK);
            }
            if (climb != null) {
                // A climb started from water can finish after the head leaves the water.
                double remaining = climb.top() - caterpillar.getY();
                if (remaining >= -EPSILON && remaining <= climb.maxRise() + EPSILON) {
                    double rise = Math.min(Math.max(remaining, 0.0), climb.speed());
                    boolean reachesTop = remaining <= climb.speed();
                    Vec3 stride = reachesTop ? horizontal.add(0, rise, 0) : new Vec3(0, rise, 0);
                    Vec3 next = resolve(body, rider, stride);
                    if (Math.abs(next.y - rise) < EPSILON
                            && (!reachesTop || next.horizontalDistanceSqr() > EPSILON)) {
                        if (reachesTop) {
                            climb = null;
                        }
                        return next;
                    }
                }
                climb = null;
            }
        } else if (type == MoverType.SELF) {
            climb = null;
        }

        // Vanilla applies the main collider and tracks its blocked axes. Only rider clearance can limit it further.
        return bodyMove.equals(groundMove) ? requested : keepGroundContact(requested, groundMove, body);
    }

    private Vec3 keepGroundContact(Vec3 requested, Vec3 allowed, AABB body) {
        if (requested.y < 0.0 && allowed.y == 0.0
                && resolveBody(body, new Vec3(allowed.x, requested.y, allowed.z)).y == 0.0) {
            return new Vec3(allowed.x, requested.y, allowed.z);
        }
        return allowed;
    }

    private boolean hitsBarrier(AABB body, Vec3 horizontal) {
        AABB swept = body.expandTowards(horizontal);
        VoxelShape corridor = Shapes.create(swept);
        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(swept.minX, swept.minY - 0.5, swept.minZ),
                BlockPos.containing(swept.maxX, swept.maxY, swept.maxZ))) {
            var state = caterpillar.level().getBlockState(pos);
            if ((state.is(BlockTags.FENCES) || state.is(BlockTags.WALLS) || state.is(BlockTags.FENCE_GATES))
                    && Shapes.joinIsNotEmpty(corridor,
                    state.getCollisionShape(caterpillar.level(), pos).move(pos.getX(), pos.getY(), pos.getZ()), BooleanOp.AND)) {
                return true;
            }
        }
        return false;
    }

    private void startClimb(AABB body, AABB rider, Vec3 flat, Vec3 horizontal, double maxRise, double speed) {
        SortedSet<Double> heights = new TreeSet<>();
        AABB ahead = body.expandTowards(horizontal.x, maxRise, horizontal.z);
        for (VoxelShape shape : caterpillar.level().getBlockCollisions(caterpillar, ahead)) {
            for (double surface : shape.getCoords(Direction.Axis.Y)) {
                double height = surface - body.minY;
                if (height > EPSILON && height <= maxRise + EPSILON) {
                    heights.add(height);
                }
            }
        }
        for (double height : heights) {
            Vec3 lifted = new Vec3(0, height, 0);
            if (Math.abs(resolve(body, rider, lifted).y - height) > EPSILON) {
                continue;
            }
            AABB raisedBody = body.move(lifted);
            AABB raisedRider = rider == null ? null : rider.move(lifted);
            Vec3 stride = resolve(raisedBody, raisedRider, horizontal);
            if (stride.horizontalDistanceSqr() <= flat.horizontalDistanceSqr() + EPSILON) {
                continue;
            }
            Vec3 down = new Vec3(0, -0.05, 0);
            if (resolve(raisedBody.move(stride), null, down).y > down.y + EPSILON) {
                climb = new Climb(body.minY + height, maxRise, speed, horizontal.normalize());
                return;
            }
        }
    }

    private AABB riderBox() {
        LivingEntity rider = caterpillar.getControllingPassenger();
        if (rider == null) {
            return null;
        }
        Vec3 seat = caterpillar.getPassengerRidingPosition(rider).subtract(rider.getVehicleAttachmentPoint(caterpillar));
        return rider.getDimensions(rider.getPose()).makeBoundingBox(seat);
    }

    boolean hasSpringClearance(double lift) {
        AABB body = caterpillar.getBoundingBox();
        AABB rider = riderBox();
        if (rider == null) return false;
        var bodySweep = body.expandTowards(0, lift, 0).deflate(0.001);
        var riderSweep = rider.expandTowards(0, lift, 0).deflate(0.001);
        var swept = bodySweep.minmax(riderSweep);
        return caterpillar.level().hasChunksAt(BlockPos.containing(swept.minX, swept.minY, swept.minZ),
                BlockPos.containing(swept.maxX, swept.maxY, swept.maxZ))
                && !caterpillar.level().getBlockCollisions(caterpillar, bodySweep).iterator().hasNext()
                && !caterpillar.level().getBlockCollisions(caterpillar.getControllingPassenger(), riderSweep).iterator().hasNext()
                && resolve(body, rider, new Vec3(0, lift, 0)).y >= lift - EPSILON;
    }

    boolean hasSpringSupport() {
        return caterpillar.onGround() || caterpillar.getDeltaMovement().y <= 0.05
                && resolveBody(caterpillar.getBoundingBox(), new Vec3(0, -0.025, 0)).y > -0.025;
    }

    private Vec3 resolve(AABB body, AABB rider, Vec3 requested) {
        return resolveRider(body, rider, resolveBody(body, requested));
    }

    private Vec3 resolveRider(AABB body, AABB rider, Vec3 bodyMove) {
        if (rider == null) {
            return bodyMove;
        }
        Vec3 riderMove = Entity.collideBoundingBox(caterpillar.getControllingPassenger(), bodyMove,
                rider, caterpillar.level(), List.of());
        if (bodyMove.equals(riderMove)) {
            return bodyMove;
        }
        // A shorter vertical move can change which obstacles the body reaches horizontally.
        return resolveBody(body, riderMove);
    }

    private Vec3 resolveBody(AABB body, Vec3 requested) {
        return Entity.collideBoundingBox(caterpillar, requested, body, caterpillar.level(),
                caterpillar.level().getEntityCollisions(caterpillar, body.expandTowards(requested)));
    }
}

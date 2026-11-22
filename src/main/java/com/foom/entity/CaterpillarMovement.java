package com.foom.entity;

import java.util.List;
import java.util.SortedSet;
import java.util.TreeSet;

import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

final class CaterpillarMovement {
    private static final double EPSILON = 1.0E-6;
    private static final double RISE_PER_TICK = 0.24;
    private static final double WATER_CLIMB_HEIGHT = 3.0;
    private final Caterpillar caterpillar;
    private Climb climb;

    private record Climb(double top, double maxRise, Vec3 stride) {}

    CaterpillarMovement(Caterpillar caterpillar) {
        this.caterpillar = caterpillar;
    }

    Vec3 check(MoverType type, Vec3 requested) {
        AABB body = caterpillar.getBoundingBox();
        AABB rider = riderBox();
        Vec3 bodyMove = resolveBody(body, requested);
        Vec3 groundMove = resolveRider(body, rider, bodyMove);

        boolean inWater = caterpillar.isInWater() && !caterpillar.isInLava();
        if (type == MoverType.SELF && caterpillar.isControlledByLocalInstance() && (inWater || !caterpillar.isInLiquid())) {
            if (climb == null && (inWater || caterpillar.onGround() && requested.y <= 0.0)
                    && groundMove.horizontalDistanceSqr() + EPSILON < requested.horizontalDistanceSqr()) {
                double maxRise = inWater ? WATER_CLIMB_HEIGHT : caterpillar.maxUpStep();
                startClimb(body, rider, groundMove, new Vec3(requested.x, 0, requested.z), maxRise);
            }
            if (climb != null) {
                // A climb started from water can finish after the head leaves the water.
                double remaining = climb.top() - caterpillar.getY();
                if (remaining >= -EPSILON && remaining <= climb.maxRise() + EPSILON) {
                    double rise = Math.min(Math.max(remaining, 0.0), RISE_PER_TICK);
                    boolean reachesTop = remaining <= RISE_PER_TICK;
                    Vec3 stride = reachesTop ? climb.stride().add(0, rise, 0) : new Vec3(0, rise, 0);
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

    private void startClimb(AABB body, AABB rider, Vec3 flat, Vec3 horizontal, double maxRise) {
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
                climb = new Climb(body.minY + height, maxRise, stride);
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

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
    private final Caterpillar caterpillar;
    private double climbHeight = Double.NaN;
    private Vec3 climbDirection = Vec3.ZERO;

    CaterpillarMovement(Caterpillar caterpillar) {
        this.caterpillar = caterpillar;
    }

    Vec3 check(MoverType type, Vec3 requested) {
        AABB body = caterpillar.getBoundingBox();
        AABB rider = riderBox();
        Vec3 bodyMove = resolveBody(body, requested);
        Vec3 groundMove = resolveRider(body, rider, bodyMove);

        if (type == MoverType.SELF && caterpillar.isControlledByLocalInstance() && !caterpillar.isInLiquid()) {
            if (Double.isNaN(climbHeight) && caterpillar.onGround()
                    && requested.y <= 0.0 && groundMove.horizontalDistanceSqr() + EPSILON < requested.horizontalDistanceSqr()) {
                startClimb(body, rider, groundMove, new Vec3(requested.x, 0, requested.z));
            }
            if (!Double.isNaN(climbHeight)) {
                double remaining = climbHeight - caterpillar.getY();
                if (remaining >= -EPSILON && remaining <= caterpillar.maxUpStep() + EPSILON) {
                    double rise = Math.min(Math.max(remaining, 0.0), RISE_PER_TICK);
                    boolean reachesTop = remaining <= RISE_PER_TICK;
                    Vec3 stride = reachesTop ? climbDirection.add(0, rise, 0) : new Vec3(0, rise, 0);
                    Vec3 next = resolve(body, rider, stride);
                    if (Math.abs(next.y - rise) < EPSILON
                            && (!reachesTop || next.horizontalDistanceSqr() > EPSILON)
                            && caterpillar.bodyCanFollow(caterpillar.position().add(next))) {
                        if (reachesTop) {
                            climbHeight = Double.NaN;
                        }
                        return next;
                    }
                }
                climbHeight = Double.NaN;
            }
        } else if (type == MoverType.SELF) {
            climbHeight = Double.NaN;
        }

        if (caterpillar.bodyCanFollow(caterpillar.position().add(groundMove))) {
            // Preserve vanilla's blocked-axis and grounding bookkeeping when its result is valid.
            return bodyMove.equals(groundMove) ? requested : keepGroundContact(requested, groundMove, body);
        }
        double safe = 0.0;
        double blocked = 1.0;
        for (int retry = 0; retry < 5; retry++) {
            double fraction = (safe + blocked) * 0.5;
            if (caterpillar.bodyCanFollow(caterpillar.position().add(groundMove.scale(fraction)))) {
                safe = fraction;
            } else {
                blocked = fraction;
            }
        }
        return keepGroundContact(requested, groundMove.scale(safe), body);
    }

    private Vec3 keepGroundContact(Vec3 requested, Vec3 allowed, AABB body) {
        if (requested.y < 0.0 && allowed.y == 0.0
                && resolveBody(body, new Vec3(allowed.x, requested.y, allowed.z)).y == 0.0) {
            return new Vec3(allowed.x, requested.y, allowed.z);
        }
        return allowed;
    }

    private void startClimb(AABB body, AABB rider, Vec3 flat, Vec3 horizontal) {
        double maxRise = caterpillar.maxUpStep();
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
                climbHeight = body.minY + height;
                climbDirection = stride;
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

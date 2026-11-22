package com.foom.entity;

import java.util.List;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class CaterpillarNavigation extends GroundPathNavigation {
    private static final float WAYPOINT_TOLERANCE = 0.4F;

    CaterpillarNavigation(Caterpillar caterpillar, Level level) {
        super(caterpillar, level);
    }

    @Override
    protected void followThePath() {
        Vec3 waypoint = path.getNextEntityPos(mob);
        Vec3 remaining = waypoint.subtract(mob.position());
        maxDistanceToWaypoint = WAYPOINT_TOLERANCE;
        if (Math.abs(remaining.x) <= maxDistanceToWaypoint && Math.abs(remaining.z) <= maxDistanceToWaypoint
                && Math.abs(remaining.y) < 0.26 && canAdvance(waypoint)) {
            path.advance();
        }
        doStuckDetection(getTempMobPos());
    }

    private boolean canAdvance(Vec3 waypoint) {
        int nextIndex = path.getNextNodeIndex() + 1;
        if (nextIndex >= path.getNodeCount()) {
            return true;
        }
        Vec3 next = path.getEntityPosAtNode(mob, nextIndex);
        if (next.y != waypoint.y) {
            return true;
        }

        // Test the width of the actual turn. A ray through the center of the mob misses obstructing corners.
        Vec3 delta = new Vec3(next.x - mob.getX(), 0, next.z - mob.getZ());
        int slices = Math.max(1, (int) Math.ceil(delta.horizontalDistance() / 0.25));
        Vec3 stride = delta.scale(1.0 / slices);
        AABB box = mob.getBoundingBox();
        for (int slice = 0; slice < slices; slice++) {
            Vec3 allowed = Entity.collideBoundingBox(mob, stride, box, level, List.of());
            if (allowed.distanceToSqr(stride) > 1.0E-10) {
                return false;
            }
            box = box.move(stride);
        }
        return true;
    }
}

package com.foom.entity;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;
import java.util.function.DoubleSupplier;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

final class CaterpillarTrail {
    private static final double SAMPLE_DISTANCE = 0.04;
    static final double TRAIL_LENGTH = Caterpillar.segmentDistance(Caterpillar.MAX_BODY_SEGMENTS - 1) + 0.5;

    private final Deque<Vec3> samples = new ArrayDeque<>();
    private final Vec3[] previous = new Vec3[Caterpillar.MAX_BODY_SEGMENTS];
    private final Vec3[] current = new Vec3[Caterpillar.MAX_BODY_SEGMENTS];
    private Vec3 lastHead;

    boolean isInitialized() {
        return lastHead != null;
    }

    void update(Vec3 head, float yaw, DoubleSupplier initialClearance) {
        if (lastHead == null || lastHead.distanceToSqr(head) > 9.0) {
            double clearance = initialClearance.getAsDouble();
            samples.clear();
            samples.addLast(head);
            samples.addLast(head.add(behind(yaw, clearance)));
            for (int segment = 0; segment < current.length; segment++) {
                double distance = Math.min(clearance, Caterpillar.segmentDistance(segment));
                current[segment] = head.add(behind(yaw, distance));
                previous[segment] = current[segment];
            }
        } else {
            if (head.distanceToSqr(samples.getFirst()) >= SAMPLE_DISTANCE * SAMPLE_DISTANCE) {
                samples.addFirst(head);
                trimTrail();
            }
            for (int segment = 0; segment < current.length; segment++) {
                previous[segment] = current[segment];
                current[segment] = sample(head, Caterpillar.segmentDistance(segment));
            }
        }
        lastHead = head;
    }

    Vec3 getPosition(int segment, float partialTick) {
        return previous[segment].lerp(current[segment], partialTick);
    }

    static Vec3 behind(float yaw, double distance) {
        float radians = yaw * Mth.DEG_TO_RAD;
        return new Vec3(Mth.sin(radians) * distance, 0, -Mth.cos(radians) * distance);
    }

    private Vec3 sample(Vec3 head, double distance) {
        Vec3 newer = head;
        for (Vec3 older : samples) {
            double length = newer.distanceTo(older);
            if (distance <= length) {
                return newer.lerp(older, distance / length);
            }
            distance -= length;
            newer = older;
        }
        return newer;
    }

    private void trimTrail() {
        Iterator<Vec3> iterator = samples.iterator();
        Vec3 newer = iterator.next();
        double length = 0;
        while (iterator.hasNext()) {
            Vec3 older = iterator.next();
            if (length >= TRAIL_LENGTH) {
                iterator.remove();
            } else {
                length += newer.distanceTo(older);
                newer = older;
            }
        }
    }
}

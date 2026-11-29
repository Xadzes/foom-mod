package com.foom.entity;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;
import java.util.function.DoubleSupplier;
import java.util.function.IntToDoubleFunction;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

final class CaterpillarTrail {
    private static final double SAMPLE_DISTANCE = 0.04;
    private final Deque<Vec3> samples = new ArrayDeque<>();
    private final IntToDoubleFunction segmentSpacing;
    private final Vec3[] previous;
    private final Vec3[] current;
    private Vec3 lastHead;

    CaterpillarTrail(int capacity, IntToDoubleFunction segmentSpacing) {
        this.segmentSpacing = segmentSpacing;
        previous = new Vec3[capacity];
        current = new Vec3[capacity];
    }

    double length(int segmentCount) {
        return segmentSpacing.applyAsDouble(segmentCount - 1) + 0.5;
    }

    void reset() { lastHead = null; }

    boolean isInitialized() {
        return lastHead != null;
    }

    void update(Vec3 head, float yaw, int segmentCount, DoubleSupplier initialClearance) {
        if (lastHead == null || lastHead.distanceToSqr(head) > 9.0) {
            double clearance = initialClearance.getAsDouble();
            samples.clear();
            samples.addLast(head);
            samples.addLast(head.add(behind(yaw, clearance)));
            for (int segment = 0; segment < current.length; segment++) {
                double distance = Math.min(clearance, segmentSpacing.applyAsDouble(segment));
                current[segment] = head.add(behind(yaw, distance));
                previous[segment] = current[segment];
            }
        } else {
            if (head.distanceToSqr(samples.getFirst()) >= SAMPLE_DISTANCE * SAMPLE_DISTANCE) {
                samples.addFirst(head);
                trimTrail(segmentCount);
            }
            for (int segment = 0; segment < current.length; segment++) {
                previous[segment] = current[segment];
                current[segment] = sample(head, segmentSpacing.applyAsDouble(segment));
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
            if (length > 0 && distance <= length) {
                return newer.lerp(older, distance / length);
            }
            distance -= length;
            newer = older;
        }
        return newer;
    }

    private void trimTrail(int segmentCount) {
        Iterator<Vec3> iterator = samples.iterator();
        Vec3 newer = iterator.next();
        double length = 0;
        while (iterator.hasNext()) {
            Vec3 older = iterator.next();
            if (length >= length(segmentCount)) {
                iterator.remove();
            } else {
                length += newer.distanceTo(older);
                newer = older;
            }
        }
    }
}

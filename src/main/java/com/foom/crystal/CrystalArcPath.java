package com.foom.crystal;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class CrystalArcPath {
    public static final double STEM_LENGTH = 10;
    private final Vec3 from;
    private final Vec3 to;
    private final double distance;
    private final double height;
    private final double stemFraction;

    public CrystalArcPath(Vec3 from, Vec3 to) {
        this.from = from;
        this.to = to;
        distance = from.distanceTo(to);
        height = Math.max(Mth.clamp(distance * 0.22, 12, 88), Math.abs(to.y - from.y) * 0.26);
        stemFraction = STEM_LENGTH / (distance + 2 * height + 2 * STEM_LENGTH);
    }

    public double distance() { return distance; }
    public double height() { return height; }
    public Vec3 startOfCurve() { return from.add(0, STEM_LENGTH, 0); }
    public Vec3 endOfCurve() { return to.add(0, STEM_LENGTH, 0); }

    public Vec3 curve(double t) {
        double horizontal = t * t * (3 - 2 * t);
        return new Vec3(Mth.lerp(horizontal, from.x, to.x),
                Mth.lerp(t, from.y, to.y) + STEM_LENGTH + 4 * height * t * (1 - t),
                Mth.lerp(horizontal, from.z, to.z));
    }

    public Vec3 tangent(double t) {
        double horizontal = 6 * t * (1 - t);
        return new Vec3((to.x - from.x) * horizontal, to.y - from.y + 4 * height * (1 - 2 * t),
                (to.z - from.z) * horizontal);
    }

    public Vec3 point(double fraction) {
        if (fraction <= stemFraction) return from.lerp(startOfCurve(), fraction / stemFraction);
        if (fraction >= 1 - stemFraction) return to.lerp(endOfCurve(), (1 - fraction) / stemFraction);
        return curve((fraction - stemFraction) / (1 - 2 * stemFraction));
    }

    public AABB curveBounds() {
        double peak = 0.5 + (to.y - from.y) / (8 * height);
        return new AABB(startOfCurve(), endOfCurve()).minmax(new AABB(curve(peak), curve(peak))).inflate(1.0);
    }
}

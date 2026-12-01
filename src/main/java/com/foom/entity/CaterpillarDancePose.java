package com.foom.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** The same joint geometry is sampled for multipart hitboxes, equipment and rendering. */
public record CaterpillarDancePose(DanceKind kind, long start, int duration, int leadIn,
                                  float speed, float phase, float yaw) {
    static final int LISTEN_TICKS = 14;
    private static final int BLEND_TICKS = 20;
    public static final CaterpillarDancePose NONE = new CaterpillarDancePose(DanceKind.NONE, 0, 0, 0, 1, 0, 0);

    static CaterpillarDancePose read(CompoundTag tag) {
        var kind = DanceKind.fromId(tag.getByte("Kind"));
        return kind == DanceKind.NONE ? NONE : new CaterpillarDancePose(kind, tag.getLong("Start"),
                tag.getInt("Duration"), tag.getInt("LeadIn"), tag.getFloat("Speed"), tag.getFloat("Phase"), tag.getFloat("Yaw"));
    }

    CompoundTag write() {
        var tag = new CompoundTag();
        if (kind != DanceKind.NONE) {
            tag.putByte("Kind", (byte) kind.ordinal());
            tag.putLong("Start", start);
            tag.putInt("Duration", duration);
            tag.putInt("LeadIn", leadIn);
            tag.putFloat("Speed", speed);
            tag.putFloat("Phase", phase);
            tag.putFloat("Yaw", yaw);
        }
        return tag;
    }

    float age(Caterpillar foom, float partial) {
        return foom.level().getGameTime() - start + partial;
    }

    public float amount(Caterpillar foom, float partial) {
        if (kind == DanceKind.NONE) return 0;
        float age = age(foom, partial);
        float t = Mth.clamp(Math.min(age - leadIn, duration - age) / BLEND_TICKS, 0, 1);
        return t*t*(3-2*t);
    }

    float beat(float age, float period) {
        return (age - leadIn) * speed * Mth.TWO_PI / period + phase;
    }

    boolean articulated() {
        return kind == DanceKind.DISCO || kind == DanceKind.THE_WORM;
    }

    public float headPitch(Caterpillar foom, float partial) {
        float age = age(foom,partial);
        return switch (kind) {
            case DISCO -> 0.15F * Mth.sin(beat(age,32)) * amount(foom,partial);
            case THE_WORM -> -0.16F * Mth.sin(beat(age,28)+0.8F) * amount(foom,partial);
            case CONGA -> 0.11F * Mth.sin(beat(age,24)) * amount(foom,partial);
            default -> 0;
        };
    }

    float headLift(Caterpillar foom, float partial) {
        return kind == DanceKind.THE_WORM ? lift(foom,0,partial) : 0;
    }

    double jointSpacingScale(int joint, float strength) {
        // The upright shells are shallower along the spine, especially beneath the horizontal head.
        return kind == DanceKind.DISCO ? 1.0 - strength * (joint == 0 ? 0.32 : 0.18) : 1.0;
    }

    private float lift(Caterpillar foom, int joint, float partial) {
        return 0.65F * Math.min(1F, foom.bodyScale()) * amount(foom,partial)
                * Math.max(0, Mth.sin(beat(age(foom,partial),28) - joint * Mth.PI / 3));
    }

    Vec3[] joints(Caterpillar foom, float partial) {
        var result = new Vec3[foom.getSegmentCount()];
        Vec3 forward = Vec3.directionFromRotation(0,yaw);
        Vec3 side = Vec3.directionFromRotation(0,yaw-90);
        float strength = amount(foom,partial);
        float time = age(foom,partial);
        Vec3 offset = Vec3.ZERO;
        double previous = 0;
        for (int i = 0; i < result.length; i++) {
            double fullSpacing = foom.segmentSpacing(i);
            double spacing = (fullSpacing - previous) * jointSpacingScale(i, strength);
            previous = fullSpacing;
            if (kind == DanceKind.DISCO) {
                double tilt = strength * (1.47 + 0.065 * Mth.sin(beat(time,44)-i*0.6F));
                double sway = strength * (0.13 * Mth.sin(beat(time,39)-i*1.08F));
                double planar = spacing * Math.sqrt(1-sway*sway);
                offset = offset.add(forward.scale(-planar*Math.cos(tilt))).add(side.scale(spacing*sway))
                        .add(0,-planar*Math.sin(tilt),0);
            } else {
                double vertical = Mth.clamp(lift(foom,i+1,partial)-lift(foom,i,partial), -spacing*0.82, spacing*0.82);
                offset = offset.add(forward.scale(-Math.sqrt(spacing*spacing-vertical*vertical))).add(0,vertical,0);
            }
            result[i] = offset;
        }
        return result;
    }
}

package com.foom.entity;

import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Owns multipart identity, trail sampling and body geometry queries. */
final class CaterpillarBody {
    private static final float[] SEGMENT_SCALES = {0.96F, 0.84F, 0.80F, 0.77F, 0.74F, 0.72F};
    private static final double[] SEGMENT_DISTANCES = {1.62, 3.24, 4.72, 6.15, 7.53, 8.88};

    private final Caterpillar mount;
    private final CaterpillarTrail trail;
    private final CaterpillarPart[] parts;
    private boolean dancing;

    CaterpillarBody(Caterpillar mount) {
        this.mount = mount;
        int capacity = mount.bodyCapacity();
        trail = new CaterpillarTrail(capacity, mount::segmentSpacing);
        parts = new CaterpillarPart[capacity];
        for (int segment = 0; segment < parts.length; segment++) {
            parts[segment] = new CaterpillarPart(mount, segment);
        }
    }

    static float segmentScale(int segment) {
        return SEGMENT_SCALES[segment];
    }

    static double segmentDistance(int segment) {
        return SEGMENT_DISTANCES[segment];
    }

    CaterpillarPart[] parts() {
        return parts;
    }

    void setPartIds(int parentId) {
        for (int segment = 0; segment < parts.length; segment++) {
            parts[segment].setId(parentId + segment + 1);
        }
    }

    void refreshDimensions() {
        for (var part : parts) part.refreshDimensions();
        resetTrail();
    }

    static Vec3 coil(Caterpillar mount,int index,float amount) {
        Vec3 point=mount.position();
        float sign=(mount.getUUID().hashCode()&1)==0?1:-1;
        double previous=0;
        for(int i=0;i<=index;i++) {
            double distance=mount.segmentSpacing(i);
            float turn=sign*amount*360F*i/(mount.getSegmentCount()+1);
            point=point.add(CaterpillarTrail.behind(mount.yBodyRot+turn,distance-previous));
            previous=distance;
        }
        return point;
    }

    void tick() {
        var dance = mount.dancePose();
        if (mount.habit()==CaterpillarHabits.Action.CURL && !dance.articulated()) {
            float amount=FoomGesture.curl(mount.habitAge(0));
            for(int i=0;i<parts.length;i++){
                var target=i<mount.getSegmentCount()?coil(mount,i,amount):mount.position();
                parts[i].follow(parts[i].position(),target);
            }
            dancing=true;
            return;
        }
        if (dance.articulated()) {
            var joints = dance.joints(mount,0);
            for (int segment = 0; segment < parts.length; segment++) {
                Vec3 next = segment < joints.length ? mount.position().add(joints[segment]) : mount.position();
                parts[segment].follow(parts[segment].position(),next);
            }
            dancing = true;
            return;
        }
        if (dancing) trail.reset();
        dancing = false;
        trail.update(mount.position(), mount.yBodyRot, mount.getSegmentCount(), this::initialTailClearance);
        syncTrailParts();
    }

    void initializeSpawnPose() {
        trail.update(mount.position(), mount.yBodyRot, mount.getSegmentCount(), () -> trail.length(mount.getSegmentCount()));
        syncTrailParts();
    }

    private void syncTrailParts() {
        for (int segment = 0; segment < parts.length; segment++) {
            parts[segment].follow(trail.getPosition(segment, 0.0F), trail.getPosition(segment, 1.0F));
        }
    }

    private double initialTailClearance() {
        double length = trail.length(mount.getSegmentCount());
        Vec3 back = CaterpillarTrail.behind(mount.yBodyRot, length);
        Vec3 allowed = Entity.collideBoundingBox(mount, back, mount.getBoundingBox(), mount.level(), List.of());
        double xFraction = Math.abs(back.x) < 1.0E-6 ? 1.0 : allowed.x / back.x;
        double zFraction = Math.abs(back.z) < 1.0E-6 ? 1.0 : allowed.z / back.z;
        return length * Mth.clamp(Math.min(xFraction, zFraction), 0.0, 1.0);
    }

    AABB segmentBounds(int segment) {
        return parts[segment].getBoundingBox();
    }

    boolean clears(AABB landingBox) {
        if (landingBox.intersects(mount.getBoundingBox())) {
            return false;
        }
        for (int segment = 0; segment < mount.getSegmentCount(); segment++) {
            if (landingBox.intersects(segmentBounds(segment))) {
                return false;
            }
        }
        return true;
    }

    double trailingExtent() {
        double tail = mount.genome().supports(CaterpillarAbility.SPRING_LEGS) ? 0.8 * mount.bodyScale() : 0;
        return mount.segmentSpacing(mount.getSegmentCount() - 1) + tail;
    }

    Vec3 segmentPosition(int segment, float partialTick) {
        if (dancing) {
            var part = parts[segment];
            return new Vec3(Mth.lerp(partialTick,part.xOld,part.getX()),
                    Mth.lerp(partialTick,part.yOld,part.getY()),Mth.lerp(partialTick,part.zOld,part.getZ()));
        }
        if (trail.isInitialized()) {
            return trail.getPosition(segment, partialTick);
        }
        float yaw = Mth.rotLerp(partialTick, mount.yBodyRotO, mount.yBodyRot);
        return mount.getPosition(partialTick).add(CaterpillarTrail.behind(yaw, mount.segmentSpacing(segment)));
    }

    void resetTrail() {
        trail.reset();
    }
}

package com.foom.entity;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** Articulated segment frame shared by the renderer and mounted equipment. */
public record CaterpillarSegmentPose(Vec3 origin, float yaw, Vec3 offset, Vec3 pivot,
                                    float pitch, float roll, float width, float height, float length) {
    public static CaterpillarSegmentPose sample(Caterpillar mount, int segment, float partialTick,
                                                Vec3 modelPivot, CaterpillarMotion motion) {
        Vec3 ahead = segment == 0 ? mount.getPosition(partialTick) : mount.getSegmentPosition(segment - 1, partialTick);
        Vec3 position = mount.getSegmentPosition(segment, partialTick);
        Vec3 behind = segment + 1 < mount.getSegmentCount() ? mount.getSegmentPosition(segment + 1, partialTick) : position;
        Vec3 front = ahead.subtract(position);
        boolean guardian = mount instanceof BoneGuardianFoom;
        Vec3 tangent = guardian ? front : front.normalize().add(position.subtract(behind).normalize());
        Vec3 facing = tangent.horizontalDistanceSqr() < 0.01 ? front : tangent;
        float yaw = facing.horizontalDistanceSqr() < 0.0001
                ? -Mth.rotLerp(partialTick, mount.yBodyRotO, mount.yBodyRot) * Mth.DEG_TO_RAD
                : (float) Mth.atan2(facing.x, facing.z);
        float height = Caterpillar.MODEL_SCALE * mount.segmentSize(segment);
        float width = height * mount.genome().body().width;
        float length = height * mount.genome().body().length;
        float petRoll = segment == 0 ? 0.024F * motion.pettingWave() : 0;
        var dance = mount.dancePose();
        if (dance.articulated()) {
            float pitch = (float)-Mth.atan2(facing.y,facing.horizontalDistance());
            return new CaterpillarSegmentPose(position,yaw,Vec3.ZERO,Vec3.ZERO,pitch,0,width,height,length);
        }
        if (guardian) {
            return new CaterpillarSegmentPose(position, yaw, Vec3.ZERO, Vec3.ZERO, 0,
                    motion.petting() > 0 ? petRoll : 0, width, height, length);
        }
        float age = mount.tickCount + partialTick;
        float walking = Mth.clamp(mount.walkAnimation.speed(partialTick) * 2, 0, 1);
        float sway = 0.035F * walking * Mth.sin(motion.gaitPhase(segment));
        float breath = Mth.sin(age * 0.16F - segment * 0.45F) * 0.018F
                + motion.pant() * 0.045F * Mth.sin(age * 0.51F - segment * 0.45F);
        float rise = (mount.genome().sprinter() ? 0.07F : 0) + motion.run() * 0.052F;
        float ripple = motion.springLand() * 0.055F
                * Mth.sin(mount.abilityAge(CaterpillarAbilities.LAND_PULSE, partialTick) * 0.8F - segment);
        float stride = (motion.springCompress() - motion.springRelease() * 0.35F) * Math.min(3, segment + 1) * 0.035F;
        Vec3 offset = new Vec3(sway * (1 - motion.swim() * 0.65F) + motion.stroke() * 0.075F,
                rise + ripple - motion.squat() * 0.6 + breath
                        + motion.gesturePose().lift() * (segment==0?.58:segment==1?.18:0), stride);
        float pitch = Mth.clamp((float) -Mth.atan2(facing.y, facing.horizontalDistance()), -0.28F, 0.28F)
                + motion.pitch() * 0.48F / (1 + segment * 0.55F);
        float roll = motion.stroke() * 0.09F + motion.roll() / (2 + segment) + petRoll;
        return new CaterpillarSegmentPose(position, yaw, offset, modelPivot.multiply(width, height, length),
                pitch, roll, width, height, length);
    }

    public Matrix4f localToOrigin() {
        return new Matrix4f().rotateY(yaw).translate((float) offset.x, (float) offset.y, (float) offset.z)
                .translate((float) pivot.x, (float) pivot.y, (float) pivot.z).rotateX(pitch).rotateZ(roll)
                .translate((float) -pivot.x, (float) -pivot.y, (float) -pivot.z).scale(width, height, length);
    }
}

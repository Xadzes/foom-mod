package com.foom.client;

import com.foom.Foom;
import com.foom.entity.CaterpillarGenome;
import com.foom.entity.CaterpillarElement;
import com.foom.entity.CaterpillarAbility;
import com.foom.entity.CaterpillarMotion;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.logging.LogUtils;
import com.mojang.math.Axis;
import net.minecraft.util.Mth;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Client anatomy fitted to the same interpolated frames used by the segment renderer. */
record PolygonAnatomy(PolygonModel head, PolygonFace face, PolygonModel segment, PolygonModel joint, PolygonModel tail,
                      BodyModule middle, BodyModule rear, PolygonMarkings markings, CaterpillarElement element) {
    private static final float UNIT = 1F / 16F;
    private static final float NECK_Y = 9.25F * UNIT;
    private static final float NECK_Z = -5.75F * UNIT;
    private static final float BODY_SOCKET_Y = PolygonSocket.JOINT_FRONT.y * UNIT;
    private static final float JOINT_REACH = PolygonSocket.JOINT_FRONT.z * UNIT;

    record BodyModule(PolygonModel mesh, PolygonMarkings markings) {
        BodyModule(PolygonModel mesh) { this(mesh, new PolygonMarkings(mesh)); }
    }

    static PolygonAnatomy load(ResourceManager resources) {
        return load(resources, CaterpillarElement.NEUTRAL);
    }

    static PolygonAnatomy load(ResourceManager resources, CaterpillarElement element) {
        String prefix = element == CaterpillarElement.NEUTRAL ? "base_" : element.name().toLowerCase(java.util.Locale.ROOT) + "_";
        try {
            PolygonPalette.validate(resources);
            PolygonPalette.validate(resources, element);
            var head = load(resources, prefix + "head");
            var segment = load(resources, prefix + "segment");
            return new PolygonAnatomy(head, new PolygonFace(head, element != CaterpillarElement.NEUTRAL), segment, load(resources, prefix + "joint"),
                    load(resources, prefix + "tail"), new BodyModule(load(resources, prefix + "segment_middle")),
                    new BodyModule(load(resources, prefix + "segment_rear")), new PolygonMarkings(segment), element);
        } catch (RuntimeException error) {
            LogUtils.getLogger().warn("Cannot load {} polygon anatomy", element, error);
            return null;
        }
    }

    private static PolygonModel load(ResourceManager resources, String part) {
        return PolygonModel.load(resources, ResourceLocation.fromNamespaceAndPath(Foom.MOD_ID,
                "anatomy/polygon/foom_" + part + ".json"));
    }

    static Matrix4f headFrame(float neckYaw, float headYaw, float dancePitch, float sway, float handLean,
                              float scale, float width, float seated, CaterpillarMotion motion) {
        return new Matrix4f().rotateY(neckYaw * Mth.DEG_TO_RAD)
                .translate(sway * Mth.sin(motion.gaitPhase(-1)), -motion.squat() * seated + motion.gesturePose().lift()*scale*.5F,
                        motion.gesturePose().lean()*scale*.5F)
                .translate(0, NECK_Y * scale, NECK_Z * scale)
                .rotateY((headYaw - neckYaw) * Mth.DEG_TO_RAD + motion.actionYaw())
                .rotateX(dancePitch + motion.pitch() * seated)
                .rotateZ(motion.roll() * seated)
                .rotateX(0.23F * motion.petting())
                .rotateZ(handLean * motion.petting())
                .translate(0, -NECK_Y * scale, -NECK_Z * scale)
                .scale(scale * width, scale, scale);
    }

    void renderJoint(PoseStack poses, StudioRender studio, int light, int overlay,
                     Matrix4f front, Matrix4f rear, boolean neck, PolygonPalette palette) {
        var frame = jointFrame(front, rear, neck);
        if (frame == null) return;
        poses.pushPose();
        poses.mulPose(frame);
        palette.render(joint, poses, studio, light, overlay, PolygonModel.REST, false);
        poses.popPose();
    }

    static Matrix4f jointFrame(Matrix4f front, Matrix4f rear, boolean neck) {
        // The 12.8-unit shell ends at ±6.4. The connector reaches past the chamfer into its full section.
        var a = front.transformPosition(0, neck ? NECK_Y : BODY_SOCKET_Y,
                neck ? -5.9F * UNIT : -JOINT_REACH, new Vector3f());
        var b = rear.transformPosition(0, BODY_SOCKET_Y, JOINT_REACH, new Vector3f());
        var forward = new Vector3f(a).sub(b);
        float distance = forward.length();
        if (distance < 0.015F) return null;
        forward.div(distance);
        var widthAxis = rear.transformDirection(1, 0, 0, new Vector3f());
        var upAxis = rear.transformDirection(0, 1, 0, new Vector3f());
        float width = Math.min(widthAxis.length(), front.transformDirection(1, 0, 0, new Vector3f()).length());
        float height = Math.min(upAxis.length(), front.transformDirection(0, 1, 0, new Vector3f()).length());
        var right = front.transformDirection(0, 1, 0, new Vector3f()).add(upAxis).cross(forward);
        if (right.lengthSquared() < 1e-5F) {
            right.set(widthAxis).fma(-widthAxis.dot(forward), forward);
            if (right.lengthSquared() < 1e-5F) right.set(upAxis).cross(forward);
        }
        right.normalize();
        var up = new Vector3f(forward).cross(right);
        // Keep the exposed connector inside the silhouette of the shell end caps on a straight trail.
        right.mul(width * 0.87F);
        up.mul(height * 0.68F);
        forward.mul(distance / (3 * UNIT));
        var middle = a.lerp(b, 0.5F);
        return new Matrix4f(right.x, right.y, right.z, 0, up.x, up.y, up.z, 0,
                forward.x, forward.y, forward.z, 0, middle.x, middle.y, middle.z, 1);
    }

    PolygonModel segment(int index, int count) {
        if (index == 0) return segment;
        return (index == count - 1 ? rear : middle).mesh();
    }

    PolygonMarkings markings(int index, int count) {
        if (index == 0) return markings;
        return (index == count - 1 ? rear : middle).markings();
    }

    void renderSegment(PoseStack poses, StudioRender studio, int light, int overlay, int index, int count,
                       CaterpillarMotion motion, CaterpillarGenome genome, PolygonPalette palette) {
        boolean last = index == count - 1;
        var gait = legMotion(index, motion);
        boolean replacement = PolygonFoomParts.replacesLegs(genome, index);
        PolygonModel.Motion legs = (channel, part) -> {
            if (replacement && element == CaterpillarElement.NEUTRAL) return false;
            if (genome.sprinter()) {
                // Innate pads keep their original UVs, gait and floating motion.
                if (!MutationParts.innatePads(element)) return false;
                part.scale(1.05F, 1.08F, 1.24F);
            }
            float side = channel.equals("leg_left") ? 1 : -1;
            if (replacement && !genome.sprinter()) {
                part.translate(side * 0.035F, 0.015F, -0.07F);
                part.scale(0.82F, 0.82F, 0.82F);
            }
            if (element == CaterpillarElement.ETHER) {
                part.translate(0, 0.028F * Mth.sin(palette.age() * 0.14F + index + side), motion.stroke() * 0.07F);
                if (index!=0 || motion.gesturePose()==com.foom.entity.FoomGesture.STILL) return true;
            }
            return gait.apply(channel, part);
        };
        palette.render(segment(index, count), poses, studio, light, overlay, legs, last);
        if (last && (element != CaterpillarElement.NEUTRAL || !genome.supports(CaterpillarAbility.SPRING_LEGS))) {
            poses.pushPose();
            PolygonSocket.TAIL.translate(poses, 1);
            // Keep the elemental fluke, vents or veil as the dorsal shield of the spring.
            if (genome.supports(CaterpillarAbility.SPRING_LEGS)) poses.scale(.79F, .76F, .78F);
            palette.render(tail, poses, studio, light, overlay, (channel, part) -> {
                float phase = motion.gaitPhase(index + 1);
                float stride = motion.footfall() * (1 - motion.rest());
                part.mulPose(Axis.YP.rotation(Mth.sin(phase) * stride * 0.14F
                        + motion.stroke() * 0.20F + motion.roll() * 0.32F));
                part.mulPose(Axis.XP.rotation(Mth.cos(phase) * stride * 0.06F - motion.rest() * 0.19F
                        - motion.springLand() * 0.12F));
                return true;
            }, true);
            poses.popPose();
        }
    }

    static PolygonModel.Motion legMotion(int index, CaterpillarMotion motion) {
        return (channel, part) -> {
            boolean left = channel.equals("leg_left");
            if (left || channel.equals("leg_right")) {
                if (index==0) {
                    var gesture=motion.gesturePose();
                    float cover=gesture.cover();
                    float paw=gesture.paws()+(left?1:-1)*gesture.alternate();
                    if (cover!=0 || paw!=0) {
                        part.translate(0,cover*.12F+paw*.13F,cover*.16F);
                        part.scale(1,1,1+cover*.61F);
                        part.mulPose(Axis.XP.rotation(-2.04F*cover-1.6F*paw));
                    }
                }
                float phase = motion.gaitPhase(index) + (left ? 0 : Mth.PI);
                float stroke = Mth.sin(phase) * motion.footfall() * (1 - motion.rest());
                float tuck = motion.rest() + motion.springCompress() * 0.55F + motion.springAir() * 0.7F;
                float side = left ? 1 : -1;
                part.mulPose(Axis.YP.rotation(side * stroke * 0.15F));
                part.mulPose(Axis.XP.rotation(stroke * (0.17F + motion.run() * 0.10F)));
                part.mulPose(Axis.ZP.rotation(side
                        * (Math.max(0, stroke) * 0.21F + tuck * 0.30F + motion.stroke() * 0.17F)));
            }
            return true;
        };
    }
}

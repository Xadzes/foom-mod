package com.foom.client;

import com.foom.entity.Caterpillar;
import com.foom.entity.DanceKind;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

final class CaterpillarDanceAccessories {
    static final ResourceLocation FEDORA_TEXTURE = ResourceLocation.parse("foom:textures/entity/dance/fedora.png");
    static final ResourceLocation GLASSES_TEXTURE = ResourceLocation.parse("foom:textures/entity/dance/sunglasses.png");
    static final ResourceLocation CIGARETTE_TEXTURE = ResourceLocation.parse("foom:textures/entity/dance/cigarette.png");
    private static final int SMOKE_INTERVAL = 9;
    final ModelPart fedora;
    final ModelPart glasses;
    private final ModelPart cigaretteBody;
    private final ModelPart cigaretteEmber;
    private final Vec3 smokeTip;
    private final Map<Caterpillar, Long> lastSmokeTick = new WeakHashMap<>();

    CaterpillarDanceAccessories(ResourceManager resources) {
        fedora = LandGeometry.component(resources,"dance_fedora");
        glasses = LandGeometry.component(resources,"dance_sunglasses");
        var cigarette = LandGeometry.component(resources, "dance_cigarette");
        cigaretteBody = cigarette.getChild("body");
        cigaretteEmber = cigarette.getChild("ember");
        smokeTip = LandGeometry.anchor(cigarette, "smoke_tip");
    }

    void hat(PoseStack poses, ModelPart head, boolean guardian, VertexConsumer out, int light, int overlay) {
        var saddle = LandGeometry.anchor(head,"saddle_anchor");
        poses.pushPose();
        double brimHeight = guardian ? 14.35 / 16 : saddle.y - 1.55 / 16;
        poses.translate(0, brimHeight + 4.0 / 16, guardian ? 0.45 / 16 : 0.75 / 16);
        if (guardian) poses.scale(1.13F,1.03F,1.08F);
        fedora.render(poses,out,light,overlay);
        poses.popPose();
    }

    void guardianGlasses(PoseStack poses, VertexConsumer output, int light, int overlay) {
        for (int sign : new int[]{-1,1}) {
            poses.pushPose();
            poses.translate(sign*5.24/16,9.24/16,9.95/16);
            poses.mulPose(Axis.YP.rotationDegrees(sign*18));
            glasses.getChild(sign < 0 ? "left_lens" : "right_lens").render(poses,output,light,overlay);
            poses.popPose();
        }
        poses.pushPose();
        poses.translate(0,9.4/16,11.52/16);
        poses.scale(0.9F,1,1);
        glasses.getChild("bridge").render(poses,output,light,overlay);
        poses.popPose();
    }

    void polygonHat(PoseStack poses, boolean saddled, VertexConsumer output, int light, int overlay) {
        float unit = PolygonSocket.UNIT;
        poses.pushPose();
        PolygonSocket.HEAD_TOP.translate(poses, 1);
        // The rear cap clears the antennae. With a saddle on that cap, tilt the brim over the brow.
        if (saddled) {
            poses.translate(0, -0.15F * unit, 2.45F * unit);
            poses.mulPose(Axis.XP.rotationDegrees(9));
        } else {
            poses.translate(0, 0, -4.85F * unit);
        }
        poses.scale(0.71F, 0.79F, saddled ? 0.49F : 0.56F);
        fedora.render(poses, output, light, overlay);
        poses.popPose();
    }

    void polygonGlasses(PoseStack poses, VertexConsumer output, int light, int overlay) {
        float unit = PolygonSocket.UNIT;
        for (int side : new int[]{-1, 1}) {
            poses.pushPose();
            PolygonSocket.EYES.translate(poses, side);
            poses.translate(side * 1.75F * unit, 0, 1.75F * unit);
            poses.mulPose(Axis.YP.rotationDegrees(side * 45));
            poses.scale(0.71F, 0.79F, 0.69F);
            glasses.getChild(side < 0 ? "left_lens" : "right_lens").render(poses, output, light, overlay);
            poses.popPose();
        }
        poses.pushPose();
        poses.translate(0, 9.5F * unit, 8.85F * unit);
        poses.scale(0.78F, 0.79F, 0.69F);
        glasses.getChild("bridge").render(poses, output, light, overlay);
        poses.popPose();
    }

    static boolean showsCigarette(Caterpillar foom, float partialTick) {
        var dance = foom.dancePose();
        if (dance.kind() != DanceKind.DISCO || dance.amount(foom, partialTick) < 0.98F) return false;
        Vec3 spine = foom.getPosition(partialTick).subtract(foom.getSegmentPosition(0, partialTick));
        return spine.y > 0 && spine.y * spine.y >= 12 * spine.horizontalDistanceSqr();
    }

    Smoke smoke(Caterpillar foom, PoseStack poses, float partialTick) {
        if (!foom.level().isClientSide() || foom.isInvisible()) return null;
        long tick = foom.level().getGameTime();
        if (Math.floorMod(tick + foom.getId(), SMOKE_INTERVAL) != 0
                || lastSmokeTick.getOrDefault(foom, Long.MIN_VALUE) == tick) return null;
        lastSmokeTick.put(foom, tick);
        // Strip the dispatcher's camera-relative transform while retaining the actual head pose.
        return new Smoke(foom, foom.getPosition(partialTick), new Matrix4f(poses.last().pose()).invert());
    }

    void cigarette(PoseStack poses, ModelPart head, boolean guardian, boolean bombardier, VertexConsumer out,
                   int light, int overlay, Smoke smoke) {
        Vec3 mouth = guardian ? new Vec3(-3.25 / 16, 5.05 / 16, 11.05 / 16)
                : LandGeometry.anchor(head, "mouth_anchor").add(-2.05 / 16, -0.27 / 16, (bombardier ? 4.2 : 2.1) / 16);
        renderCigarette(poses, mouth, out, light, overlay, smoke);
    }

    void polygonCigarette(PoseStack poses, boolean bombardier, VertexConsumer out, int light, int overlay, Smoke smoke) {
        var muzzle = PolygonSocket.MUZZLE;
        float unit = PolygonSocket.UNIT;
        var mouth = new Vec3((bombardier ? -1.72F : -1.45F) * unit, (muzzle.y - 0.22F) * unit,
                (muzzle.z + (bombardier ? 2.28F : 0.28F)) * unit);
        renderCigarette(poses, mouth, out, light, overlay, smoke);
    }

    private void renderCigarette(PoseStack poses, Vec3 mouth, VertexConsumer out, int light, int overlay, Smoke smoke) {
        poses.pushPose();
        poses.translate(mouth.x, mouth.y, mouth.z);
        poses.mulPose(Axis.YP.rotationDegrees(-59));
        poses.mulPose(Axis.XP.rotationDegrees(5));
        cigaretteBody.render(poses, out, light, overlay);
        cigaretteEmber.render(poses, out, LightTexture.FULL_BRIGHT, overlay);
        if (smoke != null) smoke.emit(poses, smokeTip);
        poses.popPose();
    }

    record Smoke(Caterpillar foom, Vec3 origin, Matrix4f worldFromRender) {
        Vec3 position(PoseStack poses, Vec3 tip) {
            var point = new Vector3f((float) tip.x, (float) tip.y, (float) tip.z);
            new Matrix4f(worldFromRender).mul(poses.last().pose()).transformPosition(point);
            return origin.add(point.x, point.y, point.z);
        }

        void emit(PoseStack poses, Vec3 tip) {
            Vec3 position = position(poses, tip);
            foom.level().addParticle(ParticleTypes.SMOKE, position.x, position.y, position.z, 0, 0.025, 0);
        }
    }
}

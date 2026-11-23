package com.foom.client;

import com.foom.Foom;
import com.foom.entity.Caterpillar;
import com.foom.entity.CaterpillarVariant;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

public final class CaterpillarRenderer extends EntityRenderer<Caterpillar> {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(Foom.MOD_ID, "textures/entity/caterpillar.png");
    private static final float MAX_SWAY = 0.035F;
    private static final float SWAY_PHASE_SPEED = 0.625F;
    private static final float MAX_HEAD_TURN = 65.0F;
    private static final float REAR_LOOK_START = 120.0F;
    private static final float SEGMENT_PHASE = Mth.TWO_PI / 3.0F;

    private final CaterpillarModel model = new CaterpillarModel();

    public CaterpillarRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = Caterpillar.HEAD_WIDTH * 0.48F;
    }

    @Override
    public ResourceLocation getTextureLocation(Caterpillar caterpillar) {
        return TEXTURE;
    }

    @Override
    public void render(Caterpillar caterpillar, float yaw, float partialTick, PoseStack poses,
                       MultiBufferSource buffers, int light) {
        if (!caterpillar.isInvisible() || caterpillar.isCurrentlyGlowing()) {
            RenderType renderType = caterpillar.isInvisible() ? RenderType.outline(TEXTURE) : RenderType.entityCutout(TEXTURE);
            VertexConsumer vertices = buffers.getBuffer(renderType);
            int overlay = LivingEntityRenderer.getOverlayCoords(caterpillar, 0.0F);
            Vec3 head = caterpillar.getPosition(partialTick);
            Vec3 firstSegment = caterpillar.getSegmentPosition(0, partialTick);
            float bodyRotation = -Mth.rotLerp(partialTick, caterpillar.yBodyRotO, caterpillar.yBodyRot);
            float neckRotation = trailRotation(head, firstSegment, bodyRotation);
            float lookRotation = -Mth.rotLerp(partialTick, caterpillar.yHeadRotO, caterpillar.yHeadRot);
            float lookOffset = Mth.wrapDegrees(lookRotation - neckRotation);
            float headTurn = Mth.clamp(lookOffset, -MAX_HEAD_TURN, MAX_HEAD_TURN);
            // Ease back toward the front near the rear axis to avoid a snap when the angle wraps at 180°.
            float rearScale = Mth.clamp((180.0F - Math.abs(lookOffset)) / (180.0F - REAR_LOOK_START), 0.0F, 1.0F);
            float headRotation = neckRotation + headTurn * rearScale;
            CaterpillarVariant variant = caterpillar.getVariant();
            int traits = caterpillar.getVisualTraitMask();
            float sway = MAX_SWAY * Mth.clamp(caterpillar.walkAnimation.speed(partialTick) * 2.0F, 0.0F, 1.0F);
            float phase = caterpillar.walkAnimation.position(partialTick) * SWAY_PHASE_SPEED;

            poses.pushPose();
            poses.mulPose(Axis.YP.rotationDegrees(headRotation));
            poses.translate(sway * Mth.sin(phase), 0.0, 0.0);
            poses.scale(Caterpillar.MODEL_SCALE, Caterpillar.MODEL_SCALE, Caterpillar.MODEL_SCALE);
            model.renderHead(poses, vertices, light, overlay, variant, traits, sway * Mth.sin(phase + 0.5F));
            if (caterpillar.isSaddled()) {
                model.renderSaddle(poses, vertices, light, overlay);
            }
            poses.popPose();

            Vec3 ahead = head;
            for (int segment = 0; segment < caterpillar.getSegmentCount(); segment++) {
                Vec3 position = segment == 0 ? firstSegment : caterpillar.getSegmentPosition(segment, partialTick);
                float segmentRotation = trailRotation(ahead, position, bodyRotation);
                float scale = Caterpillar.MODEL_SCALE * Caterpillar.segmentScale(segment);

                poses.pushPose();
                poses.translate(position.x - head.x, position.y - head.y, position.z - head.z);
                poses.mulPose(Axis.YP.rotationDegrees(segmentRotation));
                poses.translate(sway * Mth.sin(phase - SEGMENT_PHASE * (segment + 1)), 0.0, 0.0);
                poses.scale(scale, scale, scale);
                model.renderSegment(poses, buffers.getBuffer(renderType), light, overlay, segment, variant, traits);
                CaterpillarEquipmentRenderer.renderSegment(model, caterpillar, segment, poses, buffers, renderType, light, overlay);
                poses.popPose();
                ahead = position;
            }
        }
        super.render(caterpillar, yaw, partialTick, poses, buffers, light);
    }

    private static float trailRotation(Vec3 ahead, Vec3 position, float fallback) {
        Vec3 facing = ahead.subtract(position);
        return facing.horizontalDistanceSqr() < 0.0001
                ? fallback : (float) (Mth.atan2(facing.x, facing.z) * Mth.RAD_TO_DEG);
    }
}

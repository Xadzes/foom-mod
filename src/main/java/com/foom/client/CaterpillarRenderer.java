package com.foom.client;

import com.foom.entity.Caterpillar;
import com.foom.entity.CaterpillarVariant;
import com.foom.item.CargoModuleItem.Type;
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
    private static final ResourceLocation WHITE = ResourceLocation.withDefaultNamespace("textures/misc/white.png");
    private static final float MAX_SWAY = 0.05F;
    private static final float SEGMENT_PHASE = Mth.TWO_PI / 3.0F;

    private final CaterpillarModel model = new CaterpillarModel();

    public CaterpillarRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = Caterpillar.HEAD_WIDTH * 0.48F;
    }

    @Override
    public ResourceLocation getTextureLocation(Caterpillar caterpillar) {
        return WHITE;
    }

    @Override
    public void render(Caterpillar caterpillar, float yaw, float partialTick, PoseStack poses,
                       MultiBufferSource buffers, int light) {
        if (!caterpillar.isInvisible() || caterpillar.isCurrentlyGlowing()) {
            RenderType renderType = caterpillar.isInvisible() ? RenderType.outline(WHITE) : RenderType.entityCutout(WHITE);
            VertexConsumer vertices = buffers.getBuffer(renderType);
            int overlay = LivingEntityRenderer.getOverlayCoords(caterpillar, 0.0F);
            float headRotation = -Mth.rotLerp(partialTick, caterpillar.yBodyRotO, caterpillar.yBodyRot);
            Vec3 head = caterpillar.getPosition(partialTick);
            CaterpillarVariant variant = caterpillar.getVariant();
            float sway = MAX_SWAY * Mth.clamp(caterpillar.walkAnimation.speed(partialTick) * 2.0F, 0.0F, 1.0F);
            float phase = caterpillar.walkAnimation.position(partialTick) * 1.25F;

            poses.pushPose();
            poses.mulPose(Axis.YP.rotationDegrees(headRotation));
            poses.translate(sway * Mth.sin(phase), 0.0, 0.0);
            poses.scale(Caterpillar.MODEL_SCALE, Caterpillar.MODEL_SCALE, Caterpillar.MODEL_SCALE);
            model.renderHead(poses, vertices, light, overlay, variant);
            if (caterpillar.isSaddled()) {
                model.renderSaddle(poses, vertices, light, overlay);
            }
            poses.popPose();

            Vec3 ahead = head;
            for (int segment = 0; segment < caterpillar.getSegmentCount(); segment++) {
                Vec3 position = caterpillar.getSegmentPosition(segment, partialTick);
                Vec3 facing = ahead.subtract(position);
                float segmentRotation = facing.horizontalDistanceSqr() < 0.0001
                        ? headRotation : (float) (Mth.atan2(facing.x, facing.z) * Mth.RAD_TO_DEG);
                float scale = Caterpillar.MODEL_SCALE * Caterpillar.segmentScale(segment);

                poses.pushPose();
                poses.translate(position.x - head.x, position.y - head.y, position.z - head.z);
                poses.mulPose(Axis.YP.rotationDegrees(segmentRotation));
                poses.translate(sway * Mth.sin(phase - SEGMENT_PHASE * (segment + 1)), 0.0, 0.0);
                poses.scale(scale, scale, scale);
                model.renderSegment(poses, vertices, light, overlay, segment, variant);
                Type cargoType = caterpillar.getCargoModuleType(segment);
                if (cargoType != null) {
                    model.renderCargo(poses, vertices, light, overlay, cargoType);
                }
                poses.popPose();
                ahead = position;
            }
        }
        super.render(caterpillar, yaw, partialTick, poses, buffers, light);
    }
}

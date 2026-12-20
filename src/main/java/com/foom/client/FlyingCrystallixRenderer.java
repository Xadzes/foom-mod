package com.foom.client;

import com.foom.Foom;
import com.foom.entity.CrystallixVariant;
import com.foom.entity.FlyingCrystallix;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

public final class FlyingCrystallixRenderer extends EntityRenderer<FlyingCrystallix> {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(Foom.MOD_ID, "textures/entity/crystallix.png");
    private final CrystallixModel model;

    public FlyingCrystallixRenderer(EntityRendererProvider.Context context) {
        super(context);
        model = new CrystallixModel(LandGeometry.studio(context.getResourceManager(), "crystallix"));
        shadowRadius = 0.48F;
    }

    @Override
    public ResourceLocation getTextureLocation(FlyingCrystallix crystallix) {
        return TEXTURE;
    }

    @Override
    public void render(FlyingCrystallix crystallix, float yaw, float partialTick, PoseStack poses,
                       MultiBufferSource buffers, int light) {
        if (!crystallix.isInvisible() || crystallix.isCurrentlyGlowing()) {
            RenderType renderType = crystallix.isInvisible()
                    ? RenderType.outline(TEXTURE) : RenderType.entityCutoutNoCull(TEXTURE);
            int overlay = LivingEntityRenderer.getOverlayCoords(crystallix, 0.0F);
            float bodyYaw = Mth.rotLerp(partialTick, crystallix.yBodyRotO, crystallix.yBodyRot);
            float stride = (crystallix.tickCount + partialTick) * 0.25F;
            float bank = Mth.clamp(crystallix.getViewXRot(partialTick), -35.0F, 35.0F);

            poses.pushPose();
            poses.mulPose(Axis.YP.rotationDegrees(-bodyYaw));
            poses.mulPose(Axis.XP.rotationDegrees(bank));
            poses.scale(1.25F, 1.25F, 1.25F);
            model.render(poses, new StudioRender(buffers, renderType, crystallix.isInvisible(), 1, StudioRender.Colors.WHITE),
                    light, overlay, CrystallixVariant.RANGED,
                    crystallix.getAttackAnimation(partialTick), stride, 0.25F);
            poses.popPose();
            BeamRenderer.renderCorrupted(poses, buffers, crystallix.getAttackBeam(), crystallix.tickCount);
        }
        super.render(crystallix, yaw, partialTick, poses, buffers, light);
    }
}

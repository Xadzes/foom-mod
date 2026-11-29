package com.foom.client;

import com.foom.entity.CrystallixShard;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;

final class CrystallixShardRenderer extends ThrownItemRenderer<CrystallixShard> {
    private final ModelPart projectile;

    CrystallixShardRenderer(EntityRendererProvider.Context context) {
        super(context);
        projectile = LandGeometry.studio(context.getResourceManager(), "guardian_shard");
    }

    static ModelPart createProjectile() {
        var mesh = new MeshDefinition();
        var root = mesh.getRoot();
        root.addOrReplaceChild("core", CubeListBuilder.create().texOffs(0, 96)
                .addBox(-0.9F, -0.9F, -2.4F, 1.8F, 1.8F, 4.0F)
                .addBox(-0.49F, -0.49F, 1.6F, 0.98F, 0.98F, 1.8F)
                .addBox(-0.24F, -0.24F, 3.4F, 0.48F, 0.48F, 0.75F), PartPose.ZERO);
        root.addOrReplaceChild("wake", CubeListBuilder.create().texOffs(0, 96)
                .addBox(-0.46F, -0.46F, -5.2F, 0.92F, 0.92F, 3.0F)
                .addBox(-0.2F, -0.2F, -6.5F, 0.4F, 0.4F, 1.28F), PartPose.ZERO);
        return LayerDefinition.create(mesh, 128, 128).bakeRoot();
    }

    @Override
    public void render(CrystallixShard shard, float yaw, float partialTick, PoseStack poses,
                       MultiBufferSource buffers, int light) {
        if (!shard.isGuardianShot()) {
            super.render(shard, yaw, partialTick, poses, buffers, light);
            return;
        }
        var direction = shard.getDeltaMovement();
        poses.pushPose();
        poses.mulPose(Axis.YP.rotation((float) Math.atan2(direction.x, direction.z)));
        poses.mulPose(Axis.XP.rotation((float) -Math.atan2(direction.y, direction.horizontalDistance())));
        poses.mulPose(Axis.ZP.rotationDegrees((shard.tickCount + partialTick) * 19F));
        var vertices = new StudioRender(buffers, RenderType.entityCutout(BoneGuardianModel.TEXTURE),
                false, 1, StudioRender.Colors.WHITE);
        projectile.getChild("core").render(poses, vertices, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0xFF6DEA68);
        projectile.getChild("wake").render(poses, vertices, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0xFF2D904D);
        poses.popPose();
    }
}

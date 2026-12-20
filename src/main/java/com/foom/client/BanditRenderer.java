package com.foom.client;

import com.foom.Foom;
import com.foom.entity.BanditRider;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.IllagerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.PillagerRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.monster.Pillager;

final class BanditRenderer extends PillagerRenderer {
    private static final ResourceLocation[] SKINS = {texture("scout"), texture("raider"), texture("chief")};
    private static final ResourceLocation GEAR = texture("gear");

    private static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath(Foom.MOD_ID, "textures/entity/bandit/" + name + ".png");
    }

    BanditRenderer(EntityRendererProvider.Context context) {
        super(context);
        addLayer(new Outfit(this));
    }

    @Override public ResourceLocation getTextureLocation(Pillager rider) {
        return SKINS[((BanditRider) rider).tier()];
    }

    private static final class Outfit extends RenderLayer<Pillager, IllagerModel<Pillager>> {
        private final ModelPart[] outfits = {bake(0), bake(1), bake(2)};

        Outfit(BanditRenderer renderer) { super(renderer); }

        private static ModelPart bake(int tier) {
            var mesh = new MeshDefinition();
            var head = CubeListBuilder.create();
            var chest = CubeListBuilder.create();
            if (tier == 0) {
                head.texOffs(0,0).addBox(-5,-11,-5,10,4,10)
                        .texOffs(0,0).addBox(-5,-8,3,10,8,2);
                for (int x : new int[]{-5,4}) head.texOffs(0,0).addBox(x,-8,-4,1,7,8);
                chest.texOffs(0,0).addBox(-5,-1,-4,10,3,8)
                        .texOffs(0,0).addBox(-4,1,3.8F,6,9,1);
            } else if (tier == 1) {
                head.texOffs(0,16).addBox(-5,-10,-5,10,3,10)
                        .texOffs(40,16).addBox(-1,-6,-5,2,1,1);
                for (int x : new int[]{-4,1}) {
                    head.texOffs(40,16).addBox(x,-7,-5,3,3,1)
                            .texOffs(40,22).addBox(x+.5F,-6.5F,-5.5F,2,2,1);
                }
                chest.texOffs(0,32).addBox(-9,-1,-4,5,4,8)
                        .texOffs(0,16).addBox(-9,3,-4,5,1,8);
                for (int x : new int[]{-4,1}) chest.texOffs(0,16).addBox(x,8,-5,3,3,2);
            } else {
                head.texOffs(0,32).addBox(-5,-11,-5,10,4,10)
                        .texOffs(0,48).addBox(-1,-14,-4,2,4,9)
                        .texOffs(40,32).addBox(-1,-10,-5.5F,2,4,1);
                for (int x : new int[]{-5,3}) head.texOffs(0,32).addBox(x,-7,-5,2,7,5);
                for (int x : new int[]{-9,3}) {
                    chest.texOffs(0,32).addBox(x,-2,-4,6,5,8)
                            .texOffs(0,16).addBox(x,3,-4,6,1,8);
                }
                chest.texOffs(0,48).addBox(-5,0,4,10,15,1)
                        .texOffs(40,32).addBox(-2,1,-5,4,4,2);
            }
            mesh.getRoot().addOrReplaceChild("head", head, PartPose.ZERO);
            mesh.getRoot().addOrReplaceChild("chest", chest, PartPose.ZERO);
            return LayerDefinition.create(mesh,64,64).bakeRoot();
        }

        @Override public void render(PoseStack pose, MultiBufferSource buffers, int light, Pillager rider,
                float swing, float speed, float partial, float age, float yaw, float pitch) {
            if (rider.isInvisible()) return;
            var parts = outfits[((BanditRider) rider).tier()];
            var buffer = buffers.getBuffer(RenderType.entityCutout(GEAR));
            int overlay = LivingEntityRenderer.getOverlayCoords(rider, 0);
            parts.getChild("chest").render(pose, buffer, light, overlay);
            pose.pushPose();
            getParentModel().getHead().translateAndRotate(pose);
            parts.getChild("head").render(pose, buffer, light, overlay);
            pose.popPose();
        }
    }
}

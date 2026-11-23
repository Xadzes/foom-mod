package com.foom.client;

import static com.foom.client.CaterpillarTraitsModel.add;
import static com.foom.client.CaterpillarTraitsModel.box;

import com.foom.entity.BoneGuardianFoom;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.LightTexture;

final class BoneGuardianModel {
    private static final int DARK_WOOD = 0xFF392B26;
    private static final int GRAPHITE = 0xFF4F5055;
    private static final int BONE = 0xFFECDDCD;
    private static final int BONE_SHADE = 0xFFB5A594;
    private static final int STEEL = 0xFFAAAEB6;
    private static final int STEEL_EDGE = 0xFFE0E0DF;
    private final ModelPart root;

    BoneGuardianModel() {
        MeshDefinition mesh = new MeshDefinition();
        var parts = mesh.getRoot();

        add(parts, "head_core", box()
                .addBox(-8.25F, 4.0F, -7.1F, 16.50F, 9.1F, 14.15F)
                .addBox(-7.42F, 12.68F, -6.85F, 14.84F, 1.64F, 13.55F)
                .addBox(-6.4F, 3.78F, 6.6F, 12.8F, 6.3F, 2.3F), PartPose.ZERO);
        add(parts, "mask", box()
                .addBox(-7.62F, 13.08F, 5.68F, 15.24F, 2.0F, 3.02F)
                .addBox(-6.21F, 14.95F, 4.62F, 12.42F, 1.55F, 3.52F)
                .addBox(-1.14F, 8.62F, 7.74F, 2.28F, 5.12F, 1.29F)
                .addBox(-5.42F, 5.1F, 8.6F, 10.84F, 1.38F, 1.52F)
                .addBox(-1.78F, 7.40F, 8.54F, 3.56F, 1.50F, 1.0F), PartPose.ZERO);
        add(parts, "jaw", box()
                .addBox(-7.33F, 3.81F, 5.88F, 14.66F, 1.46F, 3.18F)
                .addBox(-4.48F, 6.12F, 9.1F, 1.24F, 1.25F, 0.81F)
                .addBox(3.24F, 6.12F, 9.1F, 1.24F, 1.25F, 0.81F), PartPose.ZERO);

        add(parts, "body_core", box()
                .addBox(-7.45F, 3.75F, -7.1F, 14.9F, 8.2F, 14.2F)
                .addBox(-6.7F, 5.3F, -7.72F, 13.4F, 5.6F, 15.44F)
                .addBox(-5.65F, 3.50F, -8.12F, 11.3F, 4.0F, 16.24F), PartPose.ZERO);
        add(parts, "back_plate", box()
                .addBox(-7.42F, 10.2F, -6.03F, 14.84F, 2.50F, 12.06F)
                .addBox(-6.85F, 12.46F, -5.55F, 13.7F, 1.68F, 11.1F)
                .addBox(-5.42F, 14.02F, -4.03F, 10.84F, 0.42F, 8.06F), PartPose.ZERO);
        add(parts, "rings", box()
                .addBox(-7.62F, 7.32F, -6.30F, 15.24F, 4.22F, 1.55F)
                .addBox(-7.62F, 7.32F, 4.75F, 15.24F, 4.22F, 1.55F)
                .addBox(-6.68F, 12.2F, -6.45F, 13.36F, 1.13F, 1.7F)
                .addBox(-6.68F, 12.2F, 4.75F, 13.36F, 1.13F, 1.7F), PartPose.ZERO);
        for (int side : new int[]{-1, 1}) {
            String name = side < 0 ? "left" : "right";
            add(parts, "mask_cheek_" + name, box()
                    .addBox(-1.22F, -3.8F, -4.6F, 2.44F, 6.94F, 5.4F)
                    .addBox(-1.00F, -5.4F, -1.5F, 2.0F, 2.2F, 2.35F),
                    PartPose.offsetAndRotation(side * 7.24F, 11.71F, 7.1F, 0.1F, side * 0.08F, 0));
            add(parts, "head_fin_" + name, box()
                    .addBox(-1.8F, 0, -1.48F, 3.6F, 2.24F, 2.96F)
                    .addBox(-1.36F, 1.92F, -1.2F, 2.72F, 1.74F, 2.4F)
                    .addBox(-0.73F, 3.53F, -0.68F, 1.46F, 1.2F, 1.36F),
                    PartPose.offsetAndRotation(side * 6.25F, 14.3F, 5.25F, -0.15F, 0, -side * 0.24F));
            PartPose eye = PartPose.offsetAndRotation(side * 4.42F, 10.7F, 7.96F, 0, side * 0.18F, 0);
            add(parts, "eye_socket_" + name, box()
                    .addBox(-2.65F, -1.55F, -0.22F, 5.3F, 3.1F, 0.62F)
                    .addBox(-1.91F, -1.94F, -0.22F, 3.82F, 3.88F, 0.62F), eye);
            add(parts, "eye_" + name, box()
                    .addBox(-1.47F, -1.30F, 0.38F, 2.94F, 2.60F, 0.22F)
                    .addBox(-0.81F, 0.13F, 0.60F, 0.78F, 0.74F, 0.13F), eye);
            add(parts, "side_plate_" + name, box()
                    .addBox(-0.84F, -2.5F, -3.95F, 1.68F, 5.2F, 7.9F)
                    .addBox(-0.97F, -1.67F, -3.05F, 1.94F, 3.25F, 6.1F),
                    PartPose.offsetAndRotation(side * 6.95F, 8.25F, 0, 0, 0, -side * 0.26F));
            add(parts, "spike_" + name, box()
                    .addBox(-1.78F, -0.68F, -1.79F, 3.56F, 2.4F, 3.58F)
                    .addBox(-1.38F, 1.47F, -1.41F, 2.76F, 2.86F, 2.82F)
                    .addBox(-0.77F, 4.11F, -0.82F, 1.54F, 2.26F, 1.64F)
                    .addBox(-0.34F, 6.19F, -0.36F, 0.68F, 1.14F, 0.72F),
                    PartPose.offsetAndRotation(side * 7.2F, 8.65F, -3.8F, -0.07F, 0, -side * 0.89F));
            for (int pair = 0; pair < 2; pair++) {
                float offset = pair == 0 ? -4.43F : 3.62F;
                add(parts, "leg_" + name + pair, box()
                        .addBox(-1.47F, -3.25F, -1.63F, 2.94F, 4.24F, 3.26F)
                        .addBox(-1.58F, -3.7F, -1.7F, 3.16F, 1.25F, 3.75F),
                        PartPose.offsetAndRotation(side * 5.76F, 3.75F, offset, 0, 0, -side * 0.12F));
                add(parts, "guard_" + name + pair, box()
                        .addBox(-1.57F, -1.89F, -1.56F, 3.14F, 2.73F, 3.12F)
                        .addBox(-1.33F, -2.92F, -1.38F, 2.66F, 1.27F, 2.76F),
                        PartPose.offsetAndRotation(side * 5.98F, 3.75F, offset, 0, 0, -side * 0.12F));
            }
        }
        var tail = add(parts, "tail", box(), PartPose.ZERO);
        tailLink(tail, "base", 12.4F, -6.2F, 18.1F, -10.1F, 5.3F);
        tailLink(tail, "lower", 18.0F, -10.1F, 23.2F, -10.15F, 4.3F);
        tailLink(tail, "upper", 23.1F, -10.15F, 28.3F, -7.1F, 3.55F);
        tailLink(tail, "curve", 28.2F, -7.2F, 29.1F, -2.4F, 2.9F);
        tailLink(tail, "stinger", 29.1F, -2.55F, 27.1F, 0.3F, 2.25F);
        tailLink(tail, "tip", 27.2F, 0.12F, BoneGuardianFoom.STINGER_TIP_Y, BoneGuardianFoom.STINGER_TIP_Z, 1.0F);
        root = LayerDefinition.create(mesh, 128, 64).bakeRoot();
    }

    private static void tailLink(PartDefinition tail, String name, float startY, float startZ,
                                 float endY, float endZ, float width) {
        float length = (float) Math.hypot(endY - startY, endZ - startZ);
        float angle = (float) Math.atan2(endZ - startZ, endY - startY);
        float half = width / 2.0F;
        add(tail, name, box().addBox(-half, -0.18F, -half, width, length + 0.18F, width),
                PartPose.offsetAndRotation(0, startY, startZ, angle, 0, 0));
    }

    void head(PoseStack poses, VertexConsumer vertices, int light, int overlay) {
        draw("head_core", poses, vertices, light, overlay, DARK_WOOD);
        draw("mask", poses, vertices, light, overlay, BONE);
        draw("jaw", poses, vertices, light, overlay, BONE_SHADE);
        for (String side : new String[]{"left", "right"}) {
            draw("head_fin_" + side, poses, vertices, light, overlay, BONE_SHADE);
            draw("mask_cheek_" + side, poses, vertices, light, overlay, BONE);
            draw("eye_socket_" + side, poses, vertices, light, overlay, 0xFF272733);
            draw("eye_" + side, poses, vertices, LightTexture.pack(9, LightTexture.sky(light)), overlay, 0xFF9BDFD4);
        }
        feet(poses, vertices, light, overlay);
    }

    void segment(PoseStack poses, VertexConsumer vertices, int light, int overlay, boolean left, boolean right,
                 boolean stinger, boolean charged) {
        draw("body_core", poses, vertices, light, overlay, DARK_WOOD);
        draw("back_plate", poses, vertices, light, overlay, STEEL);
        draw("rings", poses, vertices, light, overlay, STEEL_EDGE);
        draw("side_plate_left", poses, vertices, light, overlay, STEEL);
        draw("side_plate_right", poses, vertices, light, overlay, STEEL);
        spike("spike_left", left, poses, vertices, light, overlay);
        spike("spike_right", right, poses, vertices, light, overlay);
        feet(poses, vertices, light, overlay);
        if (stinger) {
            ModelPart tail = root.getChild("tail");
            tail.getChild("base").render(poses, vertices, light, overlay, GRAPHITE);
            tail.getChild("lower").render(poses, vertices, light, overlay, BONE_SHADE);
            tail.getChild("upper").render(poses, vertices, light, overlay, BONE);
            tail.getChild("curve").render(poses, vertices, light, overlay, STEEL_EDGE);
            tail.getChild("stinger").render(poses, vertices, light, overlay, BONE);
            tail.getChild("tip").render(poses, vertices, charged ? LightTexture.FULL_BRIGHT : light,
                    overlay, charged ? 0xFF85FFF3 : BONE_SHADE);
        }
    }

    private void feet(PoseStack poses, VertexConsumer vertices, int light, int overlay) {
        for (String side : new String[]{"left", "right"}) {
            for (int pair = 0; pair < 2; pair++) {
                draw("leg_" + side + pair, poses, vertices, light, overlay, GRAPHITE);
                draw("guard_" + side + pair, poses, vertices, light, overlay, BONE_SHADE);
            }
        }
    }

    private void spike(String name, boolean occupied, PoseStack poses, VertexConsumer vertices, int light, int overlay) {
        ModelPart part = root.getChild(name);
        part.z = occupied ? -6.05F : -3.8F;
        part.y = occupied ? 7.85F : 8.65F;
        part.render(poses, vertices, light, overlay, BONE);
    }

    private void draw(String name, PoseStack poses, VertexConsumer vertices, int light, int overlay, int color) {
        root.getChild(name).render(poses, vertices, light, overlay, color);
    }
}

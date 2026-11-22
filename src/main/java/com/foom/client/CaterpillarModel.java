package com.foom.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

final class CaterpillarModel {
    private static final int HEAD_GREEN = 0xFF7A8B37;
    private static final int[] SEGMENT_GREEN = {0xFF697E31, 0xFF58702C};
    private static final int BELLY = 0xFFDFC991;
    private static final int BONE = 0xFFE7D5AF;
    private static final int FEET = 0xFF775B36;
    private static final int ANTENNAE = 0xFF936837;
    private static final int MUZZLE = 0xFF3B3B22;
    private static final int EYES = 0xFF10100C;
    private static final int HIGHLIGHTS = 0xFFFFF5D2;
    private static final int LEATHER = 0xFF8D5830;
    private static final int STRAP = 0xFF5D3B26;
    private static final int BUCKLE = 0xFFB59862;

    private final ModelPart root;

    CaterpillarModel() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition parts = mesh.getRoot();

        add(parts, "shell", CubeListBuilder.create().texOffs(0, 0)
                .addBox(-7.75F, 5, -6.5F, 15.5F, 7.75F, 13)
                .addBox(-6.5F, 5, -7.5F, 13, 7.75F, 1)
                .addBox(-6.5F, 5, 6.5F, 13, 7.75F, 1)
                .addBox(-6.35F, 12.75F, -5.9F, 12.7F, 1.75F, 11.8F));
        add(parts, "belly", CubeListBuilder.create().texOffs(0, 0)
                .addBox(-6.6F, 2.5F, -6.5F, 13.2F, 3.75F, 13)
                .addBox(-5.65F, 2.5F, -7.15F, 11.3F, 3.75F, 0.65F)
                .addBox(-5.65F, 2.5F, 6.5F, 11.3F, 3.75F, 0.65F));
        add(parts, "feet", CubeListBuilder.create().texOffs(0, 0)
                .addBox(-6.0F, 0, -4.6F, 3.2F, 3.25F, 3.3F)
                .addBox(2.8F, 0, -4.6F, 3.2F, 3.25F, 3.3F)
                .addBox(-6.0F, 0, 1.3F, 3.2F, 3.25F, 3.3F)
                .addBox(2.8F, 0, 1.3F, 3.2F, 3.25F, 3.3F));
        add(parts, "back_bumps", CubeListBuilder.create().texOffs(0, 0)
                .addBox(-6.55F, 12.5F, -2.8F, 2.25F, 1.4F, 3.0F)
                .addBox(4.3F, 12.5F, -2.8F, 2.25F, 1.4F, 3.0F)
                .addBox(-1.75F, 14.25F, -5.3F, 3.5F, 1.0F, 2.8F)
                .addBox(-1.0F, 15.25F, -4.9F, 2.0F, 0.45F, 1.8F));
        add(parts, "muzzle", CubeListBuilder.create().texOffs(0, 0)
                .addBox(-6.35F, 4.75F, 7.25F, 12.7F, 7.0F, 0.35F));
        add(parts, "grille", CubeListBuilder.create().texOffs(0, 0)
                .addBox(-5.45F, 4.35F, 7.45F, 10.9F, 1.25F, 0.55F)
                .addBox(-5.45F, 10.45F, 7.45F, 10.9F, 1.3F, 0.55F)
                .addBox(-6.8F, 5.2F, 7.45F, 1.35F, 5.9F, 0.55F)
                .addBox(5.45F, 5.2F, 7.45F, 1.35F, 5.9F, 0.55F)
                .addBox(-0.62F, 5.6F, 7.48F, 1.24F, 4.85F, 0.52F)
                .addBox(-1.3F, 11.75F, 6.55F, 2.6F, 1.0F, 1.35F)
                .addBox(-1.18F, 3.65F, 7.18F, 2.36F, 0.7F, 0.7F));
        add(parts, "eyes", CubeListBuilder.create().texOffs(0, 0)
                .addBox(-4.9F, 6.3F, 7.55F, 3.2F, 3.6F, 0.2F)
                .addBox(1.7F, 6.3F, 7.55F, 3.2F, 3.6F, 0.2F));
        add(parts, "eye_highlights", CubeListBuilder.create().texOffs(0, 0)
                .addBox(-3.9F, 8.6F, 7.73F, 0.7F, 0.7F, 0.05F)
                .addBox(2.7F, 8.6F, 7.73F, 0.7F, 0.7F, 0.05F));
        add(parts, "antennae", CubeListBuilder.create().texOffs(0, 0)
                .addBox(-3.75F, 14.25F, 2.5F, 1.05F, 2.5F, 1.0F)
                .addBox(2.7F, 14.25F, 2.5F, 1.05F, 2.5F, 1.0F)
                .addBox(-4.8F, 16.3F, 2.5F, 1.6F, 0.9F, 1.45F)
                .addBox(3.2F, 16.3F, 2.5F, 1.6F, 0.9F, 1.45F));
        add(parts, "saddle_seat", CubeListBuilder.create().texOffs(0, 0)
                .addBox(-4.6F, 14.45F, -6.35F, 9.2F, 0.7F, 5.4F)
                .addBox(-3.95F, 15.1F, -6.3F, 7.9F, 0.9F, 1.0F)
                .addBox(-3.95F, 15.1F, -2.0F, 7.9F, 0.75F, 1.0F));
        add(parts, "saddle_straps", CubeListBuilder.create().texOffs(0, 0)
                .addBox(-7.9F, 12.6F, -4.7F, 15.8F, 0.38F, 1.65F)
                .addBox(-7.96F, 7.1F, -4.7F, 0.3F, 5.9F, 1.65F)
                .addBox(7.66F, 7.1F, -4.7F, 0.3F, 5.9F, 1.65F)
                .addBox(-5.75F, 12.9F, -4.65F, 1.35F, 1.65F, 1.55F)
                .addBox(4.4F, 12.9F, -4.65F, 1.35F, 1.65F, 1.55F));
        add(parts, "saddle_buckles", CubeListBuilder.create().texOffs(0, 0)
                .addBox(-8.08F, 8.45F, -4.9F, 0.35F, 1.45F, 2.05F)
                .addBox(7.73F, 8.45F, -4.9F, 0.35F, 1.45F, 2.05F));

        root = LayerDefinition.create(mesh, 64, 32).bakeRoot();
    }

    private static void add(PartDefinition parts, String name, CubeListBuilder cubes) {
        parts.addOrReplaceChild(name, cubes, PartPose.ZERO);
    }

    void renderHead(PoseStack poses, VertexConsumer vertices, int light, int overlay) {
        renderBody(poses, vertices, light, overlay, HEAD_GREEN);
        draw("muzzle", poses, vertices, light, overlay, MUZZLE);
        draw("grille", poses, vertices, light, overlay, BONE);
        draw("eyes", poses, vertices, light, overlay, EYES);
        draw("eye_highlights", poses, vertices, light, overlay, HIGHLIGHTS);
        draw("antennae", poses, vertices, light, overlay, ANTENNAE);
    }

    void renderSegment(PoseStack poses, VertexConsumer vertices, int light, int overlay, int segment) {
        renderBody(poses, vertices, light, overlay, SEGMENT_GREEN[segment]);
        draw("back_bumps", poses, vertices, light, overlay, BONE);
    }

    void renderSaddle(PoseStack poses, VertexConsumer vertices, int light, int overlay) {
        draw("saddle_straps", poses, vertices, light, overlay, STRAP);
        draw("saddle_seat", poses, vertices, light, overlay, LEATHER);
        draw("saddle_buckles", poses, vertices, light, overlay, BUCKLE);
    }

    private void renderBody(PoseStack poses, VertexConsumer vertices, int light, int overlay, int shellColor) {
        draw("shell", poses, vertices, light, overlay, shellColor);
        draw("belly", poses, vertices, light, overlay, BELLY);
        draw("feet", poses, vertices, light, overlay, FEET);
    }

    private void draw(String part, PoseStack poses, VertexConsumer vertices, int light, int overlay, int color) {
        root.getChild(part).render(poses, vertices, light, overlay, color);
    }
}

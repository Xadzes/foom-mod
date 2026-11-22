package com.foom.client;

import com.foom.entity.CaterpillarVariant;
import com.foom.item.CargoModuleItem.Type;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

final class CaterpillarModel {
    private static final Palette GREEN_YELLOW = new Palette(
            0xFF7C923D, 0xFF687F33, 0xFF546C2D, 0xFFE3CA84, 0xFFE1AE3D, 0xFF899747);
    private static final Palette PURPLE_ORANGE = new Palette(
            0xFF8462A3, 0xFF704B90, 0xFF5C3D7C, 0xFFD6B59C, 0xFFEF8942, 0xFF9275AE);
    private static final Palette BLUE_LIME = new Palette(
            0xFF54A5C5, 0xFF438FAF, 0xFF327798, 0xFFD0DBAB, 0xFFC1DC57, 0xFF6CB2C6);
    private static final int BONE = 0xFFE7D5AF;
    private static final int FEET = 0xFF775B36;
    private static final int ANTENNAE = 0xFF936837;
    private static final int MUZZLE = 0xFF3B3B22;
    private static final int EYES = 0xFF10100C;
    private static final int HIGHLIGHTS = 0xFFFFF5D2;
    private static final int LEATHER = 0xFF8D5830;
    private static final int STRAP = 0xFF5D3B26;
    private static final int BUCKLE = 0xFFB59862;
    private static final CargoColors WOOD_CARGO = new CargoColors(0xFFAC7544, 0xFF67452E, 0xFF9D998A);
    private static final CargoColors IRON_CARGO = new CargoColors(0xFF838D97, 0xFF454C55, 0xFFD1D6D9);
    private static final CargoColors DIAMOND_CARGO = new CargoColors(0xFF316C71, 0xFF21434F, 0xFF78E7D9);

    private final ModelPart root;

    CaterpillarModel() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition parts = mesh.getRoot();

        add(parts, "shell", CubeListBuilder.create().texOffs(0, 0)
                .addBox(-7.75F, 5, -6.5F, 15.5F, 7.75F, 13)
                .addBox(-6.5F, 5, -7.5F, 13, 7.75F, 1)
                .addBox(-6.5F, 5, 6.5F, 13, 7.75F, 1)
                .addBox(-6.35F, 12.75F, -5.9F, 12.7F, 1.75F, 11.8F));
        add(parts, "shell_dapple", CubeListBuilder.create().texOffs(0, 0)
                .addBox(-5.9F, 14.49F, 0.6F, 2.5F, 0.05F, 1.4F)
                .addBox(-4.65F, 14.49F, 2.0F, 1.0F, 0.05F, 0.9F)
                .addBox(2.0F, 14.49F, -2.5F, 1.1F, 0.05F, 1.6F)
                .addBox(3.1F, 14.49F, -2.5F, 2.0F, 0.05F, 0.9F));
        addSideSpots(parts, "head_spots",
                new float[][] {{8.8F, 2.6F, 1.3F, 2.1F}, {8.0F, 3.8F, 0.8F, 0.8F}, {11.1F, -2.3F, 0.8F, 0.8F}},
                new float[][] {{10.2F, 0.2F, 1.1F, 1.1F}, {7.1F, 3.5F, 1.0F, 1.8F}});
        addSideSpots(parts, "front_spots",
                new float[][] {{9.1F, 1.2F, 2.25F, 1.0F}, {8.1F, -1.0F, 1.0F, 2.2F},
                        {10.25F, -2.4F, 1.05F, 1.05F}, {6.6F, 3.8F, 0.85F, 0.85F}},
                new float[][] {{9.9F, 2.5F, 1.1F, 2.2F}, {8.8F, 2.5F, 1.1F, 1.1F},
                        {7.8F, -2.2F, 1.1F, 2.1F}, {10.9F, -3.6F, 0.75F, 0.75F}});
        addSideSpots(parts, "rear_spots",
                new float[][] {{9.8F, -2.5F, 1.1F, 2.1F}, {8.6F, -1.5F, 1.2F, 1.1F},
                        {7.2F, 2.7F, 1.0F, 1.0F}},
                new float[][] {{8.4F, 0.5F, 2.1F, 1.15F}, {10.5F, 1.65F, 1.1F, 1.1F},
                        {7.3F, -1.1F, 1.1F, 1.6F}, {9.9F, -3.7F, 0.85F, 0.85F}});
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
        add(parts, "antenna_tips", CubeListBuilder.create().texOffs(0, 0)
                .addBox(-4.85F, 15.9F, 2.72F, 0.8F, 0.85F, 1.05F)
                .addBox(4.05F, 15.9F, 2.72F, 0.8F, 0.85F, 1.05F));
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
        add(parts, "cargo_box", CubeListBuilder.create().texOffs(0, 0)
                .addBox(-5.0F, 14.65F, -4.0F, 10.0F, 5.0F, 8.0F));
        add(parts, "cargo_frame", CubeListBuilder.create().texOffs(0, 0)
                .addBox(-5.35F, 14.2F, -4.35F, 10.7F, 0.75F, 8.7F)
                .addBox(-5.35F, 19.35F, -4.35F, 10.7F, 0.75F, 8.7F)
                .addBox(-6.55F, 12.7F, -1.1F, 1.6F, 2.2F, 2.2F)
                .addBox(4.95F, 12.7F, -1.1F, 1.6F, 2.2F, 2.2F));
        add(parts, "cargo_fittings", CubeListBuilder.create().texOffs(0, 0)
                .addBox(-4.15F, 14.95F, 4.0F, 0.85F, 4.4F, 0.25F)
                .addBox(3.3F, 14.95F, 4.0F, 0.85F, 4.4F, 0.25F)
                .addBox(-0.8F, 17.6F, -4.25F, 1.6F, 1.8F, 0.3F));

        root = LayerDefinition.create(mesh, 64, 32).bakeRoot();
    }

    private static void add(PartDefinition parts, String name, CubeListBuilder cubes) {
        parts.addOrReplaceChild(name, cubes, PartPose.ZERO);
    }

    private static void addSideSpots(PartDefinition parts, String name, float[][] left, float[][] right) {
        CubeListBuilder cubes = CubeListBuilder.create().texOffs(0, 0);
        for (float[] spot : left) {
            cubes.addBox(-7.79F, spot[0], spot[1], 0.05F, spot[2], spot[3]);
        }
        for (float[] spot : right) {
            cubes.addBox(7.74F, spot[0], spot[1], 0.05F, spot[2], spot[3]);
        }
        add(parts, name, cubes);
    }

    void renderHead(PoseStack poses, VertexConsumer vertices, int light, int overlay, CaterpillarVariant variant) {
        Palette palette = palette(variant);
        renderBody(poses, vertices, light, overlay, palette, palette.head, "head_spots");
        draw("muzzle", poses, vertices, light, overlay, MUZZLE);
        draw("grille", poses, vertices, light, overlay, BONE);
        draw("eyes", poses, vertices, light, overlay, EYES);
        draw("eye_highlights", poses, vertices, light, overlay, HIGHLIGHTS);
        draw("antennae", poses, vertices, light, overlay, ANTENNAE);
        draw("antenna_tips", poses, vertices, light, overlay, palette.spots);
    }

    void renderSegment(PoseStack poses, VertexConsumer vertices, int light, int overlay, int segment,
                       CaterpillarVariant variant) {
        Palette palette = palette(variant);
        renderBody(poses, vertices, light, overlay, palette,
                segment == 0 ? palette.middle : palette.tail, segment % 2 == 0 ? "front_spots" : "rear_spots");
        draw("back_bumps", poses, vertices, light, overlay, BONE);
    }

    void renderSaddle(PoseStack poses, VertexConsumer vertices, int light, int overlay) {
        draw("saddle_straps", poses, vertices, light, overlay, STRAP);
        draw("saddle_seat", poses, vertices, light, overlay, LEATHER);
        draw("saddle_buckles", poses, vertices, light, overlay, BUCKLE);
    }

    void renderCargo(PoseStack poses, VertexConsumer vertices, int light, int overlay, Type type) {
        CargoColors colors = switch (type) {
            case WOOD -> WOOD_CARGO;
            case IRON -> IRON_CARGO;
            case DIAMOND -> DIAMOND_CARGO;
        };
        draw("cargo_box", poses, vertices, light, overlay, colors.box);
        draw("cargo_frame", poses, vertices, light, overlay, colors.frame);
        draw("cargo_fittings", poses, vertices, light, overlay, colors.fittings);
    }

    private void renderBody(PoseStack poses, VertexConsumer vertices, int light, int overlay,
                            Palette palette, int shellColor, String spots) {
        draw("shell", poses, vertices, light, overlay, shellColor);
        draw("belly", poses, vertices, light, overlay, palette.belly);
        draw("feet", poses, vertices, light, overlay, FEET);
        draw("shell_dapple", poses, vertices, light, overlay, palette.dapple);
        draw(spots, poses, vertices, light, overlay, palette.spots);
    }

    private void draw(String part, PoseStack poses, VertexConsumer vertices, int light, int overlay, int color) {
        root.getChild(part).render(poses, vertices, light, overlay, color);
    }

    private static Palette palette(CaterpillarVariant variant) {
        return switch (variant) {
            case GREEN_YELLOW -> GREEN_YELLOW;
            case PURPLE_ORANGE -> PURPLE_ORANGE;
            case BLUE_LIME -> BLUE_LIME;
        };
    }

    private record Palette(int head, int middle, int tail, int belly, int spots, int dapple) {}

    private record CargoColors(int box, int frame, int fittings) {}
}

package com.foom.client;

import com.foom.entity.CaterpillarVariant;
import com.foom.entity.CaterpillarVisualTrait;
import com.foom.item.CargoModuleItem.Type;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.LightTexture;

final class CaterpillarModel {
    private static final Palette FOREST = new Palette(
            0xFF8DAB51, 0xFF779248, 0xFF63833D, 0xFFEBD5A4, 0xFFBACA54,
            0xFFAFC967, 0xFFC49C49, 0xFF775B36, 0xFF936837);
    private static final Palette TWILIGHT = new Palette(
            0xFF987ABF, 0xFF8763AC, 0xFF745499, 0xFFECC2A3, 0xFFEF8942,
            0xFFBA97DC, 0xFFD88B46, 0xFF493451, 0xFF76568F);
    private static final Palette AZURE = new Palette(
            0xFF59B7C1, 0xFF489FAF, 0xFF3A8F9D, 0xFFD2E1A3, 0xFFC1DC57,
            0xFF83CFD0, 0xFF91AC5B, 0xFF285963, 0xFF3B8191);
    private static final Palette SAND = new Palette(
            0xFFD2B48A, 0xFFC3A374, 0xFFAC895B, 0xFFF1DBAC, 0xFFE1A341,
            0xFFE7CB9C, 0xFFD59245, 0xFF624731, 0xFF9E774A);
    private static final Palette ECLIPSE = new Palette(
            0xFF29292D, 0xFF232327, 0xFF1C1C20, 0xFF363437, 0xFF414147,
            0xFF38383D, 0xFFAA1B2C, 0xFF1E1D20, 0xFF37373D);
    private static final int BONE = 0xFFE7D5AF;
    private static final int EYE_RIM = 0xFF323044;
    private static final int PUPIL = 0xFF17131F;
    private static final int MOUTH = 0xFF4A3437;
    private static final int HIGHLIGHTS = 0xFFFFF9EA;
    private static final int SOFT_HIGHLIGHT = 0xFFB7BCD2;
    private static final int ECLIPSE_PUPIL = 0xFFFF383F;
    private static final int CRYSTAL = 0xFF67D8DE;
    private static final int CRYSTAL_FACET = 0xFFB2F5EC;
    private static final int FUR_U = 64;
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

        add(parts, "segment_shell", CubeListBuilder.create().texOffs(FUR_U, 0)
                .addBox(-7.65F, 6.5F, -5.42F, 15.3F, 5.6F, 10.84F)
                .addBox(-6.3F, 5.05F, -6.85F, 12.6F, 6.9F, 13.7F)
                .texOffs(FUR_U, 25)
                .addBox(-6.98F, 12.0F, -5.45F, 13.96F, 1.26F, 10.9F)
                .addBox(-6.35F, 13.20F, -5.7F, 12.7F, 1.3F, 11.4F));
        // Keep the rear deck of the head at the original saddle height.
        add(parts, "head_shell", CubeListBuilder.create().texOffs(FUR_U, 0)
                .addBox(-7.75F, 6.1F, -5.9F, 15.5F, 6.5F, 12.1F)
                .addBox(-6.35F, 5.1F, -7.25F, 12.7F, 7.58F, 14.6F)
                .texOffs(FUR_U, 25)
                .addBox(-6.35F, 12.6F, -5.9F, 12.7F, 1.9F, 11.8F)
                .addBox(-5.55F, 14.47F, -0.4F, 11.1F, 1.22F, 5.7F));
        PartDefinition segmentFur = add(parts, "segment_fur", CubeListBuilder.create().texOffs(FUR_U, 32)
                .addBox(-8.35F, 10.4F, -5.0F, 2.1F, 2.2F, 2.5F)
                .addBox(-7.65F, 12.55F, -4.25F, 1.85F, 2.6F, 2.0F)
                .addBox(-8.10F, 8.1F, 3.0F, 1.7F, 2.0F, 1.9F)
                .addBox(-7.5F, 11.6F, 4.15F, 1.9F, 2.4F, 1.7F)
                .addBox(6.10F, 10.1F, 3.15F, 2.35F, 2.45F, 2.4F)
                .addBox(5.85F, 12.5F, 2.85F, 1.75F, 2.6F, 1.8F)
                .addBox(6.35F, 8.1F, -4.8F, 1.85F, 2.5F, 2.3F)
                .addBox(5.7F, 12.05F, -5.15F, 1.9F, 2.2F, 2.0F)
                .addBox(-2.9F, 12.45F, 5.1F, 2.45F, 2.15F, 1.1F));
        addFurTuft(segmentFur, "left_rear", -6.45F, 13.05F, -3.65F, -0.27F, 0.41F);
        addFurTuft(segmentFur, "left_front", -6.85F, 12.05F, 3.95F, 0.25F, 0.53F);
        addFurTuft(segmentFur, "right_front", 6.6F, 12.65F, 3.6F, -0.32F, -0.42F);
        addFurTuft(segmentFur, "right_rear", 6.35F, 12.23F, -4.45F, 0.33F, -0.35F);
        PartDefinition headFur = add(parts, "head_fur", CubeListBuilder.create().texOffs(FUR_U, 32)
                .addBox(-8.2F, 9.2F, 2.2F, 1.45F, 2.8F, 3.0F)
                .addBox(6.75F, 9.85F, 1.65F, 1.45F, 2.5F, 3.05F)
                .addBox(-7.45F, 12.18F, 1.9F, 1.8F, 2.6F, 2.4F)
                .addBox(5.6F, 12.25F, 2.6F, 1.9F, 2.55F, 2.2F)
                .addBox(-2.15F, 15.55F, 0.65F, 2.6F, 1.06F, 2.45F)
                .addBox(0.4F, 15.54F, 1.5F, 1.8F, 0.65F, 2.35F));
        addFurTuft(headFur, "left_temple", -6.4F, 13.02F, 3.65F, -0.33F, 0.46F);
        addFurTuft(headFur, "right_temple", 6.48F, 12.75F, 3.34F, 0.17F, -0.42F);
        addFurTuft(headFur, "forelock", -0.62F, 14.94F, 3.55F, 0.37F, 0.39F);
        addSideSpots(parts, "head_spots", 7.75F,
                new float[][] {{8.8F, 2.6F, 1.3F, 2.1F}, {8.0F, 3.8F, 0.8F, 0.8F}, {11.1F, -2.3F, 0.8F, 0.8F}},
                new float[][] {{10.2F, 0.2F, 1.1F, 1.1F}, {7.1F, 3.5F, 1.0F, 1.8F}});
        addSideSpots(parts, "front_spots", 7.65F,
                new float[][] {{9.1F, 1.2F, 2.25F, 1.0F}, {8.1F, -1.0F, 1.0F, 2.2F},
                        {10.25F, -2.4F, 1.05F, 1.05F}, {6.6F, 3.8F, 0.85F, 0.85F}},
                new float[][] {{9.9F, 2.5F, 1.1F, 2.2F}, {8.8F, 2.5F, 1.1F, 1.1F},
                        {7.8F, -2.2F, 1.1F, 2.1F}, {10.9F, -3.6F, 0.75F, 0.75F}});
        addSideSpots(parts, "rear_spots", 7.65F,
                new float[][] {{9.8F, -2.5F, 1.1F, 2.1F}, {8.6F, -1.5F, 1.2F, 1.1F},
                        {7.2F, 2.7F, 1.0F, 1.0F}},
                new float[][] {{8.4F, 0.5F, 2.1F, 1.15F}, {10.5F, 1.65F, 1.1F, 1.1F},
                        {7.3F, -1.1F, 1.1F, 1.6F}, {9.9F, -3.7F, 0.85F, 0.85F}});
        add(parts, "belly", CubeListBuilder.create().texOffs(0, 0)
                .addBox(-6.55F, 3.0F, -5.7F, 13.1F, 3.95F, 11.4F)
                .addBox(-5.4F, 2.65F, -6.85F, 10.8F, 3.8F, 13.7F));
        CubeListBuilder feet = CubeListBuilder.create().texOffs(0, 0);
        for (int side : new int[]{-1, 1}) {
            float x = side < 0 ? -6.75F : 4.05F;
            for (float z : new float[]{-4.65F, 1.9F}) {
                feet.addBox(x, 0.65F, z, 2.7F, 3.1F, 2.65F)
                        .addBox(x + 0.2F, 0, z + 0.3F, 2.3F, 0.8F, 2.25F);
            }
        }
        add(parts, "feet", feet);
        PartDefinition sideSpikes = add(parts, "side_spikes", CubeListBuilder.create());
        for (int side : new int[]{-1, 1}) {
            sideSpikes.addOrReplaceChild(side < 0 ? "left" : "right", CubeListBuilder.create().texOffs(0, 0)
                            .addBox(-0.89F, -0.55F, -1.02F, 1.78F, 1.77F, 2.04F)
                            .addBox(-0.62F, 1.1F, -0.72F, 1.24F, 1.42F, 1.44F)
                            .addBox(-0.24F, 2.45F, -0.34F, 0.48F, 0.92F, 0.68F),
                    PartPose.offsetAndRotation(side * 7.38F, 8.65F, -3.95F, 0, 0, -side * 0.69F));
        }
        add(parts, "muzzle", CubeListBuilder.create().texOffs(0, 0)
                .addBox(-4.65F, 5.0F, 6.95F, 9.3F, 2.7F, 1.05F)
                .addBox(-3.65F, 4.65F, 7.5F, 7.3F, 2.65F, 0.95F)
                .addBox(-2.45F, 5.25F, 8.15F, 4.9F, 1.85F, 0.54F));
        add(parts, "smile", CubeListBuilder.create().texOffs(0, 0)
                .addBox(-1.35F, 5.57F, 8.64F, 2.7F, 0.26F, 0.14F)
                .addBox(-1.75F, 5.77F, 8.64F, 0.4F, 0.27F, 0.14F)
                .addBox(1.35F, 5.77F, 8.64F, 0.4F, 0.27F, 0.14F));
        add(parts, "grille", CubeListBuilder.create().texOffs(0, 0)
                .addBox(-1.68F, 13.37F, 5.74F, 3.36F, 1.01F, 0.97F)
                .addBox(-0.91F, 14.28F, 5.50F, 1.82F, 0.43F, 0.92F)
                .addBox(-5.6F, 5.3F, 7.19F, 0.75F, 1.8F, 0.65F)
                .addBox(4.85F, 5.3F, 7.19F, 0.75F, 1.8F, 0.65F)
                .addBox(-5.05F, 4.47F, 7.55F, 1.87F, 0.68F, 0.63F)
                .addBox(3.18F, 4.47F, 7.55F, 1.87F, 0.68F, 0.63F)
                .addBox(-3.25F, 4.24F, 7.9F, 6.5F, 0.4F, 0.45F));
        for (int side : new int[]{-1, 1}) {
            addEyePart(parts, "eye_rim", side, eyeDisc(5.45F, 5.65F, -0.36F, 1.18F));
            addEyePart(parts, "eye_iris", side, eyeDisc(4.9F, 5.02F, 0.69F, 0.49F));
            addEyePart(parts, "eye_pupil", side, eyeDisc(3.94F, 4.25F, 1.10F, 0.33F));
            addEyePart(parts, "eye_highlight", side, CubeListBuilder.create().texOffs(0, 0)
                    .addBox(-1.18F, 0.72F, 1.40F, 0.85F, 0.85F, 0.1F));
            addEyePart(parts, "eye_glint", side, CubeListBuilder.create().texOffs(0, 0)
                    .addBox(0.74F, -1.16F, 1.40F, 0.43F, 0.43F, 0.1F));
        }
        add(parts, "antennae", CubeListBuilder.create().texOffs(0, 0)
                .addBox(-3.75F, 14.25F, 2.5F, 1.05F, 2.5F, 1.0F)
                .addBox(2.7F, 14.25F, 2.5F, 1.05F, 2.5F, 1.0F)
                .addBox(-4.8F, 16.3F, 2.5F, 1.6F, 0.9F, 1.45F)
                .addBox(3.2F, 16.3F, 2.5F, 1.6F, 0.9F, 1.45F));
        add(parts, "antenna_tips", CubeListBuilder.create().texOffs(0, 0)
                .addBox(-4.85F, 15.9F, 2.72F, 0.8F, 0.85F, 1.05F)
                .addBox(4.05F, 15.9F, 2.72F, 0.8F, 0.85F, 1.05F));
        addLongAntenna(parts, "long_antenna_left", -1);
        addLongAntenna(parts, "long_antenna_right", 1);
        for (int side : new int[]{-1, 1}) {
            String suffix = side < 0 ? "_left" : "_right";
            PartPose pose = PartPose.offsetAndRotation(side * 4.67F, 13.73F, 5.85F, -0.18F, 0.34F * side, -0.16F * side);
            parts.addOrReplaceChild("crystal" + suffix, CubeListBuilder.create().texOffs(0, 0)
                    .addBox(-0.72F, -0.45F, -0.6F, 1.44F, 2.03F, 1.2F)
                    .addBox(-0.48F, 1.5F, -0.42F, 0.96F, 0.67F, 0.84F)
                    .addBox(-0.23F, 2.1F, -0.24F, 0.46F, 0.38F, 0.48F), pose);
            parts.addOrReplaceChild("crystal_facet" + suffix, CubeListBuilder.create().texOffs(0, 0)
                    .addBox(-0.5F, 0.05F, 0.57F, 0.28F, 1.33F, 0.05F)
                    .addBox(-0.31F, 1.53F, 0.39F, 0.23F, 0.54F, 0.05F), pose);
        }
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

        root = LayerDefinition.create(mesh, 128, 64).bakeRoot();
    }

    private static PartDefinition add(PartDefinition parts, String name, CubeListBuilder cubes) {
        return parts.addOrReplaceChild(name, cubes, PartPose.ZERO);
    }

    private static void addFurTuft(PartDefinition parent, String name, float x, float y, float z, float pitch, float roll) {
        parent.addOrReplaceChild(name, CubeListBuilder.create().texOffs(FUR_U, 40)
                        .addBox(-0.78F, -0.5F, -0.76F, 1.56F, 2.07F, 1.52F)
                        .addBox(-0.43F, 1.48F, -0.56F, 0.94F, 0.76F, 1.03F),
                PartPose.offsetAndRotation(x, y, z, pitch, 0, roll));
    }

    private static void addSideSpots(PartDefinition parts, String name, float side, float[][] left, float[][] right) {
        CubeListBuilder cubes = CubeListBuilder.create().texOffs(0, 0);
        for (float[] spot : left) {
            cubes.addBox(-side - 0.04F, spot[0], spot[1], 0.05F, spot[2], spot[3]);
        }
        for (float[] spot : right) {
            cubes.addBox(side - 0.01F, spot[0], spot[1], 0.05F, spot[2], spot[3]);
        }
        add(parts, name, cubes);
    }

    private static void addEyePart(PartDefinition parts, String name, int side, CubeListBuilder cubes) {
        parts.addOrReplaceChild(name + (side < 0 ? "_left" : "_right"), cubes,
                PartPose.offsetAndRotation(side * 4.4F, 10.7F, 7.18F, 0, side * 0.29F, 0));
    }

    private static void addLongAntenna(PartDefinition parts, String name, int side) {
        float bend = side * 0.46F;
        parts.addOrReplaceChild(name, CubeListBuilder.create().texOffs(0, 0)
                        .addBox(-0.43F, -0.3F, -0.41F, 0.86F, 3.03F, 0.82F)
                        .addBox(bend - 0.36F, 2.55F, -0.24F, 0.72F, 1.80F, 0.72F)
                        .addBox(bend * 2 - 0.33F, 4.12F, -0.13F, 0.75F, 0.57F, 0.74F),
                PartPose.offset(side * 3.2F, 14.56F, 2.65F));
    }

    private static CubeListBuilder eyeDisc(float width, float height, float z, float depth) {
        // Stepped corners keep the eye rounded in silhouette using opaque voxel geometry.
        return CubeListBuilder.create().texOffs(0, 0)
                .addBox(-width * 0.50F, -height * 0.22F, z, width, height * 0.44F, depth)
                .addBox(-width * 0.43F, -height * 0.39F, z, width * 0.86F, height * 0.17F, depth)
                .addBox(-width * 0.43F, height * 0.22F, z, width * 0.86F, height * 0.17F, depth)
                .addBox(-width * 0.29F, -height * 0.50F, z, width * 0.58F, height * 0.11F, depth)
                .addBox(-width * 0.29F, height * 0.39F, z, width * 0.58F, height * 0.11F, depth);
    }

    void renderHead(PoseStack poses, VertexConsumer vertices, int light, int overlay,
                    CaterpillarVariant variant, int traits, float antennaSway) {
        Palette palette = palette(variant);
        renderBody(poses, vertices, light, overlay, palette, "head_shell", palette.head, "head_fur", "head_spots", traits);
        draw("muzzle", poses, vertices, light, overlay, palette.belly);
        if (CaterpillarVisualTrait.BONE_VISOR.isSet(traits)) {
            draw("grille", poses, vertices, light, overlay, BONE);
        }
        boolean eclipse = variant == CaterpillarVariant.ECLIPSE;
        draw("smile", poses, vertices, light, overlay, eclipse ? 0xFF181719 : MOUTH);
        drawEyes("eye_rim_left", "eye_rim_right", poses, vertices, light, overlay, EYE_RIM);
        int eyeLight = eclipse ? LightTexture.FULL_BRIGHT : light;
        drawEyes("eye_iris_left", "eye_iris_right", poses, vertices, eyeLight, overlay, palette.iris);
        drawEyes("eye_pupil_left", "eye_pupil_right", poses, vertices, eyeLight, overlay, eclipse ? ECLIPSE_PUPIL : PUPIL);
        drawEyes("eye_highlight_left", "eye_highlight_right", poses, vertices, eyeLight, overlay, eclipse ? 0xFFFFC6BC : HIGHLIGHTS);
        drawEyes("eye_glint_left", "eye_glint_right", poses, vertices, eyeLight, overlay, eclipse ? 0xFFFF7F75 : SOFT_HIGHLIGHT);
        if (CaterpillarVisualTrait.LONG_ANTENNAE.isSet(traits)) {
            ModelPart left = root.getChild("long_antenna_left");
            ModelPart right = root.getChild("long_antenna_right");
            left.zRot = 0.22F + antennaSway;
            right.zRot = -0.22F + antennaSway;
            left.render(poses, vertices, light, overlay, palette.antennae);
            right.render(poses, vertices, light, overlay, palette.antennae);
        } else {
            draw("antennae", poses, vertices, light, overlay, palette.antennae);
            draw("antenna_tips", poses, vertices, light, overlay, palette.spots);
        }
        if (CaterpillarVisualTrait.CRYSTAL_HORNS.isSet(traits)) {
            drawEyes("crystal_left", "crystal_right", poses, vertices, light, overlay, CRYSTAL);
            drawEyes("crystal_facet_left", "crystal_facet_right", poses, vertices, light, overlay, CRYSTAL_FACET);
        }
    }

    void renderSegment(PoseStack poses, VertexConsumer vertices, int light, int overlay, int segment,
                       CaterpillarVariant variant, int traits) {
        Palette palette = palette(variant);
        renderBody(poses, vertices, light, overlay, palette, "segment_shell",
                segment == 0 ? palette.middle : palette.tail, "segment_fur",
                segment % 2 == 0 ? "front_spots" : "rear_spots", traits);
        if (CaterpillarVisualTrait.SIDE_SPIKES.isSet(traits)) {
            draw("side_spikes", poses, vertices, light, overlay, BONE);
        }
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
                            Palette palette, String shell, int shellColor, String fur, String spots, int traits) {
        draw(shell, poses, vertices, light, overlay, shellColor);
        draw("belly", poses, vertices, light, overlay, palette.belly);
        draw("feet", poses, vertices, light, overlay, palette.feet);
        if (CaterpillarVisualTrait.FLUFFY_CREST.isSet(traits)) {
            draw(fur, poses, vertices, light, overlay, palette.fur);
        }
        if (palette != ECLIPSE) {
            draw(spots, poses, vertices, light, overlay, palette.spots);
        }
    }

    private void drawEyes(String left, String right, PoseStack poses, VertexConsumer vertices, int light, int overlay, int color) {
        draw(left, poses, vertices, light, overlay, color);
        draw(right, poses, vertices, light, overlay, color);
    }

    private void draw(String part, PoseStack poses, VertexConsumer vertices, int light, int overlay, int color) {
        root.getChild(part).render(poses, vertices, light, overlay, color);
    }

    private static Palette palette(CaterpillarVariant variant) {
        return switch (variant) {
            case FOREST -> FOREST;
            case TWILIGHT -> TWILIGHT;
            case AZURE -> AZURE;
            case SAND -> SAND;
            case ECLIPSE -> ECLIPSE;
        };
    }

    private record Palette(int head, int middle, int tail, int belly, int spots, int fur, int iris, int feet, int antennae) {}

    private record CargoColors(int box, int frame, int fittings) {}
}

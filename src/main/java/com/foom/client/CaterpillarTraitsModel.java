package com.foom.client;

import com.foom.entity.CaterpillarVisualTrait;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.LightTexture;

final class CaterpillarTraitsModel {
    private static final int IVORY = 0xFFF0DFC1;
    private static final int BONE_SHADE = 0xFFB4A68A;
    private static final int HORN = 0xFF4CC9D5;
    private static final int HORN_FACET = 0xFFB8FFF4;
    private final ModelPart root;
    private final ModelPart[] antennae = new ModelPart[2];

    CaterpillarTraitsModel() {
        this(createLegacyModel());
    }

    CaterpillarTraitsModel(ModelPart root) {
        this.root = root;
        antennae[0] = root.getChild("antenna_left");
        antennae[1] = root.getChild("antenna_right");
    }

    private static ModelPart createLegacyModel() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition parts = mesh.getRoot();
        add(parts, "visor", box()
                .addBox(-6.78F, 13.8F, 5.55F, 13.56F, 1.75F, 2.9F)
                .addBox(-5.2F, 15.43F, 5.7F, 10.4F, 0.88F, 1.95F)
                .addBox(-0.92F, 9.2F, 7.9F, 1.84F, 4.75F, 1.0F)
                .addBox(-0.62F, 8.33F, 8.0F, 1.24F, 1.1F, 1.27F), PartPose.ZERO);

        PartDefinition headCrest = add(parts, "head_crest", box(), PartPose.ZERO);
        tuft(headCrest, "sweep", 0.0F, 15.0F, 3.6F, -0.5F, -0.18F, 5.8F);
        tuft(headCrest, "fringe", -1.8F, 14.7F, 4.4F, -0.18F, 0.32F, 4.3F);

        PartDefinition splitCrest = add(parts, "split_crest", box(), PartPose.ZERO);
        tuft(splitCrest, "left", -1.83F, 15.0F, 3.0F, -0.55F, 0.31F, 5.5F);
        tuft(splitCrest, "right", 1.72F, 15.05F, 3.1F, -0.55F, -0.25F, 4.9F);

        PartDefinition deckCrest = add(parts, "deck_crest", box(), PartPose.ZERO);
        tuft(deckCrest, "back", -0.4F, 13.9F, -2.45F, -0.38F, 0.22F, 5.4F);
        tuft(deckCrest, "middle", 1.3F, 14.1F, 0.4F, -0.49F, -0.25F, 5.0F);
        tuft(deckCrest, "front", -0.7F, 13.9F, 3.1F, -0.37F, 0.36F, 4.3F);

        PartDefinition cargoCrest = add(parts, "cargo_crest", box(), PartPose.ZERO);
        for (int side : new int[]{-1, 1}) {
            String suffix = side < 0 ? "_left" : "_right";
            PartDefinition antenna = add(parts, "antenna" + suffix, box(), PartPose.offset(side * 4.55F, 15.0F, 1.25F));
            add(antenna, "stalk", box().addBox(-0.55F, -0.8F, -0.53F, 1.1F, 4.35F, 1.06F)
                    .addBox(side * 0.65F - 0.51F, 3.0F, -0.8F, 1.02F, 3.35F, 1.0F)
                    .addBox(side * 1.38F - 0.54F, 5.72F, -1.18F, 1.08F, 3.05F, 1.1F),
                    PartPose.offsetAndRotation(0, 0, 0, -0.12F, 0, -side * 0.10F));
            add(antenna, "tip", box()
                    .addBox(-0.98F, -0.8F, -1.0F, 1.96F, 2.56F, 2.0F)
                    .addBox(-0.68F, 1.70F, -0.69F, 1.36F, 0.72F, 1.38F),
                    PartPose.offsetAndRotation(side * 2.05F, 8.7F, -1.84F, -0.12F, 0, side * 0.18F));
            add(parts, "visor_cheek" + suffix, box()
                    .addBox(-0.82F, -0.9F, -3.7F, 1.64F, 2.1F, 3.82F)
                    .addBox(-1.06F, 0.38F, -3.1F, 2.12F, 1.35F, 3.14F),
                    PartPose.offsetAndRotation(side * 6.84F, 14.16F, 7.05F, 0.1F, side * -0.12F, side * 0.12F));
            PartPose hornPose = PartPose.offsetAndRotation(side * 4.62F, 14.94F, 5.23F, -0.32F, 0.26F * side, -0.20F * side);
            add(parts, "horn" + suffix, box().addBox(-1.58F, -0.65F, -1.48F, 3.16F, 3.5F, 2.96F)
                    .addBox(-1.28F, 2.72F, -1.24F, 2.56F, 3.27F, 2.48F)
                    .addBox(-0.73F, 5.86F, -0.78F, 1.46F, 2.32F, 1.56F)
                    .addBox(-0.37F, 8.06F, -0.49F, 0.74F, 1.11F, 0.98F), hornPose);
            add(parts, "facet" + suffix, box()
                    .addBox(-0.94F, 0.27F, 1.42F, 0.61F, 2.4F, 0.10F)
                    .addBox(-0.77F, 2.93F, 1.18F, 0.51F, 2.84F, 0.10F)
                    .addBox(-0.46F, 6.02F, 0.73F, 0.36F, 1.83F, 0.09F), hornPose);

            PartDefinition spike = add(parts, "spike" + suffix, box(),
                    PartPose.offsetAndRotation(side * 7.05F, 8.4F, -3.35F, -0.14F, 0, -side * 0.93F));
            add(spike, "socket", box().addBox(-2.12F, -1.0F, -2.04F, 4.24F, 2.9F, 4.08F), PartPose.ZERO);
            add(spike, "point", box().addBox(-1.55F, 1.66F, -1.57F, 3.1F, 2.41F, 3.14F)
                    .addBox(-1.04F, 3.87F, -1.06F, 2.08F, 2.25F, 2.12F)
                    .addBox(-0.52F, 5.97F, -0.55F, 1.04F, 1.9F, 1.10F)
                    .addBox(-0.22F, 7.73F, -0.23F, 0.44F, 0.73F, 0.46F), PartPose.ZERO);
            tuft(cargoCrest, "edge" + suffix, side * 6.58F, 13.0F, -4.8F, -0.35F, -side * 0.35F, 5.25F);
            tuft(cargoCrest, "shoulder" + suffix, side * 6.9F, 13.0F, 3.8F, -0.30F, -side * 0.26F, 4.3F);
        }

        return LayerDefinition.create(mesh, 128, 64).bakeRoot();
    }

    static CubeListBuilder box() {
        return CubeListBuilder.create().texOffs(0, 0);
    }

    static PartDefinition add(PartDefinition parent, String name, CubeListBuilder cubes, PartPose transform) {
        return parent.addOrReplaceChild(name, cubes, transform);
    }

    private static void tuft(PartDefinition parent, String name, float x, float y, float z,
                             float pitch, float roll, float height) {
        add(parent, name, CubeListBuilder.create().texOffs(64, 37)
                .addBox(-1.82F, -0.8F, -1.55F, 3.64F, height * 0.58F + 0.8F, 3.1F)
                .addBox(-1.22F, height * 0.41F, -1.33F, 2.44F, height * 0.38F, 2.62F)
                .addBox(-0.67F, height * 0.73F, -1.13F, 1.34F, height * 0.29F, 1.66F)
                .addBox(-2.19F, height * 0.09F, -1.04F, 1.12F, height * 0.51F, 1.85F)
                .addBox(1.25F, height * 0.15F, -1.44F, 0.93F, height * 0.53F, 1.16F),
                PartPose.offsetAndRotation(x, y, z, pitch, 0, roll));
    }

    void head(PoseStack poses, VertexConsumer buffer, int light, int overlay, int traits, int stemColor, int tipsColor,
              int furColor, float antennaSway, float antennaPitch, int glowColor, boolean charged) {
        boolean horns = CaterpillarVisualTrait.CRYSTAL_HORNS.isSet(traits);
        if (CaterpillarVisualTrait.FLUFFY_CREST.isSet(traits)) {
            draw(horns ? "split_crest" : "head_crest", poses, buffer, light, overlay, furColor);
        }
        if (CaterpillarVisualTrait.BONE_VISOR.isSet(traits)) {
            draw("visor_cheek_left", poses, buffer, light, overlay, BONE_SHADE);
            draw("visor_cheek_right", poses, buffer, light, overlay, BONE_SHADE);
            draw("visor", poses, buffer, light, overlay, IVORY);
        }
        if (CaterpillarVisualTrait.LONG_ANTENNAE.isSet(traits)) {
            for (int i = 0; i < antennae.length; i++) {
                ModelPart antenna = antennae[i];
                int side = i == 0 ? -1 : 1;
                antenna.x = side * (horns ? 5.85F : 4.55F);
                antenna.zRot = -side * 0.11F + antennaSway;
                antenna.xRot = antennaSway * 0.42F + antennaPitch;
                poses.pushPose();
                antenna.translateAndRotate(poses);
                antenna.getChild("stalk").render(poses, buffer, light, overlay, stemColor);
                antenna.getChild("tip").render(poses, buffer, glowColor != 0 ? LightTexture.FULL_BRIGHT : light, overlay,
                        glowColor != 0 ? glowColor : tipsColor);
                poses.popPose();
            }
        }
        if (horns) {
            int facetLight = charged ? LightTexture.FULL_BRIGHT : light;
            draw("horn_left", poses, buffer, light, overlay, charged ? 0xFF94F8FF : HORN);
            draw("horn_right", poses, buffer, light, overlay, charged ? 0xFF94F8FF : HORN);
            draw("facet_left", poses, buffer, facetLight, overlay, HORN_FACET);
            draw("facet_right", poses, buffer, facetLight, overlay, HORN_FACET);
        }
    }

    void segment(PoseStack poses, VertexConsumer buffer, int light, int overlay, int traits, int furColor,
                 boolean topOccupied, boolean leftOccupied, boolean rightOccupied) {
        if (CaterpillarVisualTrait.FLUFFY_CREST.isSet(traits)) {
            draw(topOccupied ? "cargo_crest" : "deck_crest", poses, buffer, light, overlay, furColor);
        }
        if (CaterpillarVisualTrait.SIDE_SPIKES.isSet(traits)) {
            spike("spike_left", poses, buffer, light, overlay, leftOccupied);
            spike("spike_right", poses, buffer, light, overlay, rightOccupied);
        }
    }

    private void spike(String name, PoseStack poses, VertexConsumer buffer, int light, int overlay, boolean occupied) {
        ModelPart spike = root.getChild(name);
        spike.z = occupied ? -5.8F : -3.35F;
        spike.y = occupied ? 7.7F : 8.4F;
        poses.pushPose();
        spike.translateAndRotate(poses);
        spike.getChild("socket").render(poses, buffer, light, overlay, BONE_SHADE);
        spike.getChild("point").render(poses, buffer, light, overlay, IVORY);
        poses.popPose();
    }

    private void draw(String name, PoseStack poses, VertexConsumer buffer, int light, int overlay, int color) {
        root.getChild(name).render(poses, buffer, light, overlay, color);
    }
}

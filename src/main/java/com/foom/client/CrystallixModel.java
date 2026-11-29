package com.foom.client;

import com.foom.entity.CrystallixVariant;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.util.Mth;

final class CrystallixModel {
    private static final int WHITE = 0xFFFFFFFF;
    private static final float[] LEG_DEPTHS = {3.1F, -0.3F, -3.6F, -6.6F};

    private final ModelPart root;
    private final ModelPart jaw;
    private final ModelPart glints;
    private final ModelPart meleeCrystal;
    private final ModelPart rangedCrystals;
    private final ModelPart[] legs = new ModelPart[8];

    CrystallixModel() {
        this(createLegacyModel());
        meleeCrystal.xScale = 1.85F;
        meleeCrystal.zScale = 3.15F;
    }

    CrystallixModel(ModelPart root) {
        this.root = root;
        jaw = root.getChild("jaw");
        glints = root.getChild("eyes");
        meleeCrystal = root.getChild("melee_crystal");
        rangedCrystals = root.getChild("ranged_crystals");
        for (int pair = 0; pair < LEG_DEPTHS.length; pair++) {
            legs[pair * 2] = root.getChild(legName(pair, -1));
            legs[pair * 2 + 1] = root.getChild(legName(pair, 1));
        }
    }

    private static ModelPart createLegacyModel() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition parts = mesh.getRoot();
        parts.addOrReplaceChild("shell", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-5.5F, 2.5F, 2.3F, 11.0F, 7.4F, 5.6F)
                .texOffs(0, 20).addBox(-4.7F, 3.2F, 6.8F, 9.4F, 5.2F, 2.2F)
                .texOffs(0, 20).addBox(-4.7F, 2.8F, -8.4F, 9.4F, 5.4F, 3.4F)
                .texOffs(0, 20).addBox(-5.5F, 3.0F, -5.0F, 11.0F, 5.4F, 3.6F)
                .texOffs(0, 20).addBox(-5.7F, 3.0F, -1.4F, 11.4F, 5.4F, 3.9F), PartPose.ZERO);

        for (int segment = 0; segment < 3; segment++) {
            float width = 13.0F - segment * 0.7F;
            float depth = 2.8F - segment * 0.15F;
            float z = 1.2F - segment * 3.45F;
            float top = 9.8F - segment * 0.55F;
            parts.addOrReplaceChild("plate_" + segment, CubeListBuilder.create()
                    .texOffs(0, 0).addBox(-width / 2, 4.2F, -depth / 2, width, top - 4.2F, depth)
                    .texOffs(1, 20).addBox(-width / 2 + 0.8F, top - 0.1F, -depth / 2 + 0.2F,
                            width - 1.6F, 0.85F, depth - 0.4F), PartPose.offset(0, 0, z));
            addFissure(parts, segment, -1, width, z, top);
            addFissure(parts, segment, 1, width, z, top);
        }

        parts.addOrReplaceChild("eye_sockets", CubeListBuilder.create()
                .texOffs(44, 38).addBox(-4.7F, 5.4F, 8.65F, 3.55F, 2.65F, 0.5F)
                .texOffs(44, 38).addBox(1.15F, 5.4F, 8.65F, 3.55F, 2.65F, 0.5F)
                .texOffs(44, 38).addBox(-3.15F, 3.35F, 8.4F, 6.3F, 1.7F, 0.55F), PartPose.ZERO);
        parts.addOrReplaceChild("bone_mask", CubeListBuilder.create()
                .texOffs(0, 39).addBox(-5.25F, 8.9F, 3.45F, 10.5F, 1.65F, 2.1F)
                .texOffs(0, 46).addBox(-1.1F, 8.6F, 5.3F, 2.2F, 1.55F, 3.8F)
                .texOffs(0, 54).addBox(-0.84F, 6.35F, 8.5F, 1.68F, 2.6F, 0.95F), PartPose.ZERO);
        for (int side : new int[]{-1, 1}) {
            parts.addOrReplaceChild("brow_" + side, CubeListBuilder.create()
                    .texOffs(0, 40).addBox(-2.4F, -0.72F, -0.55F, 4.8F, 1.44F, 1.15F),
                    PartPose.offsetAndRotation(side * 2.68F, 8.62F, 8.55F, 0, 0, side * 0.30F));
            parts.addOrReplaceChild("cheek_" + side, CubeListBuilder.create()
                    .texOffs(12, 45).addBox(-0.75F, -2.0F, -2.2F, 1.5F, 4.0F, 4.4F)
                    .texOffs(0, 52).addBox(-0.95F, 1.45F, -1.5F, 1.9F, 1.2F, 3.0F),
                    PartPose.offsetAndRotation(side * 5.2F, 7.4F, 6.0F, 0.12F, side * -0.1F, side * 0.12F));
        }

        parts.addOrReplaceChild("jaw", CubeListBuilder.create()
                .texOffs(0, 20).addBox(-4.2F, -0.7F, 0.6F, 8.4F, 1.55F, 3.4F)
                .texOffs(0, 40).addBox(-3.9F, 0.1F, 3.7F, 7.8F, 0.85F, 0.9F)
                .texOffs(0, 54).addBox(-3.55F, 0.65F, 3.7F, 1.05F, 0.8F, 0.85F)
                .texOffs(0, 54).addBox(2.5F, 0.65F, 3.7F, 1.05F, 0.8F, 0.85F),
                PartPose.offset(0, 3.35F, 4.55F));

        parts.addOrReplaceChild("eyes", CubeListBuilder.create()
                .texOffs(44, 49).addBox(-4.24F, 6.05F, 9.13F, 2.25F, 1.38F, 0.22F)
                .texOffs(44, 49).addBox(1.99F, 6.05F, 9.13F, 2.25F, 1.38F, 0.22F)
                .texOffs(58, 57).addBox(-3.8F, 6.66F, 9.35F, 0.82F, 0.54F, 0.1F)
                .texOffs(58, 57).addBox(2.9F, 6.66F, 9.35F, 0.82F, 0.54F, 0.1F), PartPose.ZERO);

        for (int pair = 0; pair < LEG_DEPTHS.length; pair++) {
            for (int side : new int[]{-1, 1}) {
                float x = side * (4.9F - pair * 0.23F);
                parts.addOrReplaceChild(legName(pair, side), CubeListBuilder.create()
                        .texOffs(44, 0).addBox(-1.1F, -1.85F, -0.9F, 2.2F, 2.4F, 1.8F)
                        .texOffs(44, 7).addBox(-0.85F, -3.55F, -1.03F, 1.7F, 2.15F, 1.73F),
                        PartPose.offsetAndRotation(x, 3.75F, LEG_DEPTHS[pair], 0, side * 0.15F, side * 0.32F));
            }
        }

        addCrystal(parts, "melee_crystal", 0, 9.35F, -2.5F, 1.0F, 0.04F, 0);
        PartDefinition ranged = parts.addOrReplaceChild("ranged_crystals", CubeListBuilder.create(), PartPose.ZERO);
        addCrystal(ranged, "left", -3.8F, 9.45F, -1.15F, 0.77F, 0.58F, 0.15F);
        addCrystal(ranged, "right", 3.8F, 9.45F, -1.15F, 0.77F, 0.58F, -0.15F);
        addCrystal(ranged, "rear", 0, 8.85F, -5.65F, 1.0F, 0.56F, 0);
        return LayerDefinition.create(mesh, 64, 64).bakeRoot();
    }

    private static String legName(int pair, int side) {
        return "leg_" + pair + "_" + side;
    }

    private static void addFissure(PartDefinition parts, int segment, int side, float width, float z, float top) {
        float x = side * (width / 2 + 0.03F);
        float fault = segment % 2 == 0 ? side : -side;
        parts.addOrReplaceChild("fissure_upper_" + segment + "_" + side, CubeListBuilder.create()
                .texOffs(45, 54).addBox(-0.06F, -1.4F, -0.25F, 0.12F, 2.8F, 0.50F),
                PartPose.offsetAndRotation(x, top - 1.61F, z + 0.47F * fault, fault * 0.24F, 0, 0));
        parts.addOrReplaceChild("fissure_lower_" + segment + "_" + side, CubeListBuilder.create()
                .texOffs(50, 55).addBox(-0.065F, -1.25F, -0.22F, 0.13F, 2.5F, 0.44F),
                PartPose.offsetAndRotation(x, top - 3.70F, z + 0.26F * fault, -fault * 0.48F, 0, 0));
        parts.addOrReplaceChild("fissure_branch_" + segment + "_" + side, CubeListBuilder.create()
                .texOffs(53, 54).addBox(-0.06F, -0.75F, -0.17F, 0.12F, 1.5F, 0.34F),
                PartPose.offsetAndRotation(x, top - 3.08F, z + 0.81F * fault, -fault * 0.82F, 0, 0));
    }

    private static void addCrystal(PartDefinition parts, String name, float x, float y, float z,
                                   float size, float pitch, float roll) {
        parts.addOrReplaceChild(name, CubeListBuilder.create()
                .texOffs(44, 15).addBox(-2.0F * size, -0.6F, -1.6F * size, 4.0F * size, 3.0F * size, 3.2F * size)
                .texOffs(44, 22).addBox(-1.75F * size, 2.25F * size, -1.4F * size, 3.5F * size, 3.2F * size, 2.8F * size)
                .texOffs(44, 29).addBox(-1.12F * size, 5.3F * size, -0.78F * size, 2.5F * size, 1.55F * size, 1.75F * size)
                .texOffs(55, 32).addBox(-0.48F * size, 6.7F * size, -0.40F * size, 1.45F * size, 1.2F * size, 0.98F * size),
                PartPose.offsetAndRotation(x, y, z, pitch, 0, roll));
    }

    void render(PoseStack poses, VertexConsumer vertices, int light, int overlay, CrystallixVariant variant,
                float attack, float stride, float movement) {
        boolean ranged = variant == CrystallixVariant.RANGED;
        meleeCrystal.visible = !ranged;
        rangedCrystals.visible = ranged;
        jaw.xRot = attack * 0.43F;
        for (int index = 0; index < legs.length; index++) {
            ModelPart leg = legs[index];
            // Opposite legs alternate, with a short delay between adjacent pairs.
            float phase = stride - (index / 2) * 0.65F * Mth.PI + (index % 2) * Mth.PI;
            leg.xRot = Mth.cos(phase) * movement * 0.65F;
            leg.y = leg.getInitialPose().y + Math.max(0.0F, Mth.sin(phase)) * movement * 1.05F;
        }
        glints.visible = false;
        root.render(poses, vertices, light, overlay, WHITE);
        glints.visible = true;
        glints.render(poses, vertices, LightTexture.FULL_BRIGHT, overlay, WHITE);
    }
}

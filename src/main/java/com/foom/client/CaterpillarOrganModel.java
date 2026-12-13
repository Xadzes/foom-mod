package com.foom.client;

import com.foom.entity.CaterpillarMotion;
import static com.foom.entity.CaterpillarAbility.*;

import com.foom.entity.CaterpillarGenome;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.LightTexture;

final class CaterpillarOrganModel {
    private final ModelPart root;
    private final ModelPart furBed = createFurBed();

    CaterpillarOrganModel(ModelPart root) {
        this.root = root;
    }

    ModelPart part(String name) { return root.getChild(name); }

    ModelPart furBed(boolean occupied) { return furBed.getChild(occupied ? "rim" : "cushion"); }

    CaterpillarOrganModel() {
        var mesh = new MeshDefinition();
        var parts = mesh.getRoot();
        for (int side : new int[]{-1, 1}) {
            String suffix = side < 0 ? "_left" : "_right";
            add(parts, "armor" + suffix, box()
                    .addBox(-1.1F, -1.35F, -4.7F, 2.2F, 3.1F, 9.4F)
                    .addBox(-0.95F, 1.55F, -3.65F, 1.9F, 1.0F, 7.3F),
                    PartPose.offsetAndRotation(side * 6.66F, 11.9F, 0, 0, 0, side * 0.33F));
            var gill = add(parts, "gill" + suffix, box().addBox(-0.75F, -1.72F, -1.2F, 1.5F, 3.44F, 2.4F),
                    PartPose.offset(side * 7.85F, 10.2F, -5.9F));
            for (int i = -1; i <= 1; i++) {
                add(gill, "frond_" + i, box().addBox(side < 0 ? -2.7F : 0, -0.34F, -0.4F, 2.7F, 0.68F, 0.8F),
                        PartPose.offsetAndRotation(0, i * 1.03F, 0, 0, side * -0.45F, side * i * 0.25F));
            }
            add(parts, "fin" + suffix, box()
                    .addBox(side < 0 ? -5.2F : 0, -0.36F, -3.0F, 5.2F, 0.72F, 6.0F)
                    .addBox(side < 0 ? -7.0F : 4.7F, -0.32F, -2.8F, 2.3F, 0.64F, 4.4F)
                    .addBox(side < 0 ? -7.8F : 6.8F, -0.26F, -2.43F, 1.0F, 0.52F, 2.8F),
                    PartPose.offsetAndRotation(side * 5.6F, 4.0F, 0, 0, side * 0.46F, -side * 0.12F));
            add(parts, "claw" + suffix, box()
                    .addBox(-1.0F, -0.9F, -1.5F, 2.0F, 1.8F, 4.7F)
                    .addBox(-1.35F, -0.7F, 2.7F, 0.91F, 1.45F, 2.4F)
                    .addBox(0.44F, -0.7F, 2.7F, 0.91F, 1.45F, 2.4F),
                    PartPose.offsetAndRotation(side * 5.8F, 3.1F, 6.5F, 0.18F, side * 0.20F, 0));
            add(parts, "scanner" + suffix, box()
                    .addBox(-0.34F, 0, -0.34F, 0.68F, 5.0F, 0.68F)
                    .addBox(-1.25F, 4.0F, -0.56F, 2.5F, 0.75F, 1.12F)
                    .addBox(-1.4F, 4.65F, -0.44F, 0.52F, 1.8F, 0.9F)
                    .addBox(0.88F, 4.65F, -0.44F, 0.52F, 1.8F, 0.9F),
                    PartPose.offsetAndRotation(side * 5.1F, 16.0F, 2.45F, -0.20F, 0, -side * 0.43F));
            add(parts, "glow_scan" + suffix, box().addBox(-0.84F, -0.65F, -0.65F, 1.68F, 1.3F, 1.3F),
                    PartPose.offset(side * 7.74F, 21.6F, 1.15F));
            add(parts, "electric" + suffix, crystal(1.6F, 3.7F),
                    PartPose.offsetAndRotation(side * 6.97F, 12.3F, -2.84F, 0.19F, 0, -side * 0.25F));
            add(parts, "wing" + suffix, box()
                    .addBox(side < 0 ? -13.5F : 0, -0.24F, -1.5F, 13.5F, 0.48F, 6.0F)
                    .addBox(side < 0 ? -19.0F : 12.8F, -0.19F, -1.1F, 6.2F, 0.38F, 4.3F)
                    .addBox(side < 0 ? -15.5F : 4.1F, -0.21F, -5.5F, 11.4F, 0.42F, 4.0F),
                    PartPose.offsetAndRotation(side * 7.72F, 14.2F, 1.3F, 0.12F, side * 0.19F, side * 0.47F));
            add(parts, "wing_spar" + suffix, box()
                    .addBox(side < 0 ? -18.7F : 0, -0.12F, 3.68F, 18.7F, 0.7F, 0.7F)
                    .addBox(side < 0 ? -13.35F : 2.9F, 0.19F, -1.24F, 10.45F, 0.28F, 0.55F),
                    PartPose.offsetAndRotation(side * 7.72F, 14.2F, 1.3F, 0.12F, side * 0.19F, side * 0.47F));
        }
        var tail = add(parts, "spring_tail", box()
                .addBox(-2.35F, -1.21F, -3.9F, 4.7F, 2.95F, 4.25F)
                .addBox(-1.68F, 1.51F, -2.75F, 3.36F, 0.58F, 2.25F),
                PartPose.offset(0, 5.5F, -5.4F));
        var flex = add(tail, "flex", box()
                .addBox(-1.84F, -1.08F, -3.35F, 3.68F, 2.35F, 3.6F)
                .addBox(-1.70F, 1.13F, -2.9F, 3.4F, 0.46F, 1.15F),
                PartPose.offset(0, 0, -3.64F));
        add(flex, "tip", box()
                .addBox(-1.23F, -0.75F, -2.46F, 2.46F, 1.64F, 2.65F)
                .addBox(-1.42F, -0.96F, -2.56F, 2.84F, 1.05F, 1.3F),
                PartPose.offset(0, 0, -3.1F));
        add(parts, "symbiont", crystal(3.35F, 6.3F),
                PartPose.offsetAndRotation(0, 14.2F, -1.0F, 0.24F, 0.52F, 0));
        add(parts, "camouflage", box()
                .addBox(-7.72F, 7.3F, -3.85F, 0.09F, 2.8F, 3.5F)
                .addBox(-7.72F, 8.2F, 0.55F, 0.09F, 2.2F, 2.7F)
                .addBox(7.63F, 7.1F, -4.7F, 0.09F, 1.9F, 3.5F)
                .addBox(7.63F, 9.1F, -1.3F, 0.09F, 2.1F, 2.9F)
                .addBox(7.63F, 6.9F, 2.4F, 0.09F, 1.4F, 2.4F), PartPose.ZERO);
        root = LayerDefinition.create(mesh, 128, 64).bakeRoot();
    }

    void gills(PoseStack pose, VertexConsumer buffer, int light, int overlay) {
        pair("gill", pose, buffer, light, overlay, 0xFFDB837C);
    }

    void scanner(PoseStack pose, VertexConsumer buffer, int light, int overlay, CaterpillarMotion motion) {
        pair("scanner", pose, buffer, light, overlay, 0xFF48A9A9);
        if (motion.scan() > 0) {
            int pulse = net.minecraft.util.Mth.color(0.35F + motion.scan() * 0.45F, 1, 0.94F) | 0xFF000000;
            pair("glow_scan", pose, buffer, LightTexture.FULL_BRIGHT, overlay, pulse);
        } else if (motion.antennaGlow() != 0) {
            pair("glow_scan", pose, buffer, LightTexture.FULL_BRIGHT, overlay, motion.antennaGlow());
        }
    }

    void segment(PoseStack pose, VertexConsumer buffer, int light, int overlay, CaterpillarGenome genome,
                 int index, int count, int symbiontSegment, boolean top, boolean left, boolean right, CaterpillarMotion motion) {
        if (index == count - 1 && genome.supports(FUR_BED)) {
            furBed.getChild(top ? "rim" : "cushion").render(pose, buffer, light, overlay, 0xFFEAD8BE);
        }
        if (genome.supports(ARMOR)) {
            if (!left) draw("armor_left", pose, buffer, light, overlay, 0xFF9E849F);
            if (!right) draw("armor_right", pose, buffer, light, overlay, 0xFFAE97AF);
        }
        if (genome.supports(CAMOUFLAGE)) draw("camouflage", pose, buffer, light, overlay, 0xFF52653D);
        if (genome.supports(FINS)) {
            poseFin(part("fin_left"), -1, motion);
            poseFin(part("fin_right"), 1, motion);
            pair("fin", pose, buffer, light, overlay, 0xFF6BBBAB);
        }
        if (genome.supports(FRONT_CLAWS) && index == 0) {
            root.getChild("claw_left").xRot = motion.claw();
            root.getChild("claw_right").xRot = motion.claw();
            pair("claw", pose, buffer, light, overlay, 0xFFAD7A5E);
        }
        if (genome.supports(SPRING_LEGS) && index == count - 1) {
            var tail = root.getChild("spring_tail");
            poseSpring(tail, motion);
            tail.render(pose, buffer, light, overlay, 0xFF86646D);
        }
        if (genome.supports(WINGS) && index < 2) {
            for (String wing : new String[]{"wing", "wing_spar"}) {
                root.getChild(wing + "_left").zRot = motion.wings();
                root.getChild(wing + "_right").zRot = -motion.wings();
            }
            pair("wing", pose, buffer, light, overlay, index == 0 ? 0xFFA383DE : 0xFFBF95E3);
            pair("wing_spar", pose, buffer, light, overlay, 0xFF674E9F);
        }
        if (genome.supports(ELECTRIC_SPINES) && index % 2 == 0) {
            int electricLight = LightTexture.pack(Math.max(LightTexture.block(light), (int) (motion.shock() * 15)),
                    LightTexture.sky(light));
            if (!left) draw("electric_left", pose, buffer, electricLight, overlay, 0xFFA3B2FF);
            if (!right) draw("electric_right", pose, buffer, electricLight, overlay, 0xFF84DDFF);
        }
        if (index == symbiontSegment) {
            pose.pushPose();
            if (top) pose.translate(0, 0.04, -0.38);
            int crystalLight = LightTexture.pack(Math.max(LightTexture.block(light), (int) (6 + motion.heal() * 9)),
                    LightTexture.sky(light));
            draw("symbiont", pose, buffer, crystalLight, overlay, 0xFF54E7C1);
            pose.popPose();
        }
    }

    static void poseFin(ModelPart fin, int side, CaterpillarMotion motion) {
        fin.yRot = side * (0.46F + motion.stroke() * 0.47F);
        fin.zRot = -side * (0.12F + motion.stroke() * 0.31F);
    }

    static void poseSpring(ModelPart tail, CaterpillarMotion motion) {
        var flex = tail.getChild("flex");
        tail.xRot = -0.22F - 0.44F * motion.springCompress() + 0.25F * motion.springRelease()
                + 0.22F * motion.springAir() - 0.25F * motion.springLand();
        tail.yRot = motion.roll() * -0.34F;
        flex.xRot = -0.24F + 0.45F * motion.springCompress() + 0.22F * motion.springRelease()
                + 0.19F * motion.springAir();
        flex.getChild("tip").xRot = -0.43F + 0.52F * motion.springCompress() + 0.36F * motion.springRelease();
    }

    private static ModelPart createFurBed() {
        var mesh = new MeshDefinition();
        var rim = mesh.getRoot().addOrReplaceChild("rim", box(), PartPose.ZERO);
        var cushion = mesh.getRoot().addOrReplaceChild("cushion", CubeListBuilder.create().texOffs(64, 37)
                .addBox(-6.5F, 13.1F, -5.3F, 13.0F, 2.4F, 10.6F), PartPose.ZERO);
        for (int side : new int[]{-1, 1}) {
            for (int row = -1; row <= 1; row++) {
                String name = "tuft_" + side + "_" + row;
                CaterpillarTraitsModel.tuft(rim, name, side * 6.4F, 13.3F, row * 3.6F,
                        row * 0.26F, -side * 0.62F, 3.4F);
                CaterpillarTraitsModel.tuft(cushion, name, side * 5.2F, 13.9F, row * 3.6F,
                        row * 0.24F, -side * 0.53F, 3.5F);
            }
        }
        CaterpillarTraitsModel.tuft(cushion, "rear", -1.6F, 14.5F, -3.1F, -0.5F, 0.25F, 3.5F);
        CaterpillarTraitsModel.tuft(cushion, "front", 1.1F, 14.6F, 2.9F, 0.35F, -0.19F, 3.4F);
        return LayerDefinition.create(mesh, 128, 64).bakeRoot();
    }

    private void pair(String part, PoseStack pose, VertexConsumer buffer, int light, int overlay, int color) {
        draw(part + "_left", pose, buffer, light, overlay, color);
        draw(part + "_right", pose, buffer, light, overlay, color);
    }

    private void draw(String part, PoseStack pose, VertexConsumer buffer, int light, int overlay, int color) {
        root.getChild(part).render(pose, buffer, light, overlay, color);
    }

    private static CubeListBuilder crystal(float width, float height) {
        return box().addBox(-width / 2, 0, -width / 2, width, height * 0.56F, width)
                .addBox(-width * 0.32F, height * 0.54F, -width * 0.32F, width * 0.64F, height * 0.29F, width * 0.64F)
                .addBox(-width * 0.16F, height * 0.81F, -width * 0.16F, width * 0.32F, height * 0.19F, width * 0.32F);
    }

    private static CubeListBuilder box() { return CubeListBuilder.create().texOffs(0, 0); }

    private static PartDefinition add(PartDefinition parts, String name, CubeListBuilder cubes, PartPose pose) {
        return parts.addOrReplaceChild(name, cubes, pose);
    }
}

package com.foom.client;

import com.foom.entity.CaterpillarMotion;
import com.foom.entity.CaterpillarAbility;
import com.foom.entity.CaterpillarEyeShape;
import com.foom.entity.CaterpillarGenome;
import com.foom.entity.CaterpillarMood;
import com.foom.entity.CaterpillarVariant;
import com.foom.entity.CaterpillarVariant.Palette;
import com.foom.entity.CaterpillarVisualTrait;
import com.foom.item.CargoModuleItem.Type;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.function.Supplier;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.util.Mth;

final class CaterpillarModel {
    private static final int FUR_U = 64;
    private static final int LEATHER = 0xFF8D5830;
    private static final int STRAP = 0xFF5D3B26;
    private static final int BUCKLE = 0xFFB59862;
    private static final CargoColors WOOD_CARGO = new CargoColors(0xFFAC7544, 0xFF67452E, 0xFF9D998A);
    private static final CargoColors IRON_CARGO = new CargoColors(0xFF838D97, 0xFF454C55, 0xFFD1D6D9);
    private static final CargoColors DIAMOND_CARGO = new CargoColors(0xFF316C71, 0xFF21434F, 0xFF78E7D9);

    private final ModelPart root;
    private final ModelPart runnerParts;
    private final CaterpillarFaceModel face;
    private final CaterpillarTraitsModel features;

    private CaterpillarModel(ModelPart imported, ModelPart runnerParts, CaterpillarFaceModel face, CaterpillarTraitsModel features) {
        this.features = features;
        this.root = imported;
        this.runnerParts = runnerParts;
        this.face = face;
    }

    static CaterpillarModel studio(ModelPart limbsAndEquipment, ModelPart face, ModelPart traits) {
        return new CaterpillarModel(limbsAndEquipment, limbsAndEquipment, new CaterpillarFaceModel(face),
                new CaterpillarTraitsModel(traits));
    }

    CaterpillarModel withLandParts(ModelPart parts) {
        var selectedFace = parts.hasChild("ROUND") ? new CaterpillarFaceModel(parts, face) : face;
        return new CaterpillarModel(parts, runnerParts, selectedFace, features);
    }

    CaterpillarModel() {
        features = new CaterpillarTraitsModel();
        face = new CaterpillarFaceModel();
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition parts = mesh.getRoot();

        add(parts, "segment_shell", CubeListBuilder.create().texOffs(FUR_U, 0)
                .addBox(-7.65F, 6.5F, -5.42F, 15.3F, 5.6F, 10.84F)
                .addBox(-6.3F, 5.05F, -6.85F, 12.6F, 6.9F, 13.7F)
                .texOffs(FUR_U, 25)
                .addBox(-6.98F, 12.0F, -5.45F, 13.96F, 1.26F, 10.9F)
                .addBox(-6.35F, 13.20F, -5.7F, 12.7F, 1.3F, 11.4F));
        // The snout and sidewalls meet behind the angled eye sockets.
        add(parts, "head_shell", CubeListBuilder.create().texOffs(FUR_U, 0)
                .addBox(-7.75F, 6.1F, -5.9F, 15.5F, 6.5F, 8.7F)
                .addBox(-6.35F, 5.1F, -7.25F, 12.7F, 7.58F, 10.05F)
                .addBox(-6.35F, 5.1F, 2.80F, 12.7F, 2.37F, 4.52F)
                .addBox(-3.92F, 7.47F, 2.80F, 7.84F, 5.21F, 4.55F)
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
                .addBox(-8.2F, 9.2F, -1.12F, 1.45F, 2.8F, 3.0F)
                .addBox(6.75F, 9.85F, -1.35F, 1.45F, 2.5F, 3.05F)
                .addBox(-7.45F, 12.18F, 1.9F, 1.8F, 2.6F, 2.4F)
                .addBox(5.6F, 12.25F, 2.6F, 1.9F, 2.55F, 2.2F)
                .addBox(-2.15F, 15.55F, 0.65F, 2.6F, 1.06F, 2.45F)
                .addBox(0.4F, 15.54F, 1.5F, 1.8F, 0.65F, 2.35F));
        addFurTuft(headFur, "left_temple", -6.4F, 13.02F, 3.65F, -0.33F, 0.46F);
        addFurTuft(headFur, "right_temple", 6.48F, 12.75F, 3.34F, 0.17F, -0.42F);
        addFurTuft(headFur, "forelock", -0.62F, 14.94F, 3.55F, 0.37F, 0.39F);
        addSideSpots(parts, "head_spots", 7.75F,
                new float[][] {{8.8F, 1.1F, 1.3F, 1.8F}, {8.0F, 2.7F, 0.8F, 0.8F}, {11.1F, -2.3F, 0.8F, 0.8F}},
                new float[][] {{10.2F, 0.2F, 1.1F, 1.1F}, {7.1F, 1.9F, 1.0F, 1.8F}});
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
        for (int side : new int[]{-1, 1}) {
            CubeListBuilder feet = CubeListBuilder.create().texOffs(0, 0);
            float x = side < 0 ? -6.75F : 4.05F;
            for (float z : new float[]{-4.65F, 1.9F}) {
                feet.addBox(x, 0.65F, z, 2.7F, 3.1F, 2.65F)
                        .addBox(x + 0.2F, 0, z + 0.3F, 2.3F, 0.8F, 2.25F);
            }
            add(parts, side < 0 ? "left_feet" : "right_feet", feet);
            for (int pair = 0; pair < 2; pair++) {
                var leg = parts.addOrReplaceChild("runner_" + side + "_" + pair, CubeListBuilder.create().texOffs(0, 0)
                        .addBox(-1.32F, -2.12F, -1.12F, 2.64F, 3.15F, 2.24F)
                        .addBox(-1.10F, -2.76F, -1.1F, 2.2F, 1.14F, 2.2F),
                        PartPose.offset(side * 5.72F, 4.92F, pair == 0 ? -3.52F : 3.05F));
                leg.addOrReplaceChild("shin", CubeListBuilder.create().texOffs(0, 0)
                        .addBox(-0.77F, -1.85F, -0.74F, 1.54F, 2.1F, 1.48F)
                        .addBox(-1.03F, -2.05F, -0.60F, 2.06F, 0.61F, 2.09F),
                        PartPose.offset(0, -2.65F, 0));
            }
        }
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

        root = LayerDefinition.create(mesh, 128, 64).bakeRoot();
        runnerParts = root;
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

    void renderHead(PoseStack poses, Supplier<VertexConsumer> skin, Supplier<VertexConsumer> details, int light, int overlay,
                    CaterpillarVariant variant, int traits, CaterpillarEyeShape eyeShape, CaterpillarGenome genome,
                    CaterpillarMood mood, float antennaSway, float antennaPitch, boolean charged, CaterpillarMotion motion) {
        Palette palette = variant.headPalette();
        renderBody(poses, skin.get(), light, overlay, palette, "head_shell", palette.head(), "head_fur", "head_spots", traits, variant.eclipse());
        boolean sprinter = genome.form().sprinter();
        feet(poses, (sprinter ? details : skin).get(), light, overlay, palette.feet(), motion, -1, sprinter);
        boolean eclipse = variant.eclipse();
        boolean bombardier = genome.supports(CaterpillarAbility.BOMBARDIER);
        int defaultIris = eclipse ? 0xFFE56A78 : bombardier ? 0xFFEB584C : palette.iris();
        int iris = genome.eyeColor().rgb == 0 ? defaultIris : 0xFF000000 | genome.eyeColor().rgb;
        face.render(poses, skin, details, light, overlay, eyeShape, palette.head(), palette.belly(), iris, eclipse,
                bombardier, genome.supports(CaterpillarAbility.DIGGING_JAWS),
                motion.rest() > 0.5F ? CaterpillarMood.DROWSY : mood, motion);
        int glowColor = motion.antennaGlow();
        if (!CaterpillarVisualTrait.LONG_ANTENNAE.isSet(traits)) {
            VertexConsumer vertices = skin.get();
            poses.pushPose();
            poseAntennae(poses, antennaPitch, motion);
            draw("antennae", poses, vertices, light, overlay, palette.antennae());
            draw("antenna_tips", poses, vertices, glowColor != 0 ? LightTexture.FULL_BRIGHT : light, overlay,
                    glowColor != 0 ? glowColor : palette.spots());
            poses.popPose();
        }
        features.head(poses, details.get(), light, overlay, traits, eclipse ? 0xFF9FA9BD : palette.antennae(),
                eclipse ? 0xFFE4ADC0 : palette.iris(), eclipse ? 0xFF9B93A6 : palette.fur(),
                antennaSway, antennaPitch, glowColor, charged);
    }

    void danceGlasses(PoseStack poses, CaterpillarEyeShape shape, ModelPart glasses,
                      VertexConsumer output, int light, int overlay) {
        face.danceGlasses(poses,shape,glasses,output,light,overlay);
    }

    void poseAntennae(PoseStack poses, float pitch, CaterpillarMotion motion) {
        var pivot = LandGeometry.anchor(root, "antenna_pivot");
        poses.translate(pivot.x, pivot.y, pivot.z);
        poses.mulPose(Axis.XP.rotation(pitch));
        poses.mulPose(Axis.ZP.rotation(0.052F * motion.pettingWave()));
        poses.translate(-pivot.x, -pivot.y, -pivot.z);
    }

    void renderSegment(PoseStack poses, Supplier<VertexConsumer> skin, Supplier<VertexConsumer> details, int light, int overlay, int segment,
                       CaterpillarVariant variant, int traits, boolean topOccupied, boolean leftOccupied, boolean rightOccupied,
                       CaterpillarMotion motion, boolean sprinter) {
        Palette palette = variant.palette();
        renderBody(poses, skin.get(), light, overlay, palette, "segment_shell",
                segment == 0 ? palette.middle() : palette.tail(), "segment_fur",
                segment % 2 == 0 ? "front_spots" : "rear_spots", traits, variant.eclipse());
        feet(poses, (sprinter ? details : skin).get(), light, overlay, palette.feet(), motion, segment, sprinter);
        features.segment(poses, details.get(), light, overlay, traits, variant.eclipse() ? 0xFF9B93A6 : palette.fur(),
                topOccupied, leftOccupied, rightOccupied);
    }

    private void feet(PoseStack poses, VertexConsumer vertices, int light, int overlay,
                      int color, CaterpillarMotion motion, int segment, boolean sprinter) {
        float stride = Mth.sin(motion.gaitPhase(segment)) * motion.footfall();
        float tuck = motion.springCompress() * 0.64F + motion.springAir() * 0.82F + motion.springLand() * 0.48F;
        for (int side : new int[]{-1, 1}) {
            var feet = root.getChild(side < 0 ? "left_feet" : "right_feet");
            var rear = feet.getChild("rear");
            var front = feet.getChild("front");
            float step = stride * side;
            if (sprinter) {
                poses.pushPose();
                feet.translateAndRotate(poses);
                float drop = segment < 0 ? 0 : 0.72F + motion.run() * 0.42F;
                runnerLeg(poses, vertices, light, overlay, color, side, 0, rear, step, motion.run(), tuck, drop);
                runnerLeg(poses, vertices, light, overlay, color, side, 1, front, -step, motion.run(), tuck, drop);
                poses.popPose();
            } else {
                poseFoot(rear, side, step, motion.rest(), tuck);
                poseFoot(front, side, -step, motion.rest(), tuck);
                feet.render(poses, vertices, light, overlay, color);
                resetFoot(rear);
                resetFoot(front);
            }
        }
    }

    private static void poseFoot(ModelPart foot, int side, float step, float rest, float tuck) {
        foot.x -= side * (rest * 1.5F + tuck);
        foot.y += Math.max(0, step) * 0.55F + (rest + tuck) * 1.65F;
        foot.xRot -= step * 0.36F;
    }

    private static void resetFoot(ModelPart foot) {
        var rest = foot.getInitialPose();
        foot.setPos(rest.x, rest.y, rest.z);
        foot.setRotation(rest.xRot, rest.yRot, rest.zRot);
    }

    private void runnerLeg(PoseStack poses, VertexConsumer vertices, int light, int overlay, int color, int side,
                           int pair, ModelPart foot, float swing, float run, float tuck, float drop) {
        var leg = runnerParts.getChild("runner_" + side + "_" + pair);
        leg.x = foot.x + side * 0.32F;
        leg.y = foot.y + 1.32F - drop + Math.max(0, swing) * 0.65F;
        leg.z = foot.z - 0.19F;
        leg.xRot = foot.xRot + swing * (0.50F + run * 0.36F) + tuck * 0.30F;
        leg.yRot = foot.yRot;
        leg.zRot = foot.zRot - side * 0.13F;
        leg.getChild("shin").xRot = -0.17F - Math.max(0, -swing) * 0.9F - tuck * 0.48F;
        leg.render(poses, vertices, light, overlay, color);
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
                            Palette palette, String shell, int shellColor, String fur, String spots, int traits, boolean eclipse) {
        draw(shell, poses, vertices, light, overlay, shellColor);
        draw("belly", poses, vertices, light, overlay, palette.belly());
        if (CaterpillarVisualTrait.FLUFFY_CREST.isSet(traits)) {
            draw(fur, poses, vertices, light, overlay, palette.fur());
        }
        if (!eclipse) {
            draw(spots, poses, vertices, light, overlay, palette.spots());
        }
    }

    private void draw(String part, PoseStack poses, VertexConsumer vertices, int light, int overlay, int color) {
        root.getChild(part).render(poses, vertices, light, overlay, color);
    }

    private record CargoColors(int box, int frame, int fittings) {}
}

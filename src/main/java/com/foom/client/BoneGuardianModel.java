package com.foom.client;

import static com.foom.client.CaterpillarTraitsModel.add;

import com.foom.Foom;
import com.foom.entity.BoneGuardianFoom;
import com.foom.entity.BoneGuardianTail;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

final class BoneGuardianModel {
    static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(Foom.MOD_ID,
            "textures/entity/bone_guardian.png");
    private static final String[] SIDES = {"left", "right"};
    private static final Palette ASH = new Palette(0xFF202522, 0xFF434A47, 0xFFBEBDB4, 0xFF858A83, 0xFF595F59);
    private static final Palette SLATE = new Palette(0xFF22282D, 0xFF4A5359, 0xFF989FA7, 0xFF686F78, 0xFF474F58);
    private static final int ENERGY_IDLE = 0xFF2D763D;
    private static final int ENERGY_CHARGED = 0xFF64F76C;
    private static final float[] TAIL_WIDTHS = {4.6F, 4.2F, 3.8F, 3.4F, 3.1F, 2.7F, 2.65F};

    private final ModelPart root;
    private final ModelPart[] tail = new ModelPart[BoneGuardianTail.LINKS];
    private final Matrix4f undoTailPose = new Matrix4f();

    BoneGuardianModel() {
        this(createLegacyModel());
    }

    BoneGuardianModel(ModelPart root) {
        this.root = root;
        for (int index = 0; index < tail.length; index++) tail[index] = root.getChild("tail_" + index);
    }

    private static ModelPart createLegacyModel() {
        var mesh = new MeshDefinition();
        var parts = mesh.getRoot();
        add(parts, "skull", material(32)
                .addBox(-7.65F, 4.7F, -6.75F, 15.3F, 6.5F, 12.6F)
                .addBox(-5.75F, 4.75F, 4.6F, 11.5F, 3.28F, 5.15F)
                .addBox(-3.55F, 7.35F, 4.2F, 7.1F, 3.8F, 6.5F), PartPose.ZERO);
        add(parts, "neck", material(32)
                .addBox(-4.25F, 5.22F, -8.85F, 8.5F, 4.8F, 3.17F)
                .addBox(-3.12F, 6F, -9.75F, 6.24F, 3.38F, 1.62F), PartPose.ZERO);
        add(parts, "mandible", material(32)
                .addBox(-5.35F, 4.2F, 6.2F, 10.7F, 1.9F, 4.15F)
                .addBox(-3.1F, 4.6F, 10.0F, 6.2F, 1.0F, 1.28F), PartPose.ZERO);
        add(parts, "crown", material(0)
                .addBox(-7.05F, 10.6F, -3.6F, 14.1F, 2.55F, 8.5F)
                .addBox(-6.1F, 12.8F, -2.1F, 12.2F, 1.43F, 6.0F)
                .addBox(-2.6F, 10.25F, 4.5F, 5.2F, 2.28F, 4.8F)
                .addBox(-1.88F, 9.72F, 8.72F, 3.76F, 1.96F, 2.46F)
                .addBox(-1.1F, 8.4F, 10.57F, 2.2F, 1.45F, 1.14F), PartPose.ZERO);
        add(parts, "torso", material(32)
                .addBox(-7.7F, 3.6F, -5.5F, 15.4F, 6.8F, 13.28F)
                .addBox(-6.15F, 2.96F, -6.9F, 12.3F, 5.6F, 15.2F)
                .addBox(-4.75F, 3.7F, -8.1F, 9.5F, 5.4F, 2.7F), PartPose.ZERO);
        for (int plate = 0; plate < 3; plate++) {
            float width = 13.2F - plate * 1.13F;
            float z = 4.57F - 4.25F * plate;
            add(parts, "shell_" + plate, material(0)
                    .addBox(-width / 2, -0.38F, -3.23F, width, 2.3F, 5.8F)
                    .addBox(-width * 0.43F, 1.63F, -2.0F, width * 0.86F, 0.65F, 4.12F),
                    PartPose.offsetAndRotation(0, 9.1F - plate * 0.31F, z, 0.12F, 0, 0));
            ridge(parts, "crest_" + plate, 0, 10.74F - plate * 0.5F, z - 0.45F,
                    3.25F - 0.52F * plate, -0.55F);
        }
        for (int side : new int[]{-1, 1}) {
            String suffix = side < 0 ? "left" : "right";
            var visor = PartPose.offsetAndRotation(side * 4.96F, 10.47F, 8.3F, 0.31F, side * 0.24F, -side * 0.13F);
            add(parts, "visor_" + suffix, material(0)
                    .addBox(-2.92F, 0, -2.53F, 5.84F, 1.86F, 4.75F)
                    .addBox(-2.12F, 1.62F, -2.7F, 4.24F, 0.66F, 3.9F), visor);
            var well = PartPose.offsetAndRotation(side * 5.04F, 9.17F, 8.30F, 0, side * 0.62F, -side * 0.12F);
            add(parts, "orbit_" + suffix, material(64)
                    .addBox(-2.36F, -0.88F, -0.92F, 4.72F, 2.04F, 0.24F)
                    .addBox(-2.18F, -1.20F, -0.95F, 4.36F, 0.34F, 1.96F)
                    .addBox(side < 0 ? -2.67F : 2.18F, -1.04F, -0.87F, 0.49F, 1.98F, 1.55F), well);
            add(parts, "eye_" + suffix, material(96)
                    .addBox(-1.59F, -0.45F, -0.69F, 3.18F, 0.88F, 0.14F)
                    .addBox(-1.08F, 0.35F, -0.69F, 2.16F, 0.19F, 0.14F), well);
            add(parts, "eye_core_" + suffix, material(96)
                    .addBox(-0.62F, -0.29F, -0.56F, 1.24F, 0.51F, 0.07F), well);
            add(parts, "cheek_" + suffix, material(0)
                    .addBox(-1.12F, -2.02F, -4.4F, 2.24F, 3.11F, 4.65F)
                    .addBox(-0.82F, -2.5F, -1.9F, 1.64F, 0.76F, 3.1F),
                    PartPose.offsetAndRotation(side * 6.48F, 7.56F, 7.10F, 0.08F, side * 0.14F, -side * 0.26F));
            ridge(parts, "horn_" + suffix, side * 4.29F, 12.42F, 3.34F, 3.7F, -0.64F);
            add(parts, "flank_" + suffix, material(0)
                    .addBox(-1.04F, -2.06F, -4.78F, 2.08F, 4.16F, 9.20F)
                    .addBox(-1.06F, 0.96F, -3.45F, 2.12F, 1.42F, 6.70F),
                    PartPose.offsetAndRotation(side * 6.76F, 7.73F, -0.3F, 0.07F, 0, -side * 0.29F));
            add(parts, "scute_" + suffix, material(0)
                    .addBox(-0.46F, -0.69F, -2.08F, 0.92F, 1.56F, 4.16F)
                    .addBox(-0.40F, -0.52F, -1.2F, 0.8F, 1.3F, 2.40F),
                    PartPose.offsetAndRotation(side * 7.68F, 6.72F, 3.15F, -0.26F, 0, -side * 0.31F));
            add(parts, "seam_" + suffix, material(96)
                    .addBox(side < 0 ? -7.62F : 7.35F, 5.65F, -2.18F, 0.27F, 0.40F, 2.8F)
                    .addBox(side < 0 ? -7.51F : 7.27F, 6.15F, -3.75F, 0.24F, 0.35F, 1.8F), PartPose.ZERO);
            leg(parts, "fore_" + suffix, side, true);
            leg(parts, "hind_" + suffix, side, false);
        }
        for (int index = 0; index < BoneGuardianTail.LINKS; index++) {
            var joint = add(parts, "tail_" + index, material(32), PartPose.ZERO);
            float width = TAIL_WIDTHS[index];
            float length = BoneGuardianTail.length(index);
            float half = width * 0.5F;
            if (index == BoneGuardianTail.LINKS - 1) {
                add(joint, "mount", material(32).addBox(-half, -0.44F, -half, width, length * 0.29F + 0.44F, width), PartPose.ZERO);
                add(joint, "crystal", material(96)
                        .addBox(-half * 0.91F, length * 0.19F, -half * 0.91F, width * 0.91F, length * 0.31F, width * 0.91F)
                        .addBox(-half * 0.66F, length * 0.50F, -half * 0.66F, width * 0.66F, length * 0.27F, width * 0.66F)
                        .addBox(-half * 0.34F, length * 0.77F, -half * 0.34F, width * 0.34F, length * 0.17F, width * 0.34F)
                        .addBox(-0.15F, length * 0.94F, -0.15F, 0.30F, length * 0.06F, 0.30F), PartPose.ZERO);
            } else {
                add(joint, "joint", material(32).addBox(-half, -0.4F, -half, width, length + 0.45F, width), PartPose.ZERO);
                add(joint, "plate", material(0).addBox(-half * 1.12F, length * 0.15F, -half * 1.13F,
                        width * 1.12F, length * 0.59F, width * 0.86F), PartPose.ZERO);
                add(joint, "lip", material(0).addBox(-half * 1.03F, length * 0.08F, -half * 1.19F,
                        width * 1.03F, 0.43F, width * 0.83F), PartPose.ZERO);
            }
        }
        return LayerDefinition.create(mesh, 128, 128).bakeRoot();
    }

    private static CubeListBuilder material(int v) { return CubeListBuilder.create().texOffs(0, v); }

    private static void ridge(PartDefinition parent, String name, float x, float y, float z, float height, float pitch) {
        add(parent, name, material(0)
                .addBox(-1.23F, -0.45F, -1.43F, 2.46F, height * 0.54F, 2.86F)
                .addBox(-0.82F, height * 0.40F, -1.04F, 1.64F, height * 0.39F, 2.08F)
                .addBox(-0.38F, height * 0.76F, -0.52F, 0.76F, height * 0.24F, 1.04F),
                PartPose.offsetAndRotation(x, y, z, pitch, 0, 0));
    }

    private static void leg(PartDefinition parent, String name, int side, boolean front) {
        float width = front ? 3.25F : 2.69F;
        var hip = add(parent, name, material(32), PartPose.offset(side * (front ? 6.3F : 6.05F), 5.2F, front ? 0.70F : -3.5F));
        add(hip, "thigh", material(32).addBox(-width / 2, -3.35F, -1.5F, width, 4.0F, 3.2F), PartPose.ZERO);
        add(hip, "guard", material(0)
                .addBox(-width * 0.54F, -2.45F, -1.72F, width * 1.08F, 2.84F, 2.2F)
                .addBox(-width * 0.52F, -2.47F, 0.5F, width * 1.04F, 1.18F, 1.44F), PartPose.ZERO);
        var ankle = add(hip, "ankle", material(32), PartPose.offset(0, -3.15F, 0.34F));
        add(ankle, "foot", material(32).addBox(-width * 0.51F, -1.93F, -1.32F, width * 1.02F, 2.08F, 3.72F), PartPose.ZERO);
        add(ankle, "claws", material(64)
                .addBox(-width * 0.49F, -1.95F, 2.10F, 0.60F, 0.67F, 0.93F)
                .addBox(-0.34F, -1.95F, 2.15F, 0.68F, 0.73F, 1.06F)
                .addBox(width * 0.49F - 0.60F, -1.95F, 2.10F, 0.60F, 0.67F, 0.93F), PartPose.ZERO);
    }

    record Motion(float age, float walking, float phase, boolean charged, boolean alert, float recoil, float hurt, float collapse) {
        static Motion capture(BoneGuardianFoom guardian, float partial, float walking, float phase) {
            return new Motion(guardian.tickCount + partial, walking, phase, guardian.areHornsCharged(), guardian.isAlert(),
                    guardian.recoil(partial), Mth.clamp((guardian.hurtTime - partial) / 10F, 0, 1),
                    guardian.deathTime > 0 ? Mth.clamp((guardian.deathTime + partial) / 17F, 0, 1) : 0);
        }
    }

    void head(PoseStack poses, VertexConsumer vertices, int light, int overlay, BoneGuardianFoom.Coat coat, Motion motion) {
        head(poses,vertices,light,overlay,coat,motion,null);
    }

    void head(PoseStack poses, VertexConsumer vertices, int light, int overlay, BoneGuardianFoom.Coat coat, Motion motion,
              java.util.function.Consumer<PoseStack> accessory) {
        var palette = coat == BoneGuardianFoom.Coat.SLATE ? SLATE : ASH;
        poses.pushPose();
        poses.translate(0, -motion.collapse * 0.36F, 0);
        draw("neck", poses, vertices, light, overlay, palette.body);
        poses.pushPose();
        poses.translate(0, 0.55, 0);
        float nod = 0.027F * Mth.sin(motion.age * 0.12F) - 0.080F * motion.walking
                + (motion.charged ? 0.105F : motion.alert ? 0.07F : 0);
        poses.mulPose(Axis.XP.rotation(nod + motion.collapse * 0.12F));
        poses.mulPose(Axis.ZP.rotation(motion.hurt * Mth.sin(motion.age * 0.85F) * 0.06F));
        poses.translate(0, -0.55, 0);
        draw("skull", poses, vertices, light, overlay, palette.body);
        draw("mandible", poses, vertices, light, overlay, palette.body);
        draw("crown", poses, vertices, light, overlay, palette.bone);
        float eyeFade = 1F - motion.collapse;
        int eyeLight = LightTexture.pack((int) ((motion.alert ? 14 : 12) * eyeFade), LightTexture.sky(light));
        for (String side : SIDES) {
            draw("cheek_" + side, poses, vertices, light, overlay, palette.shade);
            draw("visor_" + side, poses, vertices, light, overlay, palette.bone);
            draw("horn_" + side, poses, vertices, light, overlay, palette.shade);
            draw("orbit_" + side, poses, vertices, light, overlay, 0xFF252725);
            draw("eye_" + side, poses, vertices, eyeLight, overlay, dim(0xFFFF850D, eyeFade));
            draw("eye_core_" + side, poses, vertices, eyeLight, overlay, dim(0xFFFFBC43, eyeFade));
        }
        if (accessory != null) accessory.accept(poses);
        poses.popPose();
        legs("fore_", poses, vertices, light, overlay, palette, motion);
        poses.popPose();
    }

    void segment(PoseStack poses, VertexConsumer vertices, int light, int overlay, boolean left, boolean right,
                 BoneGuardianFoom.Coat coat, Motion motion) {
        var palette = coat == BoneGuardianFoom.Coat.SLATE ? SLATE : ASH;
        poses.pushPose();
        poses.translate(0, -motion.collapse * 0.39F, 0);
        poses.pushPose();
        if (!motion.charged) {
            poses.scale(1, 1 + 0.012F * Mth.sin(motion.age * 0.13F) * (1 - motion.walking), 1);
            poses.mulPose(Axis.ZP.rotation(Mth.sin(motion.phase) * motion.walking * 0.033F));
        }
        draw("torso", poses, vertices, light, overlay, palette.body);
        for (int plate = 0; plate < 3; plate++) {
            draw("shell_" + plate, poses, vertices, light, overlay, plate % 2 == 0 ? palette.bone : palette.shade);
            draw("crest_" + plate, poses, vertices, light, overlay, palette.bone);
        }
        if (!left) {
            draw("flank_left", poses, vertices, light, overlay, palette.shade);
            draw("scute_left", poses, vertices, light, overlay, palette.bone);
        }
        if (!right) {
            draw("flank_right", poses, vertices, light, overlay, palette.shade);
            draw("scute_right", poses, vertices, light, overlay, palette.bone);
        }
        int energy = motion.charged ? 0xFF349B45 : 0xFF204D33;
        if (!left) draw("seam_left", poses, vertices, light, overlay, dim(energy, 1 - motion.collapse));
        if (!right) draw("seam_right", poses, vertices, light, overlay, dim(energy, 1 - motion.collapse));
        poses.popPose();
        legs("hind_", poses, vertices, light, overlay, palette, motion);
        tail(poses, vertices, light, overlay, palette, motion);
        poses.popPose();
    }

    private void legs(String prefix, PoseStack poses, VertexConsumer vertices, int light, int overlay, Palette palette, Motion motion) {
        for (int side = 0; side < SIDES.length; side++) {
            ModelPart hip = root.getChild(prefix + SIDES[side]);
            float diagonal = prefix.equals("fore_") == (side == 0) ? 1F : -1F;
            float stride = Mth.sin(motion.phase) * motion.walking * diagonal;
            hip.xRot = stride * (motion.alert ? 0.63F : 0.48F) + motion.collapse * 1.06F
                    + Mth.sin(motion.age * 0.095F + side) * (1 - motion.walking) * 0.025F;
            hip.zRot = (side == 0 ? -1F : 1F) * (0.19F + motion.collapse * 0.36F);
            ModelPart ankle = hip.getChild("ankle");
            ankle.xRot = -Math.max(0, stride) * 0.68F - motion.collapse * 1.1F;
            poses.pushPose();
            hip.translateAndRotate(poses);
            draw(hip, "thigh", poses, vertices, light, overlay, palette.joint);
            draw(hip, "guard", poses, vertices, light, overlay, palette.shade);
            ankle.translateAndRotate(poses);
            draw(ankle, "foot", poses, vertices, light, overlay, palette.joint);
            draw(ankle, "claws", poses, vertices, light, overlay, palette.claws);
            poses.popPose();
        }
    }

    private void tail(PoseStack poses, VertexConsumer vertices, int light, int overlay, Palette palette, Motion motion) {
        // Keep the stinger on the procedural trajectory while a gameplay projectile is being released.
        var previous = VisualPose.current();
        if (previous != null && (motion.charged || motion.recoil > 0)) VisualPose.suspend();
        try {
            drawTail(poses, vertices, light, overlay, palette, motion);
        } finally {
            if (VisualPose.current() != previous) VisualPose.restore(previous);
        }
    }

    private void drawTail(PoseStack poses, VertexConsumer vertices, int light, int overlay, Palette palette, Motion motion) {
        var joint = BoneGuardianTail.base();
        boolean connectedClip = false;
        if (VisualPose.current() != null) {
            for (ModelPart link : tail) connectedClip |= VisualPose.targets(link);
        }
        if (connectedClip) poses.pushPose();
        for (int index = 0; index < tail.length; index++) {
            var part = tail[index];
            float angle = BoneGuardianTail.angle(index, motion.age, motion.walking, motion.charged, motion.alert,
                    motion.recoil, motion.hurt, motion.collapse);
            part.setPos(0, joint.y(), joint.z());
            part.xRot = angle;
            if (!connectedClip) poses.pushPose();
            else if (index > 0) poses.mulPose(undoTailPose);
            part.translateAndRotate(poses);
            if (index == tail.length - 1) {
                draw(part, "mount", poses, vertices, light, overlay, palette.joint);
                int greenLight = motion.charged ? LightTexture.FULL_BRIGHT
                        : LightTexture.pack((int) (6 * (1 - motion.collapse)), LightTexture.sky(light));
                draw(part, "crystal", poses, vertices, greenLight, overlay,
                        dim(motion.charged ? ENERGY_CHARGED : ENERGY_IDLE, 1F - motion.collapse * 0.7F));
            } else {
                draw(part, "joint", poses, vertices, light, overlay, palette.joint);
                draw(part, "plate", poses, vertices, light, overlay, palette.bone);
                draw(part, "lip", poses, vertices, light, overlay, palette.shade);
            }
            if (!connectedClip) poses.popPose();
            else if (index < tail.length - 1) {
                // Carry the visual delta to the next joint after cancelling this link's procedural transform.
                undoTailPose.translation(part.x / 16, part.y / 16, part.z / 16)
                        .rotateZYX(part.zRot, part.yRot, part.xRot).scale(part.xScale, part.yScale, part.zScale).invertAffine();
            }
            joint = BoneGuardianTail.end(joint, index, angle);
        }
        if (connectedClip) poses.popPose();
    }

    private static int dim(int color, float fraction) {
        float factor = 0.23F + 0.77F * fraction;
        return 0xFF000000 | ((int) (((color >> 16) & 255) * factor) << 16)
                | ((int) (((color >> 8) & 255) * factor) << 8) | (int) ((color & 255) * factor);
    }

    private void draw(String name, PoseStack poses, VertexConsumer vertices, int light, int overlay, int color) {
        draw(root, name, poses, vertices, light, overlay, color);
    }

    private static void draw(ModelPart parent, String name, PoseStack poses, VertexConsumer vertices, int light, int overlay, int color) {
        parent.getChild(name).render(poses, vertices, light, overlay, color);
    }

    private record Palette(int body, int joint, int bone, int shade, int claws) {}
}

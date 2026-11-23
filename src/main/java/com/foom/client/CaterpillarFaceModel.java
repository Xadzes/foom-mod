package com.foom.client;

import com.foom.entity.CaterpillarEyeShape;
import com.foom.entity.CaterpillarMood;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.EnumMap;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.LightTexture;

final class CaterpillarFaceModel {
    private final ModelPart root;
    private final EnumMap<CaterpillarEyeShape, Eyes> eyes = new EnumMap<>(CaterpillarEyeShape.class);

    CaterpillarFaceModel() {
        var mesh = new MeshDefinition();
        var parts = mesh.getRoot();
        add(parts, "labrum", box()
                .addBox(-2.5F, 6.35F, 6.8F, 5.0F, 1.55F, 1.25F)
                .addBox(-1.54F, 5.95F, 7.8F, 3.08F, 0.77F, 0.52F), PartPose.ZERO);
        add(parts, "mouth", box()
                .addBox(-0.66F, 4.85F, 7.0F, 1.32F, 1.30F, 0.49F), PartPose.ZERO);
        for (int side : new int[]{-1, 1}) {
            add(parts, side < 0 ? "left_jaw" : "right_jaw", box()
                    .addBox(-0.91F, -1.15F, -0.48F, 1.82F, 2.3F, 2.30F)
                    .addBox(-0.65F, -0.72F, 1.7F, 1.3F, 1.37F, 1.00F)
                    .addBox(-0.36F, -0.48F, 2.58F, 0.72F, 0.85F, 0.60F),
                    PartPose.offsetAndRotation(side * 2.05F, 5.4F, 6.36F, 0.22F, -side * 0.36F, 0));
        }
        add(parts, "throat", box().addBox(-2.85F, 3.65F, 7.0F, 5.7F, 4.55F, 0.75F), PartPose.ZERO);
        add(parts, "nozzle", box()
                .addBox(-2.88F, 7.28F, 6.75F, 5.76F, 1.1F, 3.37F)
                .addBox(-2.70F, 3.7F, 6.75F, 5.4F, 1.02F, 3.7F)
                .addBox(-3.14F, 4.69F, 6.97F, 1.14F, 2.63F, 3.25F)
                .addBox(2.0F, 4.69F, 6.97F, 1.14F, 2.63F, 3.25F), PartPose.ZERO);
        add(parts, "nozzle_rim", box()
                .addBox(-2.53F, 7.25F, 9.88F, 5.06F, 0.75F, 1.18F)
                .addBox(-2.15F, 4.02F, 10.0F, 4.30F, 0.72F, 1.18F)
                .addBox(-2.78F, 4.73F, 9.87F, 0.78F, 2.55F, 1.12F)
                .addBox(2.0F, 4.73F, 9.87F, 0.78F, 2.55F, 1.12F), PartPose.ZERO);
        add(parts, "ember", disc(2.65F, 1.95F, 7.75F, 0.27F).addBox(-0.52F, -0.48F, 8.01F, 1.04F, 0.96F, 0.2F),
                PartPose.offset(0, 5.92F, 0));

        for (var shape : CaterpillarEyeShape.values()) {
            var pair = add(parts, shape.name(), box(), PartPose.ZERO);
            addEye(pair, "left", -1, shape);
            addEye(pair, "right", 1, shape);
        }
        root = LayerDefinition.create(mesh, 128, 64).bakeRoot();
        for (var shape : CaterpillarEyeShape.values()) {
            var pair = root.getChild(shape.name());
            eyes.put(shape, new Eyes(new Eye(pair.getChild("left")), new Eye(pair.getChild("right"))));
        }
    }

    private static void addEye(PartDefinition pair, String name, int side, CaterpillarEyeShape shape) {
        float width = switch (shape) {
            case ROUND -> 3.35F;
            case NARROW, HOODED -> 4.25F;
            case OVAL -> 3.74F;
            case ASYMMETRIC -> side < 0 ? 3.9F : 2.82F;
        };
        float height = switch (shape) {
            case ROUND -> 3.35F;
            case NARROW -> 1.73F;
            case OVAL -> 4.65F;
            case HOODED -> 3.17F;
            case ASYMMETRIC -> side < 0 ? 2.53F : 3.74F;
        };
        var corner = add(pair, name, box(), PartPose.offsetAndRotation(side * 6.53F, 10.04F, 5.43F,
                0, side * 0.90F, 0));
        add(corner, "temple", box().addBox(-2.47F, -2.60F, -1.43F, 4.94F, 5.23F, 1.56F), PartPose.ZERO);
        float roll = shape == CaterpillarEyeShape.NARROW ? side * 0.13F : 0;
        var socket = add(corner, "socket", box(), PartPose.offsetAndRotation(0, 0, 0, 0, 0, roll));
        add(socket, "well", disc(width + 0.43F, height + 0.43F, 0.07F, 0.17F), PartPose.ZERO);
        add(socket, "iris", disc(width, height, 0.22F, 0.16F), PartPose.ZERO);
        add(socket, "pupil", disc(width * 0.68F, height * 0.72F, 0.37F, 0.08F), PartPose.ZERO);
        add(socket, "glint", box()
                .addBox(-0.56F, height * 0.15F - 0.13F, 0.45F, 0.56F, 0.34F, 0.045F), PartPose.ZERO);
        add(socket, "rim", box()
                .addBox(-width * 0.37F, height * 0.44F, 0.09F, width * 0.74F, 0.34F, 0.68F)
                .addBox(-width * 0.37F, -height * 0.44F - 0.30F, 0.09F, width * 0.74F, 0.30F, 0.56F)
                .addBox(-width * 0.52F - 0.22F, -height * 0.30F, 0.09F, 0.30F, height * 0.60F, 0.56F)
                .addBox(width * 0.52F - 0.08F, -height * 0.30F, 0.09F, 0.30F, height * 0.60F, 0.56F),
                PartPose.ZERO);
        add(socket, "hood", box()
                .addBox(-width * 0.53F, 0.35F, -0.13F, width * 1.06F, height * 0.45F, 0.94F)
                .addBox(-width * 0.39F, 0.23F, 0.56F, width * 0.78F, 0.27F, 0.27F), PartPose.ZERO);
        add(socket, "lid", disc(width + 0.09F, height + 0.09F, 0.40F, 0.15F), PartPose.ZERO);
        add(socket, "chitin", box()
                .addBox(-width * 0.60F, -height * 0.57F, -0.21F, width * 1.2F, 0.64F, 0.82F)
                .addBox(-width * 0.60F, -height * 0.24F, -0.15F, 0.40F, height * 0.88F, 0.95F)
                .addBox(width * 0.60F - 0.4F, -height * 0.24F, -0.15F, 0.40F, height * 0.88F, 0.95F),
                PartPose.ZERO);
    }

    private static CubeListBuilder disc(float width, float height, float z, float depth) {
        return box().addBox(-width * 0.5F, -height * 0.28F, z, width, height * 0.56F, depth)
                .addBox(-width * 0.38F, -height * 0.43F, z, width * 0.76F, height * 0.15F, depth)
                .addBox(-width * 0.38F, height * 0.28F, z, width * 0.76F, height * 0.15F, depth)
                .addBox(-width * 0.22F, -height * 0.5F, z, width * 0.44F, height * 0.07F, depth)
                .addBox(-width * 0.22F, height * 0.43F, z, width * 0.44F, height * 0.07F, depth);
    }

    void render(PoseStack poses, VertexConsumer buffer, int light, int overlay, CaterpillarEyeShape shape,
                int shell, int mandibles, int iris, boolean eclipse, boolean bombardier, boolean diggingJaws,
                CaterpillarMood mood) {
        if (bombardier) {
            draw("throat", poses, buffer, light, overlay, 0xFF241324);
            draw("nozzle", poses, buffer, light, overlay, 0xFF722C44);
            draw("nozzle_rim", poses, buffer, light, overlay, 0xFFBD4866);
            draw("ember", poses, buffer, LightTexture.pack(9, LightTexture.sky(light)), overlay, 0xFFEA6847);
        } else {
            draw("mouth", poses, buffer, light, overlay, 0xFF312731);
            draw("labrum", poses, buffer, light, overlay, shell);
            if (diggingJaws) {
                poses.pushPose();
                poses.translate(0, -0.13, -0.17);
                poses.scale(1.28F, 1.35F, 1.42F);
                draw("left_jaw", poses, buffer, light, overlay, 0xFFC19869);
                draw("right_jaw", poses, buffer, light, overlay, 0xFFC19869);
                poses.popPose();
            } else {
                float spread = mood == CaterpillarMood.DEFENSIVE ? 0.035F : 0;
                poses.pushPose();
                poses.translate(-spread, 0, 0);
                draw("left_jaw", poses, buffer, light, overlay, mandibles);
                poses.translate(spread * 2, 0, 0);
                draw("right_jaw", poses, buffer, light, overlay, mandibles);
                poses.popPose();
            }
        }
        int eyeLight = eclipse || bombardier ? LightTexture.pack(12, LightTexture.sky(light)) : light;
        var pair = eyes.get(shape);
        pair.left.render(poses, buffer, light, overlay, eyeLight, shape, shell, iris, eclipse, bombardier, mood);
        pair.right.render(poses, buffer, light, overlay, eyeLight, shape, shell, iris, eclipse, bombardier, mood);
    }

    private void draw(String part, PoseStack poses, VertexConsumer buffer, int light, int overlay, int color) {
        root.getChild(part).render(poses, buffer, light, overlay, color);
    }

    private record Eyes(Eye left, Eye right) {}

    private record Eye(ModelPart anchor) {
        void render(PoseStack poses, VertexConsumer buffer, int light, int overlay, int eyeLight,
                    CaterpillarEyeShape shape, int shell, int iris, boolean eclipse, boolean bombardier,
                    CaterpillarMood mood) {
            poses.pushPose();
            anchor.translateAndRotate(poses);
            anchor.getChild("temple").render(poses, buffer, light, overlay, shell);
            var socket = anchor.getChild("socket");
            socket.translateAndRotate(poses);
            socket.getChild("well").render(poses, buffer, light, overlay, 0xFF332A36);
            socket.getChild("rim").render(poses, buffer, light, overlay, shell);
            socket.getChild("iris").render(poses, buffer, eyeLight, overlay, bombardier ? 0xFFEB584C : iris);
            socket.getChild("pupil").render(poses, buffer, eyeLight, overlay, eclipse ? 0xFFC02739 : 0xFF201823);
            if (shape != CaterpillarEyeShape.HOODED) {
                socket.getChild("glint").render(poses, buffer, eyeLight, overlay, 0xFFFFE5CF);
            }
            if ((shape == CaterpillarEyeShape.HOODED || bombardier) && mood != CaterpillarMood.FRIGHTENED) {
                socket.getChild("hood").render(poses, buffer, light, overlay, bombardier ? 0xFF492635 : shell);
            }
            if (mood == CaterpillarMood.DROWSY) {
                poses.pushPose();
                poses.translate(0, 0.045, 0);
                poses.scale(1, 0.65F, 1);
                socket.getChild("lid").render(poses, buffer, light, overlay, shell);
                poses.popPose();
            }
            if (bombardier) {
                socket.getChild("chitin").render(poses, buffer, light, overlay, 0xFF662F43);
            }
            poses.popPose();
        }
    }

    private static CubeListBuilder box() {
        return CubeListBuilder.create().texOffs(0, 0);
    }

    private static PartDefinition add(PartDefinition parts, String name, CubeListBuilder cubes, PartPose pose) {
        return parts.addOrReplaceChild(name, cubes, pose);
    }
}

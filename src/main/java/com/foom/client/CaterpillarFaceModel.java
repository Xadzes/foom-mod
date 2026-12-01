package com.foom.client;

import com.foom.entity.CaterpillarMotion;
import com.foom.entity.CaterpillarEyeShape;
import com.foom.entity.CaterpillarMood;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.EnumMap;
import java.util.function.Supplier;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.LightTexture;

final class CaterpillarFaceModel {
    // In model pixels. The socket flares out so the iris stays visible from the front and side.
    private static final float IRIS_RECESS = -1.55F;
    private static final int ECLIPSE_MARK = 0xFF08060B;
    private final ModelPart root;
    private final ModelPart nozzleParts;
    private final EnumMap<CaterpillarEyeShape, Eyes> eyes = new EnumMap<>(CaterpillarEyeShape.class);

    CaterpillarFaceModel(ModelPart studio) {
        root = studio;
        nozzleParts = studio;
    }

    CaterpillarFaceModel(ModelPart imported, CaterpillarFaceModel fallback) {
        root = imported;
        nozzleParts = fallback.root;
        var pair = root.getChild("ROUND");
        for (var shape : CaterpillarEyeShape.values()) {
            var geometry = shape.baked() ? pair : fallback.root.getChild(shape.name());
            eyes.put(shape, new Eyes(new Eye(pair.getChild("left"), geometry.getChild("left")),
                    new Eye(pair.getChild("right"), geometry.getChild("right"))));
        }
    }

    CaterpillarFaceModel() {
        var mesh = new MeshDefinition();
        var parts = mesh.getRoot();
        add(parts, "labrum", box()
                .addBox(-2.5F, 6.35F, 6.8F, 5.0F, 1.55F, 1.25F)
                .addBox(-1.54F, 5.95F, 7.8F, 3.08F, 0.77F, 0.52F), PartPose.ZERO);
        add(parts, "mouth", box()
                .addBox(-0.66F, 4.85F, 7.0F, 1.32F, 1.30F, 0.49F), PartPose.ZERO);
        add(parts, "mouth_anchor", box(), PartPose.offset(0, 5.4F, 6.36F));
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
        nozzleParts = root;
        for (var shape : CaterpillarEyeShape.values()) {
            var pair = root.getChild(shape.name());
            eyes.put(shape, new Eyes(new Eye(pair.getChild("left"), pair.getChild("left")),
                    new Eye(pair.getChild("right"), pair.getChild("right"))));
        }
    }

    private static void addEye(PartDefinition pair, String name, int side, CaterpillarEyeShape shape) {
        float width = shape.width(side);
        float height = shape.height(side);
        var corner = add(pair, name, box(), PartPose.offsetAndRotation(side * 6.45F, 10.04F, 5.38F,
                0, side * 0.76F, 0));
        add(corner, "temple", ring(6.90F, 5.56F, width + 1.48F, height + 0.81F,
                -0.56F, 0.87F), PartPose.ZERO);
        float roll = shape.roll(side);
        var socket = add(corner, "socket", box(), PartPose.offsetAndRotation(0, 0, 0, 0, 0, roll));
        add(socket, "inner_wall", ring(width + 1.92F, height + 1.21F, width + 0.48F, height + 0.48F,
                -1.73F, 0.86F), PartPose.ZERO);
        add(socket, "bevel", ring(width + 1.92F, height + 1.21F, width + 1.31F, height + 0.75F,
                -0.87F, 1.34F), PartPose.ZERO);
        var lens = add(socket, "lens", box(), PartPose.offset(side * 0.15F, 0, IRIS_RECESS));
        add(lens, "well", disc(width + 0.47F, height + 0.47F, 0.07F, 0.17F), PartPose.ZERO);
        add(lens, "iris", disc(width, height, 0.22F, 0.16F), PartPose.ZERO);
        add(lens, "pupil", disc(width * 0.68F, height * 0.72F, 0.37F, 0.08F), PartPose.ZERO);
        float markDiameter = Math.min(width, height) * 0.47F;
        add(lens, "eclipse_large", disc(markDiameter, markDiameter, 0.37F, 0.08F),
                PartPose.offset(-side * width * 0.11F, -height * 0.08F, 0));
        add(lens, "eclipse_small", disc(markDiameter * 0.52F, markDiameter * 0.52F, 0.37F, 0.08F),
                PartPose.offset(side * width * 0.24F, height * 0.16F, 0));
        add(lens, "glint", box()
                .addBox(-0.56F, height * 0.15F - 0.13F, 0.45F, 0.56F, 0.34F, 0.045F), PartPose.ZERO);
        add(socket, "hood", box()
                .addBox(-width * 0.53F, 0.35F, -0.13F, width * 1.06F, height * 0.45F, 0.94F)
                .addBox(-width * 0.39F, 0.23F, 0.56F, width * 0.78F, 0.27F, 0.27F), PartPose.ZERO);
        add(lens, "lid", disc(width + 0.09F, height + 0.09F, 0.40F, 0.15F), PartPose.ZERO);
        add(socket, "chitin", box()
                .addBox(-width * 0.60F, -height * 0.57F, -0.21F, width * 1.2F, 0.64F, 0.82F)
                .addBox(-width * 0.60F, -height * 0.24F, -0.15F, 0.40F, height * 0.88F, 0.95F)
                .addBox(width * 0.60F - 0.4F, -height * 0.24F, -0.15F, 0.40F, height * 0.88F, 0.95F),
                PartPose.ZERO);
    }

    static CubeListBuilder ring(float width, float height, float openingWidth, float openingHeight,
                               float z, float depth) {
        float side = (width - openingWidth) * 0.5F;
        float edge = (height - openingHeight) * 0.5F;
        return box().addBox(-width / 2, -height / 2, z, width, edge, depth)
                .addBox(-width / 2, openingHeight / 2, z, width, edge, depth)
                .addBox(-width / 2, -openingHeight / 2, z, side, openingHeight, depth)
                .addBox(openingWidth / 2, -openingHeight / 2, z, side, openingHeight, depth);
    }

    private static CubeListBuilder disc(float width, float height, float z, float depth) {
        return box().addBox(-width * 0.5F, -height * 0.28F, z, width, height * 0.56F, depth)
                .addBox(-width * 0.38F, -height * 0.43F, z, width * 0.76F, height * 0.15F, depth)
                .addBox(-width * 0.38F, height * 0.28F, z, width * 0.76F, height * 0.15F, depth)
                .addBox(-width * 0.22F, -height * 0.5F, z, width * 0.44F, height * 0.07F, depth)
                .addBox(-width * 0.22F, height * 0.43F, z, width * 0.44F, height * 0.07F, depth);
    }

    void render(PoseStack poses, Supplier<VertexConsumer> skin, Supplier<VertexConsumer> details, int light, int overlay, CaterpillarEyeShape shape,
                int shell, int mandibles, int iris, boolean eclipse, boolean bombardier, boolean diggingJaws,
                CaterpillarMood mood, CaterpillarMotion motion) {
        if (bombardier) {
            VertexConsumer buffer = details.get();
            poses.pushPose();
            var mouth = LandGeometry.anchor(root, "mouth_anchor");
            poses.translate(mouth.x, mouth.y - 5.4F / 16, mouth.z - 6.36F / 16);
            nozzleParts.getChild("throat").render(poses, buffer, light, overlay, 0xFF241324);
            nozzleParts.getChild("nozzle").render(poses, buffer, light, overlay, 0xFF722C44);
            nozzleParts.getChild("nozzle_rim").render(poses, buffer, light, overlay, 0xFFBD4866);
            int emission = (int) (9 + motion.bomb() * 6);
            nozzleParts.getChild("ember").render(poses, buffer, LightTexture.pack(emission, LightTexture.sky(light)), overlay, 0xFFEA6847);
            poses.popPose();
        } else {
            VertexConsumer buffer = skin.get();
            draw("mouth", poses, buffer, light, overlay, 0xFF312731);
            draw("labrum", poses, buffer, light, overlay, shell);
            if (diggingJaws) {
                poses.pushPose();
                var mouth = LandGeometry.anchor(root, "mouth_anchor");
                poses.translate(mouth.x, mouth.y, mouth.z);
                poses.scale(1.28F, 1.35F, 1.42F);
                poses.translate(-mouth.x, -mouth.y, -mouth.z);
                poses.translate(-motion.dig() * 0.18F, 0, 0);
                draw("left_jaw", poses, buffer, light, overlay, 0xFFC19869);
                poses.translate(motion.dig() * 0.36F, 0, 0);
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
        VertexConsumer eyeBuffer = (shape.baked() ? skin : details).get();
        pair.left.render(poses, eyeBuffer, light, overlay, eyeLight, shape, shell, iris, eclipse, bombardier, mood);
        pair.right.render(poses, eyeBuffer, light, overlay, eyeLight, shape, shell, iris, eclipse, bombardier, mood);
    }

    private void draw(String part, PoseStack poses, VertexConsumer buffer, int light, int overlay, int color) {
        root.getChild(part).render(poses, buffer, light, overlay, color);
    }

    private record Eyes(Eye left, Eye right) {}

    void danceGlasses(PoseStack poses, CaterpillarEyeShape shape, ModelPart glasses,
                      VertexConsumer output, int light, int overlay) {
        var pair = eyes.get(shape);
        lens(poses,pair.left(),glasses.getChild("left_lens"),output,light,overlay);
        lens(poses,pair.right(),glasses.getChild("right_lens"),output,light,overlay);
        poses.pushPose();
        poses.translate((pair.left().anchor().x+pair.right().anchor().x)/32.0,
                (pair.left().anchor().y+pair.right().anchor().y)/32.0,
                (pair.left().anchor().z+pair.right().anchor().z)/32.0+3.4/16);
        poses.scale((pair.right().anchor().x-pair.left().anchor().x)/12.9F,1,1);
        glasses.getChild("bridge").render(poses,output,light,overlay);
        poses.popPose();
    }

    private static void lens(PoseStack poses, Eye eye, ModelPart lens,
                             VertexConsumer output, int light, int overlay) {
        poses.pushPose();
        eye.anchor().translateAndRotate(poses);
        eye.geometry().getChild("socket").translateAndRotate(poses);
        poses.translate(0, 0, 0.92 / 16);
        lens.render(poses,output,light,overlay);
        poses.popPose();
    }

    private record Eye(ModelPart anchor, ModelPart geometry) {
        void render(PoseStack poses, VertexConsumer buffer, int light, int overlay, int eyeLight,
                    CaterpillarEyeShape shape, int shell, int iris, boolean eclipse, boolean bombardier,
                    CaterpillarMood mood) {
            poses.pushPose();
            anchor.translateAndRotate(poses);
            geometry.getChild("temple").render(poses, buffer, light, overlay, shell);
            var socket = geometry.getChild("socket");
            socket.translateAndRotate(poses);
            socket.getChild("inner_wall").render(poses, buffer, light, overlay, shade(shell, 0.48F));
            socket.getChild("bevel").render(poses, buffer, light, overlay, shade(shell, 0.72F));
            if ((shape.hooded() || bombardier) && mood != CaterpillarMood.FRIGHTENED) {
                socket.getChild("hood").render(poses, buffer, light, overlay, bombardier ? 0xFF492635 : shell);
            }
            if (bombardier) {
                socket.getChild("chitin").render(poses, buffer, light, overlay, 0xFF662F43);
            }
            var lens = socket.getChild("lens");
            lens.translateAndRotate(poses);
            lens.getChild("well").render(poses, buffer, light, overlay, 0xFF332A36);
            lens.getChild("iris").render(poses, buffer, eyeLight, overlay, iris);
            if (eclipse) {
                lens.getChild("eclipse_large").render(poses, buffer, eyeLight, overlay, ECLIPSE_MARK);
                lens.getChild("eclipse_small").render(poses, buffer, eyeLight, overlay, ECLIPSE_MARK);
            } else {
                lens.getChild("pupil").render(poses, buffer, eyeLight, overlay, 0xFF201823);
                if (!shape.hooded()) {
                    lens.getChild("glint").render(poses, buffer, eyeLight, overlay, 0xFFFFE5CF);
                }
            }
            if (mood == CaterpillarMood.DROWSY) {
                poses.pushPose();
                poses.translate(0, 0.045, 0);
                poses.scale(1, 0.65F, 1);
                lens.getChild("lid").render(poses, buffer, light, overlay, shell);
                poses.popPose();
            }
            poses.popPose();
        }
    }

    private static int shade(int color, float amount) {
        int red = (int) (((color >>> 16) & 255) * amount);
        int green = (int) (((color >>> 8) & 255) * amount);
        int blue = (int) ((color & 255) * amount);
        return 0xFF000000 | red << 16 | green << 8 | blue;
    }

    private static CubeListBuilder box() {
        return CubeListBuilder.create().texOffs(0, 0);
    }

    private static PartDefinition add(PartDefinition parts, String name, CubeListBuilder cubes, PartPose pose) {
        return parts.addOrReplaceChild(name, cubes, pose);
    }
}

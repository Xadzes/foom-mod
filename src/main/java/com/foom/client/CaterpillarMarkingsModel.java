package com.foom.client;

import com.foom.entity.CaterpillarMotion;
import com.foom.entity.Caterpillar;
import com.foom.entity.CaterpillarHabits.Action;
import com.foom.entity.CaterpillarMarkings.Pattern;
import com.foom.entity.CaterpillarMood;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.EnumMap;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;

final class CaterpillarMarkingsModel {
    private final EnumMap<Pattern, ModelPart> patterns = new EnumMap<>(Pattern.class);

    CaterpillarMarkingsModel() {
        this(createLegacyModel());
    }

    CaterpillarMarkingsModel(ModelPart root) {
        for (Pattern pattern : Pattern.values()) {
            if (pattern != Pattern.NONE) patterns.put(pattern, root.getChild(pattern.name()));
        }
    }

    private static ModelPart createLegacyModel() {
        var mesh = new MeshDefinition();
        for (Pattern pattern : Pattern.values()) {
            if (pattern == Pattern.NONE) continue;
            var group = mesh.getRoot().addOrReplaceChild(pattern.name(), CubeListBuilder.create(), PartPose.ZERO);
            for (int side : new int[]{-1, 1}) {
                var marks = CubeListBuilder.create().texOffs(0, 0);
                switch (pattern) {
                    case SPOTS -> {
                        spot(marks, side, 8.5F, -2.65F, 1.55F);
                        spot(marks, side, 9.8F, 2.5F, 1.35F);
                    }
                    case LENGTHWISE -> {
                        stripe(marks, side, 8.3F, -4.2F, 0.55F, 8.4F);
                        stripe(marks, side, 10, -3.6F, 0.7F, 7.2F);
                    }
                    case CROSSBANDS -> {
                        stripe(marks, side, 7.4F, -2.3F, 4, 0.7F);
                        stripe(marks, side, 7.8F, 1.8F, 3.4F, 0.65F);
                    }
                    case RINGS -> {
                        stripe(marks, side, 6.5F, -3.1F, 5.55F, 0.55F);
                        stripe(marks, side, 6.5F, 2.45F, 5.55F, 0.55F);
                    }
                    case SPECKLES -> {
                        spot(marks, side, 9.5F, -3.0F, 0.55F);
                        spot(marks, side, 8.1F, -1.0F, 0.72F);
                        spot(marks, side, 10.8F, 0.75F, 0.6F);
                        spot(marks, side, 8.7F, 3.05F, 0.54F);
                    }
                    case ASYMMETRIC -> {
                        spot(marks, side, side < 0 ? 8.2F : 9.55F, side < 0 ? -2.7F : 1.9F, 1.95F);
                        spot(marks, side, 9.2F, side < 0 ? 1.35F : -3, 0.90F);
                    }
                    default -> {}
                }
                group.addOrReplaceChild(side < 0 ? "left" : "right", marks, PartPose.ZERO);
            }
            if (pattern == Pattern.RINGS) {
                group.addOrReplaceChild("top", CubeListBuilder.create().texOffs(0, 0)
                        .addBox(-6.27F, 14.51F, -3.1F, 12.54F, 0.025F, 0.55F)
                        .addBox(-6.27F, 14.51F, 2.45F, 12.54F, 0.025F, 0.55F), PartPose.ZERO);
            }
        }
        return LayerDefinition.create(mesh, 128, 64).bakeRoot();
    }

    void render(PoseStack poses, VertexConsumer buffer, Caterpillar mount, CaterpillarMotion motion, int segment,
                float partial, boolean top, boolean left, boolean right) {
        var genome = mount.genome();
        var model = patterns.get(genome.pattern());
        if (model == null) return;
        int tint = tint(mount, motion, segment, partial);
        if (!left) model.getChild("left").render(poses, buffer, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, tint);
        if (!right) model.getChild("right").render(poses, buffer, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, tint);
        if (!top && genome.pattern() == Pattern.RINGS) {
            model.getChild("top").render(poses, buffer, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, tint);
        }
    }

    static int tint(Caterpillar mount, CaterpillarMotion motion, int segment, float partial) {
        float age = mount.tickCount + partial;
        boolean combat = mount.mood() == CaterpillarMood.DEFENSIVE || motion.claw() != 0 || motion.bomb() > 0 || motion.shock() > 0;
        float pulse = Mth.sin(age * (combat ? 0.34F : 0.10F) - segment * 0.65F);
        float intensity = (combat ? 0.69F : 0.54F) + 0.11F * pulse + 0.29F * motion.petting();
        intensity = Mth.lerp(motion.rest(), intensity, 0.15F + 0.04F * pulse);
        if (mount.mood() == CaterpillarMood.FRIGHTENED) intensity += mount.hurtTime / 22F;
        if (mount.habit() == Action.ALERT) intensity += Math.max(0, 1 - mount.habitAge(partial) / 12) * 0.35F;
        if (mount.isExhausted()) intensity *= 0.62F;
        return Math.round(255 * Mth.clamp(intensity, 0, 1)) << 24 | mount.genome().visibleGlowColor().rgb;
    }

    private static void stripe(CubeListBuilder marks, int side, float y, float z, float height, float length) {
        marks.addBox(side < 0 ? -7.68F : 7.655F, y, z, 0.025F, height, length);
    }

    private static void spot(CubeListBuilder marks, int side, float y, float z, float height) {
        stripe(marks, side, y - height * 0.5F, z - height * 0.27F, height, height * 0.54F);
        stripe(marks, side, y - height * 0.30F, z - height * 0.48F, height * 0.6F, height * 0.21F);
        stripe(marks, side, y - height * 0.30F, z + height * 0.27F, height * 0.6F, height * 0.21F);
    }
}

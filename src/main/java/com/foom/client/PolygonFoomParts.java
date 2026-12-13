package com.foom.client;

import static com.foom.client.PolygonSocket.*;
import static com.foom.entity.CaterpillarAbility.*;

import com.foom.entity.CaterpillarGenome;
import com.foom.entity.CaterpillarMotion;
import com.foom.entity.CaterpillarVariant;
import com.foom.entity.CaterpillarVisualTrait;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.util.Mth;

/** Fits shared Studio components onto the polygon anatomy's local sockets. */
record PolygonFoomParts(CaterpillarOrganModel organs, ModelPart traits, ModelPart face, ModelPart jaws, ModelPart limbs,
                        boolean modular) {
    PolygonFoomParts(CaterpillarOrganModel organs, ModelPart traits, ModelPart face, ModelPart jaws, ModelPart limbs) {
        this(organs, traits, face, jaws, limbs, false);
    }

    PolygonFoomParts modularParts() {
        return new PolygonFoomParts(organs, traits, face, jaws, limbs, true);
    }

    private static final int IVORY = 0xFFF0DFC1, BONE_SHADE = 0xFFB4A68A;

    static boolean replacesAntennae(CaterpillarGenome genome, int traits) {
        return genome.supports(SCANNER) || CaterpillarVisualTrait.LONG_ANTENNAE.isSet(traits);
    }

    static boolean replacesLegs(CaterpillarGenome genome, int index) {
        return genome.sprinter() || genome.supports(FINS) || index == 0 && genome.supports(FRONT_CLAWS);
    }

    static void antennaRotation(PoseStack pose, int side, float pitch, float sway, float petting) {
        pose.mulPose(Axis.XP.rotation(pitch + side * sway * 0.22F));
        pose.mulPose(Axis.ZP.rotation(0.052F * petting + side * sway * 0.35F));
    }

    void head(PoseStack pose, VertexConsumer buffer, int light, int overlay, CaterpillarGenome genome,
              CaterpillarVariant variant, int mask, boolean charged, int glow, float pitch, float sway, CaterpillarMotion motion) {
        boolean horns = CaterpillarVisualTrait.CRYSTAL_HORNS.isSet(mask);
        var palette = variant.headPalette();
        if (CaterpillarVisualTrait.FLUFFY_CREST.isSet(mask)) {
            pose.pushPose();
            HEAD_TOP.fit(pose, 1, 0, 15, 3.6F, 0.83F, 0.80F, 0.80F);
            traits.getChild(horns ? "split_crest" : "head_crest").render(pose, buffer, light, overlay, palette.fur());
            pose.popPose();
        }
        if (CaterpillarVisualTrait.BONE_VISOR.isSet(mask)) {
            pose.pushPose();
            HEAD_TOP.fit(pose, 1, 0, 14.6F, 6.65F, 0.78F, 0.71F, 0.80F);
            pose.translate(0, -0.32F * UNIT, 1.65F * UNIT);
            traits.getChild("visor").render(pose, buffer, light, overlay, IVORY);
            pose.popPose();
        }
        for (int side : new int[]{-1, 1}) {
            String s = suffix(side);
            if (!modular && genome.supports(GILLS)) fit(organs.part("gill" + s), GILL, side, pose, buffer, light, overlay,
                    0xFFDB837C, 0.86F, 0.84F, 0.84F);
            if (horns) {
                fit(traits.getChild("horn" + s), HORN, side, pose, buffer, light, overlay,
                        charged ? 0xFF94F8FF : 0xFF4CC9D5, 0.75F, 0.73F, 0.80F);
                fit(traits.getChild("facet" + s), HORN, side, pose, buffer, charged ? LightTexture.FULL_BRIGHT : light, overlay,
                        0xFFB8FFF4, 0.75F, 0.73F, 0.80F);
            }
            if (CaterpillarVisualTrait.BONE_VISOR.isSet(mask)) fit(traits.getChild("visor_cheek" + s), HEAD_CHEEK, side,
                    pose, buffer, light, overlay, BONE_SHADE, 0.79F, 0.75F, 0.79F);
            if (modular ? CaterpillarVisualTrait.LONG_ANTENNAE.isSet(mask) : replacesAntennae(genome, mask))
                antenna(pose, buffer, light, overlay, side, !modular && genome.supports(SCANNER),
                    CaterpillarVisualTrait.LONG_ANTENNAE.isSet(mask), palette, glow, pitch, sway, motion);
        }
        if (modular) return;
        if (genome.supports(BOMBARDIER)) {
            pose.pushPose();
            MUZZLE.fit(pose, 1, 0, 5.85F, 7.6F, 0.84F, 0.80F, 0.83F);
            face.getChild("throat").render(pose, buffer, light, overlay, 0xFF241324);
            face.getChild("nozzle").render(pose, buffer, light, overlay, 0xFF722C44);
            face.getChild("nozzle_rim").render(pose, buffer, light, overlay, 0xFFBD4866);
            face.getChild("ember").render(pose, buffer, illuminated(light, 9 + motion.bomb() * 6), overlay, 0xFFEA6847);
            pose.popPose();
        } else if (genome.supports(DIGGING_JAWS)) {
            for (int side : new int[]{-1, 1}) {
                var jaw = jaws.getChild(side < 0 ? "left_jaw" : "right_jaw");
                var hinge = jaw.getInitialPose();
                pose.pushPose();
                MUZZLE.fit(pose, 1, 0, 5.4F, 6.36F, 0.82F, 1.03F, 1.08F);
                pose.translate(hinge.x * UNIT, hinge.y * UNIT, hinge.z * UNIT);
                pose.mulPose(Axis.YP.rotation(side * motion.dig() * 0.48F));
                pose.translate(-hinge.x * UNIT, -hinge.y * UNIT, -hinge.z * UNIT);
                jaw.render(pose, buffer, light, overlay, 0xFFC19869);
                pose.popPose();
            }
        }
    }

    private void antenna(PoseStack pose, VertexConsumer buffer, int light, int overlay, int side, boolean scan,
                         boolean longer, CaterpillarVariant.Palette palette, int glow, float pitch, float sway, CaterpillarMotion motion) {
        String s = suffix(side);
        pose.pushPose();
        ANTENNA.translate(pose, side);
        antennaRotation(pose, side, pitch, sway, motion.pettingWave());
        if (longer) {
            var antenna = traits.getChild("antenna" + s);
            pose.scale(0.82F, 0.77F, 0.84F);
            pose.mulPose(Axis.ZP.rotation(-side * 0.11F));
            antenna.getChild("stalk").render(pose, buffer, light, overlay, palette.antennae());
            var tip = antenna.getChild("tip");
            if (scan) {
                tip.translateAndRotate(pose);
                pose.translate(0, -0.6F * UNIT, 0);
                pose.scale(0.50F, 0.41F, 0.50F);
            } else {
                tip.render(pose, buffer, glow == 0 ? light : LightTexture.FULL_BRIGHT, overlay,
                        glow == 0 ? palette.spots() : glow);
            }
        } else {
            pose.scale(0.86F, 0.82F, 0.90F);
        }
        if (scan) {
            var scanner = organs.part("scanner" + s);
            var source = scanner.getInitialPose();
            pose.translate(-source.x * UNIT, -source.y * UNIT, -source.z * UNIT);
            scanner.render(pose, buffer, light, overlay, 0xFF48A9A9);
            if (motion.scan() > 0) {
                int pulse = Mth.color(0.35F + motion.scan() * 0.45F, 1, 0.94F) | 0xFF000000;
                organs.part("glow_scan" + s).render(pose, buffer, LightTexture.FULL_BRIGHT, overlay, pulse);
            }
        }
        pose.popPose();
    }

    void segment(PoseStack pose, VertexConsumer buffer, int light, int overlay, CaterpillarGenome genome,
                 CaterpillarVariant variant, int mask, int index, int count, int symbiont,
                 boolean top, boolean left, boolean right, CaterpillarMotion motion) {
        boolean last = index == count - 1;
        boolean wings = genome.supports(WINGS) && index < 2;
        boolean bed = last && genome.supports(FUR_BED);
        boolean claws = index == 0 && genome.supports(FRONT_CLAWS);
        for (int side : new int[]{-1, 1}) {
            String s = suffix(side);
            boolean occupied = side < 0 ? left : right;
            if (!modular && genome.supports(ARMOR) && !occupied) fit(organs.part("armor" + s), ARMOR_MOUNT, side, pose, buffer, light, overlay,
                    side < 0 ? 0xFF9E849F : 0xFFAE97AF, 0.85F, 0.95F, 0.92F);
            if (!modular && genome.supports(FINS)) {
                var fin = organs.part("fin" + s);
                CaterpillarOrganModel.poseFin(fin, side, motion);
                fit(fin, FIN, side, pose, buffer, light, overlay, 0xFF6BBBAB, 0.80F, 0.88F, claws ? 0.58F : 0.76F);
            }
            if (!modular && claws) {
                var claw = organs.part("claw" + s);
                claw.xRot = motion.claw();
                fit(claw, CLAW, side, pose, buffer, light, overlay, 0xFFAD7A5E, 0.85F, 0.85F, 0.77F);
            }
            if (!modular && genome.sprinter()) runner(pose, buffer, light, overlay, variant.palette().feet(), side, index, claws, motion);
            if (wings) {
                var wing = organs.part("wing" + s);
                var spar = organs.part("wing_spar" + s);
                wing.zRot = spar.zRot = -side * motion.wings();
                fit(wing, WING, side, pose, buffer, light, overlay, index == 0 ? 0xFFA383DE : 0xFFBF95E3, 0.79F, 0.86F, 0.79F);
                fit(spar, WING, side, pose, buffer, light, overlay, 0xFF674E9F, 0.79F, 0.86F, 0.79F);
            }
            if (!modular && genome.supports(ELECTRIC_SPINES) && index % 2 == 0 && !occupied) {
                fit(organs.part("electric" + s), ELECTRIC, side, pose, buffer, illuminated(light, motion.shock() * 15), overlay,
                        side < 0 ? 0xFFA3B2FF : 0xFF84DDFF, 0.82F, 0.84F, 0.85F);
            }
            if (CaterpillarVisualTrait.SIDE_SPIKES.isSet(mask)) {
                var spike = traits.getChild("spike" + s);
                pose.pushPose();
                SIDE.fit(pose, side, spike, 0.75F, 0.70F, 0.76F);
                if (occupied) pose.translate(0, -0.6F * UNIT, -4.55F * UNIT);
                spike.translateAndRotate(pose);
                spike.getChild("socket").render(pose, buffer, light, overlay, BONE_SHADE);
                spike.getChild("point").render(pose, buffer, light, overlay, IVORY);
                pose.popPose();
            }
        }
        if (!modular && last && genome.supports(SPRING_LEGS)) {
            var spring = organs.part("spring_tail");
            CaterpillarOrganModel.poseSpring(spring, motion);
            pose.pushPose();
            if (com.foom.entity.CaterpillarElement.ORDINARY.contains(genome.element())) pose.translate(0, -0.14F, 0);
            fit(spring, TAIL, 1, pose, buffer, light, overlay, 0xFF86646D, 0.93F, 0.92F, 0.82F);
            pose.popPose();
        }
        if (!modular && index == symbiont) {
            pose.pushPose();
            if (top) pose.translate(0, 0, -4.25F * UNIT);
            fit(organs.part("symbiont"), SEGMENT_TOP, 1, pose, buffer, illuminated(light, 6 + motion.heal() * 9),
                    overlay, 0xFF54E7C1, 0.79F, 0.83F, 0.82F);
            pose.popPose();
        }
        if (bed || CaterpillarVisualTrait.FLUFFY_CREST.isSet(mask)) {
            if (!modular && bed) deck(organs.furBed(top), pose, buffer, light, overlay, 0xFFEAD8BE, 0.72F, 0.78F, 0.93F);
            if (CaterpillarVisualTrait.FLUFFY_CREST.isSet(mask)) {
                boolean shared = top || wings || bed || index == symbiont;
                deck(traits.getChild(shared ? "cargo_crest" : "deck_crest"), pose, buffer, light, overlay,
                        variant.palette().fur(), shared ? 0.67F : 0.84F, shared ? 0.65F : 0.78F, 0.87F);
            }
        }
    }

    private void runner(PoseStack pose, VertexConsumer buffer, int light, int overlay, int color, int side, int segment,
                        boolean claws, CaterpillarMotion motion) {
        float stride = Mth.sin(motion.gaitPhase(segment)) * motion.footfall() * side;
        float tuck = motion.springCompress() * 0.64F + motion.springAir() * 0.82F + motion.springLand() * 0.48F;
        for (int pair = 0; pair < (claws ? 1 : 2); pair++) {
            var leg = limbs.getChild("runner_" + side + "_" + pair);
            var rest = leg.getInitialPose();
            float swing = pair == 0 ? stride : -stride;
            leg.y = rest.y + Math.max(0, swing) * 0.65F;
            leg.xRot = rest.xRot + swing * (0.50F + motion.run() * 0.36F) + tuck * 0.30F;
            leg.getChild("shin").xRot = -0.17F - Math.max(0, -swing) * 0.9F - tuck * 0.48F;
            pose.pushPose();
            pose.translate(0, 0.52F * UNIT, (pair == 0 ? -2.05F : 2.05F) * UNIT);
            fit(leg, LIMB, side, pose, buffer, light, overlay, color, 0.83F, 0.84F, 0.83F);
            pose.popPose();
        }
    }

    private static void deck(ModelPart part, PoseStack pose, VertexConsumer buffer, int light, int overlay,
                             int color, float sx, float sy, float sz) {
        pose.pushPose();
        SEGMENT_TOP.fit(pose, 1, 0, 14.25F, 0, sx, sy, sz);
        part.render(pose, buffer, light, overlay, color);
        pose.popPose();
    }

    private static void fit(ModelPart part, PolygonSocket socket, int side, PoseStack pose, VertexConsumer buffer,
                            int light, int overlay, int color, float sx, float sy, float sz) {
        pose.pushPose();
        socket.fit(pose, side, part, sx, sy, sz);
        part.render(pose, buffer, light, overlay, color);
        pose.popPose();
    }

    private static String suffix(int side) { return side < 0 ? "_left" : "_right"; }

    private static int illuminated(int light, float block) {
        return LightTexture.pack(Math.max(LightTexture.block(light), (int) block), LightTexture.sky(light));
    }
}

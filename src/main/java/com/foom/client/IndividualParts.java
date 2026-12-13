package com.foom.client;

import static com.foom.entity.CaterpillarAbility.*;
import static com.foom.entity.CaterpillarVisualTrait.*;

import com.foom.Foom;
import com.foom.entity.CaterpillarElement;
import com.foom.entity.CaterpillarGenome;
import com.foom.entity.CaterpillarMotion;
import com.foom.entity.CaterpillarVariant;
import com.foom.entity.CaterpillarVisualTrait;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.EnumMap;
import java.util.Locale;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;

/** Cosmetic modules share the V4 model space and the host's animated head/segment frame. */
final class IndividualParts {
    private final EnumMap<CaterpillarElement, EnumMap<CaterpillarVisualTrait, PolygonModel>> styles =
            new EnumMap<>(CaterpillarElement.class);
    private final PolygonModel wings;

    IndividualParts(ResourceManager resources) {
        for (var element : CaterpillarElement.ORDINARY) {
            var set = new EnumMap<CaterpillarVisualTrait, PolygonModel>(CaterpillarVisualTrait.class);
            for (var trait : CaterpillarVisualTrait.values()) {
                set.put(trait, load(resources, element.name().toLowerCase(Locale.ROOT) + "_" + trait.id()));
            }
            styles.put(element, set);
        }
        wings = load(resources, "ether_wings");
    }

    private static PolygonModel load(ResourceManager resources, String id) {
        return PolygonModel.load(resources, ResourceLocation.fromNamespaceAndPath(Foom.MOD_ID,
                "anatomy/polygon/individuality/" + id + ".json"));
    }

    private static void draw(PolygonModel model, PoseStack poses, StudioRender studio, int light, int overlay,
                             int root, int glow, PolygonModel.Motion motion) {
        model.visitNamed(poses, motion, (name, texture, mask, translucent, pose, vertices, skin) -> {
            boolean lit = glow != 0 && name.startsWith("vein_");
            int color = name.startsWith("root_skin_") ? root : lit ? glow : -1;
            PolygonModel.draw(studio, texture, null, false, pose, vertices,
                    studio.color("inherit", color), lit ? LightTexture.FULL_BRIGHT : light, overlay);
        });
    }

    void head(PoseStack pose, StudioRender studio, int light, int overlay, CaterpillarGenome genome,
              CaterpillarVariant variant, int mask, boolean charged, int glow, float pitch, float sway,
              CaterpillarMotion motion, boolean saddle) {
        if (mask == 0) return;
        var element = genome.element();
        var style = styles.get(element);
        int root = PolygonPalette.pigment(element, variant, variant.headPalette().head());
        boolean horns = CRYSTAL_HORNS.isSet(mask);
        boolean arc = element == CaterpillarElement.LIGHTNING;
        // A scanner or light organ replaces the entire feeler, including its animated hinge.
        if (LONG_ANTENNAE.isSet(mask) && !genome.supports(SCANNER) && !genome.supports(GLOW_TIPS))
            draw(style.get(LONG_ANTENNAE), pose, studio, light, overlay, root, glow, (side, p) -> {
                if (horns || arc) p.translate(0, 0, .067F);
                PolygonFoomParts.antennaRotation(p, side.equals("right") ? 1 : -1, pitch, sway, motion.pettingWave());
                if (element == CaterpillarElement.WATER) p.mulPose(Axis.XP.rotation(motion.stroke() * .21F));
                return true;
            });
        if (BONE_VISOR.isSet(mask))
            draw(style.get(BONE_VISOR), pose, studio, light, overlay, root, 0, PolygonModel.REST);
        if (horns) draw(style.get(CRYSTAL_HORNS), pose, studio, light, overlay, root,
                charged ? 0xFFAAFFFF : 0, (side, p) -> {
                    int sign = side.equals("right") ? 1 : -1;
                    if (arc) p.translate(-sign * .11F, .025F, 0);
                    if (saddle || arc) p.scale(.8F, .82F, .59F);
                    if (genome.supports(SCANNER) || genome.supports(GLOW_TIPS))
                        p.translate(0, 0, -.046F);
                    return true;
                });
        if (FLUFFY_CREST.isSet(mask))
            draw(style.get(FLUFFY_CREST), pose, studio, light, overlay, root, 0, (side, p) -> {
                if (!side.startsWith("head_")) return false;
                if (saddle) p.translate(0, -.012F, .08F);
                if (horns || LONG_ANTENNAE.isSet(mask)) p.scale(.65F, .74F, .78F);
                p.mulPose(Axis.XP.rotation(-motion.run() * .33F));
                return true;
            });
    }

    void segment(PoseStack poses, StudioRender studio, int light, int overlay, CaterpillarGenome genome,
                 CaterpillarVariant variant, int mask, int index, int count, int symbiont,
                 boolean top, boolean left, boolean right, CaterpillarMotion motion) {
        boolean winged = genome.supports(WINGS) && index < 2;
        if (!winged && !FLUFFY_CREST.isSet(mask) && !SIDE_SPIKES.isSet(mask)) return;
        var style = styles.get(genome.element());
        int root = PolygonPalette.pigment(genome.element(), variant,
                index == count - 1 ? variant.palette().tail() : variant.palette().middle());
        if (winged) draw(wings, poses, studio, light, overlay, root, 0, (side, p) -> {
            int sign = side.equals("right") ? 1 : -1;
            boolean busy = sign > 0 ? right : left;
            if (busy) {
                p.translate(0, .023F, -.135F);
                p.scale(.52F, .73F, .64F);
            }
            if (top) p.translate(sign * .04F, -.023F, 0);
            p.mulPose(Axis.ZP.rotation(sign * (busy ? .46F : -motion.wings())));
            return true;
        });
        if (SIDE_SPIKES.isSet(mask))
            draw(style.get(SIDE_SPIKES), poses, studio, light, overlay, root, 0, (side, p) -> {
                int sign = side.equals("right") ? 1 : -1;
                boolean busy = sign > 0 ? right : left;
                boolean shared = genome.supports(ARMOR) || genome.supports(ELECTRIC_SPINES)
                        || genome.supports(CAMOUFLAGE);
                if (busy || shared) {
                    p.translate(-sign * .034F, busy ? -.048F : -.077F, busy ? -.167F : .18F);
                    p.scale(.63F, .54F, .53F);
                }
                return true;
            });
        if (FLUFFY_CREST.isSet(mask))
            draw(style.get(FLUFFY_CREST), poses, studio, light, overlay, root, 0, (side, p) -> {
                if (!side.startsWith("deck_")) return false;
                int sign = side.endsWith("right") ? 1 : -1;
                if (top || winged || index == symbiont || index == count - 1 && genome.supports(FUR_BED)) {
                    p.translate(sign * .17F, -.056F, .184F);
                    p.mulPose(Axis.ZP.rotation(-sign * .53F));
                    p.scale(.65F, .61F, .48F);
                }
                p.mulPose(Axis.XP.rotation(-motion.run() * .36F - motion.stroke() * .15F));
                return true;
            });
    }
}

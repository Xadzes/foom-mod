package com.foom.client;

import static com.foom.entity.CaterpillarAbility.*;

import com.foom.Foom;
import com.foom.entity.CaterpillarAbility;
import com.foom.entity.CaterpillarElement;
import com.foom.entity.CaterpillarGenome;
import com.foom.entity.CaterpillarMotion;
import com.foom.entity.CaterpillarVariant;
import com.foom.entity.MutationMatrix;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.EnumMap;
import java.util.Locale;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Local V5 meshes, baked once at resource reload. The two sides have independent hinges. */
final class MutationParts {
    private final EnumMap<CaterpillarAbility, PolygonModel> organs = new EnumMap<>(CaterpillarAbility.class);
    private final PolygonModel arcs;

    MutationParts(ResourceManager resources) {
        for (var ability : CaterpillarAbility.values()) {
            String id = MutationMatrix.id(ability);
            if (id != null) organs.put(ability, load(resources, id));
        }
        arcs = load(resources, "arc");
    }

    private static PolygonModel load(ResourceManager resources, String id) {
        return PolygonModel.load(resources, ResourceLocation.fromNamespaceAndPath(Foom.MOD_ID,
                "anatomy/polygon/mutations/" + id.toLowerCase(Locale.ROOT) + ".json"));
    }

    private void draw(CaterpillarAbility ability, PoseStack poses, StudioRender studio, int light, int overlay,
                      int root, int vein, float brightness, PolygonModel.Motion motion) {
        organs.get(ability).visitNamed(poses, motion, (name, texture, mask, translucent, pose, vertices, skin) -> {
            boolean channel = name.startsWith("vein");
            int color = name.startsWith("root_skin") ? root : channel ? vein : -1;
            int lit = channel ? LightTexture.pack(Math.max(LightTexture.block(light), (int) brightness), LightTexture.sky(light)) : light;
            PolygonModel.draw(studio, texture, null, false, pose, vertices, studio.color("inherit", color), lit, overlay);
        });
    }

    void head(PoseStack poses, StudioRender studio, int light, int overlay, CaterpillarGenome genome,
              CaterpillarVariant variant, int glow, float pitch, float sway, CaterpillarMotion motion, boolean longAntennae) {
        int root = PolygonPalette.pigment(genome.element(), variant, variant.headPalette().head());
        if (genome.supports(GILLS) && genome.element() != CaterpillarElement.WATER)
            draw(GILLS, poses, studio, light, overlay, root, -1, 5, (side, p) -> {
                p.mulPose(Axis.XP.rotation(motion.stroke() * .22F));
                return true;
            });
        if (genome.supports(BOMBARDIER))
            draw(BOMBARDIER, poses, studio, light, overlay, root, -1, 9 + motion.bomb() * 6, PolygonModel.REST);
        if (genome.supports(DIGGING_JAWS))
            draw(DIGGING_JAWS, poses, studio, light, overlay, root, -1, 0, (side, p) -> {
                int sign = side.equals("right") ? 1 : -1;
                if (genome.element() == CaterpillarElement.EARTH) p.translate(sign * .04F, 0, .05F);
                p.mulPose(Axis.YP.rotation(sign * motion.dig() * .48F));
                return true;
            });
        boolean scan = genome.supports(SCANNER);
        if (scan || genome.supports(GLOW_TIPS))
            draw(scan ? SCANNER : GLOW_TIPS, poses, studio, light, overlay, root, glow == 0 ? -1 : glow,
                    scan ? motion.scan() * 15 : glow == 0 ? 6 : 15, (side, p) -> {
                if (genome.element() == CaterpillarElement.LIGHTNING) p.translate(0, 0, .05F);
                if (longAntennae) p.scale(1.13F, 1.49F, 1.19F);
                PolygonFoomParts.antennaRotation(p, side.equals("right") ? 1 : -1, pitch, sway, motion.pettingWave());
                return true;
            });
    }

    static boolean innatePads(CaterpillarElement element) {
        return element == CaterpillarElement.ETHER || element == CaterpillarElement.ICE;
    }

    void segment(PoseStack poses, StudioRender studio, int light, int overlay, CaterpillarGenome genome,
                 CaterpillarVariant variant, int index, int count, int symbiont,
                 boolean top, boolean left, boolean right, CaterpillarMotion motion) {
        int root = PolygonPalette.pigment(genome.element(), variant, index == count - 1 ? variant.palette().tail() : variant.palette().middle());
        boolean claws = index == 0 && genome.supports(FRONT_CLAWS);
        PolygonModel.Motion flank = (side, p) -> {
            if (side.equals("right") ? right : left) {
                p.translate(side.equals("right") ? -.035F : .035F, -.115F, -.185F);
                p.scale(.63F, .58F, .5F);
            }
            return true;
        };
        if (genome.supports(ARMOR)) draw(ARMOR, poses, studio, light, overlay, root, -1, 0, flank);
        if (genome.supports(CAMOUFLAGE) && genome.element() != CaterpillarElement.DARKNESS)
            draw(CAMOUFLAGE, poses, studio, light, overlay, root, -1, 0, flank);
        if (genome.supports(ELECTRIC_SPINES) && index % 2 == 0)
            draw(ELECTRIC_SPINES, poses, studio, light, overlay, root, -1, 5 + motion.shock() * 10, flank);
        if (genome.supports(FINS)) draw(FINS, poses, studio, light, overlay, root, -1, 4, (side, p) -> {
            int sign = side.equals("right") ? 1 : -1;
            if (claws || (sign > 0 ? right : left)) {
                p.translate(sign * -.025F, -.047F, -.11F);
                p.scale(.83F, .85F, .63F);
            }
            p.mulPose(Axis.YP.rotation(sign * motion.stroke() * .47F));
            p.mulPose(Axis.ZP.rotation(-sign * (.12F + motion.stroke() * .31F)));
            return true;
        });
        if (claws) draw(FRONT_CLAWS, poses, studio, light, overlay, root, -1, 0, (side, p) -> {
            if ((side.equals("right") ? right : left) && !side.startsWith("pincer")) {
                p.translate(0, -.02F, -.035F);
                p.scale(.88F, .86F, .86F);
            }
            if (side.startsWith("pincer")) p.mulPose(Axis.XP.rotation(-motion.claw() * .42F));
            else p.mulPose(Axis.XP.rotation(motion.claw()));
            return true;
        });
        if (genome.sprinter() && !innatePads(genome.element())) draw(RUNNER_LEGS, poses, studio, light, overlay, PolygonPalette.pigment(genome.element(), variant, variant.palette().feet()), -1, 0, (side, p) -> {
            if (side.equals("right") || side.equals("left")) {
                if (claws) { p.translate(0, 0, -.1F); p.scale(1, 1, .63F); }
                return true;
            }
            float stride = Mth.sin(motion.gaitPhase(index)) * motion.footfall() * (side.endsWith("right") ? 1 : -1);
            if (index % 2 != 0) stride = -stride;
            float tuck = motion.springCompress() * .64F + motion.springAir() * .82F + motion.springLand() * .48F;
            if (side.startsWith("shin")) p.mulPose(Axis.XP.rotation(-.06F - Math.max(0, -stride) * .54F - tuck * .48F));
            else {
                p.translate(0, Math.max(0, stride) * .65F / 16, 0);
                p.mulPose(Axis.XP.rotation(stride * (.5F + motion.run() * .36F) + tuck * .3F));
            }
            return true;
        });
        if (index == count - 1 && genome.supports(SPRING_LEGS))
            draw(SPRING_LEGS, poses, studio, light, overlay, root, -1, 0, (side, p) -> {
                if (side.startsWith("flex")) {
                    p.mulPose(Axis.XP.rotation(-.08F + .35F * motion.springCompress() + .14F * motion.springRelease()
                            + .19F * motion.springAir()));
                    return true;
                }
                if (side.startsWith("tip")) {
                    p.mulPose(Axis.XP.rotation(.16F + .42F * motion.springCompress() + .24F * motion.springRelease()));
                    return true;
                }
                p.mulPose(Axis.XP.rotation(-.06F - .24F * motion.springCompress() + .16F * motion.springRelease()
                        + .13F * motion.springAir() - .08F * motion.springLand()));
                p.mulPose(Axis.YP.rotation(motion.roll() * -.34F));
                return true;
            });
        if (index == symbiont) draw(SYMBIONT, poses, studio, light, overlay, root, -1, 6 + motion.heal() * 9, (side, p) -> {
            if (top) { p.translate(0, 0, -.295F); p.scale(.72F, .72F, .68F); }
            return true;
        });
        if (index == count - 1 && genome.supports(FUR_BED))
            draw(FUR_BED, poses, studio, light, overlay, variant.palette().fur(), -1, 0, (side, p) -> {
                if (top) { p.translate(0, 0, -.27F); p.scale(1, .7F, .34F); }
                return true;
            });
    }

    // Bind the front and rear bulbs rigidly. Only the intervening tissue blends frames.
    static float rearWeight(float z) {
        float t = Mth.clamp((-16 * z - 1.5F) / 8.5F, 0, 1);
        return t * t * (3 - 2 * t);
    }

    void bridge(PoseStack poses, StudioRender studio, int light, int overlay, Matrix4f head, Matrix4f segment,
                int color, int glow) {
        var rear = new Matrix4f(segment).translate(0, 0, 14.5F / 16);
        var a = new Vector3f();
        var b = new Vector3f();
        arcs.visitNamed(poses, PolygonModel.REST, (name, texture, mask, translucent, pose, vertices, skin) -> {
            boolean vein = name.startsWith("vein");
            int tint = studio.color("inherit", name.startsWith("root_skin") ? color : vein && glow != 0 ? glow : -1);
            var buffer = studio.polygonBuffer(texture, false);
            for (float[] v : vertices) {
                float t = rearWeight(v[2]);
                head.transformPosition(v[0], v[1], v[2], a).lerp(rear.transformPosition(v[0], v[1], v[2], b), t);
                var vertex = buffer.addVertex(pose, a.x, a.y, a.z).setColor(tint).setUv(v[3], v[4])
                        .setOverlay(overlay).setLight(vein ? LightTexture.FULL_BRIGHT : light);
                head.transformDirection(v[5], v[6], v[7], a).lerp(rear.transformDirection(v[5], v[6], v[7], b), t);
                if (a.lengthSquared() < 1E-8F) a.set(0, 1, 0);
                a.normalize();
                vertex.setNormal(pose, a.x, a.y, a.z);
            }
        });
    }
}

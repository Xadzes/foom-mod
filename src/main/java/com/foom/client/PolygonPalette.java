package com.foom.client;

import com.foom.Foom;
import com.foom.entity.CaterpillarMarkings.Color;
import com.foom.entity.CaterpillarVariant;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;

/** Uses the authored color for sand and the same painted shading for other palettes. */
record PolygonPalette(CaterpillarVariant variant, Color eye, int antennaGlow, boolean bombardier) {
    private static final ResourceLocation HEAD = texture("foom_base_head");
    private static final ResourceLocation SEGMENT = texture("foom_base_segment");
    private static final ResourceLocation SHADED_HEAD = texture("foom_neutral_head");
    private static final ResourceLocation SHADED_SEGMENT = texture("foom_neutral_segment");
    static final ResourceLocation SURFACE = texture("foom_surface");

    static void validate(ResourceManager resources) {
        for (var id : new ResourceLocation[]{SHADED_HEAD, SHADED_SEGMENT, SURFACE}) {
            if (resources.getResource(id).isEmpty()) throw new IllegalArgumentException("Missing polygon texture " + id);
        }
    }

    private static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath(Foom.MOD_ID, "textures/entity/polygon/" + name + ".png");
    }

    void render(PolygonModel model, PoseStack poses, StudioRender studio, int light, int overlay,
                PolygonModel.Motion motion, boolean rear) {
        model.visitNamed(poses, motion, (part, texture, emissive, translucent, pose, vertices, skin) -> {
            boolean iris = part.startsWith("iris_");
            boolean ocular = iris || part.startsWith("eye_") || part.startsWith("glint_") || part.startsWith("pupil_");
            boolean tip = part.startsWith("tip_");
            boolean antenna = tip || part.startsWith("antenna_");
            boolean glow = tip && antennaGlow != 0;
            int color = -1;
            int illumination = light;
            if (texture.equals(HEAD)) {
                if (ocular) {
                    if (iris && (eye != Color.NATURAL || variant != CaterpillarVariant.SAND)) {
                        texture = SHADED_HEAD;
                        color = eye == Color.NATURAL ? variant.headPalette().iris() : 0xFF000000 | eye.rgb;
                    }
                    if (variant.eclipse() || bombardier) illumination = LightTexture.pack(12, LightTexture.sky(light));
                } else if (glow) {
                    texture = SHADED_HEAD;
                    color = antennaGlow;
                    illumination = LightTexture.FULL_BRIGHT;
                } else if (variant != CaterpillarVariant.SAND && !part.equals("mouth_inner")) {
                    texture = SHADED_HEAD;
                    color = antenna ? variant.headPalette().antennae() : variant.headPalette().head();
                }
            } else if (texture.equals(SEGMENT) && variant != CaterpillarVariant.SAND) {
                texture = SHADED_SEGMENT;
                var palette = variant.palette();
                color = part.contains("_leg_") ? palette.feet() : rear ? palette.tail() : palette.middle();
            }
            PolygonModel.draw(studio, texture, emissive, translucent, pose, vertices,
                    studio.color("inherit", color), illumination, overlay);
        });
    }
}

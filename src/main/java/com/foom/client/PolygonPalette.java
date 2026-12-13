package com.foom.client;

import com.foom.Foom;
import com.foom.entity.CaterpillarElement;
import net.minecraft.util.Mth;
import com.foom.entity.CaterpillarMarkings.Color;
import com.foom.entity.CaterpillarVariant;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;

/** Uses the authored color for sand and the same painted shading for other palettes. */
record PolygonPalette(CaterpillarVariant variant, Color eye, int antennaGlow, boolean bombardier,
                      CaterpillarElement element, float age) {
    PolygonPalette(CaterpillarVariant variant, Color eye, int antennaGlow, boolean bombardier) {
        this(variant, eye, antennaGlow, bombardier, CaterpillarElement.NEUTRAL, 0);
    }

    private record Atlas(ResourceLocation shade, ResourceLocation glow) {}
    private static final java.util.Map<CaterpillarElement, Atlas> ATLASES = new java.util.EnumMap<>(CaterpillarElement.class);
    static {
        for (var element : CaterpillarElement.ORDINARY) {
            String name = "foom_" + element.name().toLowerCase(java.util.Locale.ROOT);
            ATLASES.put(element, new Atlas(texture(name + "_shade"), texture(name + "_glow")));
        }
    }

    static void validate(ResourceManager resources, CaterpillarElement element) {
        Atlas atlas = ATLASES.get(element);
        if (atlas != null && (resources.getResource(atlas.shade).isEmpty() || resources.getResource(atlas.glow).isEmpty()))
            throw new IllegalArgumentException("Incomplete atlas for " + element);
    }

    // The V4 atlas has no shared V2 cheek texel. Use the painter's base skin on the solid lid.
    static int pigment(CaterpillarElement element, CaterpillarVariant variant, int fallback) {
        if (variant != CaterpillarVariant.SAND) return fallback;
        return switch (element) {
            case FIRE -> 0xFFBD4437;
            case EARTH -> 0xFFA5724D;
            case WATER -> 0xFF2589AC;
            case ETHER -> 0xFF9775CD;
            case ICE -> 0xFF8AC8E2;
            case LIGHTNING -> 0xFFE19934;
            case DARKNESS -> 0xFF453B70;
            default -> fallback;
        };
    }

    private int intensity() {
        float wave = 0.5F + 0.5F * Mth.sin(age * 0.14F);
        return switch (element) {
            case LIGHTNING -> 45 + (int)(210 * Math.pow(wave, 12));
            case EARTH, DARKNESS -> 58;
            case WATER -> 60 + (int)(60 * wave);
            case ICE -> 110;
            default -> 150 + (int)(60 * wave);
        };
    }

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
        Atlas atlas = ATLASES.get(element);
        model.visitNamed(poses, motion, (part, texture, emissive, translucent, pose, vertices, skin) -> {
            boolean iris = part.startsWith("iris_");
            boolean ocular = iris || part.startsWith("eye_") || part.startsWith("glint_") || part.startsWith("pupil_");
            boolean tip = part.startsWith("tip_");
            boolean antenna = tip || part.startsWith("antenna_");
            boolean glow = tip && antennaGlow != 0;
            int color = -1;
            int illumination = light;
            if (atlas != null) {
                var body = variant.palette();
                var head = variant.headPalette();
                boolean eyePaint = iris;
                boolean shell = part.endsWith("_shell") || part.equals("skull_main");
                boolean organ = part.startsWith("throat_") || part.startsWith("branchia_")
                        || part.startsWith("conductor_") || part.contains("crest") || part.contains("mantle")
                        || part.startsWith("tail_fluke") || part.startsWith("tail_veil");
                if (part.equals("lid")) {
                    texture = SURFACE;
                    color = pigment(element, variant, variant.headPalette().head());
                } else if (eyePaint && (eye != Color.NATURAL || variant != CaterpillarVariant.SAND)) {
                    texture = atlas.shade;
                    color = eye == Color.NATURAL ? head.iris() : 0xFF000000 | eye.rgb;
                } else if (antenna && antennaGlow != 0 && (tip || element != CaterpillarElement.ETHER)) {
                    texture = atlas.shade;
                    color = antennaGlow;
                    illumination = LightTexture.FULL_BRIGHT;
                } else if (!ocular && !organ && variant != CaterpillarVariant.SAND
                        && !part.equals("mouth_inner") && !part.startsWith("tail_vent")
                        && !part.startsWith("tail_focus") && !part.startsWith("tail_prong")) {
                    texture = atlas.shade;
                    color = part.endsWith("_belly") ? body.belly() : part.contains("_leg_") ? body.feet()
                            : antenna ? head.antennae() : part.startsWith("tail_") ? body.tail()
                            : part.startsWith("segment_") ? (rear ? body.tail() : body.middle()) : head.head();
                }
                if (ocular && (variant.eclipse() || bombardier)) illumination = LightTexture.pack(12, LightTexture.sky(light));
                if (shell || organ || tip || antenna && element == CaterpillarElement.FIRE || part.startsWith("tail_") && !part.endsWith("_belly")) {
                    PolygonModel.draw(studio, texture, null, translucent, pose, vertices,
                            studio.color("inherit", color), illumination, overlay);
                    PolygonModel.glow(studio, atlas.glow, pose, vertices,
                            studio.color("inherit", (intensity() << 24) | 0xFFFFFF), overlay);
                    return;
                }
            } else if (texture.equals(HEAD)) {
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

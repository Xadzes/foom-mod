package com.foom.client;

import com.foom.entity.Caterpillar;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

/** Routes baked faces while procedural renderers continue passing a normal VertexConsumer. */
record StudioRender(MultiBufferSource buffers, RenderType fallback, boolean outlined, float opacity,
                    Colors colors, ResourceLocation previewFallback, Preview preview) implements VertexConsumer {
    @FunctionalInterface
    interface Preview {
        VertexConsumer buffer(ResourceLocation texture, boolean layer);
    }

    StudioRender(MultiBufferSource buffers, RenderType fallback, boolean outlined, float opacity, Colors colors) {
        this(buffers, fallback, outlined, opacity, colors, null, null);
    }

    static StudioRender preview(ResourceLocation fallback, Colors colors, Preview preview) {
        return new StudioRender(null, null, false, 1, colors, fallback, preview);
    }
    record Colors(int body, int glow, int eyes, int elemental) {
        static final Colors WHITE = new Colors(-1, -1, -1, -1);

        static Colors of(Caterpillar foom) {
            var variant = foom.getVariant();
            int glow = foom.genome().visibleGlowColor().rgb;
            int eyes = foom.genome().eyeColor().rgb;
            return new Colors(variant.palette().middle(), glow == 0 ? variant.palette().spots() : glow,
                    eyes == 0 ? variant.headPalette().iris() : eyes, -1);
        }
    }

    VertexConsumer fallbackBuffer() {
        return preview == null ? buffers.getBuffer(fallback) : preview.buffer(previewFallback, false);
    }

    VertexConsumer baseBuffer(ResourceLocation texture, StudioMaterial.Mode mode) {
        if (preview != null && texture != null) return preview.buffer(texture, false);
        return texture == null ? fallbackBuffer() : buffers.getBuffer(mode.renderType(texture, outlined, opacity < 1));
    }

    VertexConsumer polygonBuffer(ResourceLocation texture, boolean translucent) {
        if (preview != null) return preview.buffer(texture, false);
        var type = outlined ? RenderType.outline(texture)
                : translucent || opacity < 1 ? RenderType.entityTranslucentCull(texture) : RenderType.entityCutout(texture);
        return buffers.getBuffer(type);
    }

    VertexConsumer layerBuffer(StudioMaterial.Layer layer) {
        if (preview != null) return preview.buffer(layer.texture(), true);
        return buffers.getBuffer(layer.emissive() ? RenderType.entityTranslucentEmissive(layer.texture())
                : RenderType.entityTranslucent(layer.texture()));
    }

    int color(String tint, int inherited) {
        int rgb = switch (tint) {
            case "inherit" -> inherited;
            case "white" -> -1;
            case "genetic.body" -> colors.body;
            case "genetic.glow" -> colors.glow;
            case "genetic.eyes" -> colors.eyes;
            case "elemental" -> colors.elemental;
            default -> Integer.parseInt(tint.substring(1), 16);
        };
        int alpha = Math.round((inherited >>> 24) * opacity);
        return (alpha << 24) | (rgb & 0xFFFFFF);
    }

    @Override
    public void addVertex(float x, float y, float z, int color, float u, float v, int overlay, int light,
                          float nx, float ny, float nz) {
        fallbackBuffer().addVertex(x, y, z, color("inherit", color), u, v, overlay, light, nx, ny, nz);
    }

    @Override public VertexConsumer addVertex(float x, float y, float z) { fallbackBuffer().addVertex(x, y, z); return this; }
    @Override public VertexConsumer setColor(int r, int g, int b, int a) {
        fallbackBuffer().setColor(r, g, b, Math.round(a * opacity));
        return this;
    }
    @Override public VertexConsumer setUv(float u, float v) { fallbackBuffer().setUv(u, v); return this; }
    @Override public VertexConsumer setUv1(int u, int v) { fallbackBuffer().setUv1(u, v); return this; }
    @Override public VertexConsumer setUv2(int u, int v) { fallbackBuffer().setUv2(u, v); return this; }
    @Override public VertexConsumer setNormal(float x, float y, float z) { fallbackBuffer().setNormal(x, y, z); return this; }
}

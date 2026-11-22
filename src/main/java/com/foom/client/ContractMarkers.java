package com.foom.client;

import com.foom.Foom;
import com.foom.contract.ContractNetwork.Marker;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

@EventBusSubscriber(modid = Foom.MOD_ID, value = Dist.CLIENT)
public final class ContractMarkers {
    private static final int RANGE_BLOCKS = 64;
    private static final double HEAD_GAP = 1.0;
    private static final int PURPLE = 0xFFCD39FF;
    private static final int OUTLINE_PURPLE = 0xFFF59BFF;
    private static final int SUBPIXELS = 3;
    private static final float STROKE = 1.0F / SUBPIXELS;
    private static final Glyph EXCLAMATION = Glyph.create("##", "##", "##", "##", "##", "..", "##");
    private static final Glyph QUESTION = Glyph.create(".###.", "##.##", "...##", "..##.", "..##.", ".....", "..##.");
    private static final RenderType OUTLINE = layer("foom_contract_outline", RenderStateShard.NO_DEPTH_TEST);
    private static final RenderType FILL = layer("foom_contract_fill", RenderStateShard.LEQUAL_DEPTH_TEST);

    private ContractMarkers() {}

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) {
            return;
        }
        var view = ContractClient.view();
        Villager villager = ContractClient.trackedVillager();
        if (view == null || villager == null) {
            return;
        }
        var camera = event.getCamera();
        Vec3 offset = villager.getPosition(event.getPartialTick().getGameTimeDeltaPartialTick(false))
                .subtract(camera.getPosition());
        if (offset.lengthSqr() > RANGE_BLOCKS * RANGE_BLOCKS) {
            return;
        }

        Glyph glyph = view.marker() == Marker.SENDER ? EXCLAMATION : QUESTION;
        float scale = 0.9F / (glyph.height + 2 * STROKE);
        var poses = event.getPoseStack();
        poses.pushPose();
        poses.mulPose(event.getModelViewMatrix());
        poses.translate(offset.x, offset.y + villager.getBbHeight() + HEAD_GAP, offset.z);
        poses.mulPose(camera.rotation());
        poses.scale(scale, -scale, scale);
        poses.translate(-glyph.width / 2.0F, -glyph.height - STROKE, 0);

        var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        draw(glyph.fill, poses.last(), buffers.getBuffer(FILL), PURPLE);
        buffers.endBatch(FILL);
        draw(glyph.outline, poses.last(), buffers.getBuffer(OUTLINE), OUTLINE_PURPLE);
        buffers.endBatch(OUTLINE);
        poses.popPose();
    }

    private static RenderType layer(String name, RenderStateShard.DepthTestStateShard depth) {
        return RenderType.create(name, DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 4096,
                RenderType.CompositeState.builder()
                        .setShaderState(RenderStateShard.POSITION_COLOR_SHADER)
                        .setCullState(RenderStateShard.NO_CULL)
                        .setDepthTestState(depth)
                        .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                        .createCompositeState(false));
    }

    private static void draw(List<Pixel> pixels, PoseStack.Pose pose, VertexConsumer vertices, int color) {
        for (Pixel pixel : pixels) {
            vertices.addVertex(pose, pixel.x, pixel.y, 0).setColor(color);
            vertices.addVertex(pose, pixel.x, pixel.y + pixel.size, 0).setColor(color);
            vertices.addVertex(pose, pixel.x + pixel.size, pixel.y + pixel.size, 0).setColor(color);
            vertices.addVertex(pose, pixel.x + pixel.size, pixel.y, 0).setColor(color);
        }
    }

    private record Pixel(float x, float y, float size) {}

    private record Glyph(int width, int height, List<Pixel> fill, List<Pixel> outline) {
        static Glyph create(String... rows) {
            int width = rows[0].length();
            int height = rows.length;
            List<Pixel> fill = new ArrayList<>();
            List<Pixel> outline = new ArrayList<>();
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    if (rows[y].charAt(x) == '#') {
                        fill.add(new Pixel(x, y, 1));
                    }
                }
            }
            for (int y = -1; y <= height * SUBPIXELS; y++) {
                for (int x = -1; x <= width * SUBPIXELS; x++) {
                    if (!filled(rows, x, y) && touchesFill(rows, x, y)) {
                        outline.add(new Pixel(x * STROKE, y * STROKE, STROKE));
                    }
                }
            }
            return new Glyph(width, height, List.copyOf(fill), List.copyOf(outline));
        }

        private static boolean touchesFill(String[] rows, int x, int y) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dx = -1; dx <= 1; dx++) {
                    if (filled(rows, x + dx, y + dy)) {
                        return true;
                    }
                }
            }
            return false;
        }

        private static boolean filled(String[] rows, int subX, int subY) {
            int x = Math.floorDiv(subX, SUBPIXELS);
            int y = Math.floorDiv(subY, SUBPIXELS);
            return y >= 0 && y < rows.length && x >= 0 && x < rows[y].length() && rows[y].charAt(x) == '#';
        }
    }
}

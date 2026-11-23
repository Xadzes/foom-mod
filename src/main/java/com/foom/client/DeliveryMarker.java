package com.foom.client;

import com.foom.contract.ContractNetwork.View;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

final class DeliveryMarker {
    private static final int RANGE = 72;
    private static final float[][] RING = {{0.75F, 0}, {0, 0.75F}, {-0.75F, 0}, {0, -0.75F}};
    private static final int[] FACETS = {0xC6E695FF, 0xA88D45F0, 0xC4B971FF, 0xAE5835C9};

    private DeliveryMarker() {}

    static void render(RenderLevelStageEvent event, View view, Villager villager) {
        var minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.level.dimension() != Level.OVERWORLD || minecraft.player == null
                || minecraft.options.hideGui) return;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 camera = event.getCamera().getPosition();
        Vec3 position;
        if (villager != null) {
            position = villager.getPosition(partial).add(0, villager.getBbHeight() + 1.8, 0);
        } else {
            var destination = view.destination();
            if (Math.hypot(destination.getX() + 0.5 - camera.x, destination.getZ() + 0.5 - camera.z) > RANGE
                    || !minecraft.level.hasChunkAt(destination)) return;
            int surface = minecraft.level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, destination.getX(), destination.getZ());
            position = new Vec3(destination.getX() + 0.5, surface + 2.7, destination.getZ() + 0.5);
        }
        Vec3 offset = position.subtract(camera);
        if (offset.lengthSqr() > RANGE * RANGE) return;

        var pose = event.getPoseStack();
        var buffers = minecraft.renderBuffers().bufferSource();
        float time = (minecraft.level.getGameTime() % 1200) + partial;
        pose.pushPose();
        pose.mulPose(event.getModelViewMatrix());
        pose.translate(offset.x, offset.y + Mth.sin(time * 0.12F) * 0.13F, offset.z);
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(time * 1.5F));
        var type = RenderType.debugQuads();
        VertexConsumer mesh = buffers.getBuffer(type);
        for (int face = 0; face < RING.length; face++) {
            float[] first = RING[face];
            float[] next = RING[(face + 1) % RING.length];
            triangle(mesh, pose.last(), first, next, 0.85F, FACETS[face]);
            triangle(mesh, pose.last(), next, first, -1.05F, FACETS[(face + 1) % FACETS.length]);
        }
        buffers.endBatch(type);
        pose.popPose();

        pose.translate(0, 1.22, 0);
        pose.mulPose(event.getCamera().rotation());
        pose.scale(0.024F, -0.024F, 0.024F);
        int distance = ContractClient.distanceTo(minecraft.player.position(), position);
        Component label = Component.translatable("foom.contract.distance", distance);
        var font = minecraft.font;
        font.drawInBatch(label, -font.width(label) / 2.0F, -font.lineHeight / 2.0F, 0xFFE9DCFF, true,
                pose.last().pose(), buffers, Font.DisplayMode.NORMAL, 0x80301746, LightTexture.FULL_BRIGHT);
        buffers.endBatch();
        pose.popPose();
    }

    private static void triangle(VertexConsumer mesh, PoseStack.Pose pose, float[] a, float[] b, float tip, int color) {
        mesh.addVertex(pose, a[0], 0, a[1]).setColor(color);
        mesh.addVertex(pose, b[0], 0, b[1]).setColor(color);
        mesh.addVertex(pose, 0, tip, 0).setColor(color);
        mesh.addVertex(pose, 0, tip, 0).setColor(color);
    }
}

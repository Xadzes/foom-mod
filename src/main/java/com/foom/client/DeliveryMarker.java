package com.foom.client;

import com.foom.contract.ContractNetwork.View;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

final class DeliveryMarker {
    private static final int RANGE = 72;
    private static final float MARKER_SCALE = 0.06F;
    private static final float DISTANCE_SCALE = 0.024F;
    private static final int MARKER_COLOR = 0xFFF2D7FF;
    private static final int MARKER_OUTLINE = 0xFF351847;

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
        pose.mulPose(event.getCamera().rotation());
        pose.pushPose();
        pose.scale(MARKER_SCALE, -MARKER_SCALE, MARKER_SCALE);
        var font = minecraft.font;
        Component question = Component.literal("?");
        float textX = -font.width(question) / 2.0F;
        float textY = -font.lineHeight / 2.0F;
        for (int y = -1; y <= 1; y++) {
            for (int x = -1; x <= 1; x++) {
                if (x != 0 || y != 0) {
                    font.drawInBatch(question, textX + x, textY + y, MARKER_OUTLINE, false,
                            pose.last().pose(), buffers, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
                }
            }
        }
        font.drawInBatch(question, textX, textY, MARKER_COLOR, false,
                pose.last().pose(), buffers, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
        buffers.endBatch();
        pose.popPose();

        pose.translate(0, 0.68, 0);
        pose.scale(DISTANCE_SCALE, -DISTANCE_SCALE, DISTANCE_SCALE);
        int distance = ContractClient.distanceTo(minecraft.player.position(), position);
        Component label = Component.translatable("foom.contract.distance", distance);
        font.drawInBatch(label, -font.width(label) / 2.0F, -font.lineHeight / 2.0F, 0xFFE9DCFF, true,
                pose.last().pose(), buffers, Font.DisplayMode.NORMAL, 0x80301746, LightTexture.FULL_BRIGHT);
        buffers.endBatch();
        pose.popPose();
    }
}

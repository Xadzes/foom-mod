package com.foom.client;

import com.foom.Foom;
import com.foom.contract.ContractNetwork.Marker;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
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
    private static final RenderType OUTLINE = layer("foom_contract_outline", RenderStateShard.NO_DEPTH_TEST);
    private static final RenderType FILL = layer("foom_contract_fill", RenderStateShard.LEQUAL_DEPTH_TEST);

    private ContractMarkers() {}

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) {
            return;
        }
        var view = ContractClient.view();
        if (view == null) return;
        Villager villager = ContractClient.trackedVillager();
        if (view.marker() == Marker.RECIPIENT) {
            DeliveryMarker.render(event, view, villager);
            return;
        }
        if (villager == null) return;
        var camera = event.getCamera();
        Vec3 offset = villager.getPosition(event.getPartialTick().getGameTimeDeltaPartialTick(false))
                .subtract(camera.getPosition());
        if (offset.lengthSqr() > RANGE_BLOCKS * RANGE_BLOCKS) {
            return;
        }

        var poses = event.getPoseStack();
        poses.pushPose();
        poses.mulPose(event.getModelViewMatrix());
        float time = animationTime(event);
        poses.translate(offset.x, offset.y + villager.getBbHeight() + HEAD_GAP + 0.45 + bob(time), offset.z);
        poses.mulPose(camera.rotation());
        drawGlyph(poses, Marker.SENDER, time);
        poses.popPose();
    }

    static float animationTime(RenderLevelStageEvent event) {
        var level = Minecraft.getInstance().level;
        return (level == null ? 0 : level.getGameTime() % 1200)
                + event.getPartialTick().getGameTimeDeltaPartialTick(false);
    }

    static float bob(float time) {
        return Mth.sin(time * 0.12F) * 0.13F;
    }

    static void drawGlyph(PoseStack poses, Marker marker, float time) {
        boolean sender = marker == Marker.SENDER;
        float scale=(sender ? 1.06F : .93F)/49;
        poses.pushPose();
        poses.mulPose(Axis.ZP.rotationDegrees(Mth.sin(time * 0.08F) * 5));
        poses.scale(scale,-scale,scale);
        poses.translate(-.5F,-.5F,0);
        var buffers=Minecraft.getInstance().renderBuffers().bufferSource();
        var layer=sender ? OUTLINE : FILL;
        (sender ? ContractArt.SENDER : ContractArt.RECIPIENT).draw(poses.last().pose(),buffers.getBuffer(layer));
        buffers.endBatch(layer);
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
}

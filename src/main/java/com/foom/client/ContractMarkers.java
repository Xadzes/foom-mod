package com.foom.client;

import com.foom.Foom;
import com.foom.contract.ContractNetwork.Marker;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLivingEvent;

@EventBusSubscriber(modid = Foom.MOD_ID, value = Dist.CLIENT)
public final class ContractMarkers {
    static final float GLYPH_SCALE = 0.9F / 7;
    static final double HEAD_GAP = 1.0;
    private static final int PURPLE = 0xFFBA46FF;

    private ContractMarkers() {}

    @SubscribeEvent
    public static void render(RenderLivingEvent.Post<?, ?> event) {
        var view = ContractClient.view();
        var minecraft = Minecraft.getInstance();
        if (view == null || minecraft.player == null || !(event.getEntity() instanceof Villager villager)
                || villager.level().dimension() != Level.OVERWORLD || !villager.getUUID().equals(view.villager())
                || minecraft.getEntityRenderDispatcher().distanceToSqr(villager) > 40 * 40) {
            return;
        }
        Component glyph = Component.literal(view.marker() == Marker.SENDER ? "!" : "?").withStyle(ChatFormatting.BOLD);
        var pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(0, villager.getBbHeight() + HEAD_GAP, 0);
        pose.mulPose(minecraft.getEntityRenderDispatcher().cameraOrientation());
        pose.scale(GLYPH_SCALE, -GLYPH_SCALE, GLYPH_SCALE);
        Font font = minecraft.font;
        font.drawInBatch(glyph, -font.width(glyph) / 2.0F, -8, PURPLE, true, pose.last().pose(),
                event.getMultiBufferSource(), Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
        pose.popPose();
    }
}

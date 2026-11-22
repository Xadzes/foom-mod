package com.foom.client;

import com.foom.Foom;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

@EventBusSubscriber(modid = Foom.MOD_ID, value = Dist.CLIENT)
public final class FoomClient {
    private FoomClient() {}

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(Foom.CATERPILLAR.get(), CaterpillarRenderer::new);
    }
}

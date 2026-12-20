package com.foom.client;

import com.foom.Foom;
import com.foom.FoomSounds;
import com.foom.economy.FoomEconomy;
import net.minecraft.client.renderer.entity.VillagerRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.neoforge.client.model.geometry.IGeometryLoader;
import net.neoforged.neoforge.client.event.sound.PlaySoundSourceEvent;
import org.lwjgl.openal.AL;
import org.lwjgl.openal.AL10;
import org.lwjgl.openal.SOFTSourceSpatialize;

@EventBusSubscriber(modid = Foom.MOD_ID, value = Dist.CLIENT)
public final class FoomClient {
    private FoomClient() {}

    @SubscribeEvent
    public static void registerGeometry(ModelEvent.RegisterGeometryLoaders event) {
        IGeometryLoader<StudioItemGeometry> loader = (json, context) -> StudioItemGeometry.read(json);
        event.register(ResourceLocation.fromNamespaceAndPath(Foom.MOD_ID, "studio_item"), loader);
    }

    @SubscribeEvent
    public static void registerArtReload(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((ResourceManagerReloadListener) TurretItemRenderer::refreshExisting);
    }

    @SubscribeEvent
    public static void registerParticles(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(Foom.TURRET_BUBBLE.get(), TurretBubbleParticle::provider);
    }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(com.foom.crystal.CrystalRegistry.BEACON_ENTITY.get(), CrystalBeaconRenderer::new);
        event.registerEntityRenderer(Foom.FOOM_MERCHANT.get(), FoomMerchantRenderer::new);
        event.registerEntityRenderer(Foom.ROAD_BUILDER.get(), BuilderGear::new);
        event.registerEntityRenderer(Foom.CATERPILLAR.get(), CaterpillarRenderer::new);
        event.registerEntityRenderer(Foom.BONE_GUARDIAN_FOOM.get(), CaterpillarRenderer::new);
        event.registerEntityRenderer(Foom.CARAVAN_TRADER.get(), net.minecraft.client.renderer.entity.VillagerRenderer::new);
        event.registerEntityRenderer(Foom.BANDIT_RIDER.get(), BanditRenderer::new);
        event.registerEntityRenderer(Foom.CRYSTALLIX.get(), CrystallixRenderer::new);
        event.registerEntityRenderer(Foom.FLYING_CRYSTALLIX.get(), FlyingCrystallixRenderer::new);
        event.registerEntityRenderer(Foom.CRYSTALLIX_SHARD.get(), CrystallixShardRenderer::new);
    }

    @SubscribeEvent
    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(FoomEconomy.CRYSTAL_MENU.get(), CrystalWorkbenchScreen::new);
        event.register(FoomEconomy.TRADE_MENU.get(), TradeScreen::new);
        event.register(FoomEconomy.ROAD_MENU.get(), RoadTerminalScreen::new);
        event.register(Foom.CARGO_MENU.get(), CargoScreen::new);
        event.register(Foom.EQUIPMENT_MENU.get(), EquipmentScreen::new);
        event.register(Foom.TURRET_MENU.get(), TurretScreen::new);
    }

    @SubscribeEvent
    public static void addVillagerLayers(EntityRenderersEvent.AddLayers event) {
        if (event.getRenderer(EntityType.VILLAGER) instanceof VillagerRenderer renderer) {
            renderer.addLayer(new FoomMasterAccessoriesLayer(renderer, event.getContext().getResourceManager()));
        }
    }

    @SubscribeEvent
    public static void spatializeCaterpillarSounds(PlaySoundSourceEvent event) {
        ResourceLocation sound = event.getSound().getLocation();
        if (sound.getNamespace().equals(Foom.MOD_ID) && sound.getPath().startsWith(FoomSounds.CATERPILLAR_PREFIX)
                && AL.getCapabilities().AL_SOFT_source_spatialize) {
            // OpenAL defaults to non-positional stereo. Keep the original OGGs and spatialize just these sources.
            AL10.alSourcei(event.getChannel().source, SOFTSourceSpatialize.AL_SOURCE_SPATIALIZE_SOFT, AL10.AL_TRUE);
        }
    }
}

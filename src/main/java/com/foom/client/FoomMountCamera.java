package com.foom.client;

import com.foom.Foom;
import com.foom.FoomClientConfig;
import com.foom.entity.Caterpillar;
import net.minecraft.Util;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.CalculateDetachedCameraDistanceEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

@EventBusSubscriber(modid = Foom.MOD_ID, value = Dist.CLIENT)
public final class FoomMountCamera {
    private static final float EXTRA_DISTANCE = 0.35F;
    private static final long TRANSITION_MS = 400;
    private static LocalPlayer trackedPlayer;
    private static float start;
    private static float target;
    private static float zoom;
    private static long started;

    private FoomMountCamera() {}

    @SubscribeEvent
    public static void update(ViewportEvent.ComputeCameraAngles event) {
        if (!(event.getCamera().getEntity() instanceof LocalPlayer player) || !FoomClientConfig.MOUNT_CAMERA.get()
                || (player.getVehicle() != null && !(player.getVehicle() instanceof Caterpillar))) {
            reset();
            return;
        }
        long now = Util.getMillis();
        if (player != trackedPlayer) {
            reset();
            trackedPlayer = player;
        }
        float wanted = player.getVehicle() instanceof Caterpillar ? EXTRA_DISTANCE : 0;
        float progress = Mth.clamp((now - started) / (float) TRANSITION_MS, 0, 1);
        zoom = Mth.lerp(progress * progress * (3 - 2 * progress), start, target);
        if (wanted != target) {
            start = zoom;
            target = wanted;
            started = now;
        }
    }

    @SubscribeEvent
    public static void distance(CalculateDetachedCameraDistanceEvent event) {
        if (trackedPlayer != null && event.getCamera().getEntity() == trackedPlayer) {
            // NeoForge fires this before the vanilla camera clips its distance against blocks.
            event.setDistance(event.getDistance() * (1 + zoom));
        }
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        reset();
    }

    private static void reset() {
        trackedPlayer = null;
        start = target = zoom = 0;
        started = 0;
    }
}

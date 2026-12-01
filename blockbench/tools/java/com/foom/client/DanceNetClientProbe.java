package com.foom.client;

import com.foom.Foom;
import com.foom.entity.Caterpillar;
import com.foom.entity.DanceKind;
import com.mojang.blaze3d.vertex.PoseStack;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid=Foom.MOD_ID,value=Dist.CLIENT)
public final class DanceNetClientProbe {
    private static final EnumSet<DanceKind> SEEN = EnumSet.noneOf(DanceKind.class);
    private static int ticks;
    private static boolean joined;
    private static boolean baseDancesSeen;
    private static boolean checkedDiscoRise;
    private static boolean checkedDownwardNod;
    private static boolean checkedUpwardNod;
    private static boolean smokeSeen;
    private static int closeUpTick = -1;
    private static int idleFrames;

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) throws IOException, ReflectiveOperationException {
        if (!Boolean.getBoolean("foom.danceNetProbe")) return;
        Minecraft client = Minecraft.getInstance();
        if (++ticks > 2200) throw new IllegalStateException("Dance network probe timed out; observed "+SEEN);
        if (client.level == null || client.player == null) {
            if (joined) throw new IllegalStateException("Server disconnected before all dances were verified: "+SEEN);
            return;
        }
        if (!joined) client.getWindow().setWindowed(1280, 720);
        joined = true;
        client.options.hideGui = true;
        int idle = 0;
        for (var entity : client.level.entitiesForRendering()) {
            if (!(entity instanceof Caterpillar foom)) continue;
            if (!foom.isDancing()) {
                idle++;
                if (SEEN.contains(DanceKind.CONGA) && !renderedAccessories(client, foom).isEmpty()) {
                    throw new AssertionError("Idle foom kept a dance accessory");
                }
                continue;
            }
            var pose = foom.dancePose();
            if (pose.kind() == DanceKind.DISCO && !checkedDiscoRise
                    && pose.amount(foom, 1) > 0.2F && pose.amount(foom, 1) < 0.7F) {
                if (renderedAccessories(client, foom).contains(CaterpillarDanceAccessories.CIGARETTE_TEXTURE)) {
                    throw new AssertionError("Cigarette appeared before upright DISCO");
                }
                checkedDiscoRise = true;
            }
            if (pose.amount(foom, 1) < 0.9F || SEEN.contains(pose.kind())) continue;
            boolean cigarette = pose.kind() == DanceKind.DISCO;
            if (cigarette && !CaterpillarDanceAccessories.showsCigarette(foom, 1)) continue;
            var passes = renderedAccessories(client, foom);
            if (!passes.contains(CaterpillarDanceAccessories.FEDORA_TEXTURE)
                    || !passes.contains(CaterpillarDanceAccessories.GLASSES_TEXTURE)
                    || passes.contains(CaterpillarDanceAccessories.CIGARETTE_TEXTURE) != cigarette) {
                throw new AssertionError("Wrong accessory render passes for " + pose.kind() + ": " + passes);
            }
            if (cigarette) {
                checkedDownwardNod |= pose.headPitch(foom, 1) > 0.065F;
                checkedUpwardNod |= pose.headPitch(foom, 1) < -0.065F;
                var accessories = Capture.field(client.getEntityRenderDispatcher().getRenderer(foom), "danceAccessories");
                var emissions = (Map<?, ?>) Capture.field(accessories, "lastSmokeTick");
                smokeSeen |= emissions.containsKey(foom);
                if (!(checkedDiscoRise && checkedDownwardNod && checkedUpwardNod && smokeSeen)) continue;
            }
            SEEN.add(pose.kind());
            System.out.println("FOOM client received and rendered synchronized " + pose.kind());
        }
        if (!baseDancesSeen && SEEN.containsAll(EnumSet.of(DanceKind.FIGURE_EIGHT, DanceKind.DISCO, DanceKind.THE_WORM))) {
            baseDancesSeen = true;
            screenshot(client, "three-dances.png");
            Files.writeString(Path.of("focus-disco.txt"), "DISCO");
            closeUpTick = ticks + 14;
        }
        if (closeUpTick == ticks) {
            screenshot(client, "disco-closeup.png");
            Files.writeString(Path.of("poses-observed.txt"), SEEN.toString());
        }
        if (SEEN.contains(DanceKind.CONGA) && !Files.exists(Path.of("conga-observed.txt"))) {
            screenshot(client, "conga.png");
            Files.writeString(Path.of("conga-observed.txt"), SEEN.toString());
        }
        idleFrames = baseDancesSeen && SEEN.contains(DanceKind.CONGA) && idle == 3 ? idleFrames + 1 : 0;
        if (idleFrames >= 4) {
            screenshot(client, "music-stopped.png");
            Files.writeString(Path.of("net-result.txt"), "Dedicated server synced and rendered "
                    + SEEN + " with the fedora and pixel glasses. Upright DISCO rendered the cigarette during both "
                    + "head nod directions and emitted client smoke. All three fooms returned to idle after disc removal.\n");
            client.stop();
        }
    }

    private static Set<ResourceLocation> renderedAccessories(Minecraft client, Caterpillar foom) {
        var render = client.getEntityRenderDispatcher().getRenderer(foom);
        var passes = new HashSet<ResourceLocation>();
        var vertices = ClientProbe.draw(sink -> render.render(foom, foom.getYRot(), 1, new PoseStack(), type -> {
            for (var texture : new ResourceLocation[]{CaterpillarDanceAccessories.FEDORA_TEXTURE,
                    CaterpillarDanceAccessories.GLASSES_TEXTURE, CaterpillarDanceAccessories.CIGARETTE_TEXTURE}) {
                if (type == RenderType.entityCutoutNoCull(texture) || type == RenderType.entityCutout(texture)
                        || type == RenderType.entityTranslucent(texture)) passes.add(texture);
            }
            return sink;
        }, 0xF000F0));
        if (vertices.isEmpty()) throw new AssertionError("Remote foom rendered without geometry");
        return passes;
    }

    private static void screenshot(Minecraft client, String name) throws IOException {
        Path directory = client.gameDirectory.toPath().resolve("screenshots");
        Files.createDirectories(directory);
        try (var result = Screenshot.takeScreenshot(client.getMainRenderTarget())) {
            if (result.getWidth() > 64 && result.getHeight() > 64) result.writeToFile(directory.resolve(name));
            else System.err.println("FOOM screenshot unavailable for " + name + ": minimized framebuffer");
        }
    }
}

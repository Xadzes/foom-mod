// This source set is loaded only by runModelProbe. The normal client and release JAR omit it.
package com.foom.client;

import com.foom.Foom;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

@EventBusSubscriber(modid = Foom.MOD_ID, value = Dist.CLIENT)
public final class ClientProbe {
    private static int phase;
    private static Throwable failure;

    // Read the vertices emitted by the actual ModelPart renderer, including face UVs and normals.
    static List<float[]> draw(ModelPart part) {
        List<float[]> vertices = new ArrayList<>();
        VertexConsumer sink = (VertexConsumer)Proxy.newProxyInstance(VertexConsumer.class.getClassLoader(),
                new Class<?>[]{VertexConsumer.class}, (proxy, method, args) -> {
                    if (!method.getName().equals("addVertex") || args.length != 11)
                        throw new IllegalStateException(method.toString());
                    vertices.add(new float[]{(float)args[0], (float)args[1], (float)args[2],
                            (float)args[4], (float)args[5], (float)args[8], (float)args[9], (float)args[10]});
                    return null;
                });
        part.render(new PoseStack(), sink, 0, 0, -1);
        return vertices;
    }

    @SubscribeEvent
    public static void inspect(EntityRenderersEvent.AddLayers event) {
        if (phase != 0 && phase != 2) return;
        try {
            var renderer = event.getRenderer(Foom.CATERPILLAR.get());
            var model = Capture.field(renderer, "landHead");
            ModelPart root = (ModelPart)Capture.field(model, "root");
            var actual = draw(root.getChild("head_shell"));
            try (var reader = Files.newBufferedReader(Path.of(System.getProperty("foom.probe.baseline")))) {
                var baseline = draw(LandGeometry.read(reader).head().getChild("head_shell"));
                if (actual.size() != baseline.size()) throw new AssertionError("vertex count");
                for (int i=0; i<baseline.size(); i++) {
                    for (int axis=0; axis<8; axis++) {
                        float expected = baseline.get(i)[axis];
                        if (phase == 0 && i < 24 && axis == 0) expected += 0.25F/16;
                        if (Math.abs(actual.get(i)[axis] - expected) > 1e-5)
                            throw new AssertionError("phase "+phase+" vertex "+i+" channel "+axis);
                    }
                }
            }
            System.out.println("FOOM model probe: "+(phase==0?"24 edited vertices verified":"original vertices restored"));
            phase++;
        } catch (Throwable error) {
            failure = error;
        }
    }

    @SubscribeEvent
    public static void advance(ClientTickEvent.Post event) throws Exception {
        Minecraft client = Minecraft.getInstance();
        if (failure != null) throw new IllegalStateException("FOOM model probe failed", failure);
        if (client.getOverlay() != null) return;
        if (phase == 1) {
            phase = 2;
            if (!client.getResourcePackRepository().removePack("file/foom-probe")) throw new AssertionError("missing test pack");
            client.reloadResourcePacks();
        } else if (phase == 3) {
            Files.writeString(Path.of("probe-result.txt"), "24 edited vertices verified; original positions, normals and UVs restored\n");
            phase = 4;
            client.stop();
        }
    }
}

// This source set is loaded only by runModelProbe. The normal client and release JAR omit it.
package com.foom.client;

import com.foom.Foom;
import com.foom.entity.CaterpillarEyeShape;
import com.foom.entity.CaterpillarGenome;
import com.foom.entity.CaterpillarGenome.Body;
import com.foom.entity.CaterpillarGenome.Form;
import com.foom.entity.CaterpillarGenome.Organ;
import com.foom.entity.CaterpillarMarkings.Color;
import com.foom.entity.CaterpillarMarkings.Pattern;
import com.foom.entity.CaterpillarMood;
import com.foom.entity.CaterpillarVariant;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.phys.AABB;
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
        return draw(sink -> part.render(new PoseStack(), sink, 0, 0, -1));
    }

    private static List<float[]> draw(Consumer<VertexConsumer> render) {
        List<float[]> vertices = new ArrayList<>();
        VertexConsumer sink = (VertexConsumer)Proxy.newProxyInstance(VertexConsumer.class.getClassLoader(),
                new Class<?>[]{VertexConsumer.class}, (proxy, method, args) -> {
                    if (!method.getName().equals("addVertex") || args.length != 11)
                        throw new IllegalStateException(method.toString());
                    vertices.add(new float[]{(float)args[0], (float)args[1], (float)args[2],
                            (float)args[4], (float)args[5], (float)args[8], (float)args[9], (float)args[10]});
                    return null;
                });
        render.accept(sink);
        return vertices;
    }

    private static void checkSharedModels(CaterpillarModel head, CaterpillarModel segment) {
        var motion = new CaterpillarMotion(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
                0, 0, 0, 0, 0.5F, 0.5F, 0, 0.8F, 1.3F, -1, 0.4F, 0.2F, 0, 0, 0, 0);
        for (Form form : Form.values()) {
            var mutation = form == Form.LAND ? Organ.DIGGING_JAWS : null;
            var genome = new CaterpillarGenome(Body.STANDARD, form, mutation, 1, Pattern.NONE, Color.NATURAL, Color.NATURAL);
            var variant = form == Form.LAND ? CaterpillarVariant.FOREST : CaterpillarVariant.AZURE;
            for (CaterpillarEyeShape eye : CaterpillarEyeShape.values()) {
                var vertices = draw(sink -> head.renderHead(new PoseStack(), () -> sink, () -> sink, 0, 0,
                        variant, 0, eye, genome, CaterpillarMood.NEUTRAL, 0, 0, false, motion));
                if (vertices.isEmpty()) throw new AssertionError("Missing head for " + form + "/" + eye);
            }
            var vertices = draw(sink -> segment.renderSegment(new PoseStack(), () -> sink, () -> sink, 0, 0, 0,
                    variant, 0, false, false, false, motion, form.sprinter()));
            if (vertices.isEmpty()) throw new AssertionError("Missing segment for " + form);
        }
    }

    private static void checkLegAttachment(ModelPart root, boolean head) {
        var belly = bounds(root.getChild("belly"));
        for (String side : List.of("left_feet", "right_feet")) {
            var feet = root.getChild(side);
            for (String position : List.of("front", "rear")) {
                var leg = bounds(feet.getChild(position));
                if (head && position.equals("rear")) {
                    if (leg != null) throw new AssertionError("Unexpected second pair on the head");
                } else if (leg == null || !belly.intersects(leg) || leg.minZ < belly.minZ || leg.maxZ > belly.maxZ) {
                    throw new AssertionError((head ? "head/" : "segment/") + side + "/" + position + " detached from belly");
                }
            }
        }
    }

    private static AABB bounds(ModelPart part) {
        AABB result = null;
        for (float[] vertex : draw(part)) {
            var point = new AABB(vertex[0], vertex[1], vertex[2], vertex[0], vertex[1], vertex[2]);
            result = result == null ? point : result.minmax(point);
        }
        return result;
    }

    private static void checkTranslation(List<float[]> actual, List<float[]> baseline, String part) {
        if (actual.size() != baseline.size()) throw new AssertionError(part + " vertex count");
        for (int i = 0; i < baseline.size(); i++) {
            for (int axis = 0; axis < 8; axis++) {
                float expected = baseline.get(i)[axis];
                if (phase == 0 && i < 24 && axis == 0) expected += 0.25F / 16;
                if (Math.abs(actual.get(i)[axis] - expected) > 1e-5) {
                    throw new AssertionError(part + " phase " + phase + " vertex " + i + " channel " + axis);
                }
            }
        }
    }

    @SubscribeEvent
    public static void inspect(EntityRenderersEvent.AddLayers event) {
        if (phase != 0 && phase != 2) return;
        try {
            var renderer = event.getRenderer(Foom.CATERPILLAR.get());
            var model = Capture.field(renderer, "landHead");
            ModelPart root = (ModelPart)Capture.field(model, "root");
            try (var reader = Files.newBufferedReader(Path.of(System.getProperty("foom.probe.baseline")))) {
                checkTranslation(draw(root.getChild("head_shell")),
                        draw(LandGeometry.read(reader).head().getChild("head_shell")), "Head");
            }
            ModelPart equipment = (ModelPart) Capture.field(Capture.field(renderer, "model"), "root");
            try (var reader = Files.newBufferedReader(Path.of(System.getProperty("foom.probe.studio")))) {
                checkTranslation(draw(equipment.getChild("saddle_seat")),
                        draw(LandGeometry.readStudio(reader).getChild("saddle_seat")), "Saddle");
            }
            if (phase == 2) {
                var segment = (CaterpillarModel) Capture.field(renderer, "landSegment");
                checkSharedModels((CaterpillarModel) model, segment);
                checkLegAttachment(root, true);
                checkLegAttachment((ModelPart) Capture.field(segment, "root"), false);
            }
            System.out.println("FOOM model probe: "+(phase==0?"48 edited head and saddle vertices verified":"original vertices restored"));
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
            Files.writeString(Path.of("probe-result.txt"), "48 edited head and saddle vertices verified; original positions, normals and UVs restored\n"
                    + "Shared head and segment rendered for all forms and eye shapes\n"
                    + "One head leg pair and two segment leg pairs overlap their respective bellies\n");
            phase = 4;
            client.stop();
        }
    }
}

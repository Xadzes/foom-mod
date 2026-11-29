package com.foom.client;

import com.foom.entity.CaterpillarMotion;
import com.foom.entity.BoneGuardianFoom;
import com.foom.entity.Caterpillar;
import com.foom.entity.CaterpillarAbility;
import com.foom.entity.CaterpillarEyeShape;
import com.foom.entity.CaterpillarGenome;
import com.foom.entity.CaterpillarGenome.Body;
import com.foom.entity.CaterpillarGenome.Form;
import com.foom.entity.CaterpillarMarkings.Color;
import com.foom.entity.CaterpillarMarkings.Pattern;
import com.foom.entity.CaterpillarMood;
import com.foom.entity.CaterpillarVariant;
import com.foom.entity.CrystallixVariant;
import com.google.gson.Gson;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;

/** Static viewing compositions rendered by the same draw paths and palettes as the game. */
public final class StudioPreviews {
    private static final String FOOM_ATLAS = "foom:textures/entity/caterpillar.png";
    private static final String GUARDIAN_ATLAS = "foom:textures/entity/bone_guardian.png";
    private static final String CRYSTALLIX_ATLAS = "foom:textures/entity/crystallix.png";
    private static final CaterpillarMotion REST = new CaterpillarMotion(0, 0, 0, 0, 0, 0, 0, -0.46F,
            0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0);
    private static final String[] HEAD_ANCHORS = {"head_anchor", "saddle_anchor", "rider_anchor", "antenna_pivot", "mouth_anchor"};
    private static final String[] SEGMENT_ANCHORS = {"segment_front", "segment_back", "dorsal_anchor", "cargo_anchor"};

    private record Point(float x, float y, float z) {}
    private record Vertex(float x, float y, float z, float u, float v, int tint, String atlas) {}
    private record Section(String name, Map<String, Point> anchors, List<Vertex> vertices) {}

    private static VertexConsumer sink(List<Vertex> vertices, String atlas) {
        return (VertexConsumer) Proxy.newProxyInstance(VertexConsumer.class.getClassLoader(),
                new Class<?>[]{VertexConsumer.class}, (proxy, method, args) -> {
                    if (!method.getName().equals("addVertex") || args.length != 11) {
                        throw new IllegalStateException(method.toString());
                    }
                    vertices.add(new Vertex((float) args[0] * 16, (float) args[1] * 16, (float) args[2] * 16,
                            (float) args[4], (float) args[5], (int) args[3] & 0xFFFFFF, atlas));
                    return null;
                });
    }

    private static Map<String, Point> anchors(ModelPart base, PoseStack pose, String[] names) {
        var anchors = new LinkedHashMap<String, Point>();
        for (String name : names) {
            var anchor = LandGeometry.anchor(base, name);
            var point = pose.last().pose().transformPosition((float) anchor.x, (float) anchor.y,
                    (float) anchor.z, new Vector3f()).mul(16);
            anchors.put(name, new Point(point.x, point.y, point.z));
        }
        return anchors;
    }

    private static ModelPart part(Path base, String file) throws Exception {
        try (var reader = Files.newBufferedReader(base.resolve("studio").resolve(file + ".json"))) {
            return LandGeometry.readStudio(reader);
        }
    }

    private static Number bodyMeasure(String name, int index) throws ReflectiveOperationException {
        var method = Class.forName("com.foom.entity.CaterpillarBody").getDeclaredMethod(name, int.class);
        method.setAccessible(true);
        return (Number) method.invoke(null, index);
    }

    private static void fooms(Path base, Map<String, List<Section>> output) throws Exception {
        LandGeometry land;
        try (var reader = Files.newBufferedReader(base.resolve("land.json"))) {
            land = LandGeometry.read(reader);
        }
        var model = CaterpillarModel.studio(part(base, "foom"), part(base, "face"), part(base, "traits"));
        var head = model.withLandParts(land.head());
        var segment = model.withLandParts(land.segment());
        var organs = new CaterpillarOrganModel(part(base, "organs"));
        String skinAtlas = land.texture().toString();
        for (Form form : Form.values()) {
            var genome = new CaterpillarGenome(Body.STANDARD, form, null, 1, Pattern.NONE, Color.NATURAL, Color.NATURAL);
            var sections = new ArrayList<Section>();
            var pose = new PoseStack();
            pose.scale(genome.body().width, 1, 1);
            var vertices = new ArrayList<Vertex>();
            var skin = sink(vertices, skinAtlas);
            var detail = sink(vertices, FOOM_ATLAS);
            head.renderHead(pose, () -> skin, () -> detail, 0, 0, CaterpillarVariant.FOREST, 0,
                    CaterpillarEyeShape.ROUND, genome, CaterpillarMood.NEUTRAL, 0, 0, false, REST);
            if (genome.supports(CaterpillarAbility.GILLS)) organs.gills(pose, detail, 0, 0);
            sections.add(new Section("head", anchors(land.head(), pose, HEAD_ANCHORS), vertices));
            int count = form.fixedSegments == 0 ? Caterpillar.MIN_BODY_SEGMENTS : form.fixedSegments;
            for (int index = 0; index < count; index++) {
                pose = new PoseStack();
                pose.translate(0, form.sprinter() ? 0.07 / Caterpillar.MODEL_SCALE : 0,
                        -bodyMeasure("segmentDistance", index).doubleValue() * genome.body().length / Caterpillar.MODEL_SCALE);
                float scale = bodyMeasure("segmentScale", index).floatValue();
                pose.scale(scale * genome.body().width, scale, scale * genome.body().length);
                var segmentVertices = new ArrayList<Vertex>();
                var segmentSkin = sink(segmentVertices, skinAtlas);
                var segmentDetail = sink(segmentVertices, FOOM_ATLAS);
                segment.renderSegment(pose, () -> segmentSkin, () -> segmentDetail, 0, 0, index,
                        CaterpillarVariant.FOREST, 0, false, false, false, REST, form.sprinter());
                organs.segment(pose, segmentDetail, 0, 0, genome, index, count, -1, false, false, false, REST);
                sections.add(new Section("segment_" + (index + 1), anchors(land.segment(), pose, SEGMENT_ANCHORS),
                        segmentVertices));
            }
            output.put("phenotypes/" + form.name().toLowerCase(Locale.ROOT), sections);
        }
    }

    private static void creatures(Path base, Map<String, List<Section>> output) throws Exception {
        var guardian = new BoneGuardianModel(part(base, "guardian"));
        var rest = new BoneGuardianModel.Motion(0, 0, 0, false, false, 0, 0, 0);
        for (var coat : BoneGuardianFoom.Coat.values()) {
            var head = new ArrayList<Vertex>();
            var segment = new ArrayList<Vertex>();
            guardian.head(new PoseStack(), sink(head, GUARDIAN_ATLAS), 0, 0, coat, rest);
            var pose = new PoseStack();
            pose.translate(0, 0, -bodyMeasure("segmentDistance", 0).doubleValue() * 1.22 / Caterpillar.MODEL_SCALE);
            float scale = bodyMeasure("segmentScale", 0).floatValue() * 1.10F;
            pose.scale(scale, scale, scale);
            guardian.segment(pose, sink(segment, GUARDIAN_ATLAS), 0, 0, false, false, coat, rest);
            output.put("creatures/bone_guardian_" + coat.name().toLowerCase(Locale.ROOT),
                    List.of(new Section("head", Map.of(), head), new Section("segment_and_tail", Map.of(), segment)));
        }
        var crystallix = new CrystallixModel(part(base, "crystallix"));
        for (var name : List.of("melee", "ranged", "flying")) {
            var pose = new PoseStack();
            pose.scale(1.25F, 1.25F, 1.25F);
            var vertices = new ArrayList<Vertex>();
            crystallix.render(pose, sink(vertices, CRYSTALLIX_ATLAS), 0, 0,
                    name.equals("melee") ? CrystallixVariant.MELEE : CrystallixVariant.RANGED,
                    0, 0, name.equals("flying") ? 0.25F : 0);
            output.put("creatures/crystallix_" + name, List.of(new Section("body", Map.of(), vertices)));
        }
    }

    public static void main(String[] args) throws Exception {
        var output = new LinkedHashMap<String, List<Section>>();
        var base = Path.of("src/main/resources/assets/foom/anatomy");
        fooms(base, output);
        creatures(base, output);
        Path file = Path.of(args[0]);
        Files.createDirectories(file.getParent());
        Files.writeString(file, new Gson().toJson(output));
    }
}

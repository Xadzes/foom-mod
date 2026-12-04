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
import com.foom.item.CargoModuleItem;
import com.foom.equipment.TurretWeapon;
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
import java.util.Optional;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.server.packs.resources.ResourceManager;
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
    private record Profile(String path, CaterpillarGenome genome, boolean equipment) {}

    private static VertexConsumer sink(List<Vertex> vertices, String atlas) {
        return StudioRender.preview(ResourceLocation.parse(atlas), StudioRender.Colors.WHITE,
                (texture, layer) -> collector(vertices, texture.toString(), layer ? 0.002F : 0));
    }

    private static VertexConsumer collector(List<Vertex> vertices, String atlas, float bias) {
        return (VertexConsumer) Proxy.newProxyInstance(VertexConsumer.class.getClassLoader(),
                new Class<?>[]{VertexConsumer.class}, (proxy, method, args) -> {
                    if (!method.getName().equals("addVertex") || args.length != 11) {
                        throw new IllegalStateException(method.toString());
                    }
                    vertices.add(new Vertex((float) args[0] * 16 + (float) args[8] * bias,
                            (float) args[1] * 16 + (float) args[9] * bias, (float) args[2] * 16 + (float) args[10] * bias,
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

    private static ModelPart part(Path base, String file, ResourceManager resources) throws Exception {
        if (resources != null) {
            var part = LandGeometry.studio(resources, file);
            VisualClips.load(resources, file, part, 1, CaterpillarRenderer::visualGroup);
            return part;
        }
        try (var reader = Files.newBufferedReader(base.resolve("studio").resolve(file + ".json"))) {
            return LandGeometry.readStudio(reader);
        }
    }

    private static Number bodyMeasure(String name, int index) throws ReflectiveOperationException {
        var method = Class.forName("com.foom.entity.CaterpillarBody").getDeclaredMethod(name, int.class);
        method.setAccessible(true);
        return (Number) method.invoke(null, index);
    }

    private static void fooms(Path base, Map<String, List<Section>> output, ResourceManager resources) throws Exception {
        LandGeometry land;
        if (resources != null) {
            land = LandGeometry.load(resources);
            VisualClips.load(resources, "land_head", land.head(), 1, CaterpillarRenderer::visualGroup);
            VisualClips.load(resources, "land_segment", land.segment(), 1, CaterpillarRenderer::visualGroup);
            part(base, "markings", resources);
            part(base, "guardian_shard", resources);
        } else {
            try (var reader = Files.newBufferedReader(base.resolve("land.json"))) {
                land = LandGeometry.read(reader);
            }
        }
        var model = CaterpillarModel.studio(part(base, "foom", resources), part(base, "face", resources),
                part(base, "traits", resources));
        var head = model.withLandParts(land.head());
        var segment = model.withLandParts(land.segment());
        var organs = new CaterpillarOrganModel(part(base, "organs", resources));
        String skinAtlas = land.texture().toString();
        var profiles = new ArrayList<Profile>();
        for (Form form : Form.values()) {
            var genome = new CaterpillarGenome(Body.STANDARD, form, null, 1, Pattern.NONE, Color.NATURAL, Color.NATURAL);
            profiles.add(new Profile("phenotypes/" + form.name().toLowerCase(Locale.ROOT), genome, false));
        }
        TurretGeometry turret = null;
        ModelPart cargo = null;
        if (resources != null) {
            turret = TurretGeometry.load(resources, TurretWeapon.CRYSTAL);
            cargo = CaterpillarEquipmentRenderer.loadCargo(resources, CargoModuleItem.Type.IRON);
            VisualClips.load(resources, "turret", turret.root(), 1, TurretModel::visualGroup);
            for (var mutation : CaterpillarGenome.Organ.values()) {
                if (mutation.spawnChance <= 0) continue;
                for (Form form : Form.values()) {
                    var genome = new CaterpillarGenome(Body.STANDARD, form, mutation, 1, Pattern.NONE, Color.NATURAL, Color.NATURAL);
                    if (genome.mutation() != mutation) continue;
                    profiles.add(new Profile("mutations/" + mutation.name().toLowerCase(Locale.ROOT), genome, false));
                    break;
                }
            }
            profiles.add(new Profile("equipment/foom_loaded", CaterpillarGenome.LEGACY, true));
        }
        for (Profile profile : profiles) {
            var genome = profile.genome();
            var form = genome.form();
            var sections = new ArrayList<Section>();
            var pose = new PoseStack();
            pose.scale(genome.body().width, 1, 1);
            var vertices = new ArrayList<Vertex>();
            var skin = sink(vertices, skinAtlas);
            var detail = sink(vertices, FOOM_ATLAS);
            head.renderHead(pose, () -> skin, () -> detail, 0, 0, CaterpillarVariant.FOREST, 0,
                    CaterpillarEyeShape.ROUND, genome, CaterpillarMood.NEUTRAL, 0, 0, false, REST);
            if (genome.supports(CaterpillarAbility.GILLS)) organs.gills(pose, detail, 0, 0);
            if (genome.supports(CaterpillarAbility.SCANNER)) organs.scanner(pose, detail, 0, 0, REST);
            if (profile.equipment()) {
                var anchor = LandGeometry.anchor(land.head(), "saddle_anchor");
                pose.pushPose();
                pose.translate(anchor.x, anchor.y - 14.45 / 16, anchor.z + 3.65 / 16);
                model.renderSaddle(pose, detail, 0, 0);
                pose.popPose();
            }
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
                boolean top = profile.equipment() && index < 2;
                segment.renderSegment(pose, () -> segmentSkin, () -> segmentDetail, 0, 0, index,
                        CaterpillarVariant.FOREST, 0, top, false, false, REST, form.sprinter());
                int symbiont = genome.supports(CaterpillarAbility.SYMBIONT) ? count - 1 : -1;
                organs.segment(pose, segmentDetail, 0, 0, genome, index, count, symbiont, top, false, false, REST);
                if (top) {
                    pose.pushPose();
                    if (index == 0) {
                        CaterpillarEquipmentRenderer.renderCargo(land, cargo, pose, segmentDetail, 0, 0);
                    } else {
                        pose.mulPose(turret.rig().mountFrame(LandGeometry.attachment(land.segment(), "dorsal_anchor")));
                        turret.root().render(pose, sink(segmentVertices, turret.texture().toString()), 0, 0);
                    }
                    pose.popPose();
                }
                sections.add(new Section("segment_" + (index + 1), anchors(land.segment(), pose, SEGMENT_ANCHORS),
                        segmentVertices));
            }
            output.put(profile.path(), sections);
        }
    }

    private static void creatures(Path base, Map<String, List<Section>> output, ResourceManager resources) throws Exception {
        var rest = new BoneGuardianModel.Motion(0, 0, 0, false, false, 0, 0, 0);
        for (var coat : BoneGuardianFoom.Coat.values()) {
            String variant = coat.name().toLowerCase(Locale.ROOT);
            ModelPart guardianParts = resources == null ? part(base, "guardian", null)
                    : LandGeometry.studio(resources, "guardian", variant);
            if (resources != null) VisualClips.load(resources, "guardian", guardianParts);
            var guardian = new BoneGuardianModel(guardianParts);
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
        var crystallix = new CrystallixModel(part(base, "crystallix", resources));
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
        if (args.length > 1 && args[1].equals("--art")) {
            var info = new PackLocationInfo("foom-art", Component.literal("FOOM art"), PackSource.DEFAULT, Optional.empty());
            try (var resources = new MultiPackResourceManager(PackType.CLIENT_RESOURCES,
                    List.of(new PathPackResources(info, Path.of("src/main/resources"))))) {
                fooms(base, output, resources);
                creatures(base, output, resources);
            }
        } else {
            fooms(base, output, null);
            creatures(base, output, null);
        }
        Path file = Path.of(args[0]);
        Files.createDirectories(file.getParent());
        Files.writeString(file, new Gson().toJson(output));
    }
}

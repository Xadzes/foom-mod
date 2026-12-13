package com.foom.client;

import com.google.gson.JsonPrimitive;
import com.foom.entity.CaterpillarEyeShape;
import com.foom.entity.CaterpillarElement;
import com.foom.entity.CaterpillarGenome;
import com.foom.entity.CaterpillarGenome.Body;
import com.foom.entity.CaterpillarGenome.Form;
import com.foom.entity.CaterpillarGenome.Lineage;
import com.foom.entity.CaterpillarGenome.Organ;
import com.foom.entity.CaterpillarMarkings.Color;
import com.foom.entity.CaterpillarMarkings.Pattern;
import com.foom.entity.CaterpillarMood;
import com.foom.entity.CaterpillarMotion;
import com.foom.entity.CaterpillarVariant;
import com.foom.entity.CaterpillarVisualTrait;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.zip.ZipFile;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.server.packs.resources.ResourceManager;
import org.joml.Intersectionf;
import org.joml.Matrix4f;
import org.joml.Vector3f;

public final class PolygonModelCheck {
    private static final int HEAD_TRIANGLES = 3746;
    private static final int JAW_TRIANGLES = 856;
    private static final int SEGMENT_TRIANGLES = 376;
    private static final int JOINT_TRIANGLES = 216;
    private static final int TAIL_TRIANGLES = 216;
    private static final ResourceLocation HEAD = ResourceLocation.parse("foom:anatomy/polygon/foom_head.json");
    private static final String ATLAS = "assets/foom/textures/entity/polygon/foom_head_0.png";
    private static final PolygonModel.Motion REST = (channel, poses) -> true;
    private static final PolygonPalette SAND = new PolygonPalette(CaterpillarVariant.SAND, Color.NATURAL, 0, false);

    private static List<Vector3f> geometry(PolygonModel model, PoseStack poses, PolygonModel.Motion motion) {
        List<Vector3f> result = new ArrayList<>();
        model.visit(poses, motion, (texture, emissive, translucent, pose, vertices, skin) -> {
            for (float[] v : vertices) result.add(pose.pose().transformPosition(v[0], v[1], v[2], new Vector3f()));
            for (int i = 0; i < vertices.length; i += 4) {
                var a = result.get(result.size() - vertices.length + i);
                var b = result.get(result.size() - vertices.length + i + 1);
                var c = result.get(result.size() - vertices.length + i + 2);
                var n = pose.transformNormal(vertices[i][5], vertices[i][6], vertices[i][7], new Vector3f());
                require(new Vector3f(b).sub(a).cross(new Vector3f(c).sub(a)).dot(n) > 0, "Inverted triangle");
                require(vertices[i + 2] == vertices[i + 3], "Expected exactly one triangle per render quad");
            }
        });
        return result;
    }

    public static void main(String[] args) throws Exception {
        var info = new PackLocationInfo("foom-polygon", Component.literal("FOOM model check"), PackSource.DEFAULT, Optional.empty());
        var path = Path.of("src/main/resources");
        try (var resources = new MultiPackResourceManager(PackType.CLIENT_RESOURCES, List.of(new PathPackResources(info, Path.of("build/resources/main"))));
             var jar = new ZipFile(args[0])) {
            require(jar.getEntry("assets/foom/" + HEAD.getPath()) != null && jar.getEntry(ATLAS) != null, "Missing JAR assets");
            var model = PolygonModel.load(resources, HEAD);
            List<Vector3f> rest = geometry(model, new PoseStack(), REST);
            require(rest.size() == 308 * 4, "Unexpected baked head triangle count");
            List<Vector3f> waved = geometry(model, new PoseStack(), (channel, poses) -> {
                if (channel.equals("antenna_left")) poses.mulPose(Axis.XP.rotation(0.35F));
                return true;
            });
            int leftStart = (108 + 44 + 44) * 4;
            int leftEnd = leftStart + 56 * 4;
            require(rest.subList(0, leftStart).equals(waved.subList(0, leftStart)), "Motion moved the skull or eye");
            require(!rest.subList(leftStart, leftEnd).equals(waved.subList(leftStart, leftEnd)), "Left antenna stayed still");
            require(rest.subList(leftEnd, rest.size()).equals(waved.subList(leftEnd, waved.size())), "Right antenna also moved");
            require(rest.subList(leftStart, leftEnd).stream().anyMatch(v ->
                    v.distance(new Vector3f(-1.5F / 16, 14.25F / 16, 2.5F / 16)) < 1e-6F), "Missing antenna pivot vertex");
            for (int i = leftStart; i < leftEnd; i++) {
                var pivot = new Vector3f(-1.5F / 16, 14.25F / 16, 2.5F / 16);
                require(new Vector3f(rest.get(i)).sub(pivot).rotateX(0.35F).add(pivot).distance(waved.get(i)) < 1e-6F,
                        "Antenna did not rotate about the authored joint");
            }

            var data = StudioVisuals.read(resources, HEAD);
            var head = data.getAsJsonObject("root").getAsJsonArray("children").get(0).getAsJsonObject();
            head.getAsJsonArray("scale").set(0, new JsonPrimitive(-1));
            head.getAsJsonArray("rotation").set(1, new JsonPrimitive(Math.PI / 2));
            var socket = head.getAsJsonArray("children").get(1).getAsJsonObject();
            socket.addProperty("attachment", "test_socket");
            var module = PolygonModel.read(data, texture -> require(resources.getResource(texture).isPresent(), "Missing texture"));
            var first = new PoseStack();
            var second = new PoseStack();
            second.translate(2, 0, -4);
            second.mulPose(Axis.YP.rotationDegrees(90));
            second.scale(0.7F, 0.8F, 0.9F);
            var firstGeometry = geometry(module, first, REST);
            var secondGeometry = geometry(module, second, REST);
            for (int i = 0; i < firstGeometry.size(); i++) {
                var expected = second.last().pose().transformPosition(new Vector3f(firstGeometry.get(i)));
                require(expected.distance(secondGeometry.get(i)) < 1e-6F, "Repeated module has the wrong segment transform");
            }
            require(module.applyAttachment("test_socket", first, REST), "Missing test socket");
            require(module.applyAttachment("test_socket", second, REST), "Missing repeated socket");
            require(first.last().pose().getTranslation(new Vector3f()).distance(new Vector3f(-0.390625F, 0.46875F, 0.296875F))
                    < 1e-6F, "Nested rotation and reflected pivot did not reach the socket");
            require(second.last().pose().getTranslation(new Vector3f()).distance(first.last().pose().getTranslation(new Vector3f()))
                    > 1, "Repeated socket did not follow its segment");
            LandGeometry.load(resources);
            require(LandGeometry.studio(resources, "foom").hasChild("saddle_seat"), "Legacy saddle did not load");

            var sink = new CountingVertices();
            var studio = StudioRender.preview(null, StudioRender.Colors.WHITE, (texture, layer) -> sink);
            model.render(new PoseStack(), studio, 0, 0, 0xFF235671, REST);
            require(sink.vertices == 308 * 4 && sink.skin == 108 * 4, "Unexpected material or tint output");

            for (var element : com.foom.entity.CaterpillarElement.ORDINARY) {
                var set = PolygonAnatomy.load(resources, element);
                require(set != null && set.element() == element, "Missing " + element);
                var names = new java.util.HashSet<String>();
                set.head().visitNamed(new PoseStack(), REST, (part, texture, glow, transparent, pose, vertices, skin) -> {
                    names.add(part);
                    require(jar.getEntry("assets/foom/" + texture.getPath()) != null, "Missing atlas " + texture);
                });
                require(names.contains("throat_" + element.name().toLowerCase(java.util.Locale.ROOT))
                        && names.containsAll(List.of("jaw", "iris_left", "pupil_right")), "Missing V4 head groups " + element);
                require(set.segment(0, 1) == set.segment() && set.segment(1, 2) == set.rear().mesh(),
                        "Aquatic or sprinter body " + element);
                for (int count = 3; count <= 5; count++) {
                    require(set.segment(0, count) == set.segment() && set.segment(1, count) == set.middle().mesh()
                            && set.segment(count - 1, count) == set.rear().mesh(), "Segment mapping " + element);
                }
                checkFace(set);
                var replacement = set.face().pose(CaterpillarEyeShape.ROUND, CaterpillarMood.NEUTRAL,
                        0, 0, 0, 0, motion(0, 0, 0, 0), REST, true);
                var intact = new java.util.HashSet<String>();
                set.head().visitNamed(new PoseStack(), replacement, (part, texture, glow, transparent, pose, vertices, skin) ->
                        intact.add(part));
                require(intact.contains("jaw") && intact.stream().anyMatch(p -> p.startsWith("throat_")),
                        "Replacement removed innate anatomy " + element);
                for (var variant : CaterpillarVariant.values()) {
                    var pigments = new CapturedVertices();
                    var preview = StudioRender.preview(null, StudioRender.Colors.WHITE, (texture, layer) -> pigments);
                    new PolygonPalette(variant, Color.PINK, 0xFFA9FCFF, false, element, 20)
                            .render(set.head(), new PoseStack(), preview, 0, 0, REST, false);
                    require(pigments.colors.contains(0xFFA9FCFF) && pigments.colors.contains(0xFF000000 | Color.PINK.rgb)
                            && pigments.colors.contains(variant == CaterpillarVariant.SAND ? -1 : variant.headPalette().head()),
                            "V4 pigment channels " + element + " " + variant);
                }
                checkEquipmentFit(resources, set);
                var idle = motion(0, 0, 0, 0);
                var stride = motion(1, 2.8F, 0, 0);
                for (var body : List.of(set.segment(), set.middle().mesh(), set.rear().mesh())) {
                    var standing = geometry(body, new PoseStack(), PolygonAnatomy.legMotion(0, idle));
                    var walking = geometry(body, new PoseStack(), PolygonAnatomy.legMotion(0, stride));
                    require(!standing.equals(walking), "Missing leg motion " + element);
                }
                for (float scale : new float[]{0.85F, 1, 1.15F}) {
                    var fit = new Matrix4f().scale(scale).mul(set.head().externalHeadFit());
                    var saddle = PolygonEquipmentFit.saddle(fit, new net.minecraft.world.phys.Vec3(0, scale, 0));
                    require(Math.abs(saddle.m30()) < 1E-6 && fit.determinant3x3() > 0, "Saddle fit " + element);
                }
                geometry(set.tail(), new PoseStack(), REST);
                geometry(set.joint(), new PoseStack(), REST);
            }
            var anatomy = PolygonAnatomy.load(resources);
            require(anatomy != null, "Missing final anatomy");
            require(geometry(anatomy.head(), new PoseStack(), REST).size() == HEAD_TRIANGLES * 4, "Final head geometry");
            require(geometry(anatomy.segment(), new PoseStack(), REST).size() == SEGMENT_TRIANGLES * 4, "Final segment geometry");
            require(geometry(anatomy.joint(), new PoseStack(), REST).size() == JOINT_TRIANGLES * 4, "Final joint geometry");
            require(geometry(anatomy.tail(), new PoseStack(), REST).size() == TAIL_TRIANGLES * 4, "Final tail geometry");
            for (String resource : List.of("anatomy/polygon/foom_base_head.json",
                    "anatomy/polygon/foom_base_segment.json", "anatomy/polygon/foom_base_segment_middle.json",
                    "anatomy/polygon/foom_base_segment_rear.json", "anatomy/polygon/foom_base_joint.json",
                    "anatomy/polygon/foom_base_tail.json",
                    "textures/entity/polygon/foom_base_head.png", "textures/entity/polygon/foom_base_segment.png",
                    "textures/entity/polygon/foom_neutral_head.png", "textures/entity/polygon/foom_neutral_segment.png",
                    "textures/entity/polygon/foom_surface.png")) {
                var name = "assets/foom/" + resource;
                var entry = jar.getEntry(name);
                require(entry != null, "Missing " + name);
                try (var stream = jar.getInputStream(entry)) {
                    require(java.util.Arrays.equals(stream.readAllBytes(), java.nio.file.Files.readAllBytes(path.resolve(name))),
                            "Stale JAR resource " + name);
                }
            }
            var segmentSink = new CountingVertices();
            var segmentStudio = StudioRender.preview(null, StudioRender.Colors.WHITE, (texture, layer) -> {
                require(texture.getPath().endsWith("/foom_base_segment.png"), "Unexpected segment atlas");
                return segmentSink;
            });
            for (int count : new int[]{1, 3, 6}) {
                segmentSink.vertices = 0;
                for (int i = 0; i < count; i++) {
                    var frame = new PoseStack();
                    frame.translate(0, 0, -i);
                    anatomy.renderSegment(frame, segmentStudio, 0, 0, i, count, motion(0, 0, 0, 0),
                            CaterpillarGenome.DEFAULT, SAND);
                    require(frame.last().pose().getTranslation(new Vector3f()).z == -i, "Tail transform leaked");
                    require(segmentSink.vertices == ((i + 1) * SEGMENT_TRIANGLES + (i == count - 1 ? TAIL_TRIANGLES : 0)) * 4,
                            "Tail must render exactly once on the final segment");
                }
            }
            checkMotion(anatomy);
            new MutationParts(resources);
            new IndividualParts(resources);
            for (var variant : com.foom.entity.CaterpillarVariant.values())
                require(variant.headPalette() == variant.palette(), "Split head palette " + variant);
            int modules = 0;
            for (var ability : com.foom.entity.CaterpillarAbility.values()) {
                var id = com.foom.entity.MutationMatrix.id(ability);
                if (id == null) continue;
                require(jar.getEntry("assets/foom/anatomy/polygon/mutations/" + id.toLowerCase(java.util.Locale.ROOT)
                        + ".json") != null, "Missing mutation " + id);
                modules++;
            }
            require(modules == 14 && jar.getEntry("assets/foom/anatomy/polygon/mutations/arc.json") != null,
                    "Unexpected mutation modules");
            require(MutationParts.rearWeight(0) == 0 && MutationParts.rearWeight(-11F/16) == 1,
                    "Lightning endpoints must be rigid");
            float previousWeight = 0;
            for (int i = 0; i <= 128; i++) {
                float weight = MutationParts.rearWeight(-i / 128F);
                require(weight >= previousWeight && weight <= 1, "Discontinuous lightning blend");
                previousWeight = weight;
            }
            checkFittedComponents(resources, anatomy);
            checkEquipmentFit(resources, anatomy);
            System.out.println("Verified polygon geometry, component sockets and replacements, eye and body pigments, and projected patterns");
        }
    }

    private static void checkFace(PolygonAnatomy anatomy) {
        var idle = motion(0, 0, 0, 0);
        var stride = motion(0.8F, 2.8F, 0, 0);
        var head = anatomy.head();
        var face = anatomy.face();
        var rest = geometry(head, new PoseStack(), REST);
        var open = face.pose(CaterpillarEyeShape.ROUND, CaterpillarMood.NEUTRAL, 0, 0, 0, 0, idle, REST);
        require(rest.equals(geometry(head, new PoseStack(), open)), "Neutral face changed the authored mesh");
        for (var shape : CaterpillarEyeShape.values()) {
            var blink = face.pose(shape, CaterpillarMood.NEUTRAL, 1, 0, 0, 0, idle, REST);
            var closed = geometry(head, new PoseStack(), blink);
            require(closed.size() < rest.size(), "Closed eyes still show the iris or pupil for " + shape);
            var halfBlink = face.pose(shape, CaterpillarMood.DROWSY, 0.31F, 0, 0.25F, 0, idle, REST);
            require(!geometry(head, new PoseStack(), halfBlink).equals(rest), "Missing partial lid for " + shape);
        }
        var sleeping = face.pose(CaterpillarEyeShape.ROUND, CaterpillarMood.DROWSY, 0, 0, 0, 0,
                motion(0, 0, 1, 0), REST);
        var closed = face.pose(CaterpillarEyeShape.ROUND, CaterpillarMood.NEUTRAL, 1, 0, 0, 0, idle, REST);
        require(geometry(head, new PoseStack(), sleeping).equals(geometry(head, new PoseStack(), closed)),
                "Sleep must close both lids");
        for (var mood : List.of(CaterpillarMood.DEFENSIVE, CaterpillarMood.CONTENT, CaterpillarMood.FRIGHTENED)) {
            var acting = face.pose(CaterpillarEyeShape.ROUND, mood, 0, 0, 0, 1, motion(0, 0, 0, 0.65F), REST);
            var changed = geometry(head, new PoseStack(), acting);
            if (anatomy.element() != com.foom.entity.CaterpillarElement.NEUTRAL) {
                var jawOnly = geometry(head, new PoseStack(),
                        (channel, poses) -> !channel.equals("jaw") || acting.apply(channel, poses));
                require(!rest.equals(jawOnly) && rest.getFirst().equals(jawOnly.getFirst()), "V4 jaw motion");
                continue;
            }
            int jawStart = (HEAD_TRIANGLES - JAW_TRIANGLES) * 4;
            require(!rest.subList(jawStart, rest.size()).equals(changed.subList(changed.size() - JAW_TRIANGLES * 4, changed.size())),
                    "Missing jaw movement");
            require(rest.getFirst().equals(changed.getFirst()), "Jaw animation moved the skull");
        }

    }

    private static void checkMotion(PolygonAnatomy anatomy) {
        checkFace(anatomy);
        var idle = motion(0, 0, 0, 0);
        var stride = motion(0.8F, 2.8F, 0, 0);
        var head = anatomy.head();
        var body = geometry(anatomy.segment(), new PoseStack(), PolygonAnatomy.legMotion(0, idle));
        var animated = geometry(anatomy.segment(), new PoseStack(), PolygonAnatomy.legMotion(0, stride));
        var next = geometry(anatomy.segment(), new PoseStack(), PolygonAnatomy.legMotion(1, stride));
        require(body.subList(0, JOINT_TRIANGLES * 4).equals(animated.subList(0, JOINT_TRIANGLES * 4)), "Gait moved the shell");
        require(!body.subList(JOINT_TRIANGLES * 4, body.size()).equals(animated.subList(JOINT_TRIANGLES * 4, body.size())), "Feet stayed still");
        require(!animated.equals(next), "Neighboring segments use the same gait phase");
        var leftLeg = new Vector3f(4.77154F * 6.05F / 7.21F, 7.9F - 2.5273F,
                (-9.9237F + 9.775F) * 6.4F / 3.325F).div(16);
        var rightLeg = new Vector3f(-leftLeg.x, leftLeg.y, leftLeg.z);
        for (int i = JOINT_TRIANGLES * 4; i < body.size(); i++) {
            var hinge = i < (JOINT_TRIANGLES + 80) * 4 ? leftLeg : rightLeg;
            var a = new Vector3f(body.get(i)).sub(hinge).div(6.05F / 7.21F, 1, 6.4F / 3.325F);
            var b = new Vector3f(animated.get(i)).sub(hinge).div(6.05F / 7.21F, 1, 6.4F / 3.325F);
            require(Math.abs(a.length() - b.length()) < 1e-6F,
                    "Foot moved off its attachment");
        }
        float sole = lowestFin(body);
        require(sole >= -0.001F && sole < 0.045F, "Standing fins must nearly reach the ground");
        var shell = body.subList(0, JOINT_TRIANGLES * 4);
        for (int step = 0; step < 12; step++) {
            var walking = motion(1, step * (float) Math.PI / 6, 0, 0);
            var walkingBody = geometry(anatomy.segment(), new PoseStack(), PolygonAnatomy.legMotion(0, walking));
            float contact = lowestFin(walkingBody);
            require(contact > -0.055F && contact < 0.07F, "Ground contact drifted during a stride");
            require(walkingBody.subList(JOINT_TRIANGLES * 4, (JOINT_TRIANGLES + 80) * 4).stream().anyMatch(vertex -> inside(shell, vertex)),
                    "Left leg detached during stride " + step);
            require(walkingBody.subList((JOINT_TRIANGLES + 80) * 4, walkingBody.size()).stream().anyMatch(vertex -> inside(shell, vertex)),
                    "Right leg detached during stride " + step);
        }
        var tailRest = new CountingVertices();
        var tailStride = new CountingVertices();
        var previewIdle = StudioRender.preview(null, StudioRender.Colors.WHITE, (texture, layer) -> tailRest);
        var previewStride = StudioRender.preview(null, StudioRender.Colors.WHITE, (texture, layer) -> tailStride);
        anatomy.renderSegment(new PoseStack(), previewIdle, 0, 0, 3, 4, idle, CaterpillarGenome.DEFAULT, SAND);
        anatomy.renderSegment(new PoseStack(), previewStride, 0, 0, 3, 4, stride, CaterpillarGenome.DEFAULT, SAND);
        require(tailRest.last.distance(tailStride.last) > 0.001F, "Tail stayed still during the gait");
        require(Math.abs(tailRest.last.distance(0, PolygonSocket.TAIL.y / 16, PolygonSocket.TAIL.z / 16)
                - tailStride.last.distance(0, PolygonSocket.TAIL.y / 16, PolygonSocket.TAIL.z / 16)) < 1e-6F, "Tail moved off its socket");

        var socket = new Vector3f(0, 9.25F / 16, -5.75F / 16);
        var straight = PolygonAnatomy.headFrame(20, 20, 0, 0, 0, 2, 1, 1, idle);
        var turned = PolygonAnatomy.headFrame(20, 72, 0.3F, 0, 0, 2, 1, 1, idle);
        require(straight.transformPosition(new Vector3f(socket)).distance(turned.transformPosition(new Vector3f(socket)))
                < 1e-6F, "Head rotation displaced the neck socket");
        var skull = headSurface(head);
        for (boolean neck : new boolean[]{true, false}) {
            for (float slope : new float[]{-0.65F, 0, 0.65F}) {
                for (float bend : new float[]{-1, 0, 1}) {
                    var previous = neck
                            ? PolygonAnatomy.headFrame(20 * bend, 72 * bend, 0.3F, 0, 0, 2, 1, 1, idle)
                            : new Matrix4f().rotateY(0.6F * bend).scale(1.8F, 1.65F, 1.7F);
                    var current = new Matrix4f().translate(-0.45F * bend, slope, -1.35F)
                            .rotateY(-0.56F * bend).rotateX(slope * 0.4F).rotateZ(0.1F * bend)
                            .scale(1.52F, 1.66F, 1.67F);
                    var bridge = PolygonAnatomy.jointFrame(previous, current, neck);
                    require(bridge != null && bridge.determinant3x3() > 0, "Invalid joint on a bend");
                    var poses = new PoseStack();
                    poses.mulPose(bridge);
                    var connector = geometry(anatomy.joint(), poses, REST);
                    require(connector.size() == JOINT_TRIANGLES * 4, "Joint lost faces");
                    checkOverlap(connector, bridge, previous, neck ? skull : shell, 1, neck, bend, slope);
                    checkOverlap(connector, bridge, current, shell, -1, neck, bend, slope);
                }
            }
        }

        // Nominal spacing and taper from CaterpillarBody. Check every possible pair in a six-segment trail.
        float[] spacing = {1.62F, 1.48F, 1.43F, 1.38F, 1.35F};
        float[] scales = {0.96F, 0.84F, 0.80F, 0.77F, 0.74F, 0.72F};
        float halfShell = (float) body.subList(0, JOINT_TRIANGLES * 4).stream().mapToDouble(v -> v.z).max().orElseThrow();
        require(halfShell > 0, "Missing shell half-length");
        for (int i = 0; i < spacing.length; i++) {
            float exposed = 1 - halfShell * 2 * (scales[i] + scales[i + 1]) / spacing[i];
            require(exposed >= 0.10F && exposed <= 0.15F, "Connector is too visible on pair " + i + ": " + exposed);
        }
    }

    private static void checkFittedComponents(ResourceManager resources, PolygonAnatomy anatomy) {
        var parts = new PolygonFoomParts(new CaterpillarOrganModel(LandGeometry.studio(resources, "organs")),
                LandGeometry.studio(resources, "traits"), LandGeometry.studio(resources, "face"),
                LandGeometry.load(resources).head(), LandGeometry.studio(resources, "foom"));
        var skull = headSurface(anatomy.head());
        var shell = geometry(anatomy.segment(), new PoseStack(), REST).subList(0, JOINT_TRIANGLES * 4);
        var failures = new ArrayList<String>();
        var segments = List.of(Organ.ARMOR, Organ.FINS, Organ.WINGS, Organ.SPRING_LEGS, Organ.FRONT_CLAWS,
                Organ.ELECTRIC_SPINES, Organ.SYMBIONT, Organ.FUR_BED, Organ.RUNNER_LEGS);
        var idle = motion(0, 0, 0, 0);
        var action = new CaterpillarMotion(1, 0.6F, 0.8F, 1, 0xFFA9FCFF, 0.5F, 0.1F, 0.40F, 0, 0.18F, 0,
                0, 0, 0, 0.57F, 0.8F, 1, 0.7F, 1, 1.4F, -1, 0.8F, 0.3F, 0.1F, 0.2F, 0.3F, 0);
        for (var organ : List.of(Organ.GILLS, Organ.BOMBARDIER, Organ.DIGGING_JAWS, Organ.SCANNER)) {
            var genome = genome(Body.STANDARD, organ);
            for (var motion : List.of(idle, action)) {
                var sink = new CapturedVertices();
                parts.head(new PoseStack(), sink, 0, 0, genome, CaterpillarVariant.AZURE, 0,
                        false, motion.antennaGlow(), 0.16F, 0.13F, motion);
                boolean replacesMuzzle = organ == Organ.BOMBARDIER || organ == Organ.DIGGING_JAWS;
                if (replacesMuzzle) {
                    var hidden = anatomy.face().pose(CaterpillarEyeShape.ROUND, CaterpillarMood.NEUTRAL,
                            0, 0, 0, 0, idle, REST, true);
                    require(geometry(anatomy.head(), new PoseStack(), hidden).size()
                            == (HEAD_TRIANGLES - JAW_TRIANGLES - 284) * 4, "Base mouth remained beneath " + organ);
                }
                checkContact(skull, sink, organ.name() + (motion == idle ? " (rest)" : " (action)"), failures);
            }
        }
        for (var organ : segments) for (var motion : List.of(idle, action)) {
            var sink = new CapturedVertices();
            parts.segment(new PoseStack(), sink, 0, 0, genome(Body.STANDARD, organ), CaterpillarVariant.TWILIGHT,
                    0, 0, 1, organ == Organ.SYMBIONT ? 0 : -1, false, false, false, motion);
            checkContact(shell, sink, organ.name() + (motion == idle ? " (rest)" : " (action)"), failures);
        }
        for (var trait : CaterpillarVisualTrait.values()) {
            int mask = 1 << trait.ordinal();
            var sink = new CapturedVertices();
            parts.head(new PoseStack(), sink, 0, 0, CaterpillarGenome.DEFAULT, CaterpillarVariant.SAND, mask,
                    true, 0, 0.22F, 0.12F, action);
            boolean body = trait == CaterpillarVisualTrait.FLUFFY_CREST || trait == CaterpillarVisualTrait.SIDE_SPIKES;
            if (trait != CaterpillarVisualTrait.SIDE_SPIKES) checkContact(skull, sink, trait.id(), failures);
            if (body) {
                sink = new CapturedVertices();
                parts.segment(new PoseStack(), sink, 0, 0, CaterpillarGenome.DEFAULT, CaterpillarVariant.SAND,
                        mask, 1, 3, -1, false, false, false, action);
                checkContact(shell, sink, trait.id() + " (body)", failures);
            }
        }
        require(failures.isEmpty(), String.join("; ", failures));

        for (var variant : CaterpillarVariant.values()) {
            var sink = new CapturedVertices();
            var studio = StudioRender.preview(null, StudioRender.Colors.WHITE, (texture, layer) -> sink);
            new PolygonPalette(variant, Color.PINK, 0xFFA9FCFF, false)
                    .render(anatomy.head(), new PoseStack(), studio, 0, 0, REST, false);
            require(sink.colors.contains(0xFFA9FCFF) && sink.colors.contains(0xFF000000 | Color.PINK.rgb)
                            && sink.colors.contains(variant == CaterpillarVariant.SAND ? -1 : variant.headPalette().head()),
                    "Pigment channels interfered for " + variant);
        }

        for (var pattern : Pattern.values()) {
            if (pattern == Pattern.NONE) continue;
            require(anatomy.markings().geometry(pattern, 0).length > 0 && anatomy.markings().geometry(pattern, 1).length > 0,
                    "Missing pattern geometry " + pattern);
        }
        require(Arrays.stream(anatomy.markings().geometry(Pattern.RINGS, 0))
                .anyMatch(vertex -> Math.abs(vertex[5]) > 0.2F && Math.abs(vertex[7]) > 0.2F), "Rings did not reach the shell chamfer");
        require(anatomy.markings().geometry(Pattern.RINGS, 2).length > 0, "Rings did not reach the deck");

        var combined = genome(Body.LARGE, Organ.ELECTRIC_SPINES, Organ.SPRING_LEGS);
        for (var body : Body.values()) {
            var pair = genome(body, Organ.ELECTRIC_SPINES, Organ.SPRING_LEGS);
            for (int count : new int[]{1, 3, 6}) {
                var sink = new CapturedVertices();
                var studio = StudioRender.preview(null, StudioRender.Colors.WHITE, (texture, layer) -> sink);
                for (int index = 0; index < count; index++) {
                    var frame = new PoseStack();
                    frame.translate(0.65F * index, 0.31F * index, -1.35F * index);
                    frame.mulPose(Axis.YP.rotation(0.42F * index));
                    frame.scale(pair.body().width, 1, pair.body().length);
                    var transform = new Matrix4f(frame.last().pose());
                    anatomy.renderSegment(frame, studio, 0, 0, index, count, action, pair, SAND);
                    require(sink.positions.size() == (index + 1) * SEGMENT_TRIANGLES * 4, "Spring tail double-rendered the base tail");
                    require(frame.last().pose().equals(transform), "Segment fit changed the caller pose");
                    var componentSink = new CapturedVertices();
                    parts.segment(frame, componentSink, 0, 0, pair, CaterpillarVariant.AZURE, 0, index, count,
                            -1, false, false, false, action);
                    require(componentSink.colors.contains(0xFFA3B2FF) == (index % 2 == 0)
                                    && componentSink.colors.contains(0xFF86646D) == (index == count - 1),
                            "Paired organs occupied the wrong segments");
                    require(frame.last().pose().equals(transform), "Attached organ changed the caller pose");
                }
            }
        }
        require(!PolygonFoomParts.replacesLegs(combined, 0)
                && PolygonFoomParts.replacesLegs(genome(Body.NARROW, Organ.RUNNER_LEGS), 0)
                && PolygonFoomParts.replacesLegs(genome(Body.STANDARD, Organ.FINS), 0)
                && PolygonFoomParts.replacesLegs(genome(Body.STANDARD, Organ.FRONT_CLAWS), 0)
                && !PolygonFoomParts.replacesLegs(genome(Body.STANDARD, Organ.FRONT_CLAWS), 1), "Wrong leg replacement scope");
    }

    private static void checkEquipmentFit(ResourceManager resources, PolygonAnatomy anatomy) {
        var failures = new ArrayList<String>();
        var land = LandGeometry.load(resources);
        var saddle = CaterpillarModel.studio(LandGeometry.studio(resources, "foom"),
                LandGeometry.studio(resources, "face"), LandGeometry.studio(resources, "traits"));
        var headPose = new PoseStack();
        anatomy.head().applyExternalHeadFit(headPose);
        headPose.mulPose(PolygonEquipmentFit.saddle(anatomy.head().externalHeadFit(), null));
        var saddleVertices = new CapturedVertices();
        saddle.renderSaddle(headPose, saddleVertices, 0, 0);
        checkContact(headSurface(anatomy.head()), saddleVertices, "saddle", failures);

        var seat = PolygonEquipmentFit.SOURCE_SEAT;
        var target = new net.minecraft.world.phys.Vec3(0, seat.y * 1.9, seat.z * 1.95);
        var frame = new Matrix4f().rotateY(0.13F).rotateX(-0.15F).scale(1.95F);
        var fitted = PolygonEquipmentFit.saddle(frame, target);
        // B2: follow the rider vertically in head space without shearing the straps on turns.
        var rest = PolygonEquipmentFit.saddle(frame, null);
        var center = rest.transformPosition(0, (float) seat.y, (float) seat.z, new Vector3f());
        var local = new Matrix4f(frame).invert().transformPosition((float) target.x, (float) target.y,
                (float) target.z, new Vector3f());
        var actual = fitted.transformPosition(0, (float) seat.y, (float) seat.z, new Vector3f());
        require(actual.distance(center.x, local.y, center.z) < 1E-5F,
                "Saddle drifted off the skull or missed the local rider height");
        float hinge = 9F / 16F;
        for (float limit : new float[]{-0.35F, 0.50F}) {
            var far = new net.minecraft.world.phys.Vec3(1, limit * 10, -1);
            var bounded = PolygonEquipmentFit.saddle(new Matrix4f(), far);
            var pad = bounded.transformPosition(0, (float) seat.y, (float) seat.z, new Vector3f());
            require(pad.distance(center.x, center.y + (center.y - hinge) * limit, center.z) < 1E-5F
                            && Math.abs(bounded.m11() - 1 - limit) < 1E-5F
                            && bounded.m10() == 0 && bounded.m12() == 0,
                    "Saddle exceeded vertical travel or sheared towards the passenger");
        }

        for (int index : new int[]{0, 1, 2}) {
            var body = new ArrayList<Vector3f>();
            anatomy.segment(index, 3).visitNamed(new PoseStack(), REST, (part, texture, emissive, translucent, pose, vertices, skin) -> {
                if (part.endsWith("_shell") || part.endsWith("_belly")) for (var v : vertices)
                    body.add(pose.pose().transformPosition(v[0], v[1], v[2], new Vector3f()));
            });
            for (var type : com.foom.item.CargoModuleItem.Type.values()) {
                var sink = new CapturedVertices();
                var cargo = CaterpillarEquipmentRenderer.loadCargo(resources, type);
                CaterpillarEquipmentRenderer.renderCargo(land, cargo, new PoseStack(), sink, 0, 0, true);
                checkContact(body, sink, type.name() + " cargo on segment " + index, failures);
            }
            for (var point : List.of(com.foom.equipment.EquipmentLayout.Point.LEFT, com.foom.equipment.EquipmentLayout.Point.RIGHT)) {
                var sink = new CapturedVertices();
                CaterpillarEquipmentRenderer.mountUpgrade(new PoseStack(), sink, 0, 0, point);
                checkContact(body, sink, point + " accessory bracket on segment " + index, failures);
            }
        }
        for (var variant : com.foom.equipment.TurretWeapon.values()) {
            var root = com.foom.model.AttachmentPose.packaged("anatomy/" + variant.model + ".json").getAsJsonObject("root");
            var rig = new com.foom.model.TurretRig(root);
            for (var point : List.of(com.foom.equipment.EquipmentLayout.Point.PORT,
                    com.foom.equipment.EquipmentLayout.Point.STARBOARD)) {
                var socket = com.foom.model.FoomEquipmentAnchors.weapon(point);
                var rotorFrame = rig.mountFrame(socket);
                for (var pose : com.foom.model.AttachmentPose.path(root, "rotating_base")) pose.appendTo(rotorFrame);
                require(com.foom.model.TurretRig.point(rotorFrame, net.minecraft.world.phys.Vec3.ZERO)
                        .distanceTo(socket.pivot()) < 1E-6, "Rotor detached from " + point + " for " + variant);
            }
        }
        require(failures.isEmpty(), String.join("; ", failures));
    }

    private static List<Vector3f> headSurface(PolygonModel head) {
        var result = new ArrayList<Vector3f>();
        head.visitNamed(new PoseStack(), REST, (part, texture, emissive, translucent, pose, vertices, skin) -> {
            if (part.equals("skull_main")) for (var v : vertices) {
                result.add(pose.pose().transformPosition(v[0], v[1], v[2], new Vector3f()));
            }
        });
        return result;
    }

    private static CaterpillarGenome genome(Body body, Organ... organs) {
        var slots = new EnumMap<CaterpillarGenome.MutationSlot, Organ>(CaterpillarGenome.MutationSlot.class);
        boolean winged = Arrays.asList(organs).contains(Organ.WINGS);
        for (var organ : organs) if (organ != Organ.WINGS) slots.put(organ.slot(), organ);
        var form = winged ? Form.FLYING : body == Body.STANDARD ? Form.LAND : Form.BOMBARDIER;
        return new CaterpillarGenome(winged ? CaterpillarElement.ETHER : CaterpillarElement.NEUTRAL,
                winged ? Lineage.ASCENDED_ETHER : Lineage.COMMON, body, form, slots, 1, Pattern.NONE, Color.NATURAL, Color.NATURAL);
    }

    private static void checkContact(List<Vector3f> surface, CapturedVertices sink, String label, List<String> failures) {
        if (sink.positions.isEmpty()) failures.add("Missing fitted component " + label);
        else if (sink.positions.stream().noneMatch(point -> inside(surface, point))) failures.add("Detached component " + label);
        else if (sink.positions.stream().allMatch(point -> inside(surface, point))) failures.add("Buried component " + label);
    }

    private static void checkOverlap(List<Vector3f> connector, Matrix4f bridge, Matrix4f frame,
                                     List<Vector3f> shell, int end, boolean neck, float bend, float slope) {
        // Sample just inside the connector cap. A point inside both solids proves overlap past the chamfer.
        var sample = bridge.transformPosition(0, 0, end * 1.25F / 16, new Vector3f());
        require(inside(connector, sample) && inside(shell, new Matrix4f(frame).invert().transformPosition(sample)),
                "Gap at connector end " + end + " (neck=" + neck + ", bend=" + bend + ", slope=" + slope + ")");
    }

    private static boolean inside(List<Vector3f> triangles, Vector3f point) {
        var ray = new Vector3f(0.97F, 0.13F, 0.21F);
        int crossings = 0;
        for (int i = 0; i < triangles.size(); i += 4) {
            float distance = Intersectionf.intersectRayTriangle(point, ray, triangles.get(i), triangles.get(i + 1),
                    triangles.get(i + 2), 1e-7F);
            if (distance > 1e-5F) crossings++;
        }
        return crossings % 2 == 1;
    }

    private static float lowestFin(List<Vector3f> segment) {
        return (float) segment.subList(JOINT_TRIANGLES * 4, segment.size()).stream().mapToDouble(v -> v.y).min().orElseThrow();
    }

    private static CaterpillarMotion motion(float effort, float phase, float rest, float pant) {
        return new CaterpillarMotion(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, rest, 0, 0, 0, 0, 0, 0,
                effort, phase, -1, 0, 0, 0, 0, 0, pant);
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static class CountingVertices implements VertexConsumer {
        int vertices;
        int skin;
        final Vector3f last = new Vector3f();

        @Override public VertexConsumer addVertex(float x, float y, float z) { vertices++; last.set(x, y, z); return this; }
        @Override public VertexConsumer setColor(int r, int g, int b, int a) {
            if (r == 0x23 && g == 0x56 && b == 0x71) skin++;
            return this;
        }
        @Override public VertexConsumer setUv(float u, float v) { return this; }
        @Override public VertexConsumer setUv1(int u, int v) { return this; }
        @Override public VertexConsumer setUv2(int u, int v) { return this; }
        @Override public VertexConsumer setNormal(float x, float y, float z) { return this; }
    }

    private static final class CapturedVertices extends CountingVertices {
        final List<Vector3f> positions = new ArrayList<>();
        final Set<Integer> colors = new HashSet<>();

        @Override public VertexConsumer addVertex(float x, float y, float z) {
            positions.add(new Vector3f(x, y, z));
            return super.addVertex(x, y, z);
        }

        @Override public VertexConsumer setColor(int r, int g, int b, int a) {
            colors.add(a << 24 | r << 16 | g << 8 | b);
            return super.setColor(r, g, b, a);
        }
    }
}

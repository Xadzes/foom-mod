// This source set is loaded only by runModelProbe. The normal client and release JAR omit it.
package com.foom.client;

import com.foom.entity.CaterpillarMotion;
import com.foom.entity.CaterpillarSegmentPose;
import com.foom.model.AttachmentPose;
import com.foom.model.TurretRig;
import com.google.gson.JsonArray;
import com.foom.Foom;
import com.foom.crystal.CrystalRegistry;
import com.foom.entity.BoneGuardianFoom;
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
import java.util.HashMap;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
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

    static List<float[]> draw(Consumer<VertexConsumer> render) {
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
                0, 0, 0, 0, 0.5F, 0.5F, 0, 0.8F, 1.3F, -1, 0.4F, 0.2F, 0, 0, 0, 0, com.foom.entity.FoomGesture.STILL);
        for (Form form : Form.values()) {
            var mutation = form == Form.LAND ? Organ.DIGGING_JAWS : null;
            var genome = com.foom.entity.ProbeGenome.create(form, mutation);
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

    private static void checkSaddle(List<float[]> actual, List<float[]> baseline) {
        if (actual.size() != baseline.size()) throw new AssertionError("Saddle vertex count");
        for (int i = 0; i < baseline.size(); i++) {
            float[] expected = baseline.get(i);
            if (phase == 0 && i < 24) {
                int uvIndex = i < 4 ? (i + 1) % 4 : i;
                float[] uv = baseline.get(uvIndex);
                expected = new float[]{1.25F / 16 + expected[2], expected[1], 1F / 16 - expected[0],
                        uv[3], uv[4], expected[7], expected[6], -expected[5]};
            }
            for (int axis = 0; axis < expected.length; axis++) {
                if (Math.abs(actual.get(i)[axis] - expected[axis]) > 1e-5) {
                    throw new AssertionError("Saddle phase " + phase + " vertex " + i + " channel " + axis);
                }
            }
        }
    }

    private static void checkTurretRig(ModelPart segment) {
        var weapon = com.foom.equipment.TurretWeapon.CRYSTAL;
        checkTurretRig(segment, TurretGeometry.load(Minecraft.getInstance().getResourceManager(), weapon));
        var data = AttachmentPose.packaged("anatomy/" + weapon.geometry() + ".json");
        var root = data.getAsJsonObject("root");
        var head = root.getAsJsonObject("children").getAsJsonObject("rotating_base")
                .getAsJsonObject("children").getAsJsonObject("head");
        var barrel = head.getAsJsonObject("children").getAsJsonObject("barrel_left");
        var angles = new JsonArray();
        angles.add(0.32F);
        angles.add(-0.24F);
        angles.add(0.15F);
        barrel.add("angles", angles);
        checkTurretRig(segment, new TurretGeometry(data, weapon));
    }

    private static void checkTurretRig(ModelPart segment, TurretGeometry turret) {
        var root = turret.root();
        var base = root.getChild("rotating_base");
        String[] barrels = {"left", "right", "center"};
        float[][] samples = {{0, 0, 0, 0, 1}, {123, 31, -0.28F, 0.12F, 2},
                {-42, -21, 0.15F, (float) Math.PI / 2, 0.55F},
                {54, 40, 0, (float) Math.PI, 1.4F}};
        for (float[] sample : samples) {
            float yaw = sample[0], pitch = sample[1], scale = sample[4];
            var body = new CaterpillarSegmentPose(Vec3.ZERO, 0.7F, new Vec3(0.14, 0.27, -0.32),
                    new Vec3(0, 0.8 * scale, 0), sample[2], sample[3], 1.2F * scale, scale, 0.8F * scale);
            var mount = turret.rig().mountFrame(LandGeometry.attachment(segment, "dorsal_anchor"));
            var shot = turret.rig().shotPose(body.localToOrigin().mul(mount), yaw, pitch);
            var head = TurretModel.aim(root, yaw, pitch);
            var poses = new PoseStack();
            poses.mulPose(body.localToOrigin());
            poses.mulPose(mount);
            root.translateAndRotate(poses);
            base.translateAndRotate(poses);
            head.translateAndRotate(poses);
            var forward = TurretRig.direction(poses.last().pose(), new Vec3(0, 0, -1)).normalize();
            if (forward.distanceTo(shot.forward()) > 1e-5) throw new AssertionError("Convergence differs from rendered head");
            for (int i = 0; i < barrels.length; i++) {
                poses.pushPose();
                String name = barrels[i];
                var barrel = head.getChild("barrel_" + name);
                barrel.translateAndRotate(poses);
                barrel.getChild("muzzle_" + name).translateAndRotate(poses);
                var emitter = TurretRig.point(poses.last().pose(), Vec3.ZERO);
                if (emitter.distanceTo(shot.muzzles().get(i)) > 1e-5) {
                    throw new AssertionError("Rendered muzzle " + name + " differs from the shared rig");
                }
                poses.popPose();
            }
        }
    }

    private record MaterialVertex(Vec3 position, Vec3 normal, int color, int light, float u, float v) {}

    private static void checkGuardianMaterials(Object renderer) throws ReflectiveOperationException {
        var base = (BoneGuardianModel) Capture.field(renderer, "guardianModel");
        var slate = (BoneGuardianModel) Capture.field(renderer, "guardianSlate");
        if (phase == 2) {
            if (base != slate) throw new AssertionError("Guardian variant was retained after resource reload");
            return;
        }
        if (base == slate) throw new AssertionError("Slate guardian did not select a visual variant");
        var baseRoot = (ModelPart) Capture.field(base, "root");
        var slateRoot = (ModelPart) Capture.field(slate, "root");
        var baseSkull = bounds(baseRoot.getChild("skull"));
        var slateSkull = bounds(slateRoot.getChild("skull"));
        if (!baseSkull.equals(slateSkull) || bounds(baseRoot.getChild("shell_0")).equals(bounds(slateRoot.getChild("shell_0")))) {
            throw new AssertionError("Expected a shared skull and an independent plate");
        }
        var channels = new HashMap<RenderType, List<MaterialVertex>>();
        MultiBufferSource buffers = type -> {
            var vertices = channels.computeIfAbsent(type, ignored -> new ArrayList<>());
            return (VertexConsumer) Proxy.newProxyInstance(VertexConsumer.class.getClassLoader(), new Class<?>[]{VertexConsumer.class},
                    (proxy, method, args) -> {
                        if (!method.getName().equals("addVertex") || args.length != 11) throw new AssertionError(method);
                        vertices.add(new MaterialVertex(new Vec3((float)args[0], (float)args[1], (float)args[2]),
                                new Vec3((float)args[8], (float)args[9], (float)args[10]),
                                (int)args[3], (int)args[7], (float)args[4], (float)args[5]));
                        return null;
                    });
        };
        int genetic = 0xFF72A6DE, elemental = 0xFF29CCD4;
        var fallback = RenderType.entityCutout(BoneGuardianModel.TEXTURE);
        var routing = new StudioRender(buffers, fallback, false, 1, new StudioRender.Colors(-1,-1,genetic,elemental));
        var motion = new BoneGuardianModel.Motion(12, 0.4F, 0.7F, false, false, 0, 0, 0);
        int light = LightTexture.pack(3, 5);
        slate.head(new PoseStack(), routing, light, 0, BoneGuardianFoom.Coat.SLATE, motion);
        slate.segment(new PoseStack(), routing, light, 0, false, false, BoneGuardianFoom.Coat.SLATE, motion);
        var bone = RenderType.entitySolid(probeTexture("bone"));
        var shell = RenderType.entitySolid(probeTexture("shell"));
        var shellFace = RenderType.entityCutoutNoCull(probeTexture("shell"));
        var trimFace = RenderType.entityCutoutNoCull(probeTexture("trim"));
        var clear = RenderType.entityTranslucent(probeTexture("trim"));
        var mask = RenderType.entityTranslucentEmissive(probeTexture("glow"));
        var tintMask = RenderType.entityTranslucent(probeTexture("glow"));
        for (var type : List.of(fallback, bone, shell, shellFace, trimFace, clear, mask, tintMask)) {
            if (!channels.containsKey(type) || channels.get(type).isEmpty()) throw new AssertionError("Missing render channel " + type);
        }
        var glow = channels.get(mask);
        if (glow.stream().anyMatch(v -> v.light != LightTexture.FULL_BRIGHT)
                || glow.stream().noneMatch(v -> v.color == genetic) || glow.stream().noneMatch(v -> v.color == elemental)) {
            throw new AssertionError("Emissive eye or stinger did not receive its light and palette channel");
        }
        if (channels.get(tintMask).stream().anyMatch(v -> v.light == LightTexture.FULL_BRIGHT || v.color != 0xFF7DF2D2)) {
            throw new AssertionError("Non-emissive mask did not preserve light or its declared tint");
        }
        checkMaterialFaces(channels.get(shellFace));
        checkMaterialFaces(channels.get(trimFace));
        channels.clear();
        base.segment(new PoseStack(), routing, light, 0, false, false, BoneGuardianFoom.Coat.ASH, motion);
        if (!channels.keySet().equals(java.util.Set.of(fallback))) {
            throw new AssertionError("Slate materials affected the base guardian");
        }
        System.out.println("FOOM material probe: slate textures, layers, scales and winding verified");
    }

    private static ResourceLocation probeTexture(String name) {
        return ResourceLocation.fromNamespaceAndPath(Foom.MOD_ID, "textures/e3_probe/" + name + ".png");
    }

    private static void checkMaterialFaces(List<MaterialVertex> vertices) {
        if (vertices.size() % 4 != 0) throw new AssertionError("Incomplete face");
        for (int i = 0; i < vertices.size(); i += 4) {
            var first = vertices.get(i);
            var tangent = vertices.get(i + 1).position.subtract(first.position);
            var second = vertices.get(i + 2).position.subtract(first.position);
            var normal = tangent.cross(second).normalize();
            if (first.normal.distanceTo(normal) > 1e-4) {
                throw new AssertionError("Reflected scaled plate normal " + first.normal + " differs from " + normal);
            }
            for (var v : vertices.subList(i, i + 4)) {
                if (v.u < 0 || v.v < 0 || v.u > 1 || v.v > 1) throw new AssertionError("Expected normalized per-texture UV");
            }
        }
    }

    @SubscribeEvent
    public static void inspect(EntityRenderersEvent.AddLayers event) {
        if (System.getProperty("foom.probe.baseline") == null) return;
        if (phase != 0 && phase != 2) return;
        try {
            var renderer = event.getRenderer(Foom.CATERPILLAR.get());
            checkGuardianMaterials(renderer);
            AnimationProbe.check(renderer, phase == 0);
            var model = Capture.field(renderer, "landHead");
            ModelPart root = (ModelPart)Capture.field(model, "root");
            try (var reader = Files.newBufferedReader(Path.of(System.getProperty("foom.probe.baseline")))) {
                checkTranslation(draw(root.getChild("head_shell")),
                        draw(LandGeometry.read(reader).head().getChild("head_shell")), "Head");
            }
            ModelPart equipment = (ModelPart) Capture.field(Capture.field(renderer, "model"), "root");
            try (var reader = Files.newBufferedReader(Path.of(System.getProperty("foom.probe.studio")))) {
                checkSaddle(draw(equipment.getChild("saddle_seat")),
                        draw(LandGeometry.readStudio(reader).getChild("saddle_seat")));
            }
            if (phase == 2) {
                var segment = (CaterpillarModel) Capture.field(renderer, "landSegment");
                checkSharedModels((CaterpillarModel) model, segment);
                checkLegAttachment(root, true);
                checkLegAttachment((ModelPart) Capture.field(segment, "root"), false);
                checkTurretRig(((LandGeometry) Capture.field(renderer, "land")).segment());
            }
            System.out.println("FOOM model probe: "+(phase==0?"48 edited head and saddle vertices verified":"original vertices restored"));
            phase++;
        } catch (Throwable error) {
            failure = error;
        }
    }

    @SubscribeEvent
    public static void advance(ClientTickEvent.Post event) throws Exception {
        if (System.getProperty("foom.probe.baseline") == null) return;
        Minecraft client = Minecraft.getInstance();
        if (failure != null) throw new IllegalStateException("FOOM model probe failed", failure);
        if (client.getOverlay() != null) return;
        if (phase == 1) {
            checkEtherCluster(client);
            ItemProbe.check(client, false);
            ItemProbe.installEdit();
            phase = 5;
            client.reloadResourcePacks().thenRun(() -> client.execute(() -> phase = 6));
        } else if (phase == 6) {
            ItemProbe.check(client, true);
            phase = 2;
            if (!client.getResourcePackRepository().removePack("file/foom-probe")) throw new AssertionError("missing test pack");
            client.reloadResourcePacks();
        } else if (phase == 3) {
            ItemProbe.checkRestored(client);
            Files.writeString(Path.of("probe-result.txt"), "48 edited head and saddle vertices verified (translation, pivot, cube rotation and face UV rotation); original positions, normals and UVs restored\n"
                    + "Shared head and segment rendered for all forms and eye shapes\n"
                    + "One head leg pair and two segment leg pairs overlap their respective bellies\n"
                    + "All three turret muzzles and forward vector match the rendered hierarchy in four poses, including an edited nested barrel\n"
                    + "Isolated Slate guardian: shared anatomy, independent plate, textures, alpha passes, tint and emissive layers; normals and winding verified\n"
                    + "Isolated clips: jaw loop and smooth state transition, articulated tail and one-shot turret mechanism; bindings restored after reload\n"
                    + "3D item: seven display contexts and shared equipment geometry, edited in place and reloaded; flat item restored\n"
                    + "Client-only turret resource edit refreshed the item renderer; packaged muzzle data stayed fixed\n");
            phase = 4;
            client.stop();
        }
    }

    private static void checkEtherCluster(Minecraft client) {
        var state = CrystalRegistry.ETHER_CLUSTER.get().defaultBlockState();
        var model = client.getBlockRenderer().getBlockModel(state);
        var faces = model.getQuads(state, null, RandomSource.create(0));
        var materials = new HashMap<String, Integer>();
        String prefix = "foom:block/ether_crystal_cluster/";
        for (var face : faces) {
            String sprite = face.getSprite().contents().name().toString();
            if (!sprite.startsWith(prefix)) throw new AssertionError("Unexpected cluster sprite " + sprite);
            materials.merge(sprite.substring(prefix.length()), 1, Integer::sum);
            int light = face.getVertices()[6];
            if (light != (sprite.endsWith("_emissive") ? LightTexture.FULL_BRIGHT : 0)) {
                throw new AssertionError("Wrong baked light for " + sprite + ": " + light);
            }
        }
        if (!materials.equals(java.util.Map.of("crystal_base",112, "crystal_emissive",112,
                "rock_base",138, "rock_emissive",138))) throw new AssertionError("Cluster OBJ face counts: " + materials);
        System.out.println("FOOM ether cluster: 250 baked faces and 250 emissive overlays with four textures");
    }
}

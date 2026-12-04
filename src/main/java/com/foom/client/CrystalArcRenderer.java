package com.foom.client;

import com.foom.Foom;
import com.foom.crystal.CrystalArcPath;
import com.foom.crystal.CrystalBeaconBlock;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

@EventBusSubscriber(modid = Foom.MOD_ID, value = Dist.CLIENT)
public final class CrystalArcRenderer {
    private static final int MAX_NEIGHBORS = 3;
    private static final double MAX_RENDER_DISTANCE = 192;
    private static final int CROSS_SECTION_SIDES = 6;
    private static final double SHELL_RADIUS = 0.215;
    private static final double CORE_RADIUS = 0.0525;
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final Vec3 EAST = new Vec3(1, 0, 0);
    private static final RenderType ARC_LAYER = RenderType.create("foom_crystal_arcs",
            DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.TRIANGLES, 32768,
            RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.POSITION_COLOR_SHADER)
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setCullState(RenderStateShard.NO_CULL)
                    .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .createCompositeState(false));
    private static final Map<ResourceLocation, Network> NETWORKS = new HashMap<>();

    private CrystalArcRenderer() {}

    public static void receive(ResourceLocation dimension, List<BlockPos> stations) {
        List<BlockPos> nodes = stations.stream().map(BlockPos::immutable).distinct().toList();
        Network previous = NETWORKS.get(dimension);
        if (previous == null || !previous.stations.equals(nodes)) NETWORKS.put(dimension, buildNetwork(nodes));
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        NETWORKS.clear();
    }

    public static boolean hasConnections(ResourceLocation dimension, BlockPos station) {
        Network network = NETWORKS.get(dimension);
        return network != null && network.connected.contains(station.asLong());
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        Network network = NETWORKS.get(level.dimension().location());
        if (network == null || network.arcs.isEmpty()) return;

        Vec3 camera = event.getCamera().getPosition();
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        double time = level.getGameTime() + partialTick;
        float pulse = 0.88F + 0.12F * Mth.sin((float) (time * 0.075));
        PoseStack poses = event.getPoseStack();
        poses.pushPose();
        poses.mulPose(event.getModelViewMatrix());
        VertexConsumer vertices = Minecraft.getInstance().renderBuffers().bufferSource().getBuffer(ARC_LAYER);
        PoseStack.Pose pose = poses.last();

        int shell = pulsedColor(0x4600EAD8, pulse);
        int core = pulsedColor(0xFFE0FFFA, 0.9F + 0.1F * pulse);
        for (Stem stem : network.stems) {
            if (distanceToSqr(stem.bounds, camera) > MAX_RENDER_DISTANCE * MAX_RENDER_DISTANCE
                    || !event.getFrustum().isVisible(stem.bounds)) continue;
            section(vertices, pose, camera, stem.bottom, stem.top, shell, core);
        }
        for (Arc arc : network.arcs) {
            if (distanceToSqr(arc.bounds, camera) > MAX_RENDER_DISTANCE * MAX_RENDER_DISTANCE
                    || !event.getFrustum().isVisible(arc.bounds)) continue;
            int segments = detailFor(arc.path.distance(), distanceToSqr(arc.bounds, camera));
            drawArc(vertices, pose, camera, arc, segments, shell, core);
        }
        for (Arc arc : network.arcs) {
            if (distanceToSqr(arc.energyBounds, camera) > MAX_RENDER_DISTANCE * MAX_RENDER_DISTANCE
                    || !event.getFrustum().isVisible(arc.energyBounds)) continue;
            drawEnergy(vertices, pose, camera, arc.path, time + arc.pulseOffset, pulse);
        }

        poses.popPose();
        Minecraft.getInstance().renderBuffers().bufferSource().endBatch(ARC_LAYER);
    }

    private static Network buildNetwork(List<BlockPos> stations) {
        Set<EdgeKey> unique = new HashSet<>();
        Set<Long> connected = new HashSet<>();
        List<Arc> arcs = new ArrayList<>();
        for (int i = 0; i < stations.size(); i++) {
            BlockPos source = stations.get(i);
            List<BlockPos> nearest = new ArrayList<>(stations.size());
            for (int j = 0; j < stations.size(); j++) {
                if (i != j) nearest.add(stations.get(j));
            }
            nearest.sort(Comparator.comparingDouble(source::distSqr));
            for (int j = 0; j < Math.min(MAX_NEIGHBORS, nearest.size()); j++) {
                BlockPos target = nearest.get(j);
                long firstKey = source.asLong();
                long secondKey = target.asLong();
                EdgeKey key = firstKey <= secondKey
                        ? new EdgeKey(firstKey, secondKey) : new EdgeKey(secondKey, firstKey);
                if (!unique.add(key)) continue;

                Vec3 from = endpoint(source);
                Vec3 to = endpoint(target);
                var path = new CrystalArcPath(from, to);
                Vec3 side = to.subtract(from).cross(UP).normalize();
                if (side.lengthSqr() == 0) side = EAST;
                AABB bounds = path.curveBounds();
                double phase = Math.atan2(UP.cross(side).x, side.x);
                double period = 2 * Math.PI / CROSS_SECTION_SIDES;
                double twist = -2 * phase - Math.rint(-2 * phase / period) * period;
                double pulseOffset = Math.floorMod(key.hashCode(), 180);
                arcs.add(new Arc(path, side, phase, twist, pulseOffset, bounds,
                        bounds.minmax(new AABB(from, to).inflate(1.0))));
                connected.add(firstKey);
                connected.add(secondKey);
            }
        }
        List<Stem> stems = stations.stream().filter(pos -> connected.contains(pos.asLong())).map(pos -> {
            Vec3 from = endpoint(pos);
            Vec3 to = from.add(0, CrystalArcPath.STEM_LENGTH, 0);
            return new Stem(ring(from, UP, EAST, 0), ring(to, UP, EAST, 0), new AABB(from, to).inflate(1.0));
        }).toList();
        return new Network(stations, List.copyOf(arcs), stems, Set.copyOf(connected));
    }

    private static int detailFor(double length, double cameraDistanceSqr) {
        return Mth.clamp((int) Math.ceil(length / (cameraDistanceSqr > 80 * 80 ? 12 : 5)), 20, 128);
    }

    private static Vec3 endpoint(BlockPos station) {
        return new Vec3(station.getX() + 0.5, station.getY() + CrystalBeaconBlock.CRYSTAL_TOP, station.getZ() + 0.5);
    }

    private static void drawArc(VertexConsumer vertices, PoseStack.Pose pose, Vec3 camera, Arc arc,
                                int segments, int shell, int core) {
        Ring previous = curveRing(arc, 0);
        for (int segment = 1; segment <= segments; segment++) {
            double t = (1 - Math.cos(Math.PI * segment / segments)) * 0.5;
            Ring current = curveRing(arc, t);
            section(vertices, pose, camera, previous, current, shell, core);
            previous = current;
        }
    }

    private static void section(VertexConsumer vertices, PoseStack.Pose pose, Vec3 camera, Ring first, Ring second,
                                int shell, int core) {
        for (int side = 0; side < CROSS_SECTION_SIDES; side++) {
            int next = (side + 1) % CROSS_SECTION_SIDES;
            quad(vertices, pose, camera, first.shell, second.shell, side, next, shell);
            quad(vertices, pose, camera, first.core, second.core, side, next, core);
        }
    }

    private static void quad(VertexConsumer vertices, PoseStack.Pose pose, Vec3 camera, Vec3[] first, Vec3[] second,
                             int side, int next, int color) {
        triangle(vertices, pose, camera, first[side], second[side], second[next], color);
        triangle(vertices, pose, camera, first[side], second[next], first[next], color);
    }

    private static Ring curveRing(Arc arc, double t) {
        // Match the shared stem's ring at both junctions, modulo the symmetry of its cross section.
        return ring(arc.path.curve(t), arc.path.tangent(t), arc.side, arc.phase + t * arc.twist);
    }

    private static Ring ring(Vec3 center, Vec3 tangent, Vec3 axis, double phase) {
        Vec3 normal = tangent.cross(axis).normalize();
        if (normal.lengthSqr() == 0) normal = UP.cross(axis);
        Vec3[] shell = new Vec3[CROSS_SECTION_SIDES];
        Vec3[] core = new Vec3[CROSS_SECTION_SIDES];
        for (int side = 0; side < CROSS_SECTION_SIDES; side++) {
            double angle = phase + 2 * Math.PI * side / CROSS_SECTION_SIDES;
            Vec3 offset = axis.scale(Math.cos(angle)).add(normal.scale(Math.sin(angle)));
            shell[side] = center.add(offset.x * SHELL_RADIUS, offset.y * SHELL_RADIUS, offset.z * SHELL_RADIUS);
            core[side] = center.add(offset.x * CORE_RADIUS, offset.y * CORE_RADIUS, offset.z * CORE_RADIUS);
        }
        return new Ring(shell, core);
    }

    private static void drawEnergy(VertexConsumer vertices, PoseStack.Pose pose, Vec3 camera, CrystalArcPath path,
                                   double time, float pulse) {
        for (int blob = 0; blob < 3; blob++) {
            double t = Mth.frac(time / 180.0 + blob / 3.0);
            Vec3 center = path.point(t);
            float fade = (float) Math.min(1, Math.min(t, 1 - t) * 16);
            drawOctahedron(vertices, pose, camera, center, 0.115 + pulse * 0.025, pulsedColor(0xF5C8FFF8, fade));
        }
    }

    private static void drawOctahedron(VertexConsumer vertices, PoseStack.Pose pose, Vec3 camera, Vec3 center,
                                       double radius, int color) {
        Vec3 top = center.add(0, radius, 0);
        Vec3 bottom = center.add(0, -radius, 0);
        Vec3[] ring = {
                center.add(radius, 0, 0), center.add(0, 0, radius),
                center.add(-radius, 0, 0), center.add(0, 0, -radius)
        };
        for (int i = 0; i < ring.length; i++) {
            Vec3 current = ring[i];
            Vec3 next = ring[(i + 1) % ring.length];
            triangle(vertices, pose, camera, top, current, next, color);
            triangle(vertices, pose, camera, bottom, next, current, color);
        }
    }

    private static void triangle(VertexConsumer vertices, PoseStack.Pose pose, Vec3 camera,
                                 Vec3 first, Vec3 second, Vec3 third, int color) {
        vertex(vertices, pose, camera, first, color);
        vertex(vertices, pose, camera, second, color);
        vertex(vertices, pose, camera, third, color);
    }

    private static void vertex(VertexConsumer vertices, PoseStack.Pose pose, Vec3 camera, Vec3 point, int color) {
        vertices.addVertex(pose, (float) (point.x - camera.x), (float) (point.y - camera.y),
                (float) (point.z - camera.z)).setColor(color);
    }

    private static int pulsedColor(int color, float pulse) {
        int alpha = color >>> 24;
        int red = color >> 16 & 0xFF;
        int green = color >> 8 & 0xFF;
        int blue = color & 0xFF;
        int bright = Mth.clamp((int) (pulse * 255), 0, 255);
        return (alpha * bright / 255) << 24 | (red * bright / 255) << 16
                | (green * bright / 255) << 8 | blue * bright / 255;
    }

    private static double distanceToSqr(AABB bounds, Vec3 point) {
        double dx = Math.max(Math.max(bounds.minX - point.x, 0), point.x - bounds.maxX);
        double dy = Math.max(Math.max(bounds.minY - point.y, 0), point.y - bounds.maxY);
        double dz = Math.max(Math.max(bounds.minZ - point.z, 0), point.z - bounds.maxZ);
        return dx * dx + dy * dy + dz * dz;
    }

    private record EdgeKey(long first, long second) {}
    private record Ring(Vec3[] shell, Vec3[] core) {}
    private record Stem(Ring bottom, Ring top, AABB bounds) {}
    private record Arc(CrystalArcPath path, Vec3 side, double phase, double twist, double pulseOffset,
                       AABB bounds, AABB energyBounds) {}
    private record Network(List<BlockPos> stations, List<Arc> arcs, List<Stem> stems, Set<Long> connected) {}
}

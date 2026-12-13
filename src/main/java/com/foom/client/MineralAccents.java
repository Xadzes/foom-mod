package com.foom.client;

import com.foom.Foom;
import com.foom.crystal.CrystalClusterEffects;
import com.foom.crystal.CrystalRegistry;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** Short client-only accents seeded by vanilla display ticks. Never searches for blocks. */
@EventBusSubscriber(modid = Foom.MOD_ID, value = Dist.CLIENT)
public final class MineralAccents {
    private record Accent(BlockPos pos, long start, boolean bolt) {}
    private static final List<Accent> ACTIVE = new ArrayList<>(8);
    private static WeakReference<Level> current = new WeakReference<>(null);

    static void offer(Level level, BlockPos pos, CrystalClusterEffects effect) {
        if (effect != CrystalClusterEffects.LIGHTNING && effect != CrystalClusterEffects.ETHER) return;
        if (current.get() != level) {
            ACTIVE.clear();
            current = new WeakReference<>(level);
        }
        if (ACTIVE.size() >= 8) return;
        for (var accent : ACTIVE) if (accent.pos.equals(pos)) return;
        ACTIVE.add(new Accent(pos.immutable(), level.getGameTime(), effect == CrystalClusterEffects.LIGHTNING));
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (ACTIVE.isEmpty() || event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
        var client = Minecraft.getInstance();
        var level = client.level;
        if (level == null || level != current.get()) {
            ACTIVE.clear();
            return;
        }
        var camera = event.getCamera().getPosition();
        var poses = event.getPoseStack();
        var buffers = client.renderBuffers().bufferSource();
        var layer = RenderType.lightning();
        poses.pushPose();
        poses.mulPose(event.getModelViewMatrix());
        double now = level.getGameTime() + event.getPartialTick().getGameTimeDeltaPartialTick(false);
        for (var it = ACTIVE.iterator(); it.hasNext();) {
            var accent = it.next();
            double age = now - accent.start;
            var pos = accent.pos;
            if (age < 0 || age > (accent.bolt ? 4 : 72) || !level.hasChunkAt(pos)
                    || !level.getBlockState(pos).is(accent.bolt ? CrystalRegistry.LIGHTNING_CLUSTER.get()
                    : CrystalRegistry.ETHER_CLUSTER.get())) {
                it.remove();
                continue;
            }
            var origin = Vec3.atLowerCornerOf(pos).subtract(camera);
            if (origin.lengthSqr() > 144) continue;
            var out = buffers.getBuffer(layer);
            if (accent.bolt) {
                var a = origin.add(.075, .82, .5);
                var b = origin.add(.28, .96, .48);
                var c = origin.add(.41, .87 + .04 * Math.sin(age * 4), .52);
                var d = origin.add(.68, .97, .5);
                line(out, poses.last(), a, b);
                line(out, poses.last(), b, c);
                line(out, poses.last(), c, d);
            } else {
                double phase = pos.asLong() % 17 + age * .04;
                var center = origin.add(.5 + .37 * Math.cos(phase), .66 + .11 * Math.sin(age * .09),
                        .5 + .37 * Math.sin(phase));
                double r = .044 * Math.sin(age * Math.PI / 72);
                for (int i = 0; i < 4; i++) {
                    var p = center.add(r * Math.cos(i * Math.PI / 2), 0, r * Math.sin(i * Math.PI / 2));
                    var q = center.add(r * Math.cos((i+1) * Math.PI / 2), 0, r * Math.sin((i+1) * Math.PI / 2));
                    quad(out, poses.last(), center.add(0, r*1.6, 0), p, center.add(0, -r*1.6, 0), q,
                            i % 2 == 0 ? 0xb9c481ff : 0xbc71f4fc);
                }
            }
        }
        poses.popPose();
        buffers.endBatch(layer);
    }

    private static void line(VertexConsumer out, PoseStack.Pose pose, Vec3 a, Vec3 b) {
        var offset = b.subtract(a).cross(a).normalize().scale(.009);
        quad(out, pose, a.add(offset), b.add(offset), b.subtract(offset), a.subtract(offset), 0xe6a8ffff);
    }

    private static void quad(VertexConsumer out, PoseStack.Pose pose, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int color) {
        vertex(out, pose, a, color);
        vertex(out, pose, b, color);
        vertex(out, pose, c, color);
        vertex(out, pose, d, color);
    }

    private static void vertex(VertexConsumer out, PoseStack.Pose pose, Vec3 p, int color) {
        out.addVertex(pose, (float)p.x, (float)p.y, (float)p.z).setColor(color);
    }

    private MineralAccents() {}
}

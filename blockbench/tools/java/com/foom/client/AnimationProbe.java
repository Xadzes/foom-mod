package com.foom.client;

import com.foom.entity.BoneGuardianFoom;
import com.foom.model.TurretRig;
import com.mojang.blaze3d.vertex.PoseStack;
import java.lang.management.ManagementFactory;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

final class AnimationProbe {
    private AnimationProbe() {}

    static void check(Object renderer, boolean enabled) throws ReflectiveOperationException {
        var body = (VisualClips[]) Capture.field(renderer, "bodyClips");
        var guardian = (VisualClips) Capture.field(renderer, "guardianClips");
        if (!enabled) {
            if (body.length != 0 || guardian != null) throw new AssertionError("Clips survived removal of the resource pack");
            return;
        }
        if (body.length != 1 || guardian == null) throw new AssertionError("Renderer did not load clip state definitions");
        var head = ((LandGeometry) Capture.field(renderer, "land")).head();
        jaw(body[0], head);
        tail(guardian, (BoneGuardianModel) Capture.field(renderer, "guardianModel"));
        turret();
    }

    private static void jaw(VisualClips clips, ModelPart head) {
        var player = clips.playback();
        var jaw = head.getChild("left_jaw");
        var socket = head.getChild("ROUND").getChild("left").getChild("socket");
        player.advance(VisualClips.State.IDLE, 0);
        player.advance(VisualClips.State.IDLE, 0.25);
        int jawTrack = player.offset(jaw) + 3;
        close(player.values()[jawTrack], Math.PI / 12, "linear jaw angle");
        float previousAngle = jaw.xRot;
        jaw.xRot += 0.1F;
        var saved = VisualPose.current();
        VisualPose.push(player);
        var pose = new PoseStack();
        try {
            jaw.translateAndRotate(pose);
            var expected = new Matrix4f().translate(jaw.x / 16, jaw.y / 16, jaw.z / 16)
                    .rotateZYX(jaw.zRot, jaw.yRot, jaw.xRot + (float) Math.PI / 12)
                    .scale(jaw.xScale, jaw.yScale, jaw.zScale);
            if (!pose.last().pose().equals(expected, 1e-5F)) throw new AssertionError("Jaw pivot or procedural overlay differs");
            close(jaw.xRot, previousAngle + 0.1F, "unmodified procedural part");
            socket.translateAndRotate(pose);
            close(pose.last().pose().determinant3x3() / expected.determinant3x3(), 1.2 * 0.8 * 1.1
                    * socket.xScale * socket.yScale * socket.zScale, "nested eye scale");
        } finally {
            VisualPose.restore(saved);
            jaw.xRot = previousAngle;
        }
        player.advance(VisualClips.State.IDLE, 2.25);
        close(player.values()[jawTrack], Math.PI / 12, "loop restart");
        player.advance(VisualClips.State.MOVING, 2.25);
        close(player.values()[jawTrack], Math.PI / 12, "no jump entering a new state");
        player.advance(VisualClips.State.MOVING, 2.45);
        close(player.values()[jawTrack], -Math.PI / 24, "crossfade midpoint");
        player.advance(VisualClips.State.MOVING, 2.65);
        close(player.values()[jawTrack], -Math.PI / 6, "held pose");
        performance(clips, jaw);
    }

    private static void tail(VisualClips clips, BoneGuardianModel model) {
        var player = clips.playback();
        player.advance(VisualClips.State.IDLE, 0);
        player.advance(VisualClips.State.IDLE, 0.25);
        var motion = new BoneGuardianModel.Motion(12, 0, 0, false, false, 0, 0, 0);
        var charged = new BoneGuardianModel.Motion(12, 0, 0, true, false, 0, 0, 0);
        var rest = renderTail(model, motion);
        var restCharged = renderTail(model, charged);
        var saved = VisualPose.current();
        VisualPose.push(player);
        try {
            var moving = renderTail(model, motion);
            int last = moving.size() - 1;
            if (moving.size() != rest.size() || !java.util.Arrays.equals(moving.getFirst(), rest.getFirst())
                    || position(moving.get(last)).distanceTo(position(rest.get(last))) < 0.05) {
                throw new AssertionError("Tail clip did not reach the unkeyed end of the procedural chain");
            }
            var safe = renderTail(model, charged);
            if (safe.size() != restCharged.size()) throw new AssertionError("Charged tail lost geometry");
            for (int i = 0; i < safe.size(); i++) {
                if (!java.util.Arrays.equals(safe.get(i), restCharged.get(i))) throw new AssertionError("Clip moved the charged stinger");
            }
        } finally {
            VisualPose.restore(saved);
        }
    }

    private static List<float[]> renderTail(BoneGuardianModel model, BoneGuardianModel.Motion motion) {
        return ClientProbe.draw(buffer -> model.segment(new PoseStack(), buffer, 0, 0, false, false,
                BoneGuardianFoom.Coat.ASH, motion));
    }

    private static Vec3 position(float[] v) { return new Vec3(v[0], v[1], v[2]); }

    private static void turret() {
        var resources = Minecraft.getInstance().getResourceManager();
        var turret = TurretGeometry.load(resources, com.foom.equipment.TurretWeapon.CRYSTAL);
        var root = turret.root();
        var clips = VisualClips.load(resources, "turret", root, 1, TurretModel::visualGroup);
        if (clips == null) throw new AssertionError("Installed equipment did not load a clip");
        var player = clips.playback();
        var head = TurretModel.aim(root, 37, 19);
        var indicators = head.getChild("indicators");
        int track = player.offset(indicators);
        player.advance(VisualClips.State.IDLE, 0);
        player.advance(VisualClips.State.FIRING, 1);
        player.advance(VisualClips.State.FIRING, 1.025);
        close(player.values()[track], 0, "step starts stationary");
        player.advance(VisualClips.State.FIRING, 1.075);
        close(player.values()[track], 2, "step and double speed");
        var saved = VisualPose.current();
        VisualPose.push(player);
        try {
            var pose = new PoseStack();
            root.translateAndRotate(pose);
            root.getChild("rotating_base").translateAndRotate(pose);
            head.translateAndRotate(pose);
            pose.pushPose();
            var barrel = head.getChild("barrel_center");
            barrel.translateAndRotate(pose);
            barrel.getChild("muzzle_center").translateAndRotate(pose);
            Vec3 actual = TurretRig.point(pose.last().pose(), Vec3.ZERO);
            close(actual.distanceTo(turret.rig().shotPose(new Matrix4f(),37,19).muzzles().get(2)), 0, "protected muzzle");
            pose.popPose();
            var expected = new Matrix4f(pose.last().pose()).translate((indicators.x + 2) / 16, indicators.y / 16, indicators.z / 16);
            indicators.translateAndRotate(pose);
            if (!pose.last().pose().equals(expected, 1e-5F)) throw new AssertionError("Equipment mechanism did not move with its head");
        } finally {
            VisualPose.restore(saved);
        }
        player.advance(VisualClips.State.FIRING, 1.26);
        close(player.values()[track], 0, "completed one-shot returns to base");
        player.advance(VisualClips.State.FIRING, 2.075);
        close(player.values()[track], 0, "one-shot does not restart while firing");
        player.advance(VisualClips.State.COOLDOWN, 3);
        player.advance(VisualClips.State.FIRING, 4);
        player.advance(VisualClips.State.FIRING, 4.075);
        close(player.values()[track], 2, "one-shot restarts after entering firing again");
        if (TurretModel.visualGroup("rotating_base/head") || TurretModel.visualGroup("rotating_base/head/barrel_right")) {
            throw new AssertionError("Aiming or muzzle parent was exposed to visual clips");
        }
    }

    private static void performance(VisualClips clips, ModelPart target) {
        var player = clips.playback();
        var poses = new PoseStack();
        var bean = ManagementFactory.getThreadMXBean();
        var allocation = bean instanceof com.sun.management.ThreadMXBean extended && extended.isThreadAllocatedMemoryEnabled()
                ? extended : null;
        long thread = Thread.currentThread().threadId();
        var saved = VisualPose.current();
        VisualPose.push(player);
        try {
            sampleMany(player, target, poses, 40_000);
            long before = allocation == null ? 0 : allocation.getThreadAllocatedBytes(thread);
            long start = System.nanoTime();
            float checksum = sampleMany(player, target, poses, 100_000);
            long nanos = System.nanoTime() - start;
            long bytes = allocation == null ? -1 : allocation.getThreadAllocatedBytes(thread) - before;
            if (!Float.isFinite(checksum)) throw new AssertionError("Non-finite playback in measurement");
            System.out.println("FOOM animation probe: 100000 samples and part transforms in " + nanos / 1e6
                    + " ms; allocated bytes=" + bytes);
        } finally {
            VisualPose.restore(saved);
        }
    }

    private static float sampleMany(VisualClips.Playback player, ModelPart target, PoseStack poses, int count) {
        float checksum = 0;
        for (int i = 0; i < count; i++) {
            player.advance(VisualClips.State.IDLE, i / 1000.0);
            poses.setIdentity();
            target.translateAndRotate(poses);
            checksum += poses.last().pose().m11();
        }
        return checksum;
    }

    private static void close(double actual, double expected, String context) {
        if (Math.abs(actual - expected) > 1e-5) throw new AssertionError(context + ": " + actual + " != " + expected);
    }
}

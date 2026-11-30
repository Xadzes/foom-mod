package com.foom.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Quaternionf;

/** Per-render scope. The render thread never writes clip deltas back into shared ModelParts. */
public final class VisualPose {
    private static final ThreadLocal<Context> CONTEXT = ThreadLocal.withInitial(Context::new);
    private static final class Context {
        final Quaternionf rotation = new Quaternionf();
        VisualClips.Playback active;
    }

    private VisualPose() {}

    static VisualClips.Playback current() { return CONTEXT.get().active; }
    static void restore(VisualClips.Playback previous) {
        var context = CONTEXT.get();
        var player = context.active;
        while (player != null && player != previous) {
            var parent = player.previous;
            player.previous = null;
            player = parent;
        }
        context.active = previous;
    }

    static void suspend() { CONTEXT.get().active = null; }

    static void push(VisualClips.Playback playback) {
        var context = CONTEXT.get();
        for (var active = context.active; active != null; active = active.previous) {
            if (active == playback) return;
        }
        playback.previous = context.active;
        context.active = playback;
    }

    public static boolean apply(ModelPart part, PoseStack pose) {
        Context context = CONTEXT.get();
        for (var player = context.active; player != null; player = player.previous) {
            Integer index = player.offset(part);
            if (index == null) continue;
            int start = index;
            float[] v = player.values();
            pose.translate((part.x + v[start]) / 16, (part.y + v[start + 1]) / 16, (part.z + v[start + 2]) / 16);
            context.rotation.rotationZYX(part.zRot + v[start + 5], part.yRot + v[start + 4], part.xRot + v[start + 3]);
            pose.mulPose(context.rotation);
            pose.scale(part.xScale * (1 + v[start + 6]), part.yScale * (1 + v[start + 7]), part.zScale * (1 + v[start + 8]));
            return true;
        }
        return false;
    }

    static boolean targets(ModelPart part) {
        for (var player = current(); player != null; player = player.previous) {
            Integer offset = player.offset(part);
            if (offset != null) {
                float[] values = player.values();
                for (int i = offset; i < offset + 9; i++) if (values[i] != 0) return true;
                return false;
            }
        }
        return false;
    }
}

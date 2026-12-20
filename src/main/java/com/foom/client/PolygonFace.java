package com.foom.client;

import com.foom.entity.Caterpillar;
import com.foom.entity.CaterpillarAbility;
import com.foom.entity.CaterpillarEyeShape;
import com.foom.entity.CaterpillarMood;
import com.foom.entity.CaterpillarMotion;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

/** Mouth and lid geometry prepared once using the authored skull and eye surfaces. */
final class PolygonFace {
    private static final int STEPS = 24;
    // Painted cheek texel in the V2 head atlas.
    private static final float SKIN_U = 182.5F / 256;
    private static final float SKIN_V = 92.5F / 256;
    private static final float[][] EMPTY = new float[0][];
    private final Map<float[][], float[][][]> lids = new IdentityHashMap<>();
    private final Map<float[][], float[][][]> eyeDetails = new IdentityHashMap<>();

    private final boolean innate;

    PolygonFace(PolygonModel head, boolean innate) {
        this.innate = innate;
        var bounds = new java.util.HashMap<String, EyeBounds>();
        var pupils = new java.util.HashMap<String, Float>();
        head.forEachAnimatedBatch((name, part, vertices) -> {
            if (name.startsWith("pupil_")) pupils.put(part, EyeBounds.of(vertices).center.y);
            if (part.startsWith("lid_")) {
                var eye = EyeBounds.of(vertices);
                bounds.put(part.substring(4), eye);
                lids.put(vertices, eyeFrames(vertices, eye, true));
            }
        });
        head.forEachAnimatedBatch((name, part, vertices) -> {
            if (part.startsWith("detail_")) {
                var eye = bounds.get(part.substring(7));
                if (eye == null) throw new IllegalArgumentException("Eye detail has no eyelid: " + part);
                float[][] aligned = vertices;
                // Centre both layers in the open eye before clipping. Keep the
                // highlight attached to the pupil and the authored surface depth.
                Float pupil = pupils.get(part);
                if (pupil != null && (name.startsWith("iris_") || name.startsWith("pupil_") || name.startsWith("glint_"))) {
                    float dy = eye.center.y - (name.startsWith("iris_") ? EyeBounds.of(vertices).center.y : pupil);
                    aligned = new float[vertices.length][];
                    for (int i=0; i<vertices.length; i++) {
                        aligned[i] = vertices[i].clone();
                        aligned[i][1] += dy;
                    }
                }
                eyeDetails.put(vertices, eyeFrames(aligned, eye, false));
            }
        });
    }

    PolygonModel.Motion sample(Caterpillar mount, float partialTick, float look, CaterpillarMotion motion,
                               PolygonModel.Motion antennae) {
        float age = mount.tickCount + partialTick;
        // Offset individuals so idle blinks do not happen in unison.
        float blinkAge = (age + Math.floorMod(mount.getId(), 31)) % 83;
        float blink = 1 - Mth.clamp(Math.abs(blinkAge - 3) / 3, 0, 1);
        float flinch = Mth.clamp((mount.hurtTime - partialTick - 5) / 4, 0, 1);
        var genome = mount.genome();
        return pose(mount.getEyeShape(), mount.mood(), blink, flinch, look, Mth.sin(age * 0.51F), motion, antennae,
                genome.supports(CaterpillarAbility.BOMBARDIER) || genome.supports(CaterpillarAbility.DIGGING_JAWS));
    }

    PolygonModel.Motion pose(CaterpillarEyeShape shape, CaterpillarMood mood, float blink, float flinch, float look,
                             float breathing, CaterpillarMotion motion, PolygonModel.Motion antennae) {
        return pose(shape, mood, blink, flinch, look, breathing, motion, antennae, false);
    }

    PolygonModel.Motion pose(CaterpillarEyeShape shape, CaterpillarMood mood, float blink, float flinch, float look,
                             float breathing, CaterpillarMotion motion, PolygonModel.Motion antennae, boolean replacement) {
        float expression = switch (mood) {
            case DROWSY -> 0.59F;
            case DEFENSIVE -> 0.29F;
            case CONTENT -> 0.10F + motion.petting() * 0.16F;
            case FRIGHTENED, NEUTRAL -> 0;
        };
        float closing = Math.max(motion.gesturePose().blink(),Math.max(motion.rest(), Math.max(blink, flinch * 0.86F)));
        float mouth = switch (mood) {
            case DEFENSIVE -> 0.50F;
            case FRIGHTENED -> 0.32F;
            case CONTENT -> -0.15F - motion.petting() * 0.24F;
            case DROWSY, NEUTRAL -> 0;
        };
        mouth += motion.pant() * (0.50F + breathing * 0.42F) - flinch * 0.28F;
        float jawAngle = Mth.clamp(mouth, -1, 1) * 0.18F + motion.gesturePose().jaw();
        return new PolygonModel.Motion() {
            @Override
            public boolean apply(String channel, PoseStack poses) {
                if (channel.equals("jaw")) {
                    if (replacement && !innate) return false;
                    poses.mulPose(Axis.XP.rotation(jawAngle));
                    return true;
                }
                if (channel.equals("mouth_inner")) return !replacement;
                if (!channel.equals("eye_left") && !channel.equals("eye_right")) return antennae.apply(channel, poses);
                boolean left = channel.equals("eye_left");
                float yaw = Mth.PI * (left ? 0.25F : -0.25F);
                float gaze = Mth.clamp(look, -1, 1) * 0.09F * (1 - closing);
                if (gaze != 0) poses.mulPose(Axis.YP.rotation(gaze));
                float width = switch (shape) {
                    case ROUND, NARROW -> 1;
                    case OVAL -> 0.90F;
                    case HOODED -> 0.98F;
                    case ASYMMETRIC -> left ? 0.98F : 0.85F;
                };
                float eyeWidth = Mth.lerp(closing, width, 1);
                if (eyeWidth != 1) {
                    poses.mulPose(Axis.YP.rotation(yaw));
                    poses.scale(eyeWidth, 1, 1);
                    poses.mulPose(Axis.YP.rotation(-yaw));
                }
                return true;
            }

            @Override
            public float[][] deform(String channel, float[][] vertices) {
                var frames = eyeDetails.get(vertices);
                return frames == null ? vertices : frames[eyeFrame(channel)];
            }

            @Override
            public float[][] cover(String channel, float[][] vertices) {
                var frames = lids.get(vertices);
                return frames == null ? null : frames[eyeFrame(channel)];
            }

            private int eyeFrame(String channel) {
                float inherited = switch (shape) {
                    case ROUND, OVAL -> 0;
                    case NARROW -> 0.45F;
                    case HOODED -> 0.26F;
                    case ASYMMETRIC -> channel.endsWith("_left") ? 0.34F : 0.09F;
                };
                float openPose = 1 - (1 - Math.max(expression,motion.gesturePose().brow())) * (1 - inherited);
                return Math.round(Mth.lerp(closing, openPose, 1) * STEPS);
            }
        };
    }

    private record EyeBounds(Vector3f min, Vector3f max, Vector3f center) {
        static EyeBounds of(float[][] vertices) {
            var min = new Vector3f(Float.MAX_VALUE);
            var max = new Vector3f(-Float.MAX_VALUE);
            for (float[] vertex : vertices) {
                var point = position(vertex);
                min.min(point);
                max.max(point);
            }
            return new EyeBounds(min, max, new Vector3f(min).add(max).mul(0.5F));
        }
    }

    private static float[][][] eyeFrames(float[][] source, EyeBounds eye, boolean lid) {
        float[][][] frames = new float[STEPS + 1][][];
        frames[0] = lid ? null : source;
        frames[STEPS] = lid ? clip(source, eye.min.y, eye.center, true) : EMPTY;
        for (int step = 1; step < STEPS; step++) {
            float height = Mth.lerp(step / (float) STEPS, eye.max.y, eye.min.y);
            frames[step] = clip(source, height, eye.center, lid);
        }
        return frames;
    }

    private static float[][] clip(float[][] source, float height, Vector3f center, boolean lid) {
        var result = new ArrayList<float[]>();
        for (int i = 0; i < source.length; i += 4) {
            var polygon = new ArrayList<float[]>(4);
            for (int corner = 0; corner < 3; corner++) {
                float[] a = source[i + corner];
                float[] b = source[i + (corner + 1) % 3];
                if (lid ? a[1] >= height : a[1] <= height) polygon.add(lid ? lidVertex(a, center) : a);
                if ((a[1] < height && b[1] > height) || (a[1] > height && b[1] < height)) {
                    float t = (height - a[1]) / (b[1] - a[1]);
                    float[] cut = new float[8];
                    for (int axis = 0; axis < cut.length; axis++) cut[axis] = Mth.lerp(t, a[axis], b[axis]);
                    polygon.add(lid ? lidVertex(cut, center) : cut);
                }
            }
            for (int j = 1; j + 1 < polygon.size(); j++) {
                var a = polygon.getFirst();
                var b = polygon.get(j);
                var c = polygon.get(j + 1);
                if (position(b).sub(position(a)).cross(position(c).sub(position(a))).lengthSquared() < 1E-16F) continue;
                result.add(a);
                result.add(b);
                result.add(c);
                result.add(c);
            }
        }
        return result.toArray(float[][]::new);
    }

    private static float[] lidVertex(float[] vertex, Vector3f center) {
        var point = position(vertex).sub(center).mul(1.035F).add(center);
        var normal = new Vector3f(vertex[5], vertex[6], vertex[7]).normalize();
        return new float[]{point.x, point.y, point.z, SKIN_U, SKIN_V, normal.x, normal.y, normal.z};
    }

    private static Vector3f position(float[] vertex) {
        return new Vector3f(vertex[0], vertex[1], vertex[2]);
    }
}

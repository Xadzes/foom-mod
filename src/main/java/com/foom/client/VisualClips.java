package com.foom.client;

import com.foom.Foom;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Predicate;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

/** Compiled client-only clips, reusable across all entities sharing a model. */
final class VisualClips {
    enum State {
        IDLE, MOVING, SPRINTING, SWIMMING, AIRBORNE, SLEEPING, HURT, DYING,
        ATTACKING, TRACKING, CHARGING, FIRING, COOLDOWN, NO_ENERGY, STANDBY, DISABLED
    }

    private enum Loop { ONCE, HOLD, LOOP }
    private enum Curve { LINEAR, STEP, CATMULLROM }
    private record Key(float time, float[] value, Curve curve) {}

    private record Track(int offset, boolean scale, Key[] keys) {
        void sample(float time, boolean loop, float[] dest) {
            int low = 0, high = keys.length - 1;
            while (low < high) {
                int middle = (low + high + 1) >>> 1;
                if (keys[middle].time <= time) low = middle;
                else high = middle - 1;
            }
            Key a = keys[low];
            if (time <= a.time || low == keys.length - 1 || a.curve == Curve.STEP) {
                System.arraycopy(a.value, 0, dest, offset, 3);
                return;
            }
            Key b = keys[low + 1];
            float t = (time - a.time) / (b.time - a.time);
            if (a.curve == Curve.CATMULLROM || b.curve == Curve.CATMULLROM) {
                Key before = low > 0 ? keys[low - 1] : loop && keys.length > 2 ? keys[keys.length - 2] : a;
                Key after = low + 2 < keys.length ? keys[low + 2] : loop && keys.length > 2 ? keys[1] : b;
                for (int axis = 0; axis < 3; axis++) {
                    float value = Mth.catmullrom(t, before.value[axis], a.value[axis], b.value[axis], after.value[axis]);
                    dest[offset + axis] = scale ? Math.max(-0.99999F, value) : value;
                }
                return;
            }
            for (int axis = 0; axis < 3; axis++) dest[offset + axis] = Mth.lerp(t, a.value[axis], b.value[axis]);
        }
    }

    private record Clip(float length, Loop loop, Track[] tracks) {
        void sample(float time, float[] dest) {
            if (loop == Loop.ONCE && time > length) return;
            float local = loop == Loop.LOOP ? time % length : Math.min(time, length);
            for (Track track : tracks) track.sample(local, loop == Loop.LOOP, dest);
        }
    }

    private record Binding(Clip clip, float speed, float blend) {}
    private final IdentityHashMap<ModelPart, Integer> targets = new IdentityHashMap<>();
    private final Binding[] states = new Binding[State.values().length];
    private final Map<Entity, Playback[]> instances = new WeakHashMap<>();
    private final int slots;

    private VisualClips(int slots) {
        this.slots = slots;
    }

    static VisualClips load(ResourceManager resources, String id, ModelPart root) {
        return load(resources, id, root, 1, path -> true);
    }

    static VisualClips load(ResourceManager resources, String id, ModelPart root, int slots, Predicate<String> allowed) {
        var definition = ResourceLocation.fromNamespaceAndPath(Foom.MOD_ID, "anatomy/animation_states/" + id + ".json");
        if (resources.getResource(definition).isEmpty()) return null;
        var spec = StudioVisuals.read(resources, definition);
        var data = StudioVisuals.read(resources, ResourceLocation.parse(spec.get("clips").getAsString()));
        return read(definition.toString(), spec, data, root, slots, allowed);
    }

    static VisualClips read(String context, JsonObject spec, JsonObject data, ModelPart root, int slots,
                            Predicate<String> allowed) {
        if (!data.has("format") || !"foom:visual_clips/1".equals(data.get("format").getAsString())) {
            throw new IllegalArgumentException(context + ": unknown visual clip format");
        }
        VisualClips result = new VisualClips(slots);
        Map<String, Clip> clips = new HashMap<>();
        for (var element : data.getAsJsonArray("clips")) {
            JsonObject clip = element.getAsJsonObject();
            String name = clip.get("name").getAsString();
            float length = clip.get("length").getAsFloat();
            if (!Float.isFinite(length) || length <= 0) throw new IllegalArgumentException(context + ": invalid length for " + name);
            Loop loop = Loop.valueOf(clip.get("loop").getAsString().toUpperCase(Locale.ROOT));
            List<Track> tracks = new ArrayList<>();
            var occupied = new java.util.HashSet<Integer>();
            for (var entry : clip.getAsJsonArray("tracks")) {
                var track = entry.getAsJsonObject();
                String path = track.get("target").getAsString();
                if (!allowed.test(path)) throw new IllegalArgumentException(context + ": protected attachment " + path);
                ModelPart part = root;
                for (String group : path.split("/", -1)) {
                    if (!part.hasChild(group)) throw new IllegalArgumentException(context + ": unknown group " + path);
                    part = part.getChild(group);
                }
                int channel = switch (track.get("channel").getAsString()) {
                    case "position" -> 0;
                    case "rotation" -> 3;
                    case "scale" -> 6;
                    default -> throw new IllegalArgumentException(context + ": unknown channel on " + path);
                };
                int offset = result.targets.computeIfAbsent(part, ignored -> result.targets.size() * 9) + channel;
                if (!occupied.add(offset)) throw new IllegalArgumentException(context + ": repeated channel on " + path);
                List<Key> keys = new ArrayList<>();
                float last = -1;
                for (var keyElement : track.getAsJsonArray("keys")) {
                    var key = keyElement.getAsJsonObject();
                    float time = key.get("time").getAsFloat();
                    var xyz = key.getAsJsonArray("value");
                    if (!(time >= 0 && time <= length && time > last) || xyz.size() != 3) {
                        throw new IllegalArgumentException(context + ": invalid key on " + path);
                    }
                    float[] values = new float[3];
                    for (int axis = 0; axis < 3; axis++) {
                        float value = xyz.get(axis).getAsFloat();
                        if (!Float.isFinite(value) || Math.abs(value) > 1e6 || channel == 6 && value < 1e-5F) {
                            throw new IllegalArgumentException(context + ": invalid key value on " + path);
                        }
                        values[axis] = channel == 6 ? value - 1 : value;
                    }
                    keys.add(new Key(time, values, Curve.valueOf(key.get("interpolation").getAsString().toUpperCase(Locale.ROOT))));
                    last = time;
                }
                if (keys.isEmpty()) throw new IllegalArgumentException(context + ": empty track on " + path);
                tracks.add(new Track(offset, channel == 6, keys.toArray(Key[]::new)));
            }
            if (tracks.isEmpty() || clips.putIfAbsent(name, new Clip(length, loop, tracks.toArray(Track[]::new))) != null) {
                throw new IllegalArgumentException(context + ": empty or duplicate clip " + name);
            }
        }
        for (var entry : spec.getAsJsonObject("states").entrySet()) {
            State state = State.valueOf(entry.getKey().toUpperCase(Locale.ROOT));
            var config = entry.getValue().getAsJsonObject();
            String name = config.get("clip").getAsString();
            Clip clip = clips.get(name);
            float speed = config.has("speed") ? config.get("speed").getAsFloat() : 1;
            float blend = config.has("blend") ? config.get("blend").getAsFloat() : 0.15F;
            if (clip == null || !(speed > 0 && speed <= 32) || !(blend >= 0 && blend <= 10)
                    || result.states[state.ordinal()] != null) {
                throw new IllegalArgumentException(context + ": invalid binding for " + entry.getKey() + " / " + name);
            }
            result.states[state.ordinal()] = new Binding(clip, speed, blend);
        }
        return result;
    }

    void push(Entity entity, int slot, State state, double seconds) {
        Playback[] players = instances.get(entity);
        if (players == null) {
            players = new Playback[slots];
            instances.put(entity, players);
        }
        Playback player = players[slot];
        if (player == null) players[slot] = player = playback();
        player.advance(state, seconds);
        VisualPose.push(player);
    }

    Playback playback() {
        return new Playback(targets.size() * 9);
    }

    final class Playback {
        private final float[] from, values;
        private Binding current;
        private boolean initialized;
        private double entered;
        private float blend;
        Playback previous;

        private Playback(int size) {
            from = new float[size];
            values = new float[size];
        }

        void advance(State state, double seconds) {
            Binding next = states[state.ordinal()];
            if (next == null) next = states[State.IDLE.ordinal()];
            if (!initialized) {
                current = next;
                entered = seconds;
                initialized = true;
            } else if (next != current) {
                sample(seconds);
                System.arraycopy(values, 0, from, 0, values.length);
                blend = next == null ? current.blend : next.blend;
                current = next;
                entered = seconds;
            }
            sample(seconds);
        }

        private void sample(double seconds) {
            float elapsed = (float) Math.max(0, seconds - entered);
            Arrays.fill(values, 0);
            if (current != null) current.clip.sample(elapsed * current.speed, values);
            if (elapsed < blend) {
                float t = elapsed / blend;
                t = t * t * (3 - 2 * t);
                for (int i = 0; i < values.length; i++) values[i] = Mth.lerp(t, from[i], values[i]);
            }
        }

        Integer offset(ModelPart part) { return targets.get(part); }
        float[] values() { return values; }
    }
}

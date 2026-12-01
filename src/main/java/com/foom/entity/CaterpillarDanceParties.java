package com.foom.entity;

import com.foom.Foom;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.VanillaGameEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Receives vanilla jukebox heartbeats and keeps only active dance floors. */
@EventBusSubscriber(modid = Foom.MOD_ID)
public final class CaterpillarDanceParties {
    static final int HEARING_RADIUS = 12;
    static final int HEARING_RADIUS_SQUARED = HEARING_RADIUS * HEARING_RADIUS;
    private static final Map<ServerLevel, Map<BlockPos,Party>> ACTIVE = new WeakHashMap<>();

    @SubscribeEvent
    public static void onMusic(VanillaGameEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        var type = event.getVanillaEvent().value();
        if (type != GameEvent.JUKEBOX_PLAY.value() && type != GameEvent.JUKEBOX_STOP_PLAY.value()) return;
        var pos = BlockPos.containing(event.getEventPosition());
        if (type == GameEvent.JUKEBOX_STOP_PLAY.value()) {
            var parties = ACTIVE.get(level);
            if (parties != null) {
                var party = parties.remove(pos);
                if (party != null) party.stop();
            }
            return;
        }
        if (!playing(level,pos)) return;
        var party = ACTIVE.computeIfAbsent(level,ignored -> new HashMap<>())
                .computeIfAbsent(pos,source -> new Party(source,level.getGameTime()));
        party.refresh(level);
    }

    @SubscribeEvent
    public static void tick(ServerTickEvent.Post event) {
        for (ServerLevel level : event.getServer().getAllLevels()) {
            var parties = ACTIVE.get(level);
            if (parties == null) continue;
            long now = level.getGameTime();
            parties.values().removeIf(party -> {
                if (now % 5 == 0 && !playing(level,party.pos)) { party.stop(); return true; }
                party.tick(level,now);
                return false;
            });
            if (parties.isEmpty()) ACTIVE.remove(level);
        }
    }

    @SubscribeEvent
    public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) ACTIVE.remove(level);
    }

    private static boolean playing(ServerLevel level, BlockPos pos) {
        var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4,pos.getZ() >> 4);
        return chunk != null && chunk.getBlockEntity(pos) instanceof JukeboxBlockEntity jukebox
                && jukebox.getSongPlayer().isPlaying();
    }

    static final class Party {
        final BlockPos pos;
        final Set<Caterpillar> members = new HashSet<>();
        final ArrayList<CaterpillarDance> train = new ArrayList<>();
        long nextConga;

        Party(BlockPos pos, long now) {
            this.pos = pos;
            nextConga = now+300;
        }

        void refresh(ServerLevel level) {
            Vec3 sound = Vec3.atCenterOf(pos);
            members.removeIf(foom -> {
                if (foom.isRemoved() || foom.distanceToSqr(sound) > HEARING_RADIUS_SQUARED) {
                    foom.dance().silence(pos);
                    return true;
                }
                return false;
            });
            for (var foom : level.getEntitiesOfClass(Caterpillar.class, new AABB(pos).inflate(HEARING_RADIUS),
                    foom -> foom.distanceToSqr(sound) <= HEARING_RADIUS_SQUARED)) {
                members.add(foom);
                foom.dance().hear(pos);
            }
        }

        void tick(ServerLevel level, long now) {
            if (!train.isEmpty() && train.stream().anyMatch(dancer -> !dancer.inConga() || !dancer.attending(pos))) {
                train.forEach(CaterpillarDance::leaveConga);
                train.clear();
            }
            if (now < nextConga) return;
            nextConga = now+300;
            if (train.isEmpty() && level.random.nextFloat() < 0.05F) formTrain(level,now);
        }

        void formTrain(ServerLevel level, long now) {
            var available = new ArrayList<>(members.stream().map(Caterpillar::dance)
                    .filter(dancer -> dancer.attending(pos) && dancer.grounded()).toList());
            if (available.size() < 3) return;
            available.sort(Comparator.comparing(dancer -> dancer.foom().getUUID()));
            int start = level.random.nextInt(available.size());
            for (int offset = 0; offset < available.size(); offset++) {
                var leader = available.get((start+offset)%available.size());
                if (!leader.canLead(pos)) continue;
                var line = new ArrayList<CaterpillarDance>();
                line.add(leader);
                while (line.size() < available.size()) {
                    var previous = line.getLast();
                    var next = available.stream().filter(dancer -> !line.contains(dancer) && dancer.canFollow(previous))
                            .min(Comparator.<CaterpillarDance>comparingDouble(dancer -> dancer.foom().distanceToSqr(previous.foom()))
                                    .thenComparing(dancer -> dancer.foom().getUUID())).orElse(null);
                    if (next == null) break;
                    line.add(next);
                }
                if (line.size() < 3) continue;
                long end = now+200+level.random.nextInt(101);
                for (var dancer : line) {
                    if (!dancer.begin(DanceKind.CONGA,train.isEmpty() ? null : train.getLast(),end)) {
                        train.forEach(CaterpillarDance::leaveConga);
                        train.clear();
                        return;
                    }
                    train.add(dancer);
                }
                return;
            }
        }

        void stop() {
            members.forEach(foom -> foom.dance().silence(pos));
            members.clear();
            train.clear();
        }
    }

    private CaterpillarDanceParties() {}
}

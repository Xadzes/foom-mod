package com.foom.entity;

import com.foom.Foom;
import com.foom.world.WildlifeConfig;
import com.foom.world.WildlifeSpawnDiagnostics;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.entity.PartEntity;
import net.neoforged.neoforge.event.EventHooks;

final class CaterpillarNaturalHerd {
    private static final int LOCAL_LIMIT = 10;
    private static final int CAP_CHUNKS = 17 * 17;
    private static final int[] HEIGHTS = {0, 1, -1, 2, -2};
    private static final int[] RINGS = {6, 9, 12};
    private static final int[] GUARD_RINGS = {6, 9, 12, 15};
    private static final Map<ServerLevel, Reservation> RESERVATIONS = new WeakHashMap<>();
    private static final Map<ServerLevel, Double> GUARD_CREDIT = new WeakHashMap<>();

    private record Reservation(long tick, int companions) {}
    private record Planned(Caterpillar mob, List<AABB> boxes) {}
    private record Group(List<Planned> members, int guards) {
        int mates() { return members.size() - guards; }
    }

    enum Result { SETTLED, RETRY, BLOCKED_LEADER }

    static Result trySpawn(Caterpillar leader, ServerLevel level, int requested, boolean chunkSpawn, boolean last) {
        return trySpawn(leader, level, requested, false, chunkSpawn, last);
    }

    static Result trySpawn(Caterpillar leader, ServerLevel level, int requested, boolean forceGuard, boolean chunkSpawn, boolean last) {
        WildlifeSpawnDiagnostics.count("herd.attempts");
        var leaderLayout = settleLeader(level, leader);
        if (leaderLayout == null) {
            WildlifeSpawnDiagnostics.count("herd.reject.leader_space");
            return Result.BLOCKED_LEADER;
        }
        if (requested == 1) return solitary();
        int local = level.getEntitiesOfClass(Caterpillar.class, leader.getBoundingBox().inflate(28, 12, 28),
                mob -> mob.isAlive() && !mob.isTame()).size();
        int localFree = LOCAL_LIMIT - local;
        // Chunk decoration and the sparse surface spawner budget companions by local FOOM population.
        int free = chunkSpawn ? localFree : Math.min(localFree, naturalSlots(level));
        if (free < WildlifeConfig.minHerd() - 1) return rejected("cap", last);
        // Credit advances only when a whole herd is committed. A rejected guardian does not consume it.
        double share = WildlifeConfig.guardedShare();
        double credit = share > 0 ? GUARD_CREDIT.getOrDefault(level, 0.5) + share : 0;
        int guards = forceGuard || credit >= 1 ? 1 : 0;
        int allowedGuards = Math.min(guards, free - (WildlifeConfig.minHerd() - 1));
        if (allowedGuards < guards) {
            WildlifeSpawnDiagnostics.count("herd.reject.guard_cap");
        }
        Group group = null;
        for (int count = allowedGuards; count >= 0; count--) {
            group = planGroup(level, leader, leaderLayout, Math.min(requested - 1, free - count), count);
            if (group != null) break;
            if (count > 0) WildlifeSpawnDiagnostics.count("herd.reject.guard_space");
        }
        if (group == null) return rejected("member_space", last);
        int placedGuards = group.guards();
        if (placedGuards == 1) connectGuard(leader, group.members().getFirst());
        if (!commit(level, group.members())) return rejected("join_cancelled", last);
        if (!forceGuard) GUARD_CREDIT.put(level, Math.min(1.0, credit - placedGuards));
        if (!chunkSpawn) recordNaturalSlots(level, group.members().size());
        WildlifeSpawnDiagnostics.count("herd.formed");
        WildlifeSpawnDiagnostics.count("herd.size." + (group.mates() + 1));
        if (placedGuards > 0) {
            WildlifeSpawnDiagnostics.count("herd.guarded");
            WildlifeSpawnDiagnostics.add("herd.guardians", placedGuards);
        }
        return Result.SETTLED;
    }

    private static Group planGroup(ServerLevel level, Caterpillar leader, List<AABB> leaderLayout, int mates, int guards) {
        var reserved = new ArrayList<>(leaderLayout);
        var group = new ArrayList<Planned>();
        for (int i = 0; i < guards; i++) {
            var guard = plan(level, leader, Foom.BONE_GUARDIAN_FOOM.get(), reserved, i);
            if (guard == null) return null;
            reserve(guard, group, reserved);
        }
        for (int i = 0; i < mates; i++) {
            var mate = plan(level, leader, Foom.CATERPILLAR.get(), reserved, guards + i);
            if (mate == null) break;
            reserve(mate, group, reserved);
        }
        return group.size() - guards >= WildlifeConfig.minHerd() - 1 ? new Group(group, guards) : null;
    }

    static boolean spawnGuardian(Caterpillar leader, ServerLevel level) {
        if (!level.getEntitiesOfClass(BoneGuardianFoom.class, leader.getBoundingBox().inflate(12),
                guard -> guard.isAlive() && !guard.isTame()).isEmpty()) return false;
        var reserved = boxes(leader, leader.position(), leader.getYRot());
        var guard = plan(level, leader, Foom.BONE_GUARDIAN_FOOM.get(), reserved, 0);
        if (guard == null) return false;
        connectGuard(leader, guard);
        return commit(level, List.of(guard));
    }

    static boolean preflightLeader(ServerLevel level, Caterpillar leader) {
        return settleLeader(level, leader) != null;
    }

    private static Result rejected(String reason, boolean last) {
        WildlifeSpawnDiagnostics.count("herd.reject." + reason);
        return last ? solitary() : Result.RETRY;
    }

    private static Result solitary() {
        WildlifeSpawnDiagnostics.count("herd.solitary");
        return Result.SETTLED;
    }

    private static int naturalSlots(ServerLevel level) {
        var state = level.getChunkSource().getLastSpawnState();
        if (state == null) return 0;
        var category = MobCategory.CREATURE;
        int cap = category.getMaxInstancesPerChunk() * state.getSpawnableChunkCount() / CAP_CHUNKS;
        return cap - state.getMobCategoryCounts().getInt(category) - reservedThisTick(level);
    }

    private static int reservedThisTick(ServerLevel level) {
        var reservation = RESERVATIONS.get(level);
        return reservation != null && reservation.tick() == level.getGameTime() ? reservation.companions() : 0;
    }

    private static void recordNaturalSlots(ServerLevel level, int placed) {
        RESERVATIONS.put(level, new Reservation(level.getGameTime(), reservedThisTick(level) + placed));
    }

    private static List<AABB> settleLeader(ServerLevel level, Caterpillar leader) {
        for (int turn = 0; turn < 4; turn++) {
            float yaw = leader.getYRot() + turn * 90F;
            var boxes = boxes(leader, leader.position(), yaw);
            if (fits(level, leader, boxes, List.of())) {
                orient(leader, leader.position(), yaw);
                leader.initializeHerdPose();
                return boxes;
            }
        }
        return null;
    }

    private static Planned plan(ServerLevel level, Caterpillar leader, EntityType<? extends Caterpillar> type,
                                List<AABB> reserved, int index) {
        var mob = type.create(level);
        if (mob == null) return null;
        mob.joinNaturalHerd(leader);
        var random = leader.getRandom();
        int start = random.nextInt(8);
        boolean finalized = false;
        boolean guardian = mob instanceof BoneGuardianFoom;
        for (int ring : guardian ? GUARD_RINGS : RINGS) {
            for (int i = 0; i < 8; i++) {
                double angle = (start + i) * Math.PI / 4;
                int dx = (int) Math.round(Math.cos(angle) * ring);
                int dz = (int) Math.round(Math.sin(angle) * ring);
                var column = leader.blockPosition().offset(dx, 0, dz);
                var loaded = level.getChunkSource().getChunkNow(column.getX() >> 4, column.getZ() >> 4);
                if (loaded == null) continue;
                int surface = loaded.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                        column.getX() & 15, column.getZ() & 15) + 1;
                int base = guardian && Math.abs(surface - column.getY()) <= 5 ? surface : column.getY();
                for (int dy : HEIGHTS) {
                    var pos = new BlockPos(column.getX(), base + dy, column.getZ());
                    if (!SpawnPlacements.isSpawnPositionOk(type, level, pos)
                            || !SpawnPlacements.checkSpawnRules(type, level, MobSpawnType.NATURAL, pos, random)) continue;
                    var center = Vec3.atBottomCenterOf(pos);
                    for (int turn = 0; turn < 4; turn++) {
                        float yaw = ((index + turn) & 3) * 90F;
                        var boxes = boxes(mob, center, yaw);
                        if (!fits(level, null, boxes, reserved)) continue;
                        orient(mob, center, yaw);
                        if (!EventHooks.checkSpawnPosition(mob, level, MobSpawnType.NATURAL)) continue;
                        if (!finalized) {
                            EventHooks.finalizeMobSpawn(mob, level, level.getCurrentDifficultyAt(pos), MobSpawnType.NATURAL, null);
                            if (mob.isSpawnCancelled()) return null;
                            finalized = true;
                            boxes = boxes(mob, center, yaw);
                            if (!fits(level, null, boxes, reserved)) continue;
                        }
                        return new Planned(mob, boxes);
                    }
                }
            }
        }
        return null;
    }

    private static List<AABB> boxes(Caterpillar mob, Vec3 pos, float yaw) {
        var boxes = new ArrayList<AABB>();
        boxes.add(mob.getDimensions(Pose.STANDING).makeBoundingBox(pos));
        for (int i = 0; i < mob.getSegmentCount(); i++) {
            var center = pos.add(CaterpillarTrail.behind(yaw, mob.segmentSpacing(i)));
            boxes.add(mob.getParts()[i].getDimensions(Pose.STANDING).makeBoundingBox(center));
        }
        return boxes;
    }

    private static boolean fits(ServerLevel level, Caterpillar self, List<AABB> boxes, List<AABB> reserved) {
        for (var box : boxes) {
            if (!loaded(level, box)) return rejectPosition("unloaded");
            if (!level.getWorldBorder().isWithinBounds(box)) return rejectPosition("border");
            if (reserved.stream().anyMatch(box::intersects)) return rejectPosition("group_overlap");
            if (level.containsAnyLiquid(box)) return rejectPosition("liquid");
            if (level.getBlockCollisions(null, box).iterator().hasNext()) return rejectPosition("block_collision");
            if (!level.getEntities(self, box, entity -> entity instanceof net.minecraft.world.entity.LivingEntity
                    || entity instanceof PartEntity<?> part && part.getParent() != self && part.isPickable()).isEmpty()) {
                return rejectPosition("entity_collision");
            }
        }
        return true;
    }

    private static boolean rejectPosition(String reason) {
        WildlifeSpawnDiagnostics.count("herd.position." + reason);
        return false;
    }

    private static boolean loaded(ServerLevel level, AABB box) {
        for (int x = Mth.floor(box.minX - 1) >> 4; x <= Mth.floor(box.maxX + 1) >> 4; x++) {
            for (int z = Mth.floor(box.minZ - 1) >> 4; z <= Mth.floor(box.maxZ + 1) >> 4; z++) {
                if (level.getChunkSource().getChunkNow(x, z) == null) return false;
            }
        }
        return true;
    }

    private static void orient(Caterpillar mob, Vec3 center, float yaw) {
        mob.moveTo(center.x, center.y, center.z, yaw, 0);
        mob.yBodyRot = mob.yBodyRotO = yaw;
        mob.setYHeadRot(yaw);
        mob.resetTrailHistory();
    }

    private static void reserve(Planned mob, List<Planned> group, List<AABB> reserved) {
        group.add(mob);
        reserved.addAll(mob.boxes());
    }

    private static void connectGuard(Caterpillar leader, Planned entry) {
        var guard = (BoneGuardianFoom) entry.mob();
        guard.setCoat(guard.getRandom().nextBoolean() ? BoneGuardianFoom.Coat.ASH : BoneGuardianFoom.Coat.SLATE);
        guard.joinHerd(leader);
    }

    private static boolean commit(ServerLevel level, List<Planned> group) {
        var added = new ArrayList<Caterpillar>();
        for (var entry : group) {
            entry.mob().initializeHerdPose();
            if (!level.addFreshEntity(entry.mob())) {
                added.forEach(Caterpillar::discard);
                return false;
            }
            added.add(entry.mob());
        }
        return true;
    }

    private CaterpillarNaturalHerd() {}
}

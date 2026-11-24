package com.foom.entity;

import com.foom.Foom;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;

final class GuardianHerd {
    private static final int PAIR_SIZE = 2;
    private static final int SPAWN_AREA_CHUNKS = 17 * 17;
    private static final Map<ServerLevel, Reservation> RESERVATIONS = new WeakHashMap<>();

    private record Reservation(long tick, int spawned) {}

    private GuardianHerd() {}

    static void tryNaturalPair(Caterpillar leader, ServerLevel level) {
        var snapshot = level.getChunkSource().getLastSpawnState();
        if (snapshot == null) return;
        var previous = RESERVATIONS.get(level);
        long tick = level.getGameTime();
        int spawned = previous != null && previous.tick() == tick ? previous.spawned() : 0;
        var category = MobCategory.CREATURE;
        int limit = category.getMaxInstancesPerChunk() * snapshot.getSpawnableChunkCount() / SPAWN_AREA_CHUNKS;
        if (snapshot.getMobCategoryCounts().getInt(category) + spawned + PAIR_SIZE <= limit
                && spawnNear(leader, level)) {
            RESERVATIONS.put(level, new Reservation(tick, spawned + PAIR_SIZE));
        }
    }

    static boolean spawnNear(Caterpillar leader, ServerLevel level) {
        if (!level.getEntitiesOfClass(BoneGuardianFoom.class, leader.getBoundingBox().inflate(12),
                guardian -> guardian.isAlive() && !guardian.isTame()).isEmpty()) {
            return false;
        }
        var type = Foom.BONE_GUARDIAN_FOOM.get();
        int angleOffset = leader.getRandom().nextInt(8);
        var positions = new ArrayList<BlockPos>();
        for (int index = 0; index < 8; index++) {
            double angle = (angleOffset + index) * Math.PI / 4.0;
            for (int height : new int[]{0, 1, -1}) {
                BlockPos pos = leader.blockPosition().offset((int) Math.round(6 * Math.cos(angle)), height,
                        (int) Math.round(6 * Math.sin(angle)));
                if (!level.hasChunksAt(pos.offset(-2, 0, -2), pos.offset(2, 0, 2))
                        || !level.getWorldBorder().isWithinBounds(pos)
                        || !SpawnPlacements.isSpawnPositionOk(type, level, pos)
                        || !SpawnPlacements.checkSpawnRules(type, level, MobSpawnType.NATURAL, pos, leader.getRandom())) {
                    continue;
                }
                Vec3 center = Vec3.atBottomCenterOf(pos);
                var box = type.getSpawnAABB(center.x, center.y, center.z);
                if (!level.getWorldBorder().isWithinBounds(box) || !level.noCollision(box)
                        || level.containsAnyLiquid(box) || !level.getEntities(null, box).isEmpty()) {
                    continue;
                }
                for (BlockPos first : positions) {
                    if (first.distSqr(pos) >= 16) return addPair(leader, level, first, pos);
                }
                positions.add(pos);
            }
        }
        return false;
    }

    private static boolean addPair(Caterpillar leader, ServerLevel level, BlockPos first, BlockPos second) {
        var ash = prepare(leader, level, first, BoneGuardianFoom.Coat.ASH);
        var slate = prepare(leader, level, second, BoneGuardianFoom.Coat.SLATE);
        if (ash == null || slate == null) return false;
        ash.joinHerd(leader, slate);
        slate.joinHerd(leader, ash);
        if (!level.addFreshEntity(ash)) return false;
        if (level.addFreshEntity(slate)) return true;
        ash.discard();
        return false;
    }

    private static BoneGuardianFoom prepare(Caterpillar leader, ServerLevel level, BlockPos pos, BoneGuardianFoom.Coat coat) {
        var guardian = Foom.BONE_GUARDIAN_FOOM.get().create(level);
        if (guardian == null) return null;
        Vec3 center = Vec3.atBottomCenterOf(pos);
        guardian.moveTo(center.x, center.y, center.z, leader.getYRot(), 0);
        if (!EventHooks.checkSpawnPosition(guardian, level, MobSpawnType.NATURAL)) return null;
        EventHooks.finalizeMobSpawn(guardian, level, level.getCurrentDifficultyAt(pos), MobSpawnType.NATURAL, null);
        if (guardian.isSpawnCancelled()) return null;
        guardian.setCoat(coat);
        return guardian;
    }

    static final class Follow extends Goal {
        private final BoneGuardianFoom guardian;
        private LivingEntity leader;
        private int nextPath;

        Follow(BoneGuardianFoom guardian) {
            this.guardian = guardian;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            if (guardian.isVehicle() || guardian.isOrderedToSit()) {
                return false;
            }
            leader = guardian.leader();
            return hasLeader() && guardian.distanceToSqr(leader) > 36.0;
        }

        @Override
        public boolean canContinueToUse() {
            return !guardian.isVehicle() && !guardian.isOrderedToSit() && hasLeader()
                    && guardian.distanceToSqr(leader) > 16.0;
        }

        private boolean hasLeader() {
            return leader != null && leader.isAlive() && leader.level() == guardian.level() && !leader.isSpectator();
        }

        @Override
        public void stop() {
            leader = null;
            nextPath = 0;
            if (!guardian.isVehicle()) {
                guardian.getNavigation().stop();
            }
        }

        @Override
        public void tick() {
            guardian.getLookControl().setLookAt(leader);
            if (--nextPath <= 0) {
                nextPath = adjustedTickDelay(12);
                var pos = leader.blockPosition();
                if (guardian.level().hasChunkAt(pos)) {
                    guardian.getNavigation().moveTo(leader, 1.0);
                }
            }
        }
    }
}

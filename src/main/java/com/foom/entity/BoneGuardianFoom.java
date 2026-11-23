package com.foom.entity;

import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.Vec3;

public final class BoneGuardianFoom extends Caterpillar {
    public static final float WIDTH = 2.2F;
    public static final float HEIGHT = 2.05F;
    public static final int TAIL_SEGMENT = 0;
    public static final float STINGER_TIP_Y = 25.3F;
    public static final float STINGER_TIP_Z = 2.4F;
    @Nullable
    private UUID herdLeader;

    public BoneGuardianFoom(EntityType<? extends Caterpillar> type, Level level) {
        super(type, level);
    }

    @Override
    public int bodyCapacity() {
        return 1;
    }

    @Override
    int minimumBodySegments() {
        return 1;
    }

    @Override
    public boolean supportsCargo() {
        return false;
    }

    @Override
    public float segmentSize(int segment) {
        return segmentScale(segment) * 1.10F;
    }

    @Override
    double segmentSpacing(int segment) {
        return segmentDistance(segment) * 1.22;
    }

    @Override
    @Nullable
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
                                       MobSpawnType reason, @Nullable SpawnGroupData data) {
        setAppearance(CaterpillarVariant.ECLIPSE, 0);
        return super.finalizeSpawn(level, difficulty, reason, data);
    }

    Vec3 stingerMuzzle() {
        Vec3 tail = getSegmentPosition(TAIL_SEGMENT, 1.0F);
        Vec3 forward = getPosition(1.0F).subtract(tail).multiply(1, 0, 1);
        if (forward.horizontalDistanceSqr() < 0.0001) {
            forward = Vec3.directionFromRotation(0, yBodyRot);
        }
        double scale = MODEL_SCALE * segmentSize(TAIL_SEGMENT) / 16.0;
        return tail.add(forward.normalize().scale(STINGER_TIP_Z * scale)).add(0, STINGER_TIP_Y * scale, 0);
    }

    void joinHerd(Caterpillar leader) {
        herdLeader = leader.getUUID();
    }

    @Nullable
    LivingEntity leader() {
        if (isTame()) {
            return getOwner();
        }
        if (herdLeader != null && level() instanceof ServerLevel server
                && server.getEntity(herdLeader) instanceof Caterpillar leader && leader.isAlive() && !leader.isTame()) {
            return leader;
        }
        return null;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (herdLeader != null && !isTame()) {
            tag.putUUID("HerdLeader", herdLeader);
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        herdLeader = tag.hasUUID("HerdLeader") ? tag.getUUID("HerdLeader") : null;
    }
}

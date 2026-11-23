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

public final class BoneGuardianFoom extends Caterpillar {
    public static final float WIDTH = 2.2F;
    public static final float HEIGHT = 2.05F;
    @Nullable
    private UUID herdLeader;

    public BoneGuardianFoom(EntityType<? extends Caterpillar> type, Level level) {
        super(type, level);
    }

    @Override
    public int bodyCapacity() {
        return 6;
    }

    @Override
    int minimumBodySegments() {
        return 5;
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
        SpawnGroupData result = super.finalizeSpawn(level, difficulty, reason, data);
        int segments = getRandom().nextBoolean() ? 5 : 6;
        setSegmentCounts(segments, segments);
        return result;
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
package com.foom.entity;

import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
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
    public enum Coat {
        ASH("ash"), SLATE("slate");

        private final String id;

        Coat(String id) { this.id = id; }
    }

    private static final EntityDataAccessor<Boolean> SLATE =
            SynchedEntityData.defineId(BoneGuardianFoom.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> ALERT =
            SynchedEntityData.defineId(BoneGuardianFoom.class, EntityDataSerializers.BOOLEAN);
    private static final byte TAIL_RECOIL = 70;
    public static final float WIDTH = 2.2F;
    public static final float HEIGHT = 2.05F;
    public static final int TAIL_SEGMENT = 0;
    @Nullable
    private UUID herdLeader;
    @Nullable
    private UUID herdPartner;
    private int lastShot = -100;

    public BoneGuardianFoom(EntityType<? extends Caterpillar> type, Level level) {
        super(type, level);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(SLATE, false);
        builder.define(ALERT, false);
    }

    public Coat getCoat() { return entityData.get(SLATE) ? Coat.SLATE : Coat.ASH; }

    void setCoat(Coat coat) { entityData.set(SLATE, coat == Coat.SLATE); }

    public boolean isAlert() { return entityData.get(ALERT); }

    public float recoil(float partialTick) {
        return Math.max(0F, 1F - (tickCount - lastShot + partialTick) / 7F);
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide()) {
            entityData.set(ALERT, isAlive() && !isNoAi() && defense().defending());
        } else if (hurtTime == 9) {
            var particle = new net.minecraft.core.particles.BlockParticleOption(
                    net.minecraft.core.particles.ParticleTypes.BLOCK, net.minecraft.world.level.block.Blocks.BONE_BLOCK.defaultBlockState());
            for (int index = 0; index < 4; index++) {
                level().addParticle(particle, getRandomX(0.55), getY(0.60), getRandomZ(0.55),
                        (random.nextDouble() - 0.5) * 0.21, 0.08, (random.nextDouble() - 0.5) * 0.21);
            }
        }
    }

    void shotReleased() {
        lastShot = tickCount;
        level().broadcastEntityEvent(this, TAIL_RECOIL);
        playSound(com.foom.FoomSounds.Voice.GUARDIAN.action.get(), .65F, getVoicePitch());
    }

    @Override
    public void handleEntityEvent(byte event) {
        if (event == TAIL_RECOIL) lastShot = tickCount;
        else super.handleEntityEvent(event);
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
        if (reason == MobSpawnType.SPAWN_EGG) setCoat(getRandom().nextBoolean() ? Coat.ASH : Coat.SLATE);
        return super.finalizeSpawn(level, difficulty, reason, data);
    }

    Vec3 stingerMuzzle() {
        Vec3 tail = getSegmentPosition(TAIL_SEGMENT, 1.0F);
        Vec3 forward = getPosition(1.0F).subtract(tail).multiply(1, 0, 1);
        if (forward.horizontalDistanceSqr() < 0.0001) {
            forward = Vec3.directionFromRotation(0, yBodyRot);
        }
        double scale = MODEL_SCALE * segmentSize(TAIL_SEGMENT) / 16.0;
        var tip = BoneGuardianTail.chargedTip();
        return tail.add(forward.normalize().scale(tip.z() * scale)).add(0, tip.y() * scale, 0);
    }

    void joinHerd(Caterpillar leader) {
        herdLeader = leader.getUUID();
        herdPartner = null;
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
        if (herdPartner != null && getUUID().compareTo(herdPartner) > 0 && level() instanceof ServerLevel server
                && server.getEntity(herdPartner) instanceof BoneGuardianFoom partner && partner.isAlive() && !partner.isTame()) {
            return partner;
        }
        return null;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString("GuardianCoat", getCoat().id);
        if (herdLeader != null && !isTame()) {
            tag.putUUID("HerdLeader", herdLeader);
        }
        if (herdPartner != null && !isTame()) tag.putUUID("HerdPartner", herdPartner);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        herdLeader = tag.hasUUID("HerdLeader") ? tag.getUUID("HerdLeader") : null;
        herdPartner = tag.hasUUID("HerdPartner") ? tag.getUUID("HerdPartner") : null;
        setCoat(Coat.SLATE.id.equals(tag.getString("GuardianCoat")) ? Coat.SLATE : Coat.ASH);
    }
}

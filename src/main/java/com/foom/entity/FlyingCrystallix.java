package com.foom.entity;

import com.foom.FoomSounds.Voice;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import com.foom.Foom;
import com.foom.economy.FoomEconomy;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.LookControl;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.storage.loot.LootTable;
import org.joml.Vector3f;

public final class FlyingCrystallix extends Phantom {
    static final int SHOT_INTERVAL_TICKS = 100;
    private static final int ATTACK_ANIMATION_LENGTH = 8;
    private static final EntityDataAccessor<CompoundTag> ATTACK_BEAM =
            SynchedEntityData.defineId(FlyingCrystallix.class, EntityDataSerializers.COMPOUND_TAG);
    private static final DustParticleOptions RED_IMPACT = new DustParticleOptions(new Vector3f(1.0F, 0.04F, 0.08F), 0.55F);
    private static final DustParticleOptions BLACK_IMPACT = new DustParticleOptions(new Vector3f(0.06F, 0.025F, 0.035F), 0.7F);
    private static final ResourceKey<LootTable> LOOT =
            ResourceKey.create(Registries.LOOT_TABLE, FoomEconomy.id("entities/crystallix"));
    private long nextShotTick;
    private Voice voice() { return Voice.FLYING; }
    @Override protected SoundEvent getAmbientSound() { return voice().ambient.get(); }
    @Override public int getAmbientSoundInterval() { return 240; }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return voice().hurt.get(); }
    @Override protected SoundEvent getDeathSound() { return voice().death.get(); }

    private int attackAnimationTicks;
    private final FlightController flightController = new FlightController(this);

    public FlyingCrystallix(EntityType<? extends Phantom> type, Level level) {
        super(type, level);
        setNoGravity(true);
        moveControl = new FlightMoveControl(this);
        lookControl = new LookControl(this);
        xpReward = 8;
    }

    @Override
    protected void registerGoals() {
        targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, LivingEntity.class, 10, true, false,
                this::isCombatTarget) {
            @Override
            public boolean canContinueToUse() {
                return isCombatTarget(getTarget()) && super.canContinueToUse();
            }
        });
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 4.0)
                .add(Attributes.MOVEMENT_SPEED, 0.25)
                .add(Attributes.FLYING_SPEED, 0.25)
                .add(Attributes.ATTACK_DAMAGE, 3.0)
                .add(Attributes.FOLLOW_RANGE, 32.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ATTACK_BEAM, new CompoundTag());
    }

    @Override
    protected boolean isSunBurnTick() {
        return false;
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        return false;
    }

    boolean isCombatTarget(@Nullable LivingEntity target) {
        return target != null && target.isAlive() && !Crystallix.isCrystallix(target) && canAttack(target)
                && CaterpillarTargets.visibleToCrystallix(this, target, getAttributeValue(Attributes.FOLLOW_RANGE));
    }

    boolean tryShoot(LivingEntity target) {
        if (!(level() instanceof ServerLevel server) || server.getGameTime() < nextShotTick
                || !isCombatTarget(target)) {
            return false;
        }
        double distance = distanceToSqr(target);
        if (distance < 8.0 * 8.0 || distance > 32.0 * 32.0) {
            return false;
        }
        Vec3 origin = getEyePosition();
        Vec3 destination = target.getBoundingBox().getCenter();
        if (!CaterpillarTargets.loaded(server, origin, destination)) return false;
        var impact = CrystalBeam.trace(server, this, origin, destination, 0);
        if (impact.entity() != target) return false;

        nextShotTick = server.getGameTime() + SHOT_INTERVAL_TICKS;
        target.hurt(damageSources().mobAttack(this), (float) getAttributeValue(Attributes.ATTACK_DAMAGE));
        Vec3 end = impact.end();
        server.sendParticles(RED_IMPACT, end.x, end.y, end.z, 7, 0.10, 0.11, 0.10, 0.025);
        server.sendParticles(BLACK_IMPACT, end.x, end.y, end.z, 5, 0.12, 0.12, 0.12, 0.022);
        CompoundTag beam = new CompoundTag();
        CrystalBeam.putPoint(beam, "origin", origin);
        CrystalBeam.putPoint(beam, "end", end);
        entityData.set(ATTACK_BEAM, beam);
        playSound(voice().action.get(), .6F, getVoicePitch());
        return true;
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> accessor) {
        super.onSyncedDataUpdated(accessor);
        if (ATTACK_BEAM.equals(accessor) && level().isClientSide() && !getAttackBeam().isEmpty()) {
            attackAnimationTicks = ATTACK_ANIMATION_LENGTH;
        }
    }

    public CompoundTag getAttackBeam() {
        return entityData.get(ATTACK_BEAM);
    }

    public float getAttackAnimation(float partialTick) {
        return attackAnimationTicks == 0 ? 0.0F
                : Mth.sin(Mth.PI * (ATTACK_ANIMATION_LENGTH - attackAnimationTicks + partialTick)
                        / ATTACK_ANIMATION_LENGTH);
    }

    @Override
    public void tick() {
        super.tick();
        if (level() instanceof ServerLevel server) {
            if (!getAttackBeam().isEmpty()
                    && server.getGameTime() >= nextShotTick - SHOT_INTERVAL_TICKS + ATTACK_ANIMATION_LENGTH) {
                entityData.set(ATTACK_BEAM, new CompoundTag());
            }
            if (!isNoAi()) flightController.tick();
        }
        if (attackAnimationTicks > 0) {
            attackAnimationTicks--;
        }
    }

    public static boolean checkSpawnRules(EntityType<? extends FlyingCrystallix> type, ServerLevelAccessor level,
                                          MobSpawnType reason, BlockPos pos, RandomSource random) {
        return level.getDifficulty() != Difficulty.PEACEFUL;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        long remaining = nextShotTick - level().getGameTime();
        if (remaining > 0) {
            tag.putInt("ShotCooldown", (int) Math.min(remaining, SHOT_INTERVAL_TICKS));
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        nextShotTick = level().getGameTime() + Mth.clamp(tag.getInt("ShotCooldown"), 0, SHOT_INTERVAL_TICKS);
    }

    @Override
    protected ResourceKey<LootTable> getDefaultLootTable() {
        return LOOT;
    }

    private static final class FlightController {
        private final FlyingCrystallix mob;
        private int nextMove;
        private double orbitAngle;
        @Nullable
        private LivingEntity previousTarget;
        private Vec3 destination;

        private FlightController(FlyingCrystallix mob) {
            this.mob = mob;
        }

        public void tick() {
            LivingEntity target = mob.getTarget();
            if (mob.isCombatTarget(target)) {
                if (target != previousTarget) {
                    nextMove = 0;
                    previousTarget = target;
                }
                attack(target);
            } else {
                if (previousTarget != null) {
                    nextMove = 0;
                    destination = null;
                    previousTarget = null;
                }
                wander();
            }
            if (mob.horizontalCollision || mob.verticalCollision) {
                nextMove = 0;
            }
            moveTowardDestination();
        }

        private void attack(LivingEntity target) {
            mob.getLookControl().setLookAt(target, 30.0F, 30.0F);
            double distance = mob.distanceToSqr(target);
            if (--nextMove <= 0) {
                nextMove = 20;
                orbitAngle += (mob.getRandom().nextBoolean() ? 1 : -1)
                        * (0.35 + mob.getRandom().nextDouble() * 0.4);
                double radius = distance < 10.0 * 10.0 ? 12.0 : 16.0;
                double x = target.getX() + Math.cos(orbitAngle) * radius;
                double z = target.getZ() + Math.sin(orbitAngle) * radius;
                double y = Math.min(target.getY() + 6.0 + mob.getRandom().nextInt(5),
                        mob.level().getMaxBuildHeight() - 3.0);
                destination = new Vec3(x, y, z);
            }
            mob.tryShoot(target);
        }

        private void wander() {
            if (--nextMove > 0) {
                return;
            }
            nextMove = 40 + mob.getRandom().nextInt(41);
            double x = mob.getX() + mob.getRandom().nextInt(33) - 16;
            double y = Mth.clamp(mob.getY() + mob.getRandom().nextInt(9) + 4,
                    mob.level().getMinBuildHeight() + 2.0, mob.level().getMaxBuildHeight() - 3.0);
            double z = mob.getZ() + mob.getRandom().nextInt(33) - 16;
            destination = new Vec3(x, y, z);
        }

        private void moveTowardDestination() {
            if (destination == null) {
                return;
            }
            Vec3 delta = destination.subtract(mob.position());
            if (delta.lengthSqr() < 0.25) {
                mob.setDeltaMovement(mob.getDeltaMovement().scale(0.8));
                return;
            }
            Vec3 desiredVelocity = delta.normalize().scale(mob.getAttributeValue(Attributes.FLYING_SPEED));
            mob.setDeltaMovement(mob.getDeltaMovement().scale(0.8).add(desiredVelocity.scale(0.2)));
            float yaw = (float) (Mth.atan2(delta.z, delta.x) * Mth.RAD_TO_DEG) - 90.0F;
            float pitch = (float) (-Mth.atan2(delta.y, delta.horizontalDistance()) * Mth.RAD_TO_DEG);
            mob.setYRot(Mth.approachDegrees(mob.getYRot(), yaw, 8.0F));
            mob.setYBodyRot(mob.getYRot());
            mob.setYHeadRot(mob.getYRot());
            mob.setXRot(Mth.approachDegrees(mob.getXRot(), pitch, 8.0F));
        }
    }

    private static final class FlightMoveControl extends MoveControl {
        private final FlyingCrystallix flyer;

        private FlightMoveControl(FlyingCrystallix flyer) {
            super(flyer);
            this.flyer = flyer;
        }

        @Override
        public void tick() {
            flyer.setNoGravity(true);
            flyer.setYya(0.0F);
            flyer.setZza(0.0F);
        }
    }
}

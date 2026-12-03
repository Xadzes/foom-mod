package com.foom.entity;

import com.foom.Foom;
import com.foom.economy.FoomEconomy;
import java.util.UUID;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public final class CrystallixShard extends ThrowableItemProjectile {
    static final float DAMAGE = 3.0F;
    static final float SPEED = 1.15F;
    private static final int MAX_AGE = 40;
    private static final EntityDataAccessor<Boolean> GUARDIAN_SHOT =
            SynchedEntityData.defineId(CrystallixShard.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> BOMB_SHOT =
            SynchedEntityData.defineId(CrystallixShard.class, EntityDataSerializers.BOOLEAN);
    private static final DustParticleOptions GUARDIAN_DUST = new DustParticleOptions(new Vector3f(0.14F, 0.62F, 0.22F), 0.72F);
    private UUID defenseTarget;
    private float defenseDamage;

    static boolean fireBomb(ServerLevel level, Caterpillar owner, LivingEntity target, Vec3 origin) {
        var shard = new CrystallixShard(Foom.CRYSTALLIX_SHARD.get(), level);
        shard.entityData.set(BOMB_SHOT, true);
        shard.setItem(new ItemStack(Foom.CONCENTRATED_MAGIC_CRYSTAL.get()));
        shard.setOwner(owner);
        shard.setPos(origin);
        var direction = target.getBoundingBox().getCenter().subtract(origin);
        shard.shoot(direction.x, direction.y, direction.z, 0.64F, 0);
        return level.addFreshEntity(shard);
    }

    static boolean fireHostile(ServerLevel level, Mob shooter, LivingEntity target, Vec3 origin) {
        CrystallixShard shard = new CrystallixShard(Foom.CRYSTALLIX_SHARD.get(), level);
        Vec3 direction = target.getBoundingBox().getCenter().subtract(origin);
        shard.setOwner(shooter);
        shard.setPos(origin);
        shard.shoot(direction.x, direction.y, direction.z, SPEED, 0.0F);
        return level.addFreshEntity(shard);
    }

    static boolean fireDefense(ServerLevel level, Caterpillar owner, LivingEntity target, Vec3 origin, float damage) {
        Vec3 direction = target.getBoundingBox().getCenter().subtract(origin);
        boolean fired = fireDefenseShard(level, owner, target, origin, damage, direction);
        if (fired && owner instanceof BoneGuardianFoom) guardianMuzzleFlash(level, origin);
        return fired;
    }

    static boolean fireGuardianVolley(ServerLevel level, Caterpillar owner, LivingEntity target, Vec3 origin, float damage) {
        Vec3 aim = target.getBoundingBox().getCenter().subtract(origin).normalize();
        Vec3 side = aim.cross(Math.abs(aim.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize().scale(0.10);
        Vec3 up = side.cross(aim);
        boolean fired = fireDefenseShard(level, owner, target, origin, damage, aim);
        for (Vec3 spread : new Vec3[]{side, side.reverse(), up, up.reverse()}) {
            fired |= fireDefenseShard(level, owner, target, origin, damage, aim.add(spread));
        }
        if (fired) guardianMuzzleFlash(level, origin);
        return fired;
    }

    private static void guardianMuzzleFlash(ServerLevel level, Vec3 origin) {
        level.sendParticles(GUARDIAN_DUST, origin.x, origin.y, origin.z, 7, 0.13, 0.11, 0.13, 0.02);
    }

    private static boolean fireDefenseShard(ServerLevel level, Caterpillar owner, LivingEntity target, Vec3 origin,
                                            float damage, Vec3 direction) {
        CrystallixShard shard = new CrystallixShard(Foom.CRYSTALLIX_SHARD.get(), level);
        shard.defenseTarget = target.getUUID();
        shard.defenseDamage = damage;
        boolean guardianShot = owner instanceof BoneGuardianFoom;
        shard.entityData.set(GUARDIAN_SHOT, guardianShot);
        shard.setItem(new ItemStack(FoomEconomy.FOOM_CRYSTAL.get()));
        shard.setOwner(owner);
        shard.setPos(origin);
        shard.shoot(direction.x, direction.y, direction.z, SPEED, 0.0F);
        return level.addFreshEntity(shard);
    }

    private boolean defensive() {
        return getItem().is(FoomEconomy.FOOM_CRYSTAL.get());
    }

    public CrystallixShard(EntityType<? extends CrystallixShard> type, Level level) {
        super(type, level);
        setNoGravity(true);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(GUARDIAN_SHOT, false);
        builder.define(BOMB_SHOT, false);
    }

    public boolean isGuardianShot() { return entityData.get(GUARDIAN_SHOT); }
    boolean isBombShot() { return entityData.get(BOMB_SHOT); }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (defenseTarget != null) {
            tag.putUUID("DefenseTarget", defenseTarget);
            tag.putFloat("DefenseDamage", defenseDamage);
        }
        if (isGuardianShot()) tag.putBoolean("GuardianShot", true);
        if (isBombShot()) tag.putBoolean("BombShot", true);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        defenseTarget = tag.hasUUID("DefenseTarget") ? tag.getUUID("DefenseTarget") : null;
        defenseDamage = tag.getFloat("DefenseDamage");
        entityData.set(GUARDIAN_SHOT, tag.getBoolean("GuardianShot"));
        entityData.set(BOMB_SHOT, tag.getBoolean("BombShot"));
    }

    @Override
    protected Item getDefaultItem() {
        return Foom.SMALL_MAGIC_CRYSTAL.get();
    }

    @Override
    protected boolean canHitEntity(Entity target) {
        if (isBombShot()) {
            return target instanceof LivingEntity living && super.canHitEntity(target)
                    && (level().isClientSide() || getOwner() instanceof Caterpillar mount && CaterpillarTargets.hostile(mount, living));
        }
        boolean valid = defensive() ? Crystallix.isCrystallix(target)
                && (level().isClientSide() || target.getUUID().equals(defenseTarget)) : !(target instanceof Crystallix);
        if (!defensive()) {
            valid = !Crystallix.isCrystallix(target);
        }
        return valid && super.canHitEntity(target);
    }

    @Override
    protected void onHitEntity(EntityHitResult hit) {
        super.onHitEntity(hit);
        if (!level().isClientSide() && !isBombShot()) {
            Entity target = hit.getEntity();
            if (defensive() && Crystallix.isCrystallix(target) && target.getUUID().equals(defenseTarget)) {
                target.hurt(damageSources().indirectMagic(this, getOwner()), defenseDamage);
            } else if (!defensive() && !Crystallix.isCrystallix(target)) {
                target.hurt(damageSources().thrown(this, getOwner()), DAMAGE);
            }
        }
    }

    @Override
    protected void onHitBlock(BlockHitResult hit) {
        // The shard is consumed without activating or changing the struck block.
    }

    @Override
    protected void onHit(HitResult hit) {
        super.onHit(hit);
        if (level() instanceof ServerLevel level) {
            if (isBombShot() && getOwner() instanceof Caterpillar mount && mount.isAlive()) {
                Vec3 center = hit.getLocation();
                var direct = hit instanceof EntityHitResult entityHit ? entityHit.getEntity() : null;
                if (direct instanceof LivingEntity target && CaterpillarTargets.hostile(mount, target)) {
                    target.hurt(damageSources().indirectMagic(this, mount), 8);
                }
                for (var target : CaterpillarTargets.nearby(mount, center, 2)) {
                    if (target != direct && CaterpillarTargets.clear(mount, center.subtract(getDeltaMovement().normalize().scale(0.05)), target)) {
                        target.hurt(damageSources().indirectMagic(this, mount), 4);
                    }
                }
                level.sendParticles(net.minecraft.core.particles.ParticleTypes.EXPLOSION, center.x, center.y, center.z,
                        1, 0, 0, 0, 0);
                level.playSound(null, center.x, center.y, center.z, net.minecraft.sounds.SoundEvents.GENERIC_EXPLODE.value(),
                        getSoundSource(), 0.65F, 1.15F);
            }
            discard();
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide() && isGuardianShot() && tickCount % 2 == 0) {
            level().addParticle(GUARDIAN_DUST, getX(), getY(), getZ(), 0, 0, 0);
        }
        if (level().isClientSide() && isBombShot()) {
            level().addParticle(net.minecraft.core.particles.ParticleTypes.FLAME, getX(), getY(), getZ(), 0, 0, 0);
        }
        if (!level().isClientSide() && tickCount >= MAX_AGE) {
            discard();
        }
    }
}

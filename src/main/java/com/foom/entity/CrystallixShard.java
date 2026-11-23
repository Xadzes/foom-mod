package com.foom.entity;

import com.foom.Foom;
import com.foom.economy.FoomEconomy;
import java.util.UUID;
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

public final class CrystallixShard extends ThrowableItemProjectile {
    static final float DAMAGE = 3.0F;
    static final float SPEED = 1.15F;
    private static final int MAX_AGE = 40;
    private UUID defenseTarget;
    private float defenseDamage;

    static boolean fireHostile(ServerLevel level, Mob shooter, LivingEntity target, Vec3 origin) {
        CrystallixShard shard = new CrystallixShard(Foom.CRYSTALLIX_SHARD.get(), level);
        Vec3 direction = target.getBoundingBox().getCenter().subtract(origin);
        shard.setOwner(shooter);
        shard.setPos(origin);
        shard.shoot(direction.x, direction.y, direction.z, SPEED, 0.0F);
        return level.addFreshEntity(shard);
    }

    static boolean fireDefense(ServerLevel level, Caterpillar owner, LivingEntity target, Vec3 origin, float damage) {
        CrystallixShard shard = new CrystallixShard(Foom.CRYSTALLIX_SHARD.get(), level);
        Vec3 direction = target.getBoundingBox().getCenter().subtract(origin);
        shard.defenseTarget = target.getUUID();
        shard.defenseDamage = damage;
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
    protected Item getDefaultItem() {
        return Foom.SMALL_MAGIC_CRYSTAL.get();
    }

    @Override
    protected boolean canHitEntity(Entity target) {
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
        if (!level().isClientSide()) {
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
        if (!level().isClientSide()) {
            discard();
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide() && tickCount >= MAX_AGE) {
            discard();
        }
    }
}

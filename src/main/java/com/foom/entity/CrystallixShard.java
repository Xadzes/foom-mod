package com.foom.entity;

import com.foom.Foom;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

public final class CrystallixShard extends ThrowableItemProjectile {
    static final float DAMAGE = 3.0F;
    static final float SPEED = 1.15F;
    private static final int MAX_AGE = 40;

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
        return !(target instanceof Crystallix) && super.canHitEntity(target);
    }

    @Override
    protected void onHitEntity(EntityHitResult hit) {
        super.onHitEntity(hit);
        if (!level().isClientSide() && !(hit.getEntity() instanceof Crystallix)) {
            hit.getEntity().hurt(damageSources().thrown(this, getOwner()), DAMAGE);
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

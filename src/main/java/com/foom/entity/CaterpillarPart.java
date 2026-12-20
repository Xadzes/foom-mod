package com.foom.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.entity.PartEntity;

final class CaterpillarPart extends PartEntity<Caterpillar> {
    private final int segment;

    CaterpillarPart(Caterpillar parent, int segment) {
        super(parent);
        this.segment = segment;
        refreshDimensions();
        collapseInactiveBox(position());
    }

    void follow(Vec3 previous, Vec3 position) {
        xOld = previous.x;
        yOld = previous.y;
        zOld = previous.z;
        setPos(position.x, position.y, position.z);
        collapseInactiveBox(position);
    }

    private boolean isActive() {
        return segment < getParent().getSegmentCount();
    }

    private void collapseInactiveBox(Vec3 position) {
        if (!isActive()) {
            setBoundingBox(new AABB(position, position));
        }
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        var parent = getParent();
        if (parent == null) return EntityDimensions.fixed(Caterpillar.HEAD_WIDTH, 1.96F);
        float scale = parent.segmentSize(segment);
        return EntityDimensions.fixed(Caterpillar.HEAD_WIDTH * scale * parent.genome().body().width, 1.96F * scale);
    }

    @Override
    public boolean isPickable() {
        return isActive() && getParent().isPickable();
    }

    @Override
    public boolean isAttackable() {
        return isActive() && super.isAttackable();
    }

    @Override
    public boolean is(Entity entity) {
        return entity == this || entity == getParent();
    }

    @Override
    public InteractionResult interactAt(Player player, Vec3 hit, InteractionHand hand) {
        if (isActive() && getParent().saleTier() > 0) return FoomMerchant.select(getParent(), player, hand);
        if (!isActive()) return InteractionResult.PASS;
        InteractionResult bed = CaterpillarFurBed.interact(getParent(), segment, player, hand);
        if (bed.consumesAction()) return bed;
        return getParent().getCargoModuleType(segment) == null
                ? CaterpillarInteractions.pet(getParent(), player, hand) : InteractionResult.PASS;
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (!isActive()) {
            return InteractionResult.PASS;
        }
        InteractionResult result = getParent().equipment().interactWithCargo(segment, player, hand);
        if (result.consumesAction()) {
            return result;
        }
        InteractionResult bed = CaterpillarFurBed.interact(getParent(), segment, player, hand);
        if (bed.consumesAction()) return bed;
        return getParent().interact(player, hand);
    }

    @Override
    public boolean hurt(DamageSource source, float damage) {
        return isActive() && getParent().hurt(source, damage);
    }

    @Override
    public ItemStack getPickResult() {
        return isActive() ? getParent().getPickResult() : null;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {}

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}
}

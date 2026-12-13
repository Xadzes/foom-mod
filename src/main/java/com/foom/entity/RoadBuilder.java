package com.foom.entity;

import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Transient physical worker. The road owns its identity and position across chunk unloads. */
public final class RoadBuilder extends Caterpillar {
    public RoadBuilder(EntityType<? extends RoadBuilder> type, Level level) {
        super(type, level);
        var base = CaterpillarGenome.DEFAULT;
        setGenome(new CaterpillarGenome(CaterpillarElement.EARTH, base.lineage(), base.bodyGene(), base.form(),
                base.mutations(), 1, base.pattern(), base.glowColor(), base.eyeColor()));
        setAppearance(CaterpillarVariant.SAND, 0);
        setSegmentCounts(4, 4);
        setCustomName(Component.literal("Зодчий"));
        setNoAi(true);
        setNoGravity(true);
        setPersistenceRequired();
        noPhysics = true; // Oversized body straddles the verifiable caravan corridor.
    }

    @Override public float getScale() { return 3F; }
    @Override public boolean isPushable() { return false; }
    @Override public boolean isFood(ItemStack stack) { return false; }
    @Override public boolean canMate(Animal other) { return false; }
    @Override public boolean canFallInLove() { return false; }
    @Override public boolean canBeLeashed() { return false; }
    @Override public InteractionResult interactAt(Player player, Vec3 pos, InteractionHand hand) { return InteractionResult.FAIL; }
    @Override public InteractionResult mobInteract(Player player, InteractionHand hand) { return InteractionResult.FAIL; }
    @Override public void travel(Vec3 input) { setDeltaMovement(Vec3.ZERO); }
}

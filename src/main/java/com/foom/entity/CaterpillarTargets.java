package com.foom.entity;

import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

final class CaterpillarTargets {
    private CaterpillarTargets() {}

    static boolean hostile(Caterpillar mount, LivingEntity target) {
        if (target == mount || !target.isAlive() || target.isSpectator() || target.isPassengerOfSameVehicle(mount)
                || target == mount.getOwner() || mount.isAlliedTo(target)
                || mount.getOwner() != null && mount.getOwner().isAlliedTo(target)) return false;
        if (BanditRaids.isBandit(mount)) return banditHostile(target);
        if (com.foom.caravan.CaravanTravel.isCaravanMember(target)) return false;
        if (BanditRaids.isBandit(target)) return true;
        if (target instanceof TamableAnimal pet && pet.isTame()) return false;
        if (target instanceof Player player) {
            return !mount.isTame() && mount.hasBombardierOrgan() && !player.isCreative();
        }
        return target instanceof Enemy || threatensOwner(mount, target);
    }

    static boolean threatensOwner(Caterpillar mount, LivingEntity target) {
        var owner = mount.getOwner();
        return owner != null && (target instanceof Mob mob && mob.getTarget() == owner
                || owner.getLastHurtByMob() == target && owner.tickCount - owner.getLastHurtByMobTimestamp() <= 100);
    }

    static List<LivingEntity> nearby(Caterpillar mount, Vec3 center, double radius) {
        return nearby(mount, center, radius, target -> hostile(mount, target));
    }

    static List<LivingEntity> nearby(Caterpillar mount, Vec3 center, double radius, Predicate<LivingEntity> hostile) {
        var targets = mount.level().getEntitiesOfClass(LivingEntity.class, AABB.ofSize(center, radius * 2, radius * 2, radius * 2),
                target -> hostile.test(target) && center.distanceToSqr(target.getBoundingBox().getCenter()) <= radius * radius);
        targets.sort(Comparator.<LivingEntity>comparingInt(target -> threatensOwner(mount, target) ? 0
                : Crystallix.isCrystallix(target) ? 1 : 2).thenComparingDouble(target -> center.distanceToSqr(target.position())));
        return targets;
    }

    static boolean clear(Caterpillar mount, Vec3 from, LivingEntity target) {
        Vec3 to = target.getBoundingBox().getCenter();
        return loaded(mount.level(), from, to)
                && mount.level().clip(new ClipContext(from, to,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mount)).getType() == HitResult.Type.MISS;
    }

    static boolean turretHostile(Caterpillar mount, LivingEntity target) {
        return (BanditRaids.isBandit(mount) || !(target instanceof Player)) && hostile(mount, target);
    }

    static boolean banditHostile(LivingEntity target) {
        return target.isAlive() && !target.isSpectator() && !BanditRaids.isBandit(target)
                && (target instanceof Player player && !player.isCreative()
                    || com.foom.caravan.CaravanTravel.isCaravanMember(target));
    }

    static boolean loaded(Level level, Vec3 from, Vec3 to) {
        return level.hasChunksAt(BlockPos.containing(Math.min(from.x, to.x), Math.min(from.y, to.y), Math.min(from.z, to.z)),
                BlockPos.containing(Math.max(from.x, to.x), Math.max(from.y, to.y), Math.max(from.z, to.z)));
    }

    static boolean visibleToCrystallix(Mob observer, LivingEntity target, double range) {
        return !(target instanceof Caterpillar foom) || !foom.isCamouflaged()
                || observer.distanceToSqr(target) <= range * range * 0.25;
    }
}

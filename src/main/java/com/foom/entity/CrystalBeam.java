package com.foom.entity;

import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

final class CrystalBeam {
    record Impact(Vec3 end, @Nullable LivingEntity entity) {}

    static BlockHitResult clip(ServerLevel level, LivingEntity source, Vec3 from, Vec3 to) {
        return level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, source));
    }

    static Impact trace(ServerLevel level, LivingEntity source, Vec3 from, Vec3 to, double radius) {
        BlockHitResult block = clip(level, source, from, to);
        Vec3 end = block.getType() == HitResult.Type.MISS ? to : block.getLocation();
        double nearest = from.distanceToSqr(end);
        LivingEntity first = null;
        var search = new AABB(from, end).inflate(radius);
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, search,
                candidate -> candidate.isAlive() && candidate != source)) {
            var intersection = entity.getBoundingBox().inflate(radius).clip(from, end);
            if (intersection.isEmpty()) continue;
            Vec3 point = intersection.get();
            double distance = from.distanceToSqr(point);
            if (distance < nearest) {
                nearest = distance;
                end = point;
                first = entity;
            }
        }
        return new Impact(end, first);
    }

    static void putPoint(CompoundTag tag, String key, Vec3 point) {
        CompoundTag coordinates = new CompoundTag();
        coordinates.putDouble("x", point.x);
        coordinates.putDouble("y", point.y);
        coordinates.putDouble("z", point.z);
        tag.put(key, coordinates);
    }

    private CrystalBeam() {}
}

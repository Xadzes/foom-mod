package com.foom.entity;

import com.foom.Foom;
import com.foom.economy.FoomEconomy;
import com.foom.equipment.TurretWeapon;
import java.util.HashMap;
import java.util.Optional;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;
import org.joml.Vector3f;

final class ElementalTurretAttacks {
    static final int FIRE_TICKS = TurretWeapon.FIRE.durationTicks;
    private static final double FIRE_COSINE = Math.cos(Math.toRadians(22.5));
    private static final double FIRE_SPREAD = Math.tan(Math.toRadians(22.5));
    private static final double BUBBLE_RADIUS = 0.36;
    private static final double BURST_RADIUS = 2;
    private static final double BUBBLE_SPEED = 1;
    private static final int LIFT_TICKS = 40;
    private static final int EARTH_PELLETS = 5;
    private static final double EARTH_SPREAD = Math.tan(Math.toRadians(15));
    private static final ResourceKey<DamageType> EARTH_DAMAGE =
            ResourceKey.create(Registries.DAMAGE_TYPE, FoomEconomy.id("earth_shrapnel"));
    private static final BlockParticleOption STONE_CHIP =
            new BlockParticleOption(ParticleTypes.BLOCK, Blocks.TUFF.defaultBlockState());
    private static final DustParticleOptions EARTH_SPARK =
            new DustParticleOptions(new Vector3f(1.0F, 0.68F, 0.22F), 0.7F);

    private ElementalTurretAttacks() {}

    static void fire(ServerLevel level, Caterpillar mount, Vec3 origin, Vec3 forward, int tick) {
        var weapon = TurretWeapon.FIRE;
        if (tick % TurretWeapon.FIRE.damageInterval == 0) {
            for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class,
                    AABB.ofSize(origin, weapon.range * 2, weapon.range * 2, weapon.range * 2),
                    candidate -> CaterpillarTargets.turretHostile(mount, candidate))) {
                Vec3 offset = target.getBoundingBox().getCenter().subtract(origin);
                double distance = offset.length();
                if (distance <= weapon.range && offset.dot(forward) >= distance * FIRE_COSINE
                        && CaterpillarTargets.clear(mount, origin, target)
                        && target.hurt(mount.damageSources().mobAttack(mount), weapon.damage)) {
                    target.igniteForSeconds(4);
                }
            }
        }
        if (tick % 12 == 1) {
            level.playSound(null, origin.x, origin.y, origin.z, SoundEvents.FIRECHARGE_USE,
                    mount.getSoundSource(), 0.45F, 0.75F);
        }
        if (tick % 4 != 1) return;
        Vec3 right = forward.cross(new Vec3(0, 1, 0)).normalize();
        Vec3 up = right.cross(forward);
        for (int ray = 0; ray < 4; ray++) {
            double angle = level.random.nextDouble() * Math.TAU;
            double spread = FIRE_SPREAD * Math.sqrt(level.random.nextDouble());
            Vec3 direction = forward.add(right.scale(Math.cos(angle) * spread))
                    .add(up.scale(Math.sin(angle) * spread)).normalize();
            Vec3 end = origin.add(direction.scale(weapon.range));
            if (!CaterpillarTargets.loaded(level, origin, end)) continue;
            var hit = level.clip(new ClipContext(origin, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mount));
            double length = origin.distanceTo(hit.getLocation());
            for (double distance = 0.5; distance < length; distance += 1.15) {
                Vec3 particle = origin.add(direction.scale(distance));
                level.sendParticles(ray == 0 ? ParticleTypes.SMALL_FLAME : ParticleTypes.FLAME,
                        particle.x, particle.y, particle.z, 1, 0, 0, 0, 0.01);
            }
        }
    }

    static void earth(ServerLevel level, Caterpillar mount, Vec3 origin, Vec3 forward) {
        var weapon = TurretWeapon.EARTH;
        var hits = new HashMap<LivingEntity, Integer>();
        Vec3 right = forward.cross(new Vec3(0, 1, 0)).normalize();
        Vec3 up = right.cross(forward);
        level.playSound(null, origin.x, origin.y, origin.z, SoundEvents.DEEPSLATE_BREAK,
                mount.getSoundSource(), 0.9F, 0.65F + level.random.nextFloat() * 0.2F);
        level.sendParticles(EARTH_SPARK, origin.x, origin.y, origin.z, 7, 0.12, 0.12, 0.12, 0.025);
        level.sendParticles(STONE_CHIP, origin.x, origin.y, origin.z, 7, 0.11, 0.11, 0.11, 0.08);
        double phase = level.random.nextDouble() * Math.TAU;
        for (int pellet = 0; pellet < EARTH_PELLETS; pellet++) {
            double angle = phase + Math.TAU * pellet / (EARTH_PELLETS - 1);
            double spread = pellet == 0 ? 0 : EARTH_SPREAD * (0.55 + 0.45 * level.random.nextDouble());
            Vec3 direction = forward.add(right.scale(Math.cos(angle) * spread))
                    .add(up.scale(Math.sin(angle) * spread)).normalize();
            Vec3 end = origin.add(direction.scale(weapon.range));
            if (!CaterpillarTargets.loaded(level, origin, end)) continue;
            var impact = CrystalBeam.trace(level, mount, origin, end, 0.06);
            Vec3 point = impact.end();
            double length = origin.distanceTo(point);
            for (double distance = 0.45; distance < length; distance += 1.35) {
                Vec3 chip = origin.add(direction.scale(distance));
                level.sendParticles(STONE_CHIP, chip.x, chip.y, chip.z, 1, 0, 0, 0, 0.035);
            }
            if (length < weapon.range - 0.01) {
                level.sendParticles(EARTH_SPARK, point.x, point.y, point.z, 2, 0.05, 0.05, 0.05, 0.01);
                level.sendParticles(STONE_CHIP, point.x, point.y, point.z, 3, 0.07, 0.07, 0.07, 0.035);
                level.playSound(null, point.x, point.y, point.z, SoundEvents.TUFF_HIT, mount.getSoundSource(), 0.24F, 1.15F);
            }
            if (impact.entity() != null && CaterpillarTargets.turretHostile(mount, impact.entity())) {
                hits.merge(impact.entity(), 1, Integer::sum);
            }
        }
        if (!hits.isEmpty()) {
            var type = level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(EARTH_DAMAGE);
            var source = new DamageSource(type, mount);
            hits.forEach((target, pellets) -> target.hurt(source, weapon.damage * pellets / EARTH_PELLETS));
        }
    }

    static Bubble tickBubble(ServerLevel level, Caterpillar mount, Bubble bubble) {
        Vec3 from = bubble.position;
        double step = Math.min(BUBBLE_SPEED, bubble.remaining);
        Vec3 to = from.add(bubble.direction.scale(step));
        if (!CaterpillarTargets.loaded(level, from, to)) return null;
        var block = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mount));
        boolean blocked = block.getType() != HitResult.Type.MISS;
        Vec3 impact = blocked ? block.getLocation() : to;
        double nearest = from.distanceToSqr(impact);
        LivingEntity direct = null;
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class,
                new AABB(from, impact).inflate(BUBBLE_RADIUS), candidate -> CaterpillarTargets.turretHostile(mount, candidate))) {
            AABB bounds = target.getBoundingBox().inflate(BUBBLE_RADIUS);
            Optional<Vec3> intersection = bounds.contains(from) ? Optional.of(from) : bounds.clip(from, impact);
            if (intersection.isPresent() && from.distanceToSqr(intersection.get()) < nearest
                    && CaterpillarTargets.clear(mount, intersection.get(), target)) {
                impact = intersection.get();
                nearest = from.distanceToSqr(impact);
                direct = target;
            }
        }
        if (direct != null || blocked || step >= bubble.remaining) {
            if (blocked && direct == null) impact = impact.subtract(bubble.direction.scale(0.001));
            burst(level, mount, impact, direct);
            return null;
        }
        level.sendParticles(Foom.TURRET_BUBBLE.get(), from.x, from.y, from.z, 0,
                bubble.direction.x * step, bubble.direction.y * step, bubble.direction.z * step, 1);
        return new Bubble(to, bubble.direction, bubble.remaining - step);
    }

    private static void burst(ServerLevel level, Caterpillar mount, Vec3 center, LivingEntity direct) {
        level.playSound(null, center.x, center.y, center.z, SoundEvents.BUBBLE_COLUMN_BUBBLE_POP,
                mount.getSoundSource(), 1, 0.75F);
        level.sendParticles(ParticleTypes.SPLASH, center.x, center.y, center.z, 24, 0.5, 0.5, 0.5, 0.1);
        level.sendParticles(ParticleTypes.BUBBLE_POP, center.x, center.y, center.z, 18, 0.45, 0.45, 0.45, 0.03);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class,
                AABB.ofSize(center, BURST_RADIUS * 2, BURST_RADIUS * 2, BURST_RADIUS * 2),
                candidate -> CaterpillarTargets.turretHostile(mount, candidate))) {
            Vec3 offset = target.getBoundingBox().getCenter().subtract(center);
            if (offset.lengthSqr() > BURST_RADIUS * BURST_RADIUS || !CaterpillarTargets.clear(mount, center, target)
                    || !target.hurt(mount.damageSources().mobAttack(mount), TurretWeapon.WATER.damage)) continue;
            target.knockback(0.85, -offset.x, -offset.z);
            if (target == direct && canLift(target)) {
                target.addEffect(new MobEffectInstance(Foom.BUBBLE_LIFT, LIFT_TICKS, 0, false, false), mount);
            }
        }
    }

    static boolean canLift(LivingEntity target) {
        return target.getBbWidth() <= 1.0F && target.getBbHeight() <= 1.5F
                && !target.getType().is(Tags.EntityTypes.BOSSES) && !target.isPassenger() && !target.isVehicle();
    }

    static void bubbleParticles(ServerLevel level, Vec3 center, double radius) {
        for (int index = 0; index < 12; index++) {
            double y = 1 - (index + 0.5) / 6;
            double angle = index * 2.4 + level.getGameTime() * 0.18;
            double ring = Math.sqrt(1 - y * y) * radius;
            level.sendParticles(ParticleTypes.DOLPHIN, center.x + Math.cos(angle) * ring,
                    center.y + y * radius, center.z + Math.sin(angle) * ring, 1, 0, 0, 0, 0);
        }
    }

    record Bubble(Vec3 position, Vec3 direction, double remaining) {}
}

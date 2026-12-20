package com.foom.entity;

import com.foom.equipment.TurretWeapon;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** One transient shot or field per active socket. The controller owns energy and cooldown. */
final class ArmamentAttack {
    private final TurretWeapon weapon;
    private final LivingEntity target;
    private final Vec3 aim;
    private Vec3 point;
    private double remaining;
    private int age;

    ArmamentAttack(TurretWeapon weapon, LivingEntity target, Vec3 origin) {
        this.weapon = weapon;
        this.target = target;
        this.aim = target.getBoundingBox().getCenter();
        this.point = origin;
        this.remaining = weapon.range;
    }

    boolean tick(ServerLevel level, Caterpillar mount, Vec3 muzzle) {
        boolean valid = target.level() == level && CaterpillarTargets.turretHostile(mount, target);
        Vec3 center = valid ? target.getBoundingBox().getCenter() : aim;
        boolean track = age == 0 || weapon == TurretWeapon.VAMPIRE || weapon == TurretWeapon.DEVOURER;
        boolean visible = track && valid && muzzle.distanceToSqr(center) <= weapon.range * weapon.range
                && CaterpillarTargets.clear(mount, muzzle, target);
        if (age == 0 && !visible) return false;
        switch (weapon) {
            case SPEAR -> {
                Vec3 end = muzzle.add(aim.subtract(muzzle).normalize().scale(weapon.range));
                if (!CaterpillarTargets.loaded(level, muzzle, end)) end = aim;
                end = CrystalBeam.clip(level, mount, muzzle, end).getLocation();
                trail(level, muzzle, end);
                for (var enemy : level.getEntitiesOfClass(LivingEntity.class, new AABB(muzzle, end).inflate(.3),
                        e -> CaterpillarTargets.turretHostile(mount, e))) {
                    if (enemy.getBoundingBox().inflate(.2).clip(muzzle, end).isPresent()
                            && CaterpillarTargets.clear(mount, muzzle, enemy)) hit(mount, enemy, weapon.damage);
                }
                return false;
            }
            case DISCHARGE, CASCADE -> {
                var visited = new java.util.HashSet<LivingEntity>();
                LivingEntity next = target;
                for (int i = 0; next != null && i < (weapon == TurretWeapon.CASCADE ? 4 : 1); i++) {
                    Vec3 to = next.getBoundingBox().getCenter();
                    trail(level, point, to);
                    hit(mount, next, weapon.damage);
                    visited.add(next);
                    point = to;
                    if (weapon == TurretWeapon.CASCADE && i < 3)
                        next = CaterpillarTargets.nearby(mount, to, 5, e -> !visited.contains(e)
                                && CaterpillarTargets.turretHostile(mount, e) && CaterpillarTargets.clear(mount, to, e))
                                .stream().findFirst().orElse(null);
                }
                return false;
            }
            case VAMPIRE, PARASITE -> {
                if (!valid || weapon == TurretWeapon.VAMPIRE && !visible) return false;
                if (weapon == TurretWeapon.VAMPIRE && age % 3 == 0 || age == 0) trail(level, muzzle, center);
                if (age % 5 == 0) level.sendParticles(ParticleTypes.WITCH, center.x, center.y, center.z, 3, .2,.2,.2,0);
                if (age % weapon.damageInterval == 0) {
                    float hp = target.getHealth();
                    if (hit(mount, target, weapon.damage) && weapon == TurretWeapon.VAMPIRE)
                        mount.heal(Math.min(1, Math.max(0, hp - target.getHealth()) * .25F));
                }
            }
            case WHIRLPOOL, DEVOURER, VOLCANO, ABSOLUTE_ZERO, THUNDERER, CATACLYSM -> {
                if (weapon == TurretWeapon.VOLCANO && age < 10) {
                    double t = (age + 1) / 10.0;
                    Vec3 next = muzzle.lerp(aim, t).add(0, 16*t*(1-t), 0);
                    if (!CaterpillarTargets.loaded(level, point, next)) return false;
                    var clip = CrystalBeam.clip(level, mount, point, next);
                    trail(level, point, clip.getLocation());
                    point = clip.getLocation();
                    if (clip.getType() == HitResult.Type.MISS && ++age < 10) return true;
                    age = 10;
                } else if (age == 0) {
                    point = aim;
                    if (weapon == TurretWeapon.THUNDERER) {
                        var sky = point.add(0, 12, 0);
                        if (!CaterpillarTargets.loaded(level, point, sky)) return false;
                        trail(level, CrystalBeam.clip(level, mount, point, sky).getLocation(), point);
                    } else trail(level, muzzle, aim);
                }
                if (weapon == TurretWeapon.DEVOURER && visible) point = center;
                if (!level.hasChunkAt(net.minecraft.core.BlockPos.containing(point))) return false;
                int phase = weapon == TurretWeapon.VOLCANO ? age - 10 : age;
                if (phase == 0 || phase % 4 == 0 && weapon == TurretWeapon.WHIRLPOOL
                        || phase % 2 == 0 && weapon == TurretWeapon.DEVOURER
                        || phase % 20 == 0 && weapon == TurretWeapon.VOLCANO) field(level, mount, phase);
                return ++age < weapon.durationTicks + (weapon == TurretWeapon.VOLCANO ? 10 : 0);
            }
            default -> {
                Vec3 direction = weapon == TurretWeapon.SPUTNIK && valid ? center : aim;
                double step = Math.min(remaining, Math.min(2, point.distanceTo(direction)));
                if (step < .001) return false;
                Vec3 next = point.add(direction.subtract(point).normalize().scale(step));
                if (!CaterpillarTargets.loaded(level, point, next)) return false;
                var impact = CrystalBeam.trace(level, mount, point, next, .16);
                trail(level, point, impact.end());
                if (impact.entity() != null) {
                    if (CaterpillarTargets.turretHostile(mount, impact.entity()))
                        impact(mount, impact.entity(), next.subtract(point));
                    return false;
                }
                if (impact.end().distanceToSqr(next) > .0001) return false;
                remaining -= step;
                point = next;
                return remaining > .001 && ++age < 20;
            }
        }
        return ++age < weapon.durationTicks;
    }

    private void impact(Caterpillar mount, LivingEntity enemy, Vec3 travel) {
        float bonus = weapon == TurretWeapon.ICICLE && enemy.isFullyFrozen() ? 4 : 0;
        if (!hit(mount, enemy, weapon.damage + bonus)) return;
        switch (weapon) {
            case HAMMER -> enemy.knockback(1.6, -travel.x, -travel.z);
            case SPARK -> enemy.setRemainingFireTicks(Math.min(160, Math.max(0, enemy.getRemainingFireTicks()) + 45));
            case DROP -> {
                enemy.clearFire();
                enemy.getPersistentData().putLong("FoomWetUntil", mount.level().getGameTime()+80);
                slow(enemy, 40, 0);
            }
            case CRYOSTASIS -> {
                if (enemy.canFreeze()) {
                    enemy.setTicksFrozen(Math.min(enemy.getTicksRequiredToFreeze()+60, enemy.getTicksFrozen()+120));
                    slow(enemy, 70, enemy.isFullyFrozen() ? 5 : 1);
                }
            }
            default -> {}
        }
    }

    private void field(ServerLevel level, Caterpillar mount, int phase) {
        double radius = weapon == TurretWeapon.DEVOURER ? 3 : 4;
        if (weapon == TurretWeapon.DEVOURER) {
            for (var p : level.getEntitiesOfClass(Projectile.class, AABB.ofSize(point, 6, 6, 6))) {
                if (p.getOwner() instanceof LivingEntity shooter && CaterpillarTargets.turretHostile(mount, shooter)
                        && p.distanceToSqr(point) <= 9 && CaterpillarTargets.loaded(level, point, p.position())
                        && CrystalBeam.clip(level, mount, point, p.position()).getType() == HitResult.Type.MISS) p.discard();
            }
        }
        if (phase % 4 == 0) level.sendParticles(particle(), point.x, point.y, point.z, 14, radius*.45, .45, radius*.45, .04);
        if (weapon == TurretWeapon.DEVOURER && phase % 10 != 0) return;
        for (var enemy : CaterpillarTargets.nearby(mount, point, radius,
                e -> CaterpillarTargets.turretHostile(mount, e) && CaterpillarTargets.clear(mount, point, e))) {
            if (weapon == TurretWeapon.CATACLYSM && !enemy.onGround()) continue;
            if (weapon == TurretWeapon.WHIRLPOOL) {
                var pull = point.subtract(enemy.getBoundingBox().getCenter()).normalize().scale(.32);
                enemy.push(pull.x, .035, pull.z);
                if (phase != 0) continue;
            }
            if (weapon.damageInterval > 0 && phase % weapon.damageInterval != 0) continue;
            if (!hit(mount, enemy, weapon.damage)) continue;
            switch (weapon) {
                case VOLCANO -> enemy.igniteForSeconds(3);
                case ABSOLUTE_ZERO -> {
                    if (enemy.canFreeze()) {
                        enemy.setTicksFrozen(enemy.getTicksRequiredToFreeze()+80);
                        slow(enemy, 40, 6);
                    }
                }
                case CATACLYSM -> enemy.push(0,.55,0);
                default -> {}
            }
        }
    }

    private static void slow(LivingEntity target, int ticks, int strength) {
        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, ticks, strength));
    }

    private boolean hit(Caterpillar mount, LivingEntity enemy, float damage) {
        if (weapon.element.equals("lightning") && enemy.getPersistentData().getLong("FoomWetUntil") > mount.level().getGameTime())
            damage += 1;
        return enemy.hurt(mount.damageSources().mobAttack(mount), damage);
    }

    private net.minecraft.core.particles.SimpleParticleType particle() {
        return switch (weapon.element) {
            case "earth" -> ParticleTypes.CRIT;
            case "fire" -> ParticleTypes.FLAME;
            case "ice" -> ParticleTypes.SNOWFLAKE;
            case "lightning" -> ParticleTypes.ELECTRIC_SPARK;
            case "water" -> ParticleTypes.SPLASH;
            case "darkness" -> ParticleTypes.WITCH;
            default -> ParticleTypes.END_ROD;
        };
    }

    private void trail(ServerLevel level, Vec3 from, Vec3 to) {
        int count = Math.min(28, 1 + (int)(from.distanceTo(to)*1.5));
        for (int i = 1; i <= count; i++) {
            Vec3 p = from.lerp(to, (double)i/count);
            level.sendParticles(particle(), p.x,p.y,p.z,1,.025,.025,.025,0);
        }
    }
}

package com.foom.entity;

import java.util.Comparator;
import java.util.EnumSet;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

final class CaterpillarDefense {
    private static final int SCAN_PERIOD = 10;
    private static final int HORN_CHARGE_TIME = 6;
    private static final double HORN_RANGE = 12.0;
    private static final double GUARDIAN_RANGE = 3.0;
    private static final double HERD_RANGE = 12.0;
    private final Caterpillar mount;
    private final boolean guardian;
    @Nullable
    private LivingEntity threat;
    @Nullable
    private LivingEntity chargingTarget;
    private long nextScan;
    private long nextAttack;
    private long releaseAt;

    CaterpillarDefense(Caterpillar mount) {
        this.mount = mount;
        guardian = mount instanceof BoneGuardianFoom;
    }

    boolean defending() {
        return hasThreat() && guardian;
    }

    boolean hasThreat() { return threat != null && threat.isAlive(); }

    void tick(ServerLevel level) {
        long now = level.getGameTime();
        if (now >= nextScan) {
            nextScan = now + SCAN_PERIOD;
            double radius = guardian ? 20.0 : HORN_RANGE;
            LivingEntity owner = mount.getOwner();
            var bounds = mount.getBoundingBox().inflate(radius);
            Crystallix groundThreat = level.getEntitiesOfClass(Crystallix.class, bounds,
                            enemy -> mount.distanceToSqr(enemy) <= radius * radius && isThreat(enemy, owner))
                    .stream().min(Comparator.comparingDouble(mount::distanceToSqr)).orElse(null);
            FlyingCrystallix flyingThreat = level.getEntitiesOfClass(FlyingCrystallix.class, bounds,
                            enemy -> mount.distanceToSqr(enemy) <= radius * radius && isThreat(enemy, owner))
                    .stream().min(Comparator.comparingDouble(mount::distanceToSqr)).orElse(null);
            if (groundThreat == null) {
                threat = flyingThreat;
            } else if (flyingThreat == null || mount.distanceToSqr(groundThreat) <= mount.distanceToSqr(flyingThreat)) {
                threat = groundThreat;
            } else {
                threat = flyingThreat;
            }
            if (threat == null && guardian && mount.isTame()) {
                threat = level.getEntitiesOfClass(Mob.class, mount.getBoundingBox().inflate(HORN_RANGE),
                                enemy -> isThreat(enemy, owner))
                        .stream().min(Comparator.comparingDouble(mount::distanceToSqr)).orElse(null);
            }
        }
        if (threat == null || !isThreat(threat, mount.getOwner())) {
            threat = null;
            cancelCharge();
            return;
        }

        if (!guardian || now + HORN_CHARGE_TIME < nextAttack) {
            cancelCharge();
            return;
        }
        if (meleeInReach(threat)) {
            cancelCharge();
            if (now >= nextAttack) {
                mount.doHurtTarget(threat);
                mount.abilities().reveal();
                nextAttack = now + CaterpillarStats.defenseCooldown(mount);
            }
            return;
        }
        if (!shotInReach(threat)) {
            cancelCharge();
            return;
        }
        if (chargingTarget != threat) {
            chargingTarget = threat;
            mount.setHornsCharged(true);
            releaseAt = Math.max(now + HORN_CHARGE_TIME, nextAttack);
            if (guardian) mount.playSound(net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_RESONATE, 0.38F, 0.64F);
        } else if (now >= releaseAt) {
            Vec3 origin = shotOrigin();
            cancelCharge();
            float damage = CaterpillarStats.defenseShotDamage(mount);
            boolean fired = mount.isTame()
                    ? CrystallixShard.fireGuardianVolley(level, mount, threat, origin, damage)
                    : CrystallixShard.fireDefense(level, mount, threat, origin, damage);
            if (fired) {
                mount.abilities().reveal();
                int cooldown = CaterpillarStats.defenseCooldown(mount);
                nextAttack = now + (mount.isTame() ? cooldown / 2 : cooldown);
                if (mount instanceof BoneGuardianFoom stinger) {
                    stinger.shotReleased();
                    level.playSound(null, origin.x, origin.y, origin.z, net.minecraft.sounds.SoundEvents.CROSSBOW_SHOOT,
                            mount.getSoundSource(), 0.52F, 0.77F);
                }
            }
        }
    }

    private boolean isThreat(LivingEntity enemy, @Nullable LivingEntity owner) {
        if (!enemy.isAlive() || enemy.level() != mount.level()) {
            return false;
        }
        if (!Crystallix.isCrystallix(enemy)) {
            return guardian && mount.isTame() && mount.distanceToSqr(enemy) <= HORN_RANGE * HORN_RANGE
                    && mount.canAttack(enemy) && CaterpillarTargets.hostile(mount, enemy)
                    && (CaterpillarTargets.threatensOwner(mount, enemy)
                    || enemy instanceof Mob mob && (mob.getTarget() == mount || allied(mob.getTarget()))
                    || recentlyHurtBy(mount, enemy));
        }
        double radius = guardian ? 20.0 : HORN_RANGE;
        if (mount.distanceToSqr(enemy) > radius * radius || !mount.canAttack(enemy)) {
            return false;
        }
        if (guardian && !mount.isTame()) {
            LivingEntity leader = ((BoneGuardianFoom) mount).leader();
            if (leader == null || enemy.distanceToSqr(leader) <= 24.0 * 24.0) {
                return true;
            }
        }
        LivingEntity target = enemy instanceof Mob mob ? mob.getTarget() : null;
        return target == mount || owner != null && target == owner || allied(target)
                || recentlyHurtBy(mount, enemy) || owner != null && recentlyHurtBy(owner, enemy);
    }

    private boolean allied(@Nullable LivingEntity target) {
        if (!(target instanceof Caterpillar ally) || !ally.isAlive() || mount.distanceToSqr(ally) > HERD_RANGE * HERD_RANGE) {
            return false;
        }
        return mount.isTame() ? mount.getOwnerUUID() != null && mount.getOwnerUUID().equals(ally.getOwnerUUID()) : !ally.isTame();
    }

    private static boolean recentlyHurtBy(LivingEntity ally, LivingEntity enemy) {
        return ally.getLastHurtByMob() == enemy && ally.tickCount - ally.getLastHurtByMobTimestamp() <= 100;
    }

    private boolean meleeInReach(LivingEntity enemy) {
        return mount.distanceToSqr(enemy) <= GUARDIAN_RANGE * GUARDIAN_RANGE && clear(mount.getEyePosition(), enemy);
    }

    private Vec3 shotOrigin() {
        return guardian ? ((BoneGuardianFoom) mount).stingerMuzzle() : mount.getEyePosition();
    }

    private boolean shotInReach(LivingEntity enemy) {
        if (!Crystallix.isCrystallix(enemy)) return false;
        Vec3 origin = shotOrigin();
        double distance = guardian ? origin.distanceToSqr(enemy.getBoundingBox().getCenter()) : mount.distanceToSqr(enemy);
        return distance <= HORN_RANGE * HORN_RANGE && clear(origin, enemy);
    }

    private boolean clear(Vec3 start, LivingEntity enemy) {
        return mount.level().clip(new ClipContext(start, enemy.getBoundingBox().getCenter(),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mount)).getType() == HitResult.Type.MISS;
    }

    void cancelCharge() {
        chargingTarget = null;
        if (mount.areHornsCharged()) {
            mount.setHornsCharged(false);
        }
    }

    void save(CompoundTag tag) {
        long remaining = nextAttack - mount.level().getGameTime();
        if (remaining > 0) {
            tag.putInt("DefenseCooldown", (int) remaining);
        }
    }

    void load(CompoundTag tag) {
        nextAttack = mount.level().getGameTime() + Mth.clamp(tag.getInt("DefenseCooldown"), 0, 50);
        threat = null;
        nextScan = 0;
        cancelCharge();
    }

    static final class Movement extends Goal {
        private final Caterpillar mount;
        private int nextPath;

        Movement(Caterpillar mount) {
            this.mount = mount;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity target = mount.defense().threat;
            return !mount.isVehicle() && !mount.isOrderedToSit() && target != null
                    && mount.defense().isThreat(target, mount.getOwner());
        }

        @Override
        public void stop() {
            nextPath = 0;
            if (!mount.isVehicle()) {
                mount.getNavigation().stop();
            }
        }

        @Override
        public void tick() {
            CaterpillarDefense defense = mount.defense();
            LivingEntity target = defense.threat;
            if (target == null || mount.isVehicle()) {
                return;
            }
            if (defense.guardian) {
                mount.getLookControl().setLookAt(target);
                if (defense.meleeInReach(target) || defense.shotInReach(target)) {
                    mount.getNavigation().stop();
                    return;
                }
            }
            if (--nextPath > 0) {
                return;
            }
            nextPath = adjustedTickDelay(12);
            if (defense.guardian) {
                mount.getNavigation().moveTo(target, 1.0);
            } else {
                Vec3 escape = DefaultRandomPos.getPosAway(mount, 9, 4, target.position());
                if (escape != null) {
                    mount.getNavigation().moveTo(escape.x, escape.y, escape.z, 1.25);
                }
            }
        }
    }
}

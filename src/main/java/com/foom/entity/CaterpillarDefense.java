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
    private static final double SPIKE_RANGE = 2.5;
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
        return threat != null && threat.isAlive() && (canShoot() || spikes());
    }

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
        }
        if (threat == null || !isThreat(threat, mount.getOwner())) {
            threat = null;
            cancelCharge();
            return;
        }

        if (now + HORN_CHARGE_TIME < nextAttack || !canShoot() && now < nextAttack) {
            cancelCharge();
            return;
        }
        if (meleeInReach(threat)) {
            cancelCharge();
            if (now >= nextAttack) {
                mount.doHurtTarget(threat);
                nextAttack = now + CaterpillarStats.defenseCooldown(mount);
            }
            return;
        }
        if (!canShoot() || !shotInReach(threat)) {
            cancelCharge();
            return;
        }
        if (chargingTarget != threat) {
            chargingTarget = threat;
            mount.setHornsCharged(true);
            releaseAt = Math.max(now + HORN_CHARGE_TIME, nextAttack);
        } else if (now >= releaseAt) {
            cancelCharge();
            float damage = CaterpillarStats.defenseShotDamage(mount);
            if (CrystallixShard.fireDefense(level, mount, threat, shotOrigin(), damage)) {
                nextAttack = now + CaterpillarStats.defenseCooldown(mount);
            }
        }
    }

    private boolean isThreat(LivingEntity enemy, @Nullable LivingEntity owner) {
        if (!Crystallix.isCrystallix(enemy) || !enemy.isAlive() || enemy.level() != mount.level()) {
            return false;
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

    private boolean canFight() {
        return spikes() || canShoot();
    }

    private boolean spikes() {
        return !guardian && mount.hasVisualTrait(CaterpillarVisualTrait.SIDE_SPIKES);
    }

    private boolean canShoot() {
        return guardian || mount.hasVisualTrait(CaterpillarVisualTrait.CRYSTAL_HORNS);
    }

    private boolean meleeInReach(LivingEntity enemy) {
        double reach = guardian ? GUARDIAN_RANGE : SPIKE_RANGE;
        if (!guardian && !spikes()) {
            return false;
        }
        if (mount.distanceToSqr(enemy) <= reach * reach && clear(mount.getEyePosition(), enemy)) {
            return true;
        }
        if (spikes()) {
            for (int segment = 0; segment < mount.getSegmentCount(); segment++) {
                Vec3 part = mount.getSegmentPosition(segment, 1.0F);
                if (part.distanceToSqr(enemy.position()) <= reach * reach && clear(part.add(0, 1, 0), enemy)) {
                    return true;
                }
            }
        }
        return false;
    }

    private Vec3 shotOrigin() {
        return guardian ? ((BoneGuardianFoom) mount).stingerMuzzle() : mount.getEyePosition();
    }

    private boolean shotInReach(LivingEntity enemy) {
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
            if (defense.canFight()) {
                mount.getLookControl().setLookAt(target);
                if (defense.meleeInReach(target) || defense.canShoot() && defense.shotInReach(target)) {
                    mount.getNavigation().stop();
                    return;
                }
            }
            if (--nextPath > 0) {
                return;
            }
            nextPath = adjustedTickDelay(12);
            if (defense.canFight()) {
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

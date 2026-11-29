package com.foom.entity;

import static com.foom.entity.CaterpillarAbility.GLOW_TIPS;
import static com.foom.entity.CaterpillarAbility.SCANNER;
import static com.foom.entity.CaterpillarAbility.SYMBIONT;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

public final class CaterpillarAbilities {
    static final byte SCAN_PULSE = 71;
    static final byte HEAL_PULSE = 72;
    public static final byte CLAW_WINDUP = 73;
    public static final byte BOMB_WINDUP = 74;
    public static final byte ELECTRIC_PULSE = 75;
    public static final byte DIG_PULSE = 76;
    public static final byte JUMP_PULSE = 77;
    public static final byte LAND_PULSE = 78;
    public static final byte JUMP_PREPARE = 79;
    public static final byte SPRING_READY = 1;
    public static final byte SPRING_AIRBORNE = 2;
    public static final int SPRING_PREP_TICKS = 8;
    static final double SPRING_LIFT = 0.80;
    private static final int SPRING_COOLDOWN = CaterpillarAbility.SPRING_LEGS.interval();
    private static final int SCAN_COOLDOWN = SCANNER.interval();
    private static final int SCAN_DURATION = 200;
    private static final int SCAN_RADIUS = 48;
    private static final int HEAL_INTERVAL = SYMBIONT.interval();
    private static final int HEAL_RADIUS = 6;
    private final Caterpillar mount;
    private long nextScan;
    private long nextHeal;
    private int scanPulse = -100;
    private int healPulse = -100;
    private final int[] actionTicks = new int[JUMP_PREPARE - CLAW_WINDUP + 1];
    private long nextClaw, nextBomb, nextShock, nextJump;
    private long clawStrike, bombRelease;
    private LivingEntity bombTarget;
    private Player jumpingRider;
    private long springPhaseAt;
    private double springOriginY;
    private boolean rose;
    private int idleTicks;
    private float previousCamo, camo;

    CaterpillarAbilities(Caterpillar mount) {
        this.mount = mount;
        java.util.Arrays.fill(actionTicks, -100);
    }

    boolean activateScanner(Player player) {
        if (!(mount.level() instanceof ServerLevel level) || !mount.isAlive() || !mount.isOwner(player)
                || !mount.equipment().accessibleWhileRiding(player) || !mount.genome().supports(SCANNER)
                || level.getGameTime() < nextScan) return false;

        nextScan = level.getGameTime() + SCAN_COOLDOWN;
        for (Mob target : level.getEntitiesOfClass(Mob.class, mount.getBoundingBox().inflate(SCAN_RADIUS),
                mob -> mob.isAlive() && mob instanceof Enemy
                        && CaterpillarTargets.hostile(mount, mob)
                        && mount.distanceToSqr(mob) <= SCAN_RADIUS * SCAN_RADIUS)) {
            target.addEffect(new MobEffectInstance(MobEffects.GLOWING, SCAN_DURATION, 0, false, false), mount);
        }
        level.broadcastEntityEvent(mount, SCAN_PULSE);
        mount.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 0.55F, 1.23F);
        return true;
    }

    void tick(ServerLevel level) {
        long now = level.getGameTime();
        if (!mount.isNoAi() || mount.isVehicle()) tickCombat(level, now);
        tickCamouflage();
        tickSpring(level, now);
        if (!mount.genome().supports(SYMBIONT) || now < nextHeal) return;
        nextHeal = now + HEAL_INTERVAL;
        boolean healed = false;
        for (Caterpillar ally : level.getEntitiesOfClass(Caterpillar.class, mount.getBoundingBox().inflate(HEAL_RADIUS),
                this::needsHealing)) {
            float before = ally.getHealth();
            ally.heal(1);
            if (ally.getHealth() > before) {
                healed = true;
                level.sendParticles(ParticleTypes.HAPPY_VILLAGER, ally.getX(), ally.getY(0.70), ally.getZ(),
                        2, 0.28, 0.16, 0.28, 0);
            }
        }
        if (healed) level.broadcastEntityEvent(mount, HEAL_PULSE);
    }

    private void tickCombat(ServerLevel level, long now) {
        Vec3 head = mount.getBoundingBox().getCenter();
        if (clawStrike != 0 && now >= clawStrike) {
            clawStrike = 0;
            nextClaw = now + CaterpillarAbility.FRONT_CLAWS.interval();
            for (var target : CaterpillarTargets.nearby(mount, head, 3)) {
                if (inFront(head, target)) target.hurt(mount.damageSources().mobAttack(mount), 10);
            }
            level.sendParticles(ParticleTypes.SWEEP_ATTACK, head.x, head.y, head.z, 1, 0, 0, 0, 0);
            mount.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 0.8F, 0.85F);
        }
        if (bombTarget != null && now >= bombRelease) {
            LivingEntity target = bombTarget;
            bombTarget = null;
            if (CaterpillarTargets.hostile(mount, target) && mount.distanceToSqr(target) <= 144
                    && CaterpillarTargets.clear(mount, head, target)) {
                Vec3 direction = target.getBoundingBox().getCenter().subtract(head).normalize();
                if (CrystallixShard.fireBomb(level, mount, target, head.add(direction.scale(0.75)))) {
                    nextBomb = now + CaterpillarAbility.BOMBARDIER.interval();
                    mount.playSound(SoundEvents.GHAST_SHOOT, 0.55F, 1.25F);
                }
            }
        }
        if ((now + mount.getId()) % 5 != 0) return;
        if (mount.genome().supports(CaterpillarAbility.FRONT_CLAWS) && now >= nextClaw && clawStrike == 0
                && CaterpillarTargets.nearby(mount, head, 3).stream().anyMatch(target -> inFront(head, target))) {
            clawStrike = now + 6;
            action(level, CLAW_WINDUP);
        }
        if (mount.hasBombardierOrgan() && now >= nextBomb && bombTarget == null) {
            for (var target : CaterpillarTargets.nearby(mount, head, 12)) {
                if (!CaterpillarTargets.clear(mount, head, target)) continue;
                if (mount.isVehicle() && !inDirection(head, target)) continue;
                bombTarget = target;
                bombRelease = now + 12;
                action(level, BOMB_WINDUP);
                break;
            }
        }
        if (bombTarget != null && !mount.isVehicle()) mount.getLookControl().setLookAt(bombTarget);
    }

    private boolean inDirection(Vec3 head, LivingEntity target) {
        return target.getBoundingBox().getCenter().subtract(head)
                .dot(Vec3.directionFromRotation(0, mount.getYHeadRot())) >= 0;
    }

    private boolean inFront(Vec3 head, LivingEntity target) {
        return inDirection(head, target) && CaterpillarTargets.clear(mount, head, target);
    }

    void onHurt(ServerLevel level, DamageSource source) {
        reveal();
        if (!mount.isAlive() || !mount.genome().supports(CaterpillarAbility.ELECTRIC_SPINES)
                || !(source.getEntity() instanceof LivingEntity attacker) || !CaterpillarTargets.hostile(mount, attacker)
                || level.getGameTime() < nextShock) return;
        var center = mount.getBoundingBox().getCenter();
        var nearby = CaterpillarTargets.nearby(mount, center, 4);
        if (nearby.remove(attacker)) nearby.addFirst(attacker);
        var targets = nearby.stream().filter(target -> CaterpillarTargets.clear(mount, center, target))
                .limit(mount.isInWater() ? 3 : 1).toList();
        if (targets.isEmpty()) return;
        nextShock = level.getGameTime() + CaterpillarAbility.ELECTRIC_SPINES.interval();
        action(level, ELECTRIC_PULSE);
        for (var target : targets) {
            // An unattributed magic source cannot trigger another retaliatory discharge.
            target.hurt(mount.damageSources().magic(), 4);
            Vec3 end = target.getBoundingBox().getCenter();
            for (int step = 1; step <= 8; step++) {
                Vec3 point = center.lerp(end, step / 8.0);
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK, point.x, point.y, point.z, 1, 0, 0, 0, 0);
            }
        }
        mount.playSound(SoundEvents.LIGHTNING_BOLT_IMPACT, 0.35F, 1.7F);
    }

    void reveal() {
        idleTicks = 0;
        mount.setCamouflaged(false);
    }

    private void tickCamouflage() {
        if (!mount.genome().supports(CaterpillarAbility.CAMOUFLAGE)) return;
        double motion = mount.position().distanceToSqr(mount.xo, mount.yo, mount.zo);
        if (motion > 0.000025 || mount.hurtTime > 0 || clawStrike != 0 || bombTarget != null) reveal();
        else if (idleTicks < 100 && ++idleTicks == 100) mount.setCamouflaged(true);
    }

    void action(ServerLevel level, byte event) {
        reveal();
        level.broadcastEntityEvent(mount, event);
    }

    boolean canJump() {
        return mount.isAlive() && mount.genome().supports(CaterpillarAbility.SPRING_LEGS) && mount.hasSpringSupport()
                && mount.getControllingPassenger() instanceof Player && !mount.isInLiquid()
                && mount.habit() != CaterpillarHabits.Action.SLEEP && mount.springPhase() == 0
                && mount.staminaState().canPayJump()
                && (mount.level().isClientSide() ? actionAge(JUMP_PULSE, 0) >= SPRING_COOLDOWN || actionTicks[JUMP_PULSE - CLAW_WINDUP] < 0
                        : mount.level().getGameTime() >= nextJump);
    }

    boolean startJump(ServerLevel level) {
        if (!canJump() || !mount.springClearance(SPRING_LIFT)) return false;
        jumpingRider = (Player) mount.getControllingPassenger();
        springPhaseAt = level.getGameTime();
        mount.setSpringPhase(SPRING_READY);
        action(level, JUMP_PREPARE);
        return true;
    }

    private void tickSpring(ServerLevel level, long now) {
        if (preparingJump()) {
            if (mount.getControllingPassenger() != jumpingRider || !mount.hasSpringSupport() || mount.isInLiquid()
                    || mount.hurtTime > 0 || !mount.staminaState().canPayJump()) {
                stopSpring();
            } else if (now - springPhaseAt >= SPRING_PREP_TICKS) {
                if (!mount.springClearance(SPRING_LIFT)) {
                    stopSpring();
                    return;
                }
                nextJump = now + SPRING_COOLDOWN;
                springPhaseAt = now;
                springOriginY = mount.getY();
                rose = false;
                mount.staminaState().payJump(level);
                mount.setSpringPhase(SPRING_AIRBORNE);
                mount.springImpulse();
                action(level, JUMP_PULSE);
            }
        } else if (springMotion()) {
            rose |= mount.getY() > springOriginY + 0.05;
            if (mount.isInLiquid() || !rose && now - springPhaseAt >= 25) {
                stopSpring();
            } else if (rose && mount.onGround()) {
                stopSpring();
                springLanding(level);
            }
        }
    }

    private void stopSpring() {
        mount.setSpringPhase((byte) 0);
        jumpingRider = null;
    }

    private void springLanding(ServerLevel level) {
        action(level, LAND_PULSE);
        Vec3 center = mount.position();
        for (var target : CaterpillarTargets.nearby(mount, center, 2)) {
            if (CaterpillarTargets.clear(mount, center.add(0, 0.35, 0), target)) {
                target.hurt(mount.damageSources().mobAttack(mount), 3);
            }
        }
        var surface = mount.getBlockStateOn();
        var particles = surface.isAir() ? ParticleTypes.POOF
                : new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, surface);
        level.sendParticles(particles, center.x, center.y + 0.12, center.z, 12, 0.8, 0.1, 0.8, 0.06);
        mount.playSound(SoundEvents.GENERIC_SMALL_FALL, 0.8F, 0.75F);
    }

    boolean preparingJump() { return mount.springPhase() == SPRING_READY; }
    boolean springMotion() { return mount.springPhase() == SPRING_AIRBORNE; }
    boolean busy() { return clawStrike != 0 || bombTarget != null || mount.springPhase() != 0; }

    void tickVisuals() {
        previousCamo = camo;
        camo = Mth.approach(camo, mount.isCamouflaged() ? 1 : 0, 0.10F);
        if (!mount.genome().supports(GLOW_TIPS) || (mount.tickCount + mount.getId()) % 18 != 0) return;
        var tip = mount.position().add(Vec3.directionFromRotation(0, mount.getYHeadRot()).scale(0.35 * mount.bodyScale()));
        double height = mount.hasVisualTrait(CaterpillarVisualTrait.LONG_ANTENNAE) || mount.genome().supports(SCANNER) ? 2.7 : 2.0;
        mount.level().addParticle(ParticleTypes.END_ROD, tip.x, tip.y + height * mount.bodyScale(), tip.z, 0, 0.023, 0);
    }

    float camouflage(float partial) { return Mth.lerp(partial, previousCamo, camo); }

    private boolean needsHealing(Caterpillar ally) {
        if (!ally.isAlive() || ally.getHealth() >= ally.getMaxHealth()
                || mount.distanceToSqr(ally) > HEAL_RADIUS * HEAL_RADIUS) return false;
        if (ally == mount) return true;
        var owner = mount.getOwnerUUID();
        return owner == null ? !mount.isTame() && !ally.isTame() : owner.equals(ally.getOwnerUUID());
    }

    int scannerSeconds() {
        return (remaining(nextScan, SCAN_COOLDOWN) + 19) / 20;
    }

    void pulse(byte event) {
        if (event == SCAN_PULSE) scanPulse = mount.tickCount;
        else if (event == HEAL_PULSE) healPulse = mount.tickCount;
        else actionTicks[event - CLAW_WINDUP] = mount.tickCount;
    }

    float scannerPulseAge(float partial) { return mount.tickCount - scanPulse + partial; }
    float healingPulseAge(float partial) { return mount.tickCount - healPulse + partial; }
    float actionAge(byte event, float partial) { return mount.tickCount - actionTicks[event - CLAW_WINDUP] + partial; }

    void save(CompoundTag tag) {
        int scanner = remaining(nextScan, SCAN_COOLDOWN);
        int healing = remaining(nextHeal, HEAL_INTERVAL);
        if (scanner > 0) tag.putInt("ScannerCooldown", scanner);
        if (healing > 0) tag.putInt("SymbiontCooldown", healing);
        tag.putInt("ClawCooldown", remaining(nextClaw, CaterpillarAbility.FRONT_CLAWS.interval()));
        tag.putInt("BombCooldown", remaining(nextBomb, CaterpillarAbility.BOMBARDIER.interval()));
        tag.putInt("ShockCooldown", remaining(nextShock, CaterpillarAbility.ELECTRIC_SPINES.interval()));
        tag.putInt("JumpCooldown", remaining(nextJump, SPRING_COOLDOWN));
    }

    void load(CompoundTag tag) {
        long now = mount.level().getGameTime();
        nextScan = now + Mth.clamp(tag.getInt("ScannerCooldown"), 0, SCAN_COOLDOWN);
        nextHeal = now + Mth.clamp(tag.getInt("SymbiontCooldown"), 0, HEAL_INTERVAL);
        nextClaw = now + Mth.clamp(tag.getInt("ClawCooldown"), 0, CaterpillarAbility.FRONT_CLAWS.interval());
        nextBomb = now + Mth.clamp(tag.getInt("BombCooldown"), 0, CaterpillarAbility.BOMBARDIER.interval());
        nextShock = now + Mth.clamp(tag.getInt("ShockCooldown"), 0, CaterpillarAbility.ELECTRIC_SPINES.interval());
        nextJump = now + Mth.clamp(tag.getInt("JumpCooldown"), 0, SPRING_COOLDOWN);
        stopSpring();
    }

    private int remaining(long time, int limit) {
        return (int) Mth.clamp(time - mount.level().getGameTime(), 0L, limit);
    }
}

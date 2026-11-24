package com.foom.entity;

import com.foom.Foom;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.ExplosionEvent;

@EventBusSubscriber(modid = Foom.MOD_ID)
public final class CaterpillarHabits extends Goal {
    public enum Temperament { CALM, CURIOUS, AFFECTIONATE, PLAYFUL, CAUTIOUS }
    public enum Action {
        NONE(0), SLEEP(260), STRETCH(42), SCRATCH_SIDE(36), SCRATCH_HEAD(32), CLEAN_ANTENNAE(38),
        SHAKE_OFF(22), PEBBLE(80), GREET(52), INSPECT(36), ALERT(22), CHASE(54), NUZZLE_OWNER(48);

        public final int duration;
        Action(int duration) { this.duration = duration; }
    }

    private final Caterpillar mount;
    private long nextChoice, nextSafetyCheck, nextBreath;
    private int stationaryTicks;
    private boolean wasWet;
    private boolean wasSandy;
    private Caterpillar partner;

    CaterpillarHabits(Caterpillar mount) {
        this.mount = mount;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    Temperament temperament() {
        return Temperament.values()[Math.floorMod(mount.getUUID().hashCode(), Temperament.values().length)];
    }

    static void save(Caterpillar mount, CompoundTag tag) {
        tag.putString("Temperament", mount.temperament().name());
    }

    static void load(Caterpillar mount, CompoundTag tag) {
        try {
            mount.setTemperament(Temperament.valueOf(tag.getString("Temperament")));
        } catch (IllegalArgumentException ignored) {
            mount.setTemperament(mount.habits().temperament());
        }
    }

    private boolean free() {
        return mount.isAlive() && mount.onGround() && !mount.isInLiquid() && !mount.isOnFire()
                && !mount.isVehicle() && !mount.isLeashed() && !mount.isOrderedToSit() && !mount.isInLove()
                && mount.hurtTime == 0 && !mount.hasContractCargo()
                && mount.pettingAge(0) >= Caterpillar.PETTING_TICKS && !mount.defense().hasThreat()
                && !mount.abilities().busy() && !mount.areHornsCharged() && mount.getTarget() == null
                && (mount.getOwner() == null || mount.distanceToSqr(mount.getOwner()) <= 100);
    }

    void observe(ServerLevel level) {
        long now = level.getGameTime();
        boolean wet = mount.isInWaterRainOrBubble();
        boolean sandy = mount.onGround() && (now % 8 == 0
                ? mount.getBlockStateOn().is(BlockTags.SAND) : wasSandy);
        if (mount.position().distanceToSqr(mount.xo, mount.yo, mount.zo) < 0.0004 && free()) {
            stationaryTicks = Math.min(stationaryTicks + 1, 200);
        } else {
            stationaryTicks = 0;
        }
        if (mount.habit() != Action.NONE && !free()) interrupt(false);
        if (mount.habit() == Action.SLEEP && stationaryTicks == 0) interrupt(false);
        if ((wasWet && !wet || wasSandy && !sandy && mount.onGround()) && free() && mount.habit() == Action.NONE) {
            begin(Action.SHAKE_OFF);
        }
        wasWet = wet;
        wasSandy = sandy;
        if (mount.habit() != Action.NONE && now >= nextSafetyCheck) {
            nextSafetyCheck = now + 6;
            if (danger()) interrupt(false);
        }
    }

    @SubscribeEvent
    public static void reactToExplosion(ExplosionEvent.Detonate event) {
        if (!(event.getLevel() instanceof ServerLevel)) return;
        for (var entity : event.getAffectedEntities()) {
            if (entity instanceof Caterpillar foom && !(foom instanceof BoneGuardianFoom) && !foom.isNoAi()) {
                var habits = foom.habits();
                habits.interrupt(false);
                if (habits.free()) habits.begin(Action.ALERT);
            }
        }
    }

    void interrupt(boolean calmly) {
        Action old = mount.habit();
        if (old == Action.NONE) return;
        mount.setHabit(calmly && old == Action.SLEEP && free() ? Action.STRETCH : Action.NONE);
        mount.getNavigation().stop();
        nextChoice = mount.level().getGameTime() + 100 + mount.getRandom().nextInt(180);
        if (partner != null) {
            Caterpillar other = partner;
            partner = null;
            other.habits().partner = null;
            other.habits().interrupt(false);
        }
    }

    private boolean danger() {
        Vec3 center = mount.getBoundingBox().getCenter();
        return CaterpillarTargets.nearby(mount, center, mount.temperament() == Temperament.CAUTIOUS ? 8 : 6)
                .stream().anyMatch(enemy -> CaterpillarTargets.clear(mount, center, enemy));
    }

    @Override
    public boolean canUse() {
        if (!free()) return false;
        if (mount.habit() != Action.NONE) return true;
        long now = mount.level().getGameTime();
        if (now < nextChoice) return false;
        nextChoice = now + 100 + mount.getRandom().nextInt(220);
        if (stationaryTicks < 22 || danger()) return false;
        choose();
        return mount.habit() != Action.NONE;
    }

    private void choose() {
        var random = mount.getRandom();
        Temperament personality = mount.temperament();
        int roll = random.nextInt(100);
        if (mount.level().isThundering() || personality == Temperament.CAUTIOUS && roll < 34) {
            begin(Action.ALERT);
        } else if (mount.getOwner() instanceof net.minecraft.world.entity.player.Player owner && !owner.isSpectator()
                && roll < (personality == Temperament.AFFECTIONATE ? 30 : 6)
                && mount.distanceToSqr(owner) <= 25 && CaterpillarTargets.clear(mount, mount.getEyePosition(), owner)) {
            begin(Action.NUZZLE_OWNER);
        } else if (!wasWet && stationaryTicks > 110 && roll < (personality == Temperament.CALM ? 63 : 28)) {
            begin(Action.SLEEP);
        } else if (!wasWet && roll < (personality == Temperament.CURIOUS || personality == Temperament.PLAYFUL ? 65 : 42)
                && safeForwardGround()) {
            begin(Action.PEBBLE);
        } else if (roll < (personality == Temperament.PLAYFUL || personality == Temperament.AFFECTIONATE ? 89 : 70)
                && greet()) {
            return;
        } else if (roll >= 90 && mount.genome().has(CaterpillarGenome.Organ.FRONT_CLAWS)) {
            begin(Action.SCRATCH_HEAD);
        } else if (roll >= 80 && besideSurface()) {
            begin(Action.SCRATCH_SIDE);
        } else if (roll >= 56) {
            begin(Action.CLEAN_ANTENNAE);
        } else {
            begin(Action.INSPECT);
        }
    }

    private boolean besideSurface() {
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockPos pos = mount.blockPosition().relative(direction, 2);
            if (!mount.level().hasChunkAt(pos)) continue;
            var state = mount.level().getBlockState(pos);
            if (!state.hasBlockEntity() && (state.is(BlockTags.LOGS) || state.isFaceSturdy(mount.level(), pos, direction.getOpposite()))) {
                mount.getLookControl().setLookAt(mount.getX() + direction.getStepZ(), mount.getEyeY(),
                        mount.getZ() - direction.getStepX());
                return true;
            }
        }
        return false;
    }

    private boolean safeForwardGround() {
        return safeGround(Vec3.directionFromRotation(0, mount.getYRot()));
    }

    private boolean safeGround(Vec3 forward) {
        for (int distance = 1; distance <= 4; distance++) {
            BlockPos pos = BlockPos.containing(mount.position().add(forward.scale(distance)).add(0, 0.1, 0));
            if (!mount.level().hasChunkAt(pos) || !mount.level().getFluidState(pos).isEmpty()
                    || !mount.level().getBlockState(pos).getCollisionShape(mount.level(), pos).isEmpty()
                    || !mount.level().getBlockState(pos.below()).isFaceSturdy(mount.level(), pos.below(), Direction.UP)
                    || mount.level().getBlockState(pos.below()).is(BlockTags.FIRE)
                    || mount.level().getBlockState(pos.below()).is(net.minecraft.world.level.block.Blocks.MAGMA_BLOCK)) return false;
            for (Direction side : Direction.Plane.HORIZONTAL) {
                BlockPos edge = pos.relative(side);
                if (!mount.level().hasChunkAt(edge) || !mount.level().getFluidState(edge).isEmpty()
                        || !mount.level().getFluidState(edge.below()).isEmpty()
                        || mount.level().getBlockState(edge.below()).isAir()) return false;
            }
        }
        return true;
    }

    private boolean greet() {
        for (Caterpillar other : mount.level().getEntitiesOfClass(Caterpillar.class, mount.getBoundingBox().inflate(3),
                ally -> ally != mount && !(ally instanceof BoneGuardianFoom) && ally.habit() == Action.NONE
                        && java.util.Objects.equals(mount.getOwnerUUID(), ally.getOwnerUUID()) && ally.habits().free()
                        && ally.habits().stationaryTicks >= 22 && mount.distanceToSqr(ally) < 16)) {
            if (!CaterpillarTargets.clear(mount, mount.getEyePosition(), other)) continue;
            Action action = mount.getRandom().nextInt(9) == 0 && safeForwardGround()
                    && other.habits().safeForwardGround() ? Action.CHASE : Action.GREET;
            partner = other;
            other.habits().partner = mount;
            begin(action);
            other.habits().begin(action);
            return true;
        }
        return false;
    }

    private void begin(Action action) {
        mount.setHabit(action);
        mount.getNavigation().stop();
        nextBreath = mount.level().getGameTime() + 35;
        if (action == Action.INSPECT || action == Action.PEBBLE) {
            Vec3 ahead = mount.position().add(Vec3.directionFromRotation(0, mount.getYRot()).scale(2));
            if (action == Action.PEBBLE) mount.setPebble(BlockPos.containing(ahead.add(0, 0.15, 0)));
            mount.getLookControl().setLookAt(ahead.x, ahead.y + 0.3, ahead.z);
        }
    }

    @Override
    public boolean canContinueToUse() { return mount.habit() != Action.NONE && free(); }

    @Override
    public void stop() {
        interrupt(false);
    }

    @Override public boolean requiresUpdateEveryTick() { return true; }

    @Override
    public void tick() {
        Action action = mount.habit();
        float age = mount.habitAge(0);
        if (age >= action.duration) {
            interrupt(true);
            return;
        }
        if (action == Action.SLEEP && mount.level().getGameTime() >= nextBreath) {
            nextBreath += 82;
            mount.playSound(SoundEvents.FOX_SLEEP, 0.14F, 0.75F);
        } else if ((action == Action.GREET || action == Action.CHASE) && partner != null) {
            mount.getLookControl().setLookAt(partner);
            Vec3 facing = partner.position().subtract(mount.position()).multiply(1, 0, 1).normalize();
            if (action == Action.CHASE && age == 10 && mount.getId() > partner.getId() && safeGround(facing.scale(-1))) {
                Vec3 step = mount.position().subtract(facing.scale(1.4));
                mount.getNavigation().moveTo(step.x, step.y, step.z, 0.9);
            } else if (age == (action == Action.CHASE ? 21 : 12) && mount.getId() < partner.getId()
                    && mount.distanceToSqr(partner) > 7 && safeGround(facing)) {
                Vec3 step = mount.position().add(facing.scale(1.2));
                mount.getNavigation().moveTo(step.x, step.y, step.z, 0.8);
            }
        } else if (action == Action.NUZZLE_OWNER && mount.getOwner() instanceof net.minecraft.world.entity.player.Player owner) {
            double distance = mount.distanceToSqr(owner);
            if (owner.isPassenger() || distance > 25) {
                interrupt(false);
                return;
            }
            mount.getLookControl().setLookAt(owner);
            if (age == 8 && distance > 8) {
                Vec3 facing = owner.position().subtract(mount.position()).multiply(1, 0, 1).normalize();
                if (safeGround(facing)) {
                    Vec3 step = mount.position().add(facing.scale(Math.min(1.4, Math.sqrt(distance) - 2.5)));
                    mount.getNavigation().moveTo(step.x, step.y, step.z, 0.72);
                }
            }
            if (age == 23 && distance < 12) mount.playPurr();
        } else if (action == Action.PEBBLE && age == 34 && safeForwardGround()) {
            Vec3 step = mount.position().add(Vec3.directionFromRotation(0, mount.getYRot()).scale(2));
            mount.getNavigation().moveTo(step.x, step.y, step.z, 0.72);
        }
    }
}

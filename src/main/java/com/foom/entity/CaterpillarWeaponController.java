package com.foom.entity;

import com.foom.Foom;
import com.foom.economy.FoomEconomy;
import com.foom.equipment.EquipmentLayout;
import com.foom.equipment.EquipmentLayout.Address;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

final class CaterpillarWeaponController {
    static final int MAX_ENERGY = 30;
    static final int CRYSTAL_ENERGY = 10;
    static final int SHOT_COST = 3;
    static final int SEARCH_INTERVAL = 10;
    static final int CHARGE_TICKS = 14;
    static final int FIRE_TICKS = 60;
    static final int DAMAGE_INTERVAL = 10;
    static final int COOLDOWN_TICKS = 200;
    static final double TARGET_RANGE = 24.0;
    static final double BEAM_RANGE = 24.0;
    static final float MAX_YAW_STEP = 8.0F;
    static final float MAX_PITCH_STEP = 5.0F;
    static final float MAX_PITCH = 65.0F;
    static final float MIN_PITCH = -25.0F;
    static final float AIM_TOLERANCE = 3.0F;
    static final double BEAM_RADIUS = 0.15;

    private static final String STACK_DATA = "foom_turret";
    private final Caterpillar mount;
    private final Map<Address, Turret> turrets = new HashMap<>();

    CaterpillarWeaponController(Caterpillar mount) {
        this.mount = mount;
    }

    void tick(ServerLevel level) {
        Player operator = mount.getControllingPassenger() instanceof Player rider
                && mount.isOwner(rider) ? rider : null;
        List<Address> installed = new ArrayList<>();

        for (int segment = 0; segment < mount.getSegmentCount(); segment++) {
            Address address = new Address(segment, EquipmentLayout.Point.TOP);
            ItemStack stack = mount.equipment().display(address);
            if (!stack.is(Foom.CRYSTAL_TURRET.get())) {
                continue;
            }
            installed.add(address);
            Turret turret = turrets.computeIfAbsent(address, ignored -> load(stack));
            tickTurret(level, address, turret, operator);
        }

        Iterator<Map.Entry<Address, Turret>> iterator = turrets.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<Address, Turret> entry = iterator.next();
            if (!installed.contains(entry.getKey())) {
                iterator.remove();
            }
        }
        mount.equipment().syncExtraVisuals();
    }

    private void tickTurret(ServerLevel level, Address address, Turret turret, Player operator) {
        turret.yawOld = turret.yaw;
        turret.pitchOld = turret.pitch;
        boolean cooling = turret.cooldown > 0;
        if (cooling) {
            turret.cooldown--;
        }

        if (!turret.enabled) {
            stopCharge(level, turret);
            stopFire(level, turret);
            turret.target = null;
            turret.returnToNeutral();
            turret.status = Status.DISABLED;
        } else if (operator == null) {
            stopCharge(level, turret);
            stopFire(level, turret);
            turret.target = null;
            turret.returnToNeutral();
            turret.status = Status.STANDBY;
        } else if (cooling || turret.cooldown > 0) {
            stopCharge(level, turret);
            turret.target = null;
            turret.returnToNeutral();
            turret.status = Status.COOLDOWN;
        } else if (turret.energy < SHOT_COST && turret.status != Status.FIRING) {
            stopCharge(level, turret);
            turret.target = null;
            turret.returnToNeutral();
            turret.status = Status.NO_ENERGY;
        } else {
            tickArmed(level, turret, address);
        }

        if (turret.status != Status.CHARGING && turret.status != Status.FIRING) {
            turret.beam = null;
        }
    }

    private void tickArmed(ServerLevel level, Turret turret, Address address) {
        turret.scanTicks++;
        LivingEntity previousTarget = turret.target;
        if (turret.target != null && !validTarget(turret, address, turret.target)) {
            turret.target = null;
        }
        if (turret.scanTicks >= SEARCH_INTERVAL) {
            turret.scanTicks = 0;
            if (turret.target == null) {
                turret.target = findTarget(turret, address);
            }
            if (turret.target == null && turret.status == Status.FIRING) {
                stopFire(level, turret);
                turret.status = Status.COOLDOWN;
                turret.returnToNeutral();
                return;
            }
        }
        if (turret.status == Status.CHARGING && previousTarget != null && turret.target != previousTarget) {
            stopCharge(level, turret);
        }

        if (turret.status == Status.FIRING) {
            if (turret.target == null) {
                turret.beam = null;
                turret.fireTicks++;
                if (turret.fireTicks >= FIRE_TICKS) {
                    stopFire(level, turret);
                    turret.status = Status.COOLDOWN;
                    turret.returnToNeutral();
                }
                return;
            }
            aimAt(turret, address, turret.target);
            turret.beam = traceBeam(level, turret, address);
            turret.fireTicks++;
            if (turret.fireTicks % 5 == 0) {
                level.sendParticles(ParticleTypes.WITCH, turret.beam.end.x, turret.beam.end.y, turret.beam.end.z,
                        2, 0.025, 0.025, 0.025, 0.005);
            }
            if (turret.fireTicks % DAMAGE_INTERVAL == 0 && turret.beam.assemblyClear
                    && turret.beam.hitEntity != null && validTarget(turret, address, turret.beam.hitEntity)) {
                turret.beam.hitEntity.hurt(mount.damageSources().mobAttack(mount), 4.0F);
            }
            if (turret.fireTicks >= FIRE_TICKS) {
                stopFire(level, turret);
                turret.status = Status.COOLDOWN;
                turret.returnToNeutral();
            }
            return;
        }

        if (turret.target == null) {
            stopCharge(level, turret);
            turret.returnToNeutral();
            turret.status = Status.IDLE;
            return;
        }

        aimAt(turret, address, turret.target);
        if (aligned(turret, address, turret.target)) {
            if (turret.status != Status.CHARGING) {
                turret.status = Status.CHARGING;
                turret.chargeTicks = 0;
                level.playSound(null, mount, SoundEvents.BEACON_ACTIVATE, mount.getSoundSource(), 0.65F, 1.4F);
            } else {
                turret.chargeTicks++;
            }
            turret.beam = traceBeam(level, turret, address);
            if (turret.chargeTicks >= CHARGE_TICKS) {
                turret.energy -= SHOT_COST;
                turret.status = Status.FIRING;
                turret.fireTicks = 0;
                turret.chargeTicks = 0;
                turret.beam = traceBeam(level, turret, address);
                level.playSound(null, mount, SoundEvents.BEACON_POWER_SELECT, mount.getSoundSource(), 0.9F, 0.7F);
            }
        } else {
            stopCharge(level, turret);
            turret.status = Status.TRACKING;
        }
    }

    private LivingEntity findTarget(Turret turret, Address address) {
        Vec3 center = muzzleCenter(address, turret);
        for (LivingEntity candidate : CaterpillarTargets.nearby(mount, center, TARGET_RANGE)) {
            if (candidate instanceof Player || !validTarget(turret, address, candidate)) {
                continue;
            }
            return candidate;
        }
        return null;
    }

    private boolean validTarget(Turret turret, Address address, LivingEntity target) {
        if (target instanceof Player || !CaterpillarTargets.hostile(mount, target)) {
            return false;
        }
        Vec3 center = muzzleCenter(address, turret);
        return center.distanceToSqr(target.getBoundingBox().getCenter()) <= TARGET_RANGE * TARGET_RANGE
                && CaterpillarTargets.clear(mount, center, target);
    }

    private void aimAt(Turret turret, Address address, LivingEntity target) {
        Vec3 origin = muzzleCenter(address, turret);
        Vec3 direction = TurretGeometryData.targetDirectionInModel(mount, address.segment(), origin,
                target.getBoundingBox().getCenter());
        float desiredYaw = Mth.wrapDegrees((float) (Mth.atan2(-direction.x, -direction.z) * Mth.RAD_TO_DEG));
        float desiredPitch = Mth.clamp((float) (Mth.atan2(direction.y, direction.horizontalDistance()) * Mth.RAD_TO_DEG),
                MIN_PITCH, MAX_PITCH);
        turret.yaw = Mth.approachDegrees(turret.yaw, desiredYaw, MAX_YAW_STEP);
        turret.pitch = Mth.approach(turret.pitch, desiredPitch, MAX_PITCH_STEP);
    }

    private boolean aligned(Turret turret, Address address, LivingEntity target) {
        Vec3 origin = muzzleCenter(address, turret);
        Vec3 direction = TurretGeometryData.targetDirectionInModel(mount, address.segment(), origin,
                target.getBoundingBox().getCenter());
        float yaw = Mth.wrapDegrees((float) (Mth.atan2(-direction.x, -direction.z) * Mth.RAD_TO_DEG));
        float pitch = (float) (Mth.atan2(direction.y, direction.horizontalDistance()) * Mth.RAD_TO_DEG);
        return Math.abs(Mth.wrapDegrees(yaw - turret.yaw)) <= AIM_TOLERANCE
                && Math.abs(pitch - turret.pitch) <= AIM_TOLERANCE;
    }

    private Beam traceBeam(ServerLevel level, Turret turret, Address address) {
        Vec3 left = TurretGeometryData.muzzle(mount, address.segment(), "left", turret.yaw, turret.pitch);
        Vec3 right = TurretGeometryData.muzzle(mount, address.segment(), "right", turret.yaw, turret.pitch);
        Vec3 center = TurretGeometryData.muzzle(mount, address.segment(), "center", turret.yaw, turret.pitch);
        List<Vec3> muzzles = List.of(left, right, center);
        Vec3 average = left.add(right).add(center).scale(1.0 / 3.0);
        Vec3 forward = TurretGeometryData.convergenceForward(mount, address.segment(), turret.yaw, turret.pitch);
        Vec3 convergence = average.add(forward.scale(0.8));

        for (Vec3 muzzle : muzzles) {
            BlockHitResult assemblyHit = level.clip(new ClipContext(muzzle, convergence,
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mount));
            if (assemblyHit.getType() != HitResult.Type.MISS) {
                return new Beam(muzzles, convergence, assemblyHit.getLocation(), false, null);
            }
        }

        Vec3 fullEnd = convergence.add(forward.scale(BEAM_RANGE));
        BlockHitResult blockHit = level.clip(new ClipContext(convergence, fullEnd,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mount));
        Vec3 end = blockHit.getType() == HitResult.Type.MISS ? fullEnd : blockHit.getLocation();
        LivingEntity first = null;
        double nearest = convergence.distanceToSqr(end);
        AABB search = new AABB(convergence, end).inflate(BEAM_RADIUS);
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, search,
                candidate -> candidate.isAlive() && candidate != mount)) {
            Optional<Vec3> intersection = entity.getBoundingBox().inflate(BEAM_RADIUS).clip(convergence, end);
            if (intersection.isPresent()) {
                double distance = convergence.distanceToSqr(intersection.get());
                if (distance < nearest) {
                    nearest = distance;
                    end = intersection.get();
                    first = entity;
                }
            }
        }
        return new Beam(muzzles, convergence, end, true, first);
    }

    private Vec3 muzzleCenter(Address address, Turret turret) {
        Vec3 left = TurretGeometryData.muzzle(mount, address.segment(), "left", turret.yaw, turret.pitch);
        Vec3 right = TurretGeometryData.muzzle(mount, address.segment(), "right", turret.yaw, turret.pitch);
        Vec3 center = TurretGeometryData.muzzle(mount, address.segment(), "center", turret.yaw, turret.pitch);
        return left.add(right).add(center).scale(1.0 / 3.0);
    }

    private void stopCharge(ServerLevel level, Turret turret) {
        if (turret.status == Status.CHARGING) {
            turret.chargeTicks = 0;
            turret.status = Status.TRACKING;
            level.playSound(null, mount, SoundEvents.BEACON_DEACTIVATE, mount.getSoundSource(), 0.35F, 1.8F);
        }
    }

    private void stopFire(ServerLevel level, Turret turret) {
        if (turret.status == Status.FIRING) {
            turret.cooldown = COOLDOWN_TICKS;
            turret.fireTicks = 0;
            turret.target = null;
            turret.beam = null;
            level.playSound(null, mount, SoundEvents.BEACON_DEACTIVATE, mount.getSoundSource(), 0.8F, 0.9F);
        }
    }

    boolean toggleEnabled(Address address) {
        Turret turret = get(address);
        if (turret == null) {
            return false;
        }
        turret.enabled = !turret.enabled;
        return true;
    }

    int energy(Address address) {
        Turret turret = get(address);
        return turret == null ? 0 : turret.energy;
    }

    boolean addCrystal(Address address, ItemStack crystal) {
        Turret turret = get(address);
        if (turret == null || turret.energy > MAX_ENERGY - CRYSTAL_ENERGY || crystal.isEmpty()
                || !crystal.is(FoomEconomy.FOOM_CRYSTAL.get())) {
            return false;
        }
        turret.energy += CRYSTAL_ENERGY;
        return true;
    }

    int cooldown(Address address) {
        Turret turret = get(address);
        return turret == null ? 0 : turret.cooldown;
    }

    boolean enabled(Address address) {
        Turret turret = get(address);
        return turret != null && turret.enabled;
    }

    int chargeTicks(Address address) {
        Turret turret = get(address);
        return turret == null ? 0 : turret.chargeTicks;
    }

    int statusId(Address address) {
        Turret turret = get(address);
        return turret == null ? Status.STANDBY.ordinal() : turret.status.ordinal();
    }

    private Turret get(Address address) {
        ItemStack stack = mount.equipment().display(address);
        if (!stack.is(Foom.CRYSTAL_TURRET.get())) {
            return null;
        }
        return turrets.computeIfAbsent(address, ignored -> load(stack));
    }

    CompoundTag visualData(Address address) {
        Turret turret = get(address);
        if (turret == null) {
            return null;
        }
        CompoundTag tag = new CompoundTag();
        tag.putInt("energy", turret.energy);
        tag.putBoolean("enabled", turret.enabled);
        tag.putString("state", turret.status.name());
        tag.putFloat("yaw", turret.yaw);
        tag.putFloat("pitch", turret.pitch);
        tag.putFloat("yawOld", turret.yawOld);
        tag.putFloat("pitchOld", turret.pitchOld);
        tag.putInt("charge", turret.chargeTicks);
        tag.putInt("cooldown", turret.cooldown);
        if (turret.beam != null) {
            CompoundTag beam = new CompoundTag();
            putVec(beam, "left", turret.beam.muzzles.get(0));
            putVec(beam, "right", turret.beam.muzzles.get(1));
            putVec(beam, "center", turret.beam.muzzles.get(2));
            putVec(beam, "convergence", turret.beam.convergence);
            putVec(beam, "end", turret.beam.end);
            beam.putBoolean("assemblyClear", turret.beam.assemblyClear);
            beam.putBoolean("firing", turret.status == Status.FIRING);
            tag.put("beam", beam);
        }
        return tag;
    }

    void saveStack(Address address, ItemStack stack) {
        Turret turret = turrets.get(address);
        if (turret != null) {
            save(stack, turret);
        }
    }

    void forgetStack(Address address, ItemStack stack) {
        saveStack(address, stack);
        turrets.remove(address);
    }

    private static Turret load(ItemStack stack) {
        Turret turret = new Turret();
        CompoundTag data = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag()
                .getCompound(STACK_DATA);
        turret.energy = Mth.clamp(data.getInt("Energy"), 0, MAX_ENERGY);
        turret.enabled = !data.contains("Enabled") || data.getBoolean("Enabled");
        turret.cooldown = Mth.clamp(data.getInt("Cooldown"), 0, COOLDOWN_TICKS);
        if (data.getBoolean("WasFiring")) {
            turret.cooldown = COOLDOWN_TICKS;
        }
        return turret;
    }

    private void save(ItemStack stack, Turret turret) {
        if (turret.status == Status.FIRING) {
            turret.cooldown = COOLDOWN_TICKS;
        }
        CompoundTag root = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        CompoundTag data = new CompoundTag();
        data.putInt("Energy", Mth.clamp(turret.energy, 0, MAX_ENERGY));
        data.putBoolean("Enabled", turret.enabled);
        data.putInt("Cooldown", Mth.clamp(turret.cooldown, 0, COOLDOWN_TICKS));
        data.putBoolean("WasFiring", turret.status == Status.FIRING);
        root.put(STACK_DATA, data);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(root));
    }

    void saveAll() {
        for (int segment = 0; segment < mount.getSegmentCount(); segment++) {
            Address address = new Address(segment, EquipmentLayout.Point.TOP);
            ItemStack stack = mount.equipment().display(address);
            if (stack.is(Foom.CRYSTAL_TURRET.get())) {
                saveStack(address, stack);
            }
        }
    }

    void clear() {
        turrets.clear();
    }

    private static void putVec(CompoundTag tag, String key, Vec3 point) {
        CompoundTag vector = new CompoundTag();
        vector.putDouble("x", point.x);
        vector.putDouble("y", point.y);
        vector.putDouble("z", point.z);
        tag.put(key, vector);
    }

    enum Status {
        DISABLED, STANDBY, NO_ENERGY, IDLE, TRACKING, CHARGING, FIRING, COOLDOWN
    }

    private static final class Turret {
        private int energy;
        private boolean enabled = true;
        private int cooldown;
        private int scanTicks = SEARCH_INTERVAL - 1;
        private int chargeTicks;
        private int fireTicks;
        private float yaw;
        private float pitch;
        private float yawOld;
        private float pitchOld;
        private LivingEntity target;
        private Status status = Status.STANDBY;
        private Beam beam;

        private void returnToNeutral() {
            yaw = Mth.approachDegrees(yaw, 0, MAX_YAW_STEP);
            pitch = Mth.approach(pitch, 0, MAX_PITCH_STEP);
        }
    }

    private record Beam(List<Vec3> muzzles, Vec3 convergence, Vec3 end, boolean assemblyClear,
                        LivingEntity hitEntity) {}
}

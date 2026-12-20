package com.foom.entity;

import com.foom.equipment.EquipmentLayout.Address;
import com.foom.equipment.TurretWeapon;
import com.foom.entity.ElementalTurretAttacks.Bubble;
import com.foom.model.TurretRig.ShotPose;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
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
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

final class CaterpillarWeaponController {
    static final int SEARCH_INTERVAL = 10;
    static final int FIRE_TICKS = TurretWeapon.CRYSTAL.durationTicks;
    static final int DAMAGE_INTERVAL = TurretWeapon.CRYSTAL.damageInterval;
    private static final int EARTH_SHOT_INTERVAL = 4;
    private static final int EARTH_LAST_SHOT = (TurretWeapon.EARTH.volleys - 1) * EARTH_SHOT_INTERVAL;
    static final float MAX_YAW_STEP = 8.0F;
    static final float MAX_PITCH_STEP = 5.0F;
    static final float MAX_PITCH = 65.0F;
    static final float MIN_PITCH = -25.0F;
    static final float AIM_TOLERANCE = 3.0F;
    static final double BEAM_RADIUS = 0.15;

    private static final String STACK_DATA = "foom_turret";
    private final Caterpillar mount;
    private final Function<Address, ItemStack> installedStack;
    private final Map<Address, Turret> turrets = new HashMap<>();
    private static final Address[] EMPTY = new Address[0];
    private Address[] sockets = EMPTY;

    CaterpillarWeaponController(Caterpillar mount, Function<Address, ItemStack> installedStack) {
        this.mount = mount;
        this.installedStack = installedStack;
    }

    // Rebuild only on equipment edits. Preserve segment and port/starboard/center firing order.
    void equipmentChanged(java.util.Set<Address> installed) {
        sockets = installed.isEmpty() ? EMPTY : installed.stream()
                .filter(a -> a.point().socket() && a.segment() >= 0)
                .sorted(java.util.Comparator.comparingInt(Address::segment).thenComparing(Address::point))
                .toArray(Address[]::new);
    }

    boolean tick(ServerLevel level) {
        if (sockets.length == 0) return false;
        boolean changed = false;
        var passenger = mount.getControllingPassenger();
        boolean operating = passenger instanceof Player player && mount.isOwner(player)
                || passenger instanceof NpcFoomRider rider && rider.canOperateFoomWeapons(mount);
        int segments = mount.getSegmentCount();
        int activeTurrets = 0;
        for (Address address : sockets) {
            if (address.segment() >= segments) break;
            ItemStack stack = installedStack.apply(address);
            TurretWeapon weapon = TurretWeapon.of(stack.getItem());
            if (weapon == null) {
                continue;
            }
            activeTurrets++;
            Turret turret = turrets.get(address);
            if (turret == null || turret.weapon != weapon) {
                turret = load(stack, weapon);
                turrets.put(address, turret);
            }
            tickTurret(level, address, turret, operating);
            changed |= turret.visualChanged();
        }

        if (turrets.size() == activeTurrets) return changed;
        Iterator<Map.Entry<Address, Turret>> iterator = turrets.entrySet().iterator();
        while (iterator.hasNext()) {
            Address address = iterator.next().getKey();
            if (!address.point().socket() || address.segment() < 0
                    || address.segment() >= segments || TurretWeapon.of(installedStack.apply(address).getItem()) == null) {
                iterator.remove();
            }
        }
        return true;
    }

    private void tickTurret(ServerLevel level, Address address, Turret turret, boolean operating) {
        turret.yawOld = turret.yaw;
        turret.pitchOld = turret.pitch;
        boolean cooling = turret.cooldown > 0;
        if (cooling) {
            turret.cooldown--;
        }
        if (turret.bubble != null) {
            turret.bubble = operating && turret.enabled
                    ? ElementalTurretAttacks.tickBubble(level, mount, turret.bubble) : null;
        }

        if (!turret.enabled) {
            stopCharge(level, turret);
            stopFire(level, turret);
            turret.target = null;
            turret.returnToNeutral();
            turret.status = Status.DISABLED;
        } else if (!operating) {
            stopCharge(level, turret);
            stopFire(level, turret);
            turret.target = null;
            turret.returnToNeutral();
            turret.status = Status.STANDBY;
        } else if (turret.cooldown > 0 || cooling && turret.weapon != TurretWeapon.EARTH) {
            stopCharge(level, turret);
            if (turret.weapon != TurretWeapon.EARTH) {
                turret.target = null;
                turret.returnToNeutral();
            }
            turret.status = Status.COOLDOWN;
        } else if (turret.energy < turret.weapon.cost && turret.status != Status.FIRING) {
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
        TurretWeapon weapon = turret.weapon;
        TurretGeometryData geometry = TurretGeometryData.mounted(mount, address,
                CaterpillarMotion.sample(mount, 1), weapon);
        ShotPose shot = geometry.shot(turret.yaw, turret.pitch);
        if (turret.attack != null) {
            if (!turret.attack.tick(level, mount, shot.center())) {
                stopFire(level, turret);
                turret.status = Status.COOLDOWN;
            }
            return;
        }
        if (weapon == TurretWeapon.FIRE && turret.status == Status.FIRING) {
            if (turret.target != null && validTarget(weapon, shot.center(), turret.target)
                    && geometry.covers(turret.target.getBoundingBox().getCenter())) {
                aimAt(turret, geometry, shot.center(), turret.target);
                shot = geometry.shot(turret.yaw, turret.pitch);
            }
            turret.fireTicks++;
            if (elementalMuzzleClear(level, geometry.socket(), shot.center())) {
                ElementalTurretAttacks.fire(level, mount, shot.center(), shot.forward(), turret.fireTicks);
            }
            if (turret.fireTicks >= ElementalTurretAttacks.FIRE_TICKS) {
                stopFire(level, turret);
                turret.status = Status.COOLDOWN;
            }
            return;
        }
        if (weapon == TurretWeapon.EARTH && turret.status == Status.FIRING) {
            turret.fireTicks++;
            if (turret.target != null && validTarget(weapon, shot.center(), turret.target)
                    && geometry.covers(turret.target.getBoundingBox().getCenter())) {
                aimAt(turret, geometry, shot.center(), turret.target);
                shot = geometry.shot(turret.yaw, turret.pitch);
            }
            if (turret.fireTicks % EARTH_SHOT_INTERVAL == 0
                    && elementalMuzzleClear(level, geometry.socket(), shot.center())) {
                shotEffects(level, turret, shot);
                ElementalTurretAttacks.earth(level, mount, shot.center(), shot.forward());
            }
            if (turret.fireTicks == EARTH_LAST_SHOT) {
                var previous = turret.target;
                stopFire(level, turret);
                turret.target = previous;
                turret.scanTicks = SEARCH_INTERVAL - 1;
                turret.status = Status.COOLDOWN;
            }
            return;
        }
        turret.scanTicks++;
        LivingEntity previousTarget = turret.target;
        if (turret.target != null && (!validTarget(weapon, shot.center(), turret.target)
                || !geometry.covers(turret.target.getBoundingBox().getCenter()))) {
            turret.target = null;
        }
        if (turret.scanTicks >= SEARCH_INTERVAL) {
            turret.scanTicks = 0;
            if (turret.target == null) {
                turret.target = findTarget(weapon, shot.center(), geometry);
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
            aimAt(turret, geometry, shot.center(), turret.target);
            shot = geometry.shot(turret.yaw, turret.pitch);
            turret.beam = traceBeam(level, geometry.socket(), shot);
            turret.fireTicks++;
            if (turret.fireTicks % 5 == 0) {
                level.sendParticles(ParticleTypes.WITCH, turret.beam.end.x, turret.beam.end.y, turret.beam.end.z,
                        2, 0.025, 0.025, 0.025, 0.005);
            }
            if (turret.fireTicks % DAMAGE_INTERVAL == 0 && turret.beam.assemblyClear
                    && turret.beam.hitEntity != null && validTarget(weapon, shot.center(), turret.beam.hitEntity)) {
                turret.beam.hitEntity.hurt(mount.damageSources().mobAttack(mount), weapon.damage);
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

        aimAt(turret, geometry, shot.center(), turret.target);
        shot = geometry.shot(turret.yaw, turret.pitch);
        if (aligned(turret, geometry, shot.center(), turret.target)) {
            if (weapon != TurretWeapon.CRYSTAL) {
                if (!elementalMuzzleClear(level, geometry.socket(), shot.center())) {
                    turret.status = Status.TRACKING;
                    return;
                }
                fireElemental(level, turret, shot);
                return;
            }
            if (turret.status != Status.CHARGING) {
                turret.status = Status.CHARGING;
                turret.chargeTicks = 0;
                level.playSound(null, mount, SoundEvents.BEACON_ACTIVATE, mount.getSoundSource(), 0.65F, 1.4F);
            } else {
                turret.chargeTicks++;
            }
            turret.beam = traceBeam(level, geometry.socket(), shot);
            if (turret.chargeTicks >= weapon.charge) {
                turret.energy -= weapon.cost;
                turret.status = Status.FIRING;
                turret.fireTicks = 0;
                turret.chargeTicks = 0;
                shotEffects(level, turret, shot);
            }
        } else {
            stopCharge(level, turret);
            turret.status = Status.TRACKING;
        }
    }

    private boolean elementalMuzzleClear(ServerLevel level, Vec3 socket, Vec3 muzzle) {
        return CaterpillarTargets.loaded(level, socket, muzzle)
                && CrystalBeam.clip(level, mount, socket, muzzle).getType() == HitResult.Type.MISS;
    }

    private void shotEffects(ServerLevel level, Turret turret, ShotPose shot) {
        turret.lastShot = level.getGameTime();
        WeaponEffects.fire(level, mount, turret.weapon, shot);
    }

    private void fireElemental(ServerLevel level, Turret turret, ShotPose shot) {
        turret.energy -= turret.weapon.cost;
        shotEffects(level, turret, shot);
        switch (turret.weapon) {
            case FIRE -> {
                turret.status = Status.FIRING;
                turret.fireTicks = 1;
                ElementalTurretAttacks.fire(level, mount, shot.center(), shot.forward(), 1);
            }
            case WATER -> {
                Vec3 muzzle = shot.center();
                turret.bubble = new Bubble(muzzle, shot.forward(), turret.weapon.range);
                turret.cooldown = turret.weapon.cooldown;
                turret.target = null;
                turret.status = Status.COOLDOWN;
            }
            case EARTH -> {
                turret.status = Status.FIRING;
                turret.fireTicks = 0;
                ElementalTurretAttacks.earth(level, mount, shot.center(), shot.forward());
            }
            case CRYSTAL -> throw new IllegalStateException("Crystal turret uses its beam");
            default -> {
                turret.status = Status.FIRING;
                turret.attack = new ArmamentAttack(turret.weapon, turret.target, shot.center());
                if (!turret.attack.tick(level, mount, shot.center())) {
                    stopFire(level, turret);
                    turret.status = Status.COOLDOWN;
                }
            }
        }
    }

    private LivingEntity findTarget(TurretWeapon weapon, Vec3 center, TurretGeometryData geometry) {
        for (LivingEntity candidate : CaterpillarTargets.nearby(mount, center, weapon.range,
                target -> CaterpillarTargets.turretHostile(mount, target))) {
            if (!geometry.covers(candidate.getBoundingBox().getCenter()) || !validTarget(weapon, center, candidate)) {
                continue;
            }
            return candidate;
        }
        return null;
    }

    private boolean validTarget(TurretWeapon weapon, Vec3 center, LivingEntity target) {
        if (!CaterpillarTargets.turretHostile(mount, target)) {
            return false;
        }
        return center.distanceToSqr(target.getBoundingBox().getCenter()) <= weapon.range * weapon.range
                && CaterpillarTargets.clear(mount, center, target);
    }

    private void aimAt(Turret turret, TurretGeometryData geometry, Vec3 origin, LivingEntity target) {
        Vec3 direction = geometry.targetDirection(origin, target.getBoundingBox().getCenter());
        float desiredYaw = Mth.wrapDegrees((float) (Mth.atan2(-direction.x, -direction.z) * Mth.RAD_TO_DEG));
        float desiredPitch = Mth.clamp((float) (Mth.atan2(direction.y, direction.horizontalDistance()) * Mth.RAD_TO_DEG),
                MIN_PITCH, MAX_PITCH);
        turret.yaw = geometry.limitYaw(Mth.approachDegrees(turret.yaw, geometry.limitYaw(desiredYaw), MAX_YAW_STEP));
        turret.pitch = Mth.approach(turret.pitch, desiredPitch, MAX_PITCH_STEP);
    }

    private boolean aligned(Turret turret, TurretGeometryData geometry, Vec3 origin, LivingEntity target) {
        Vec3 direction = geometry.targetDirection(origin, target.getBoundingBox().getCenter());
        float yaw = Mth.wrapDegrees((float) (Mth.atan2(-direction.x, -direction.z) * Mth.RAD_TO_DEG));
        float pitch = (float) (Mth.atan2(direction.y, direction.horizontalDistance()) * Mth.RAD_TO_DEG);
        return Math.abs(Mth.wrapDegrees(yaw - turret.yaw)) <= AIM_TOLERANCE
                && Math.abs(pitch - turret.pitch) <= AIM_TOLERANCE;
    }

    Beam traceBeam(ServerLevel level, Vec3 socket, ShotPose shot) {
        List<Vec3> muzzles = shot.muzzles();
        Vec3 convergence = shot.center().add(shot.forward().scale(0.8));

        for (Vec3 muzzle : muzzles) {
            // A barrel model can intersect a block, so the ray also has to clear the path to its muzzle.
            BlockHitResult assemblyHit = CrystalBeam.clip(level, mount, socket, muzzle);
            if (assemblyHit.getType() == HitResult.Type.MISS) assemblyHit = CrystalBeam.clip(level, mount, muzzle, convergence);
            if (assemblyHit.getType() != HitResult.Type.MISS) {
                return new Beam(muzzles, convergence, assemblyHit.getLocation(), false, null);
            }
        }

        Vec3 fullEnd = convergence.add(shot.forward().scale(TurretWeapon.CRYSTAL.range));
        var impact = CrystalBeam.trace(level, mount, convergence, fullEnd, BEAM_RADIUS);
        return new Beam(muzzles, convergence, impact.end(), true, impact.entity());
    }

    private void stopCharge(ServerLevel level, Turret turret) {
        if (turret.status == Status.CHARGING) {
            turret.chargeTicks = 0;
            turret.status = Status.TRACKING;
            level.playSound(null, mount, SoundEvents.BEACON_DEACTIVATE, mount.getSoundSource(), 0.35F, 1.8F);
        }
    }

    private void stopFire(ServerLevel level, Turret turret) {
        turret.attack = null;
        if (turret.status == Status.FIRING) {
            turret.cooldown = turret.weapon.cooldown;
            turret.fireTicks = 0;
            turret.target = null;
            turret.beam = null;
            if (turret.weapon == TurretWeapon.CRYSTAL) {
                level.playSound(null, mount, SoundEvents.BEACON_DEACTIVATE, mount.getSoundSource(), 0.8F, 0.9F);
            }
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

    boolean loadPack(Address address, ItemStack pack) {
        Turret turret = get(address);
        if (turret == null || pack.isEmpty() || turret.energy > turret.weapon.capacity() - TurretWeapon.ENERGY_PER_PACK
                || !pack.is(turret.weapon.ammo())) {
            return false;
        }
        turret.energy += TurretWeapon.ENERGY_PER_PACK;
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
        ItemStack stack = installedStack.apply(address);
        TurretWeapon weapon = TurretWeapon.of(stack.getItem());
        if (weapon == null) {
            return null;
        }
        Turret turret = turrets.get(address);
        if (turret == null || turret.weapon != weapon) {
            turret = load(stack, weapon);
            turrets.put(address, turret);
        }
        return turret;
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
        if (turret.lastShot >= 0) tag.putLong("lastShot", turret.lastShot);
        if (turret.beam != null) {
            CompoundTag beam = new CompoundTag();
            CrystalBeam.putPoint(beam, "left", turret.beam.muzzles.get(0));
            CrystalBeam.putPoint(beam, "right", turret.beam.muzzles.get(1));
            CrystalBeam.putPoint(beam, "center", turret.beam.muzzles.get(2));
            CrystalBeam.putPoint(beam, "convergence", turret.beam.convergence);
            CrystalBeam.putPoint(beam, "end", turret.beam.end);
            beam.putBoolean("assemblyClear", turret.beam.assemblyClear);
            beam.putBoolean("firing", turret.status == Status.FIRING);
            tag.put("beam", beam);
        }
        turret.lastVisual = tag;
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

    private static Turret load(ItemStack stack, TurretWeapon weapon) {
        Turret turret = new Turret(weapon);
        CompoundTag data = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag()
                .getCompound(STACK_DATA);
        turret.energy = Mth.clamp(data.getInt("Energy"), 0, weapon.capacity());
        turret.enabled = !data.contains("Enabled") || data.getBoolean("Enabled");
        turret.cooldown = Mth.clamp(data.getInt("Cooldown"), 0, weapon.cooldown);
        if (data.getBoolean("WasFiring")) {
            turret.cooldown = weapon.cooldown;
        }
        return turret;
    }

    static void setInitialEnergy(ItemStack stack, int energy) {
        var weapon = TurretWeapon.of(stack.getItem());
        if (weapon == null) return;
        CompoundTag root = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        CompoundTag data = root.getCompound(STACK_DATA);
        data.putInt("Energy", Mth.clamp(energy, 0, weapon.capacity()));
        root.put(STACK_DATA, data);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(root));
    }

    private void save(ItemStack stack, Turret turret) {
        boolean firing = turret.status == Status.FIRING;
        CompoundTag root = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        CompoundTag data = new CompoundTag();
        data.putInt("Energy", Mth.clamp(turret.energy, 0, turret.weapon.capacity()));
        data.putBoolean("Enabled", turret.enabled);
        data.putInt("Cooldown", firing ? turret.weapon.cooldown : turret.cooldown);
        data.putBoolean("WasFiring", firing);
        root.put(STACK_DATA, data);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(root));
    }

    void clear() {
        turrets.clear();
    }

    enum Status {
        DISABLED, STANDBY, NO_ENERGY, IDLE, TRACKING, CHARGING, FIRING, COOLDOWN
    }

    private static final class Turret {
        // Published tags are immutable. Never mutate the previous synced entity snapshot.
        private CompoundTag lastVisual;

        private boolean visualChanged() {
            var old = lastVisual;
            return old == null || beam != null || old.contains("beam")
                    || old.getInt("energy") != energy || old.getBoolean("enabled") != enabled
                    || !status.name().equals(old.getString("state"))
                    || old.getFloat("yaw") != yaw || old.getFloat("pitch") != pitch
                    || old.getFloat("yawOld") != yawOld || old.getFloat("pitchOld") != pitchOld
                    || old.getInt("charge") != chargeTicks || old.getInt("cooldown") != cooldown
                    || (old.contains("lastShot") ? old.getLong("lastShot") : -1L) != lastShot;
        }

        private final TurretWeapon weapon;
        private int energy;
        private boolean enabled = true;
        private int cooldown;
        private int scanTicks = SEARCH_INTERVAL - 1;
        private int chargeTicks;
        private int fireTicks;
        private long lastShot = -1;
        private float yaw;
        private float pitch;
        private float yawOld;
        private float pitchOld;
        private LivingEntity target;
        private Status status = Status.STANDBY;
        private Beam beam;
        private Bubble bubble;
        private ArmamentAttack attack;

        private Turret(TurretWeapon weapon) {
            this.weapon = weapon;
        }

        private void returnToNeutral() {
            yaw = Mth.approachDegrees(yaw, 0, MAX_YAW_STEP);
            pitch = Mth.approach(pitch, 0, MAX_PITCH_STEP);
        }
    }

    record Beam(List<Vec3> muzzles, Vec3 convergence, Vec3 end, boolean assemblyClear,
                        LivingEntity hitEntity) {}
}

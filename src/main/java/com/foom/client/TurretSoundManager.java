package com.foom.client;

import com.foom.entity.Caterpillar;
import com.foom.equipment.EquipmentLayout.Address;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

final class TurretSoundManager {
    private static final Map<Key, BeamLoop> LOOPS = new HashMap<>();

    private TurretSoundManager() {}

    static void update(Caterpillar mount, Address address, CompoundTag turret) {
        Key key = new Key(mount.getUUID(), address.segment());
        if (!turret.getString("state").equals("FIRING") || !mount.isAlive()) {
            stop(key);
            return;
        }
        BeamLoop loop = LOOPS.get(key);
        if (loop == null || loop.isStopped()) {
            loop = new BeamLoop(key, mount, address);
            LOOPS.put(key, loop);
            Minecraft.getInstance().getSoundManager().play(loop);
        } else {
            loop.moveToBeam(turret);
        }
    }

    private static void stop(Key key) {
        BeamLoop loop = LOOPS.remove(key);
        if (loop != null) {
            loop.stopLoop();
        }
    }

    private record Key(java.util.UUID entity, int segment) {}

    private static final class BeamLoop extends AbstractTickableSoundInstance {
        private final Key key;
        private final Caterpillar mount;
        private final Address address;

        private BeamLoop(Key key, Caterpillar mount, Address address) {
            super(SoundEvents.BEACON_AMBIENT, SoundSource.PLAYERS, RandomSource.create());
            this.key = key;
            this.mount = mount;
            this.address = address;
            looping = true;
            delay = 0;
            volume = 0.38F;
            pitch = 0.9F;
            moveToBeam(mount.equipment().turretVisual(address));
        }

        private void moveToBeam(CompoundTag turret) {
            CompoundTag beam = turret.getCompound("beam");
            CompoundTag convergence = beam.getCompound("convergence");
            x = (float) convergence.getDouble("x");
            y = (float) convergence.getDouble("y");
            z = (float) convergence.getDouble("z");
        }

        private void stopLoop() {
            stop();
        }

        @Override
        public void tick() {
            Minecraft minecraft = Minecraft.getInstance();
            if (mount.isRemoved() || !mount.isAlive() || minecraft.level != mount.level()
                    || !mount.equipment().turretVisual(address).getString("state").equals("FIRING")) {
                stop();
                if (LOOPS.get(key) == this) {
                    LOOPS.remove(key);
                }
                return;
            }
            moveToBeam(mount.equipment().turretVisual(address));
        }
    }
}

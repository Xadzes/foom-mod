package com.foom.entity;

import com.foom.FoomSounds;
import com.foom.equipment.TurretWeapon;
import com.foom.model.TurretRig.ShotPose;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

final class WeaponEffects {
    private WeaponEffects() {}

    static void fire(ServerLevel level, Caterpillar mount, TurretWeapon weapon, ShotPose shot) {
        Vec3 p = shot.center();
        float volume = switch (weapon.size()) {
            case SMALL -> .42F;
            case LARGE -> .85F;
            default -> .58F;
        };
        level.playSound(null, p.x, p.y, p.z, FoomSounds.shot(weapon), mount.getSoundSource(),
                volume, .98F + level.random.nextFloat() * .04F);
        switch (weapon) {
            case SPUTNIK -> burst(level, p, ParticleTypes.END_ROD, 4, .04, .055);
            case CRYSTAL -> {
                for (var muzzle : shot.muzzles()) burst(level, muzzle, ParticleTypes.WITCH, 3, .025, .04);
            }
            case SPEAR -> ring(level, shot, ParticleTypes.REVERSE_PORTAL, .21);
            case SPARK -> burst(level, p, ParticleTypes.SMALL_FLAME, 5, .04, .08);
            case FIRE -> burst(level, p, ParticleTypes.LAVA, 3, .12, .02);
            case VOLCANO -> burst(level, p, ParticleTypes.CAMPFIRE_COSY_SMOKE, 5, .15, .035);
            case HAMMER -> burst(level, p, ParticleTypes.CRIT, 6, .06, .12);
            case EARTH -> burst(level, p, ParticleTypes.SMOKE, 3, .08, .045);
            case CATACLYSM -> burst(level, p, ParticleTypes.POOF, 13, .32, .09);
            case DROP -> burst(level, p, ParticleTypes.SPLASH, 5, .05, .06);
            case WATER -> ring(level, shot, ParticleTypes.BUBBLE_POP, .15);
            case WHIRLPOOL -> ring(level, shot, ParticleTypes.DOLPHIN, .29);
            case ICICLE -> burst(level, p, ParticleTypes.SNOWFLAKE, 5, .04, .065);
            case CRYOSTASIS -> burst(level, p, ParticleTypes.ITEM_SNOWBALL, 8, .075, .11);
            case ABSOLUTE_ZERO -> ring(level, shot, ParticleTypes.SNOWFLAKE, .36);
            case DISCHARGE -> burst(level, p, ParticleTypes.ELECTRIC_SPARK, 5, .035, .08);
            case CASCADE -> ring(level, shot, ParticleTypes.ELECTRIC_SPARK, .23);
            case THUNDERER -> burst(level, p.add(0,.35,0), ParticleTypes.ELECTRIC_SPARK, 18, .16, .19);
            case PARASITE -> burst(level, p, ParticleTypes.SQUID_INK, 4, .05, .02);
            case VAMPIRE -> burst(level, p, ParticleTypes.DAMAGE_INDICATOR, 3, .08, .025);
            case DEVOURER -> burst(level, p, ParticleTypes.PORTAL, 15, .18, .24);
        }
    }

    private static void burst(ServerLevel level, Vec3 point, ParticleOptions type, int count, double width, double speed) {
        level.sendParticles(type, point.x, point.y, point.z, count, width, width, width, speed);
    }

    private static void ring(ServerLevel level, ShotPose shot, ParticleOptions type, double radius) {
        Vec3 right = shot.forward().cross(new Vec3(0,1,0)).normalize().scale(radius);
        Vec3 up = right.cross(shot.forward());
        for (int i = 0; i < 8; i++) {
            double angle = i * Math.PI / 4;
            Vec3 v = right.scale(Math.cos(angle)).add(up.scale(Math.sin(angle)));
            Vec3 p = shot.center().add(v);
            level.sendParticles(type, p.x,p.y,p.z, 0, v.x,v.y,v.z, .16);
        }
    }
}

package com.foom.crystal;

import com.foom.FoomSounds;
import java.util.function.Supplier;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.neoforge.common.util.DeferredSoundType;
import org.joml.Vector3f;

public enum CrystalClusterEffects {
    ETHER(9, FoomSounds.ETHER_CLUSTER_AMBIENT, FoomSounds.ETHER_CLUSTER_HIT, FoomSounds.ETHER_CLUSTER_BREAK,
            0.32F, 10, new DustParticleOptions(new Vector3f(0.71F, 0.33F, 1.0F), 0.64F), null),
    ASCENDED_ETHER(0, FoomSounds.ETHER_CLUSTER_AMBIENT, FoomSounds.ETHER_CLUSTER_HIT, FoomSounds.ETHER_CLUSTER_BREAK,
            0.32F, 10, new DustParticleOptions(new Vector3f(0.25F, 0.66F, 1.0F), 0.64F), null),
    FIRE(12, FoomSounds.FIRE_CLUSTER_AMBIENT, FoomSounds.FIRE_CLUSTER_HIT, FoomSounds.FIRE_CLUSTER_BREAK,
            0.30F, 13, ParticleTypes.SMALL_FLAME, ParticleTypes.SMOKE),
    WATER(5, FoomSounds.WATER_CLUSTER_AMBIENT, FoomSounds.WATER_CLUSTER_HIT, FoomSounds.WATER_CLUSTER_BREAK,
            0.22F, 14, ParticleTypes.BUBBLE_POP, null),
    ICE(4, FoomSounds.ICE_CLUSTER_AMBIENT, FoomSounds.ICE_CLUSTER_HIT, FoomSounds.ICE_CLUSTER_BREAK,
            0.22F, 14, ParticleTypes.SNOWFLAKE, null),
    LIGHTNING(8, FoomSounds.LIGHTNING_CLUSTER_AMBIENT, FoomSounds.LIGHTNING_CLUSTER_HIT, FoomSounds.LIGHTNING_CLUSTER_BREAK,
            0.22F, 14, ParticleTypes.ELECTRIC_SPARK, null),
    DARKNESS(3, FoomSounds.DARKNESS_CLUSTER_AMBIENT, FoomSounds.DARKNESS_CLUSTER_HIT, FoomSounds.DARKNESS_CLUSTER_BREAK,
            0.22F, 14, ParticleTypes.SQUID_INK, null),
    EARTH(8, FoomSounds.EARTH_CLUSTER_AMBIENT, FoomSounds.EARTH_CLUSTER_HIT, FoomSounds.EARTH_CLUSTER_BREAK,
            0.29F, 12, new DustParticleOptions(new Vector3f(0.65F, 0.81F, 0.23F), 0.67F),
            new DustParticleOptions(new Vector3f(1.0F, 0.73F, 0.23F), 0.54F));

    private final int light;
    private final Supplier<SoundEvent> ambient;
    private final SoundType sound;
    private final float ambientVolume;
    private final int particleRoll;
    private final ParticleOptions particle;
    private final ParticleOptions rareParticle;

    CrystalClusterEffects(int light, Supplier<SoundEvent> ambient, Supplier<SoundEvent> hit,
                         Supplier<SoundEvent> broken, float ambientVolume, int particleRoll,
                         ParticleOptions particle, ParticleOptions rareParticle) {
        this.light = light;
        this.ambient = ambient;
        this.ambientVolume = ambientVolume;
        this.particleRoll = particleRoll;
        this.particle = particle;
        this.rareParticle = rareParticle;
        var vanilla = SoundType.AMETHYST_CLUSTER;
        this.sound = new DeferredSoundType(vanilla.getVolume(), vanilla.getPitch(), broken,
                vanilla::getStepSound, vanilla::getPlaceSound, hit, vanilla::getFallSound);
    }

    BlockBehaviour.Properties properties() {
        return BlockBehaviour.Properties.of().strength(1.5F).noOcclusion()
                .requiresCorrectToolForDrops().sound(sound).lightLevel(state -> light);
    }

    public SoundEvent ambient() {
        return ambient.get();
    }

    public float ambientVolume() {
        return ambientVolume;
    }

    public ParticleOptions sampleParticle(RandomSource random) {
        if (random.nextInt(particleRoll) != 0) return null;
        return rareParticle != null && random.nextInt(8) == 0 ? rareParticle : particle;
    }
}

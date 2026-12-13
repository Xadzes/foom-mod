package com.foom.client;

import com.foom.crystal.CrystalClusterEffects;
import java.lang.ref.WeakReference;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;

public final class CrystalClusterVisuals {
    static final int AMBIENT_GAP = 90;
    static final int PARTICLES_PER_TICK = 2;
    private static final double AMBIENT_RANGE_SQUARED = 10 * 10;

    private static WeakReference<Level> currentLevel = new WeakReference<>(null);
    private static long nextAmbientTick;
    private static long nextWaterBurst;
    private static long particleTick;
    private static int particlesThisTick;

    public static void animate(Level level, BlockPos pos, Direction growth, CrystalClusterEffects effects, RandomSource random) {
        long tick = level.getGameTime();
        trackLevel(level, tick);
        double x = pos.getX() + 0.5;
        double y = pos.getY() + 0.5;
        double z = pos.getZ() + 0.5;
        if (tick >= nextAmbientTick && random.nextInt(10) == 0
                && Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceToSqr(x, y, z) <= AMBIENT_RANGE_SQUARED) {
            nextAmbientTick = tick + AMBIENT_GAP;
            level.playLocalSound(x, y, z, effects.ambient(), SoundSource.BLOCKS, effects.ambientVolume(),
                    0.93F + random.nextFloat() * 0.14F, false);
        }
        if (particleTick != tick) {
            particleTick = tick;
            particlesThisTick = 0;
        }
        if (effects == CrystalClusterEffects.WATER || particlesThisTick >= PARTICLES_PER_TICK) return;
        var particle = effects.sampleParticle(random);
        if (particle == null) return;
        particlesThisTick++;
        MineralAccents.offer(level, pos, effects);
        double reach = 0.28 + random.nextDouble() * 0.24;
        level.addParticle(particle, x + growth.getStepX() * reach + jitter(random, 0.38),
                y + growth.getStepY() * reach + jitter(random, 0.22),
                z + growth.getStepZ() * reach + jitter(random, 0.38),
                jitter(random, 0.035), 0.025 + random.nextDouble() * 0.035, jitter(random, 0.035));
    }

    public static void animateWater(Level level, BlockPos pos, Direction growth, boolean submerged, RandomSource random) {
        long tick = level.getGameTime();
        trackLevel(level, tick);
        if (tick < nextWaterBurst || random.nextInt(8) != 0
                || Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()
                .distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > AMBIENT_RANGE_SQUARED) return;

        nextWaterBurst = tick + 26 + random.nextInt(25);
        var type = submerged ? ParticleTypes.BUBBLE_COLUMN_UP : ParticleTypes.BUBBLE_POP;
        int count = 2 + random.nextInt(2);
        for (int i = 0; i < count; i++) {
            level.addParticle(type,
                    pos.getX() + 0.5 + growth.getStepX() * 0.17 + jitter(random, 0.28),
                    pos.getY() + 0.58 + growth.getStepY() * 0.14 + jitter(random, 0.12),
                    pos.getZ() + 0.5 + growth.getStepZ() * 0.17 + jitter(random, 0.28),
                    jitter(random, 0.012), 0.025 + random.nextDouble() * 0.015, jitter(random, 0.012));
        }
    }

    private static void trackLevel(Level level, long tick) {
        if (currentLevel.get() == level) return;
        currentLevel = new WeakReference<>(level);
        nextAmbientTick = tick;
        nextWaterBurst = tick;
        particleTick = tick;
        particlesThisTick = 0;
    }

    private static double jitter(RandomSource random, double width) {
        return (random.nextDouble() - 0.5) * width;
    }

    private CrystalClusterVisuals() {}
}

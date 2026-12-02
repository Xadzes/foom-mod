package com.foom.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;

final class TurretBubbleParticle extends TextureSheetParticle {
    private TurretBubbleParticle(ClientLevel level, double x, double y, double z, double dx, double dy, double dz) {
        super(level, x, y, z);
        xd = dx;
        yd = dy;
        zd = dz;
        friction = 1;
        hasPhysics = false;
        quadSize = 0.43F;
        lifetime = 1;
    }

    static ParticleProvider<SimpleParticleType> provider(SpriteSet sprites) {
        return (options, level, x, y, z, dx, dy, dz) -> {
            var bubble = new TurretBubbleParticle(level, x, y, z, dx, dy, dz);
            bubble.pickSprite(sprites);
            return bubble;
        };
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    @Override
    protected int getLightColor(float partialTick) {
        return 0xF000F0;
    }
}

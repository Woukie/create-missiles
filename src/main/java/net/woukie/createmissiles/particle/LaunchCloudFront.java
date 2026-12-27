package net.woukie.createmissiles.particle;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.PlayerCloudParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.core.particles.SimpleParticleType;
import org.jetbrains.annotations.NotNull;

public class LaunchCloudFront extends PlayerCloudParticle {
    protected LaunchCloudFront(ClientLevel level, double x, double y, double z, double vX, double vY, double vZ, SpriteSet sprites) {
        super(level, x, y, z, vX, vY, vZ, sprites);
        this.friction = 0.9f;
    }

    @Override
    public float getQuadSize(float scaleFactor) {
        return this.quadSize * scaleFactor;
    }

    public static class Provider implements ParticleProvider<SimpleParticleType> {
        private final SpriteSet sprites;

        public Provider(SpriteSet sprites) {
            this.sprites = sprites;
        }

        @Override
        public Particle createParticle(@NotNull SimpleParticleType type, @NotNull ClientLevel level, double x, double y, double z, double vX, double vY, double vZ) {
            return new LaunchCloudFront(level, x, y, z, vX, vY, vZ, this.sprites);
        }
    }
}

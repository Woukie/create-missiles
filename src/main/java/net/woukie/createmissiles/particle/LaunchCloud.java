package net.woukie.createmissiles.particle;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.PlayerCloudParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.NotNull;
import org.joml.Vector3d;

public class LaunchCloud extends PlayerCloudParticle {

    protected LaunchCloud(ClientLevel level, double x, double y, double z, double vX, double vY, double vZ, LaunchCloudOptions options, SpriteSet sprites) {
        super(level, x, y, z, vX, vY, vZ, sprites);
        this.lifetime = options.lifetime();
        this.quadSize = (float) (2.5f * options.size() * this.quadSize * (0.5f + Math.random() / 2f));
        this.friction = 0.96f;
    }

    public void missileNearby(Vector3d start, Vector3d end, Vector3d velocity) {
        var path = new Vector3d(end).sub(start);
        var progress = Mth.clamp(new Vector3d(x, y, z).sub(start).dot(path) / path.lengthSquared(), 0, 1);
        var distanceSquared = new Vector3d(start).fma(progress, path).distanceSquared(x, y, z);

        var p = 0.5 * progress * Math.exp(-distanceSquared / 4);
        xd = Mth.lerp(p, xd, velocity.x);
        yd = Mth.lerp(p, yd, velocity.y);
        zd = Mth.lerp(p, zd, velocity.z);
    }

    public static class Provider implements ParticleProvider<LaunchCloudOptions> {
        private final SpriteSet sprites;

        public Provider(SpriteSet sprites) {
            this.sprites = sprites;
        }

        @Override
        public Particle createParticle(@NotNull LaunchCloudOptions options, @NotNull ClientLevel level, double x, double y, double z, double vX, double vY, double vZ) {
            return new LaunchCloud(level, x, y, z, vX, vY, vZ, options, this.sprites);
        }
    }
}

package net.woukie.createmissiles.particle;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.NoRenderParticle;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.core.particles.SimpleParticleType;
import net.woukie.createmissiles.registry.ParticleTypes;
import org.jetbrains.annotations.NotNull;
import org.joml.Vector3d;

public class LaunchEmitter extends NoRenderParticle {

    protected LaunchEmitter(ClientLevel level, double x, double y, double z) {
        super(level, x, y, z);
        this.lifetime = 20;
    }

    // TODO:
    // shockwave, radiate outwards @ peed sound & sample few random blocks, check for edge air/surface and spawn particle there (may need subtick)
    // pull shockwave particles in a bit as rocket go up?
    // vent/blast out from cog gap @ edges of launch pad
    // explosion front needs to be faster than missile
    // missile to drag particles as it exits cloud (how? also won't always surface vertically, or before rotating, may need to model air dynamics D: )
    // white meth cloud type explosion, short fire-ey start
    @Override
    public void tick() {
//        if (age == 0) {
//            for (int i = 0; i < 40; i++) {
//                var velocity = new Vector3d(0, 0, 1)
//                        .rotateAxis(random.nextDouble() * Math.PI * 2, 1, 0, 0)
//                        .rotateAxis(random.nextDouble() * Math.PI * 2, 0, 1, 0);
//
//                level.addParticle(ParticleTypes.LAUNCH_CLOUD_FRONT.get(), true, x, y, z, velocity.x, velocity.y, velocity.z);
//            }
//        }
//
//        double frontDistance = (1 - Math.pow(0.9f, age)) / 0.1f;
//        double surfaceArea = 4 * Math.PI * frontDistance * frontDistance;
//        for (int i = 0; i < surfaceArea / 3; i++) {
//            var pos = new Vector3d(0, 0, frontDistance - random.nextDouble() / 3)
//                    .rotateAxis(random.nextDouble() * Math.PI * 2, 1, 0, 0)
//                    .rotateAxis(random.nextDouble() * Math.PI * 2, 0, 1, 0);
//            level.addParticle(net.minecraft.core.particles.ParticleTypes.CLOUD, true, x + pos.x, y + pos.y, z + pos.z, 0, 0, 0);
//        }

        if (++age >= lifetime) remove();
    }

    public static class Provider implements ParticleProvider<SimpleParticleType> {
        @Override
        public Particle createParticle(@NotNull SimpleParticleType type, @NotNull ClientLevel level, double x, double y, double z, double vX, double vY, double vZ) {
            return new LaunchEmitter(level, x, y, z);
        }
    }
}

package net.woukie.createmissiles.client;

import com.google.common.collect.EvictingQueue;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.Particle;
import net.minecraft.core.particles.ParticleOptions;
import net.woukie.createmissiles.mixin.ParticleEngineAccessor;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3d;

// Add particles to the particle engine directly without queuing it for the next tick.
// TODO: make an accessor for friction
public class SubTickParticles {
    private static final int MAX_PARTICLES_PER_RENDER_TYPE = 16384;

    public static @Nullable Particle addParticle(ParticleOptions options, Vector3d position, Vector3d velocity, double friction, float partialTick) {
        // where it should have spawned if it were spawned at the start of this tick and just so happened to pass through the position we want. also adjusted velocity
        Vector3d step = new Vector3d(velocity).mul(Math.pow(friction, -partialTick));
        Vector3d start = new Vector3d(step).mul(-partialTick).add(position);

        var engine = (ParticleEngineAccessor) Minecraft.getInstance().particleEngine;
        Particle particle = engine.createmissiles$makeParticle(options, start.x, start.y, start.z, step.x, step.y, step.z);
        if (particle == null) return null;
        particle.tick();

        engine.createmissiles$getParticles()
                .computeIfAbsent(particle.getRenderType(), type -> EvictingQueue.create(MAX_PARTICLES_PER_RENDER_TYPE))
                .add(particle);
        return particle;
    }
}

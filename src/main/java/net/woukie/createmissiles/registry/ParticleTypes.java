package net.woukie.createmissiles.registry;

import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.Registries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.woukie.createmissiles.CreateMissiles;

public class ParticleTypes {
    public static final DeferredRegister<ParticleType<?>> PARTICLE_TYPES =
            DeferredRegister.create(Registries.PARTICLE_TYPE, CreateMissiles.MOD_ID);

    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> BUILD_SHRAPNEL = PARTICLE_TYPES.register("build_shrapnel", SimpleParticleType::new);
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> RCS_CLOUD = PARTICLE_TYPES.register("rcs_cloud", SimpleParticleType::new);
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> LAUNCH_EMITTER = PARTICLE_TYPES.register("launch_emitter", SimpleParticleType::new);
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> LAUNCH_CLOUD_FRONT = PARTICLE_TYPES.register("launch_cloud_front", SimpleParticleType::new);

    public static void init(IEventBus modBus) {
        CreateMissiles.LOGGER.info("Registering particles for " + CreateMissiles.NAME);
        PARTICLE_TYPES.register(modBus);
    }

    public static class SimpleParticleType extends net.minecraft.core.particles.SimpleParticleType {
        public SimpleParticleType() {
            super(true);
        }
    }
}

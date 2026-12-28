package net.woukie.createmissiles.particle;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.ExtraCodecs;
import net.woukie.createmissiles.registry.ParticleTypes;
import org.jetbrains.annotations.NotNull;

public record LaunchCloudOptions(float size, int lifetime) implements ParticleOptions {
    public static final MapCodec<LaunchCloudOptions> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            ExtraCodecs.POSITIVE_FLOAT.fieldOf("size").forGetter(LaunchCloudOptions::size),
            ExtraCodecs.POSITIVE_INT.fieldOf("lifetime").forGetter(LaunchCloudOptions::lifetime)
    ).apply(instance, LaunchCloudOptions::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, LaunchCloudOptions> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.FLOAT, LaunchCloudOptions::size,
            ByteBufCodecs.VAR_INT, LaunchCloudOptions::lifetime,
            LaunchCloudOptions::new
    );

    @Override
    public @NotNull ParticleType<LaunchCloudOptions> getType() {
        return ParticleTypes.LAUNCH_CLOUD.get();
    }
}

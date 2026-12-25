package net.woukie.createmissiles.particle;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.PlayerCloudParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.NotNull;

public class RCSCloud extends PlayerCloudParticle {
    private static final int FRAME_COUNT = 6;

    private final float spawnPartialTick;
    private int frame;

    protected RCSCloud(ClientLevel level, double x, double y, double z, double vX, double vY, double vZ, SpriteSet sprites) {
        super(level, x, y, z, vX, vY, vZ, sprites);
        this.lifetime = 3;
        this.friction = 1;
        this.spawnPartialTick = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
        setColor(1, 1, 1);
    }

    @Override
    public void render(@NotNull VertexConsumer buffer, @NotNull Camera camera, float partialTick) {
        float ticksSinceSpawn = age - 1 + partialTick - spawnPartialTick;
        float progress = Mth.clamp(ticksSinceSpawn / Math.max(lifetime - 1, 1), 0, 1);
        frame = Math.min((int) (progress * FRAME_COUNT), FRAME_COUNT - 1);
        setAlpha(1 - progress);
        super.render(buffer, camera, partialTick);
    }

    @Override
    protected float getV0() {
        return sprite.getV((float) frame / FRAME_COUNT);
    }

    @Override
    protected float getV1() {
        return sprite.getV((float) (frame + 1) / FRAME_COUNT);
    }

    @Override
    public float getQuadSize(float scaleFactor) {
        return this.quadSize / 2f;
    }

    public static class Provider implements ParticleProvider<SimpleParticleType> {
        private final SpriteSet sprites;

        public Provider(SpriteSet sprites) {
            this.sprites = sprites;
        }

        @Override
        public Particle createParticle(@NotNull SimpleParticleType type, @NotNull ClientLevel level, double x, double y, double z, double vX, double vY, double vZ) {
            return new RCSCloud(level, x, y, z, vX, vY, vZ, this.sprites);
        }
    }
}

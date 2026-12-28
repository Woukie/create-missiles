package net.woukie.createmissiles.particle;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.NoRenderParticle;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.woukie.createmissiles.client.SubTickParticles;
import net.woukie.createmissiles.entity.MissileEntity;
import org.jetbrains.annotations.NotNull;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.List;

public class LaunchEmitter extends NoRenderParticle {
    private static final double SHOCKWAVE_SPEED = 17;

    private final double verticalVelocity;
    private final double shockwaveDistance;
    private double lastFrameTime = 0;

    private final List<LaunchCloud> clouds = new ArrayList<>();

    protected LaunchEmitter(ClientLevel level, double x, double y, double z, double verticalVelocity) {
        super(level, x, y, z);
        this.lifetime = 240;
        this.verticalVelocity = verticalVelocity;
        this.shockwaveDistance = verticalVelocity * 30;
    }

    @Override
    public void tick() {
        if (++age >= lifetime) remove();

        clouds.removeIf(cloud -> !cloud.isAlive());
        if (clouds.isEmpty()) return;

        var area = AABB.ofSize(new Vec3(x, y, z), 64, 64, 64);
        for (var missile : level.getEntitiesOfClass(MissileEntity.class, area)) {
            var velocity = missile.getVelocity();
            if (velocity.lengthSquared() < 1e-3) continue;

            var start = missile.getNozzlePosition(0).fma(-3, velocity);
            var end = missile.getNozzlePosition(1);
            clouds.forEach(cloud -> cloud.missileNearby(start, end, velocity));
        }
    }

    float horizontalVelocity = 0.1f;
    public void onRenderFrame(float partialTick) {
        double time = age + partialTick;

        expandShockwave(time, partialTick);

        var burstTime = Math.min(time, 1) - Math.min(lastFrameTime, 1);
        var count = Mth.floor(48 * verticalVelocity * burstTime + random.nextDouble());
        for (int i = 0; i < count; i++) {
            var origin = new Vector3d(x, y, z);
            var velocity = new Vector3d(horizontalVelocity * random.nextGaussian(), (random.nextGaussian() + 1) * verticalVelocity / 2, horizontalVelocity * random.nextGaussian());
            var particle = SubTickParticles.addParticle(new LaunchCloudOptions(0.25f + random.nextFloat() / 2f, 20 + (int)(30 * random.nextFloat())), origin, velocity, 0.96, partialTick);
            if (particle instanceof LaunchCloud cloud) clouds.add(cloud);
        }

        lastFrameTime = time;
    }

    private void expandShockwave(double time, float partialTick) {
        var previousRadius = lastFrameTime * SHOCKWAVE_SPEED;
        if (previousRadius >= shockwaveDistance) return;
        var radius = time * SHOCKWAVE_SPEED;

        var picks = Mth.floor(5000 * verticalVelocity * (time - lastFrameTime) + random.nextDouble());
        for (int i = 0; i < picks; i++) {
            var distance = Mth.lerp(random.nextDouble(), previousRadius, radius);
            var progress = distance / shockwaveDistance;
            if (random.nextDouble() >= Math.min(progress * 2, 1) * (1 - progress)) continue;

            var point = new Vector3d(random.nextGaussian(), random.nextGaussian(), random.nextGaussian()).normalize(distance).add(x, y, z);
            var pos = BlockPos.containing(point.x, point.y, point.z);

            var state = level.getBlockState(pos);
            if (state.isAir() || !state.shouldSpawnTerrainParticles()) continue;

            var shape = state.getShape(level, pos);
            if (shape.isEmpty()) continue;
            var bounds = shape.bounds().move(pos);

            for (var face : Direction.values()) {
                if (!level.getBlockState(pos.relative(face)).isAir()) continue;
                var position = new Vector3d(facePoint(face, Direction.Axis.X, bounds), facePoint(face, Direction.Axis.Y, bounds), facePoint(face, Direction.Axis.Z, bounds));
                var velocity = new Vector3d(position).sub(x, y, z).setComponent(face.getAxis().ordinal(), 0).normalize(-0.05f);
                SubTickParticles.addParticle(new LaunchCloudOptions(0.25f, 10 + (int)(30 * random.nextFloat())), position, velocity, 0.96, partialTick);
            }
        }
    }

    private double facePoint(Direction face, Direction.Axis axis, AABB bounds) {
        if (face.getAxis() != axis) return Mth.lerp(random.nextDouble(), bounds.min(axis), bounds.max(axis));
        return face.getAxisDirection() == Direction.AxisDirection.POSITIVE ? bounds.max(axis) + 0.05 : bounds.min(axis) - 0.05;
    }

    public static class Provider implements ParticleProvider<SimpleParticleType> {
        @Override
        public Particle createParticle(@NotNull SimpleParticleType type, @NotNull ClientLevel level, double x, double y, double z, double vX, double vY, double vZ) {
            return new LaunchEmitter(level, x, y, z, vY);
        }
    }
}

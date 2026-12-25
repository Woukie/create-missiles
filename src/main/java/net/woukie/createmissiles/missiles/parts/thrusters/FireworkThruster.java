package net.woukie.createmissiles.missiles.parts.thrusters;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.level.Level;
import net.woukie.createmissiles.CreateMissiles;
import net.woukie.createmissiles.block.navigationpanel.NavigationPanelBlockEntity;
import net.woukie.createmissiles.client.SubTickParticles;
import net.woukie.createmissiles.entity.MissileEntity;
import net.woukie.createmissiles.missiles.Trajectory;
import net.woukie.createmissiles.missiles.parts.ChassisType;
import net.woukie.createmissiles.missiles.parts.ThrusterType;
import net.woukie.createmissiles.missiles.parts.WarheadType;
import net.woukie.createmissiles.missiles.trajectories.BallisticTrajectory;
import net.woukie.createmissiles.registry.PartTypes;
import org.joml.Vector3d;

public class FireworkThruster extends ThrusterType {
    @Override
    public Trajectory constructTrajectory(CompoundTag data, MinecraftServer server) {
        return new BallisticTrajectory(data, server);
    }

    @Override
    public void onRenderFrame(MissileEntity entity, float partialTick) {
        Level level = entity.level();
        RandomSource random = level.getRandom();
        Vector3d nozzle = entity.getNozzlePosition(partialTick);

        var isBurning = entity.isBurning();
        var wasBurning = entity.wasBurning();
        if (isBurning || wasBurning) {
            Vector3d velocity = entity.getExhaustDirection(partialTick).mul(2).add(entity.getVelocity(partialTick));
            if (!isBurning) {
                level.addParticle(ParticleTypes.FLASH, true, nozzle.x, nozzle.y, nozzle.z, 0, 0, 0);
                for (int i = 0; i < 12; i++) {
                    level.addParticle(ParticleTypes.POOF, true, nozzle.x, nozzle.y, nozzle.z, velocity.x + random.nextGaussian() * 0.2, velocity.y + random.nextGaussian() * 0.2, velocity.z + random.nextGaussian() * 0.2);
                }
            }
            velocity.add(random.nextGaussian() * 0.05, random.nextGaussian() * 0.05, random.nextGaussian() * 0.05);
            SubTickParticles.addParticle(ParticleTypes.CLOUD, nozzle, velocity, 0.96, partialTick);
        }

        float rcsThrust = entity.getRcsAngularAcceleration();
        if (Math.abs(rcsThrust) > 0.05 && PartTypes.get(entity.getChassisType()) instanceof ChassisType chassisType) {
            Vector3d chassisTop = entity.getExhaustDirection(partialTick).mul(-(getLength() + chassisType.getLength())).add(nozzle);
            Vector3d velocity = entity.getPitchUpDirection().mul(-rcsThrust * 2f).add(entity.getVelocity(partialTick));
            SubTickParticles.addParticle(net.woukie.createmissiles.registry.ParticleTypes.RCS_CLOUD.get(), chassisTop, velocity, 1, partialTick);
        }
    }

    @Override
    public Trajectory createTrajectory(Level level, Vector3d start, Vector3d target, WarheadType warheadType, ChassisType chassisType, ThrusterType thrusterType, Container container, double launchAngle, NavigationPanelBlockEntity navPanel) {
        return new BallisticTrajectory(level, start, target, warheadType, chassisType, thrusterType, container, launchAngle, navPanel.getThrustDurationPercent(), navPanel.getInitialVelocity(), navPanel.getIgnitionTick(), navPanel.getPitchoverTick());
    }

    @Override
    public float getThrust() {
        return 7200f;
    }

    @Override
    public float getSpecificImpulse() {
        return 230f;
    }

    @Override
    public float getPropellantDensity() {
        return 1770f;
    }

    @Override
    public float getMass() {
        return 10f;
    }

    @Override
    public float getFinSize() {
        return 0.30f;
    }

    @Override
    public float getLength() {
        return 0.4375f;
    }

    @Override
    public void onLaunch(Trajectory trajectory, ServerLevel level) {
        var p = trajectory.getPosition();
        level.playSound(null, p.x, p.y, p.z, SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.NEUTRAL, 1, 1);
    }

    @Override
    public ResourceLocation getResourceLocation() {
        return ResourceLocation.fromNamespaceAndPath(CreateMissiles.MOD_ID, "firework_thruster");
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("thrusters.createmissiles.firework_thruster");
    }
}

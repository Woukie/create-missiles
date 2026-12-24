package net.woukie.createmissiles.missiles.parts;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.level.Level;
import net.woukie.createmissiles.block.navigationpanel.NavigationPanelBlockEntity;
import net.woukie.createmissiles.missiles.Trajectory;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3d;

import static net.woukie.createmissiles.missiles.MissileStats.STANDARD_GRAVITY;

public abstract class ThrusterType extends MissilePartType {
    @Override
    public int getStartSlot() {
        return 64;
    }

    @Override
    public int getEndSlot() {
        return 96;
    }

    public abstract Trajectory constructTrajectory(CompoundTag data, MinecraftServer server);

    public abstract Trajectory createTrajectory(Level level, Vector3d start, Vector3d target, WarheadType warheadType, ChassisType chassisType, ThrusterType thrusterType, @Nullable Container container, double launchAngle, NavigationPanelBlockEntity navPanel);

    public abstract float getThrust();
    public abstract float getSpecificImpulse();
    public abstract float getPropellantDensity();
    public abstract float getFinSize();

    public double getVolumetricFlowRate() {
        return getThrust() / (getSpecificImpulse() * STANDARD_GRAVITY) / getPropellantDensity();
    }

    @Override
    public void registerJEIStats(MutableComponent component) {
        super.registerJEIStats(component);
        component.append(Component.translatable("description.jei.createmissiles.generic.thrust", Float.toString(getThrust())));
        component.append("\n");
        component.append(Component.translatable("description.jei.createmissiles.generic.specific_impulse", Float.toString(getSpecificImpulse())));
        component.append("\n");
        component.append(Component.translatable("description.jei.createmissiles.generic.propellant_density", Float.toString(getPropellantDensity())));
        component.append("\n");
        component.append(Component.translatable("description.jei.createmissiles.generic.fin_size", Float.toString(getFinSize())));
        component.append("\n");
    }

    protected static <T extends ParticleOptions> void sendParticles(ServerLevel level, T type, double x, double y, double z, int count, double dx, double dy, double dz, double speed) {
        for (ServerPlayer player : level.players()) level.sendParticles(player, type, true, x, y, z, count, dx, dy, dz, speed);
    }
}
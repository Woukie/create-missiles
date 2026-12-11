package net.woukie.createmissiles.missiles.trajectories;

import net.minecraft.core.Rotations;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Mth;
import net.minecraft.world.Container;
import net.minecraft.world.level.Level;
import net.woukie.createmissiles.entity.MissileEntity;
import net.woukie.createmissiles.missiles.Trajectory;
import net.woukie.createmissiles.missiles.parts.ChassisType;
import net.woukie.createmissiles.missiles.parts.ThrusterType;
import net.woukie.createmissiles.missiles.parts.WarheadType;
import org.jetbrains.annotations.Nullable;
import org.joml.*;

import java.lang.Math;

public class BallisticTrajectory extends Trajectory implements AimableTrajectory {
    public final Vector3d gravity = new Vector3d(0, -9.81, 0);
    public final double dragCoefficient = 0.006;
    public final int turnTicks = 10;
    public final double tickSpeed = 20;
    public final double tickLength = 1 / tickSpeed;
    protected Vector3d velocity;
    protected Vector3d rotation;

    private double thrust;
    private double thrustDurationPercent;
    private double mass;
    private Vector3d launchDirection;
    protected double launchAngle;

    //    Reused every tick, the solver ticks thousands of these
    private final Vector3d acceleration = new Vector3d();

    @Override
    public void tick() {
        super.tick();

        double elapsedTime = this.tick * tickLength;

        if (launchDirection == null) {
            launchDirection = new Vector3d(0, 0, 0);
        }

        updateAcceleration(elapsedTime);

        velocity.fma(tickLength, acceleration);
        lastPosition.set(position);
        position.fma(tickLength, velocity);
    }

    private void updateAcceleration(double elapsedTime) {
        double burnTime = getBurnTime();
        double remainingFuel = Math.max(0, thrustDurationPercent * chassisType.getFuelCapacity() - thrusterType.getBurnRate() * elapsedTime);
        double totalMass = mass + thrusterType.getFuelDensity() * remainingFuel;
        acceleration.set(velocity).mul(-dragCoefficient * velocity.length() / totalMass).add(gravity);

        if (elapsedTime < burnTime) {
            double angle = Math.toRadians(Mth.clampedLerp(90, launchAngle, (double) tick / (double) turnTicks));
            double forceHorizontal = thrust * Math.cos(angle) / totalMass;
            acceleration.add(
                    launchDirection.x * forceHorizontal,
                    thrust * Math.sin(angle) / totalMass,
                    launchDirection.z * forceHorizontal
            );
        }
    }

    private double getBurnTime() {
        return thrustDurationPercent * chassisType.getFuelCapacity() / thrusterType.getBurnRate();
    }

    public boolean isBurning() {
        return this.tick * tickLength < getBurnTime();
    }

    public boolean wasBurning() {
        return (this.tick - 1) * tickLength < getBurnTime();
    }

    //    Called when launching a missile from the control panel, and when simulating (next constructor)
    public BallisticTrajectory(@Nullable Level level, Vector3d start, Vector3d target, WarheadType warheadType, ChassisType chassisType, ThrusterType thrusterType, @Nullable Container container, double thrustDurationPercent) {
        super(level != null ? level.dimension() : null, start, target, warheadType, chassisType, thrusterType, container);
        this.velocity = new Vector3d(0, 0, 0);
        this.rotation = new Vector3d(0, 0, 0);
        this.thrust = thrusterType.getThrust();
        this.thrustDurationPercent = thrustDurationPercent;
        this.mass = thrusterType.getMass() + chassisType.getMass() + warheadType.getMass();
        Vector3d horizontal = new Vector3d(target.x - start.x, 0, target.z - start.z);
        this.launchDirection = horizontal.lengthSquared() > 0 ? horizontal.normalize() : new Vector3d(0, 0, 1);
        this.launchAngle = 45;
    }

    //    Called when simulating without a world, not intended for serialisation
    public BallisticTrajectory(Vector3d start, Vector3d target, WarheadType warheadType, ChassisType chassisType, ThrusterType thrusterType, double launchAngle, double thrustDurationPercent) {
        this(null, start, target, warheadType, chassisType, thrusterType, null, thrustDurationPercent);
        this.launchAngle = launchAngle;
    }

    //    Called when deserialising trajectories
    public BallisticTrajectory(CompoundTag data, MinecraftServer server) {
        super(data, server);
        this.velocity = new Vector3d(data.getDouble("VelocityX"), data.getDouble("VelocityY"), data.getDouble("VelocityZ"));
        this.rotation = new Vector3d(data.getDouble("RotationX"), data.getDouble("RotationY"), data.getDouble("RotationZ"));
        this.thrust = data.getDouble("Thrust");
        this.thrustDurationPercent = data.getDouble("ThrustDurationPercent");
        this.mass = data.getDouble("Mass");
        this.launchDirection = new Vector3d(data.getDouble("LaunchDirectionX"), data.getDouble("LaunchDirectionY"), data.getDouble("LaunchDirectionZ"));
//        Pre physics update compatibility
        this.launchAngle = data.contains("LaunchAngle")
                ? data.getDouble("LaunchAngle")
                : (data.getDouble("UpperLaunchAngle") + data.getDouble("LowerLaunchAngle")) / 2;
    }

    //    Called when serializing a trajectory when exiting the world
    @Override
    public CompoundTag saveTo(CompoundTag data) {
        CompoundTag superData = super.saveTo(data);
        superData.putDouble("VelocityX", velocity.x);
        superData.putDouble("VelocityY", velocity.y);
        superData.putDouble("VelocityZ", velocity.z);
        superData.putDouble("RotationX", rotation.x);
        superData.putDouble("RotationY", rotation.y);
        superData.putDouble("RotationZ", rotation.z);
        superData.putDouble("Thrust", thrust);
        superData.putDouble("ThrustDurationPercent", thrustDurationPercent);
        superData.putDouble("Mass", mass);
        superData.putDouble("LaunchDirectionX", launchDirection.x);
        superData.putDouble("LaunchDirectionY", launchDirection.y);
        superData.putDouble("LaunchDirectionZ", launchDirection.z);
        superData.putDouble("LaunchAngle", launchAngle);
        return superData;
    }

    @Override
    public void updateEntityModel(MissileEntity entity) {
        super.updateEntityModel(entity);
        if (entity == null) return;

        if (velocity.lengthSquared() > 0) {
            Vector3d direction = new Vector3d(velocity).normalize();
            Quaterniond q = new Quaterniond().rotateTo(new Vector3d(0, 1, 0), direction);
            q.getEulerAnglesZYX(rotation);
        }

        entity.setRotation(new Rotations((float) rotation.x, (float) rotation.y, (float) rotation.z));
    }

    @Override
    public AimableTrajectory cloneWithLaunchAngle(double launchAngle) {
        return new BallisticTrajectory(initialPosition, targetPosition, warheadType, chassisType, thrusterType, launchAngle, thrustDurationPercent);
    }

    @Override
    public void setLaunchAngle(double launchAngle) {
        this.launchAngle = launchAngle;
    }

    public Vector3d getVelocity() {
        return velocity;
    }
}

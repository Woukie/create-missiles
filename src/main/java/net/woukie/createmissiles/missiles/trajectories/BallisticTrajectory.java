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
    protected double pitch;

    private double thrust;
    private double thrustDurationPercent;
    private double mass;
    private Vector3d launchDirection;
    protected double launchAngle;

    private final Vector3d acceleration = new Vector3d();

    @Override
    public void tick() {
        super.tick();

        double elapsedTime = this.tick * tickLength;

        if (launchDirection == null) {
            launchDirection = new Vector3d(0, 0, 0);
        }

        if (tick <= turnTicks && elapsedTime < getBurnTime()) {
            pitch = Mth.clampedLerp(90, launchAngle, (double) tick / (double) turnTicks);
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
            double pitchRadians = Math.toRadians(pitch);
            double forceHorizontal = thrust * Math.cos(pitchRadians) / totalMass;
            acceleration.add(
                    launchDirection.x * forceHorizontal,
                    thrust * Math.sin(pitchRadians) / totalMass,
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
        this.pitch = 90;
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
        this.thrust = data.getDouble("Thrust");
        this.thrustDurationPercent = data.getDouble("ThrustDurationPercent");
        this.mass = data.getDouble("Mass");
        this.launchDirection = new Vector3d(data.getDouble("LaunchDirectionX"), data.getDouble("LaunchDirectionY"), data.getDouble("LaunchDirectionZ"));

//        Pre physics update compatibility
        this.launchAngle = data.contains("LaunchAngle")
                ? data.getDouble("LaunchAngle")
                : (data.getDouble("UpperLaunchAngle") + data.getDouble("LowerLaunchAngle")) / 2;
        if (data.contains("Pitch")) {
            this.pitch = data.getDouble("Pitch");
        } else {
            Vector3d direction = new Quaterniond()
                    .rotationZYX(data.getDouble("RotationZ"), data.getDouble("RotationY"), data.getDouble("RotationX"))
                    .transform(new Vector3d(0, 1, 0));
            this.pitch = Math.toDegrees(Math.atan2(direction.y, direction.x * launchDirection.x + direction.z * launchDirection.z));
        }
    }

    //    Called when serializing a trajectory when exiting the world
    @Override
    public CompoundTag saveTo(CompoundTag data) {
        CompoundTag superData = super.saveTo(data);
        superData.putDouble("VelocityX", velocity.x);
        superData.putDouble("VelocityY", velocity.y);
        superData.putDouble("VelocityZ", velocity.z);
        superData.putDouble("Pitch", pitch);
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

        double angle = Math.toRadians(pitch);
        Vector3d direction = new Vector3d(launchDirection.x * Math.cos(angle), Math.sin(angle), launchDirection.z * Math.cos(angle));
        Vector3d rotation = new Quaterniond().rotateTo(new Vector3d(0, 1, 0), direction).getEulerAnglesZYX(new Vector3d());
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

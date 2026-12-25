package net.woukie.createmissiles.missiles.trajectories;

import net.minecraft.core.Rotations;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.Container;
import net.minecraft.world.level.Level;
import net.woukie.createmissiles.entity.MissileEntity;
import net.woukie.createmissiles.missiles.MissileStats;
import net.woukie.createmissiles.missiles.Trajectory;
import net.woukie.createmissiles.missiles.parts.ChassisType;
import net.woukie.createmissiles.missiles.parts.ThrusterType;
import net.woukie.createmissiles.missiles.parts.WarheadType;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaterniond;
import org.joml.Vector3d;

import static net.woukie.createmissiles.missiles.MissileStats.*;

public class BallisticTrajectory extends Trajectory implements AimableTrajectory {
    private final MissileStats stats;

    // Launch parameters
    private final double thrustDurationPercent;
    private final int ignitionStartTick;
    private final int pitchoverStartTick;
    private final double launchVelocity;
    private final double launchAngle;

    // cached
    private final Vector3d launchDirection;

    // Serializsed & changing
    private final Vector3d velocity;
    private double pitch;
    private double angularVelocity;

    // Used solely for the model
    private double rcsAngularAcceleration;

    @Override
    public void tick() {
        super.tick();

        double propellantMass = getPropellantMassAt(tick);
        double wetMass = stats.getDryMass() + propellantMass;

        Vector3d acceleration = new Vector3d(velocity)
                .mul(-stats.getDragFactor() * velocity.length() / wetMass)
                .add(GRAVITY);

        rcsAngularAcceleration = 0;
        if (tick >= pitchoverStartTick && hasFuelAt(tick)) autoPilot();

        pitch += angularVelocity * TICK_LENGTH;

        if (isBurningAt(tick)) acceleration.fma(thrusterType.getThrust() / wetMass, getNoseDirection());

        double speed = velocity.length();
        if (speed > 1e-3) {
            applyNormalForce(acceleration, wetMass, speed);
            applyDirectionalStability(propellantMass, speed);
        }

        lastPosition.set(position);
        velocity.fma(TICK_LENGTH, acceleration);
        position.fma(TICK_LENGTH, velocity);
    }

    private void applyNormalForce(Vector3d acceleration, double wetMass, double speed) {
        Vector3d nose = getNoseDirection();
        Vector3d velocityDirection = new Vector3d(velocity).div(speed);
        Vector3d normal = nose.fma(-nose.dot(velocityDirection), velocityDirection, new Vector3d());
        double normalForce = stats.getNormalForceFactor() * speed * speed;
        acceleration.fma(normalForce / wetMass, normal);
    }

    private void applyDirectionalStability(double propellantMass, double speed) {
        double horizontalSpeed = velocity.x * launchDirection.x + velocity.z * launchDirection.z;
        double angleOfAttack = pitch - Math.atan2(velocity.y, horizontalSpeed);
        double restoringTorque = -speed * speed * Math.sin(angleOfAttack) * stats.getStabilityMoment(propellantMass);
        double dampingTorque = -speed * angularVelocity * stats.getDampingMoment(propellantMass);
        angularVelocity += (restoringTorque + dampingTorque) / stats.getPitchInertia(propellantMass) * TICK_LENGTH;
    }

    private void autoPilot() {
        double error = launchAngle - pitch;
        double deltaVelocity = RCS_ANGULAR_ACCELERATION * TICK_LENGTH;

        if (Math.abs(error) <= deltaVelocity * TICK_LENGTH && Math.abs(angularVelocity) <= deltaVelocity) {
            pitch = launchAngle;
            angularVelocity = 0;
            return;
        }

        double stoppingDistance = angularVelocity * angularVelocity / (2 * RCS_ANGULAR_ACCELERATION) + Math.abs(angularVelocity) * TICK_LENGTH;
        boolean approaching = Math.signum(angularVelocity) == Math.signum(error);
        double direction = approaching && stoppingDistance >= Math.abs(error) ? -Math.signum(angularVelocity) : Math.signum(error);
        rcsAngularAcceleration = direction * deltaVelocity;
        angularVelocity += rcsAngularAcceleration;
    }

    public Vector3d getLaunchDirection() {
        Vector3d horizontal = new Vector3d(targetPosition.x - initialPosition.x, 0, targetPosition.z - initialPosition.z);
        return horizontal.lengthSquared() > 0 ? horizontal.normalize() : new Vector3d(0, 0, 1);
    }

    private Vector3d getNoseDirection() {
        double horizontal = Math.cos(pitch);
        return new Vector3d(launchDirection.x * horizontal, Math.sin(pitch), launchDirection.z * horizontal);
    }

    private double getPropellantMassAt(int tick) {
        double burnElapsedTime = Math.max(0, tick - ignitionStartTick) * TICK_LENGTH;
        double remainingFuelVolume = Math.max(0, thrustDurationPercent * chassisType.getFuelCapacity() - thrusterType.getVolumetricFlowRate() * burnElapsedTime);
        return thrusterType.getPropellantDensity() * remainingFuelVolume;
    }

    private double getBurnTime() {
        return thrustDurationPercent * stats.getBurnTime();
    }

    private boolean isBurningAt(int tick) {
        return tick >= ignitionStartTick && hasFuelAt(tick);
    }

    private boolean hasFuelAt(int tick) {
        return (tick - ignitionStartTick) * TICK_LENGTH <= getBurnTime();
    }

    @Override
    public boolean keepSimulating() {
        return hasFuelAt(tick + 1);
    }

    public double getPitch() {
        return Math.toDegrees(pitch);
    }

    //    Called when launching a missile from the control panel, and when simulating (next constructor). Launch angle in degrees
    public BallisticTrajectory(@Nullable Level level, Vector3d start, Vector3d target, WarheadType warheadType, ChassisType chassisType, ThrusterType thrusterType, @Nullable Container container, double launchAngle, double thrustDurationPercent, double launchVelocity, int ignitionStartTick, int pitchoverStartTick) {
        super(level != null ? level.dimension() : null, start, target, warheadType, chassisType, thrusterType, container);
        this.velocity = new Vector3d(0, launchVelocity, 0);
        this.angularVelocity = 0;
        this.pitch = Math.toRadians(90);
        this.thrustDurationPercent = thrustDurationPercent;
        this.launchVelocity = launchVelocity;
        this.ignitionStartTick = ignitionStartTick;
        this.pitchoverStartTick = pitchoverStartTick;
        this.launchAngle = Math.toRadians(launchAngle);
        this.stats = new MissileStats(warheadType, chassisType, thrusterType);
        this.launchDirection = getLaunchDirection();

        this.position.y += MissileEntity.LAUNCH_PAD_BASE_OFFSET + stats.getLength() - stats.getCentreOfMass(getPropellantMassAt(0));
        this.lastPosition.set(position);
    }

    //    Called when simulating without a world, not intended for serialisation. Launch angle in degrees
    public BallisticTrajectory(Vector3d start, Vector3d target, WarheadType warheadType, ChassisType chassisType, ThrusterType thrusterType, double launchAngle, double thrustDurationPercent, double launchVelocity, int ignitionStartTick, int pitchoverStartTick) {
        this(null, start, target, warheadType, chassisType, thrusterType, null, launchAngle, thrustDurationPercent, launchVelocity, ignitionStartTick, pitchoverStartTick);
    }

    //    Called when deserialising trajectories
    public BallisticTrajectory(CompoundTag data, MinecraftServer server) {
        super(data, server);
        this.stats = new MissileStats(warheadType, chassisType, thrusterType);
        this.launchDirection = getLaunchDirection();
        this.velocity = new Vector3d(data.getDouble("VelocityX"), data.getDouble("VelocityY"), data.getDouble("VelocityZ"));
        this.thrustDurationPercent = data.getDouble("ThrustDurationPercent");

//        Pre physics update compatibility
        this.launchAngle = Math.toRadians(data.contains("LaunchAngle")
                ? data.getDouble("LaunchAngle")
                : (data.getDouble("UpperLaunchAngle") + data.getDouble("LowerLaunchAngle")) / 2);
        this.launchVelocity = data.contains("LaunchVelocity") ? data.getDouble("LaunchVelocity") : 0;
        this.ignitionStartTick = data.contains("IgnitionStartTick") ? data.getInt("IgnitionStartTick") : 0;
        this.pitchoverStartTick = data.contains("PitchoverStartTick") ? data.getInt("PitchoverStartTick") : 0;
        this.angularVelocity = data.contains("AngularVelocity") ? Math.toRadians(data.getDouble("AngularVelocity")) : 0;
        if (data.contains("Pitch")) {
            this.pitch = Math.toRadians(data.getDouble("Pitch"));
        } else {
            Vector3d direction = new Quaterniond()
                    .rotationZYX(data.getDouble("RotationZ"), data.getDouble("RotationY"), data.getDouble("RotationX"))
                    .transform(new Vector3d(0, 1, 0));
            var launchDirection = data.contains("LaunchDirectionX") ? new Vector3d(data.getDouble("LaunchDirectionX"), data.getDouble("LaunchDirectionY"), data.getDouble("LaunchDirectionZ")) : new Vector3d(0, 1, 0);
            this.pitch = Math.atan2(direction.y, direction.x * launchDirection.x + direction.z * launchDirection.z);
        }
    }

    //    Called when serializing a trajectory when exiting the world
    @Override
    public CompoundTag saveTo(CompoundTag data) {
        CompoundTag superData = super.saveTo(data);
        superData.putDouble("VelocityX", velocity.x);
        superData.putDouble("VelocityY", velocity.y);
        superData.putDouble("VelocityZ", velocity.z);
        superData.putDouble("Pitch", Math.toDegrees(pitch));
        superData.putDouble("ThrustDurationPercent", thrustDurationPercent);
        superData.putDouble("LaunchAngle", Math.toDegrees(launchAngle));
        superData.putDouble("LaunchVelocity", launchVelocity);
        superData.putInt("IgnitionStartTick", ignitionStartTick);
        superData.putInt("PitchoverStartTick", pitchoverStartTick);
        superData.putDouble("AngularVelocity", Math.toDegrees(angularVelocity));
        return superData;
    }

    @Override
    public void updateEntityModel(MissileEntity entity) {
        if (entity == null) return;
        entity.setBaseOffset((float) (stats.getCentreOfMass(getPropellantMassAt(tick)) - stats.getLength()));
        entity.setBurning(isBurningAt(tick));
        entity.setRcsAngularAcceleration((float) rcsAngularAcceleration);
        super.updateEntityModel(entity);

        Vector3d rotation = new Quaterniond().rotateTo(new Vector3d(0, 1, 0), getNoseDirection()).getEulerAnglesZYX(new Vector3d());
        entity.setRotation(new Rotations((float) rotation.x, (float) rotation.y, (float) rotation.z));
    }

    @Override
    public AimableTrajectory cloneWithLaunchAngle(double launchAngle) {
        return new BallisticTrajectory(initialPosition, targetPosition, warheadType, chassisType, thrusterType, launchAngle, thrustDurationPercent, launchVelocity, ignitionStartTick, pitchoverStartTick);
    }
}

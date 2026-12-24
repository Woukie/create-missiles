package net.woukie.createmissiles.missiles.trajectories;

import org.joml.Vector3d;

public interface AimableTrajectory {
    // Launch angle is in degrees
    AimableTrajectory cloneWithLaunchAngle(double launchAngle);
    void tick();
    Vector3d getInitialPosition();
    Vector3d getTargetPosition();
    Vector3d getPosition();
    Vector3d getLastPosition();

    // hacky but we need at least the first phase of the sim for rendering the launch for miss solutions w/ bad launch params
    boolean keepSimulating();
}

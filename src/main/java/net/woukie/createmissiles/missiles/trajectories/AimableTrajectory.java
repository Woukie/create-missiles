package net.woukie.createmissiles.missiles.trajectories;

import org.joml.Vector3d;

public interface AimableTrajectory {
    AimableTrajectory cloneWithLaunchAngle(double launchAngle);
    void setLaunchAngle(double launchAngle);
    void tick();
    Vector3d getInitialPosition();
    Vector3d getTargetPosition();
    Vector3d getPosition();
    Vector3d getLastPosition();
}

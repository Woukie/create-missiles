package net.woukie.createmissiles.missiles.trajectories;

public interface AimableTrajectory {
    AimableTrajectory cloneWithLaunchAngle(double launchAngle);
    void setLaunchAngle(double launchAngle);
}

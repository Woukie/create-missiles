package net.woukie.createmissiles.missiles;

import net.woukie.createmissiles.missiles.parts.ChassisType;
import net.woukie.createmissiles.missiles.parts.ThrusterType;
import net.woukie.createmissiles.missiles.parts.WarheadType;

import static net.woukie.createmissiles.missiles.trajectories.BallisticTrajectory.STANDARD_GRAVITY;

public record MissileStats(WarheadType warheadType, ChassisType chassisType, ThrusterType thrusterType) {
    public double getLength() {
        return warheadType.getLength() + chassisType.getLength() + thrusterType.getLength();
    }

    public double getDryMass() {
        return warheadType.getMass() + chassisType.getMass() + thrusterType.getMass();
    }

    public double getPropellantMass() {
        return chassisType.getFuelCapacity() * thrusterType.getPropellantDensity();
    }

    public double getWetMass() {
        return getDryMass() + getPropellantMass();
    }

    public double getBurnTime() {
        return chassisType.getFuelCapacity() / thrusterType.getVolumetricFlowRate();
    }

    public double getDeltaV() {
        return thrusterType.getSpecificImpulse() * STANDARD_GRAVITY * Math.log(getWetMass() / getDryMass());
    }

    public double getThrustToWeight() {
        return thrusterType.getThrust() / (getWetMass() * STANDARD_GRAVITY);
    }
}

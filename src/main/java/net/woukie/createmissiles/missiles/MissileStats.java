package net.woukie.createmissiles.missiles;

import net.woukie.createmissiles.missiles.parts.ChassisType;
import net.woukie.createmissiles.missiles.parts.ThrusterType;
import net.woukie.createmissiles.missiles.parts.WarheadType;
import org.joml.Vector3d;


// TODO: cache most of this crap
public record MissileStats(WarheadType warheadType, ChassisType chassisType, ThrusterType thrusterType) {
    public static final double RCS_ANGULAR_ACCELERATION = Math.toRadians(720);
    public static final double TICK_LENGTH = 0.05d;
    public static final double AIR_DENSITY = 1.225;
    public static final double REFERENCE_AREA = Math.PI * Math.pow(0.178, 2) / 4;
    public static final double STANDARD_GRAVITY = 9.80665;
    public static final Vector3d GRAVITY = new Vector3d(0, -STANDARD_GRAVITY, 0);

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

    public double getDragFactor() {
        return 0.5 * AIR_DENSITY * REFERENCE_AREA * warheadType.getNoseDragCoefficient();
    }

    public double getNoseNormalForceFactor() {
        return 0.5 * AIR_DENSITY * REFERENCE_AREA * 2;
    }

    public double getFinNormalForceFactor() {
        return 0.5 * AIR_DENSITY * thrusterType.getFinSize() * 0.75;
    }

    public double getNormalForceFactor() {
        return getNoseNormalForceFactor() + getFinNormalForceFactor();
    }

    public double getThrustToWeight() {
        return thrusterType.getThrust() / (getWetMass() * STANDARD_GRAVITY);
    }

    public double getChassisStart() {
        return warheadType.getLength();
    }

    public double getThrusterStart() {
        return warheadType.getLength() + chassisType.getLength();
    }

    public double getNoseCentreOfPressure() {
        return warheadType.getLength() * 0.466;
    }

    public double getFinCentreOfPressure() {
        return getThrusterStart() + thrusterType.getLength() * 0.75;
    }

    public double getCentreOfPressure() {
        double moment = getNoseNormalForceFactor() * getNoseCentreOfPressure() + getFinNormalForceFactor() * getFinCentreOfPressure();
        return moment / getNormalForceFactor();
    }

    public double getCentreOfMass(double propellantMass) {
        double moment = warheadType.getMass() * warheadType.getLength() / 2
                + (chassisType.getMass() + propellantMass) * (getChassisStart() + chassisType.getLength() / 2)
                + thrusterType.getMass() * (getThrusterStart() + thrusterType.getLength() / 2);
        return moment / (getDryMass() + propellantMass);
    }

//    Moment of inertia about the centre of mass
    public double getPitchInertia(double propellantMass) {
        double centreOfMass = getCentreOfMass(propellantMass);
        return rodInertia(warheadType.getMass(), warheadType.getLength(), warheadType.getLength() / 2 - centreOfMass)
                + rodInertia(chassisType.getMass() + propellantMass, chassisType.getLength(), getChassisStart() + chassisType.getLength() / 2 - centreOfMass)
                + rodInertia(thrusterType.getMass(), thrusterType.getLength(), getThrusterStart() + thrusterType.getLength() / 2 - centreOfMass);
    }

    private static double rodInertia(double mass, double length, double offset) {
        return mass * (length * length / 12 + offset * offset);
    }

    public double getStabilityMoment(double propellantMass) {
        double centreOfMass = getCentreOfMass(propellantMass);
        return getNoseNormalForceFactor() * (getNoseCentreOfPressure() - centreOfMass)
                + getFinNormalForceFactor() * (getFinCentreOfPressure() - centreOfMass);
    }

    public double getDampingMoment(double propellantMass) {
        double centreOfMass = getCentreOfMass(propellantMass);
        double noseArm = getNoseCentreOfPressure() - centreOfMass;
        double finArm = getFinCentreOfPressure() - centreOfMass;
        return getNoseNormalForceFactor() * noseArm * noseArm + getFinNormalForceFactor() * finArm * finArm;
    }
}

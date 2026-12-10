package net.woukie.createmissiles.missiles.trajectories;

import org.jetbrains.annotations.Nullable;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;

public final class AimableTrajectorySolver {
    public static final double MIN_LAUNCH_ANGLE = 0;
    public static final double MAX_LAUNCH_ANGLE = 90;
    public static final double TOLERANCE = 0.25;

    private static final int SCAN_SAMPLES = 37; // 2.5 degrees
    private static final int NEAR_VERTICAL_SAMPLES = 14; // ~0.0001 degrees
    private static final int MAX_TICKS = 20 * 60 * 5;
    private static final int MAX_ITERATIONS = 40;
    private static final double TARGET_MISS = 0.01;
    private static final double ANGLE_EPSILON = 1e-6;
    private static final double GOLDEN_RATIO = (Math.sqrt(5) - 1) / 2;

    public record Flight(double angle, double error, double miss) {}

    private AimableTrajectorySolver() {}

    /**
     * @return launch angles within {@link #TOLERANCE} of the target in ascending order, or the closest
     */
    public static List<Double> solve(AimableTrajectory trajectory) {
        double[] angles = scanAngles();
        Flight[] scan = new Flight[angles.length];
        for (int i = 0; i < angles.length; i++) {
            scan[i] = simulate(trajectory, angles[i]);
        }

        List<Flight> candidates = new ArrayList<>();
        boolean[] bracketed = new boolean[scan.length];
        for (int i = 0; i < scan.length - 1; i++) {
            Flight a = scan[i], b = scan[i + 1];
            if (Double.isNaN(a.error) || Double.isNaN(b.error) || Math.signum(a.error) == Math.signum(b.error) && a.error != 0) continue;
            candidates.add(refineRoot(trajectory, a, b));
            bracketed[i] = bracketed[i + 1] = true;
        }

        for (int i = 0; i < scan.length; i++) {
            Flight flight = scan[i];
            if (bracketed[i] || Double.isInfinite(flight.miss)) continue;
            Flight lower = scan[Math.max(i - 1, 0)], upper = scan[Math.min(i + 1, scan.length - 1)];
            if (flight.miss > lower.miss || flight.miss > upper.miss) continue;
            candidates.add(refineMinimum(trajectory, flight, lower.angle, upper.angle));
        }

        candidates.sort(Comparator.comparingDouble(Flight::angle));
        List<Double> solutions = new ArrayList<>();
        Flight previous = null;
        for (Flight candidate : candidates) {
            if (candidate.miss > TOLERANCE) continue;
//            Root and minimum refinement can converge on the same hit, it's the same hit if every angle between them hits too
            if (previous != null && simulate(trajectory, (previous.angle + candidate.angle) / 2).miss <= TOLERANCE) {
                if (candidate.miss < previous.miss) {
                    solutions.set(solutions.size() - 1, candidate.angle);
                    previous = candidate;
                }
                continue;
            }
            solutions.add(candidate.angle);
            previous = candidate;
        }
        if (!solutions.isEmpty()) return solutions;

        return candidates.stream()
                .min(Comparator.comparingDouble(Flight::miss))
                .map(closest -> List.of(closest.angle))
                .orElse(List.of());
    }

//    Evenly spaced, plus angles halving their distance to vertical
    private static double[] scanAngles() {
        double step = (MAX_LAUNCH_ANGLE - MIN_LAUNCH_ANGLE) / (SCAN_SAMPLES - 1);
        double[] angles = new double[SCAN_SAMPLES + NEAR_VERTICAL_SAMPLES];
        for (int i = 0; i < SCAN_SAMPLES - 1; i++) {
            angles[i] = MIN_LAUNCH_ANGLE + step * i;
        }
        for (int i = 0; i < NEAR_VERTICAL_SAMPLES; i++) {
            angles[SCAN_SAMPLES - 1 + i] = MAX_LAUNCH_ANGLE - step / (2 << i);
        }
        angles[angles.length - 1] = MAX_LAUNCH_ANGLE;
        return angles;
    }

//    Illinois regula falsi on the signed error, the bracket always keeps a root and converges superlinearly
    private static Flight refineRoot(AimableTrajectory trajectory, Flight a, Flight b) {
        Flight best = a.miss < b.miss ? a : b;
        double aAngle = a.angle, aError = a.error;
        double bAngle = b.angle, bError = b.error;
        int retained = 0; // Which end was kept last iteration, -1 for a, 1 for b
        for (int i = 0; i < MAX_ITERATIONS && best.miss > TARGET_MISS && Math.abs(bAngle - aAngle) > ANGLE_EPSILON; i++) {
            double angle = aError == bError
                    ? (aAngle + bAngle) / 2
                    : (aAngle * bError - bAngle * aError) / (bError - aError);
            Flight flight = simulate(trajectory, angle);
            if (flight.miss < best.miss) best = flight;
            if (Double.isNaN(flight.error) || flight.error == 0) break;

            if (Math.signum(flight.error) == Math.signum(aError)) {
                aAngle = angle;
                aError = flight.error;
//                Same end kept twice, halve it so the interpolation doesn't stall against it
                if (retained == 1) bError /= 2;
                retained = 1;
            } else {
                bAngle = angle;
                bError = flight.error;
                if (retained == -1) aError /= 2;
                retained = -1;
            }
        }
        return best;
    }

//    Golden section search for the closest descending approach
    private static Flight refineMinimum(AimableTrajectory trajectory, Flight best, double lower, double upper) {
        Flight c = simulate(trajectory, upper - GOLDEN_RATIO * (upper - lower));
        Flight d = simulate(trajectory, lower + GOLDEN_RATIO * (upper - lower));
        for (int i = 0; i < MAX_ITERATIONS && best.miss > TARGET_MISS && upper - lower > ANGLE_EPSILON; i++) {
            if (c.miss < d.miss) {
                upper = d.angle;
                d = c;
                c = simulate(trajectory, upper - GOLDEN_RATIO * (upper - lower));
            } else {
                lower = c.angle;
                c = d;
                d = simulate(trajectory, lower + GOLDEN_RATIO * (upper - lower));
            }
            if (c.miss < best.miss) best = c;
            if (d.miss < best.miss) best = d;
        }
        return best;
    }

    private static Flight simulate(AimableTrajectory template, double angle) {
        return simulate(template, angle, null);
    }

    /**
     * Ticks a clone of the trajectory until it can no longer get closer to the target
     * @param path given start position, then every ticks' position, is used after calling so don't fuck with it
     */
    public static Flight simulate(AimableTrajectory template, double angle, @Nullable Consumer<Vector3d> path) {
        AimableTrajectory trajectory = template.cloneWithLaunchAngle(angle);
        Vector3d start = trajectory.getInitialPosition();
        Vector3d target = trajectory.getTargetPosition();
        if (path != null) path.accept(trajectory.getPosition());

        double directionX = target.x - start.x;
        double directionZ = target.z - start.z;
        double horizontalDistance = Math.sqrt(directionX * directionX + directionZ * directionZ);
        if (horizontalDistance > 0) {
            directionX /= horizontalDistance;
            directionZ /= horizontalDistance;
        }

        double error = Double.NaN;
        double miss = Double.POSITIVE_INFINITY;
        for (int tick = 0; tick < MAX_TICKS; tick++) {
            trajectory.tick();
            Vector3d from = trajectory.getLastPosition();
            Vector3d to = trajectory.getPosition();
            if (!to.isFinite()) break;
            if (path != null) path.accept(to);

            miss = Math.min(miss, segmentDistance(from, to, target));

            double fromDistance = (from.x - start.x) * directionX + (from.z - start.z) * directionZ;
            double toDistance = (to.x - start.x) * directionX + (to.z - start.z) * directionZ;
            if (horizontalDistance > 0 && Double.isNaN(error) && fromDistance < horizontalDistance && toDistance >= horizontalDistance) {
                double t = (horizontalDistance - fromDistance) / (toDistance - fromDistance);
                error = from.y + (to.y - from.y) * t - target.y;
            }

            boolean descending = to.y < from.y;
            boolean movingAway = (to.x - from.x) * (to.x - target.x) + (to.y - from.y) * (to.y - target.y) + (to.z - from.z) * (to.z - target.z) > 0;
            if (descending && to.y < target.y - TOLERANCE && movingAway) {
                if (horizontalDistance > 0 && Double.isNaN(error)) {
                    error = to.y - target.y - (horizontalDistance - toDistance);
                }
                break;
            }
        }
        return new Flight(angle, error, miss);
    }

    private static double segmentDistance(Vector3d from, Vector3d to, Vector3d point) {
        double segmentX = to.x - from.x, segmentY = to.y - from.y, segmentZ = to.z - from.z;
        double pointX = point.x - from.x, pointY = point.y - from.y, pointZ = point.z - from.z;
        double lengthSquared = segmentX * segmentX + segmentY * segmentY + segmentZ * segmentZ;
        double t = lengthSquared > 0
                ? Math.clamp((pointX * segmentX + pointY * segmentY + pointZ * segmentZ) / lengthSquared, 0, 1)
                : 0;
        double dx = pointX - segmentX * t, dy = pointY - segmentY * t, dz = pointZ - segmentZ * t;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }
}

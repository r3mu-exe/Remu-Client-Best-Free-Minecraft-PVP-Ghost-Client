package dev.renderbridge.feature.misc;

import net.minecraft.util.math.Vec3d;

final class OrbInterceptSolver {
    static final double PROJECTILE_SPEED = 1.5;
    static final double PEARL_DRAG = 0.99;
    static final double PEARL_GRAVITY = 0.03;

    private static final int MAX_WIND_FLIGHT_TICKS = 30;
    private static final double MAX_SPEED_ERROR = 0.15;

    private OrbInterceptSolver() {
    }

    static Vec3d findInterceptDirection(
        Vec3d windOrigin,
        Vec3d windInheritedVelocity,
        Vec3d pearlPosition,
        Vec3d pearlVelocity,
        int pearlLeadTicks
    ) {
        Vec3d simulatedPosition = pearlPosition;
        Vec3d simulatedVelocity = pearlVelocity;
        Vec3d bestDirection = null;
        double smallestSpeedError = Double.MAX_VALUE;

        int totalSimulationTicks = pearlLeadTicks + MAX_WIND_FLIGHT_TICKS;
        for (int pearlTick = 1; pearlTick <= totalSimulationTicks; pearlTick++) {
            simulatedPosition = simulatedPosition.add(simulatedVelocity);
            simulatedVelocity = simulatedVelocity
                .subtract(0.0, PEARL_GRAVITY, 0.0)
                .multiply(PEARL_DRAG);

            if (pearlTick <= pearlLeadTicks) {
                continue;
            }

            int windFlightTicks = pearlTick - pearlLeadTicks;
            Vec3d requiredLaunchVelocity = simulatedPosition
                .subtract(windOrigin)
                .multiply(1.0 / windFlightTicks)
                .subtract(windInheritedVelocity);
            double speedError = Math.abs(requiredLaunchVelocity.length() - PROJECTILE_SPEED);

            if (speedError < smallestSpeedError) {
                smallestSpeedError = speedError;
                bestDirection = requiredLaunchVelocity.normalize();
            }
        }

        return smallestSpeedError <= MAX_SPEED_ERROR ? bestDirection : null;
    }
}

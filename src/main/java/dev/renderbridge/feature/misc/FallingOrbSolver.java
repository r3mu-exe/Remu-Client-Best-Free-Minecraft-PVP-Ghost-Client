package dev.renderbridge.feature.misc;

import net.minecraft.util.math.Vec3d;

final class FallingOrbSolver {
    static final double PEARL_SPEED = 1.5;
    static final double PEARL_DRAG = 0.99;
    static final double PEARL_GRAVITY = 0.03;

    private static final double PLAYER_VERTICAL_DRAG = 0.98;
    private static final double PLAYER_GRAVITY = 0.08;
    private static final int MAX_FLIGHT_TICKS = 40;
    private static final double MAX_SPEED_ERROR = 0.18;

    private FallingOrbSolver() {
    }

    static Vec3d findLaunchDirection(
        Vec3d pearlOrigin,
        Vec3d inheritedVelocity,
        Vec3d targetFeet,
        Vec3d targetVelocity
    ) {
        return findLaunchDirection(pearlOrigin, inheritedVelocity, targetFeet, targetVelocity, 0);
    }

    static Vec3d findLaunchDirection(
        Vec3d pearlOrigin,
        Vec3d inheritedVelocity,
        Vec3d targetFeet,
        Vec3d targetVelocity,
        int launchDelayTicks
    ) {
        return findLaunchDirection(
            pearlOrigin,
            inheritedVelocity,
            targetFeet,
            targetVelocity,
            launchDelayTicks,
            Double.NEGATIVE_INFINITY
        );
    }

    static Vec3d findLaunchDirection(
        Vec3d pearlOrigin,
        Vec3d inheritedVelocity,
        Vec3d targetFeet,
        Vec3d targetVelocity,
        int launchDelayTicks,
        double landingY
    ) {
        Vec3d predictedFeet = targetFeet;
        Vec3d predictedTargetVelocity = targetVelocity;
        Vec3d predictedPearlOrigin = pearlOrigin.add(inheritedVelocity.multiply(launchDelayTicks));
        Vec3d bestDirection = null;
        double smallestSpeedError = Double.MAX_VALUE;
        double velocitySum = 0.0;
        double gravityDisplacement = 0.0;
        double pearlVerticalVelocityFromGravity = 0.0;

        for (int tick = 0; tick < launchDelayTicks; tick++) {
            PredictedTarget target = advanceTarget(predictedFeet, predictedTargetVelocity, landingY);
            predictedFeet = target.feet();
            predictedTargetVelocity = target.velocity();
        }

        for (int tick = 1; tick <= MAX_FLIGHT_TICKS; tick++) {
            PredictedTarget target = advanceTarget(predictedFeet, predictedTargetVelocity, landingY);
            predictedFeet = target.feet();
            predictedTargetVelocity = target.velocity();
            if (predictedFeet.y <= landingY + 1.0E-4) {
                break;
            }

            velocitySum += Math.pow(PEARL_DRAG, tick - 1);
            gravityDisplacement += pearlVerticalVelocityFromGravity;
            pearlVerticalVelocityFromGravity =
                (pearlVerticalVelocityFromGravity - PEARL_GRAVITY) * PEARL_DRAG;

            Vec3d displacement = predictedFeet.subtract(predictedPearlOrigin);
            Vec3d requiredInitialVelocity = new Vec3d(
                displacement.x / velocitySum,
                (displacement.y - gravityDisplacement) / velocitySum,
                displacement.z / velocitySum
            );
            Vec3d requiredThrowVelocity = requiredInitialVelocity.subtract(inheritedVelocity);
            double speedError = Math.abs(requiredThrowVelocity.length() - PEARL_SPEED);

            if (speedError < smallestSpeedError) {
                smallestSpeedError = speedError;
                bestDirection = requiredThrowVelocity.normalize();
            }
        }

        return smallestSpeedError <= MAX_SPEED_ERROR ? bestDirection : null;
    }

    private static PredictedTarget advanceTarget(Vec3d feet, Vec3d velocity, double landingY) {
        Vec3d movedFeet = feet.add(velocity);
        if (movedFeet.y <= landingY) {
            return new PredictedTarget(
                new Vec3d(movedFeet.x, landingY, movedFeet.z),
                new Vec3d(velocity.x, 0.0, velocity.z)
            );
        }
        return new PredictedTarget(movedFeet, updateTargetVelocity(velocity));
    }

    private static Vec3d updateTargetVelocity(Vec3d velocity) {
        return new Vec3d(
            velocity.x,
            (velocity.y - PLAYER_GRAVITY) * PLAYER_VERTICAL_DRAG,
            velocity.z
        );
    }

    private record PredictedTarget(Vec3d feet, Vec3d velocity) {
    }
}

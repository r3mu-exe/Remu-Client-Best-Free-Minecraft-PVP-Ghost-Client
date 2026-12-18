package com.lambyvals.lumenpulse.sight;

import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.Objects;
import java.util.random.RandomGenerator;

/** Pure, frame-time-normalized aiming calculations shared by CPS controllers. */
public final class SightMath {
    private static final double MIN_FRAME_SECONDS = 0.001;
    private static final double MAX_FRAME_SECONDS = 0.05;
    private static final double REFERENCE_FPS = 144.0;
    private static final double BASE_DEGREES_PER_SECOND = 140.0;

    private SightMath() {
    }

    public record Rotation(float yaw, float pitch) {
    }

    public static Vec3d predict(Vec3d position, Vec3d velocity, double prediction) {
        return position.add(velocity.multiply(prediction));
    }

    /**
     * Returns the point where the target will appear relative to a moving camera
     * at closest approach, bounded to a short number of game ticks.
     */
    public static Vec3d relativeLeadPoint(Vec3d eye, Vec3d targetPoint,
                                          Vec3d playerVelocity, Vec3d targetVelocity,
                                          double maximumTicks) {
        Objects.requireNonNull(eye, "eye");
        Objects.requireNonNull(targetPoint, "targetPoint");
        Objects.requireNonNull(playerVelocity, "playerVelocity");
        Objects.requireNonNull(targetVelocity, "targetVelocity");

        double boundedMaximum = Double.isFinite(maximumTicks) ? Math.max(0.0, maximumTicks) : 0.0;
        Vec3d relativePosition = targetPoint.subtract(eye);
        Vec3d relativeVelocity = targetVelocity.subtract(playerVelocity);
        double speedSquared = relativeVelocity.lengthSquared();
        if (speedSquared < 1.0E-9 || boundedMaximum == 0.0) {
            return targetPoint;
        }

        double closestTicks = -relativePosition.dotProduct(relativeVelocity) / speedSquared;
        double leadTicks = Math.max(0.0, Math.min(boundedMaximum, closestTicks));
        return targetPoint.add(relativeVelocity.multiply(leadTicks));
    }

    public static Vec3d center(Box predictedBox) {
        return predictedBox.getCenter();
    }

    public static Box interpolateBox(Box tickBox, Vec3d tickPosition, Vec3d renderPosition) {
        Objects.requireNonNull(tickBox, "tickBox");
        Objects.requireNonNull(tickPosition, "tickPosition");
        Objects.requireNonNull(renderPosition, "renderPosition");
        return tickBox.offset(renderPosition.subtract(tickPosition));
    }

    public static Vec3d randomPoint(Box box, RandomGenerator random) {
        Objects.requireNonNull(box, "box");
        Objects.requireNonNull(random, "random");

        double insetX = Math.min(0.1, box.getLengthX() * 0.2);
        double insetY = Math.min(0.2, box.getLengthY() * 0.2);
        double insetZ = Math.min(0.1, box.getLengthZ() * 0.2);
        return new Vec3d(
            sample(random, box.minX + insetX, box.maxX - insetX),
            sample(random, box.minY + insetY, box.maxY - insetY),
            sample(random, box.minZ + insetZ, box.maxZ - insetZ));
    }

    public static Rotation rotationTo(Vec3d eye, Vec3d point) {
        Vec3d delta = point.subtract(eye);
        double horizontal = Math.hypot(delta.x, delta.z);
        float yaw = (float) Math.toDegrees(Math.atan2(delta.z, delta.x)) - 90.0F;
        float pitch = (float) -Math.toDegrees(Math.atan2(delta.y, horizontal));
        return new Rotation(yaw, pitch);
    }

    /**
     * Advances the current rotation toward a desired rotation for one render frame.
     * The result is independent of render rate. Speed controls continuous tracking,
     * while sensitivity adds the quick acquisition response used by Click AimAssist.
     */
    public static Rotation frameStep(float currentYaw, float currentPitch, Rotation desired,
                                     double speed, double sensitivity, double elapsedSeconds,
                                     boolean verticalAim) {
        Objects.requireNonNull(desired, "desired");

        double frameSeconds = finiteOr(elapsedSeconds, MIN_FRAME_SECONDS);
        frameSeconds = Math.max(MIN_FRAME_SECONDS, Math.min(MAX_FRAME_SECONDS, frameSeconds));
        double frameScale = frameSeconds * REFERENCE_FPS;
        double normalizedSpeed = Math.max(0.0, Math.min(20.0, finiteOr(speed, 0.0)));
        double normalizedSensitivity = Math.max(0.0, Math.min(20.0, finiteOr(sensitivity, 0.0)));
        double referenceResponse = Math.min(0.80,
            normalizedSpeed * 0.008 + normalizedSensitivity * 0.014);
        double response = 1.0 - Math.pow(1.0 - referenceResponse, frameScale);
        double maximumDegreesPerSecond = BASE_DEGREES_PER_SECOND
            + normalizedSpeed * 35.0
            + normalizedSensitivity * 15.0;
        double maximumStep = maximumDegreesPerSecond * frameSeconds;

        double yawDelta = MathHelper.wrapDegrees(desired.yaw() - currentYaw);
        double yawStep = MathHelper.clamp(yawDelta * response, -maximumStep, maximumStep);
        float yaw = MathHelper.wrapDegrees((float) (currentYaw + yawStep));

        if (!verticalAim) {
            return new Rotation(yaw, 0.0F);
        }

        double pitchDelta = desired.pitch() - currentPitch;
        double pitchStep = MathHelper.clamp(pitchDelta * response, -maximumStep, maximumStep);
        float pitch = (float) (currentPitch + pitchStep);
        return new Rotation(yaw, pitch);
    }

    private static double sample(RandomGenerator random, double minimum, double maximum) {
        if (!(maximum > minimum)) {
            return (minimum + maximum) * 0.5;
        }
        return random.nextDouble(minimum, maximum);
    }

    private static double finiteOr(double value, double fallback) {
        return Double.isFinite(value) ? value : fallback;
    }
}


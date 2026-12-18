package dev.renderbridge.feature.world.silt;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure-math projectile solver. No Minecraft types here so it can be unit tested.
 *
 * Vanilla arrow flight per tick: position += velocity, then velocity *= 0.99 and velocity.y -= 0.05.
 * The move comes first: the drag and gravity a tick applies are what the next tick moves with.
 */
public final class Trajectory {
    public static final double DRAG = 0.99;
    public static final double GRAVITY = 0.05;
    /** Spacing between points on a sampled flight path, in blocks. */
    public static final double SAMPLE_STEP = 0.1;
    /** Half of a bolt's 0.5-block body, used when asking whether it really touches a block. */
    public static final double ARROW_RADIUS = 0.25;

    private Trajectory() {
    }

    public record Solution(float yaw, float pitch, double miss, double impactSpeed, int flightTicks) {
    }

    private record Sim(double miss, double impactSpeed, int ticks, double arrowX, double arrowY, double arrowZ) {
    }

    /**
     * Solves for the yaw/pitch that lands a projectile on the target, optionally leading a moving target.
     *
     * <p>The straight line from the muzzle to the target is only the first guess: gravity and drag
     * always pull the bolt below it, by an inch at close range and by far more at long range. Each
     * iteration flies the current guess and moves the aim point up by exactly the miss the flight
     * showed, so the returned angle is corrected even when the target is standing still. A moving
     * target adds its own lead to the corrected point; {@code predict} only controls that lead.
     *
     * @param speed initial projectile speed in blocks/tick
     * @param predict whether to lead the target's velocity
     */
    public static Solution solve(double ox, double oy, double oz,
                                 double tx, double ty, double tz,
                                 double tvx, double tvy, double tvz,
                                 double speed, boolean predict) {
        double aimX = tx;
        double aimY = ty;
        double aimZ = tz;
        float yaw = 0.0F;
        float pitch = 0.0F;
        double miss = Double.MAX_VALUE;
        double impactSpeed = speed;
        int flightTicks = 0;

        for (int iteration = 0; iteration < 8; iteration++) {
            double dx = aimX - ox;
            double dy = aimY - oy;
            double dz = aimZ - oz;
            double horizontal = Math.sqrt(dx * dx + dz * dz);
            if (horizontal < 1.0E-6 && Math.abs(dy) < 1.0E-6) {
                break;
            }

            yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
            pitch = (float) (-Math.toDegrees(Math.atan2(dy, horizontal)));

            Sim sim = simulate(ox, oy, oz, yaw, pitch, speed, tx, ty, tz, tvx, tvy, tvz);
            miss = sim.miss();
            impactSpeed = sim.impactSpeed();
            flightTicks = sim.ticks();

            if (miss <= 1.0E-5) {
                break;
            }

            // The point the last flight should have reached, without or with the target's own
            // motion, moved by the miss vector so the next flight passes through it.
            double targetX = tx + (predict ? tvx * sim.ticks() : 0.0);
            double targetY = ty + (predict ? tvy * sim.ticks() : 0.0);
            double targetZ = tz + (predict ? tvz * sim.ticks() : 0.0);
            aimX = targetX + (targetX - sim.arrowX());
            aimY = targetY + (targetY - sim.arrowY());
            aimZ = targetZ + (targetZ - sim.arrowZ());
        }

        return new Solution(yaw, pitch, miss, impactSpeed, flightTicks);
    }

    /** A point on a simulated flight path. */
    public record Sample(double x, double y, double z) {
    }

    /**
     * Walks the projectile's real flight and returns points along it, one every {@link #SAMPLE_STEP}
     * blocks. Used to work out which blocks the bolt actually passes through, so a fire can be put
     * on its line instead of guessed at.
     */
    public static List<Sample> flight(double ox, double oy, double oz, float yaw, float pitch,
                                      double speed, int maxTicks) {
        double yawRad = Math.toRadians(yaw);
        double pitchRad = Math.toRadians(pitch);

        double vx = -Math.sin(yawRad) * Math.cos(pitchRad) * speed;
        double vy = -Math.sin(pitchRad) * speed;
        double vz = Math.cos(yawRad) * Math.cos(pitchRad) * speed;

        double px = ox;
        double py = oy;
        double pz = oz;

        List<Sample> samples = new ArrayList<>();
        samples.add(new Sample(px, py, pz));

        for (int tick = 0; tick < maxTicks; tick++) {
            // Move on the velocity the last tick left behind, then apply this tick's drag and
            // gravity. Applying them first would move every sample one tick too slow.
            double nextX = px + vx;
            double nextY = py + vy;
            double nextZ = pz + vz;
            vx *= DRAG;
            vy = vy * DRAG - GRAVITY;
            vz *= DRAG;
            double dx = nextX - px;
            double dy = nextY - py;
            double dz = nextZ - pz;
            double length = Math.sqrt(dx * dx + dy * dy + dz * dz);

            int steps = Math.max(1, (int) Math.ceil(length / SAMPLE_STEP));
            for (int step = 1; step <= steps; step++) {
                double t = (double) step / steps;
                samples.add(new Sample(px + dx * t, py + dy * t, pz + dz * t));
            }

            px = nextX;
            py = nextY;
            pz = nextZ;

            if (py < -128.0) {
                break;
            }
        }

        return samples;
    }

    /**
     * The bolt's position at the end of every tick, which is the only place the game itself looks at
     * it: a fire block lights a passing bolt from its entity-collision callback, and that runs once
     * per tick, at the arrow's position after that tick's movement. A cell the line merely crosses
     * between two ticks is never seen by the game, so a fire there lights nothing.
     */
    public static List<Sample> ticks(double ox, double oy, double oz, float yaw, float pitch,
                                     double speed, int maxTicks) {
        double yawRad = Math.toRadians(yaw);
        double pitchRad = Math.toRadians(pitch);

        double vx = -Math.sin(yawRad) * Math.cos(pitchRad) * speed;
        double vy = -Math.sin(pitchRad) * speed;
        double vz = Math.cos(yawRad) * Math.cos(pitchRad) * speed;

        double px = ox;
        double py = oy;
        double pz = oz;

        List<Sample> out = new ArrayList<>();
        for (int tick = 0; tick < maxTicks; tick++) {
            px += vx;
            py += vy;
            pz += vz;
            vx *= DRAG;
            vy = vy * DRAG - GRAVITY;
            vz *= DRAG;
            if (py < -128.0) {
                break;
            }
            out.add(new Sample(px, py, pz));
        }
        return out;
    }

    /** Whether a sampled flight passes through the block at {@code x, y, z}. */
    public static boolean crosses(List<Sample> path, int x, int y, int z) {
        for (Sample sample : path) {
            if ((int) Math.floor(sample.x()) == x
                    && (int) Math.floor(sample.y()) == y
                    && (int) Math.floor(sample.z()) == z) {
                return true;
            }
        }
        return false;
    }

    /**
     * Whether a sampled flight passes close enough to the block for the bolt's own body to touch
     * it: the same test as {@link #crosses}, with the cell expanded by {@link #ARROW_RADIUS}.
     *
     * <p>This is the test the cart cannon uses to decide where a fire will light the bolt. A bolt
     * is a 0.5-block body, so a cell whose top the centre line only just clears still catches
     * fire; testing the centre point alone would refuse a fire the game would happily ignite.
     */
    public static boolean crossesNear(List<Sample> path, int x, int y, int z) {
        for (Sample sample : path) {
            if (sample.x() >= x - ARROW_RADIUS && sample.x() <= x + 1 + ARROW_RADIUS
                    && sample.y() >= y - ARROW_RADIUS && sample.y() <= y + 1 + ARROW_RADIUS
                    && sample.z() >= z - ARROW_RADIUS && sample.z() <= z + 1 + ARROW_RADIUS) {
                return true;
            }
        }
        return false;
    }

    private static Sim simulate(double ox, double oy, double oz, float yaw, float pitch, double speed,
                                double tx, double ty, double tz, double tvx, double tvy, double tvz) {
        double yawRad = Math.toRadians(yaw);
        double pitchRad = Math.toRadians(pitch);

        double vx = -Math.sin(yawRad) * Math.cos(pitchRad) * speed;
        double vy = -Math.sin(pitchRad) * speed;
        double vz = Math.cos(yawRad) * Math.cos(pitchRad) * speed;

        double px = ox;
        double py = oy;
        double pz = oz;

        double best = Double.MAX_VALUE;
        int bestTick = 0;
        double bestSpeed = speed;
        double bestX = px;
        double bestY = py;
        double bestZ = pz;

        for (int tick = 1; tick <= 80; tick++) {
            double previousX = px;
            double previousY = py;
            double previousZ = pz;
            // The velocity that actually carries the bolt along this segment; drag and gravity are
            // applied at the end of the tick, after the move, exactly like the game does.
            double segmentSpeed = Math.sqrt(vx * vx + vy * vy + vz * vz);

            px += vx;
            py += vy;
            pz += vz;
            vx *= DRAG;
            vy = vy * DRAG - GRAVITY;
            vz *= DRAG;

            if (py < -128.0) {
                break;
            }

            double targetX = tx + tvx * tick;
            double targetY = ty + tvy * tick;
            double targetZ = tz + tvz * tick;

            // The arrow flies in a straight segment between ticks, so the closest approach can
            // happen inside a tick (this matters for short range, where it crosses in under a tick).
            double segX = px - previousX;
            double segY = py - previousY;
            double segZ = pz - previousZ;
            double segLengthSq = segX * segX + segY * segY + segZ * segZ;
            double along = segLengthSq < 1.0E-12 ? 0.0
                    : ((targetX - previousX) * segX + (targetY - previousY) * segY + (targetZ - previousZ) * segZ) / segLengthSq;
            along = Math.max(0.0, Math.min(1.0, along));

            double closestX = previousX + segX * along;
            double closestY = previousY + segY * along;
            double closestZ = previousZ + segZ * along;
            double dx = closestX - targetX;
            double dy = closestY - targetY;
            double dz = closestZ - targetZ;
            double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);

            if (distance < best) {
                best = distance;
                bestTick = tick;
                bestSpeed = segmentSpeed;
                bestX = closestX;
                bestY = closestY;
                bestZ = closestZ;
            }
        }

        return new Sim(best, bestSpeed, bestTick, bestX, bestY, bestZ);
    }

    /**
     * Vanilla TNT minecart power when detonated by a flaming arrow:
     * base 4 plus a random bonus up to 1.5x the arrow speed, capped at 7.5 bonus.
     */
    public static double maxPower(double arrowSpeed) {
        return 4.0 + Math.min(1.5 * arrowSpeed, 7.5);
    }
}

package dev.renderbridge.feature.world.silt;

/**
 * The maths of a smooth rotation, with nothing Minecraft in it.
 *
 * <p>A glide holds a yaw/pitch pair and an aim, both in the same 360 frame. Each {@link #advance}
 * closes the straight-line distance to the aim with a speed that starts from rest, accelerates into
 * the turn, brakes over the last couple of ticks of travel (never less than {@code arrivalZone} degrees), is capped at the caller's degrees per
 * tick and never overshoots: the last step lands exactly on the aim. Yaw and pitch move along the
 * same vector, so both arrive together instead of one axis dragging behind.
 *
 * <p>{@link #lattice} snaps an angle onto the mouse-sensitivity grid, measured from the angle the
 * server already has, which is what makes a silent rotation indistinguishable from a hand moved
 * mouse.
 */
public final class ArcGlide {
    private static final float EPSILON = 1.0E-4F;
    /** How many ticks of travel ahead the glide starts braking for. */
    private static final float BRAKING_TICKS = 2.0F;

    private final float arrivalZone;
    private final float acceleration;
    private final float braking;

    private float yaw;
    private float pitch;
    private float aimYaw;
    private float aimPitch;
    private float speed;
    private boolean arrived = true;

    /**
     * @param arrivalZone  degrees left to turn at which braking starts
     * @param acceleration fraction of the speed gap picked up per tick while speeding up (0-1)
     * @param braking      fraction of the speed gap given back per tick while slowing down (0-1)
     */
    public ArcGlide(float yaw, float pitch, float arrivalZone, float acceleration, float braking) {
        this.yaw = yaw;
        this.pitch = pitch;
        this.aimYaw = yaw;
        this.aimPitch = pitch;
        this.arrivalZone = Math.max(EPSILON, arrivalZone);
        this.acceleration = clamp(acceleration, 0.0F, 1.0F);
        this.braking = clamp(braking, 0.0F, 1.0F);
    }

    /**
     * Points the glide at an aim. The aim is re-based into the 360 frame the glide is already
     * turning in, so landing on it can never read as a ~360 degree jump. Speed is kept.
     */
    public void aim(float yaw, float pitch) {
        this.aimYaw = this.yaw + normalize(yaw - this.yaw);
        this.aimPitch = pitch;
        this.arrived = false;
    }

    /** One tick of the glide. {@return whether the aim has been reached exactly.} */
    public boolean advance(float maxStepPerTick) {
        float cap = Math.max(EPSILON, maxStepPerTick);
        float deltaYaw = normalize(aimYaw - yaw);
        float deltaPitch = aimPitch - pitch;
        float distance = (float) Math.hypot(deltaYaw, deltaPitch);

        if (distance <= EPSILON) {
            land();
            return true;
        }

        // Brake for a couple of ticks of travel, not a fixed angle, so a fast turn cannot
        // cover the whole braking zone in one step and slam into the aim.
        float zone = Math.max(arrivalZone, speed * BRAKING_TICKS);
        float approach = clamp(distance / zone, 0.12F, 1.0F);
        float wanted = cap * approach;
        float response = speed < wanted ? acceleration : braking;
        speed += (wanted - speed) * response;
        speed = Math.min(speed, cap);

        float travelled = Math.min(speed, distance);
        yaw += deltaYaw / distance * travelled;
        pitch += deltaPitch / distance * travelled;

        if (travelled >= distance - EPSILON) {
            land();
            return true;
        }
        return false;
    }

    public float yaw() {
        return yaw;
    }

    public float pitch() {
        return pitch;
    }

    public float speed() {
        return speed;
    }

    public boolean isArrived() {
        return arrived;
    }

    private void land() {
        yaw = aimYaw;
        pitch = aimPitch;
        speed = 0.0F;
        arrived = true;
    }

    /**
     * Snaps {@code value} onto the grid of {@code step} degrees anchored at {@code from}, which is
     * the angle the server already received.
     *
     * <p>With {@code widen} a move smaller than one cell is pushed out to a whole cell instead of
     * being rounded away, so a very slow glide still progresses; without it the value is rounded
     * honestly, which is what a settled aim wants.
     */
    public static float lattice(float from, float value, float step, boolean widen) {
        if (step <= 0.0F) {
            return value;
        }
        float snapped = from + Math.round((value - from) / step) * step;
        if (widen && Math.abs(snapped - from) <= EPSILON && Math.abs(value - from) > EPSILON) {
            snapped = from + Math.signum(value - from) * step;
        }
        return snapped;
    }

    /** Wraps an angle difference into {@code [-180, 180)}. */
    public static float normalize(float angle) {
        float wrapped = angle % 360.0F;
        if (wrapped >= 180.0F) {
            wrapped -= 360.0F;
        }
        if (wrapped < -180.0F) {
            wrapped += 360.0F;
        }
        return wrapped;
    }

    private static float clamp(float value, float min, float max) {
        return value < min ? min : (value > max ? max : value);
    }
}

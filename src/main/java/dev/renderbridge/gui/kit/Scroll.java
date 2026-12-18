package dev.renderbridge.gui.kit;

/**
 * Smooth scrolling for the interface: a target that the drawn position eases towards.
 *
 * <p>The old sidebar screen kept a {@code scroll} and a {@code scrollTarget} pair with a
 * hand-rolled easing step in every draw call; this is the same idea with the kit's
 * {@link Transition} doing the easing, so a wheel notch glides instead of jumping, and a list
 * that shrinks under the cursor clamps itself back on the next frame.
 *
 * <p>The glide is a {@link Transition.Easing#EASE_OUT_EXPO} over {@link #GLIDE_MILLIS}: the curve
 * takes off fast and then keeps landing, which is what makes a list feel like it is moving rather
 * than stepping - "buttery smooth scroll animation bhi dal". A linear or cubic ease of the same
 * length arrives early and then sits still, and reads as a jump followed by a pause.
 */
public final class Scroll {
    /** How long a notch takes to reach the target. */
    private static final int GLIDE_MILLIS = 240;
    private final Transition shown = new Transition(0.0F, GLIDE_MILLIS, Transition.Easing.EASE_OUT_EXPO);
    private final float step;
    private float target;

    public Scroll(float step) {
        this.step = step;
    }

    /**
     * Adds a wheel notch and returns the new target.
     *
     * <p>Positive {@code amount} is a wheel <b>up</b> (that is what the game hands the screen),
     * and rolling up has to move the list up - i.e. <b>decrease</b> the scroll offset. The old
     * {@code + amount * step} did the opposite, so every list in the sidebar ran backwards
     * against the panels screen, which has always been
     * {@code scroll - Math.round(verticalAmount * speed)}. The sign is the contract: a wheel up
     * shows earlier content on both screens.
     */
    public float wheel(double amount) {
        target = Math.max(0.0F, target - (float) amount * step);
        return target;
    }

    public float target() {
        return target;
    }

    /** The position to draw at. */
    public float value() {
        shown.set(target);
        return shown.value();
    }

    /** Keeps the target inside {@code 0..max} (call once the content size is known). */
    public float clamp(float max) {
        if (target > max) target = Math.max(0.0F, max);
        if (target < 0.0F) target = 0.0F;
        return target;
    }

    public boolean active() {
        return target > 0.01F || shown.value() > 0.01F;
    }

    public void reset() {
        target = 0.0F;
        shown.snap(0.0F);
    }

    public void set(float value) {
        target = Math.max(0.0F, value);
    }
}

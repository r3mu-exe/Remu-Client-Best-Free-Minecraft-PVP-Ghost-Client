package com.lambyvals.lumenpulse.emit;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

/** Prevents an OS-visible click pulse from causing a second vanilla action. */public final class PulseGuard {
    private static final long SUPPRESSION_NANOS = 250_000_000L;
    /** The longest window one request may open, so a bad millisecond value cannot pin it open. */
    private static final long MAX_SUPPRESSION_NANOS = 1_000_000_000L;
    private static final WindowGate WINDOW = new WindowGate();
    private static final ThreadLocal<Boolean> LOGICAL_ACTION = ThreadLocal.withInitial(() -> false);

    /**
     * Depth counter for mouse edges this client injects straight into
     * Minecraft's own mouse handler. While it is above zero the event being
     * dispatched is ours, not the player's: every screen must ignore it, or a
     * single physical click ends up toggling a module twice (the synthetic
     * release re-entered the settings GUI, nulled the pending press candidate
     * and crashed the game on release of the outer frame).
     */
    private static final AtomicInteger INJECTION_DEPTH = new AtomicInteger();

    private PulseGuard() {
    }

    public static void beginInjection() {
        INJECTION_DEPTH.incrementAndGet();
    }

    public static void endInjection() {
        while (true) {
            int current = INJECTION_DEPTH.get();
            if (current <= 0 || INJECTION_DEPTH.compareAndSet(current, current - 1)) {
                return;
            }
        }
    }

    /** True while an injected mouse edge is being dispatched to a screen. */
    public static boolean isInjectingInput() {
        return INJECTION_DEPTH.get() > 0;
    }

    public static boolean runLogicalAction(BooleanSupplier action) {
        boolean previous = LOGICAL_ACTION.get();
        LOGICAL_ACTION.set(true);
        try {
            return action.getAsBoolean();
        } finally {
            LOGICAL_ACTION.set(previous);
        }
    }

    /** The default window: long enough for one pulse pair to be processed as a click. */
    public static void arm() {
        WINDOW.arm(System.nanoTime(), SUPPRESSION_NANOS);
    }

    /**
     * Arms the window for a caller that knows how long its own click lasts.
     *
     * <p>The window is measured from <b>now</b> and only ever extends (see {@link WindowGate}), so
     * a burst of clicks keeps it alive across the whole burst instead of letting it lapse between
     * two pairs - which is what left the vanilla action free to run a frame late and land as a
     * second hit.
     *
     * @param millis how long vanilla actions stay suppressed, clamped to 1 s
     */
    public static void arm(long millis) {
        long nanos = Math.max(0L, Math.min(MAX_SUPPRESSION_NANOS, millis * 1_000_000L));
        WINDOW.arm(System.nanoTime(), nanos);
    }

    /**
     * True while the vanilla action the game is about to run belongs to one of our own clicks.
     *
     * <p>A logical action is exempt: {@code PulseEmitter} wraps the action it <i>wants</i> the game
     * to perform in {@link #runLogicalAction}, and suppressing that one would be suppressing our own
     * hit rather than the duplicate it would cause.
     */
    public static boolean shouldSuppressVanillaAction() {
        return !LOGICAL_ACTION.get() && WINDOW.isActive(System.nanoTime());
    }
}

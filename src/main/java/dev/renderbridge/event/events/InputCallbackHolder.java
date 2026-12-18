package dev.renderbridge.event.events;

public final class InputCallbackHolder {
    public static volatile Runnable inputCallback;
    public static volatile boolean suppressSprintOnAttack;

    /**
     * CritAssist has released the forward key for one swing of the Triggerbot's
     * airborne-forward guard. While set, {@code forwardKey.isPressed()} reports
     * false (matching the released key), so the guard lets the crit through.
     */
    public static volatile boolean releasedForwardForCrit;

    private InputCallbackHolder() {}

    public static void fire() {
        Runnable cb = inputCallback;
        if (cb != null) cb.run();
    }
}

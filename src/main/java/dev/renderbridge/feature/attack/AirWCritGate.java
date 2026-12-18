package dev.renderbridge.feature.attack;

/**
 * Shared decision for the Triggerbot's airborne-forward guard and CritAssist's
 * hand-off of the forward key.
 *
 * <p>The guard refuses any hit that starts while the player is airborne with the
 * forward key held — which is exactly the window a critical hit lives in, because
 * a swing only crits while falling, off the ground and not sprinting. Instead of
 * weakening the guard, CritAssist releases the forward key for that one swing:
 * the guard then sees no held key, the hit is allowed, and the crit lands.
 */
final class AirWCritGate {

    private AirWCritGate() {
    }

    /** The guard only arms while airborne with the forward key held. */
    static boolean guardArmed(boolean toggle, boolean airborne, boolean forwardHeld) {
        return toggle && airborne && forwardHeld;
    }

    /** The fall a crit needs: airborne, descending and past the configured drop. */
    static boolean critWindowOpen(boolean airborne, double fallDistance, double velocityY, double fallThreshold) {
        return airborne && fallDistance > 0.0 && velocityY <= fallThreshold;
    }

    /** How urgent the exchange is, from a calm approach (0) to a trade at reach (1). */
    static double combatUrgency(double distance, boolean enemyOnUs, boolean closingIn, boolean lowHealth) {
        double proximity = Math.max(0.0, Math.min(1.0, (3.5 - distance) / 1.5));
        double urgency = (enemyOnUs ? 0.60 : 0.0)
                + proximity * 0.25
                + (closingIn ? 0.10 : 0.0)
                + (lowHealth ? 0.05 : 0.0);
        return Math.max(0.0, Math.min(1.0, urgency));
    }

    /** The crit-fall threshold for this tick: natural at rest, urgent under pressure. */
    static double adaptiveFallThreshold(double natural, double urgent, double urgency) {
        double share = Math.max(0.0, Math.min(1.0, urgency));
        return natural + (urgent - natural) * share;
    }

    /**
     * CritAssist only hands the forward key off for a swing that is otherwise
     * ready: an armed guard, an open crit window and the attack itself unblocked.
     */
    static boolean handOffForward(boolean guardArmed, boolean critWindowOpen, boolean swingReady) {
        return guardArmed && critWindowOpen && swingReady;
    }

    /**
     * Whether a swing can still land for real, i.e. whether the target's hurt window
     * (the ten ticks in which the server throws away any hit that is not bigger than
     * the last one) will be over by the time our attack packet arrives.
     *
     * <p>The window is observed late: the damage packet reaches us {@code RTT/2} after
     * it happened, and our swing needs another {@code RTT/2} to get back, so the server
     * is {@code RTT} ahead of the {@code hurtTime} we can see. A swing is therefore safe
     * once the observed {@code hurtTime} has dropped to {@code RTT} ticks
     * ({@code pingMs / 50}) — which is exactly the window that has to be waited out on
     * a low ping, and shrinks to nothing on a high one instead of stalling the attack.
     */
    static boolean canLand(int hurtTime, int pingMs) {
        return hurtTime <= Math.max(0, pingMs) / 50;
    }

    /** The wasted-hit guard is optional: off means every swing goes out as before. */
    static boolean blocked(boolean guardOn, int hurtTime, int pingMs) {
        return guardOn && !canLand(hurtTime, pingMs);
    }

    /**
     * Whether a key binding may be written at all this tick.
     *
     * <p>A screen (inventory, chat, ESC) takes the keys over while it is open:
     * {@code MinecraftClient.setScreen} runs {@code KeyBinding.unpressAll()} on the way in, and the
     * screen then consumes the key events, so the release of a key pressed under it never arrives.
     * {@code ClientPlayerEntity.tickMovement} calls {@code input.tick()} every tick regardless, and
     * that reads nothing but the bindings — so a binding written while a screen is open is a player
     * who keeps walking forward with the inventory up, and keeps walking after he lets go.
     *
     * <p>CritAssist hands the forward key back when a fall ends, and the fall can end with the
     * inventory open: vanilla has already wiped the keys there (and only a screen CLOSE re-syncs
     * them), so the only correct answer under a screen is to leave every key alone.
     */
    static boolean mayWriteKeyState(boolean screenOpen) {
        return !screenOpen;
    }
}

package com.lambyvals.lumenpulse.adaptive;

/** Smart always attempts the axe combo when enabled and the target is shielding. */
final class AdaptiveStunPolicy {
    private AdaptiveStunPolicy() {
    }

    static boolean shouldAttempt(boolean enabled, boolean shielding, double fallenBlocks) {
        return enabled && shielding;
    }
}


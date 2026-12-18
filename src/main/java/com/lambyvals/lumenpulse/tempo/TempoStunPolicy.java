package com.lambyvals.lumenpulse.tempo;

/** Pure eligibility rule for beginning the CPS axe-to-quell shield combo. */
final class TempoStunPolicy {
    private TempoStunPolicy() {
    }

    static boolean shouldStart(
        boolean enabled,
        boolean selectedTargetUnderCrosshair,
        boolean targetIsPlayer,
        boolean targetIsShielding,
        boolean hasAxe,
        boolean hasQuell,
        boolean spearSequenceActive,
        boolean spearPrimaryReady
    ) {
        return enabled
            && selectedTargetUnderCrosshair
            && targetIsPlayer
            && targetIsShielding
            && hasAxe
            && hasQuell
            && (!spearSequenceActive || spearPrimaryReady);
    }
}


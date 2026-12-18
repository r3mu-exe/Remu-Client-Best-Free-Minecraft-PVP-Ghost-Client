package com.lambyvals.lumenpulse.tempo;

import com.lambyvals.lumenpulse.profile.AutoProfileConfig;

/** Pure selection of the exactly-once click route for one due CPS pulse. */
final class TempoPolicy {
    enum Crosshair {
        SELECTED_TARGET,
        OTHER_ENTITY,
        BLOCK,
        MISS
    }

    enum Route {
        NONE,
        SELECTED_TARGET_ROUTE,
        ALWAYS_VANILLA,
        ALWAYS_BLOCK_SAFE
    }

    private TempoPolicy() {
    }

    static Route choose(
        AutoProfileConfig.HitMode hitMode,
        boolean hasSelectedTarget,
        Crosshair crosshair,
        boolean airborne
    ) {
        if (!hasSelectedTarget) {
            return Route.NONE;
        }
        if (hitMode == AutoProfileConfig.HitMode.TARGET_ONLY) {
            return crosshair == Crosshair.SELECTED_TARGET
                ? Route.SELECTED_TARGET_ROUTE
                : Route.NONE;
        }
        return crosshair == Crosshair.SELECTED_TARGET || crosshair == Crosshair.OTHER_ENTITY
            ? Route.ALWAYS_VANILLA
            : Route.NONE;
    }
}


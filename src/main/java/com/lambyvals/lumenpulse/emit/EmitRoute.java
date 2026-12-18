package com.lambyvals.lumenpulse.emit;

/** Chooses the most visible available output for one simulated mouse click. */
final class EmitRoute {
    enum Route {
        WINDOWS,
        ROBOT,
        INTERNAL
    }

    private EmitRoute() {
    }

    static Route choose(boolean physicallyHeld, boolean windowsAvailable, boolean robotAvailable) {
        if (windowsAvailable) {
            return Route.WINDOWS;
        }
        if (robotAvailable) {
            return Route.ROBOT;
        }
        return Route.INTERNAL;
    }
}


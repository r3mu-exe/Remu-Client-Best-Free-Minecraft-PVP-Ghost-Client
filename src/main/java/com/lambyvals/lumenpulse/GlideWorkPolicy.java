package com.lambyvals.lumenpulse;

/** Shared gate for automation that may optionally run while actively gliding. */
public final class GlideWorkPolicy {
    private GlideWorkPolicy() {
    }

    public static boolean canWork(boolean workWithElytra, boolean gliding) {
        return workWithElytra || !gliding;
    }
}

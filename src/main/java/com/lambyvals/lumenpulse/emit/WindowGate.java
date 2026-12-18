package com.lambyvals.lumenpulse.emit;

import java.util.concurrent.atomic.AtomicLong;

/** Thread-safe monotonic deadline used to suppress duplicate vanilla input. */
public final class WindowGate {
    private final AtomicLong deadline = new AtomicLong();

    public void arm(long now, long duration) {
        long safeDuration = Math.max(0L, duration);
        long requested = now > Long.MAX_VALUE - safeDuration
            ? Long.MAX_VALUE
            : now + safeDuration;
        deadline.accumulateAndGet(requested, Math::max);
    }

    public boolean isActive(long now) {
        return now <= deadline.get();
    }
}


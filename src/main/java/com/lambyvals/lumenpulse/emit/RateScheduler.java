package com.lambyvals.lumenpulse.emit;

import java.util.Objects;
import java.util.random.RandomGenerator;

/** Pure CPS interval/roll helpers plus resettable pending-pulse state. */
public final class RateScheduler {
    private static final double MIN_CPS = 1.0;
    private static final double MAX_CPS = 30.0;
    private static final double DEFAULT_MINIMUM_CPS = 16.8;
    private static final double DEFAULT_MAXIMUM_CPS = 21.8;
    private static final long NO_PENDING_DOUBLE_CLICK = Long.MAX_VALUE;

    private long pendingDoubleClickNanos = NO_PENDING_DOUBLE_CLICK;

    /** Returns one sampled click interval, normalizing crossed or invalid CPS values. */
    public static long nextDelayNanos(RandomGenerator random, double first, double second) {
        Objects.requireNonNull(random, "random");

        double normalizedFirst = normalizeCps(first, DEFAULT_MINIMUM_CPS);
        double normalizedSecond = normalizeCps(second, DEFAULT_MAXIMUM_CPS);
        double low = Math.min(normalizedFirst, normalizedSecond);
        double high = Math.max(normalizedFirst, normalizedSecond);
        double cps = low == high ? low : random.nextDouble(low, high);
        return Math.round(1_000_000_000.0 / cps);
    }

    /** Rolls a percentage chance without consuming randomness at either edge. */
    public static boolean rollDoubleClick(RandomGenerator random, double chancePercent) {
        Objects.requireNonNull(random, "random");
        if (!Double.isFinite(chancePercent) || chancePercent <= 0.0) {
            return false;
        }
        if (chancePercent >= 100.0) {
            return true;
        }
        return random.nextDouble(100.0) < chancePercent;
    }

    /** Queues an already sampled extra pulse at the supplied monotonic timestamp. */
    public void queueDoubleClick(long dueNanos) {
        pendingDoubleClickNanos = dueNanos;
    }

    public boolean isDoubleClickPending() {
        return pendingDoubleClickNanos != NO_PENDING_DOUBLE_CLICK;
    }

    /** Checks readiness without consuming the pending pulse. */
    public boolean isDoubleClickDue(long nowNanos) {
        return isDoubleClickPending() && nowNanos >= pendingDoubleClickNanos;
    }

    /** Consumes the extra pulse only once its due time has been reached. */
    public boolean consumeDoubleClickIfDue(long nowNanos) {
        if (!isDoubleClickDue(nowNanos)) {
            return false;
        }
        pendingDoubleClickNanos = NO_PENDING_DOUBLE_CLICK;
        return true;
    }

    /** Clears all pending pulse state, including a queued double click. */
    public void reset() {
        pendingDoubleClickNanos = NO_PENDING_DOUBLE_CLICK;
    }

    private static double normalizeCps(double value, double fallback) {
        if (!Double.isFinite(value)) {
            return fallback;
        }
        return Math.max(MIN_CPS, Math.min(MAX_CPS, value));
    }
}


package com.lambyvals.lumenpulse.tempo;

import com.lambyvals.lumenpulse.emit.RateScheduler;

import java.util.Objects;
import java.util.random.RandomGenerator;

/** Pure state/policy for CPS pulse timing and aim-point lifecycle decisions. */
final class TempoRuntimeState {
    static final long REJECTED_RETRY_NANOS = 25_000_000L;
    private static final long DOUBLE_CLICK_DELAY_MIN_NANOS = 25_000_000L;
    private static final long DOUBLE_CLICK_DELAY_MAX_EXCLUSIVE_NANOS = 46_000_000L;

    enum Pulse {
        NONE,
        NORMAL,
        DOUBLE
    }

    private final RateScheduler scheduler = new RateScheduler();
    private final RandomGenerator random;

    private Object targetIdentity;
    private boolean randomPointValid;
    private boolean normalPhaseStarted;
    private long nextClickNanos;
    private long retryNotBeforeNanos;

    TempoRuntimeState(RandomGenerator random) {
        this.random = Objects.requireNonNull(random);
    }

    /**
     * Starts generated cadence after the physical press's own click interval.
     * This prevents the initial manual attack and first generated attack from
     * both being emitted at hold activation.
     */
    void beginHold(long nowNanos, double minimumCps, double maximumCps) {
        normalPhaseStarted = true;
        retryNotBeforeNanos = 0L;
        nextClickNanos = addNanos(
            nowNanos,
            RateScheduler.nextDelayNanos(random, minimumCps, maximumCps)
        );
    }

    Pulse duePulse(long nowNanos) {
        if (nowNanos < retryNotBeforeNanos) {
            return Pulse.NONE;
        }
        if (scheduler.isDoubleClickDue(nowNanos)) {
            return Pulse.DOUBLE;
        }
        return !normalPhaseStarted || nowNanos >= nextClickNanos ? Pulse.NORMAL : Pulse.NONE;
    }

    void recordPulseResult(
        Pulse pulse,
        boolean executed,
        long nowNanos,
        double minimumCps,
        double maximumCps,
        double doubleClickChance
    ) {
        if (pulse == Pulse.NONE) {
            return;
        }
        if (!executed) {
            retryNotBeforeNanos = addNanos(nowNanos, REJECTED_RETRY_NANOS);
            return;
        }

        retryNotBeforeNanos = 0L;
        randomPointValid = false;
        if (pulse == Pulse.DOUBLE) {
            scheduler.consumeDoubleClickIfDue(nowNanos);
            return;
        }

        advanceNormalDeadlinePast(nowNanos, minimumCps, maximumCps);
        if (!scheduler.isDoubleClickPending()
            && RateScheduler.rollDoubleClick(random, doubleClickChance)) {
            scheduler.queueDoubleClick(addNanos(nowNanos, random.nextLong(
                DOUBLE_CLICK_DELAY_MIN_NANOS,
                DOUBLE_CLICK_DELAY_MAX_EXCLUSIVE_NANOS
            )));
        }
    }

    boolean setTargetIdentity(Object selectedIdentity) {
        if (targetIdentity == selectedIdentity) {
            return false;
        }
        targetIdentity = selectedIdentity;
        randomPointValid = false;
        return true;
    }

    boolean isRandomPointValid() {
        return randomPointValid;
    }

    void markRandomPointSampled() {
        randomPointValid = true;
    }

    boolean shouldApplyPitch(boolean verticalAim) {
        return verticalAim;
    }

    boolean hasPendingDoubleClick() {
        return scheduler.isDoubleClickPending();
    }

    boolean hasRuntimeState() {
        return targetIdentity != null
            || randomPointValid
            || normalPhaseStarted
            || retryNotBeforeNanos != 0L
            || scheduler.isDoubleClickPending();
    }

    void reset() {
        targetIdentity = null;
        randomPointValid = false;
        normalPhaseStarted = false;
        nextClickNanos = 0L;
        retryNotBeforeNanos = 0L;
        scheduler.reset();
    }

    private void advanceNormalDeadlinePast(long nowNanos, double minimumCps, double maximumCps) {
        long deadline = normalPhaseStarted ? nextClickNanos : nowNanos;
        normalPhaseStarted = true;
        do {
            long advanced = addNanos(
                deadline,
                RateScheduler.nextDelayNanos(random, minimumCps, maximumCps)
            );
            if (advanced == deadline) {
                nextClickNanos = Long.MAX_VALUE;
                return;
            }
            deadline = advanced;
        } while (deadline <= nowNanos);
        nextClickNanos = deadline;
    }

    private long addNanos(long start, long duration) {
        if (duration > 0L && start > Long.MAX_VALUE - duration) {
            return Long.MAX_VALUE;
        }
        return start + duration;
    }
}


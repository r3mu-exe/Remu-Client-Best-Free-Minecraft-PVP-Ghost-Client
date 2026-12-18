package com.lambyvals.lumenpulse;

import java.util.Objects;
import java.util.random.RandomGenerator;

/** Small human-scale delays used by the physical-LMB CPS path. */
public final class TimingJitter {
    private TimingJitter() {
    }

    public static long reactionDelayMillis(RandomGenerator random) {
        return sampleInclusive(random, 2L, 8L);
    }

    public static long slotSettleDelayMillis(RandomGenerator random) {
        return sampleInclusive(random, 1L, 4L);
    }

    private static long sampleInclusive(RandomGenerator random, long minimum, long maximum) {
        Objects.requireNonNull(random);
        return random.nextLong(minimum, maximum + 1L);
    }
}

package com.lambyvals.lumenpulse.adaptive;

import java.util.Objects;
import java.util.random.RandomGenerator;

/** Fast human-possible timing used only by automatic Smart combat. */
final class AdaptiveTiming {
    private AdaptiveTiming() {
    }

    static long reactionDelayMillis(RandomGenerator random) {
        return sampleInclusive(random, 2L, 8L);
    }

    static long slotSettleDelayMillis(RandomGenerator random) {
        return sampleInclusive(random, 1L, 4L);
    }

    static long stunFollowupDelayMillis(RandomGenerator random) {
        return sampleInclusive(random, 6L, 12L);
    }

    private static long sampleInclusive(RandomGenerator random, long minimum, long maximum) {
        Objects.requireNonNull(random);
        return random.nextLong(minimum, maximum + 1L);
    }
}


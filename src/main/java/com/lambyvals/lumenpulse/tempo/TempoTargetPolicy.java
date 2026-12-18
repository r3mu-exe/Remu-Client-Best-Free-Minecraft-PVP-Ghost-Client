package com.lambyvals.lumenpulse.tempo;

import java.util.List;

/** Pure CPS target filtering, retention, and nearest-distance ranking policy. */
final class TempoTargetPolicy {
    enum Kind {
        PLAYER,
        MOB,
        ARMOR_STAND,
        NON_LIVING
    }

    record Candidate<T>(
        T identity,
        Kind kind,
        boolean self,
        boolean alive,
        boolean spectator,
        boolean invisible,
        boolean visible,
        double distanceSquared
    ) {
    }

    private TempoTargetPolicy() {
    }

    static boolean isEligible(Candidate<?> candidate, boolean players, boolean mobs, double maximumDistance) {
        if (candidate == null
            || candidate.identity() == null
            || candidate.self()
            || !candidate.alive()
            || candidate.spectator()
            || candidate.invisible()
            || !candidate.visible()
            || !Double.isFinite(candidate.distanceSquared())
            || candidate.distanceSquared() < 0.0
            || !Double.isFinite(maximumDistance)
            || maximumDistance < 0.0
            || candidate.distanceSquared() > maximumDistance * maximumDistance) {
            return false;
        }

        return switch (candidate.kind()) {
            case PLAYER -> players;
            case MOB -> mobs;
            case ARMOR_STAND, NON_LIVING -> false;
        };
    }

    static <T> T retainOrNearest(
        T retainedIdentity,
        List<Candidate<T>> candidates,
        boolean players,
        boolean mobs,
        double maximumDistance
    ) {
        if (retainedIdentity != null) {
            for (Candidate<T> candidate : candidates) {
                if (candidate.identity() == retainedIdentity
                    && isEligible(candidate, players, mobs, maximumDistance)) {
                    return retainedIdentity;
                }
            }
        }

        T closest = null;
        double closestDistanceSquared = Double.POSITIVE_INFINITY;
        for (Candidate<T> candidate : candidates) {
            if (isEligible(candidate, players, mobs, maximumDistance)
                && candidate.distanceSquared() < closestDistanceSquared) {
                closest = candidate.identity();
                closestDistanceSquared = candidate.distanceSquared();
            }
        }
        return closest;
    }
}


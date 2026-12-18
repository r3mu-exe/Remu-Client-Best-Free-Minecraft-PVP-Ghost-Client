package dev.renderbridge.feature.misc;

import net.minecraft.util.math.Vec3d;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

final class RemoteDescentTracker {
    private static final double MOVEMENT_EPSILON = 0.01;

    private final Map<UUID, State> states = new HashMap<>();

    FallSnapshot observe(UUID playerId, Vec3d position, boolean onGround) {
        State state = states.get(playerId);
        if (state == null) {
            state = new State(position);
            states.put(playerId, state);
            return state.snapshot();
        }

        Vec3d velocity = position.subtract(state.position);
        state.position = position;
        state.velocity = velocity;

        if (onGround) {
            state.peakY = position.y;
            state.fallDistance = 0.0;
            state.falling = false;
        } else if (velocity.y < -MOVEMENT_EPSILON) {
            if (!state.falling) {
                state.peakY = Math.max(state.peakY, position.y - velocity.y);
            }
            state.falling = true;
            state.fallDistance = Math.max(0.0, state.peakY - position.y);
        } else if (velocity.y > MOVEMENT_EPSILON) {
            state.peakY = position.y;
            state.fallDistance = 0.0;
            state.falling = false;
        }

        return state.snapshot();
    }

    FallSnapshot get(UUID playerId) {
        State state = states.get(playerId);
        return state == null ? null : state.snapshot();
    }

    void retainOnly(Set<UUID> visiblePlayers) {
        states.keySet().retainAll(visiblePlayers);
    }

    void clear() {
        states.clear();
    }

    record FallSnapshot(double fallDistance, Vec3d velocity, boolean falling) {
        boolean isFallingAtLeast(double distance) {
            return falling && fallDistance >= distance;
        }
    }

    private static final class State {
        private Vec3d position;
        private Vec3d velocity = Vec3d.ZERO;
        private double peakY;
        private double fallDistance;
        private boolean falling;

        private State(Vec3d position) {
            this.position = position;
            this.peakY = position.y;
        }

        private FallSnapshot snapshot() {
            return new FallSnapshot(fallDistance, velocity, falling);
        }
    }
}

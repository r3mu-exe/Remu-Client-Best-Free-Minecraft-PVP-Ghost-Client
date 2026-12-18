package com.lambyvals.lumenpulse.emit;

import java.util.List;

/** Mouse edges needed to expose one generated click without losing a held LMB. */
public record PulseEmitPlan(List<Edge> edges) {
    public enum Edge {
        PRESS,
        RELEASE
    }

    public PulseEmitPlan {
        edges = List.copyOf(edges);
    }

    public static PulseEmitPlan forPhysicalState(boolean physicallyHeld) {
        return physicallyHeld
            ? new PulseEmitPlan(List.of(Edge.RELEASE, Edge.PRESS))
            : new PulseEmitPlan(List.of(Edge.PRESS, Edge.RELEASE));
    }

    public long edgeGapMillis() {
        return edges.getFirst() == Edge.RELEASE ? 8L : 35L;
    }
}


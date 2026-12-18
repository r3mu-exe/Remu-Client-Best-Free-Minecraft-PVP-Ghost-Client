package dev.renderbridge.feature.attack.quell.handlers;

public record MouseDelta(int horizontalCounts, int verticalCounts) {
    public static final MouseDelta ZERO = new MouseDelta(0, 0);
}

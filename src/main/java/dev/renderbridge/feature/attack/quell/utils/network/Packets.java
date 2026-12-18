package dev.renderbridge.feature.attack.quell.utils.network;

public final class Packets {
    private static final double SCALE = 4096.0D;
    private Packets() {}
    public static double applyRelativeDelta(double coordinate, long delta) {
        return delta == 0L ? coordinate : (Math.round(coordinate * SCALE) + delta) / SCALE;
    }
}

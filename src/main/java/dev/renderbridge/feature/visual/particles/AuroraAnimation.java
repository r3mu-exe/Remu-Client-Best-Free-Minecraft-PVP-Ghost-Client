package dev.renderbridge.feature.visual.particles;

class AuroraAnimation {
    private long startedAt = System.currentTimeMillis();
    protected int ms = 1;
    protected double value = 1.0;
    protected AuroraDirection direction = AuroraDirection.FORWARDS;

    AuroraAnimation setMs(int ms) { this.ms = Math.max(1, ms); return this; }
    AuroraAnimation setValue(double value) { this.value = value; return this; }
    void setDirection(AuroraDirection next) {
        if (direction == next) return;
        long elapsed = Math.min(ms, System.currentTimeMillis() - startedAt);
        startedAt = System.currentTimeMillis() - (ms - elapsed);
        direction = next;
    }
    void setAuroraDirection(AuroraDirection next) { setDirection(next); }
    double calculation(double elapsed) {
        double x = Math.max(0.0, Math.min(1.0, elapsed / ms));
        return x < 0.5 ? 2.0 * x * x : 1.0 - Math.pow(-2.0 * x + 2.0, 2.0) / 2.0;
    }
    Double getOutput() {
        long elapsed = Math.min(ms, Math.max(0L, System.currentTimeMillis() - startedAt));
        double forward = calculation(elapsed) * value;
        return direction == AuroraDirection.FORWARDS ? forward : value - forward;
    }
}

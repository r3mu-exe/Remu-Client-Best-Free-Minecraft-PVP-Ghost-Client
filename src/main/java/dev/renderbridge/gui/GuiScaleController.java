package dev.renderbridge.gui;

public final class GuiScaleController {
    public static final double MIN_SCALE = 0.50;
    public static final double MAX_SCALE = 1.60;
    public static final double STEP = 0.05;

    private GuiScaleController() {
    }

    public static double adjust(double currentScale, double wheelAmount) {
        if (wheelAmount == 0.0) return clamp(currentScale);
        double direction = Math.signum(wheelAmount);
        double stepped = Math.round((currentScale + direction * STEP) / STEP) * STEP;
        return clamp(stepped);
    }

    private static double clamp(double scale) {
        return Math.max(MIN_SCALE, Math.min(MAX_SCALE, scale));
    }
}

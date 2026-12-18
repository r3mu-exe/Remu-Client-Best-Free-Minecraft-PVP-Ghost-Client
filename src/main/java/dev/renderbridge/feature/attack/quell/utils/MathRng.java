package dev.renderbridge.feature.attack.quell.utils;

import java.util.Random;

/** Echo's random/delay helpers used by Classic Auto Anchor. */
public final class MathRng {
    public static final Random random = new Random(System.currentTimeMillis());
    private MathRng() { }
    public static int randomInt(int origin, int bound) { return random.nextInt(origin, bound); }
    public static double randomDouble(double origin, double bound) { return origin + (bound - origin) * random.nextDouble(); }
    public static double randomFloat(float origin, float bound) { return origin + (bound - origin) * random.nextFloat(); }
    public static float clamp(float value, float min, float max) { return Math.max(min, Math.min(max, value)); }
    public static int clamp(int value, int min, int max) { return Math.max(min, Math.min(max, value)); }
}

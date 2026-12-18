package dev.renderbridge.feature.visual.particles;

final class AuroraParticleColor {
    private AuroraParticleColor() {}
    static int multAlpha(int color, float multiplier) {
        int alpha = Math.max(0, Math.min(255, Math.round(((color >>> 24) & 255) * multiplier)));
        return (alpha << 24) | (color & 0x00FFFFFF);
    }
}

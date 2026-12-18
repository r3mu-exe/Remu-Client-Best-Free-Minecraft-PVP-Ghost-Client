package com.lambyvals.lumenflare;

/** Converts the player's eight-way facing into the glowstone position behind the anchor. */
public final class SafeFlareDirection {
    private static final GridOffset[] GLOWSTONE_OFFSETS = {
        new GridOffset(0, -1),
        new GridOffset(1, -1),
        new GridOffset(1, 0),
        new GridOffset(1, 1),
        new GridOffset(0, 1),
        new GridOffset(-1, 1),
        new GridOffset(-1, 0),
        new GridOffset(-1, -1)
    };

    private SafeFlareDirection() {
    }

    public static GridOffset glowstoneOffsetFromYaw(float yawDegrees) {
        int sector = Math.floorMod((int) Math.floor((yawDegrees + 22.5F) / 45.0F), GLOWSTONE_OFFSETS.length);
        return GLOWSTONE_OFFSETS[sector];
    }

    public record GridOffset(int x, int z) {
    }
}

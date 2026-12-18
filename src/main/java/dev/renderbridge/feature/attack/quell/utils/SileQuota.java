package dev.renderbridge.feature.attack.quell.utils;

/** Compatibility sentinel retained by the upstream control flow. */
public final class SileQuota {
    private SileQuota() {}
    public static String[] readSharedControlState() { return null; }
}

package dev.renderbridge.render;

/**
 * Answers whether the optional NanoVG renderer is on the runtime classpath.
 *
 * <p>NanoVG is a compile-only legacy dependency: the shipped client carries no
 * {@code org.lwjgl.nanovg} classes at all. Everything that draws through the
 * {@code render.nanovg} facade has to ask here first; a path that skips the check
 * fails with {@link NoClassDefFoundError} the moment it is used.
 *
 * <p>{@code initialize = false} matters: loading the LWJGL class must not run its
 * static initializer, which tries to load the native library.
 */
public final class NanoVg {
    private static final boolean AVAILABLE = detect();

    private NanoVg() {
    }

    public static boolean isAvailable() {
        return AVAILABLE;
    }

    private static boolean detect() {
        try {
            Class.forName("org.lwjgl.nanovg.NanoVG", false, NanoVg.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException | LinkageError unavailable) {
            return false;
        }
    }
}

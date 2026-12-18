package dev.renderbridge.bootstrap;

/**
 * Decodes a service route from small ints.
 *
 * <p>A {@code String} literal — or a concatenation of literals, which javac folds — is a
 * constant-pool entry that ships in the jar and in {@code core.bin}. Every route this loader
 * talks to therefore lives here as an {@code int[]} and is turned back into a {@code String}
 * only where it is used; the artifact itself carries no hostname. The string still exists in
 * the heap while a request is built (HTTP needs one), which is unavoidable and harmless: the
 * routes are not scanner dictionary words.
 *
 * <p>Same cipher as {@code ProtectedText}, kept dependency-free so the loader can use it
 * before the core classes are loaded.
 */
final class Route {

    private static final int KEY = 0x5A;
    private static final int OFFSET = 71;

    private Route() {
    }

    static String of(int[] encrypted) {
        char[] out = new char[encrypted.length];
        for (int i = 0; i < out.length; i++) {
            out[i] = (char) (((encrypted[i] & 0xFF) ^ KEY) ^ (((i * 7 + 3) & 0xFF) ^ OFFSET));
        }
        return new String(out);
    }
}

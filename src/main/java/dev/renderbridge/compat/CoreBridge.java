package dev.renderbridge.compat;

/**
 * The one loader → core contract.
 *
 * <p>Everything the loader needs from the injected core goes through this interface. The core
 * implements it in a single kept class ({@code z0/Bridge}); no other core class name survives
 * obfuscation. Parameters and results are {@link Object} on purpose: the loader must not name a
 * core type in its constant pool, and the core casts them to the real (renamed) classes.
 *
 * <p>The method names are prefixed because they are kept verbatim by the obfuscator: a short
 * generic name ({@code lock}, {@code save}) would also pin every unrelated class that happens to
 * declare the same name.
 */
public interface CoreBridge {
    void zxSave();

    Object zxRegistry();

    Object zxScreen();

    Object zxProfile();

    void zxLock(Object target);

    void zxDrift(Object packet, Object callback);

    void zxBoom(Object packet, Object callback);

    void zxGlassPre();

    void zxGlassPost();

    void zxView(Object matrices, Object stack, Object hand);

    boolean zxSwing(Object matrices, Object hand, float progress);

    boolean zxSwingOverrides();

    int zxSwingTicks();

    boolean zxSuppress();

    boolean zxInjecting();
}

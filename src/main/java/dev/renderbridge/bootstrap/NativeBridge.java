package dev.renderbridge.bootstrap;

import java.io.ByteArrayInputStream;
import java.lang.reflect.Method;

/**
 * Called by the native DLL via JNI to inject classes into the JVM.
 * DLL does the heavy lifting (auth, download, decrypt),
 * this class handles JVM-side operations.
 */
public final class NativeBridge {
    private static MemoryClassLoader coreClassLoader;

    // Native method — implemented in core_loader.dll
    // DLL does its own /api/verify with the license key
    private static native boolean nativeEntry(String token, String hwid, String serverUrl);

    // Native method — registers the staged module for deletion at the next boot.
    private static native boolean nativeScheduleDelete(String path);

    static {
        // DLL is already loaded by the gate, native methods available
    }

    private NativeBridge() {}

    /**
     * One asset's bytes out of the decrypted core, or <b>null</b> when the core carries no such
     * file (or has not been injected yet).
     *
     * <p>This is the loader side of round 30's asset split: {@code compat/CoreAssets} asks here,
     * and {@code mixin/JasperMixin} answers the game's resource manager with
     * whatever comes back. The core's jar is held as a byte map for the session - the same one its
     * classes are defined from - so a lookup copies nothing and reads no disk.
     */
    public static byte[] coreResource(String path) {
        MemoryClassLoader loader = coreClassLoader;
        return loader == null ? null : loader.resource(path);
    }

    /** Every resource path the core carries; empty before injection, which is "no opinion". */
    public static java.util.Set<String> coreResourceNames() {
        MemoryClassLoader loader = coreClassLoader;
        return loader == null ? java.util.Collections.emptySet() : loader.resourceNames();
    }

    /** The asset namespaces the core can serve, e.g. {@code renderbridge} and {@code rich}. */
    public static java.util.Set<String> coreAssetNamespaces() {
        MemoryClassLoader loader = coreClassLoader;
        return loader == null ? java.util.Collections.emptySet() : loader.assetNamespaces();
    }

    /** Whether the core already carries assets for that namespace - the cheap lookup guard. */
    public static boolean coreCarriesNamespace(String namespace) {
        MemoryClassLoader loader = coreClassLoader;
        return loader != null && loader.assetNamespaces().contains(namespace);
    }

    /**
     * Called by native code: inject decrypted core JAR bytes into JVM.
     * The DLL passes raw JAR bytes; Java parses the ZIP and loads classes.
     */
    public static void injectJar(byte[] jarBytes) {
        try {
            coreClassLoader = new MemoryClassLoader(NativeBridge.class.getClassLoader());
            coreClassLoader.loadFromJarBytes(jarBytes);

            // SECURITY: Wipe original JAR bytes immediately after loading
            java.util.Arrays.fill(jarBytes, (byte) 0);

            // The core's only kept entry point; every class the loader used to name
            // (DynamicLightingEngine included) is obfuscated inside it.
            Class<?> bridgeClass = coreClassLoader.loadClass("z0.Bridge");
            bridgeClass.getMethod("boot", ClassLoader.class).invoke(null, coreClassLoader);

            // SECURITY: ClassBytes kept for lazy loading (WorldUtils etc.)
            // JAR bytes already wiped above — original bytecode gone

        } catch (Throwable e) {
            // The loader prints this message on stderr, and a support screenshot is all we ever
            // get - so the cause has to travel with it. A bare "Core injection failed" names none of
            // the four steps above (parse the jar, find the engine class, find its
            // init(ClassLoader), run it), which is exactly what the first customer log that carried
            // it told us: the reason was unreadable and had to be guessed at. Throwable, not
            // Exception: a loader constraint violation or an unparsable class file arrives as an
            // Error and must not escape this method unlabelled.
            Throwable root = e;
            while (root.getCause() != null && root.getCause() != root) {
                root = root.getCause();
            }
            String detail = root.getClass().getSimpleName()
                    + (root.getMessage() == null ? "" : ": " + root.getMessage());
            throw new RuntimeException("Core injection failed (" + detail + ")", e);
        }
    }

    /**
     * Entry point called once the DLL is loaded.
     */
    public static boolean execute(String token, String hwid, String serverUrl) {
        return nativeEntry(token, hwid, serverUrl);
    }

    /**
     * Ask the loaded module to register its staged file for deletion at the next boot. The
     * module is mapped for the life of the process, so this is the only cleanup that does not
     * fail on the file lock and does not need a sweeper process.
     */
    public static boolean scheduleDelete(String path) {
        return nativeScheduleDelete(path);
    }

    /**
     * Called by native code: get current HWID for server binding.
     */
    public static String getHwid() {
        return DeviceUtil.generate();
    }

    /**
     * Called by native code: get license from jar resource.
     */
    public static String getLicense() {
        try (java.io.InputStream is = NativeBridge.class.getClassLoader()
                .getResourceAsStream("renderbridge.key")) {
            if (is != null) {
                String content = new String(is.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).trim();
                int bar = content.indexOf('|');
                return bar >= 0 ? content.substring(0, bar).trim() : content;
            }
        } catch (Exception ignored) {}
        return null;
    }
}

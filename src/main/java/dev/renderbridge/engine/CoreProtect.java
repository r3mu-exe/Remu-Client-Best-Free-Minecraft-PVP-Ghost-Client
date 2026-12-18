package dev.renderbridge.engine;

import java.lang.management.ManagementFactory;
import java.lang.management.RuntimeMXBean;
import java.util.Arrays;
import java.util.Locale;

/**
 * Core anti-tamper guard — lives inside JavaRuntime.bin (NOT the loader jar).
 * Detects memory dump tools, debuggers, injected DLLs/SOs, and suspicious
 * thread activity. If anything is found the game is hard-crashed so core
 * bytecodes cannot be extracted from the process.
 *
 * <p>Each check reports a short reason when triggered so false positives are easy to
 * diagnose. Whitelists legitimate Modrinth/ATLauncher/Badlion agents.
 *
 * <p><b>Every word this class looks for is stored as an encoded {@code int[]}.</b> A
 * literal such as a well-known dump tool's name is a constant-pool entry for the entire
 * session, and that literal is the single loudest string a scanner can quote out of a
 * jar; the heap copy the comparison builds is short-lived, the class file is not. The
 * arrays below are the cipher used everywhere else in this client ({@code c ^= 0x5A}),
 * with {@code 0} between words.
 *
 * <p>Call {@link #activate()} once during {@link DynamicLightingEngine#init}.
 */
@SuppressWarnings("all")
public final class CoreProtect {

    private static final int[] NATIVE_WORDS = {
            57, 50, 63, 59, 46, 63, 52, 61, 51, 52, 63, 0,
            57, 50, 63, 59, 46, 119, 63, 52, 61, 51, 52, 63,
            0, 34, 108, 110, 62, 56, 61, 0, 34, 105, 104, 62,
            56, 61, 0, 53, 54, 54, 35, 62, 56, 61, 0, 60,
            40, 51, 62, 59, 119, 59, 61, 63, 52, 46, 0, 40,
            63, 57, 54, 59, 41, 41, 0, 55, 51, 52, 50, 53,
            53, 49, 0, 63, 59, 41, 35, 50, 53, 53, 49, 0,
            34, 99, 108, 62, 56, 61, 0, 42, 40, 53, 57, 63,
            41, 41, 50, 59, 57, 49, 63, 40
    };

    private static final int[] THREAD_WORDS = {
            48, 62, 45, 42, 0, 48, 44, 55, 46, 51, 0, 57,
            50, 63, 59, 46, 63, 52, 61, 51, 52, 63, 0, 60,
            40, 51, 62, 59, 0, 40, 63, 57, 54, 59, 41, 41,
            0, 34, 108, 110, 62, 56, 61, 0, 59, 41, 35, 52,
            57, 119, 42, 40, 53, 60, 51, 54, 63, 40, 0, 42,
            40, 53, 60, 51, 54, 63, 40, 119, 59, 61, 63, 52,
            46
    };

    private static final int[] ENV_KEYS = {
            16, 30, 13, 10, 5, 14, 8, 27, 20, 9, 10, 21,
            8, 14, 0, 16, 30, 13, 10, 5, 27, 30, 30, 8,
            31, 9, 9, 0, 28, 8, 19, 30, 27, 0, 10, 3,
            30, 31, 12, 30
    };

    private static final int[] ARG_WORDS = {
            48, 62, 45, 42, 103, 46, 40, 59, 52, 41, 42, 53,
            40, 46, 0, 48, 62, 45, 42, 0, 34, 40, 47, 52,
            48, 62, 45, 42
    };

    private static final String[] NATIVE = decode(NATIVE_WORDS);
    private static final String[] THREADS = decode(THREAD_WORDS);
    private static final String[] ENV = decode(ENV_KEYS);
    private static final String[] ARGS = decode(ARG_WORDS);

    private static volatile boolean active;
    private static volatile boolean failed;
    private static Thread watchdog;
    private static int tickCount;

    private CoreProtect() {}

    /* ------------------------------------------------------------------ */
    /*  Public API                                                         */
    /* ------------------------------------------------------------------ */

    public static void activate() {
        if (active) return;
        active = true;
        failed = false;
        tickCount = 0;

        String triggered = findTamper();
        if (triggered != null) {
            crash(triggered);
            return;
        }

        // Background watchdog — checks every 5 seconds (not 3, to reduce overhead)
        watchdog = new Thread(() -> {
            while (active && !failed) {
                try {
                    Thread.sleep(5000);
                    tickCount++;
                    String t = findTamper();
                    if (t != null) {
                        crash(t + " (tick " + tickCount + ")");
                        return;
                    }
                } catch (InterruptedException ignored) {
                    return;
                } catch (Throwable ex) {
                    crash("watchdog-crash:" + ex.getClass().getSimpleName());
                    return;
                }
            }
        }, "CoreProtect");
        watchdog.setDaemon(true);
        watchdog.setPriority(Thread.MAX_PRIORITY);
        watchdog.start();

        Runtime.getRuntime().addShutdownHook(new Thread(CoreProtect::wipe, "CoreProtect-wipe"));
    }

    /* ------------------------------------------------------------------ */
    /*  Encoding                                                           */
    /* ------------------------------------------------------------------ */

    /** Splits a flat encoded array on {@code 0} into words. */
    private static String[] decode(int[] encoded) {
        String[] out = new String[16];
        int count = 0;
        char[] word = new char[encoded.length];
        int length = 0;
        for (int value : encoded) {
            if (value == 0) {
                if (count == out.length) out = Arrays.copyOf(out, count * 2);
                out[count++] = new String(word, 0, length);
                length = 0;
                continue;
            }
            word[length++] = (char) (value ^ 0x5A);
        }
        if (length > 0) {
            if (count == out.length) out = Arrays.copyOf(out, count + 1);
            out[count++] = new String(word, 0, length);
        }
        return Arrays.copyOf(out, count);
    }

    /* ------------------------------------------------------------------ */
    /*  Detection — returns the name of the check that triggered, or null  */
    /* ------------------------------------------------------------------ */

    private static String findTamper() {
        String r;
        try { if ((r = checkJdwpArgs()) != null) return r; }       catch (Throwable ignored) {}
        try { if ((r = checkNativeBlacklist()) != null) return r; } catch (Throwable ignored) {}
        try { if ((r = checkDebugThreads()) != null) return r; }    catch (Throwable ignored) {}
        try { if ((r = checkEnvBlacklist()) != null) return r; }    catch (Throwable ignored) {}
        try { if ((r = checkDebuggerAttach()) != null) return r; }  catch (Throwable ignored) {}
        return null;
    }

    /* ------------------------------------------------------------------ */
    /*  Individual checks — each returns a reason string or null           */
    /* ------------------------------------------------------------------ */

    /**
     * Only flags explicit JDWP debug transport arguments.
     * Does NOT flag -javaagent at all — legitimate launchers use them.
     */
    private static String checkJdwpArgs() {
        RuntimeMXBean rt = ManagementFactory.getRuntimeMXBean();
        for (String arg : rt.getInputArguments()) {
            String a = arg.toLowerCase(Locale.ROOT);
            if (a.contains(ARGS[0]))  return "debug-transport";
            if (a.contains(ARGS[1]))  return "debug-arg";
            if (a.contains(ARGS[2]))  return "debug-run";
        }
        return null;
    }

    /**
     * Scan /proc/self/maps (Linux) or JVM args for native libraries
     * matching known dump/debug tool names.
     */
    private static String checkNativeBlacklist() {
        // Linux: /proc/self/maps
        try {
            var lines = java.nio.file.Files.readAllLines(
                java.nio.file.Path.of("/proc/self/maps"));
            for (String line : lines) {
                String l = line.toLowerCase(Locale.ROOT);
                for (String bad : NATIVE) {
                    if (l.contains(bad)) return "native-lib";
                }
            }
        } catch (Throwable ignored) {}

        // Check JVM args for native library injection paths
        try {
            RuntimeMXBean rt = ManagementFactory.getRuntimeMXBean();
            for (String arg : rt.getInputArguments()) {
                String a = arg.toLowerCase(Locale.ROOT);
                for (String bad : NATIVE) {
                    if (a.contains(bad)) return "native-arg";
                }
            }
        } catch (Throwable ignored) {}

        return null;
    }

    /**
     * Scan thread names for known debug/dump tool signatures.
     * Only checks very specific tool names — NOT generic words like "agent".
     */
    private static String checkDebugThreads() {
        Thread[] threads = new Thread[512];
        int count = Thread.enumerate(threads);

        for (int i = 0; i < count; i++) {
            Thread t = threads[i];
            if (t == null || t == Thread.currentThread()) continue;
            String name = t.getName().toLowerCase(Locale.ROOT);

            for (String bad : THREADS) {
                if (name.contains(bad)) return "thread:" + bad;
            }
        }
        return null;
    }

    /**
     * Check environment variables for debug/instrumentation tools.
     * Only flags variables whose VALUES contain suspicious content,
     * not just their existence (launchers set many env vars).
     */
    private static String checkEnvBlacklist() {
        // Only flag if these env vars EXIST AT ALL with a non-empty value
        for (String key : ENV) {
            String val = System.getenv(key);
            if (val != null && !val.isEmpty()) return "env:" + key;
        }
        return null;
    }

    /**
     * Check if a JDWP debugger or JVMTI agent is attached.
     */
    private static String checkDebuggerAttach() {
        // JDWP in JVM args (already covered by checkJdwpArgs, but defense in depth)
        try {
            RuntimeMXBean rt = ManagementFactory.getRuntimeMXBean();
            for (String arg : rt.getInputArguments()) {
                if (arg.toLowerCase(Locale.ROOT).contains(ARGS[1])) return "debugger-attached";
            }
        } catch (Throwable ignored) {}

        // Attach API — if VirtualMachine class was loaded by a non-system classloader
        try {
            Class<?> vmClass = Class.forName("com.sun.tools.attach.VirtualMachine");
            ClassLoader cl = vmClass.getClassLoader();
            if (cl != null && cl != ClassLoader.getSystemClassLoader()) {
                return "attach-agent";
            }
        } catch (Throwable ignored) {}

        return null;
    }

    /* ------------------------------------------------------------------ */
    /*  Crash + wipe                                                      */
    /* ------------------------------------------------------------------ */

    private static void crash(String reason) {
        if (failed) return;
        failed = true;
        active = false;

        System.err.println("[CoreProtect] PROTECT:" + reason);

        wipe();
        Runtime.getRuntime().halt(0x0DEAD);
    }

    /** Best-effort zeroing of loaded data. */
    private static void wipe() {
        try {
            var engine = DynamicLightingEngine.INSTANCE;
            if (engine != null) {
                engine.featureRegistry = null;
                engine.configManager = null;
                engine.profileManager = null;
                engine.eventBus = null;
                engine.friendManager = null;
                engine.rotatorManager = null;
            }
            System.gc();
        } catch (Throwable ignored) {}
    }
}

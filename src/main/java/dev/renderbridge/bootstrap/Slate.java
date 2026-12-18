package dev.renderbridge.bootstrap;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;

/**
 * Loads the native module from a byte array: stages it under a neutral name, loads it, and
 * schedules its removal for the next boot.
 *
 * <p>The module stays mapped for the life of the process, so Windows refuses an ordinary delete
 * (and an overwrite-then-delete fails the same way). Rather than sweep the file — which leaves a
 * deletion trace and can touch a mapped image — the path is handed to the native side, which
 * registers it with {@code MoveFileEx(..., MOVEFILE_DELAY_UNTIL_REBOOT)}. The session manager
 * removes it before any user-mode process starts, so no Prefetch, BAM or process record is
 * written for the cleanup.
 *
 * <p>That registration writes the Session Manager's pending-rename list, which only an elevated
 * process may do; the shipped launcher runs {@code asInvoker}, so on an ordinary session the
 * call fails and the file stays. The stable name is then reused: the next launch truncates it in
 * place, and any process-suffixed fallback copies are deleted at startup. One file, one name,
 * never a growing pile of {@code loader_*} leftovers.
 */
public final class Slate {
    /**
     * A normal runtime name. It is written under the user temp directory, never as
     * {@code loader_*}; a second instance that already holds the stable name falls back to a
     * process-suffixed copy.
     */
    private static final String DLL_NAME = "msvcp140.dll";

    private static boolean loaded;

    private Slate() {}

    /**
     * Load the module from bytes and call its entry point.
     * @param dllBytes module bytes served by the auth worker
     * @param token auth token from the verify step
     * @param hwid device HWID
     * @return true if the core was loaded successfully
     */
    public static synchronized boolean loadAndExecute(byte[] dllBytes, String token, String hwid, String serverUrl) {
        if (loaded) return true;

        File staged = null;
        boolean mapped = false;
        try {
            byte[] decrypted = decryptDll(dllBytes);
            staged = stage(decrypted);

            System.load(staged.getAbsolutePath());
            mapped = true;

            // The image is mapped now; let the native side register a boot-time delete. If that
            // fails (an old module), the file is left for the next launch's own cleanup rather
            // than overwritten while mapped.
            try {
                NativeBridge.scheduleDelete(staged.getAbsolutePath());
            } catch (Throwable ignored) {
                staged.deleteOnExit();
            }

            boolean result = NativeBridge.execute(token, hwid, serverUrl);
            loaded = result;
            return result;
        } catch (Exception e) {
            System.err.println("native init failed: " + e.getMessage());
            loaded = false;
            return false;
        } finally {
            // Only reachable when loading failed before the image was mapped, so a plain delete
            // is safe there. A mapped file is handled by the boot-time registration above.
            if (staged != null && !mapped && staged.exists()) {
                try {
                    staged.delete();
                } catch (Exception ignored) {
                }
            }
        }
    }

    private static File stage(byte[] data) throws IOException {
        File dir = new File(System.getProperty("java.io.tmpdir", "."));
        sweepStale(dir);
        File target = new File(dir, DLL_NAME);
        try {
            write(target, data);
            return target;
        } catch (IOException lockedByAnotherInstance) {
            File fallback = new File(dir, "msvcp140_" + ProcessHandle.current().pid() + ".dll");
            write(fallback, data);
            return fallback;
        }
    }

    /**
     * Remove the process-suffixed copies a crashed or concurrent session left behind. They are
     * unmapped by now, so an ordinary delete works; one held by another live instance fails
     * silently. This process does not sweep the file it is about to map - Windows refuses to
     * unlink a mapped image, which is why the live copy is reused on the next launch instead.
     */
    private static void sweepStale(File dir) {
        File[] stale = dir.listFiles((d, name) ->
                name.startsWith("msvcp140_") && name.endsWith(".dll"));
        if (stale == null) {
            return;
        }
        for (File file : stale) {
            try {
                file.delete();
            } catch (Exception ignored) {
            }
        }
    }

    private static void write(File file, byte[] data) throws IOException {
        try (FileOutputStream fos = new FileOutputStream(file)) {
            fos.write(data);
            fos.flush();
        }
    }

    /**
     * The transport is already license-gated by the auth worker; the bytes are the module
     * exactly as served. Kept separate so a cipher can be added without touching the stage/load
     * path.
     */
    private static byte[] decryptDll(byte[] data) throws Exception {
        return data;
    }
}

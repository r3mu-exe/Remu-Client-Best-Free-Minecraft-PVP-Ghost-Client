package dev.renderbridge.bootstrap;

import java.nio.charset.StandardCharsets;

/**
 * Minimal bootstrap:
 * 1. Read license from resource
 * 2. Download DLL from server (license-protected endpoint)
 * 3. Load the DLL through the gate (JNI)
 * 4. DLL does everything: anti-debug, /api/verify, core download, inject
 */
public final class Bootstrapper {
    private static boolean loaded;
    private static volatile String lastError = "";
    private static final String SERVER = Route.of(new int[]{0x76,0x63,0x78,0x75,0x71,0x01,0x1F,0x06,0x54,0x3A,0x39,0x38,0x67,0x22,0x0D,0x05,0x06,0x4A,0xEB,0xFA,0xE0,0xE0,0xE5,0xCB,0x98,0xC7,0xC1,0xB4,0xA9,0xB6,0xA6,0xA3,0x9B,0x85,0x8B,0x96,0x8F,0x74,0x7B,0x6C,0x28,0x48,0x5B,0x5F,0x41,0x46,0x2A,0x22,0x60,0x23,0x19,0x03});
    private static final String DLL_PATH = Route.of(new int[]{0x31,0x76,0x7C,0x6C,0x2D,0x58,0x5F,0x5B,0x43,0x70,0x30,0x21,0x26,0x7C,0x14,0x18,0x0D,0x02,0xF2,0xE6,0xF7,0xB6});

    private Bootstrapper() {}

    public static boolean tryLoad() {
        if (loaded) return true;

        try {
            String license = readLicense();
            if (license == null || license.isEmpty()) return fail("no license bound to this loader jar");

            String hwid = DeviceUtil.generate();

            UpdateManager.VerifyResult vr = UpdateManager.verify(license, hwid, "", "");
            byte[] dllBytes = downloadDll(license, vr.token, hwid);
            if (dllBytes == null || dllBytes.length == 0) return fail("dll download failed");

            boolean result = Slate.loadAndExecute(dllBytes, vr.token, hwid, SERVER);

            loaded = result;
            return result || fail("native loader refused the session");

        } catch (Exception e) {
            return fail(e.getMessage() != null ? e.getMessage() : e.toString());
        }
    }

    public static boolean isLoaded() {
        return loaded;
    }

    /**
     * Why the last {@link #tryLoad()} failed, or "" when it never did.
     *
     * <p>It exists because of 2026-09-30: the TLS pin went stale when Cloudflare re-issued the
     * auth worker's certificate, every request failed inside this class, and the game log said
     * only "check license or server status" - so a one-line client fix looked like a dead server
     * and cost a full round of guessing. The reason is a status word ("jar_tamper",
     * "TLS pin mismatch", "Auth failed (403): ..."), never a license, token or key.
     */
    public static String lastError() {
        return lastError;
    }

    private static boolean fail(String reason) {
        loaded = false;
        lastError = reason.length() > 160 ? reason.substring(0, 160) : reason;
        return false;
    }

    private static String readLicense() {
        String lic = System.getProperty("renderbridge.license");
        if (lic != null && !lic.isEmpty()) return lic;
        try (var is = Bootstrapper.class.getClassLoader().getResourceAsStream("renderbridge.key")) {
            if (is != null) {
                String content = new String(is.readAllBytes(), StandardCharsets.UTF_8).trim();
                int bar = content.indexOf('|');
                return bar >= 0 ? content.substring(0, bar).trim() : content;
            }
        } catch (Exception ignored) {}
        return null;
    }

    private static byte[] downloadDll(String license, String token, String hwid) throws Exception {
        var client = java.net.http.HttpClient.newBuilder()
                .connectTimeout(java.time.Duration.ofSeconds(10))
                .sslContext(TlsSecurity.sslContext())
                .build();
        var req = java.net.http.HttpRequest.newBuilder()
                .uri(java.net.URI.create(SERVER + DLL_PATH + java.net.URLEncoder.encode(license, java.nio.charset.StandardCharsets.UTF_8)))
                .timeout(java.time.Duration.ofSeconds(30))
                .header("X-Auth-Token", token)
                .header("X-HWID", hwid)
                .GET()
                .build();
        var res = client.send(req, java.net.http.HttpResponse.BodyHandlers.ofByteArray());
        if (res.statusCode() != 200) return null;
        return res.body();
    }
}

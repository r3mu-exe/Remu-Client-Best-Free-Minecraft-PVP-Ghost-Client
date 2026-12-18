package dev.renderbridge.bootstrap;

import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Method;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/**
 * Standalone test for the DLL auth flow.
 * Tests against a local mock server (mock_server.py on port 8888).
 *
 * Usage:
 *   1. Start mock server: python native-loader/test/mock_server.py
 *   2. Run this: gradlew.bat runTest
 *   OR
 *   2. java -cp build/classes/java/main dev.renderbridge.bootstrap.LocalTest
 */
public class LocalTest {
    private static final String MOCK_SERVER = "http://127.0.0.1:8888";

    public static void main(String[] args) throws Exception {
        System.out.println("========================================");
        System.out.println("  DLL Auth Flow - Local Test");
        System.out.println("========================================");
        System.out.println();

        // Step 1: Verify
        System.out.println("[Test 1] Calling /api/verify...");
        String token = verify();
        if (token == null) {
            System.out.println("  FAILED: No token returned");
            return;
        }
        System.out.println("  OK: token=" + token);

        // Step 2: Download DLL
        System.out.println();
        System.out.println("[Test 2] Downloading DLL from /api/core/dll...");
        byte[] dllBytes = downloadDll(token);
        if (dllBytes == null || dllBytes.length == 0) {
            System.out.println("  FAILED: No DLL bytes");
            return;
        }
        System.out.println("  OK: received " + dllBytes.length + " bytes (XOR-encrypted)");

        // Step 3: XOR decrypt DLL
        System.out.println();
        System.out.println("[Test 3] Decrypting DLL (XOR)...");
        byte[] decrypted = xorDecrypt(dllBytes, "remu-native-2024");
        System.out.println("  OK: decrypted " + decrypted.length + " bytes");

        // Write to temp and load
        System.out.println();
        System.out.println("[Test 4] Loading DLL via System.load()...");
        // Neutral name: never a `loader_*` file in the temp directory, even for the dev driver.
        // The image is mapped, so an ordinary delete fails; the loaded module registers the
        // boot-time delete (with deleteOnExit as the fallback for an older module).
        File tempDll = File.createTempFile("msvcp140_local_", ".dll");
        try (FileOutputStream fos = new FileOutputStream(tempDll)) {
            fos.write(decrypted);
        }

        try {
            System.load(tempDll.getAbsolutePath());
            System.out.println("  OK: DLL loaded successfully!");
        } catch (UnsatisfiedLinkError e) {
            System.out.println("  FAILED: " + e.getMessage());
            tempDll.delete();
            return;
        }
        try {
            NativeBridge.scheduleDelete(tempDll.getAbsolutePath());
        } catch (Throwable ignored) {
            tempDll.deleteOnExit();
        }

        // Step 5: Call nativeEntry via reflection
        System.out.println();
        System.out.println("[Test 5] Calling nativeEntry(token, hwid, serverUrl)...");
        try {
            Class<?> bridgeClass = Class.forName("dev.renderbridge.bootstrap.NativeBridge");
            Method executeMethod = bridgeClass.getMethod("execute", String.class, String.class, String.class);
            executeMethod.setAccessible(true);

            String hwid = DeviceUtil.generate();
            System.out.println("  HWID: " + hwid.substring(0, 8) + "...");
            System.out.println("  Server: " + MOCK_SERVER);

            Object result = executeMethod.invoke(null, token, hwid, MOCK_SERVER);
            boolean success = (Boolean) result;

            System.out.println();
            if (success) {
                System.out.println("  ✅ SUCCESS: DLL auth flow completed!");
                System.out.println("  ✅ Anti-debug: passed (no debugger)");
                System.out.println("  ✅ Core download: passed");
                System.out.println("  ✅ Class injection: passed");
            } else {
                System.out.println("  ❌ FAILED: DLL returned false");
            }
        } catch (Exception e) {
            System.out.println("  FAILED: " + e.getMessage());
            e.printStackTrace();
        }

        System.out.println();
        System.out.println("========================================");
        System.out.println("  Test Complete");
        System.out.println("========================================");
    }

    private static String verify() throws Exception {
        var client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();

        String body = "{\"license\":\"TEST-LICENSE-1234\",\"hwid\":\"test-hwid-1234\",\"username\":\"TestUser\",\"pc_name\":\"TestPC\",\"client_version\":\"v1.2.1\"}";

        var req = HttpRequest.newBuilder()
                .uri(URI.create(MOCK_SERVER + "/api/verify"))
                .timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                .build();

        var res = client.send(req, HttpResponse.BodyHandlers.ofString());
        if (res.statusCode() != 200) {
            System.out.println("  HTTP " + res.statusCode() + ": " + res.body());
            return null;
        }

        return extractToken(res.body());
    }

    private static byte[] downloadDll(String token) throws Exception {
        var client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();

        var req = HttpRequest.newBuilder()
                .uri(URI.create(MOCK_SERVER + "/api/core/dll"))
                .timeout(Duration.ofSeconds(30))
                .header("X-Auth-Token", token)
                .GET()
                .build();

        var res = client.send(req, HttpResponse.BodyHandlers.ofByteArray());
        if (res.statusCode() != 200) {
            System.out.println("  HTTP " + res.statusCode());
            return null;
        }
        return res.body();
    }

    private static byte[] xorDecrypt(byte[] data, String keyStr) {
        byte[] key = keyStr.getBytes(StandardCharsets.UTF_8);
        byte[] out = new byte[data.length];
        for (int i = 0; i < data.length; i++) {
            out[i] = (byte) (data[i] ^ key[i % key.length]);
        }
        return out;
    }

    private static String extractToken(String json) {
        int idx = json.indexOf("\"token\"");
        if (idx == -1) return null;
        int start = json.indexOf(':', idx) + 1;
        while (start < json.length() && json.charAt(start) == ' ') start++;
        if (start >= json.length()) return null;
        if (json.charAt(start) == '\"') {
            start++;
            int end = json.indexOf('\"', start);
            return end > start ? json.substring(start, end) : null;
        }
        return null;
    }
}

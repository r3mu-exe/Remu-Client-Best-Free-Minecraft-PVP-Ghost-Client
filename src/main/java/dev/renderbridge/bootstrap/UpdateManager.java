package dev.renderbridge.bootstrap;

import dev.renderbridge.bootstrap.ModConstants;
import java.io.File;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;

public final class UpdateManager {
    private static final String SERVER_URL = Route.of(new int[]{0x76,0x63,0x78,0x75,0x71,0x01,0x1F,0x06,0x54,0x3A,0x39,0x38,0x67,0x22,0x0D,0x05,0x06,0x4A,0xEB,0xFA,0xE0,0xE0,0xE5,0xCB,0x98,0xC7,0xC1,0xB4,0xA9,0xB6,0xA6,0xA3,0x9B,0x85,0x8B,0x96,0x8F,0x74,0x7B,0x6C,0x28,0x48,0x5B,0x5F,0x41,0x46,0x2A,0x22,0x60,0x23,0x19,0x03});
    private static final String VERIFY_PATH = Route.of(new int[]{0x31,0x76,0x7C,0x6C,0x2D,0x4D,0x55,0x5B,0x4F,0x39,0x2D});
    private static final String CORE_PATH = Route.of(new int[]{0x31,0x76,0x7C,0x6C,0x2D,0x58,0x5F,0x5B,0x43});
    private static final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .sslContext(TlsSecurity.sslContext())
            .build();

    private UpdateManager() {}

    public static VerifyResult verify(String license, String hwid, String username, String pcName) throws Exception {
        File ownJar = JarHasher.locateOwnJar();
        String jarHash = null;
        if (ownJar != null) {
            try {
                jarHash = JarHasher.computeJarHash(ownJar);
            } catch (Exception ignored) {
                jarHash = null;
            }
        }

        String nonce = null;
        List<String> entries = null;

        for (int attempt = 0; attempt < 3; attempt++) {
            StringBuilder body = new StringBuilder(512);
            body.append('{')
                    .append("\"license\":\"").append(jsonStr(license)).append("\",")
                    .append("\"hwid\":\"").append(jsonStr(hwid)).append("\",")
                    .append("\"username\":\"").append(jsonStr(username)).append("\",")
                    .append("\"pc_name\":\"").append(jsonStr(pcName)).append("\",")
                    .append("\"client_version\":\"").append(jsonStr(ModConstants.VERSION)).append("\"");
            if (jarHash != null) {
                body.append(",\"jar_hash\":\"").append(jarHash).append("\"");
            }
            if (nonce != null && entries != null && ownJar != null) {
                body.append(",\"nonce\":\"").append(jsonStr(nonce)).append("\"");
                Map<String, String> hashes = JarHasher.computeEntryHashes(ownJar, entries);
                body.append(",\"entry_hashes\":{");
                boolean first = true;
                for (String n : entries) {
                    if (!first) body.append(',');
                    first = false;
                    String h = hashes.get(n);
                    body.append('"').append(jsonStr(n)).append("\":\"").append(h != null ? h : "").append('"');
                }
                body.append('}');
            }
            body.append('}');

            var req = HttpRequest.newBuilder()
                    .uri(URI.create(SERVER_URL + VERIFY_PATH))
                    .timeout(Duration.ofSeconds(15))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8))
                    .build();

            var res = client.send(req, HttpResponse.BodyHandlers.ofString());
            String resp = res.body();

            if (res.statusCode() != 200) {
                String err = extractError(resp);
                throw new RuntimeException("Request failed (" + res.statusCode() + "): " + err);
            }

            if ("challenge".equals(extractValue(resp, "status"))) {
                nonce = extractValue(resp, "nonce");
                entries = extractStringArray(resp, "entries");
                if (nonce == null || entries == null || entries.isEmpty()) {
                    throw new RuntimeException("Bad integrity challenge from server");
                }
                continue;
            }

            String token = extractValue(resp, "token");
            String expiresAt = extractValue(resp, "expiresAt");
            String signature = extractValue(resp, "signature");
            if (token == null) throw new RuntimeException("No token in response");
            if (signature == null) throw new RuntimeException("No signature in response");

            byte[] signed = (token + "|" + expiresAt).getBytes(StandardCharsets.UTF_8);
            if (!SignatureVerifier.verify(signed, signature)) {
                throw new RuntimeException("Response signature invalid");
            }

            return new VerifyResult(token, expiresAt);
        }

        throw new RuntimeException("Failed to complete integrity challenge");
    }

    public static CoreResult downloadCore(String token) throws Exception {
        var req = HttpRequest.newBuilder()
                .uri(URI.create(SERVER_URL + CORE_PATH))
                .timeout(Duration.ofSeconds(30))
                .header("X-Auth-Token", token)
                .GET()
                .build();

        var res = client.send(req, HttpResponse.BodyHandlers.ofByteArray());

        if (res.statusCode() != 200) {
            String err = new String(res.body(), StandardCharsets.UTF_8);
            throw new RuntimeException("Core download failed (" + res.statusCode() + "): " + extractError(err));
        }

        String signature = res.headers().firstValue("X-Core-Signature").orElse(null);
        return new CoreResult(res.body(), signature);
    }

    public static class VerifyResult {
        public final String token;
        public final String expiresAt;
        public VerifyResult(String token, String expiresAt) {
            this.token = token;
            this.expiresAt = expiresAt;
        }
    }

    public static class CoreResult {
        public final byte[] data;
        public final String signature;
        public CoreResult(byte[] data, String signature) {
            this.data = data;
            this.signature = signature;
        }
    }

    private static String jsonStr(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static List<String> extractStringArray(String json, String key) {
        int idx = json.indexOf("\"" + key + "\"");
        if (idx == -1) return null;
        int start = json.indexOf('[', idx);
        if (start == -1) return null;
        int end = json.indexOf(']', start);
        if (end == -1) return null;
        String inner = json.substring(start + 1, end);
        List<String> out = new java.util.ArrayList<>();
        int i = 0;
        while (i < inner.length()) {
            while (i < inner.length() && (inner.charAt(i) == ' ' || inner.charAt(i) == ',')) i++;
            if (i >= inner.length()) break;
            if (inner.charAt(i) == '"') {
                int s = i + 1;
                int e = inner.indexOf('"', s);
                if (e == -1) break;
                out.add(inner.substring(s, e));
                i = e + 1;
            } else {
                break;
            }
        }
        return out;
    }

    private static String extractError(String json) {
        int idx = json.indexOf("\"error\"");
        if (idx == -1) return json;
        int start = json.indexOf(':', idx) + 1;
        int end = json.indexOf('"', start + 2);
        if (start == -1 || end == -1) return json;
        return json.substring(start + 1, end);
    }

    private static String extractValue(String json, String key) {
        int idx = json.indexOf("\"" + key + "\"");
        if (idx == -1) return null;
        int start = json.indexOf(':', idx) + 1;
        int end;
        while (json.charAt(start) == ' ') start++;
        if (json.charAt(start) == '"') {
            start++;
            end = json.indexOf('"', start);
        } else {
            end = json.indexOf(',', start);
            if (end == -1) end = json.indexOf('}', start);
        }
        if (end == -1) return null;
        return json.substring(start, end);
    }
}

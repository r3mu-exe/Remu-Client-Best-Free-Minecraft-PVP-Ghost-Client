package dev.renderbridge.util;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;


/**
 * Cloud config share: uploads a base64 config to the store worker and gets a short
 * share code, or fetches a shared config by code. Uses default TLS trust (the auth
 * worker's TLS pin does not apply to the store worker domain).
 */
public final class ConfigCloud {
    private static final String BASE = ProtectedText.plain(ProtectedText.fromInts(new int[]{0x76,0x63,0x78,0x75,0x71,0x01,0x1F,0x06,0x54,0x3A,0x39,0x38,0x67,0x30,0x0C,0x1E,0x1C,0x02,0xB1,0xE2,0xFD,0xF9,0xEB,0xDC,0xC4,0x81,0xCC,0xB8,0xB3,0xA0,0xAD,0xAF,0x9C,0x92,0x9E,0x82,0x91,0x76,0x7F,0x62,0x63,0x11,0x43,0x42,0x58,0x48,0x3D,0x23,0x3D,0x69,0x18,0x10,0x04}));
    private static final String SHARE_PATH = ProtectedText.plain(ProtectedText.fromInts(new int[]{0x31,0x76,0x7C,0x6C,0x2D,0x58,0x5F,0x47,0x40,0x36,0x33,0x62,0x39,0x2B,0x19,0x03,0x0B}));
    private static final String FETCH_PATH = ProtectedText.plain(ProtectedText.fromInts(new int[]{0x31,0x76,0x7C,0x6C,0x2D,0x58,0x5F,0x47,0x40,0x36,0x33,0x62}));
    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    private ConfigCloud() {
    }

    /** Uploads the base64 config, returns the 8-char share code. */
    public static String share(String configBase64) throws Exception {
        JsonObject body = new JsonObject();
        body.addProperty("config", configBase64);
        var req = HttpRequest.newBuilder()
                .uri(URI.create(BASE + SHARE_PATH))
                .timeout(Duration.ofSeconds(15))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8))
                .build();
        var res = CLIENT.send(req, HttpResponse.BodyHandlers.ofString());
        if (res.statusCode() != 200) throw new RuntimeException(extractError(res.body()));
        return JsonParser.parseString(res.body()).getAsJsonObject().get("code").getAsString();
    }

    /** Fetches the base64 config for a share code. */
    public static String fetch(String code) throws Exception {
        var req = HttpRequest.newBuilder()
                .uri(URI.create(BASE + FETCH_PATH + code.trim().toUpperCase()))
                .timeout(Duration.ofSeconds(15))
                .GET()
                .build();
        var res = CLIENT.send(req, HttpResponse.BodyHandlers.ofString());
        if (res.statusCode() != 200) throw new RuntimeException(extractError(res.body()));
        return JsonParser.parseString(res.body()).getAsJsonObject().get("config").getAsString();
    }

    private static String extractError(String body) {
        try {
            JsonObject o = JsonParser.parseString(body).getAsJsonObject();
            if (o.has("error")) return o.get("error").getAsString();
        } catch (Exception ignored) {
        }
        return body;
    }
}

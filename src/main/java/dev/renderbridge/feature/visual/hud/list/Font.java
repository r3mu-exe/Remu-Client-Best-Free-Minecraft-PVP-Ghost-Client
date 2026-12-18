package dev.renderbridge.feature.visual.hud.list;

import com.google.gson.Gson;
import com.google.gson.annotations.SerializedName;
import net.minecraft.util.Identifier;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

public final class Font {
    private static final String ASSET_ROOT = "/assets/renderbridge/";

    private final Identifier texture;
    private final int fallbackCodepoint;
    private final Atlas atlas;
    private final Map<Integer, Glyph> glyphs = new HashMap<>();
    private final Map<Long, Float> kerning = new HashMap<>();

    /*
     * These DTOs deliberately are ordinary classes rather than records. Grunteon renames fields
     * and record components independently; Gson's record adapter then cannot match an obfuscated
     * field to its canonical-constructor argument, even when @SerializedName preserves the JSON
     * name. Ordinary DTOs are populated by field and remain safe under field renaming.
     */
    public static final class Bounds {
        @SerializedName("left") private float left;
        @SerializedName("top") private float top;
        @SerializedName("right") private float right;
        @SerializedName("bottom") private float bottom;

        private Bounds() {}

        private Bounds(float left, float top, float right, float bottom) {
            this.left = left;
            this.top = top;
            this.right = right;
            this.bottom = bottom;
        }

        public float left() { return left; }
        public float top() { return top; }
        public float right() { return right; }
        public float bottom() { return bottom; }
    }

    public static final class Glyph {
        @SerializedName("unicode") private int unicode;
        @SerializedName("advance") private float advance;
        @SerializedName("planeBounds") private Bounds planeBounds;
        @SerializedName("atlasBounds") private Bounds atlasBounds;

        private Glyph() {}

        public int unicode() { return unicode; }
        public float advance() { return advance; }
        public Bounds planeBounds() { return planeBounds; }
        public Bounds atlasBounds() { return atlasBounds; }
    }

    private static final class Atlas {
        @SerializedName("type") private String type;
        @SerializedName("distanceRange") private float distanceRange;
        @SerializedName("width") private int width;
        @SerializedName("height") private int height;
        @SerializedName("yOrigin") private String yOrigin;

        private Atlas() {}
    }

    private static final class KerningPair {
        @SerializedName("unicode1") private int unicode1;
        @SerializedName("unicode2") private int unicode2;
        @SerializedName("advance") private float advance;

        private KerningPair() {}
    }

    private static final class Metrics {
        @SerializedName("atlas") private Atlas atlas;
        @SerializedName("glyphs") private Glyph[] glyphs;
        @SerializedName("kerning") private KerningPair[] kerning;

        private Metrics() {}
    }

    private Font(Metrics metrics, Identifier texture, int fallbackCodepoint) {
        this.texture = texture;
        this.fallbackCodepoint = fallbackCodepoint;
        this.atlas = metrics.atlas;
        if (!"msdf".equals(atlas.type) || !"top".equals(atlas.yOrigin)) {
            throw new IllegalStateException("Expected a top-origin MSDF font atlas for " + texture);
        }
        for (Glyph glyph : metrics.glyphs) glyphs.put(glyph.unicode, glyph);
        if (!glyphs.containsKey(fallbackCodepoint)) {
            throw new IllegalStateException("Missing fallback glyph in " + texture);
        }
        if (metrics.kerning != null) {
            for (KerningPair pair : metrics.kerning) {
                kerning.put(pairKey(pair.unicode1, pair.unicode2), pair.advance);
            }
        }
    }

    public static Font load(String name, int fallbackCodepoint) {
        String path = ASSET_ROOT + name + ".json";
        Identifier texture = Identifier.of("renderbridge", name + ".png");
        try (var stream = Font.class.getResourceAsStream(path)) {
            if (stream == null) throw new IllegalStateException("Missing font metrics: " + path);
            try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                return new Font(new Gson().fromJson(reader, Metrics.class), texture, fallbackCodepoint);
            }
        } catch (Exception exception) {
            throw new IllegalStateException("Cannot load font metrics: " + path, exception);
        }
    }

    public Identifier texture() {
        return texture;
    }

    public float distanceRange() {
        return atlas.distanceRange;
    }

    public Glyph glyph(int codepoint) {
        return glyphs.getOrDefault(codepoint, glyphs.get(fallbackCodepoint));
    }

    public float kerning(int previous, int current) {
        return kerning.getOrDefault(pairKey(previous, current), 0f);
    }

    public Bounds uv(Glyph glyph) {
        Bounds area = glyph.atlasBounds();
        return new Bounds(area.left() / atlas.width, area.top() / atlas.height,
                area.right() / atlas.width, area.bottom() / atlas.height);
    }

    private static long pairKey(int first, int second) {
        return ((long) first << 32) | (second & 0xffffffffL);
    }
}

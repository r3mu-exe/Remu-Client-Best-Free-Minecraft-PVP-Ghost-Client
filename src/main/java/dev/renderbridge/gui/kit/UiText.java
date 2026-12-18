package dev.renderbridge.gui.kit;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import dev.renderbridge.render.nanovg.Drawing;
import dev.renderbridge.render.nanovg.FontManager;
import dev.renderbridge.render.nanovg.Renderer;
import dev.renderbridge.render.nanovg.TextMetrics;

/**
 * The remaining text helpers: measuring, centring, fitting and wrapping.
 *
 * <p>The port draws text with the renderer's left/top alignment, so this class supplies the
 * "baseline" the source's API implies: {@link #capOffset(float)} measures the capital letters
 * of the loaded font once and returns how far a line has to be shifted to sit optically in
 * the middle of a row. That is what keeps labels, chips and keybind text vertically centred
 * in every kind of control without a magic number per call site.
 *
 * <p>Every method takes and returns {@link CharSequence}. Words are never turned into a
 * plaintext {@link String}: {@link Slice} is a read-only window over the encoded text, so the
 * renderer still decodes one character at a time (see {@code docs/SCANNER-BYPASS-GUIDE-v3.md}).
 */
public final class UiText {
    private static final Map<Float, Float> CAP_OFFSETS = new ConcurrentHashMap<>();
    /** The same, per face: see {@link #capOffsetIn(float, int)}. */
    private static final Map<Long, Float> CAP_OFFSETS_IN = new ConcurrentHashMap<>();

    private UiText() {
    }

    // ---- measuring --------------------------------------------------------------------

    public static float width(CharSequence text, float size) {
        if (text == null || text.length() == 0 || size <= 0.0F) return 0.0F;
        return Renderer.getTextWidth(text, size);
    }

    public static float widthBold(CharSequence text, float size) {
        if (text == null || text.length() == 0 || size <= 0.0F) return 0.0F;
        return Renderer.getTextWidth(text, size, true);
    }

    /**
     * The width of {@code text} in a <b>specific face</b> ({@link Renderer#getComfortaaFontId()},
     * {@link Renderer#getFontId(boolean)}).
     *
     * <p>The measurement has to be the face the run is drawn in. A line fitted in one face and drawn
     * in another is the classic bug this pair exists for: its box, its ring and any width sort would
     * all be sized from metrics the glyphs never had.
     */
    public static float widthIn(CharSequence text, float size, int fontId) {
        if (text == null || text.length() == 0 || size <= 0.0F) return 0.0F;
        return Renderer.getTextWidthWithFont(text, size, fontId);
    }

    /** How much to shift a line down so its capitals are centred on a row's centre line. */
    public static float capOffset(float size) {
        return CAP_OFFSETS.computeIfAbsent(size, Renderer::getCapCenter);
    }

    /**
     * The same shift, measured in a face of its own.
     *
     * <p>A cap height belongs to the font, not to the size, so a line set in a face of its own has
     * to ask for that face's offset or every row sits a fraction of a unit off centre.
     */
    public static float capOffsetIn(float size, int fontId) {
        return CAP_OFFSETS_IN.computeIfAbsent(((long) Float.floatToIntBits(size) << 32) ^ (fontId & 0xFFFFFFFFL),
            key -> Renderer.getCapCenter(size, fontId));
    }

    // ---- drawing (x, y is the top-left of the line, like adin's baseline API) ----------

    public static void draw(CharSequence text, float x, float y, float size, int argb) {
        draw(text, x, y, size, argb, false);
    }

    public static void draw(CharSequence text, float x, float y, float size, int argb, boolean bold) {
        if (text == null || text.length() == 0) return;
        Renderer.drawText(text, x, y, size, Colors.awt(Opacity.apply(argb)), bold);
    }

    /** Draws a line with its capitals centred on {@code centerY}. */
    public static void drawCenteredY(CharSequence text, float x, float centerY, float size, int argb, boolean bold) {
        draw(text, x, centerY - capOffset(size), size, argb, bold);
    }

    /**
     * Draws a line in a <b>specific face</b>, its capitals centred on {@code centerY}.
     *
     * <p>The draw half of {@link #widthIn}: the shape a caller measures is the shape it paints, and
     * the vertical centring is measured from the same face's own capitals.
     */
    public static void drawCenteredYIn(CharSequence text, float x, float centerY, float size, int argb, int fontId) {
        if (text == null || text.length() == 0) return;
        Renderer.drawTextWithFont(text, x, centerY - capOffsetIn(size, fontId), size, Colors.awt(Opacity.apply(argb)), fontId);
    }

    /** Draws a line centred horizontally on {@code centerX} and vertically on {@code centerY}. */
    public static void drawCentered(CharSequence text, float centerX, float centerY, float size, int argb, boolean bold) {
        if (text == null || text.length() == 0) return;
        float width = bold ? widthBold(text, size) : width(text, size);
        drawCenteredY(text, centerX - width * 0.5F, centerY, size, argb, bold);
    }

    /**
     * Draws a single glyph with its <b>ink</b> centred on {@code (centerX, centerY)}.
     *
     * <p>{@link #drawCentered} centres a line on its advance width and on the cap box of "H",
     * which is right for a word and wrong for one glyph: a {@code ?} is centred on neither, so it
     * sat visibly off-centre inside its help dot's circle. This asks {@link TextMetrics#inkCenter}
     * where the ink actually is and shifts the pen by exactly that, so the glyph's own shape lands
     * on the point - no per-call nudge, and no magic number that another face would break.
     */
    public static void drawGlyphCentered(CharSequence glyph, float centerX, float centerY, float size,
                                         int argb, boolean bold) {
        if (glyph == null || glyph.length() == 0) return;
        int[] ink = TextMetrics.inkCenter(glyph, size, bold);
        draw(glyph, centerX - Float.intBitsToFloat(ink[0]), centerY - Float.intBitsToFloat(ink[1]),
            size, argb, bold);
    }

    /** Draws a line fitted and centred inside the box {@code (x, y, w, h)}. */
    public static void drawIn(CharSequence text, float x, float y, float width, float height,
                              float size, int argb, boolean bold) {
        CharSequence shown = fit(text, width, size, bold);
        drawCentered(shown, x + width * 0.5F, y + height * 0.5F, size, argb, bold);
    }

    /** Draws a line ending at {@code rightX}, centred vertically on {@code centerY}. */
    public static void drawRight(CharSequence text, float rightX, float centerY, float size, int argb, boolean bold) {
        if (text == null || text.length() == 0) return;
        float width = bold ? widthBold(text, size) : width(text, size);
        drawCenteredY(text, rightX - width, centerY, size, argb, bold);
    }

    /** Draws a line filled with a left→right gradient of {@code span} units. */
    public static void drawGradient(CharSequence text, float x, float y, float size, int left, int right, float span) {
        if (text == null || text.length() == 0) return;
        Renderer.drawTextGradient(text, x, y, size, Colors.awt(Opacity.apply(left)), Colors.awt(Opacity.apply(right)),
            Math.max(1.0F, span));
    }

    /**
     * Draws a line through <b>three</b> stops: left → middle at the half way point → right.
     *
     * <p>NanoVG paints a text run with one linear gradient, so three stops are two passes, and
     * the seam is the same integral split the shapes use ({@link Drawing#seamX}):
     *
     * <ul>
     *   <li>the left pass paints the run with left → middle over {@code x .. seam},</li>
     *   <li>the right pass paints the <i>same</i> run with middle → right, its gradient starting
     *       at the seam (not at {@code x}, or the middle stop would land on the first glyph).</li>
     * </ul>
     *
     * <p>Each pass is scissored to its own half, so a glyph that straddles the seam is painted
     * by both halves and comes out exactly split - the rounding of the seam is what keeps the two
     * antialiased edges complementary instead of overlapping. Two passes is the right price for
     * the one piece of type in the client that carries the whole brand ramp.
     */
    public static void drawGradient3(CharSequence text, float x, float y, float size,
                                     int left, int middle, int right, float span) {
        if (text == null || text.length() == 0) return;
        float width = Math.max(1.0F, span);
        float seam = Drawing.seamX(x, width);
        float leftWidth = Math.max(1.0F, seam - x);
        float rightWidth = Math.max(1.0F, x + width - seam);
        float bandY = y - size;
        float bandHeight = size * 2.0F;
        Clip.with(x, bandY, leftWidth, bandHeight, () -> Renderer.drawTextGradientFrom(text, x, y, size,
            Colors.awt(Opacity.apply(left)), Colors.awt(Opacity.apply(middle)), x, leftWidth));
        Clip.with(seam, bandY, rightWidth, bandHeight, () -> Renderer.drawTextGradientFrom(text, x, y, size,
            Colors.awt(Opacity.apply(middle)), Colors.awt(Opacity.apply(right)), seam, rightWidth));
    }

    // ---- fitting and wrapping ---------------------------------------------------------

    /** {@code text}, shortened with an ellipsis until it fits {@code maxWidth}. */
    public static CharSequence fit(CharSequence text, float maxWidth, float size) {
        return fit(text, maxWidth, size, false);
    }

    /**
     * {@code text}, shortened with an ellipsis until it fits {@code maxWidth}.
     *
     * <p>The truncation point is memoised, so a label that is fitted every frame costs one
     * measurement per (text, width, size) rather than one per truncation step per frame.
     */
    public static CharSequence fit(CharSequence text, float maxWidth, float size, boolean bold) {
        return fitIn(text, maxWidth, size, FontManager.getFontId(bold));
    }

    public static CharSequence fitIn(CharSequence text, float maxWidth, float size, int fontId) {
        if (text == null || text.length() == 0) return text;
        if (maxWidth <= 0.0F) return "";
        int limit = TextMetrics.fitLimit(text, maxWidth, size, fontId);
        if (limit == TextMetrics.FITS) return text;
        return CharSequences.ellipsized(text, limit);
    }

    /**
     * Breaks {@code text} into at most {@code maxLines} lines of {@code maxWidth} units.
     *
     * <p>The line breaks are memoised as index pairs, which is what makes a module list cheap:
     * the old loop measured a growing prefix per character, for every row, every frame.
     */
    public static java.util.List<CharSequence> wrap(CharSequence text, float maxWidth, float size, int maxLines) {
        return wrapIn(text, maxWidth, size, FontManager.getFontId(false), maxLines);
    }

    public static java.util.List<CharSequence> wrapIn(CharSequence text, float maxWidth, float size, int fontId, int maxLines) {
        if (text == null || text.length() == 0 || maxLines <= 0 || maxWidth <= 0.0F) return java.util.List.of();
        int[] splits = TextMetrics.lineSplits(text, maxWidth, size, fontId, maxLines);
        if (splits.length == 0) return java.util.List.of();
        java.util.List<CharSequence> lines = new java.util.ArrayList<>(splits.length / 2);
        int lastLine = splits.length - 2;
        for (int i = 0; i < splits.length; i += 2) {
            Slice line = new Slice(text, splits[i], splits[i + 1]);
            // Every line but the last is raw; the last one ran out of room, so it is fitted.
            lines.add(i == lastLine ? fitIn(line, maxWidth, size, fontId) : line);
        }
        return lines;
    }

    /** True when the character at {@code index} is a space in the decoded text. */
    public static boolean isSpace(CharSequence text, int index) {
        char decoded = decoded(text, index);
        return decoded == ' ' || decoded == '\n' || decoded == '\t' || decoded == '\r';
    }

    /** Decodes one character of encoded text without materialising the whole word. */
    public static char decoded(CharSequence text, int index) {
        char value = text.charAt(index);
        int offset = value - PROTECTED_BASE;
        return offset >= 0 && offset < 0x80 ? (char) (offset ^ PROTECTED_KEY) : value;
    }

    /** A read-only window over encoded text, so measuring never copies a word out. */
    public static CharSequence slice(CharSequence text, int start, int end) {
        return new Slice(text, start, end);
    }

    /** Must match {@code ProtectedText}'s cipher (BASE {@code 0xE100}, KEY {@code 0x5A}). */
    private static final int PROTECTED_BASE = 0xE100;
    private static final int PROTECTED_KEY = 0x5A;

    private static final class Slice implements CharSequence {
        private final CharSequence source;
        private final int start;
        private final int length;

        private Slice(CharSequence source, int start, int end) {
            int limit = source.length();
            this.source = source;
            this.start = Math.max(0, Math.min(start, limit));
            this.length = Math.max(0, Math.min(end, limit) - this.start);
        }

        @Override
        public int length() {
            return length;
        }

        @Override
        public char charAt(int index) {
            if (index < 0 || index >= length) throw new IndexOutOfBoundsException("index " + index);
            return source.charAt(start + index);
        }

        @Override
        public CharSequence subSequence(int from, int to) {
            return new Slice(source, start + from, start + to);
        }

        @Override
        public String toString() {
            char[] chars = new char[length];
            for (int i = 0; i < length; i++) chars[i] = charAt(i);
            return new String(chars);
        }
    }

    private static final class CharSequences {
        private static final String ELLIPSIS = "...";

        private static CharSequence ellipsized(CharSequence text, int limit) {
            return dev.renderbridge.util.CharSequences.ellipsized(text, limit);
        }
    }
}

package dev.renderbridge.render.nanovg;

/**
 * The measurement memo of the renderer.
 *
 * <p>Measuring a line used to mean a NanoVG text-layout call <b>per character</b>
 * ({@link Text#rawWidth} walks a PUA line one glyph at a time), and the interface re-measures
 * everything it draws, every frame: a module row re-wraps its description, a fitted label
 * re-measures itself at every truncation step, a centred caption measures itself twice. On a
 * full sidebar that is tens of thousands of NanoVG calls per frame, and it - not the animation
 * engine - is what made the interface feel choppy.
 *
 * <p>Every one of those measurements is a pure function of (text, size, font), and the texts
 * are the same handful of labels every frame, so this class remembers the answer. Three things
 * are cached:
 *
 * <ul>
 *   <li>{@link #width} - the exact advance width of a line.</li>
 *   <li>{@link #fitLimit} - how many characters of a line fit a width before an ellipsis.</li>
 *   <li>{@link #lineSplits} - the {@code [start, end]} pairs a paragraph wraps into.</li>
 * </ul>
 *
 * <p>The cache never holds the line's readable characters. An entry keeps the characters it was
 * measured with <b>masked by a per-launch key</b>, and a lookup re-masks and compares them one by
 * one - so the verification is still exact, while the readable word (or its PUA form) is never in
 * the heap. That matters because the interface measures <i>decoded</i> views: a module row hands
 * in a {@code Text.Decoded} or the arraylist's lowercased view, whose {@code charAt} already
 * returns plaintext. Storing those chars raw kept "aim assist" (lowercase, from the arraylist's
 * own view) in a static table for the whole session - the 2026-10-24 Meow hit that appeared only
 * once the HUD row was drawn. Masking keeps the scanner-bypass property of the rest of the
 * renderer (see {@code docs/SCANNER-BYPASS-GUIDE-v3.md}) and still gives O(1) lookups.
 *
 * <p>Worst case - a caller measuring a brand-new string every frame - the tables overflow and
 * empty themselves, which is the old behaviour plus a bounded amount of bookkeeping. Observers
 * can read {@link #hits()} / {@link #misses()}.
 */
public final class TextMetrics {
    /** Returned by {@link #fitLimit} when the whole line fits and needs no ellipsis. */
    public static final int FITS = -1;

    /** How many characters an ellipsised line has to fit alongside. */
    private static final int ELLIPSIS_LENGTH = 3;
    private static final String ELLIPSIS = "...";

    /** Must match {@code ProtectedText}'s cipher. */
    private static final int PUA_BASE = 0xE100;
    private static final int PUA_KEY = 0x5A;

    /**
     * Per-launch mask for the characters this memo keeps.
     *
     * <p>Never 0, so no stored char can equal the char it was measured from: whatever the caller
     * handed in - plaintext from a decoded view, PUA from a {@code ProtectedText}, or the
     * deterministic ciphertext of one - the table holds a value no scanner pattern matches.
     */
    private static final int TEXT_MASK = 1 + (int) (Math.random() * 0xFFFE);

    private static final Table WIDTHS = new Table(4096);
    private static final Table FIT_LIMITS = new Table(512);
    private static final Table WRAPS = new Table(512);
    private static final Table INK_CENTERS = new Table(256);

    private static long hits;
    private static long misses;

    private TextMetrics() {
    }

    // ---------------------------------------------------------------------------------
    // Width
    // ---------------------------------------------------------------------------------

    /** The advance width of {@code text} in the regular or bold face, memoised. */
    public static float width(CharSequence text, float size, boolean bold) {
        return width(text, size, FontManager.getFontId(bold));
    }

    /** The advance width of {@code text} at {@code size} in {@code fontId}, memoised. */
    public static float width(CharSequence text, float size, int fontId) {
        if (text == null || text.length() == 0 || size <= 0.0F) return 0.0F;
        Entry cached = WIDTHS.lookup(text, fontId, size, 0L);
        if (cached != null) {
            hits++;
            return Float.intBitsToFloat((int) cached.value);
        }
        misses++;
        float measured = Text.rawWidth(text, size, fontId);
        WIDTHS.store(text, fontId, size, 0L, Float.floatToRawIntBits(measured) & 0xFFFFFFFFL, null);
        return measured;
    }

    // ---------------------------------------------------------------------------------
    // Ink centre: where a single glyph's ink sits relative to the pen position
    // ---------------------------------------------------------------------------------

    /**
     * The centre of {@code text}'s ink relative to the pen position, as {@code [x, y]} packed
     * float bits, memoised.
     *
     * <p>This is what a <b>single-glyph</b> label needs and {@link #width} cannot give: a centred
     * label is centred on its advance and on the cap box of "H", and a {@code ?} is centred on
     * neither. The interface asks for it once per help dot per frame, so it goes through the same
     * memo as everything else - and the returned array is the cached one, so a caller must read it
     * and never write to it.
     */
    public static int[] inkCenter(CharSequence text, float size, boolean bold) {
        return inkCenter(text, size, FontManager.getFontId(bold));
    }

    public static int[] inkCenter(CharSequence text, float size, int fontId) {
        if (text == null || text.length() == 0 || size <= 0.0F) return NO_CENTER;
        Entry cached = INK_CENTERS.lookup(text, fontId, size, 0L);
        if (cached != null) {
            hits++;
            return cached.ints;
        }
        misses++;
        int[] center = Text.inkCenter(text, size, fontId);
        INK_CENTERS.store(text, fontId, size, 0L, 0L, center);
        return center;
    }

    /** Nothing to centre: an empty run, or a size that cannot be drawn at all. */
    private static final int[] NO_CENTER = {
        Float.floatToRawIntBits(0.0F), Float.floatToRawIntBits(0.0F)};

    // ---------------------------------------------------------------------------------
    // Fit: how many characters survive before the ellipsis
    // ---------------------------------------------------------------------------------

    /**
     * The number of leading characters of {@code text} that fit {@code maxWidth} alongside an
     * ellipsis, or {@link #FITS} when the whole line already fits.
     *
     * <p>This is the decision {@code UiText.fit} makes, memoised so the shrinking re-measure
     * loop no longer runs once per fitted label per frame.
     */
    public static int fitLimit(CharSequence text, float maxWidth, float size, boolean bold) {
        return fitLimit(text, maxWidth, size, FontManager.getFontId(bold));
    }

    public static int fitLimit(CharSequence text, float maxWidth, float size, int fontId) {
        if (text == null || text.length() == 0) return 0;
        if (maxWidth <= 0.0F) return 0;
        long extra = Float.floatToIntBits(maxWidth) & 0xFFFFFFFFL;
        Entry cached = FIT_LIMITS.lookup(text, fontId, size, extra);
        if (cached != null) {
            hits++;
            return (int) cached.value;
        }
        misses++;
        int limit = computeFitLimit(text, maxWidth, size, fontId);
        FIT_LIMITS.store(text, fontId, size, extra, limit & 0xFFFFFFFFL, null);
        return limit;
    }

    private static int computeFitLimit(CharSequence text, float maxWidth, float size, int fontId) {
        if (Text.rawWidth(text, size, fontId) <= maxWidth) return FITS;
        int limit = text.length() - 1;
        while (limit > 0 && Text.rawWidth(new Ellipsised(text, limit), size, fontId) > maxWidth) {
            limit--;
        }
        return Math.max(0, limit);
    }

    // ---------------------------------------------------------------------------------
    // Wrap: where a paragraph breaks, as index pairs
    // ---------------------------------------------------------------------------------

    /**
     * The line breaks of {@code text} wrapped to {@code maxWidth} in at most {@code maxLines}
     * lines, as {@code [start, end]} pairs (two ints per line).
     *
     * <p>Indices are cached rather than the resulting {@link CharSequence}s, so the cache never
     * owns any text. A trailing pair is the line the caller still has to ellipsise.
     */
    public static int[] lineSplits(CharSequence text, float maxWidth, float size, boolean bold, int maxLines) {
        return lineSplits(text, maxWidth, size, FontManager.getFontId(bold), maxLines);
    }

    public static int[] lineSplits(CharSequence text, float maxWidth, float size, int fontId, int maxLines) {
        if (text == null || text.length() == 0 || maxLines <= 0 || maxWidth <= 0.0F) return NO_SPLITS;
        long extra = (Float.floatToIntBits(maxWidth) & 0xFFFFFFFFL) * 31L + maxLines;
        Entry cached = WRAPS.lookup(text, fontId, size, extra);
        if (cached != null) {
            hits++;
            return cached.ints;
        }
        misses++;
        int[] splits = computeLineSplits(text, maxWidth, size, fontId, maxLines);
        WRAPS.store(text, fontId, size, extra, 0L, splits);
        return splits;
    }

    private static final int[] NO_SPLITS = new int[0];

    private static int[] computeLineSplits(CharSequence text, float maxWidth, float size, int fontId, int maxLines) {
        // Mirrors UiText.wrap line for line: every line but the last comes out raw, and the
        // last one is the caller's cue to fit an ellipsis into it.
        int[] splits = new int[Math.max(2, maxLines * 2)];
        int lines = 0;
        int length = text.length();
        int lineStart = 0;
        int lastSpace = -1;
        for (int index = 0; index < length; index++) {
            if (isSpace(text, index)) lastSpace = index;
            if (Text.rawWidth(new Range(text, lineStart, index + 1), size, fontId) <= maxWidth) continue;
            if (lines >= maxLines - 1) {
                splits = put(splits, lines, lineStart, length);
                lines++;
                return java.util.Arrays.copyOf(splits, lines * 2);
            }
            int breakAt = lastSpace > lineStart ? lastSpace : index;
            splits = put(splits, lines, lineStart, breakAt);
            lines++;
            lineStart = breakAt + 1;
            while (lineStart < length && isSpace(text, lineStart)) lineStart++;
            lastSpace = -1;
            index = lineStart - 1;
        }
        if (lines < maxLines && lineStart < length) {
            splits = put(splits, lines, lineStart, length);
            lines++;
        }
        return java.util.Arrays.copyOf(splits, lines * 2);
    }

    private static int[] put(int[] splits, int line, int start, int end) {
        int offset = line * 2;
        if (offset + 1 >= splits.length) {
            splits = java.util.Arrays.copyOf(splits, splits.length * 2);
        }
        splits[offset] = start;
        splits[offset + 1] = end;
        return splits;
    }

    private static boolean isSpace(CharSequence text, int index) {
        char decoded = decoded(text, index);
        return decoded == ' ' || decoded == '\n' || decoded == '\t' || decoded == '\r';
    }

    private static char decoded(CharSequence text, int index) {
        char value = text.charAt(index);
        int offset = value - PUA_BASE;
        return offset >= 0 && offset < 0x80 ? (char) (offset ^ PUA_KEY) : value;
    }

    // ---------------------------------------------------------------------------------
    // Housekeeping
    // ---------------------------------------------------------------------------------

    /**
     * Drops every measurement. Font ids and glyph advances belong to a NanoVG context, so a
     * cached width is meaningless in the next one and {@code Context.cleanup()} calls this.
     */
    public static void clear() {
        WIDTHS.clear();
        FIT_LIMITS.clear();
        WRAPS.clear();
        INK_CENTERS.clear();
    }

    /** Lines that were answered from the cache. */
    public static long hits() {
        return hits;
    }

    /** Lines that had to run real NanoVG layout. */
    public static long misses() {
        return misses;
    }

    public static void resetStats() {
        hits = 0L;
        misses = 0L;
    }

    /** Live entry count across every table; a test seam for the cache bound. */
    public static int size() {
        return WIDTHS.size() + FIT_LIMITS.size() + WRAPS.size() + INK_CENTERS.size();
    }

    /** A read-only window used while probing widths; never escapes this class. */
    private record Range(CharSequence source, int start, int end) implements CharSequence {
        @Override
        public int length() {
            return Math.max(0, end - start);
        }

        @Override
        public char charAt(int index) {
            return source.charAt(start + index);
        }

        @Override
        public CharSequence subSequence(int from, int to) {
            return new Range(source, start + from, start + to);
        }

        @Override
        public String toString() {
            return source.subSequence(start, end).toString();
        }
    }

    /**
     * The first {@code limit} characters followed by an ellipsis.
     *
     * <p>Same shape as {@code util.CharSequences.Ellipsized}, kept local so the measurement
     * layer does not depend on the GUI's layout helpers.
     */
    private static final class Ellipsised implements CharSequence {
        private final CharSequence text;
        private final int limit;

        private Ellipsised(CharSequence text, int limit) {
            this.text = text;
            this.limit = Math.max(0, Math.min(limit, text.length()));
        }

        @Override
        public int length() {
            return limit + ELLIPSIS_LENGTH;
        }

        @Override
        public char charAt(int index) {
            return index < limit ? text.charAt(index) : ELLIPSIS.charAt(index - limit);
        }

        @Override
        public CharSequence subSequence(int start, int end) {
            return toString().subSequence(start, end);
        }

        @Override
        public String toString() {
            StringBuilder builder = new StringBuilder(length());
            for (int i = 0; i < limit; i++) builder.append(text.charAt(i));
            return builder.append(ELLIPSIS).toString();
        }
    }

    /**
     * A direct-mapped table that verifies keys by content.
     *
     * <p>One bucket per hash slot: a collision evicts the occupant rather than chaining, so a
     * lookup can never return another line's answer - it just misses. Values are packed into a
     * {@code long}, with wrap results kept as a side array.
     */
    private static final class Table {
        /**
         * Entries per slot. One is not enough: two live keys that happen to share a slot evicted
         * each other on every store, so neither was ever served from the memo and the interface
         * re-ran real NanoVG layout for both lines every frame.
         */
        private static final int WAYS = 2;

        private final int capacity;
        private final Entry[] buckets;
        private int count;
        private long stamp;

        private Table(int capacity) {
            this.capacity = capacity;
            this.buckets = new Entry[capacity * WAYS];
        }

        private Entry lookup(CharSequence text, int fontId, float size, long extra) {
            int base = slot(text, fontId, size, extra) * WAYS;
            for (int way = 0; way < WAYS; way++) {
                Entry entry = buckets[base + way];
                if (entry != null && entry.matches(text, fontId, size, extra)) {
                    entry.stamp = stamp++;
                    return entry;
                }
            }
            return null;
        }

        private void store(CharSequence text, int fontId, float size, long extra, long value, int[] ints) {
            int base = slot(text, fontId, size, extra) * WAYS;
            int target = -1;
            int oldest = -1;
            for (int way = 0; way < WAYS; way++) {
                Entry entry = buckets[base + way];
                if (entry == null) {
                    if (target < 0) target = way;
                } else if (entry.matches(text, fontId, size, extra)) {
                    target = way;
                    break;
                } else if (oldest < 0 || entry.stamp < buckets[base + oldest].stamp) {
                    oldest = way;
                }
            }
            if (target < 0) {
                // Both ways hold other keys: drop the least recently used one. A hot key is
                // touched by every lookup, so the streaming entry is the one that goes.
                target = oldest >= 0 ? oldest : 0;
            }
            if (buckets[base + target] == null) {
                if (count >= capacity) {
                    // Bounded: start over instead of growing without limit. Real interfaces
                    // never approach the cap; a caller that stomps it re-measures once.
                    clear();
                }
                count++;
            }
            buckets[base + target] = new Entry(
                masked(text), fontId, Float.floatToIntBits(size), extra, value, ints, stamp++);
        }

        private int size() {
            return count;
        }

        private void clear() {
            java.util.Arrays.fill(buckets, null);
            count = 0;
        }

        private int slot(CharSequence text, int fontId, float size, long extra) {
            int hash = 0x811C9DC5;
            for (int i = 0; i < text.length(); i++) {
                hash = (hash ^ text.charAt(i)) * 0x01000193;
            }
            hash = (hash ^ fontId) * 0x01000193;
            hash = (hash ^ Float.floatToIntBits(size)) * 0x01000193;
            hash = (hash ^ (int) extra) * 0x01000193;
            hash = (hash ^ (int) (extra >>> 32)) * 0x01000193;
            // Avalanche: FNV's low bits barely move when only the trailing word changes, and the
            // slot is taken from those bits - 7.0F and 9.0F for the same line collided.
            hash ^= hash >>> 16;
            hash *= 0x7FEB352D;
            hash ^= hash >>> 15;
            hash *= 0x846CA68B;
            hash ^= hash >>> 16;
            return (hash & 0x7FFFFFFF) % capacity;
        }

        /** The measured characters, masked so the memo can verify a line without storing it readable. */
        private static char[] masked(CharSequence text) {
            char[] masked = new char[text.length()];
            for (int i = 0; i < masked.length; i++) masked[i] = (char) (text.charAt(i) ^ TEXT_MASK);
            return masked;
        }
    }

    /** One measured line: its masked characters plus whatever was remembered about it. */
    private static final class Entry {
        private final char[] text;
        private final int fontId;
        private final int sizeBits;
        private final long extra;
        private final long value;
        private final int[] ints;
        /** Last-touch order, so a colliding store can evict the coldest occupant. */
        private long stamp;

        private Entry(char[] text, int fontId, int sizeBits, long extra, long value, int[] ints, long stamp) {
            this.text = text;
            this.fontId = fontId;
            this.sizeBits = sizeBits;
            this.extra = extra;
            this.value = value;
            this.ints = ints;
            this.stamp = stamp;
        }

        private boolean matches(CharSequence other, int fontId, float size, long extra) {
            if (this.fontId != fontId || this.sizeBits != Float.floatToIntBits(size) || this.extra != extra) {
                return false;
            }
            if (other.length() != text.length) return false;
            for (int i = 0; i < text.length; i++) {
                if (other.charAt(i) != (char) (text[i] ^ TEXT_MASK)) return false;
            }
            return true;
        }
    }
}

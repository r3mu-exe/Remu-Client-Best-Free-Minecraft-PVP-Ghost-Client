package dev.renderbridge.util;

/**
 * Layout helpers for obfuscated text: truncation and joining as {@link CharSequence} views.
 *
 * <p>{@code name + "..."} or {@code name + ": " + value} builds a String, and for a
 * {@link ProtectedText} it first needs {@link ProtectedText#raw} — which materializes the
 * whole PUA-encoded word, the exact byte pattern a memory scanner precomputes. Scanner
 * bypass depends on never creating those runs, so layout uses these views instead: the
 * renderer walks them char by char and each NanoVG call only ever sees a single character.
 */
public final class CharSequences {

    private static final String ELLIPSIS = "...";

    private CharSequences() {
    }

    /** The first {@code limit} chars of {@code text} followed by an ellipsis. */
    public static CharSequence ellipsized(CharSequence text, int limit) {
        return new Ellipsized(text, limit);
    }

    /** Concatenation view of {@code parts} — nothing is copied. */
    public static CharSequence concat(CharSequence... parts) {
        return new Joined(parts);
    }

    private static final class Ellipsized implements CharSequence {
        private final CharSequence text;
        private final int limit;

        private Ellipsized(CharSequence text, int limit) {
            this.text = text;
            this.limit = Math.max(0, Math.min(limit, text.length()));
        }

        @Override
        public int length() {
            return limit + ELLIPSIS.length();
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
            return text.subSequence(0, limit) + ELLIPSIS;
        }
    }

    private static final class Joined implements CharSequence {
        private final CharSequence[] parts;

        private Joined(CharSequence[] parts) {
            this.parts = parts;
        }

        @Override
        public int length() {
            int length = 0;
            for (CharSequence part : parts) {
                length += part.length();
            }
            return length;
        }

        @Override
        public char charAt(int index) {
            for (CharSequence part : parts) {
                int length = part.length();
                if (index < length) {
                    return part.charAt(index);
                }
                index -= length;
            }
            throw new IndexOutOfBoundsException("index " + index);
        }

        @Override
        public CharSequence subSequence(int start, int end) {
            return toString().subSequence(start, end);
        }

        @Override
        public String toString() {
            StringBuilder builder = new StringBuilder(length());
            for (CharSequence part : parts) {
                builder.append(part);
            }
            return builder.toString();
        }
    }
}

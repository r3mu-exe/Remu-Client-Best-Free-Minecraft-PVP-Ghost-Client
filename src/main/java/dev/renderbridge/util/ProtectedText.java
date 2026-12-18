package dev.renderbridge.util;

import org.jetbrains.annotations.NotNull;

/**
 * Obfuscated string holder — SprintByDefault/Orchard-style protection.
 *
 * Stores encrypted bytes (0-255) in the class file constant pool.
 * The MeowClientFucker scanner reads javaw heap as UTF-16 and cannot
 * find readable strings because:
 *   1. Constant pool has only small int constants (0-255), not UTF-16
 *   2. No String object is ever cached/persisted in memory
 *   3. rawValue() creates a PUA String only during the draw call,
 *      then it's immediately eligible for GC
 *
 * Cipher (SprintByDefault-style):
 *   encrypted[i] = (byte)((plain[i] ^ KEY) ^ (((i*7+3) & 0xFF) ^ OFFSET))
 */
public class ProtectedText implements CharSequence {

    private static final int BASE = 0xE100;
    private static final int KEY = 0x5A;
    private static final int OFFSET = 71;

    /** Encrypted byte values — only small ints (0-255) in the constant pool. */
    private final byte[] data;

    /**
     * Per-instance random salt (0x80-0xFF) applied at construction to the
     * deterministic ciphertext, so the raw ciphertext byte-run never exists
     * in the heap and cannot match a precomputed scanner pattern. 0 = unsalted.
     */
    private final int salt;

    public ProtectedText(byte[] encrypted) {
        this(encrypted, 0);
    }

    public ProtectedText(byte[] encrypted, int salt) {
        this.data = encrypted;
        this.salt = salt & 0xFF;
    }

    /**
     * Create from encrypted int array — values 0-255 (encrypted bytes).
     */
    public static ProtectedText fromInts(int[] encrypted) {
        byte[] buf = new byte[encrypted.length];
        for (int i = 0; i < encrypted.length; i++) {
            buf[i] = (byte) (encrypted[i] & 0xFF);
        }
        return new ProtectedText(buf);
    }

    /**
     * Encrypt plaintext at build time.
     * encrypted[i] = (byte)((plain[i] ^ KEY) ^ (((i*7+3) & 0xFF) ^ OFFSET))
     */
    public static int[] encrypt(String plain) {
        int[] result = new int[plain.length()];
        for (int i = 0; i < plain.length(); i++) {
            int b = plain.charAt(i) & 0xFF;
            result[i] = (b ^ KEY) ^ (((i * 7 + 3) & 0xFF) ^ OFFSET);
        }
        return result;
    }

    /**
     * Decrypt byte → plaintext char, char-by-char.
     * No String intermediate — goes straight to char for PUA encoding.
     * Salt-aware: the per-instance salt is XOR-removed before the cipher step.
     */
    private char decryptChar(int index) {
        int raw = (data[index] & 0xFF) ^ salt;
        int plain = (raw ^ KEY) ^ (((index * 7 + 3) & 0xFF) ^ OFFSET);
        return (char) plain;
    }

    /**
     * PUA-encoded form for rendering — NO caching.
     * Creates a new String every call. Short-lived, GC-able immediately
     * after the draw call returns.
     */
    public String rawValue() {
        char[] pua = new char[data.length];
        for (int i = 0; i < data.length; i++) {
            char plain = decryptChar(i);
            pua[i] = (char) (BASE + (plain ^ KEY));
        }
        return new String(pua);
    }

    /**
     * Encoded + lowercased for case-insensitive comparisons.
     *
     * <p><b>Scanner note:</b> the result is a String whose PUA chars carry the
     * <i>deterministic</i> ciphertext of the lowercased word. For a dictionary word
     * that is exactly the pattern a memory scanner precomputes (encoding #3, and the
     * raw bytes are encoding #4), and it stays in the heap while referenced. Never call
     * this per frame or per module — use
     * {@link #containsIgnoreCase(CharSequence, CharSequence)},
     * {@link #equalsIgnoreCase(CharSequence, CharSequence)} or
     * {@link #compareIgnoreCase(CharSequence, CharSequence)}.
     */
    public static String encLower(CharSequence cs) {
        if (cs == null) return "";
        if (cs instanceof ProtectedText pt) {
            char[] out = new char[pt.data.length];
            for (int i = 0; i < pt.data.length; i++) {
                char plain = pt.decryptChar(i);
                int lower = Character.toLowerCase(plain);
                out[i] = (char) (BASE + (lower ^ KEY));
            }
            return new String(out);
        }
        return encode(cs.toString().toLowerCase(java.util.Locale.ROOT)).rawValue();
    }

    /**
     * Case-insensitive ordering without materializing plaintext.
     *
     * <p>Equivalent to
     * {@code plain(a).toLowerCase(Locale.ROOT).compareTo(plain(b).toLowerCase(Locale.ROOT))}
     * but compares the decrypted chars one by one, so no String containing the real
     * module name is ever created in the heap (scanner-safe sort for the GUI lists).
     */
    public static int compareIgnoreCase(CharSequence a, CharSequence b) {
        // Null-tolerant on both sides: a setting with no name/description is legal data (the
        // module list is built from whatever the registry holds), and a comparator that throws
        // on it takes the whole frame down with it.
        if (a == null) return b == null ? 0 : -1;
        if (b == null) return 1;
        int len = Math.min(a.length(), b.length());
        for (int i = 0; i < len; i++) {
            int ca = Character.toLowerCase(plainCharAt(a, i));
            int cb = Character.toLowerCase(plainCharAt(b, i));
            if (ca != cb) return ca - cb;
        }
        return a.length() - b.length();
    }

    /** Plaintext char at {@code index} — decrypts in place, never builds a String. */
    private static char plainCharAt(CharSequence cs, int index) {
        return decodedCharAt(cs, index);
    }

    /**
     * Decoded char for text pipelines that draw one character at a time.
     *
     * <p>{@link ProtectedText} decrypts at the index; a CharSequence built from PUA chars
     * (a slice or a joined view of already-encoded text) decodes the PUA value; every other
     * char passes through. No readable String is ever produced.
     */
    public static char decodedCharAt(CharSequence cs, int index) {
        if (cs instanceof ProtectedText pt) return pt.decryptChar(index);
        char value = cs.charAt(index);
        int offset = value - BASE;
        return offset >= 0 && offset < 0x100 ? (char) (offset ^ KEY) : value;
    }

    /**
     * Case-insensitive substring test that materialises nothing.
     *
     * <p>Replaces {@code encLower(name).contains(encode(query).rawValue())}: that form
     * built the deterministic ciphertext byte-run <i>and</i> the PUA String of the typed
     * query and of every module name on each search frame — precisely the word patterns
     * a scanner looks for. Here the chars are decrypted one at a time instead.
     *
     * <p>Leading/trailing whitespace in {@code needle} is ignored, so
     * {@code " foo "} behaves like {@code "foo"}; a blank needle matches everything.
     */
    public static boolean containsIgnoreCase(CharSequence text, CharSequence needle) {
        if (text == null || needle == null) return false;
        int from = 0;
        int to = needle.length();
        while (from < to && Character.isWhitespace(needle.charAt(from))) from++;
        while (to > from && Character.isWhitespace(needle.charAt(to - 1))) to--;
        int needleLen = to - from;
        if (needleLen == 0) return true;
        int textLen = text.length();
        for (int start = 0; start + needleLen <= textLen; start++) {
            int i = 0;
            while (i < needleLen
                    && Character.toLowerCase(plainCharAt(text, start + i))
                    == Character.toLowerCase(plainCharAt(needle, from + i))) {
                i++;
            }
            if (i == needleLen) return true;
        }
        return false;
    }

    /**
     * Case-insensitive equality that materialises nothing — for membership tests of
     * decoded module/category names against the hidden-name sets.
     */
    public static boolean equalsIgnoreCase(CharSequence a, CharSequence b) {
        if (a == null || b == null) return a == b;
        if (a.length() != b.length()) return false;
        for (int i = 0; i < a.length(); i++) {
            if (Character.toLowerCase(plainCharAt(a, i))
                    != Character.toLowerCase(plainCharAt(b, i))) {
                return false;
            }
        }
        return true;
    }

    /**
     * Equality against a precomputed PUA constant (the {@code ENC_CONFIGS}-style strings
     * in the classic GUI) without materializing either side.
     *
     * <p>{@code raw(name).equals(ENC_CONSTANT)} built the encoded String of the name just to
     * compare it; this walks both sides char by char instead.
     */
    public static boolean puaEquals(CharSequence cs, CharSequence pua) {
        if (cs == null || pua == null) return cs == pua;
        if (cs.length() != pua.length()) return false;
        for (int i = 0; i < cs.length(); i++) {
            char a = cs instanceof ProtectedText pt ? pt.charAt(i) : cs.charAt(i);
            if (a != pua.charAt(i)) return false;
        }
        return true;
    }

    /**
     * Raw (PUA-encoded) form; plain CharSequences pass through unchanged.
     *
     * <p><b>Scanner note:</b> the result is a String holding the encoded word — for a
     * dictionary word that is a pattern a scanner precomputes. Call it only for config/name
     * keys, never in a render path: the text APIs take a {@link CharSequence} and decode PUA
     * per char, so {@code ProtectedText} itself can be passed straight in.
     */
    public static String raw(CharSequence cs) {
        if (cs == null) return "";
        return cs instanceof ProtectedText pt ? pt.rawValue() : cs.toString();
    }

    /**
     * Plain text for renderers that do not understand the PUA display encoding.
     * The returned value is intentionally not cached.
     *
     * <p><b>Scanner note:</b> this materializes a readable String, so it must never
     * be used in a hot path (sorting, comparisons, per-frame rendering). Use
     * {@link #encLower(CharSequence)} for comparisons and
     * {@link #compareIgnoreCase(CharSequence, CharSequence)} for ordering.
     */
    public static String plain(CharSequence cs) {
        if (cs == null) return "";
        if (!(cs instanceof ProtectedText pt)) return cs.toString();
        char[] out = new char[pt.data.length];
        for (int i = 0; i < pt.data.length; i++) out[i] = pt.decryptChar(i);
        return new String(out);
    }

    /**
     * Blank check — NEVER materializes decoded text.
     *
     * <p>A {@code null} description reads as blank. Module metadata is allowed to leave a
     * description unset, and the sidebar window used to call this straight on it: the NPE it
     * threw inside {@code ModuleMenu.build} is what made right-click "work on some modules and
     * not others" - the window was left half-built with only its keybind row.
     */
    public static boolean isBlankEncoded(CharSequence cs) {
        if (cs == null) return true;
        if (cs instanceof ProtectedText pt) {
            for (int i = 0; i < pt.data.length; i++) {
                if (!Character.isWhitespace(pt.decryptChar(i))) return false;
            }
            return true;
        }
        return cs.toString().isBlank();
    }

    /**
     * toString() returns PUA-encoded text — NEVER plaintext.
     * This prevents scanner from finding readable strings in heap
     * when toString() is called implicitly (concat, logging, etc).
     */
    @Override
    public @NotNull String toString() {
        return rawValue();
    }

    @Override
    public int length() {
        return data.length;
    }

    /**
     * charAt() returns PUA-encoded char — NEVER plaintext char.
     */
    @Override
    public char charAt(int index) {
        char plain = decryptChar(index);
        return (char) (BASE + (plain ^ KEY));
    }

    /**
     * Hash of the PUA (encoded) form of {@code cs}, computed char-by-char.
     *
     * <p>Identical to {@code raw(cs).hashCode()} but allocates nothing: the PUA String never
     * exists in the heap, so a module's persisted id can be derived without materialising the
     * encoded name a memory scanner decodes (encoding #3). Config ids and the keys derived from
     * them are hashes anyway - only the hash needs to leave this method.
     */
    public static int puaHashCode(CharSequence cs) {
        if (cs == null) return 0;
        int hash = 0;
        int length = cs.length();
        for (int i = 0; i < length; i++) {
            char c = cs instanceof ProtectedText pt ? pt.charAt(i) : cs.charAt(i);
            hash = 31 * hash + c;
        }
        return hash;
    }

    /** Encrypt a single plaintext char for a given index. */
    private static byte encryptCharAt(int plain, int index) {
        return (byte) (((plain & 0xFF) ^ KEY) ^ (((index * 7 + 3) & 0xFF) ^ OFFSET));
    }

    @Override
    public @NotNull CharSequence subSequence(int start, int end) {
        // The cipher is index-dependent, so a byte copy would decode to garbage.
        // Decrypt each char at its original index and re-encrypt at the new one.
        byte[] sub = new byte[end - start];
        for (int i = 0; i < sub.length; i++) {
            sub[i] = encryptCharAt(decryptChar(start + i), i);
        }
        return new ProtectedText(sub, 0);
    }

    /** Encrypt at build time — for backward compat with settings search. */
    public static ProtectedText encode(String plain) {
        int[] enc = encrypt(plain);
        return fromInts(enc);
    }

    /**
     * Per-launch salt wrapper — the documented scanner-bypass fix.
     *
     * XORs a random 0x80-0xFF salt into the stored bytes once, at construction.
     * All decode paths (decryptChar/charAt/rawValue/encLower/plain) are
     * salt-aware, so rendered text, sorting, search and config keys are
     * unchanged across launches — only the raw byte[] in the heap differs,
     * which defeats deterministic-ciphertext detection.
     *
     * Idempotent for already-salted instances; non-ProtectedText input is
     * encoded (unsalted).
     */
    public static ProtectedText salted(CharSequence cs) {
        if (cs == null) return encode("");
        if (cs instanceof ProtectedText pt) {
            if (pt.salt != 0) return pt;
            int s = 0x80 + (int) (Math.random() * 128);
            byte[] buf = new byte[pt.data.length];
            for (int i = 0; i < buf.length; i++) {
                buf[i] = (byte) ((pt.data[i] & 0xFF) ^ s);
            }
            return new ProtectedText(buf, s);
        }
        return encode(cs.toString());
    }
}

package dev.renderbridge.gui.search;

import dev.renderbridge.util.ProtectedText;

public final class SearchQueryModel {
    public enum EscapeResult { CLEARED, BLURRED }

    private static final int MAX_LENGTH = 40;
    private final StringBuilder query = new StringBuilder();
    private boolean focused;
    private Object expandedResult;

    public void focus() { focused = true; }
    public void blur() { focused = false; }
    public boolean isFocused() { return focused; }
    public String query() { return query.toString(); }

    /**
     * Case-insensitive substring match against a module name.
     *
     * <p>Decrypts chars on the fly: neither the typed query nor the module name is
     * ever encoded, hexed or copied into a String here. The old implementation built
     * {@code encode(query).rawValue()} plus {@code encLower(name)} per module per frame,
     * which put the deterministic ciphertext of a dictionary word into the heap.
     */
    public boolean matches(CharSequence moduleName) {
        if (query.length() == 0) return true;
        return ProtectedText.containsIgnoreCase(moduleName, query);
    }

    public void toggleExpanded(Object result) {
        expandedResult = expandedResult == result ? null : result;
    }

    public boolean isExpanded(Object result) {
        return expandedResult == result;
    }

    public void append(char value) {
        if (query.length() < MAX_LENGTH && !Character.isISOControl(value)) query.append(value);
    }

    public void paste(String value) {
        if (value == null) return;
        for (int i = 0; i < value.length() && query.length() < MAX_LENGTH; i++) append(value.charAt(i));
    }

    public void backspace() {
        if (!query.isEmpty()) query.deleteCharAt(query.length() - 1);
    }

    public EscapeResult escape() {
        if (!query.isEmpty()) {
            clear();
            return EscapeResult.CLEARED;
        }
        blur();
        return EscapeResult.BLURRED;
    }

    public void clear() {
        query.setLength(0);
        expandedResult = null;
    }
}

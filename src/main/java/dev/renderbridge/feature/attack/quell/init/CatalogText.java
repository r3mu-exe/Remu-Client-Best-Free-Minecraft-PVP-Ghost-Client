package dev.renderbridge.feature.attack.quell.init;

import dev.renderbridge.util.ProtectedText;

/** Text bridge for source-ported Echo modules. */
public final class CatalogText {
    private CatalogText() { }

    public static CharSequence literal(String text) {
        return ProtectedText.salted(text);
    }
}

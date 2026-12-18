package dev.renderbridge.gui.zxzx.api.module;

import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.gui.GuiText;

public enum Category {
    COMBAT(GuiText.COMBAT, FeatureCategory.ATTACK),
    MOVEMENT(GuiText.MOVEMENT, FeatureCategory.CONTROL),
    RENDER(GuiText.RENDER, FeatureCategory.VISUAL),
    PLAYER(GuiText.PLAYER, FeatureCategory.AUTO),
    OTHER(GuiText.OTHER, FeatureCategory.WORLD),
    CLIENT(GuiText.CLIENT, FeatureCategory.INTERFACE),
    ARCHIVE(GuiText.OLD_MODULES, FeatureCategory.ARCHIVE);

    private final CharSequence label;
    private final FeatureCategory[] keys;

    Category(CharSequence label, FeatureCategory... keys) {
        this.label = label;
        this.keys = keys;
    }

    public CharSequence getLabel() {
        return label;
    }

    FeatureCategory[] keys() { return keys; }
}

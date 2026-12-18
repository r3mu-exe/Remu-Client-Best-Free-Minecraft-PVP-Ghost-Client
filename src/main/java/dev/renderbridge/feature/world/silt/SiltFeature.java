package dev.renderbridge.feature.world.silt;

import dev.renderbridge.config.SettingEntry;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;

abstract class SiltFeature extends Feature {
    SiltFeature(CharSequence name, CharSequence description, int key, FeatureCategory category) {
        super(name, description, key, category);
    }

    final <T extends SettingEntry<?>> T add(T setting) {
        addSetting(setting);
        return setting;
    }

    abstract void onTick();

    void onTickEnd() {
    }
}

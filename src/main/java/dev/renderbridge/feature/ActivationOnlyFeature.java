package dev.renderbridge.feature;

import dev.renderbridge.config.KeybindSettingEntry;

/** Contract for modules that use their own action key instead of a module toggle key. */
public interface ActivationOnlyFeature {
    KeybindSettingEntry getActivationKeySetting();
}

package dev.renderbridge.feature.attack.quell.settings;

import dev.renderbridge.config.KeybindSettingEntry;
import dev.renderbridge.config.SettingEntry;
import dev.renderbridge.feature.attack.quell.keyboard.InputKey;

/** Remu-backed representation of Echo's non-module key row. */
public final class KeybindSetting extends Setting {
    public final KeybindSettingEntry row;

    public KeybindSetting(CharSequence name, InputKey key) {
        row = new KeybindSettingEntry(name, key == null ? -1 : key.code(), false);
        row.setDescription(name);
    }

    public InputKey getKey() {
        int code = row.getKey();
        return code >= 0 && code <= 7 ? InputKey.fromMouseCode(code) : InputKey.fromCode(code);
    }

    public boolean isListeningForKey() {
        return row.isListening();
    }

    public void setKey(InputKey key) {
        row.setKey(key == null ? -1 : key.code());
    }

    public void setListeningForKey(boolean listening) {
        row.setListening(listening);
    }

    @Override
    public java.util.List<SettingEntry<?>> rows() {
        return java.util.List.of(row);
    }
}

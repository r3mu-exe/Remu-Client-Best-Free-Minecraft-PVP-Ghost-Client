package dev.renderbridge.feature.attack.quell.settings;

import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.config.SettingEntry;
import java.util.List;

public final class IntSetting extends Setting {
    public final NumberSettingEntry row;

    public IntSetting(CharSequence name, int value, int min, int max) {
        row = new NumberSettingEntry(name, min, max, value, 1);
        row.setDescription(name);
    }

    public IntSetting(CharSequence name, int value, int min, int max, CharSequence unit) {
        this(name, value, min, max);
    }

    public int getValue() {
        return row.getValueInt();
    }

    @Override
    public List<SettingEntry<?>> rows() {
        return List.of(row);
    }
}

package dev.renderbridge.config;

public class StringSettingEntry extends SettingEntry<StringSettingEntry> {
    public String value;

    public StringSettingEntry(CharSequence name, String defaultValue) {
        super(name);
        this.value = defaultValue;
    }

    public void setValue(String value) {
        this.value = value;
    }

    public String getValue() {
        return value;
    }
}


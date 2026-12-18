package dev.renderbridge.config;

import java.util.Arrays;
import java.util.List;

public final class ModeSettingEntry<T extends Enum<T>> extends SettingEntry<ModeSettingEntry<T>> {
    public int index;
    private final List<T> possibleValues;
    private final int originalValue;
    private int legacyIndex = -1;
    private int replacementIndex;

    public ModeSettingEntry(CharSequence name, T defaultValue, Class<T> type) {
        super(name);
        T[] values = type.getEnumConstants();
        this.possibleValues = Arrays.asList(values);
        this.index = this.possibleValues.indexOf(defaultValue);
        this.originalValue = this.index;
    }

    public T getMode() {
        // SAFETY FIX: Agar index range se bahar hai, to 0 return karo
        if (index < 0 || index >= possibleValues.size()) {
            index = 0;
        }
        return possibleValues.get(index);
    }

    public void setMode(T mode) {
        index = possibleValues.indexOf(mode);
    }

    public void setModeIndex(int mode) {
        if (legacyIndex >= 0 && mode == legacyIndex) mode = replacementIndex;
        // SAFETY FIX: Index set karte waqt bhi check karo
        if (mode >= 0 && mode < possibleValues.size()) {
            index = mode;
        } else {
            index = 0;
        }
    }

    public ModeSettingEntry<T> aliasSavedIndex(int retiredIndex, T replacement) {
        legacyIndex = retiredIndex;
        replacementIndex = possibleValues.indexOf(replacement);
        return this;
    }

    public void selectOption(int index) {
        if (index >= 0 && index < possibleValues.size()) this.index = index;
    }

    public int getModeIndex() {
        return index;
    }

    public int getOriginalValue() {
        return originalValue;
    }

    public void cycle() {
        if (index < possibleValues.size() - 1)
            index++;
        else index = 0;
    }

    public boolean isMode(T mode) {
        // SAFETY FIX: Yahan bhi check lagaya taake comparison me crash na ho
        if (index < 0 || index >= possibleValues.size()) return false;
        return index == possibleValues.indexOf(mode);
    }
}

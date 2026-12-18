package dev.renderbridge.feature.attack.quell.settings;

import dev.renderbridge.config.BooleanSettingEntry;
import dev.renderbridge.config.SettingEntry;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/** Multi-select setting adapted to Remu's individual persisted Boolean rows. */
public final class MultiChoiceSetting extends Setting {
    private final LinkedHashMap<CharSequence, BooleanSettingEntry> values = new LinkedHashMap<>();
    private boolean selectionMode;

    public MultiChoiceSetting(CharSequence label, CharSequence... options) {
        for (CharSequence option : options) values.put(option, new BooleanSettingEntry(option, false));
    }

    public MultiChoiceSetting(CharSequence label, Predicate<Object> visibleWhen, CharSequence... options) {
        this(label, options);
        setVisibilityPredicate(visibleWhen);
    }

    public MultiChoiceSetting selectionMode() { selectionMode = true; return this; }

    public void toggle(CharSequence option) { setSelected(option, !isSelected(option)); }
    public boolean isSelected(CharSequence option) {
        BooleanSettingEntry entry = find(option);
        return entry != null && entry.getValue();
    }
    public void setSelected(CharSequence option, boolean selected) {
        BooleanSettingEntry entry = find(option);
        if (entry != null) entry.setValue(selected);
    }
    public void replaceOptions(Map<? extends CharSequence, Boolean> options) {
        if (options == null) return;
        for (Map.Entry<? extends CharSequence, Boolean> entry : options.entrySet()) {
            BooleanSettingEntry row = find(entry.getKey());
            if (row != null) row.setValue(Boolean.TRUE.equals(entry.getValue()));
        }
    }
    public Map<CharSequence, Boolean> getOptions() {
        LinkedHashMap<CharSequence, Boolean> out = new LinkedHashMap<>();
        values.forEach((key, value) -> out.put(key, value.getValue()));
        return Collections.unmodifiableMap(out);
    }
    public Map<String, Boolean> toStringMap() {
        LinkedHashMap<String, Boolean> out = new LinkedHashMap<>();
        values.forEach((key, value) -> out.put(key.toString(), value.getValue()));
        return out;
    }
    public LinkedHashMap<CharSequence, Boolean> getMutableOptions() {
        LinkedHashMap<CharSequence, Boolean> out = new LinkedHashMap<>();
        values.forEach((key, value) -> out.put(key, value.getValue()));
        return out;
    }
    public boolean isSelectionMode() { return selectionMode; }
    public void setSelectionMode(boolean enabled) { selectionMode = enabled; }
    @Override public List<SettingEntry<?>> rows() { return new ArrayList<>(values.values()); }

    private BooleanSettingEntry find(CharSequence option) {
        for (Map.Entry<CharSequence, BooleanSettingEntry> entry : values.entrySet()) {
            if (same(entry.getKey(), option)) return entry.getValue();
        }
        return null;
    }
    private static boolean same(CharSequence first, CharSequence second) {
        if (first == second) return true;
        if (first == null || second == null || first.length() != second.length()) return false;
        for (int i = 0; i < first.length(); i++) if (first.charAt(i) != second.charAt(i)) return false;
        return true;
    }
}


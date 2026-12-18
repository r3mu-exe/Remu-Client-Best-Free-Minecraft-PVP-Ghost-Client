package dev.renderbridge.feature.attack.quell.settings;

import dev.renderbridge.feature.attack.quell.settings.list.RegistryEntryGroup;
import dev.renderbridge.feature.attack.quell.settings.list.SelectionState;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import dev.renderbridge.config.BooleanSettingEntry;
import dev.renderbridge.config.SettingEntry;
import dev.renderbridge.util.ProtectedText;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.util.Identifier;

public class RegistryListSetting<T> extends Setting {
    private final Supplier<Registry<T>> registry;
    private final Set<Identifier> selectedIds = new HashSet<>();
    private final CharSequence label;
    private final Map<Identifier, BooleanSettingEntry> controls = new LinkedHashMap<>();
    private RegistryPickerSettingEntry<T> picker;
    private boolean controlsBuilt;
    private long revision;
    /** Only the single picker is a UI row; per-entry controls exist solely for config persistence. */
    private Predicate<Object> visibleWhen = ignored -> true;

    public RegistryListSetting(CharSequence label, Registry<T> registry) {
        this(label, () -> registry);
    }

    public RegistryListSetting(CharSequence label, Supplier<Registry<T>> registry) {
        this.label = label;
        this.registry = registry;
    }

    public RegistryListSetting(CharSequence label, Registry<T> registry, Predicate<Object> visibleWhen) {
        this(label, () -> registry, visibleWhen);
    }

    public RegistryListSetting(CharSequence label, Supplier<Registry<T>> registry, Predicate<Object> visibleWhen) {
        this(label, registry);
        setVisibilityPredicate(visibleWhen);
    }

    public Registry<T> getRegistry() { return registry.get(); }

    public boolean isEntrySelected(T entry) {
        readControls();
        if (entry == null) return false;
        RegistryKey<T> key = getRegistry().getKey(entry).orElse(null);
        if (key == null) return false;
        return selectedIds.contains(key.getValue());
    }

    public boolean isIdSelected(Identifier id) { readControls(); return id != null && selectedIds.contains(id); }
    boolean containsId(Identifier id) { return id != null && selectedIds.contains(id); }
    void refreshSelection() { readControls(); }
    long revision() { return revision; }

    public void setEntrySelected(T entry, boolean selected) {
        if (entry == null) return;
        RegistryKey<T> key = getRegistry().getKey(entry).orElse(null);
        if (key == null) return;
        setIdSelected(key.getValue(), selected);
    }

    public void setIdSelected(Identifier id, boolean selected) {
        if (id == null) return;
        boolean changed = selected ? selectedIds.add(id) : selectedIds.remove(id);
        if (changed) notifyChanged();
    }

    public Set<Identifier> getSelectedIds() { readControls(); return Collections.unmodifiableSet(selectedIds); }

    public void replaceSelectedIds(Collection<Identifier> ids) {
        selectedIds.clear();
        if (ids != null) selectedIds.addAll(ids);
        notifyChanged();
    }

    public void setGroupSelected(RegistryEntryGroup<T> group, boolean selected) {
        readControls();
        if (group == null) return;
        Registry<T> currentRegistry = getRegistry();
        boolean changed = false;
        for (T entry : currentRegistry) {
            if (!group.matches(entry)) continue;
            RegistryKey<T> key = currentRegistry.getKey(entry).orElse(null);
            if (key == null) continue;
            Identifier id = key.getValue();
            if (selected ? selectedIds.add(id) : selectedIds.remove(id)) changed = true;
        }
        if (changed) notifyChanged();
    }

    public SelectionState getGroupState(RegistryEntryGroup<T> group) {
        readControls();
        if (group == null) return SelectionState.NONE;
        Registry<T> currentRegistry = getRegistry();
        List<T> matching = new ArrayList<>();
        for (T entry : currentRegistry) {
            if (group.matches(entry)) matching.add(entry);
        }
        if (matching.isEmpty()) return SelectionState.NONE;
        int selected = 0;
        for (T entry : matching) {
            RegistryKey<T> key = currentRegistry.getKey(entry).orElse(null);
            if (key != null && selectedIds.contains(key.getValue())) selected++;
        }
        if (selected == 0) return SelectionState.NONE;
        return selected == matching.size() ? SelectionState.ALL : SelectionState.PARTIAL;
    }

    public int getSelectedCount() { readControls(); return selectedIds.size(); }
    public List<RegistryEntryGroup<T>> getGroups() { return List.of(); }
    public Predicate<T> getEntryFilter() { return entry -> true; }
    public Function<T, String> getEntryLabel() { return Object::toString; }
    public Supplier<Registry<T>> getRegistrySupplier() { return registry; }

    public boolean isVisible() { return visibleWhen.test(this); }

    @Override
    public void setVisibilityPredicate(Predicate<Object> visible) {
        // Do not delegate to Setting: it would make the hidden backing controls visible and the
        // floating-panel GUI would render one switch for every item/block in the registry.
        visibleWhen = visible == null ? ignored -> true : visible;
        if (picker != null) picker.setVisible(this::isVisible);
    }

    @Override
    public List<SettingEntry<?>> rows() {
        if (!controlsBuilt) {
            for (T entry : getRegistry()) {
                if (!getEntryFilter().test(entry)) continue;
                Identifier id = getRegistry().getId(entry);
                BooleanSettingEntry control = new BooleanSettingEntry(
                    ProtectedText.encode(getEntryLabel().apply(entry)), selectedIds.contains(id));
                control.setConfigKey(ProtectedText.encode(id.toString()));
                control.setDescription(label);
                // Kept as the persisted value, but edited through the single searchable picker.
                control.setVisible(() -> false);
                controls.put(id, control);
            }
            picker = new RegistryPickerSettingEntry<>(label, this);
            picker.setDescription(label);
            picker.setVisible(this::isVisible);
            controlsBuilt = true;
        }
        List<SettingEntry<?>> rows = new ArrayList<>(controls.values());
        rows.add(picker);
        return rows;
    }

    private void readControls() {
        for (var item : controls.entrySet()) {
            if (item.getValue().getValue()) selectedIds.add(item.getKey());
            else selectedIds.remove(item.getKey());
        }
    }

    private void notifyChanged() {
        for (var item : controls.entrySet()) {
            item.getValue().setValue(selectedIds.contains(item.getKey()));
        }
        revision++;
    }

}

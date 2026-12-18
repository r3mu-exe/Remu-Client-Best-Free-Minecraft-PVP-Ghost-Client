package dev.renderbridge.feature.attack.quell.settings;

import dev.renderbridge.config.SettingEntry;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.util.Identifier;

public final class RegistryPickerSettingEntry<T> extends SettingEntry<RegistryPickerSettingEntry<T>> {
    public record Option<T>(T value, Identifier id, CharSequence label) {}
    private final RegistryListSetting<T> owner;
    private List<Option<T>> cached = List.of();
    private long cachedRevision = Long.MIN_VALUE;

    RegistryPickerSettingEntry(CharSequence name, RegistryListSetting<T> owner) {
        super(name);
        this.owner = owner;
    }

    public List<Option<T>> options() {
        owner.refreshSelection();
        if (cachedRevision == owner.revision()) return cached;
        List<Option<T>> result = new ArrayList<>();
        for (T value : owner.getRegistry()) {
            if (!owner.getEntryFilter().test(value)) continue;
            Identifier id = owner.getRegistry().getId(value);
            result.add(new Option<>(value, id, owner.getEntryLabel().apply(value)));
        }
        result.sort(Comparator.<Option<T>, Boolean>comparing(option -> !owner.containsId(option.id()))
                .thenComparing(option -> option.label().toString(), String.CASE_INSENSITIVE_ORDER));
        cached = List.copyOf(result);
        cachedRevision = owner.revision();
        return cached;
    }

    public boolean selected(Option<T> option) { return owner.isIdSelected(option.id()); }
    public void toggle(Option<T> option) { owner.setIdSelected(option.id(), !selected(option)); }
    public int selectedCount() { return owner.getSelectedCount(); }
}

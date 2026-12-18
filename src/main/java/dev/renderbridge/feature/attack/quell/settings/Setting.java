package dev.renderbridge.feature.attack.quell.settings;
import dev.renderbridge.config.SettingEntry;
import java.util.List;
import java.util.function.Predicate;
public abstract class Setting {
    public abstract List<SettingEntry<?>> rows();
    public void setVisibilityPredicate(Predicate<Object> visible) { for(var row:rows()) row.setVisible(() -> visible.test(this)); }
    public void description(CharSequence description) { for(var row:rows()) row.setDescription(description); }
    /** Echo's GUI grouping label maps to Remu's per-row descriptive tooltip. */
    public void tooltip(CharSequence tooltip) { description(tooltip); }
}

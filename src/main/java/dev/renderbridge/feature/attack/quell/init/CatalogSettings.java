package dev.renderbridge.feature.attack.quell.init;
public final class CatalogSettings {
    public static void append(dev.renderbridge.feature.attack.quell.modules.Module module,
                               dev.renderbridge.feature.attack.quell.settings.Setting setting) {
        module.settings.add(setting);
    }

    /** Adds one plain GUI/config row without inventing a second wrapper setting. */
    public static void append(dev.renderbridge.feature.attack.quell.modules.Module module,
                               dev.renderbridge.config.SettingEntry<?> row) {
        module.settings.add(new dev.renderbridge.feature.attack.quell.settings.Setting() {
            @Override
            public java.util.List<dev.renderbridge.config.SettingEntry<?>> rows() {
                return java.util.List.of(row);
            }
        });
    }
}

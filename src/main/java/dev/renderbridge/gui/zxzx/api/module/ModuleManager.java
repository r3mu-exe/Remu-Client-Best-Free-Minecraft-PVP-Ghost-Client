package dev.renderbridge.gui.zxzx.api.module;

import dev.renderbridge.engine.DynamicLightingEngine;
import dev.renderbridge.feature.FeatureCategory;

import java.util.Arrays;
import java.util.List;

public final class ModuleManager {
    private static final ModuleManager INSTANCE = new ModuleManager();

    public static ModuleManager getInstance() { return INSTANCE; }

    public List<Module> getModules(Category category) {
        var registry = DynamicLightingEngine.INSTANCE.getFeatureRegistry();
        if (category == Category.ARCHIVE) {
            return registry.getModules().stream()
                .filter(feature -> feature.getCategory() == FeatureCategory.ARCHIVE)
                .map(Module::new).toList();
        }
        return Arrays.stream(category.keys()).flatMap(key -> registry.getModulesInCategory(key).stream())
            .filter(feature -> !(feature instanceof dev.renderbridge.feature.client.AudioCueFeature))
            .map(Module::new).toList();
    }

    public List<Category> categories() {
        return List.of(Category.values());
    }

    private ModuleManager() {}
}

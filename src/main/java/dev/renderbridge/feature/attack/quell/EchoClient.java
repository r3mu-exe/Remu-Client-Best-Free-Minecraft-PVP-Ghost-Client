package dev.renderbridge.feature.attack.quell;
public final class EchoClient {
    public static final class ModuleManager {
        public static <T extends dev.renderbridge.feature.Feature> T findFeature(Class<T> type) {
            var engine = dev.renderbridge.engine.DynamicLightingEngine.INSTANCE;
            return engine == null || engine.getFeatureRegistry() == null ? null : engine.getFeatureRegistry().getModule(type);
        }
    }
}

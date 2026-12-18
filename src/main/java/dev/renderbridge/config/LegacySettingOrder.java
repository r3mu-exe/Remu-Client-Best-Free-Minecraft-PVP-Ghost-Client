package dev.renderbridge.config;

import java.util.ArrayList;
import java.util.List;

/**
 * Legacy (position-keyed) config order for a module whose settings have changed shape.
 *
 * <p>Old config files store a setting's index instead of its name, so a module that
 * reorders, retires or adds settings has to tell the loader where each setting used to
 * sit. The settings the registry appends later (the module keybind) have always kept
 * the last slot, so brand-new settings can be parked behind them.
 */
public final class LegacySettingOrder {

    private LegacySettingOrder() {}

    /**
     * @param historical   every setting in the order old configs stored it, including
     *                     settings the module no longer exposes
     * @param live         the module's current settings; anything missing from
     *                     {@code historical} is appended in declaration order
     * @param afterKeybind new settings that must sit behind the settings the registry
     *                     appends, so the module keybind keeps its old index
     */
    public static List<SettingEntry<?>> build(List<SettingEntry<?>> historical,
                                              List<SettingEntry<?>> live,
                                              List<SettingEntry<?>> afterKeybind) {
        List<SettingEntry<?>> order = new ArrayList<>(historical);
        for (SettingEntry<?> setting : live) {
            if (afterKeybind.contains(setting)) continue;
            if (!order.contains(setting)) order.add(setting);
        }
        order.addAll(afterKeybind);
        return order;
    }
}

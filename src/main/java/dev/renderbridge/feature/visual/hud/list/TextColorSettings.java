package dev.renderbridge.feature.visual.hud.list;

import dev.renderbridge.config.ColorSettingEntry;
import dev.renderbridge.config.ModeSettingEntry;
import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.config.SettingEntry;
import dev.renderbridge.gui.kit.Colors;
import dev.renderbridge.gui.kit.Theme;

import java.util.List;

public final class TextColorSettings {
    private static final int DEFAULT_RED = 0xFF656F;
    private static final float WAVE_LENGTH = 120f;
    private static final float WAVE_SECONDS = 2f;
    private static final long ORIGIN = System.nanoTime();

    private enum Mode { Accent, Solid, Gradient }

    private final ModeSettingEntry<Mode> mode = new ModeSettingEntry<>("Color mode", Mode.Accent, Mode.class)
        .setDescription("Use the theme accent, a solid color, or a moving two-color gradient.");
    private final ColorSettingEntry primary = color("Text color", DEFAULT_RED);
    private final ColorSettingEntry secondary = color("Secondary color", 0xB7CCE8);

    public TextColorSettings() {
        primary.visibleWhen(() -> mode.getMode() != Mode.Accent);
        secondary.visibleWhen(() -> mode.getMode() == Mode.Gradient);
        channelVisibility(primary, () -> mode.getMode() != Mode.Accent);
        channelVisibility(secondary, () -> mode.getMode() == Mode.Gradient);
    }

    public List<SettingEntry<?>> settings() {
        return List.of(mode, primary, primary.red(), primary.green(), primary.blue(),
            secondary, secondary.red(), secondary.green(), secondary.blue());
    }

    public Text.ColorAt colorAt(float scale) {
        if (mode.getMode() == Mode.Accent) {
            int accent = Theme.accentRgb() == Theme.DEFAULT_ACCENT
                ? Colors.opaque(DEFAULT_RED) : Theme.ACCENT;
            return x -> accent;
        }
        int primaryColor = Colors.opaque(primary.getColor());
        if (mode.getMode() != Mode.Gradient) return x -> primaryColor;
        int secondaryColor = Colors.opaque(secondary.getColor());
        float phase = (System.nanoTime() - ORIGIN) / 1_000_000_000f / WAVE_SECONDS;
        float length = WAVE_LENGTH * scale;
        return x -> {
            float wave = (x / length - phase) % 1f;
            if (wave < 0f) wave += 1f;
            return Colors.lerp(primaryColor, secondaryColor, wave < 0.5f ? wave * 2f : 2f - wave * 2f);
        };
    }

    private static ColorSettingEntry color(String name, int rgb) {
        return new ColorSettingEntry(name,
            new NumberSettingEntry(name + " red", 0, 255, Colors.red(rgb), 1),
            new NumberSettingEntry(name + " green", 0, 255, Colors.green(rgb), 1),
            new NumberSettingEntry(name + " blue", 0, 255, Colors.blue(rgb), 1));
    }

    private static void channelVisibility(ColorSettingEntry color, java.util.function.BooleanSupplier active) {
        var visible = ColorSettingEntry.channelsVisible(active);
        color.red().setVisible(visible);
        color.green().setVisible(visible);
        color.blue().setVisible(visible);
    }
}

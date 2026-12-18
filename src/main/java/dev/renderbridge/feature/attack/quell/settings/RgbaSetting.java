package dev.renderbridge.feature.attack.quell.settings;

import dev.renderbridge.config.ColorSettingEntry;
import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.config.SettingEntry;
import java.util.List;

public final class RgbaSetting extends Setting {
    public final NumberSettingEntry red;
    public final NumberSettingEntry green;
    public final NumberSettingEntry blue;
    public final NumberSettingEntry alpha;
    public final ColorSettingEntry picker;

    public RgbaSetting(CharSequence name, CharSequence alphaName, int argb) {
        red = channel(name, (argb >>> 16) & 255);
        green = channel(name, (argb >>> 8) & 255);
        blue = channel(name, argb & 255);
        alpha = new NumberSettingEntry(alphaName, 0, 255, (argb >>> 24) & 255, 1);
        picker = new ColorSettingEntry(name, red, green, blue);
        red.setVisible(ColorSettingEntry.channelsVisible());
        green.setVisible(ColorSettingEntry.channelsVisible());
        blue.setVisible(ColorSettingEntry.channelsVisible());
    }

    private static NumberSettingEntry channel(CharSequence name, int value) {
        NumberSettingEntry row = new NumberSettingEntry(name, 0, 255, value, 1);
        row.setDescription(name);
        return row;
    }

    @Override public void description(CharSequence text) {
        picker.setDescription(text);
        red.setDescription(text);
        green.setDescription(text);
        blue.setDescription(text);
        alpha.setDescription(text);
    }

    public int getArgb() {
        return (alpha.getValueInt() & 255) << 24 | (red.getValueInt() & 255) << 16
                | (green.getValueInt() & 255) << 8 | (blue.getValueInt() & 255);
    }

    public int getAlpha() { return alpha.getValueInt(); }

    @Override public List<SettingEntry<?>> rows() {
        return List.of(red, green, blue, alpha, picker);
    }
}

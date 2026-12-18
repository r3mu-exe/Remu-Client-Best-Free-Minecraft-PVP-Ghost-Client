package dev.renderbridge.gui.zxzx.api.module.setting;

import java.awt.*;
import java.util.function.Supplier;

public class ColorSetting extends Setting<Color> {
    public ColorSetting(CharSequence name) {
        super(name);
    }

    public boolean supportsAlpha() { return true; }

    @Override
    public ColorSetting value(Color value) {
        setValue(value);
        return this;
    }

    @Override
    public void setValue(Color value) {
        if (sameValue(value)) return;
        super.setValue(value);
        runAction();
    }

    @Override
    public ColorSetting setVisible(Supplier<Boolean> condition) {
        return (ColorSetting) super.setVisible(condition);
    }

    @Override
    public ColorSetting onAction(Runnable action) {
        return (ColorSetting) super.onAction(action);
    }
}

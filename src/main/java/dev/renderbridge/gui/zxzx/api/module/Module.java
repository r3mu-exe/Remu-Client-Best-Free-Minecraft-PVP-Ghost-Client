package dev.renderbridge.gui.zxzx.api.module;

import dev.renderbridge.config.*;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.gui.GuiScreenFactory;
import dev.renderbridge.gui.GuiVariant;
import dev.renderbridge.feature.client.GlowOverlayFeature;
import dev.renderbridge.gui.zxzx.api.module.setting.*;
import dev.renderbridge.gui.zxzx.client.ui.theme.ThemeEditor;
import dev.renderbridge.gui.zxzx.client.services.ClickSounds;
import dev.renderbridge.util.CharSequences;
import dev.renderbridge.util.ProtectedText;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Adapts Remu settings to the reference widgets without a second copy of their values. */
public final class Module {
    private final Feature source;
    private final List<Setting<?>> settings = new ArrayList<>();

    public Module(Feature source) {
        this.source = source;
        if (source instanceof dev.renderbridge.feature.client.GlowOptionsFeature) {
            var open = new RunSetting(dev.renderbridge.gui.GuiText.OPEN_CONFIGS).value(this::openConfigs);
            open.setDescription(dev.renderbridge.gui.GuiText.OPEN_CONFIGS_HINT);
            settings.add(open);
            return;
        }
        if (source instanceof GlowOverlayFeature) {
            var theme = new RunSetting(dev.renderbridge.gui.GuiText.CUSTOMIZE_COLORS).value(() -> {
                ThemeEditor editor = ThemeEditor.getInstance();
                editor.setOpen(!editor.isOpen());
            });
            theme.setDescription(dev.renderbridge.gui.GuiText.CUSTOMIZE_COLORS_HINT);
            settings.add(theme);
        }
        for (SettingEntry<?> entry : source.getSettings()) {
            if (entry == GlowOverlayFeature.guiVariant || entry == GlowOverlayFeature.clickGuiTheme
                    || entry == GlowOverlayFeature.roundedCorners || entry == GlowOverlayFeature.roundQuads
                    || entry == GlowOverlayFeature.alphaWindow) continue;
            CharSequence name = entry.getName();
            if (entry instanceof RangeSettingEntry range) {
                add(rangeSlider(CharSequences.concat(name, " min"), range, false), entry);
                add(rangeSlider(CharSequences.concat(name, " max"), range, true), entry);
                continue;
            }
            Setting<?> widget = switch (entry) {
                case BooleanSettingEntry toggle -> new BooleanSetting(name) {
                    @Override public Boolean getValue() { return toggle.getValue(); }
                    @Override public void setValue(Boolean value) { toggle.setValue(value); }
                };
                case NumberSettingEntry number -> new SliderSetting(name) {
                    @Override public float getMin() { return (float) number.getMin(); }
                    @Override public Float getValue() { return number.getValueFloat(); }
                    @Override public void setValue(Float value) { number.setValue(value); }
                }.range((float) number.getMin(), (float) number.getMax()).step((float) number.getIncrement());
                case ModeSettingEntry<?> mode -> mode(name, mode);
                case ChoiceSettingEntry choice -> new ModeSetting(name) {
                    @Override public CharSequence getValue() { return choice.selected(); }
                    @Override public void setValue(CharSequence value) {
                        int index = indexOf(value);
                        if (index >= 0) choice.select(index);
                    }
                }.values(choice.options());
                case KeybindSettingEntry bind when !bind.isModuleKey() -> new BindSetting(name) {
                    @Override public Integer getValue() { return bind.getKey(); }
                    @Override public void setValue(Integer value) { bind.setKey(value == -999 ? -1 : value); }
                };
                case ColorSettingEntry colour -> new ColorSetting(name) {
                    @Override public boolean supportsAlpha() { return false; }
                    @Override public Color getValue() { return new Color(colour.getColor()); }
                    @Override public void setValue(Color value) { colour.setColor(value.getRGB()); }
                };
                case SelectionSettingEntry selection -> new MultiBooleanSetting(name).value(
                    java.util.stream.IntStream.range(0, selection.labels().size()).mapToObj(index ->
                        new BooleanSetting(selection.labels().get(index)) {
                            @Override public Boolean getValue() { return selection.isSelected(index); }
                            @Override public void setValue(Boolean value) { selection.setSelected(index, value); }
                        }).toArray(BooleanSetting[]::new));
                default -> null;
            };
            if (widget != null) add(widget, entry);
        }
    }

    private void add(Setting<?> widget, SettingEntry<?> entry) {
        widget.setVisible(entry::isVisible);
        widget.setDescription(entry.getDescription());
        settings.add(widget);
    }

    private static SliderSetting rangeSlider(CharSequence name, RangeSettingEntry range, boolean upper) {
        return new SliderSetting(name) {
            @Override public Float getValue() {
                return (float) (upper ? range.getMaxValue() : range.getMinValue());
            }
            @Override public void setValue(Float value) {
                if (upper) range.setMaxValue(value);
                else range.setMinValue(value);
            }
        }.range((float) range.getMin(), (float) range.getMax()).step((float) range.getIncrement());
    }

    private static ModeSetting mode(CharSequence name, ModeSettingEntry<?> mode) {
        Enum<?>[] constants = mode.getMode().getDeclaringClass().getEnumConstants();
        CharSequence[] labels = Arrays.stream(constants).map(value ->
            value instanceof GuiVariant variant ? variant.label : ProtectedText.encode(value.toString()))
            .toArray(CharSequence[]::new);
        return new ModeSetting(name) {
            @Override public CharSequence getValue() { return labels[mode.getMode().ordinal()]; }
            @Override public void setValue(CharSequence value) {
                int index = indexOf(value);
                if (index < 0) return;
                if (mode == GlowOverlayFeature.guiVariant) {
                    GuiScreenFactory.switchTo(GuiVariant.values()[index], true);
                } else {
                    mode.selectOption(index);
                }
            }
        }.values(labels);
    }

    public CharSequence getName() { return source.getName(); }
    public CharSequence getDescription() {
        CharSequence description = source.getDescription();
        return description == null ? "" : description;
    }
    public boolean isEnabled() { return source.isEnabled(); }
    public void toggle() {
        if (source instanceof dev.renderbridge.feature.client.GlowOptionsFeature) {
            openConfigs();
            return;
        }
        boolean previous = source.isEnabled();
        source.toggle();
        if (previous != source.isEnabled()) ClickSounds.play(source.isEnabled());
    }

    private void openConfigs() {
        if (net.minecraft.client.MinecraftClient.getInstance().currentScreen
                instanceof dev.renderbridge.gui.zxzx.client.ui.clickgui.ScreenClickGUI screen) {
            screen.openConfigs();
        }
    }
    public int getBind() { return source.getKey(); }
    public void setBind(int bind) { source.setKey(bind == -999 ? -1 : bind); }
    public List<Setting<?>> getSettings() { return settings; }
}

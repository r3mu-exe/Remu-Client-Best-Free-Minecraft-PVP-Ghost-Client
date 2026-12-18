package dev.renderbridge.gui.zxzx.client.ui.clickgui.module;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import dev.renderbridge.gui.zxzx.api.module.setting.Setting;
import dev.renderbridge.gui.zxzx.api.utils.animation.AnimationUtil;
import dev.renderbridge.gui.zxzx.client.ui.UIComponent;

@Getter
@RequiredArgsConstructor
public abstract class SettingComponent extends UIComponent {
    private final Setting<?> setting;
    private final AnimationUtil visibleAnimation = new AnimationUtil();

    public void updateHeight(float value) {
        setHeight(scaled(value));
    }
}

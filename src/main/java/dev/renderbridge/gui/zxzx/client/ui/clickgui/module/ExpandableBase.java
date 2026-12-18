package dev.renderbridge.gui.zxzx.client.ui.clickgui.module;

import lombok.Getter;
import lombok.Setter;
import dev.renderbridge.gui.zxzx.api.utils.animation.AnimationUtil;
import dev.renderbridge.gui.zxzx.api.utils.animation.Easing;

@Getter
public abstract class ExpandableBase {
    private final AnimationUtil openAnimation = new AnimationUtil();
    @Setter
    private boolean open = false;

    public void updateOpen() {
        openAnimation.update();

        double target = open ? 1.0 : 0.0;
        long duration = open ? 210 : 160;

        Easing easing = open ? Easing.QUINT_OUT : Easing.CUBIC_OUT;

        openAnimation.run(target, duration, easing);
    }

    public void toggleOpen() {
        open = !open;
    }
}

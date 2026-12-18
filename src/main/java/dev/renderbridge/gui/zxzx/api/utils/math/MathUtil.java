package dev.renderbridge.gui.zxzx.api.utils.math;

import lombok.experimental.UtilityClass;

import dev.renderbridge.gui.zxzx.api.system.interfaces.QuickImports;

import java.math.BigDecimal;
import java.math.RoundingMode;

@UtilityClass
public class MathUtil implements QuickImports {
    public double interpolate(double start, double end, double delta) {
        return start + (end - start) * delta;
    }

    public float interpolate(float start, float end, float delta) {
        return start + (end - start) * delta;
    }

    public int interpolate(int oldValue, int newValue, float interpolationValue) {
        return (int)(oldValue + (newValue - oldValue) * interpolationValue);
    }

    public double round(double value, double step) {
        double v = (double) Math.round(value / step) * step;
        BigDecimal bd = new BigDecimal(v);
        bd = bd.setScale(2, RoundingMode.HALF_UP);
        return bd.doubleValue();
    }

    public float round(float value, float step) {
        double v = (double) Math.round(value / step) * step;
        BigDecimal bd = new BigDecimal(v);
        bd = bd.setScale(2, RoundingMode.HALF_UP);
        return bd.floatValue();
    }

}

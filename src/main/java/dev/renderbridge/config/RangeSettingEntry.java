package dev.renderbridge.config;

import java.util.Random;

public class RangeSettingEntry extends SettingEntry<RangeSettingEntry> {
    private final double min, max;
    private final double increment;
    private final double originalMinValue, originalMaxValue;
    private double minValue;
    private double maxValue;

    public RangeSettingEntry(CharSequence name, double min, double max, double increment, double defaultMin, double defaultMax) {
        super(name);
        this.min = min;
        this.max = max;
        this.increment = increment;
        this.minValue = defaultMin;
        this.maxValue = defaultMax;
        this.originalMinValue = defaultMin;
        this.originalMaxValue = defaultMax;
    }

    public int getMinInt() {
        return (int) minValue;
    }

    public float getMinFloat() {
        return (float) minValue;
    }

    public long getMinLong() {
        return (long) minValue;
    }

    public int getMaxInt() {
        return (int) maxValue;
    }

    public float getMaxFloat() {
        return (float) maxValue;
    }

    public long getMaxLong() {
        return (long) maxValue;
    }

    public double getMin() {
        return min;
    }

    public double getMax() {
        return max;
    }

    public double getMinValue() {
        return minValue;
    }

    public double getMaxValue() {
        return maxValue;
    }

    public double getOriginalMinValue() {
        return originalMinValue;
    }

    public double getOriginalMaxValue() {
        return originalMaxValue;
    }

    public double getIncrement() {
        return increment;
    }

    public double getRandomValue() {
        if(getMaxValue() > getMinValue())
            return new Random().nextDouble(getMinValue(), getMaxValue());
        else return getMinValue();
    }

    public int getRandomValueInt() {
        if(getMaxValue() > getMinValue())
            return new Random().nextInt(getMinInt(), getMaxInt());
        else return getMinInt();
    }

    public float getRandomValueFloat() {
        if(getMaxValue() > getMinValue())
            return new Random().nextFloat(getMinFloat(), getMaxFloat());
        else return getMinFloat();
    }

    public long getRandomValueLong() {
        if(getMaxValue() > getMinValue())
            return new Random().nextLong(getMinLong(), getMaxLong());
        else return getMinLong();
    }

    public void setMinValue(double value) {
        double clamped = Math.max(this.min, Math.min(this.max, value));
        double steps = Math.round((clamped - this.min) / this.increment);
        this.minValue = this.min + (steps * this.increment);
        this.minValue = Math.max(this.min, Math.min(this.max, this.minValue));
    }

    public void setMaxValue(double value) {
        double clamped = Math.max(this.min, Math.min(this.max, value));
        double steps = Math.round((clamped - this.min) / this.increment);
        this.maxValue = this.min + (steps * this.increment);
        this.maxValue = Math.max(this.min, Math.min(this.max, this.maxValue));
    }
}


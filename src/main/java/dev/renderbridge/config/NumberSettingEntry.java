package dev.renderbridge.config;

import java.util.function.DoubleSupplier;

public final class NumberSettingEntry extends SettingEntry<NumberSettingEntry> {
	
	private double min;
	
	private double max;
	private double value;
	
	private double increment;
	private boolean allowOutOfRange;

	/**
	 * Optional lower bound that moves with another setting — a slider whose range
	 * depends on a mode. Read on every access, so the bound is never stale.
	 */
	private DoubleSupplier movingMin;
	
	private final double originalValue;

	public NumberSettingEntry(CharSequence name, double min, double max, double value, double increment) {
		super(name);
		this.min = min;
		this.max = max;
		this.value = value;
		this.increment = increment;
		this.originalValue = value;
	}

	public double getValue() {
		// A bound that moved (Manual mode) applies to reads as well, so a value the
		// user set while the other mode was active can never come out below it.
		return movingMin == null ? value : Math.max(getMin(), value);
	}

	public double getOriginalValue() {
		return originalValue;
	}

	public double getIncrement() {
		return increment;
	}

	/**
	 * Makes the lower bound follow another setting — for example "1 while Manual
	 * mode is selected". The slider, the stored value and the value the modules read
	 * all see the bound that is in force right now.
	 */
	public NumberSettingEntry setMin(DoubleSupplier movingMin) {
		this.movingMin = movingMin;
		return this;
	}

	public double getMin() {
		return movingMin == null ? min : Math.max(min, movingMin.getAsDouble());
	}

	public double getMax() {
		return max;
	}

	public int getValueInt() {
		return (int) getValue();
	}

	public float getValueFloat() {
		return (float) getValue();
	}

	public long getValueLong() {
		return (long) getValue();
	}

	/** Keep slider bounds while accepting typed or stored values beyond those bounds. */
	public void setAllowOutOfRange(boolean allowOutOfRange) {
		this.allowOutOfRange = allowOutOfRange;
	}

	public void setValue(double value) {
		double lower = getMin();
		if (allowOutOfRange && Double.isFinite(value)) {
			this.value = lower + Math.round((value - lower) / increment) * increment;
			return;
		}
		double clamped = Math.max(lower, Math.min(this.max, value));
		double steps = Math.round((clamped - lower) / this.increment);
		this.value = lower + (steps * this.increment);
		this.value = Math.max(lower, Math.min(this.max, this.value));
	}
}


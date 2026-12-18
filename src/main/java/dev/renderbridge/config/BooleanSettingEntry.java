package dev.renderbridge.config;

public final class BooleanSettingEntry extends SettingEntry<BooleanSettingEntry> {
	private boolean value;
	private final boolean originalValue;

	public BooleanSettingEntry(CharSequence name, boolean value) {
		super(name);
		this.value = value;
		this.originalValue = value;
	}

	public void toggle() {
		setValue(!value);
	}

	public void setValue(boolean value) {
		this.value = value;
	}

	public boolean getOriginalValue() {
		return originalValue;
	}

	public boolean getValue() {
		return value;
	}
}


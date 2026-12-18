package dev.renderbridge.config;

public final class KeybindSettingEntry extends SettingEntry<KeybindSettingEntry> {
	private int keyCode;
	private boolean listening;
	private final boolean moduleKey;
	private final int originalKey;

	public KeybindSettingEntry(CharSequence name, int key, boolean moduleKey) {
		super(name);
		this.keyCode = key;
		this.originalKey = key;
		this.moduleKey = moduleKey;
	}

	public boolean isModuleKey() {
		return moduleKey;
	}

	public boolean isListening() {
		return listening;
	}

	public int getOriginalKey() {
		return originalKey;
	}

	public void setListening(boolean listening) {
		this.listening = listening;
	}

	public int getKey() {
		return keyCode;
	}

	public void setKey(int key) {
		this.keyCode = key;
	}

    public void toggleListening() {
		this.listening = !listening;
	}
}


package dev.renderbridge.config;

import dev.renderbridge.util.ProtectedText;

import java.util.function.BooleanSupplier;

public abstract class SettingEntry<T extends SettingEntry<T>> {
	private CharSequence name;
	public CharSequence description;
	private boolean visible = true;
	private BooleanSupplier visibility;

	/**
	 * Key this setting is persisted under, when it differs from the display name.
	 * Configs (main + profiles) store settings by name, so renaming a setting would
	 * silently reset the user's saved value. A renamed setting keeps its old name
	 * here and only its label changes.
	 */
	private CharSequence configKey;

	public SettingEntry(CharSequence name) {
		// Per-launch salt, exactly like a module's own name (Feature's constructor). It changes
		// only the byte[] this instance holds, so the deterministic ciphertext of the row's name -
		// which is what a memory scanner greps for (encoding #4) - never sits in the heap for the
		// session. Every decode path is salt-aware, and raw() still returns the same encoded key,
		// so ConfigStore/ProfileStore keep writing (and reading) the keys they always did: this is
		// not a config-format change.
		this.name = ProtectedText.salted(name);
	}

	public void setName(CharSequence name) {
		this.name = ProtectedText.salted(name);
	}

	public CharSequence getName() {
		return name;
	}

	/**
	 * Pins the persisted key of this setting to the name it used to have, so a
	 * display rename does not move the value in existing configs.
	 *
	 * @param key the setting's previous name, encrypted like any other name
	 */
	public T setConfigKey(CharSequence key) {
		this.configKey = key == null ? null : ProtectedText.salted(key);
		//noinspection unchecked
		return (T) this;
	}

	/** PUA-encoded key used by ConfigStore / ProfileStore for this setting. */
	public String configKey() {
		return ProtectedText.raw(configKey == null ? name : configKey);
	}

	public CharSequence getDescription() {
		return description;
	}

	public T setDescription(CharSequence desc) {
		this.description = desc;
		//noinspection unchecked
		return (T) this;
	}

	public boolean isVisible() {
		return visible && (visibility == null || visibility.getAsBoolean());
	}

	public T setVisible(boolean visible) {
		this.visible = visible;
		//noinspection unchecked
		return (T) this;
	}

	public T setVisible(BooleanSupplier visibility) {
		this.visibility = visibility;
		//noinspection unchecked
		return (T) this;
	}

	/** Adds a host-controlled visibility gate without discarding this row's own predicate. */
	public T andVisible(BooleanSupplier gate) {
		BooleanSupplier previous = this.visibility;
		this.visibility = () -> gate.getAsBoolean() && (previous == null || previous.getAsBoolean());
		//noinspection unchecked
		return (T) this;
	}
}


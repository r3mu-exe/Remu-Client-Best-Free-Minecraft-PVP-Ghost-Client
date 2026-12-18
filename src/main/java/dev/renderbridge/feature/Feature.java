package dev.renderbridge.feature;

import dev.renderbridge.engine.DynamicLightingEngine;
import dev.renderbridge.event.EventDispatcher;
import dev.renderbridge.config.KeybindSettingEntry;
import dev.renderbridge.config.SettingEntry;
import dev.renderbridge.util.ProtectedText;

import net.minecraft.client.MinecraftClient;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public abstract class Feature implements Serializable {
	private final List<SettingEntry<?>> settings = new ArrayList<>();
	public final EventDispatcher eventBus = DynamicLightingEngine.INSTANCE.eventBus;
	protected MinecraftClient mc = MinecraftClient.getInstance();
	private CharSequence name;
	private CharSequence description;
	private boolean enabled;
	private boolean hidden;
	private int key;
	private FeatureCategory category;

	public Feature(CharSequence name, CharSequence description, int key, FeatureCategory category) {
		// Per-launch salt: randomizes the in-heap ciphertext of every module's
		// name/description so the deterministic raw ciphertext can never be
		// matched by a memory scanner. All decode paths are salt-aware.
		this.name = ProtectedText.salted(name);
		this.description = description == null ? null : ProtectedText.salted(description);
		this.enabled = false;
		this.key = key;
		this.category = category;
	}

	public void toggle() {
		enabled = !enabled;
		if (enabled)
			onEnable();
		else onDisable();
	}

	public CharSequence getName() {
		return name;
	}

	/** Optional live detail shown by the enabled-module HUD. */
	public CharSequence getHudInfo() {
		return "";
	}

	/**
	 * A hidden module stays in the registry but is never shown (GUI, arraylist) and
	 * never gets a keybind. Merging two modules into one needs this: configs address
	 * modules by their position in the list, so an entry can be retired, not removed.
	 */
	public boolean isHidden() {
		return hidden;
	}

	public Feature setHidden(boolean hidden) {
		this.hidden = hidden;
		return this;
	}

	public boolean isEnabled() {
		return enabled;
	}

	/** The user's stored choice, excluding a temporary dependency hold. */
	public boolean isEnabledForConfig() {
		return isEnabled();
	}

	public CharSequence getDescription() {
		return description;
	}

	public int getKey() {
		return key;
	}

	public FeatureCategory getCategory() {
		return category;
	}

	public void setCategory(FeatureCategory category) {
		this.category = category;
	}

	public void setName(CharSequence name) {
		this.name = ProtectedText.salted(name);
	}

	public void setDescription(CharSequence description) {
		this.description = description;
	}

	/**
	 * Sets this module's own keybind.
	 *
	 * <p>It writes the registry's module-keybind setting as well, because <b>that setting, not this
	 * field, is what both stores serialize</b>: {@code ConfigStore.buildJson} and
	 * {@code ProfileStore.saveProfile} write {@code KeybindSettingEntry.getKey()}, and their load
	 * paths copy the file's value back into this field. The sidebar layout's keybind row and the
	 * interface's own key chip both come through here - {@code ModuleMenu}'s row calls this method
	 * and {@code SidebarSettingsScreen.setOpenKey} does too, and neither touches the setting (the
	 * module window deliberately skips the synthetic row). Leaving the setting behind made the
	 * saved file record the value the setting had when the module was constructed: the bind looked
	 * right for the session, and the next launch loaded the stale one - so a GUI key set to {@code U}
	 * came back as the default Right Shift, which is the "game restart karne pe keybind hat jati"
	 * report.
	 *
	 * <p>The panels layout's own keybind setter ({@code SettingsScreen.setKeybind}) already kept the
	 * two in step; it now lands here instead, so both layouts have exactly one place that writes a
	 * module's bind.
	 *
	 * <p>Only the registry's entry is written ({@code isModuleKey()}): a keybind a module declares
	 * for itself - a friend key, an activation key - is a different setting with its own row, and
	 * setting the module's toggle key must not touch it.
	 */
	public void setKey(int key) {
		this.key = key;
		for (SettingEntry<?> setting : settings) {
			if (setting instanceof KeybindSettingEntry keybind && keybind.isModuleKey()) {
				keybind.setKey(key);
			}
		}
	}

	public List<SettingEntry<?>> getSettings() {
		return settings;
	}

	/**
	 * Order the legacy, index-keyed config format resolves settings in.
	 *
	 * <p>Old config files store a setting's position instead of its name, so a module
	 * that reorders its settings would silently load the wrong values into them. A
	 * module that has been reordered overrides this with the order its settings used
	 * to be declared in; settings added afterwards (the module keybind) are appended,
	 * exactly as they always were.
	 */
	public List<SettingEntry<?>> legacySettingOrder() {
		return settings;
	}

	public void onEnable() {}

	public void onDisable() {}

	public boolean isEnabledByDefault() {
		return false;
	}

	public void addSetting(SettingEntry<?> setting) {
		this.settings.add(setting);
	}

	public void addSettings(SettingEntry<?>... settings) {
		this.settings.addAll(Arrays.asList(settings));
	}

	public void setEnabled(boolean enabled) {
		this.enabled = enabled;
		if (enabled)
			onEnable();
		else onDisable();
	}

	public void setEnabledStatus(boolean enabled) {
		this.enabled = enabled;
	}

	/**
	 * Persisted identity of this module, when it differs from its display name.
	 *
	 * <p>See {@link #configId()}. A module that is renamed keeps its old name here so
	 * existing profiles and keybinds keep loading; only the label changes.
	 *
	 * <p>The id is a bare hash, so no readable module name is ever placed in the
	 * constant pool or in a config file.
	 */
	private CharSequence configId;

	/** Pins this module's persisted id (see {@link #configId()}). */
	public Feature setConfigId(CharSequence configId) {
		this.configId = ProtectedText.salted(configId);
		return this;
	}

	/**
	 * Key this module's block is persisted under, in the main config and in profiles.
	 *
	 * <p>It used to be {@code Integer.toHexString(getClass().getName().hashCode())}. The
	 * obfuscator renames and flattens every module class on purpose (they are the loudest
	 * scanner signal), so that key changed on every obfuscated build and every saved
	 * config, enable state and keybind silently reset.
	 *
	 * <p>It is now derived from the module's display name instead. Names are built from
	 * {@code ProtectedText.fromInts(int[])} constants, which no renamer touches, so the
	 * id is identical in the plain build and in every obfuscated build while still
	 * holding no plaintext. Only the hash leaves this method — never the name.
	 */
	public String configId() {
		// Hashed straight off the char stream: raw(name) would put the module's encoded name in
		// the heap - one String per call, and ConfigStore's dedupe loop calls this O(n^2) times
		// per save - which is exactly the PUA pattern a memory scanner decodes back to the label.
		return Integer.toHexString(ProtectedText.puaHashCode(configId == null ? name : configId));
	}

}

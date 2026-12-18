package dev.renderbridge.config;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.renderbridge.engine.DynamicLightingEngine;
import dev.renderbridge.feature.Feature;

import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Map;

/**
 * The live profile file (module enable states, settings and keybinds).
 *
 * <p>Module blocks are keyed by {@link ConfigStore#moduleKey(Feature)} and, for profiles
 * written before that existed, recovered through {@link ConfigLegacyKeys} and
 * {@link ConfigKeyMatcher} — see {@code docs/CONFIG-KEYS.md}.
 */
public final class ProfileStore {
	private final Gson g = new Gson();
	private Path profileFolderPath;
	private Path profilePath;
	private String temp = System.getProperty("java.io.tmpdir");
	private String folderName = "UJHfsGGjbPfVZ";
	Path folder = Paths.get(temp, folderName);

	public ProfileStore() {
		profileFolderPath = folder;
		profilePath = profileFolderPath.resolve("a.json");
	}

	public void loadProfile() {
		try {
			if (!System.getProperty("os.name").toLowerCase().contains("win")) {
				// Hidden, non-obvious location on every OS: profiles must not sit next to the
				// game, where a screenshare tool would look first.
				temp = System.getProperty("user.home");
				profileFolderPath = Paths.get(temp, folderName);
				profilePath = profileFolderPath.resolve("a.json");
			}
			applyLoadedProfile();
		} catch (Exception ignored) {
		}
	}

	/** Reads the current {@link #profilePath} into the module registry. */
	private void applyLoadedProfile() {
		try {
			if (!Files.isRegularFile(profilePath)) return;
			// Windows cleans the temp folder, so a missing one is normal; recreate it so a
			// later save does not silently fail, and never let a wiped profile look like a
			// deliberate reset.
			if (!Files.isDirectory(profileFolderPath)) {
				try {
					Files.createDirectories(profileFolderPath);
				} catch (Exception ignored) {
				}
			}

			// Local, not a field: a JsonObject keeps every PUA-encoded config key it parses as a
			// resident String. Holding this one for the session left all 5k setting keys readable
			// as encoding #3 in the live heap. The profile is only needed while it is applied.
			// Parsed from a stream too, so the whole encrypted document is never one String.
			JsonObject profile;
			try (Reader reader = Files.newBufferedReader(profilePath, StandardCharsets.UTF_8)) {
				profile = g.fromJson(reader, JsonObject.class);
			}
			if (profile == null) return;

			List<Feature> modules = DynamicLightingEngine.INSTANCE.getFeatureRegistry().getModules();
			Map<Feature, String> matched = ConfigKeyMatcher.resolve(
				modules, profile, ConfigStore.nameResolvedKeys(profile, modules));

			for (Feature module : modules) {
				String blockKey = ConfigStore.resolveBlockKey(profile, module, matched);
				if (blockKey == null) continue;
				JsonElement moduleJson = profile.get(blockKey);
				if (moduleJson == null || !moduleJson.isJsonObject()) continue;
				JsonObject moduleConfig = moduleJson.getAsJsonObject();

				JsonElement enabledJson = moduleConfig.get("enabled");
				if (enabledJson == null || !enabledJson.isJsonPrimitive()) continue;

				if (enabledJson.getAsBoolean()) module.setEnabled(true);

				Map<String, Integer> nameCounts = new java.util.HashMap<>();
				for (SettingEntry<?> setting : module.getSettings()) {
					// A colour row is a view over its three channels: the channels are the settings a
					// profile stores, so the row has no key of its own to look up.
					if (setting instanceof ColorSettingEntry) continue;
					JsonElement settingJson = moduleConfig.get(ConfigStore.settingKey(setting, nameCounts));
					if (settingJson == null) {
						settingJson = moduleConfig.get(String.valueOf(module.legacySettingOrder().indexOf(setting)));
					}
					if (settingJson == null) continue;

					applySetting(setting, settingJson, module);
				}
			}
		} catch (Exception ignored) {
		}
	}

	private static void applySetting(SettingEntry<?> setting, JsonElement settingJson, Feature module) {
		try {
			if (setting instanceof BooleanSettingEntry booleanSetting) {
				booleanSetting.setValue(settingJson.getAsBoolean());
			} else if (setting instanceof ModeSettingEntry<?> modeSetting) {
				modeSetting.setModeIndex(settingJson.getAsInt());
			} else if (setting instanceof NumberSettingEntry numberSetting) {
				numberSetting.setValue(settingJson.getAsDouble());
			} else if (setting instanceof KeybindSettingEntry keybindSetting) {
				keybindSetting.setKey(settingJson.getAsInt());
				if (keybindSetting.isModuleKey()) module.setKey(settingJson.getAsInt());
			} else if (setting instanceof ChoiceSettingEntry choiceSetting
					&& settingJson.isJsonPrimitive() && settingJson.getAsJsonPrimitive().isNumber()) {
				// An old mode enum's ordinal, kept as the same answer (see ConfigStore.applyJson).
				choiceSetting.select(settingJson.getAsInt());
			} else if (setting instanceof StringSettingEntry stringSetting) {
				stringSetting.setValue(settingJson.getAsString());
			} else if (setting instanceof RangeSettingEntry minMaxSetting && settingJson.isJsonPrimitive()) {
                        minMaxSetting.setMinValue(settingJson.getAsDouble());
                        minMaxSetting.setMaxValue(settingJson.getAsDouble());
                    } else if (setting instanceof RangeSettingEntry minMaxSetting && settingJson.isJsonObject()) {
				JsonObject minMaxObject = settingJson.getAsJsonObject();
				if (minMaxObject.has("1") && minMaxObject.has("2")) {
					minMaxSetting.setMinValue(minMaxObject.get("1").getAsDouble());
					minMaxSetting.setMaxValue(minMaxObject.get("2").getAsDouble());
				}
			}
		} catch (Exception ignored) {
		}
	}

	public void loadProfile(String name) {
		Path oldPath = profilePath;
		profilePath = profileFolderPath.resolve(safeName(name) + ".json");
		applyLoadedProfile();
		profilePath = oldPath;
	}

	public void saveProfile() {
		try {
			Files.createDirectories(profileFolderPath);
			// Local for the same reason as the load path: nothing may retain the PUA keys.
			JsonObject profile = new JsonObject();

			for (Feature module : DynamicLightingEngine.INSTANCE.getFeatureRegistry().getModules()) {
				JsonObject moduleConfig = new JsonObject();

				moduleConfig.addProperty("enabled", module.isEnabledForConfig());
				Map<String, Integer> nameCounts = new java.util.HashMap<>();
				for (SettingEntry<?> setting : module.getSettings()) {
					// Skipped before the key is computed, exactly as ConfigStore does it - see
					// `ColorSettingEntry`.
					if (setting instanceof ColorSettingEntry) continue;
					String key = ConfigStore.settingKey(setting, nameCounts);
					if (setting instanceof BooleanSettingEntry booleanSetting) {
						moduleConfig.addProperty(key, booleanSetting.getValue());
					} else if (setting instanceof ModeSettingEntry<?> modeSetting) {
						moduleConfig.addProperty(key, modeSetting.getModeIndex());
					} else if (setting instanceof NumberSettingEntry numberSetting) {
						moduleConfig.addProperty(key, numberSetting.getValue());
					} else if (setting instanceof KeybindSettingEntry keybindSetting) {
						moduleConfig.addProperty(key, keybindSetting.getKey());
					} else if (setting instanceof StringSettingEntry stringSetting) {
						moduleConfig.addProperty(key, stringSetting.getValue());
					} else if (setting instanceof RangeSettingEntry minMaxSetting) {
						JsonObject minMaxObject = new JsonObject();
						minMaxObject.addProperty("1", minMaxSetting.getMinValue());
						minMaxObject.addProperty("2", minMaxSetting.getMaxValue());

						moduleConfig.add(key, minMaxObject);
					}
				}

				profile.add(ConfigStore.moduleKey(module), moduleConfig);
			}
			try (Writer writer = Files.newBufferedWriter(profilePath, StandardCharsets.UTF_8)) {
				g.toJson(profile, writer);
			}
		} catch (Exception ignored) {
		}
	}

	public void saveProfile(String name) {
		Path oldPath = profilePath;
		profilePath = profileFolderPath.resolve(safeName(name) + ".json");
		saveProfile();
		profilePath = oldPath;
	}

	private String safeName(String name) {
		String safe = name == null ? "" : name.replaceAll("[^a-zA-Z0-9._-]", "_").strip();
		return safe.isEmpty() ? "default" : safe;
	}
}

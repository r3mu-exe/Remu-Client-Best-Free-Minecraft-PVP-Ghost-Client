package dev.renderbridge.config;

import dev.renderbridge.compat.PanelCompat;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.renderbridge.engine.DynamicLightingEngine;
import dev.renderbridge.util.ProtectedText;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.ActivationOnlyFeature;
import dev.renderbridge.feature.client.GlowOverlayFeature;
import dev.renderbridge.config.BooleanSettingEntry;
import dev.renderbridge.config.KeybindSettingEntry;
import dev.renderbridge.config.RangeSettingEntry;
import dev.renderbridge.config.ModeSettingEntry;
import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.config.SettingEntry;
import dev.renderbridge.config.StringSettingEntry;

import java.io.File;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class ConfigStore {
	private final Gson gson = new Gson();
	private final Path configFolder;
    private static final String GUI_POS_FILE = "gui_positions.json";
    public static final String MAIN_CONFIG = "New_GUI_Settings";
    private static final java.util.Set<String> SYSTEM_FILES = java.util.Set.of(
            GUI_POS_FILE, MAIN_CONFIG + ".json");

	public ConfigStore() {
		String os = System.getProperty("os.name").toLowerCase();
		Path legacyFolder;
		if (os.contains("win")) {
			String appdata = System.getenv("APPDATA");
			if (appdata == null) appdata = System.getProperty("user.home");
			configFolder = Paths.get(appdata, "renderbridge");
			legacyFolder = Paths.get(appdata, "lambdynlights");
		} else {
			configFolder = Paths.get(System.getProperty("user.home"), ".renderbridge");
			legacyFolder = Paths.get(System.getProperty("user.home"), ".lambdynlights");
		}

		try {
			Files.createDirectories(configFolder);
			migrateLegacyConfig(legacyFolder);
		} catch (Exception ignored) {
		}
	}

	/**
	 * Copies the pre-rebrand config files into the new folder on first run. The old folder is
	 * left untouched so a rollback still has its files. Only plain files are copied; the old
	 * diagnostic log is deliberately not migrated.
	 */
	private void migrateLegacyConfig(Path legacyFolder) {
		if (legacyFolder == null || legacyFolder.equals(configFolder)
				|| !Files.isDirectory(legacyFolder)) return;
		if (Files.isRegularFile(configFolder.resolve(MAIN_CONFIG + ".json"))) return;
		try (DirectoryStream<Path> legacy = Files.newDirectoryStream(legacyFolder, "*.json")) {
			for (Path source : legacy) {
				Path target = configFolder.resolve(source.getFileName().toString());
				if (Files.exists(target)) continue;
				try {
					Files.copy(source, target);
				} catch (Exception ignored) {
				}
			}
		} catch (Exception ignored) {
		}
	}

	public boolean save(String name) {
		try {
			Files.createDirectories(configFolder);
			// Stream straight to disk. A JsonObject full of PUA setting keys serialized to a
			// String leaves that whole encoded document in the heap until the next GC; never
			// build it in the first place.
			try (Writer writer = Files.newBufferedWriter(
					configFolder.resolve(sanitize(name) + ".json"), StandardCharsets.UTF_8)) {
				gson.toJson(buildJson(), writer);
			}
			return true;
		} catch (Exception ignored) {
			return false;
		}
	}

	/** Saves a new preset without overwriting a preset or an internal config. */
	public boolean saveNew(String name) {
		if (name == null || name.isBlank()) return false;
		String file = sanitize(name.strip()) + ".json";
		if (SYSTEM_FILES.stream().anyMatch(file::equalsIgnoreCase)) return false;
		try {
			Files.createDirectories(configFolder);
			try (Writer writer = Files.newBufferedWriter(configFolder.resolve(file), StandardCharsets.UTF_8,
					java.nio.file.StandardOpenOption.CREATE_NEW, java.nio.file.StandardOpenOption.WRITE)) {
				gson.toJson(buildJson(), writer);
			}
			return true;
		} catch (java.io.IOException ignored) {
			return false;
		}
	}

	public boolean load(String name) {
		try {
			Path file = configFolder.resolve(sanitize(name) + ".json");
			if (!Files.isRegularFile(file)) return false;
			// Parse from the stream: reading the file into a String first creates a resident
			// UTF-16 copy of every PUA key before Gson has even seen it.
			JsonObject root;
			try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
				root = gson.fromJson(reader, JsonObject.class);
			}
			if (root == null) return false;
			applyJson(root);
			return true;
		} catch (Exception ignored) {
			return false;
		}
	}

	public boolean delete(String name) {
		if (name == null || name.isBlank()) return false;
		String file = sanitize(name) + ".json";
		if (SYSTEM_FILES.stream().anyMatch(file::equalsIgnoreCase)) return false;
		try {
			return Files.deleteIfExists(configFolder.resolve(file));
		} catch (Exception ignored) {
			return false;
		}
	}

	/** The folder every config file lives in, for the interface's "open folder" action. */
	public Path folder() {
		return configFolder;
	}

	/**
	 * A <b>stored</b> config as a share code, so a row can export the file it names instead of
	 * whatever is currently loaded. {@link #export()} is the other half - the live settings.
	 *
	 * <p>Read back exactly like {@link #load}: same sanitised file name, same base64 payload, so
	 * a code produced here is the code {@link #importFrom} accepts.
	 */
	public String exportNamed(String name) {
		try {
			Path file = configFolder.resolve(sanitize(name) + ".json");
			if (!Files.isRegularFile(file)) return null;
			return Base64.getEncoder().encodeToString(
				Files.readString(file).getBytes(StandardCharsets.UTF_8));
		} catch (Exception ignored) {
			return null;
		}
	}

	public List<String> list() {
		List<String> names = new ArrayList<>();
		try {
			File[] files = configFolder.toFile().listFiles(file -> file.isFile() && file.getName().endsWith(".json"));
			if (files != null) {
				for (File file : files) {
					String fileName = file.getName();
					if (SYSTEM_FILES.stream().anyMatch(fileName::equalsIgnoreCase)) continue;
					names.add(fileName.substring(0, fileName.length() - ".json".length()));
				}
			}
		} catch (Exception ignored) {
		}
		return names;
	}

	public boolean loadMainConfig() {
		return load(MAIN_CONFIG);
	}

	public boolean saveMainConfig() {
		return save(MAIN_CONFIG);
	}

	public String export() {
		try {
			return Base64.getEncoder().encodeToString(gson.toJson(buildJson()).getBytes(StandardCharsets.UTF_8));
		} catch (Exception ignored) {
			return null;
		}
	}

	public boolean importFrom(String encoded) {
		try {
			String clean = encoded.trim().replaceAll("[^A-Za-z0-9+/=]", "");
			String json = new String(Base64.getDecoder().decode(clean), StandardCharsets.UTF_8);
			JsonObject root = gson.fromJson(json, JsonObject.class);
			if (root == null) return false;
			applyJson(root);
			return true;
		} catch (Exception ignored) {
			return false;
		}
	}

	/**
	 * Panel positions are stored as normalized fractions of the GUI canvas (0.0-1.0), so a
	 * layout survives fullscreen <-> windowed resolution changes. Legacy files holding
	 * absolute canvas pixels (> 1.0) are kept as-is on load; SettingsScreen converts the
	 * fractions back to pixels for the current canvas size.
	 */
	public void saveGuiPositions(Map<String, double[]> positions) {
		try {
			Files.createDirectories(configFolder);
			JsonObject root = new JsonObject();
			for (Map.Entry<String, double[]> entry : positions.entrySet()) {
				JsonArray arr = new JsonArray();
				arr.add(Math.round(entry.getValue()[0] * 10000.0) / 10000.0);
				arr.add(Math.round(entry.getValue()[1] * 10000.0) / 10000.0);
				root.add(entry.getKey(), arr);
			}
			Files.writeString(configFolder.resolve(GUI_POS_FILE), gson.toJson(root));
		} catch (Exception ignored) {
		}
	}

	public Map<String, double[]> loadGuiPositions() {
		Map<String, double[]> positions = new HashMap<>();
		try {
			Path file = configFolder.resolve(GUI_POS_FILE);
			if (!Files.isRegularFile(file)) return positions;
			JsonObject root = gson.fromJson(Files.readString(file), JsonObject.class);
			if (root == null) return positions;
			for (String key : root.keySet()) {
				JsonArray arr = root.getAsJsonArray(key);
				if (arr == null || arr.size() < 2) continue;
				positions.put(key, new double[]{arr.get(0).getAsDouble(), arr.get(1).getAsDouble()});
			}
		} catch (Exception ignored) {
		}
		return positions;
	}    /**
     * Every module's settings, written to one JSON object.
     *
     * <p>The ClickGUI module is written like any other one. It used to be skipped here <b>and</b>
     * in {@link #applyJson}, which silently made the interface's own settings - the theme, the
     * GUI style, the accent, the window alpha, the sidebar size and the palette revision -
     * runtime-only state: they reset on every launch, and because the revision reset with them,
     * {@code GlowOverlayFeature.ensureSitePalette()} re-ran its one-shot migration on every start
     * and rewrote the palette underneath whatever the user had picked. The light palette was the
     * visible symptom ("the new GUI is rendering light"), and the cause was two {@code continue}
     * lines, not the palette.
     */
    private JsonObject buildJson() {
        JsonObject root = new JsonObject();
        List<Feature> modules = DynamicLightingEngine.INSTANCE.getFeatureRegistry().getModules();
        for (Feature module : modules) {
            JsonObject moduleConfig = new JsonObject();
			moduleConfig.addProperty("enabled", module.isEnabledForConfig());
			Map<String, Integer> nameCounts = new HashMap<>();
			for (SettingEntry<?> setting : module.getSettings()) {
				// A colour row owns no value: the three channels it presents are the settings, and they
				// are written like any other number. Skipped before the key is computed so the row can
				// never take a key (and so a label shared by two rows of one module cannot shift the
				// channels' own name-derived keys).
				if (setting instanceof ColorSettingEntry) continue;
				String key = settingKey(setting, nameCounts);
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
					JsonObject minMax = new JsonObject();
					minMax.addProperty("1", minMaxSetting.getMinValue());
					minMax.addProperty("2", minMaxSetting.getMaxValue());
					moduleConfig.add(key, minMax);
				}
			}
			root.add(moduleKey(module), moduleConfig);
		}
		return root;
	}

	private void applyJson(JsonObject root) {
		List<Feature> modules = DynamicLightingEngine.INSTANCE.getFeatureRegistry().getModules();
		// Blocks that already resolve by name are off-limits to the fallback matcher, so a
		// module can never be handed another module's block by a loose setting-name match.
		Map<Feature, String> matched = ConfigKeyMatcher.resolve(modules, root, nameResolvedKeys(root, modules));        for (Feature module : modules) {
            String blockKey = resolveBlockKey(root, module, matched);
			JsonElement moduleElement = blockKey == null ? null : root.get(blockKey);
			if (moduleElement == null) moduleElement = root.get(String.valueOf(modules.indexOf(module)));
			if (moduleElement == null || !moduleElement.isJsonObject()) continue;
			JsonObject moduleConfig = moduleElement.getAsJsonObject();

			boolean keepOpen = module instanceof GlowOverlayFeature
					&& DynamicLightingEngine.mc != null && DynamicLightingEngine.mc.currentScreen != null
					&& PanelCompat.isSettingsScreen(DynamicLightingEngine.mc.currentScreen);
			if (module.isEnabled() && !keepOpen) {
				module.setEnabledStatus(false);
				try {
					module.onDisable();
				} catch (Exception ignored) {
				}
			}

			Map<String, Integer> nameCounts = new HashMap<>();
			for (SettingEntry<?> setting : module.getSettings()) {
				// A colour row is a view over its three channels, which are read as the settings they
				// always were - there is nothing of its own to look up (see `buildJson`).
				if (setting instanceof ColorSettingEntry) continue;
				// Named key first (every format since the first rename), positional key of the
				// original format second. Read per setting so a half-migrated file - one module
				// written before the switch, another after - loads correctly instead of one
				// format being guessed for the whole file.
				JsonElement value = moduleConfig.get(settingKey(setting, nameCounts));
				if (value == null) {
					value = moduleConfig.get(String.valueOf(module.legacySettingOrder().indexOf(setting)));
				}
				if (value == null) continue;
				try {
					if (setting instanceof BooleanSettingEntry booleanSetting) {
						booleanSetting.setValue(value.getAsBoolean());
					} else if (setting instanceof ModeSettingEntry<?> modeSetting) {
						modeSetting.setModeIndex(value.getAsInt());
					} else if (setting instanceof NumberSettingEntry numberSetting) {
						numberSetting.setValue(value.getAsDouble());
					} else if (setting instanceof KeybindSettingEntry keybindSetting) {
						keybindSetting.setKey(value.getAsInt());
						if (keybindSetting.isModuleKey()) module.setKey(value.getAsInt());
					} else if (setting instanceof ChoiceSettingEntry choiceSetting
							&& value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber()) {
						// A row that used to be a mode enum was stored as its ordinal. The choice row
						// keeps that number, so a saved "Manual" (1) still lands on the same answer.
						choiceSetting.select(value.getAsInt());
					} else if (setting instanceof StringSettingEntry stringSetting) {
						stringSetting.setValue(value.getAsString());
					} else if (setting instanceof RangeSettingEntry minMaxSetting && value.isJsonPrimitive()) {
                        minMaxSetting.setMinValue(value.getAsDouble());
                        minMaxSetting.setMaxValue(value.getAsDouble());
                    } else if (setting instanceof RangeSettingEntry minMaxSetting && value.isJsonObject()) {
						JsonObject minMax = value.getAsJsonObject();
						minMaxSetting.setMinValue(minMax.get("1").getAsDouble());
						minMaxSetting.setMaxValue(minMax.get("2").getAsDouble());
					}
				} catch (Exception ignored) {
				}
			}

			// One-time migration: these modules used to expose the standard module
			// toggle key. Preserve that saved key as their new action key.
			if (module instanceof ActivationOnlyFeature activationOnly
					&& activationOnly.getActivationKeySetting().getKey() < 0) {
				String legacyKeyName = ProtectedText.raw(ProtectedText.fromInts(
						new int[]{0x55,0x72,0x75,0x67,0x6B,0x55,0x54}));
				JsonElement legacyKey = moduleConfig.get(legacyKeyName);
				if (legacyKey != null && legacyKey.isJsonPrimitive()) {
					try {
						activationOnly.getActivationKeySetting().setKey(legacyKey.getAsInt());
					} catch (Exception ignored) {
					}
				}
			}

			if (keepOpen) continue;
			JsonElement enabledElement = moduleConfig.get("enabled");
			boolean shouldEnable = enabledElement != null && enabledElement.isJsonPrimitive() && enabledElement.getAsBoolean();
			if (module instanceof GlowOverlayFeature) shouldEnable = false;
			module.setEnabledStatus(shouldEnable);
			if (shouldEnable) {
				try {
					module.onEnable();
				} catch (Exception ignored) {
				}
			}
		}
	}

	/**
	 * Stable config key for a setting: uses the PUA-encoded raw form (no plaintext String).
	 * Duplicate names within one module get a #N suffix.
	 */
	static String settingKey(SettingEntry<?> setting, Map<String, Integer> nameCounts) {
		String base = setting.configKey();
		int n = nameCounts.merge(base, 1, Integer::sum);
		return n == 1 ? base : base + "#" + n;
	}

	/**
	 * Stable key for a module block: {@link Feature#configId()}, which hashes the module's
	 * encrypted display name instead of its (renamed on every obfuscated build) class name.
	 *
	 * <p>{@code configId()} is unique in practice; if two modules ever share a display name
	 * the later one in registry order gets a deterministic {@code #N} suffix.
	 */
	static String moduleKey(Feature module) {
		String base = module.configId();
		int occurrence = 0;
		for (Feature other : registeredModules()) {
			if (other == module) break;
			if (base.equals(other.configId())) occurrence++;
		}
		return occurrence == 0 ? base : base + "#" + (occurrence + 1);
	}

	private static List<Feature> registeredModules() {
		try {
			if (DynamicLightingEngine.INSTANCE == null
					|| DynamicLightingEngine.INSTANCE.getFeatureRegistry() == null) return List.of();
			return DynamicLightingEngine.INSTANCE.getFeatureRegistry().getModules();
		} catch (Throwable t) {
			return List.of();
		}
	}

	/** Block keys of the modules that resolve by name, so the fallback matcher skips them. */
	static java.util.Set<String> nameResolvedKeys(JsonObject root, List<Feature> modules) {
		java.util.Set<String> keys = new java.util.HashSet<>();
		for (Feature module : modules) {
			String direct = moduleKey(module);
			if (root.has(direct)) {
				keys.add(direct);
				continue;
			}
			String byClass = module.getClass().getName();
			if (root.has(byClass)) {
				keys.add(byClass);
				continue;
			}
			String legacy = firstPresentLegacy(root, module);
			if (legacy != null) keys.add(legacy);
		}
		return keys;
	}

	/** The block a module's settings should be read from, or {@code null} when there is none. */
	static String resolveBlockKey(JsonObject root, Feature module, Map<Feature, String> matched) {
		String direct = moduleKey(module);
		if (root.has(direct)) return direct;
		String byClass = module.getClass().getName();
		if (root.has(byClass)) return byClass;
		String legacy = firstPresentLegacy(root, module);
		if (legacy != null) return legacy;
		return matched == null ? null : matched.get(module);
	}

	private static String firstPresentLegacy(JsonObject root, Feature module) {
		for (String key : legacyModuleKeys(module)) {
			if (root.has(key)) return key;
		}
		return null;
	}

	/**
	 * Config keys are derived from the module's class name, so a class rename would
	 * silently reset a user's saved settings. These are the pre-rename key hashes of
	 * every module that has been renamed, mapped to a digest of its current class so old
	 * configs keep loading. Both halves are hashes: a class name written out here is a
	 * plaintext module name in the constant pool ("…Macro", "…Crystal"), which is exactly
	 * the kind of string a scanner quotes out of the shipped core.
	 *
	 * <p>Every value here must be the digest of a class that still exists in the build; the
	 * generated {@link ConfigLegacyKeys} table remains the source of historical keys for
	 * modules that were renamed or removed.
	 */
	private static final Map<String, String> LEGACY_MODULE_CLASSES = Map.ofEntries(
			Map.entry("41866048", "2ec5e8bbabc171fa"),
			Map.entry("ad2d74a1", "2ec5e8bbabc171fa"),
			Map.entry("428308b2", "473ee77abaf86bac"),
			Map.entry("be009245", "473ee77abaf86bac"),
			Map.entry("b6d6c80b", "b5eb916a61092514"),
			Map.entry("a2bf497b", "e59e88784259ccd6"),
			Map.entry("86848612", "9d8dee9c02806467"),
			Map.entry("417e4af9", "c972e1bc0110304f"),
			Map.entry("e21f7120", "176c45d313c004a1"),
			Map.entry("b8a01588", "037de0dab893963b"),
			Map.entry("930f1b56", "e9f1b2c216ae7ea2"),
			Map.entry("4c952730", "44c91d6749156f34"),
			Map.entry("7e95f6bd", "246ef4b7fe8ec637"),
			Map.entry("7580e591", "fe8dc45802c482ba"),
			Map.entry("c9124ea9", "f04d8478dc260404"),
			// Dash Trail's class only: the module keeps its registry slot, its display name and every one
			// of its setting names (so the name-derived keys are untouched), and this hash is how a config
			// written before the rename - including the obfuscated-era one - still finds its block.
			Map.entry("15939349", "e8c1e11c8b39cd5d"),
			Map.entry("61f80a79", "47fedaa84c864c86"),
			Map.entry("fff8bf4", "02a74f64312b21b7"),
			Map.entry("dee4853e", "e8feddc9fac644e4"),
			Map.entry("e34fa27d", "13664af980432bc6"),
			Map.entry("34119bee", "6b01bd1a65465827"),
			Map.entry("a0fc2d7c", "cccc263c3641d497"),
			Map.entry("53d039cb", "5dd5c32846941496"),
			Map.entry("e36a3a6", "48001af5ce4a6eb9"),
			Map.entry("83613816", "d5549f40522b2fc1"),
			Map.entry("a37b9d4b", "eccd44fa711e880c"),
			Map.entry("b850e42c", "ce6e106d3dfbf0d8"),
			Map.entry("e68daa3e", "e29a54fc76297a66"),
			Map.entry("d03800dd", "e4d04b45e068d221"),
			Map.entry("3305ccc2", "2f41c8db5bedfcfd"),
			Map.entry("8770c042", "7a2c9245fa1f77b5"),
			Map.entry("4afbeddc", "913a2ae24a90f33b"),
			Map.entry("e874855", "902e179569428007"),
			Map.entry("b07f2534", "ab087e2e7a9caf71"),
			Map.entry("3c0cce4e", "16df38ea904a7c46"),
			Map.entry("f323288", "e0fd659ab6011797"));

	/** Current module id -&gt; every class-name hash that used to address it. */
	private static final Map<String, List<String>> LEGACY_KEYS_BY_ID = ConfigKeyMatcher.legacyKeysById();

	/**
	 * Every legacy config key of a renamed module, or a list holding a key that can
	 * never exist. A module can be renamed more than once, so more than one key may
	 * point at it; callers must try them all, not just one.
	 *
	 * <p>Superseded in practice by {@link ConfigLegacyKeys}, which is keyed by the module
	 * id rather than by its (renamed in obfuscated builds) class name. Kept because it
	 * also records the pre-rename {@code com.lambyvals.*} names.
	 */
	static List<String> legacyModuleKeys(Feature module) {
		return legacyModuleKeys(module, moduleKey(module));
	}

	static List<String> legacyModuleKeys(Feature module, String currentKey) {
		List<String> keys = new ArrayList<>();
		// Class-name hashes recorded in ConfigLegacyKeys (generated): these cover configs
		// written before configId() existed, including the pre-rename class names.
		List<String> hashed = LEGACY_KEYS_BY_ID.get(currentKey);
		if (hashed == null) hashed = LEGACY_KEYS_BY_ID.get(module.configId());
		if (hashed != null) keys.addAll(hashed);
		String current = module.getClass().getName();
		String currentDigest = classDigest(current);
		for (Map.Entry<String, String> legacy : LEGACY_MODULE_CLASSES.entrySet()) {
			if (legacy.getValue().equals(currentDigest)) keys.add(legacy.getKey());
		}
		return keys.isEmpty() ? List.of("\u0000none") : keys;
	}

	/**
	 * The first 64 bits of SHA-256 over a class name, as hex - the form every value in
	 * {@link #LEGACY_MODULE_CLASSES} is stored in.
	 */
	private static String classDigest(String className) {
		try {
			byte[] hash = java.security.MessageDigest.getInstance("SHA-256")
					.digest(className.getBytes(StandardCharsets.UTF_8));
			char[] digits = "0123456789abcdef".toCharArray();
			char[] out = new char[16];
			for (int i = 0; i < 8; i++) {
				int b = hash[i] & 0xFF;
				out[i * 2] = digits[b >>> 4];
				out[i * 2 + 1] = digits[b & 0xF];
			}
			return new String(out);
		} catch (Exception impossible) {
			return "";
		}
	}

	private static String sanitize(String name) {
		String safe = name == null ? "" : name.replaceAll("[^a-zA-Z0-9_\\-]", "_").strip();
		return safe.isEmpty() ? "default" : safe;
	}
}

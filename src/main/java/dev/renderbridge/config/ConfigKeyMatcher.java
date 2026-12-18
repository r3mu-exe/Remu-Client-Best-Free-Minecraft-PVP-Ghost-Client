package dev.renderbridge.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.renderbridge.feature.Feature;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Last-resort recovery for configs written by an obfuscated build.
 *
 * <p>A module block used to be keyed by the module's class-name hash. The obfuscator
 * renames and flattens every module class on purpose, so those keys differ per build and
 * cannot be translated by looking the module up by name. What <em>is</em> identical in
 * every build is a module's <b>setting</b> keys: they are built from the same
 * {@code ProtectedText.fromInts} int arrays the renderer uses, and no renamer touches
 * them.
 *
 * <p>So a block that no module claims by name is scored against every module's setting
 * keys, and a pairing is only accepted when the winner is strict. Nothing is guessed:
 * a block with no recognisable setting, or two modules with the same settings, is left
 * alone and the module keeps its defaults.
 */
public final class ConfigKeyMatcher {
    private ConfigKeyMatcher() {
    }

    /** A module that owns an unclaimed block, with how well the block matched. */
    public record Match(String moduleId, String blockKey, int score) {
    }

    /**
     * Claims legacy blocks for the modules that still need one.
     *
     * @param modules every registered module, in registry order
     * @param root    the config / profile root object
     * @param claimed block keys that already resolved by name (never re-claimed here)
     * @return module -&gt; block key, only for pairings that are unambiguous
     */
    public static Map<Feature, String> resolve(List<Feature> modules, JsonObject root, Set<String> claimed) {
        Map<Feature, String> resolved = new LinkedHashMap<>();
        if (root == null || modules == null || modules.isEmpty()) return resolved;

        Map<String, Set<String>> settingKeysById = new LinkedHashMap<>();
        Map<String, Feature> moduleById = new LinkedHashMap<>();
        for (Feature module : modules) {
            String id = module.configId();
            settingKeysById.put(id, settingKeys(module));
            moduleById.putIfAbsent(id, module);
        }

        for (Map.Entry<String, String> claim : claimBlocks(settingKeysById, root, claimed).entrySet()) {
            Feature module = moduleById.get(claim.getKey());
            if (module != null) resolved.put(module, claim.getValue());
        }
        return resolved;
    }

    /**
     * The scoring itself, free of Minecraft types so it can be tested directly.
     *
     * @param settingKeysById module id -&gt; the module's setting keys
     * @return module id -&gt; the block it owns
     */
    public static Map<String, String> claimBlocks(Map<String, Set<String>> settingKeysById,
                                                  JsonObject root, Set<String> claimed) {
        Map<String, String> resolved = new LinkedHashMap<>();
        if (root == null || settingKeysById == null || settingKeysById.isEmpty()) return resolved;

        Set<String> taken = claimed == null ? new HashSet<>() : new HashSet<>(claimed);
        List<String> candidates = new ArrayList<>();
        for (String key : root.keySet()) {
            if (taken.contains(key)) continue;
            JsonElement element = root.get(key);
            if (element != null && element.isJsonObject()) candidates.add(key);
        }
        if (candidates.isEmpty()) return resolved;

        List<Match> matches = new ArrayList<>();
        for (Map.Entry<String, Set<String>> entry : settingKeysById.entrySet()) {
            Set<String> keys = entry.getValue();
            if (keys == null || keys.isEmpty()) continue;
            int minimum = minimumScore(keys.size());
            for (String key : candidates) {
                int score = score(keys, root.getAsJsonObject(key));
                if (score >= minimum) matches.add(new Match(entry.getKey(), key, score));
            }
        }

        // Best matches first; a module and a block are each claimed at most once, and a tie
        // at the top leaves the pair unclaimed instead of guessing.
        matches.sort(Comparator.comparingInt(Match::score).reversed());
        Set<String> usedModules = new HashSet<>();
        for (Match match : matches) {
            if (usedModules.contains(match.moduleId()) || taken.contains(match.blockKey())) continue;
            if (isAmbiguous(match, matches, usedModules)) continue;
            resolved.put(match.moduleId(), match.blockKey());
            usedModules.add(match.moduleId());
            taken.add(match.blockKey());
        }
        return resolved;
    }

    /** A pairing is dropped when another module matches the same block equally well. */
    private static boolean isAmbiguous(Match match, List<Match> matches, Set<String> usedModules) {
        for (Match other : matches) {
            if (other == match || usedModules.contains(other.moduleId())) continue;
            if (!other.blockKey().equals(match.blockKey())) continue;
            if (other.score() == match.score()) return true;
        }
        return false;
    }

    /**
     * How specific a match has to be. A single setting is a weak signal, so it only counts
     * when the module has nothing else to match on; larger modules must agree on roughly a
     * third of their settings (a setting renamed since keeps its old key, so a real block
     * matches nearly all of them).
     */
    private static int minimumScore(int settingCount) {
        if (settingCount <= 2) return 1;
        return Math.max(2, (settingCount + 1) / 3);
    }

    private static int score(Set<String> settingKeys, JsonObject block) {
        int hits = 0;
        for (String key : settingKeys) {
            if (block.has(key)) hits++;
        }
        return hits;
    }

    private static Set<String> settingKeys(Feature module) {
        Set<String> keys = new HashSet<>();
        for (SettingEntry<?> setting : module.getSettings()) {
            String key = setting.configKey();
            if (key != null && !key.isEmpty()) keys.add(key);
        }
        return keys;
    }

    /** Reverse index: current module id -&gt; legacy keys that used to address it. */
    public static Map<String, List<String>> legacyKeysById() {
        Map<String, List<String>> index = new HashMap<>();
        for (Map.Entry<String, String> entry : ConfigLegacyKeys.BY_LEGACY_KEY.entrySet()) {
            index.computeIfAbsent(entry.getValue(), id -> new ArrayList<>()).add(entry.getKey());
        }
        return index;
    }
}

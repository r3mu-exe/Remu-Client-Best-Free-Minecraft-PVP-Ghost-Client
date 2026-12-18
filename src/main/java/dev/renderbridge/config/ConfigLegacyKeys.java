package dev.renderbridge.config;

import java.util.Map;

/**
 * GENERATED FILE - do not edit by hand. Regenerate with
 * {@code python tools/gen_config_legacy_keys.py}.
 *
 * <p>Settings used to be keyed by the module's class-name hash, which the obfuscator
 * changed on every build (it renames and flattens every module class on purpose), so a
 * saved config silently reset. Modules are now keyed by {@link
 * dev.renderbridge.feature.Feature#configId()} - a hash of the module's
 * encrypted display name, which no renamer touches.
 *
 * <p>This table maps every legacy key the old scheme could have produced to the module's
 * current id, so existing configs and profiles keep loading. Keys and values are bare
 * hashes: no module name is materialised here, in the constant pool or in a config file.
 *
 * <p>Entries whose module has no settings at all, or whose name constant is built at
 * runtime, are resolved instead by {@link ConfigKeyMatcher}.
 */
public final class ConfigLegacyKeys {
    private ConfigLegacyKeys() {
    }

    /** Legacy config key -&gt; current {@code Feature.configId()}. */
    public static final Map<String, String> BY_LEGACY_KEY = Map.ofEntries(
            Map.entry("11e28a56", "d89b4c79"),
            Map.entry("143882a", "7b59f6a5"),
            Map.entry("15939349", "48acd0d0"),
            Map.entry("1ef9be81", "cce6e4fd"),
            Map.entry("21ab34e8", "7c4d919"),
            Map.entry("235f393", "fdbb2683"),
            Map.entry("237510e8", "20e86c97"),
            Map.entry("26cf5b73", "d07acd86"),
            Map.entry("3049f7a", "2072e70a"),
            Map.entry("31239614", "91546002"),
            Map.entry("31806120", "a35c2d23"),
            Map.entry("32515227", "d7a79c6d"),
            Map.entry("3305ccc2", "e0d4f037"),
            Map.entry("34119bee", "28411e7f"),
            Map.entry("3b9cad65", "e3cd12c6"),
            Map.entry("3c0cce4e", "d7a79c6d"),
            Map.entry("3d765cca", "ada4553a"),
            Map.entry("3de6df4c", "4e9e1f84"),
            Map.entry("400a14e1", "a0b5f6bb"),
            Map.entry("417e4af9", "ff2abc82"),
            Map.entry("4afbeddc", "7390a00d"),
            Map.entry("4c952730", "77c3a783"),
            Map.entry("4e3267bd", "d119039c"),
            Map.entry("50bd4887", "f0e79315"),
            Map.entry("531f9cc7", "d0b34a9b"),
            Map.entry("53bbe8d4", "38f5106a"),
            Map.entry("53d039cb", "a0b5f6bb"),
            Map.entry("553f47cb", "bef15e49"),
            Map.entry("563d7d33", "e51180c8"),
            Map.entry("5895618d", "56bb24b1"),
            Map.entry("5940523e", "d8ac1161"),
            Map.entry("5b6ddf27", "b44b7df2"),
            Map.entry("5ccbdc38", "bef15e49"),
            Map.entry("5f3f7bd1", "6d96b0c0"),
            Map.entry("61f80a79", "5ebee092"),
            Map.entry("6566184", "7eb68e60"),
            Map.entry("67537707", "28411e7f"),
            Map.entry("6c7b056a", "a8a69967"),
            Map.entry("700d2fc0", "aa69aded"),
            Map.entry("70240e51", "7bea264d"),
            Map.entry("73e63483", "1cbc9e87"),
            Map.entry("742e0538", "7390a00d"),
            Map.entry("74eb7771", "b14fca68"),
            Map.entry("75229738", "87a06cce"),
            Map.entry("7580e591", "5fc5d4cb"),
            Map.entry("771d34e6", "65bf50c2"),
            Map.entry("791a509b", "280a0460"),
            Map.entry("79dfa4c6", "c0570a56"),
            Map.entry("7e95f6bd", "1ed6ccc3"),
            Map.entry("7f37bdd2", "77c3a783"),
            Map.entry("8169aa06", "f24ca50f"),
            Map.entry("81c4476a", "6fcb952a"),
            Map.entry("83613816", "d119039c"),
            Map.entry("86848612", "5c79a72b"),
            Map.entry("8770c042", "7c4d919"),
            Map.entry("8d707e11", "ce2495fd"),
            Map.entry("8edb3444", "d18af4cc"),
            Map.entry("930f1b56", "b14fca68"),
            Map.entry("9448a515", "e0d4f037"),
            Map.entry("99a2096", "ddbcad5b"),
            Map.entry("9c86aee2", "48acd0d0"),
            Map.entry("9d36b105", "5fe6be9d"),
            Map.entry("9de25a0e", "e0580bb8"),
            Map.entry("a0fc2d7c", "292cf1e7"),
            Map.entry("a2bf497b", "eaffcaf5"),
            Map.entry("a46c3bc7", "b3df4fad"),
            Map.entry("a958b987", "43a26d01"),
            Map.entry("a9e3f53d", "fdbc16ca"),
            Map.entry("aaaeeaef", "a90f79d3"),
            Map.entry("aca392fa", "ffed0308"),
            Map.entry("b07f2534", "d07acd86"),
            Map.entry("b5f98817", "b81e9098"),
            Map.entry("b6d6c80b", "d18af4cc"),
            Map.entry("b8a01588", "7bea264d"),
            Map.entry("b8d6ed6c", "fdbb2683"),
            Map.entry("ba2ecc81", "e62db4e7"),
            Map.entry("c43bf8d8", "1ed6ccc3"),
            Map.entry("c4557f78", "ff2abc82"),
            Map.entry("c9124ea9", "6fcb952a"),
            Map.entry("d03800dd", "49eadb42"),
            Map.entry("d31e601f", "7caa51ae"),
            Map.entry("d4f30d92", "fe082328"),
            Map.entry("d4fbceda", "eaffcaf5"),
            Map.entry("d5cd26c5", "bcb8b8f0"),
            Map.entry("d5ef9a84", "5fc5d4cb"),
            Map.entry("d5f87d89", "49055fbe"),
            Map.entry("d7d5f53d", "48a37ff"),
            Map.entry("d89da88b", "39968b30"),
            Map.entry("da5134e2", "292cf1e7"),
            Map.entry("dbdf4702", "5ebee092"),
            Map.entry("dee4853e", "98877618"),
            Map.entry("e21f7120", "e62db4e7"),
            Map.entry("e34fa27d", "b44b7df2"),
            Map.entry("e36a3a6", "a90f79d3"),
            Map.entry("e4b9cb8c", "fdb9c9ef"),
            Map.entry("e4e5c232", "5fd2f16d"),
            Map.entry("e65d65ff", "aa69aded"),
            Map.entry("e6749310", "c0570a56"),
            Map.entry("e68daa3e", "ada4553a"),
            Map.entry("e874855", "7caa51ae"),
            Map.entry("e99a5a90", "47ac99"),
            Map.entry("f0e62201", "98877618"),
            Map.entry("f323288", "d8ac1161"),
            Map.entry("f4d8e33a", "5c79a72b"),
            Map.entry("f5a036a3", "49eadb42"),
            Map.entry("fba567e", "beec29cf"),
            Map.entry("fff8bf4", "ddbcad5b")
    );
}

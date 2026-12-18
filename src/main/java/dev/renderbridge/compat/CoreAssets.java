package dev.renderbridge.compat;

import dev.renderbridge.bootstrap.NativeBridge;
import net.minecraft.resource.ResourcePack;
import net.minecraft.util.Identifier;

import java.util.Set;

/**
 * The core's assets, as the game's resource manager sees them.
 *
 * <p><b>Why this exists.</b> Until round 30 the signed loader jar carried the whole asset tree
 * ({@code assets/renderbridge/**}, {@code assets/rich/**}) because that is the only place the
 * game looks: a mod jar is a resource pack, and everything a {@code TextureManager}, the sound
 * engine or the shader loader reads comes through the resource manager. The core's own classloader
 * only answers {@code getResourceAsStream} calls made <i>by core classes</i> - good enough for
 * NanoVG's {@code Image} and the TTF faces, useless for anything the game resolves by
 * {@code Identifier}.
 *
 * <p>So the images, sounds, shaders and atlases now travel in {@code core.bin}, and
 * {@code mixin/JasperMixin} hands them back to the game at lookup time. The
 * bytes are the ones {@link NativeBridge} already holds in memory - the core's decrypted jar is
 * read once and kept as a byte map - so nothing is copied, decompressed twice or written to disk.
 *
 * <p><b>What still lives in the loader jar</b> (and why it may never move): the mod icon, every
 * file whose reader runs <i>during a resource reload</i> and could therefore be asked for before
 * the core arrives ({@code sounds.json}, the language files), and the one pipeline a loader class
 * reads through its own classloader ({@code post_effect/saturate.json} beside its shader). Those
 * are listed in {@code build.gradle}'s {@code loaderJar} task with the same reasoning.
 *
 * <p><b>And the bridge may not be there at all</b> - see {@link #bridgeUsable}. Every touch of it is
 * guarded, and a client without a core serves its assets the way it always did: from its own jar.
 */
public final class CoreAssets {

    /** The one pack instance: an identity for {@code Resource}, never a registered pack. */
    private static final ResourcePack PACK = new CoreAssetPack(new CoreAssetPack.Source() {
        @Override
        public byte[] bytes(String namespace, String path) {
            return CoreAssets.bytes(namespace, path);
        }

        @Override
        public Set<String> names() {
            return CoreAssets.names();
        }

        @Override
        public Set<String> namespaces() {
            return CoreAssets.namespaces();
        }
    });

    /**
     * Whether the bridge can be asked anything at all - a field, not a call, because the first "no"
     * has to be remembered.
     *
     * <p><b>This guard is the difference between a missing asset and a dead launch.</b>
     * {@code bootstrap/NativeBridge} exists only in the loader build: the standalone jar deliberately
     * excludes {@code bootstrap/**} ("no auth, no core download, no bootstrap"). The mixin that reads
     * this class runs inside the game's <i>first</i> resource reload - from {@code MinecraftClient}'s
     * own constructor - so a missing class there is not a missing texture, it is a crash report under
     * {@code Initializing game}. It has happened: the first cut of this class asked the bridge while
     * the standalone was loading its packs, and {@code NoClassDefFoundError} came out of the mixin and
     * took the launch with it.
     *
     * <p>So every reference below sits inside a {@code try} that answers "no core" on any
     * {@code Throwable}, and the answer is cached, so a build without a bridge pays one log line
     * instead of one exception per lookup. Java resolves a static call lazily, at the instruction
     * that makes it, which is what puts the error inside the {@code try} rather than at class load.
     */
    private static volatile boolean bridgeUsable = true;

    private CoreAssets() {
    }

    /** The pack a served {@code Resource} is attributed to. */
    public static ResourcePack pack() {
        return PACK;
    }

    /**
     * One of the core's entry names as an {@link Identifier}, or <b>null</b> when the game cannot
     * address that name at all.
     *
     * <p><b>Why this is a method and not an {@code Identifier.of} call.</b> The game addresses a
     * resource through a {@code [a-z0-9/._-]} path, and the core is a jar built from a source tree:
     * a file can be named anything a filesystem accepts. The SIL licence that ships beside the
     * Comfortaa face did exactly that - it was {@code comfortaa-bold.OFL.txt} until round 36, and
     * that capital is what a client died of: vanilla answers a name it cannot address by logging
     * "Non [a-z0-9/._-] character in path of location" and <i>skipping the entry</i>, which is the
     * one thing this method has to reproduce instead of throwing. The file is lowercase now (see
     * {@code build.gradle}'s {@code coreBin}), and the guard stays anyway: the next file dropped
     * into {@code src/main/resources/assets} is one nobody has thought about yet.
     *
     * <p>The mixin that serves the core's assets cannot afford that shortcut: it walks the core's
     * own names to answer a directory listing, and building an id for one throws
     * {@code InvalidIdentifierException} out of the middle of a resource reload - which runs inside
     * {@code MinecraftClient}'s constructor, so the launch dies under {@code Initializing game}
     * with a crash report and no client at all. That is not a missing texture, it is every client
     * on the licence.
     *
     * <p>Skipping costs nothing: a name the game refuses to form an id for is a file nothing can
     * ever ask for, so it is also a file a listing may not name.
     */
    public static Identifier idOrNull(String namespace, String path) {
        if (namespace == null || path == null) {
            return null;
        }
        try {
            return Identifier.of(namespace, path);
        } catch (RuntimeException notAnIdentifier) {
            // InvalidIdentifierException, and anything else the game's own parser refuses.
            return null;
        }
    }

    /**
     * The bytes behind {@code assets/<namespace>/<path>}, or <b>null</b> when the core does not
     * carry that file.
     *
     * <p>The namespace gate is the whole point of the cheap path: a lookup for
     * {@code minecraft:...} - which is most of them - is one set lookup and no work at all.
     */
    public static byte[] bytes(String namespace, String path) {
        if (namespace == null || path == null || !carries(namespace)) {
            return null;
        }
        try {
            return NativeBridge.coreResource("assets/" + namespace + "/" + path);
        } catch (Throwable failure) {
            bridgeGone(failure);
            return null;
        }
    }

    /** Every resource path the core carries, or an empty set before the core is injected. */
    public static Set<String> names() {
        if (!bridgeUsable) {
            return Set.of();
        }
        try {
            return orEmpty(NativeBridge.coreResourceNames());
        } catch (Throwable failure) {
            bridgeGone(failure);
            return Set.of();
        }
    }

    /** Every asset namespace the core can serve. */
    public static Set<String> namespaces() {
        if (!bridgeUsable) {
            return Set.of();
        }
        try {
            return orEmpty(NativeBridge.coreAssetNamespaces());
        } catch (Throwable failure) {
            bridgeGone(failure);
            return Set.of();
        }
    }

    /** Whether the core carries a namespace, which is the gate every other call sits behind. */
    private static boolean carries(String namespace) {
        if (!bridgeUsable) {
            return false;
        }
        try {
            return NativeBridge.coreCarriesNamespace(namespace);
        } catch (Throwable failure) {
            bridgeGone(failure);
            return false;
        }
    }

    /** A bridge that answers {@code null} is a bridge that has not been injected yet. */
    private static Set<String> orEmpty(Set<String> names) {
        return names == null ? Set.of() : names;
    }

    /** Remembers the first failure: a client without a core has no core assets, and says so once. */
    private static void bridgeGone(Throwable failure) {
        if (!bridgeUsable) {
            return;
        }
        bridgeUsable = false;
        if (failure instanceof NoClassDefFoundError || failure instanceof ClassNotFoundException) {
            // The class itself is not in this jar. That is the standalone build's shape, not a
            // fault: `standaloneJar` excludes `bootstrap/**` on purpose, so its assets are its own
            // resources and there is nothing to report. Only a bridge that exists and fails gets
            // the log line below.
            return;
        }
        ModLogger.err("Core assets unavailable - the mod's own resources are served instead: "
                + failure, failure);
    }
}

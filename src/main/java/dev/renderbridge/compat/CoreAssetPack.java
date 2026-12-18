package dev.renderbridge.compat;

import net.minecraft.resource.InputSupplier;
import net.minecraft.resource.ResourcePack;
import net.minecraft.resource.ResourcePackInfo;
import net.minecraft.resource.ResourcePackSource;
import net.minecraft.resource.ResourceType;
import net.minecraft.resource.metadata.ResourceMetadataSerializer;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;

/**
 * The core's assets as a {@link ResourcePack}.
 *
 * <p>It is never registered in the pack list - the core is injected long after the pack manager is
 * built, and a pack that arrives late is a pack the game will not scan. What it is, is the thing a
 * served {@link net.minecraft.resource.Resource} points at: every entry the resource manager is
 * handed for a core asset carries this pack, so the id it reports, its metadata and its namespace
 * listing are all answered here instead of by a null.
 *
 * <p>Everything it serves is read out of {@link CoreAssets}, i.e. out of the core's own in-memory
 * jar, one entry at a time and with no copy kept.
 */
final class CoreAssetPack implements ResourcePack {

    /**
     * Where a pack's entries come from.
     *
     * <p>An interface rather than a direct call into {@code NativeBridge} so the pack's own rules -
     * what an {@code Identifier} maps to, which directory listings it answers, which namespaces it
     * claims - are testable without a game, a core or a jar: the test hands in a source of plain
     * strings (see {@code CoreAssetPackTest}).
     */
    interface Source {
        byte[] bytes(String namespace, String path);

        Set<String> names();

        Set<String> namespaces();
    }

    /** The id every served resource reports; short, and the same one on every launch. */
    static final String ID = "renderbridge_core";

    private static final ResourcePackInfo INFO = new ResourcePackInfo(
            ID,
            Text.literal(ID),
            ResourcePackSource.BUILTIN,
            Optional.empty());

    private final Source source;

    CoreAssetPack(Source source) {
        this.source = source;
    }

    @Override
    public InputSupplier<InputStream> openRoot(String... segments) {
        // The pack has no pack.mcmeta on disk: its metadata is this class.
        return null;
    }

    @Override
    public InputSupplier<InputStream> open(ResourceType type, Identifier id) {
        byte[] bytes = bytes(type, id);
        if (bytes == null) {
            return null;
        }
        return () -> new ByteArrayInputStream(bytes);
    }

    /**
     * Lists the core entries under {@code <directory>/<namespace>/<path>}.
     *
     * <p>The list comes from the core's own resource names, so a directory that only exists in the
     * loader jar is not answered here (the loader jar is a real pack and answers it itself), and one
     * that only exists in the core shows up for every reader that enumerates - the language manager,
     * a reloader walking {@code shaders/}, anything that asks for a directory rather than a file.
     */
    @Override
    public void findResources(ResourceType type, String namespace, String path, ResultConsumer consumer) {
        if (namespace == null) {
            return;
        }
        String root = type.getDirectory() + "/" + namespace + "/";
        String start = path == null || path.isEmpty() ? "" : path + "/";
        for (String name : source.names()) {
            if (!name.startsWith(root + start)) {
                continue;
            }
            // Identifiers are relative to the namespace root, not to the directory asked for:
            // a walk of `shaders` still has to yield `shaders/x.vsh`, or nothing can open it.
            String relative = name.substring(root.length());
            byte[] bytes = source.bytes(namespace, relative);
            if (bytes == null) {
                continue;
            }
            // Same rule as the mixin's walk: a name the game cannot address is not listed. An
            // entry a reader could never ask for by id has no place in a directory listing, and
            // forming its id would throw the game's own parser out of a resource reload.
            Identifier id = CoreAssets.idOrNull(namespace, relative);
            if (id == null) {
                continue;
            }
            consumer.accept(id, () -> new ByteArrayInputStream(bytes));
        }
    }

    @Override
    public Set<String> getNamespaces(ResourceType type) {
        if (type != ResourceType.CLIENT_RESOURCES) {
            return Set.of();
        }
        return new LinkedHashSet<>(source.namespaces());
    }

    @Override
    public <T> T parseMetadata(ResourceMetadataSerializer<T> serializer) throws IOException {
        throw new IOException("pack " + ID + " has no metadata");
    }

    @Override
    public ResourcePackInfo getInfo() {
        return INFO;
    }

    @Override
    public void close() {}

    private byte[] bytes(ResourceType type, Identifier id) {
        if (type != ResourceType.CLIENT_RESOURCES || id == null) {
            return null;
        }
        return source.bytes(id.getNamespace(), id.getPath());
    }
}

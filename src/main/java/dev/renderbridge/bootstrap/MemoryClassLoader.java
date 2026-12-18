package dev.renderbridge.bootstrap;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.net.URL;
import java.net.URLClassLoader;
import java.net.URLConnection;
import java.net.URLStreamHandler;
import java.util.HashMap;
import java.util.Map;

/**
 * Loads .class files from in-memory byte arrays.
 * Nothing touches disk — classes live only in JVM heap.
 */
public final class MemoryClassLoader extends URLClassLoader {
    private final Map<String, byte[]> classBytes = new HashMap<>();
    private final Map<String, byte[]> resourceBytes = new HashMap<>();
    /**
     * The namespaces this core carries assets for ({@code assets/<namespace>/...}), built once
     * while the jar is read.
     *
     * <p>It exists so a resource lookup that cannot possibly be ours costs one set lookup and no
     * string building: the game asks the resource manager for tens of thousands of ids while it
     * starts, and every one of them that is not ours has to be answered immediately (see
     * {@code compat/CoreAssets}).
     */
    private final java.util.Set<String> assetNamespaces = new java.util.HashSet<>();

    public MemoryClassLoader(ClassLoader parent) {
        super(new URL[0], parent);
    }

    public void addClass(String name, byte[] bytes) {
        classBytes.put(name, bytes);
    }

    public void addResource(String path, byte[] bytes) {
        resourceBytes.put(path, bytes);
    }

    @Override
    protected Class<?> findClass(String name) throws ClassNotFoundException {
        byte[] bytes = classBytes.get(name);
        if (bytes != null) {
            return defineClass(name, bytes, 0, bytes.length);
        }
        return super.findClass(name);
    }

    /**
     * One in-memory resource's bytes, or <b>null</b> when this core does not carry it.
     *
     * <p>Asset-only on purpose: it never falls back to the class bytes, so a lookup for
     * {@code assets/<ns>/<path>} can only be answered by a real resource entry. That is what lets
     * {@code compat/CoreAssets} hand the game's resource manager an entry it can trust.
     */
    public byte[] resource(String path) {
        if (path == null) return null;
        byte[] bytes = resourceBytes.get(path);
        if (bytes != null) return bytes;
        if (path.startsWith("/")) return resourceBytes.get(path.substring(1));
        return null;
    }

    /** Every resource entry this core carries, for the pack's own directory listings. */
    public java.util.Set<String> resourceNames() {
        return java.util.Collections.unmodifiableSet(resourceBytes.keySet());
    }

    /** The asset namespaces this core can serve, e.g. {@code renderbridge}, {@code rich}. */
    public java.util.Set<String> assetNamespaces() {
        return java.util.Collections.unmodifiableSet(assetNamespaces);
    }

    @Override
    public InputStream getResourceAsStream(String name) {
        byte[] bytes = lookupResource(name);
        if (bytes != null) {
            return new ByteArrayInputStream(bytes);
        }
        return super.getResourceAsStream(name);
    }

    /**
     * Load every entry of a decrypted JAR byte array: classes as classes, the rest
     * as resources.
     *
     * <p>Resources matter: the core jar carries JNA's native library
     * ({@code com/sun/jna/win32-x86-64/jnidispatch.dll}), which no disk installed
     * mod provides. Dropping it leaves JNA loaded but unusable, so every
     * OS-level input path ({@link dev.renderbridge.util.InputApi}'s
     * {@code SendInput} clicks and key presses) silently falls back to in-game
     * synthetic input in production only — the standalone build ships the same
     * library inside its own jar, which is why that one keeps working.
     */
    public void loadFromJarBytes(byte[] jarBytes) throws Exception {
        int classes = 0;
        int resources = 0;
        try (var zis = new java.util.jar.JarInputStream(new ByteArrayInputStream(jarBytes))) {
            java.util.jar.JarEntry entry;
            while ((entry = zis.getNextJarEntry()) != null) {
                if (entry.isDirectory()) continue;
                String name = entry.getName();
                byte[] bytes = zis.readAllBytes();
                if (name.endsWith(".class")) {
                    String className = name.substring(0, name.length() - 6).replace('/', '.');
                    addClass(className, bytes);
                    classes++;
                } else {
                    addResource(name, bytes);
                    resources++;
                    // Index the asset namespace once, here, so a lookup at frame time is a set
                    // lookup and never a string split.
                    if (name.startsWith("assets/")) {
                        int slash = name.indexOf('/', 7);
                        if (slash > 7) assetNamespaces.add(name.substring(7, slash));
                    }
                }
            }
        }
    }

    /**
     * Serves in-memory resources as URLs. JNA does not stream its native library
     * through {@link #getResourceAsStream}: it resolves it with
     * {@code getResource(...)} and copies the stream out, so a resource that only
     * exists in the byte map has to answer URL lookups too.
     */
    @Override
    public URL getResource(String name) {
        byte[] bytes = lookupResource(name);
        if (bytes != null) {
            try {
                return new URL(null, "memory:/" + name, new MemoryHandler(bytes));
            } catch (java.net.MalformedURLException ignored) {
                return null;
            }
        }
        return super.getResource(name);
    }

    /** Looks a resource up under its plain, its root-relative and its class form. */
    private byte[] lookupResource(String name) {
        if (name == null) return null;
        byte[] bytes = resourceBytes.get(name);
        if (bytes != null) return bytes;
        if (name.startsWith("/")) {
            bytes = resourceBytes.get(name.substring(1));
            if (bytes != null) return bytes;
        }
        String classKey = name.endsWith(".class")
                ? name.substring(0, name.length() - 6).replace('/', '.')
                : name.replace('/', '.');
        return classBytes.get(classKey);
    }

    /** Reads one in-memory resource as a URL stream. */
    private static final class MemoryHandler extends URLStreamHandler {
        private final byte[] bytes;

        MemoryHandler(byte[] bytes) {
            this.bytes = bytes;
        }

        @Override
        protected URLConnection openConnection(URL url) {
            return new URLConnection(url) {
                @Override
                public void connect() {
                }

                @Override
                public InputStream getInputStream() {
                    return new ByteArrayInputStream(bytes);
                }

                @Override
                public int getContentLength() {
                    return bytes.length;
                }

                @Override
                public long getContentLengthLong() {
                    return bytes.length;
                }
            };
        }
    }

    /**
     * Load a .class file from a raw byte array (ZIP entry format).
     * Strips the .class extension to get the internal name.
     */
    public void loadClassFromBytes(String entryName, byte[] classData) {
        String internalName = entryName.endsWith(".class")
                ? entryName.substring(0, entryName.length() - 6).replace('/', '.')
                : entryName.replace('/', '.');
        addClass(internalName, classData);
    }

    /**
     * SECURITY: Wipe all class byte arrays after they have been loaded.
     * After defineClass(), the JVM has the class internally.
     * Original bytecode in our map is no longer needed.
     * This prevents memory dump attacks from extracting class files.
     */
    public void wipeClassBytes() {
        for (byte[] bytes : classBytes.values()) {
            java.util.Arrays.fill(bytes, (byte) 0);
        }
        classBytes.clear();

        for (byte[] bytes : resourceBytes.values()) {
            java.util.Arrays.fill(bytes, (byte) 0);
        }
        resourceBytes.clear();
    }
}

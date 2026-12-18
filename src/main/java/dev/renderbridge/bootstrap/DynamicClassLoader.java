package dev.renderbridge.bootstrap;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.security.SecureClassLoader;
import java.util.HashMap;
import java.util.Map;

public final class DynamicClassLoader extends SecureClassLoader {
    private final Map<String, byte[]> classData;
    private final Map<String, byte[]> resources;

    public DynamicClassLoader(byte[] coreBin, ClassLoader parent) {
        super(parent);
        this.classData = new HashMap<>();
        this.resources = new HashMap<>();
        loadJarBytes(coreBin);
    }

    private void loadJarBytes(byte[] data) {
        try (var zis = new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(data))) {
            java.util.zip.ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                if (entry.isDirectory()) continue;
                if (entry.getName().endsWith(".class")) {
                    String className = entry.getName().replace('/', '.').replace(".class", "");
                    byte[] bytes = zis.readAllBytes();
                    classData.put(className, bytes);
                } else {
                    resources.put(entry.getName(), zis.readAllBytes());
                }
                zis.closeEntry();
            }
        } catch (Exception e) {
            throw new RuntimeException("Failed to parse runtime", e);
        }
    }

    @Override
    public Class<?> loadClass(String name) throws ClassNotFoundException {
        synchronized (getClassLoadingLock(name)) {
            Class<?> loaded = findLoadedClass(name);
            if (loaded != null) return loaded;

            byte[] data = classData.get(name);
            if (data != null && data.length > 0 && data[0] != 0) {
                Class<?> c = defineClass(name, data, 0, data.length);
                java.util.Arrays.fill(data, (byte) 0);
                return c;
            }
        }
        return super.loadClass(name);
    }

    @Override
    protected Class<?> findClass(String name) throws ClassNotFoundException {
        byte[] data = classData.get(name);
        if (data != null && data.length > 0 && data[0] != 0) {
            return defineClass(name, data, 0, data.length);
        }
        return super.findClass(name);
    }

    @Override
    public InputStream getResourceAsStream(String name) {
        if (name != null && name.startsWith("/")) name = name.substring(1);
        byte[] data = resources.get(name);
        if (data != null) return new ByteArrayInputStream(data);
        return super.getResourceAsStream(name);
    }

    public Map<String, byte[]> getClassData() {
        return classData;
    }
}
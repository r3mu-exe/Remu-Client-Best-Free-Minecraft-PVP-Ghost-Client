package dev.renderbridge.bootstrap;

import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

public final class JarHasher {
    private JarHasher() {}

    public static File locateOwnJar() {
        try {
            java.net.URL loc = JarHasher.class.getProtectionDomain().getCodeSource().getLocation();
            if (loc == null) return null;
            java.net.URI uri = loc.toURI();
            if ("file".equals(uri.getScheme())) {
                File f = new File(uri);
                if (f.isFile()) return f;
            }
        } catch (Exception ignored) {}
        return null;
    }

    private static List<JarEntry> sortedEntries(JarFile jar) throws Exception {
        List<JarEntry> list = new ArrayList<>();
        Enumeration<JarEntry> en = jar.entries();
        while (en.hasMoreElements()) {
            JarEntry e = en.nextElement();
            String name = e.getName();
            if (e.isDirectory()) continue;
            if (name.equals("remu.lic") || name.equals("renderbridge.key")
                    || name.equals("integrity.sig")) continue;
            list.add(e);
        }
        list.sort((a, b) -> a.getName().compareTo(b.getName()));
        return list;
    }

    private static byte[] readEntry(JarFile jar, JarEntry e) throws Exception {
        try (InputStream in = jar.getInputStream(e)) {
            return in.readAllBytes();
        }
    }

    private static byte[] sha256(byte[] data) throws Exception {
        return MessageDigest.getInstance("SHA-256").digest(data);
    }

    private static String hex(byte[] b) {
        StringBuilder sb = new StringBuilder(b.length * 2);
        for (byte x : b) sb.append(String.format("%02x", x));
        return sb.toString();
    }

    public static String computeJarHash(File jar) throws Exception {
        try (JarFile jf = new JarFile(jar)) {
            StringBuilder payload = new StringBuilder(1 << 20);
            for (JarEntry e : sortedEntries(jf)) {
                byte[] data = readEntry(jf, e);
                payload.append(e.getName()).append(':').append(hex(sha256(data))).append(';');
            }
            return hex(sha256(payload.toString().getBytes(StandardCharsets.UTF_8)));
        }
    }

    public static Map<String, String> computeEntryHashes(File jar, Collection<String> names) throws Exception {
        Map<String, String> out = new HashMap<>();
        try (JarFile jf = new JarFile(jar)) {
            for (String name : names) {
                JarEntry e = jf.getJarEntry(name);
                if (e == null) continue;
                out.put(name, hex(sha256(readEntry(jf, e))));
            }
        }
        return out;
    }
}
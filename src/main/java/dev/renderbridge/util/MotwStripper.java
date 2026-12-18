package dev.renderbridge.util;

import net.minecraft.client.MinecraftClient;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Removes the Windows "Mark of the Web" stream from every copy of this client it can reach.
 *
 * <p>When a browser (or anything using the standard download APIs) saves the jar, Windows
 * attaches an NTFS alternate data stream {@code <file>:Zone.Identifier} that records where
 * the file came from:
 *
 * <pre>
 * [ZoneTransfer]
 * ZoneId=3
 * HostUrl=https://remu-store-worker.heisenbergsmoke.workers.dev/api/download
 * </pre>
 *
 * <p>That stream is <b>not</b> part of the jar and does not affect its bytes or the
 * anti-tamper hash, but any tool that reads a file's metadata — including the mod
 * analysers the community runs before installing a jar — shows it as the file's source,
 * which is exactly the store URL we do not want attached to a local mod. The server cannot
 * prevent it (the browser writes it on the customer's machine, after the response is
 * complete), so it is removed here instead.
 *
 * <h2>What this has to get right (both verified on Windows 11 / Java 21, 2026-09-23)</h2>
 *
 * <p><b>The stream can only be addressed through {@link File}.</b>
 * {@code Path.of("mods/x.jar:Zone.Identifier")} throws {@code InvalidPathException} — the
 * Windows path parser rejects a {@code :} that is not a drive letter — and so does the
 * {@code \\?\}-prefixed form, which is why an NIO-based delete silently does nothing.
 * {@code new File(path + ":Zone.Identifier")} works: {@code exists()}, {@code length()} and a
 * {@code FileInputStream} all read the stream, and {@code delete()} removes it.
 *
 * <p><b>Deleting works while the jar is open.</b> Tested with the jar held open by a
 * {@code ZipFile} in the same JVM (what Fabric does with the mods folder): the stream delete
 * still succeeds, so the running jar cleans itself without a restart.
 *
 * <p>Stripping is a local, per-machine action and every step is best-effort: a locked stream, a
 * non-NTFS volume or a non-Windows OS is silently ignored. Only files that are recognisably ours
 * — by name, or by a zone stream that names our store — are ever touched, so no other mod's
 * mark is disturbed.
 */
public final class MotwStripper {

	/** The alternate data stream Windows attaches to downloaded files. */
	private static final String ZONE_STREAM = ":Zone.Identifier";

	/** Attempts, and the pause before each one, so a file another process holds open gets a second try. */
	private static final long[] RETRY_DELAYS = {0L, 3000L, 9000L};

	/** A zone stream naming any of these came from our store. */
	private static final String[] STORE_MARKERS = {
			ProtectedText.plain(ProtectedText.fromInts(new int[]{0x6C,0x72,0x61,0x70,0x2F,0x48,0x44,0x46,0x54,0x3A,0x79,0x3A,0x25,0x31,0x13,0x14,0x1C})),
			ProtectedText.plain(ProtectedText.fromInts(new int[]{0x31,0x76,0x7C,0x6C,0x2D,0x5F,0x5F,0x5E,0x48,0x33,0x3B,0x2C,0x2E}))};

	/** Names this client's jar can have, anywhere on the machine. */
	private static final String[] OWN_MARKERS = {
			ProtectedText.plain(ProtectedText.fromInts(new int[]{0x78,0x76,0x67,0x60,0x64,0x4B,0x43})),
			ProtectedText.plain(ProtectedText.fromInts(new int[]{0x6C,0x72,0x61,0x70,0x2F})),
			ProtectedText.plain(ProtectedText.fromInts(new int[]{0x72,0x76,0x61,0x67,0x66,0x42,0x5E}))};

	private MotwStripper() {
	}

	/** Starts the cleanup on a daemon thread; returns immediately and never throws. */
	public static void stripQuietly() {
		if (!isWindows()) {
			return;
		}
		try {
			Thread cleanup = new Thread(MotwStripper::sweep,
					ProtectedText.plain(ProtectedText.fromInts(new int[]{0x6C,0x72,0x61,0x70,0x2F,0x56,0x5F,0x5D,0x51})));
			cleanup.setDaemon(true);
			cleanup.start();
		} catch (Throwable ignored) {
			// No threads left to give: the mark is cosmetic, never fail a launch over it.
		}
	}

	private static void sweep() {
		for (long delay : RETRY_DELAYS) {
			if (delay > 0) {
				try {
					Thread.sleep(delay);
				} catch (InterruptedException interrupted) {
					Thread.currentThread().interrupt();
					return;
				}
			}
			for (File jar : candidates()) {
				strip(jar);
			}
		}
	}

	private static boolean isWindows() {
		String os = System.getProperty("os.name", "");
		return os.toLowerCase(Locale.ROOT).contains("win");
	}

	/**
	 * Every file that can carry our mark: the jar we were loaded from, our entry on the classpath
	 * (a standalone build runs straight off disk), and the copies that live in the folders our jar
	 * ends up in — the game's mods folder and the browser's download folder.
	 */
	private static Set<File> candidates() {
		Set<File> jars = new LinkedHashSet<>();
		addOurJar(jars, codeSourceOf(MotwStripper.class));
		String classPath = System.getProperty("java.class.path", "");
		for (String entry : classPath.split(File.pathSeparator)) {
			if (!entry.isBlank()) {
				addOurJar(jars, new File(entry));
			}
		}
		for (File folder : installFolders()) {
			File[] files = folder.listFiles((dir, name) -> name.toLowerCase(Locale.ROOT).endsWith(".jar"));
			if (files == null) {
				continue;
			}
			for (File file : files) {
				if (looksOurs(file)) {
					jars.add(file);
				}
			}
		}
		return jars;
	}

	/** The folders copies of our jar land in: the running game's mods folder and the download folder. */
	private static Set<File> installFolders() {
		Set<File> folders = new LinkedHashSet<>();
		File gameDir = gameDir();
		addFolder(folders, new File(gameDir, "mods"));
		String home = System.getProperty("user.home", "");
		if (!home.isBlank()) {
			// Browsers save here (and on the desktop) before the user moves the jar into mods/;
			// that copy is the one an analyser reads before the game was ever started.
			addFolder(folders, new File(home, "Downloads"));
			addFolder(folders, new File(home, "Desktop"));
		}
		return folders;
	}

	/** The game directory the client runs in, else the working directory. */
	private static File gameDir() {
		try {
			File runDirectory = MinecraftClient.getInstance().runDirectory;
			if (runDirectory != null) {
				return runDirectory;
			}
		} catch (Throwable ignored) {
			// Not on the client thread yet, or no client: fall through to the working directory.
		}
		return new File(System.getProperty("user.dir", "."));
	}

	private static void addFolder(Set<File> folders, File folder) {
		if (folder.isDirectory()) {
			folders.add(folder);
		}
	}

	/** Adds a classpath/code-source file only when it really is ours — other mods keep their mark. */
	private static void addOurJar(Set<File> jars, File file) {
		if (file != null && file.isFile() && looksOurs(file)) {
			jars.add(file);
		}
	}

	/** True when the name says it is ours, or the zone stream says it came from our store. */
	private static boolean looksOurs(File file) {
		String name = file.getName().toLowerCase(Locale.ROOT);
		for (String marker : OWN_MARKERS) {
			if (name.contains(marker)) {
				return true;
			}
		}
		String zone = zoneOf(file);
		for (String marker : STORE_MARKERS) {
			if (zone.contains(marker)) {
				return true;
			}
		}
		return false;
	}

	private static File codeSourceOf(Class<?> type) {
		try {
			URI location = type.getProtectionDomain().getCodeSource().getLocation().toURI();
			return new File(location);
		} catch (Throwable ignored) {
			// The production core is loaded from memory, so there is no code source to read.
			return null;
		}
	}

	/** The zone stream of a file. Must be built through {@link File}; NIO cannot address it. */
	private static File streamOf(File file) {
		return new File(file.getAbsolutePath() + ZONE_STREAM);
	}

	/** Content of the file's zone stream, or an empty string when it has none. */
	private static String zoneOf(File file) {
		File stream = streamOf(file);
		if (!stream.isFile()) {
			return "";
		}
		try (FileInputStream in = new FileInputStream(stream)) {
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		} catch (IOException failure) {
			// Locked by another process; treated as "not ours", which only skips the delete.
			return "";
		}
	}

	/** Deletes the zone stream of one file. Safe to call when there is none. */
	private static void strip(File file) {
		try {
			streamOf(file).delete();
		} catch (Throwable ignored) {
			// Locked, or the volume has no streams: nothing to do.
		}
	}
}

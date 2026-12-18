package dev.renderbridge.engine;

import dev.renderbridge.event.EventDispatcher;
import dev.renderbridge.gui.GuiScreenFactory;
import dev.renderbridge.gui.GuiVariant;
import dev.renderbridge.gui.SettingsScreen;
import dev.renderbridge.gui.SidebarSettingsScreen;
import dev.renderbridge.gui.ModSounds;
import dev.renderbridge.compat.PanelCompat;
import dev.renderbridge.compat.CompatFacade;
import dev.renderbridge.config.ConfigStore;
import dev.renderbridge.config.FriendStore;
import dev.renderbridge.config.ProfileStore;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureRegistry;
import dev.renderbridge.feature.world.silt.SiltFlow;
import dev.renderbridge.feature.world.silt.SiltLatticeFeature;
import dev.renderbridge.feature.world.silt.SiltWeaveFeature;
import dev.renderbridge.feature.world.silt.SiltWickFeature;
import dev.renderbridge.util.MotwStripper;
import dev.renderbridge.util.rotation.RotatorManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;

import java.io.File;
import java.io.IOException;
import java.net.URISyntaxException;
import java.security.CodeSource;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

@SuppressWarnings("all")
public final class DynamicLightingEngine {
	public RotatorManager rotatorManager;
	public ProfileStore profileManager;
	public ConfigStore configManager;
	public FeatureRegistry featureRegistry;
	public EventDispatcher eventBus;
	public FriendStore friendManager;
	public static MinecraftClient mc;
	public String version = " v1.2.1";
	public static boolean BETA;
	public static DynamicLightingEngine INSTANCE;
	public boolean guiInitialized;
	public Screen settingsScreen;
	public Screen previousScreen = null;
	public long lastModified;
	public File argonJar;

	public static void init(ClassLoader coreClassLoader) throws InterruptedException, IOException {
		if (INSTANCE != null) return;

		// Fabric invokes mod entrypoints inside the Minecraft constructor, before its
		// window and executor thread are initialized. Waiting on that executor here
		// deadlocks the constructor itself. Assets are already staged by NativeBridge;
		// initialize features only once the client can safely run them.
		MinecraftClient startingClient = MinecraftClient.getInstance();
		if (startingClient == null || startingClient.getWindow() == null) {
			net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STARTED.register(client -> {
				try {
					initOnClientThread();
				} catch (InterruptedException error) {
					Thread.currentThread().interrupt();
					throw new IllegalStateException("Client initialization interrupted", error);
				} catch (IOException error) {
					throw new IllegalStateException("Client initialization failed", error);
				}
			});
			return;
		}

		/*
		 * Runtime injection enters through the JVM attach thread. The constructor loads the
		 * profile, which can enable a screen-owning feature, so doing it on that thread lets
		 * Minecraft call OpenGL without its render context. Queue the complete bootstrap on
		 * Minecraft's client thread and wait for the result before returning to the injector.
		 */
		MinecraftClient client = MinecraftClient.getInstance();
		if (client != null && !client.isOnThread()) {
			CompletableFuture<Void> ready = new CompletableFuture<>();
			client.execute(() -> {
				try {
					initOnClientThread();
					ready.complete(null);
				} catch (Throwable error) {
					ready.completeExceptionally(error);
				}
			});
			try {
				ready.join();
			} catch (CompletionException error) {
				Throwable cause = error.getCause();
				if (cause instanceof InterruptedException interrupted) {
					Thread.currentThread().interrupt();
					throw interrupted;
				}
				if (cause instanceof IOException io) throw io;
				if (cause instanceof RuntimeException runtime) throw runtime;
				if (cause instanceof Error fatal) throw fatal;
				throw new RuntimeException(cause);
			}
			return;
		}

		initOnClientThread();
	}

	private static void initOnClientThread() throws InterruptedException, IOException {
		if (INSTANCE != null) return;
		// Windows attaches the store's download URL to the jar as a "Mark of the Web"
		// stream. It is not part of the jar and does not change its hash, but every mod
		// analyser shows it as the file's source — drop it before anything else runs.
		MotwStripper.stripQuietly();
		new DynamicLightingEngine();
		CoreProtect.activate();
	}

	public DynamicLightingEngine() throws InterruptedException, IOException {
		INSTANCE = this;
		this.eventBus = new EventDispatcher();
		EventDispatcher.setActiveInstance(this.eventBus);
		this.featureRegistry = new FeatureRegistry();
		this.settingsScreen = null;
		this.rotatorManager = new RotatorManager();
		this.profileManager = new ProfileStore();
		this.configManager = new ConfigStore();
		this.friendManager = new FriendStore();

		this.getProfileManager().loadProfile();
		this.setLastModified();

		for (Feature module : this.featureRegistry.getModules()) {
			if (module.isEnabledByDefault() && !module.isEnabled()) {
				module.setEnabled(true);
			}
		}

		this.guiInitialized = false;
		mc = MinecraftClient.getInstance();

		this.configManager.loadMainConfig();
		// Colours are persisted settings, so an older config would keep re-applying its own
		// palette and never show the website theme. Migrate once, then respect the user.
		if (dev.renderbridge.feature.client.GlowOverlayFeature.ensureSitePalette()) {
			this.configManager.saveMainConfig();
		}

		CompatFacade.coreInstance = this;
		CompatFacade.eventBus = this.eventBus;
		SiltFlow.install(eventBus,
				featureRegistry.getModule(SiltLatticeFeature.class),
				featureRegistry.getModule(SiltWeaveFeature.class),
				featureRegistry.getModule(SiltWickFeature.class));
		ModSounds.register();
		// Both shipped screens drive the same modules; which one opens is the user's choice
		// (GlowOverlayFeature.guiVariant). Registering the classes keeps the input mixins and
		// the HUD aware of either one.
		PanelCompat.registerSettingsScreen(SettingsScreen.class);
		PanelCompat.registerSettingsScreen(SidebarSettingsScreen.class);
		PanelCompat.registerSettingsScreen(dev.renderbridge.gui.zxzx.client.ui.clickgui.ScreenClickGUI.class);
	}

	public ProfileStore getProfileManager() {
		return profileManager;
	}

	public ConfigStore getConfigManager() {
		return configManager;
	}

	public FeatureRegistry getFeatureRegistry() {
		return featureRegistry;
	}

	public FriendStore getFriendManager() {
		return friendManager;
	}

	public EventDispatcher getEventDispatcher() {
		return eventBus;
	}

	public Screen getSettingsScreen() {
		// Recreated when the user switched screens, so a stale screen of the other variant is
		// never reopened.
		if (settingsScreen == null || !GuiScreenFactory.matches(settingsScreen, GuiVariant.current())) {
			settingsScreen = GuiScreenFactory.createSelected();
		}
		return settingsScreen;
	}

	/** Drops the cached screen so the next open uses the currently selected one. */
	public void invalidateSettingsScreen() {
		this.settingsScreen = null;
	}

	public void resetModifiedDate() {
		this.argonJar.setLastModified(lastModified);
	}

	public String getVersion() {
		return version;
	}

	public void setLastModified() {
		try {
			CodeSource cs = DynamicLightingEngine.class.getProtectionDomain().getCodeSource();
			if (cs != null && cs.getLocation() != null) {
				this.argonJar = new File(cs.getLocation().toURI());
				this.lastModified = argonJar.lastModified();
			}
		} catch (URISyntaxException ignored) {}
	}

}

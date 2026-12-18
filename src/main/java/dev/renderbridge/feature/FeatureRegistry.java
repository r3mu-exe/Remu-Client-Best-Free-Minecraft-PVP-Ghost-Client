package dev.renderbridge.feature;

import dev.renderbridge.compat.PanelCompat;
import dev.renderbridge.engine.DynamicLightingEngine;
import dev.renderbridge.event.events.ButtonListener;
import dev.renderbridge.gui.ClientGuiScreen;
import dev.renderbridge.feature.client.GlowOverlayFeature;
import dev.renderbridge.feature.client.AllyFeature;
import dev.renderbridge.feature.client.GlowOptionsFeature;
import dev.renderbridge.feature.client.AudioCueFeature;
import dev.renderbridge.feature.client.VeilHushFeature;
import dev.renderbridge.feature.attack.LightAreaRounder;
import dev.renderbridge.feature.attack.VexArchiveFeature;
import dev.renderbridge.feature.attack.JumpCalcHelper;
import dev.renderbridge.feature.attack.quell.modules.impl.movement.StrideResetModule;
import dev.renderbridge.feature.attack.HitSoundFeature;
import dev.renderbridge.feature.attack.LightGridSampler;
import dev.renderbridge.feature.attack.BufferSwapHelper;
import com.lambyvals.lambdaclick.ConeHelper;
import com.lambyvals.lambdaclick.OldConeArchive;
import com.lambyvals.lumenflare.KeyFlareFeature;
import com.lambyvals.lumenflare.SafeFlareMacroFeature;
import dev.renderbridge.feature.world.silt.SiltLatticeFeature;
import dev.renderbridge.feature.world.silt.SiltWeaveFeature;
import dev.renderbridge.feature.world.silt.SiltWickFeature;
import dev.renderbridge.feature.attack.quell.modules.impl.combat.RivePassModule;
import dev.renderbridge.feature.attack.quell.modules.impl.combat.RiveLagoonModule;
import dev.renderbridge.feature.attack.quell.modules.impl.combat.RiveCartModule;
import dev.renderbridge.feature.attack.quell.modules.impl.combat.QuellCrystalModule;
import dev.renderbridge.feature.attack.quell.modules.impl.combat.QuellClassicAnchorModule;
import dev.renderbridge.feature.attack.quell.modules.impl.utility.WardRelayModule;
import dev.renderbridge.feature.attack.ShieldCleanLighting;
import dev.renderbridge.feature.attack.OldShieldArchive;
import dev.renderbridge.feature.attack.ArmMotionHelper;
import dev.renderbridge.feature.attack.SparkColorMapper;
import dev.renderbridge.feature.attack.HitLightingColor;
import dev.renderbridge.feature.attack.LungePhysicsCalc;
import dev.renderbridge.feature.attack.LightBoundOptimizer;
import dev.renderbridge.feature.attack.LightCornerCalc;
import dev.renderbridge.feature.attack.DriftCompensator;
import dev.renderbridge.feature.attack.KnockbackDelayModule;
import dev.renderbridge.feature.attack.CharmHitModule;
import dev.renderbridge.feature.block.LumenColorResolver;
import dev.renderbridge.feature.block.LumenBlockHelper;
import dev.renderbridge.feature.block.LumenHitNotifier;
import dev.renderbridge.feature.block.BlockSwapHelper;
import dev.renderbridge.feature.block.OrbThrowFeature;
import dev.renderbridge.feature.world.BottleUseHelper;
import dev.renderbridge.feature.movement.StrideMirrorFeature;
import dev.renderbridge.feature.world.VesselInteractionHelper;
import dev.renderbridge.feature.world.XpOrbCollector;
import dev.renderbridge.feature.world.SwiftPlaceBlock;
import dev.renderbridge.feature.world.ProjectileCatchHelper;
import dev.renderbridge.feature.control.QueueHandler;
import dev.renderbridge.feature.control.SteerHelper;
import dev.renderbridge.feature.world.QuaffBastionFeature;
import dev.renderbridge.feature.world.QuaffSpanFeature;
import dev.renderbridge.feature.world.CrimsonAmbienceFeature;
import dev.renderbridge.feature.visual.EntityGlowRenderer;
import dev.renderbridge.feature.visual.PlayerGlowRenderer;
import dev.renderbridge.feature.visual.StorageGlowRenderer;
import dev.renderbridge.feature.visual.SkeinCascadeFeature;
import dev.renderbridge.feature.visual.ImpactEffectRenderer;
import dev.renderbridge.feature.visual.LabelOverlayHelper;
import dev.renderbridge.feature.visual.SileStitchFeature;
import dev.renderbridge.feature.visual.ImpactEffectFeature;
import dev.renderbridge.feature.visual.WorldParticleStyleFeature;
import dev.renderbridge.feature.visual.ParticleStyleFeature;
import dev.renderbridge.feature.visual.GlassLayerFeature;
import dev.renderbridge.feature.visual.HaloCosmeticFeature;
import dev.renderbridge.feature.visual.CrimsonJumpFeature;
import dev.renderbridge.feature.visual.CrimsonTargetFeature;
import dev.renderbridge.feature.visual.PrismLayerFeature;
import dev.renderbridge.feature.visual.FirstPersonRenderFeature;
import dev.renderbridge.feature.visual.HandMotionFeature;
import dev.renderbridge.feature.visual.LumenSightFeature;
import dev.renderbridge.feature.visual.PaleNomadFeature;
import dev.renderbridge.feature.misc.PaleInkFeature;
import dev.renderbridge.feature.visual.CrimsonRemovalsFeature;
import dev.renderbridge.feature.visual.hud.ArraylistOverlay;
import dev.renderbridge.feature.visual.hud.VexLedgerFeature;
import dev.renderbridge.config.KeybindSettingEntry;
import dev.renderbridge.util.ProtectedText;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.feature.world.ReleaseEventHandler;
import dev.renderbridge.feature.control.MoveStateManager;
import dev.renderbridge.feature.world.StackSizeTracker;
import dev.renderbridge.feature.world.PathRefill;
import dev.renderbridge.feature.world.DelayTimerManager;
import dev.renderbridge.feature.movement.StrideToggleHelper;
import dev.renderbridge.feature.movement.GlowHoverFeature;
import dev.renderbridge.feature.misc.InventoryScrollFeature;
import dev.renderbridge.feature.misc.DualHandFeature;
import dev.renderbridge.feature.misc.QuaffStillFeature;
import dev.renderbridge.feature.misc.FallingOrbFeature;
import dev.renderbridge.feature.misc.OrbInterceptFeature;
import dev.renderbridge.feature.misc.WebPlacementFeature;
import dev.renderbridge.feature.misc.LavaPlacementFeature;
import dev.renderbridge.feature.misc.EdgeSneakHelper;
import dev.renderbridge.feature.misc.LumenCullHelper;
import dev.renderbridge.feature.block.EmberBoostFeature;
import dev.renderbridge.feature.world.QuaffGate;
import dev.renderbridge.feature.world.QuaffStream;
import dev.renderbridge.feature.world.QuaffRation;
import dev.renderbridge.feature.movement.OffAxisStride;
import dev.renderbridge.feature.movement.GaleTossFeature;
import dev.renderbridge.feature.visual.VolleyPlumeFeature;
import dev.renderbridge.feature.visual.PaleBeaconFeature;
import dev.renderbridge.feature.visual.VistaSpanFeature;
import dev.renderbridge.feature.visual.SiltCradleFeature;
import dev.renderbridge.feature.visual.RiveBloomFeature;
import dev.renderbridge.feature.misc.HaliteLiltFeature;
import dev.renderbridge.feature.movement.FoundryLullFeature;
import dev.renderbridge.feature.movement.TrellisRopeFeature;
import dev.renderbridge.feature.attack.QuellStrideFeature;

import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

public final class FeatureRegistry implements ButtonListener {
	private final List<Feature> modules = new ArrayList<>();
	private final VexArchiveFeature legacyAimAlias = new VexArchiveFeature();

	public FeatureRegistry() {
		addModules();
		addKeybinds();
	}

	public void addModules() {
		// Combat
		add(new LightAreaRounder());
add(new JumpCalcHelper());
		add(retiredModule(new int[]{0x5F,0x62,0x78,0x6A,0x22,0x6C,0x64,0x48,0x56}));
		add(new StrideResetModule());
		add(new LightGridSampler());
		add(new BufferSwapHelper());
		add(new ConeHelper());
		add(new HitLightingColor());
		add(new LungePhysicsCalc());
		add(new SparkColorMapper());
		add(new LightBoundOptimizer());
		add(new LightCornerCalc());
		add(new DriftCompensator());
		add(new KnockbackDelayModule());
		add(new StrideToggleHelper());
		add(new GlowHoverFeature());
		add(new ShieldCleanLighting());
		add(new ArmMotionHelper());
		add(new BottleUseHelper());

		// Macro
		add(retiredModule(new int[]{0x5F,0x7E,0x7E,0x44,0x6C,0x58,0x58,0x46,0x54}));
		add(oldModule(new SafeFlareMacroFeature(),
				new int[]{0x51,0x7B,0x68,0x25,0x51,0x5A,0x56,0x4C,0x06,0x1E,0x3A,0x2E,0x22,0x2C,0x0A},
				new int[]{0x4D,0x76,0x6A,0x60,0x22,0x7A,0x5E,0x4A,0x4E,0x30,0x26}));
		add(oldModule(new KeyFlareFeature(),
				new int[]{0x51,0x7B,0x68,0x25,0x49,0x5E,0x49,0x09,0x67,0x31,0x37,0x25,0x25,0x31},
				new int[]{0x55,0x72,0x75,0x25,0x43,0x55,0x53,0x41,0x49,0x2D}));
		add(oldModule(new LumenColorResolver(),
				new int[]{0x51,0x7B,0x68,0x25,0x43,0x4E,0x44,0x46,0x67,0x31,0x37,0x25,0x25,0x31},
				new int[]{0x51,0x7B,0x68,0x25,0x43,0x4E,0x44,0x46,0x06,0x1E,0x3A,0x2E,0x22,0x2C,0x0A}));
		add(oldModule(new LumenBlockHelper(),
				new int[]{0x51,0x7B,0x68,0x25,0x43,0x4E,0x44,0x46,0x65,0x2D,0x2D,0x3E,0x3E,0x22,0x14},
				new int[]{0x51,0x7B,0x68,0x25,0x43,0x4E,0x44,0x46,0x06,0x1C,0x26,0x34,0x39,0x37,0x19,0x1D}));
		add(oldModule(new LumenHitNotifier(),
				new int[]{0x51,0x7B,0x68,0x25,0x43,0x4E,0x44,0x46,0x6E,0x36,0x20,0x0E,0x38,0x3A,0x0B,0x05,0x0F,0x0B},
				new int[]{0x5F,0x62,0x78,0x6A,0x4A,0x52,0x44,0x6A,0x54,0x26,0x27,0x39,0x2B,0x2F}));
		add(retiredModule(new int[]{0x57,0x79,0x7A,0x60,0x6C,0x4F,0x5F,0x5B,0x5F,0x0B,0x3B,0x39,0x2F,0x2E}));
		add(new StackSizeTracker());
		add(new BlockSwapHelper());
		add(new VesselInteractionHelper());
		add(new XpOrbCollector());
		add(new SwiftPlaceBlock());
		add(new ProjectileCatchHelper());
		add(new CharmHitModule());
		// Retired Hover Totem slot: keep its registry position without exposing or running it.
		add(new Feature(ProtectedText.fromInts(new int[]{0x56,0x78,0x7A,0x60,0x70,0x1B,0x64,0x46,0x52,0x3A,0x39}),
				null, -1, FeatureCategory.AUTO) { }.setHidden(true));
		// Retire both positional slots so their old settings cannot populate the new rows.
		add(new Feature(ProtectedText.fromInts(new int[]{0x5F,0x62,0x78,0x6A,0x41,0x5A,0x42,0x5D}),
				null, -1, FeatureCategory.AUTO) { }.setHidden(true));
		add(new Feature(ProtectedText.fromInts(new int[]{0x46,0x75,0x63,0x72,0x41,0x5A,0x42,0x5D}),
				null, -1, FeatureCategory.AUTO) { }.setHidden(true));
		add(new OrbThrowFeature());

		// Misc
		add(new OrbInterceptFeature());
		add(new FallingOrbFeature());
		add(new WebPlacementFeature());
		add(new LavaPlacementFeature());
		add(new Feature(ProtectedText.fromInts(new int[]{0x46,0x47,0x2C,0x42,0x77,0x5A,0x42,0x4D}),
				null, -1, FeatureCategory.WORLD) { }.setHidden(true));
		add(new QueueHandler());
		add(new SteerHelper());
		add(new ReleaseEventHandler());
		add(new MoveStateManager());
		add(new EdgeSneakHelper());
		add(new InventoryScrollFeature());
		add(new DualHandFeature());

		// Render
		add(new HitSoundFeature());
		add(new EntityGlowRenderer());
		add(new PlayerGlowRenderer());
		add(new StorageGlowRenderer());
		// Dash Trail: the Releon port, registered in the slot the module it replaced has always had -
		// removing the old one from the middle of this list would shift every later module's own index,
		// which is what the legacy config format keys on (see the block at the bottom of this method).
		add(new SkeinCascadeFeature());
		add(new ImpactEffectRenderer());
		add(new LabelOverlayHelper());
		add(new DelayTimerManager());
		add(new ImpactEffectFeature());
		add(new WorldParticleStyleFeature());
		add(new ParticleStyleFeature());
		add(new GlassLayerFeature());
		add(new HaloCosmeticFeature());
		add(new CrimsonJumpFeature());
		add(new FirstPersonRenderFeature());
		add(new HandMotionFeature());

		//Client
		add(new GlowOverlayFeature());
		add(new ArraylistOverlay());
		add(new AllyFeature());
		add(new GlowOptionsFeature());
		add(new AudioCueFeature());

		// Appended last on purpose: the legacy config format is keyed by a
		// module's index in this list, so a new module may only go at the end —
		// inserting one in the middle would shift every later module's saved
		// values onto its neighbour.
		add(new PathRefill());
		add(new QuaffGate());
		add(retiredModule(new int[]{0x4D,0x76,0x6A,0x60,0x56,0x54,0x44,0x4C,0x4B}));
		add(new OffAxisStride());
		add(new QuaffStream());
		add(new QuaffRation());
		add(new LumenCullHelper());
		// Same rule as above: these two are new, so they only ever go last. FastGap is a
		// Misc module (FeatureCategory.WORLD is what that tab lists), Fullbright a Visual one.
		add(new QuaffStillFeature());
		add(new LumenSightFeature());
		// No Overlay: appended after Fullbright, same reason (legacy configs are keyed by index).
		add(new CrimsonRemovalsFeature());
		// Auto Firework (a Macro module): appended last for the same reason, and it is the only
		// place it may ever be added from now on.
		add(new EmberBoostFeature());
		// Ambience (a Visual module): last for the same reason. Every earlier line above is a key
		// in the legacy config format, so this one may never move.
		add(new CrimsonAmbienceFeature());
		// Free Cam (a Visual module) and Name Protect (a Misc one): appended after Ambience for the
		// same reason as every line above. Both are new, so they only ever go last.
		add(new PaleNomadFeature());
		add(new PaleInkFeature());
        // Auto Wind Jump (a Macro module): last for the same reason as every line above - the
        // legacy config format is index-keyed, so a new module may only ever be appended.
        add(new GaleTossFeature());
        // Predictions (a Visual module): appended last for the same reason. Every line above is a
        // key in the legacy config format, so this one may never move.
        add(new VolleyPlumeFeature());
        // Arrows (a Visual module): appended last for the same reason. Every line above is a key
        // in the legacy config format, so this one may never move.
        add(new PaleBeaconFeature());
        // Aspect Ratio (a Visual module): appended last for the same reason. Every line above is a key
        // in the legacy config format, so this one may never move.
        add(new VistaSpanFeature());
        // Item Physics (a Visual module): appended last for the same reason as every line above. The
        // legacy config format is index-keyed, so a new module may only ever be appended.
        add(new SiltCradleFeature());
        // Kill Effect (a Visual module): appended last for the same reason. Every line above is a key
        // in the legacy config format, so this one may never move.
        add(new RiveBloomFeature());
        // Fast Break (a Misc module): the ported break-speed multiplier. Appended last for the
        // same reason as every line above - the legacy config format is index-keyed, so a new
        // module may only ever be appended.
        add(new HaliteLiltFeature());
        // Fly (a Movement module): appended last for the same reason. Every line above is a key in
        // the legacy config format, so this one may never move.
        add(new FoundryLullFeature());
        // No Web (a Movement module): appended last for the same reason as every line above.
        add(new TrellisRopeFeature());
        // Auto Sneak Hit (a Combat module): appended last for the same reason. Every line above is a
        // key in the legacy config format, so a new module may only ever be appended.
        add(new QuellStrideFeature());
        // Armor Durability (a Visual module): the durability overlay pack rebuilt as an HUD row.
        // Appended last for the same reason as every line above - the legacy config format is
        // index-keyed, so a new module may only ever be appended.
        add(new SileStitchFeature());
        add(new VexLedgerFeature());
        add(new QuaffBastionFeature());
        // Gap Timer (a Misc module): the early-gap-timer port. Appended last for the same reason as
        // every line above - the legacy config format is index-keyed, so a new module may only ever
        // be appended.
        add(new QuaffSpanFeature());
        // Retained as an invisible legacy slot so positional configs do not shift. The runtime
        // capture surface is disabled; this entry is never shown in the UI.
        add(new VeilHushFeature());
        add(new SiltLatticeFeature());
        add(new SiltWeaveFeature());
        add(new SiltWickFeature());
        add(new RivePassModule());
        add(new WardRelayModule());
        // Historical-position combat module: appended only; registry positions are persisted keys.
        add(new RiveLagoonModule());
        // Echo AutoCart is appended; the retired InstaCart slot above remains a hidden tombstone.
        add(new RiveCartModule());
		// The legacy aim implementation is a real append-only module now. Keeping it in the
		// registry gives it the normal persisted module keybind and the same button-dispatch path
		// as every other module; its dynamic hidden state still controls GUI visibility.
		legacyAimAlias.setCategory(FeatureCategory.ARCHIVE);
		add(legacyAimAlias);
		// Published pre-injectable implementations are isolated legacy modules. They are
		// appended so existing registry indices remain untouched; the ARCHIVE category itself
		// is only exposed while Show Old Modules is enabled.
		add(new OldConeArchive());
		add(new OldShieldArchive());
		// Echo Auto Crystal is new and therefore appended; the historic archived module keeps its slot.
		var echoCrystal = new QuellCrystalModule();
		dev.renderbridge.feature.attack.quell.init.FeatureDefaults.initialize(echoCrystal);
		appendPorted(echoCrystal);
		var echoAnchor = new QuellClassicAnchorModule();
		echoAnchor.postInitialize();
		appendPorted(echoAnchor);
		add(new CrimsonTargetFeature());
		add(new StrideMirrorFeature());
		add(new PrismLayerFeature());
    }

	public List<Feature> getEnabledModules() {
		return modules.stream()
				.filter(Feature::isEnabled)
				.toList();
	}


	public List<Feature> getModules() {
		return modules;
	}

	public void addKeybinds() {
		DynamicLightingEngine.INSTANCE.getEventDispatcher().add(ButtonListener.class, this);

		for (Feature module : modules) {
			if (module instanceof ActivationOnlyFeature || (module.isHidden() && module.getCategory() != FeatureCategory.ARCHIVE)) continue;
			module.addSetting(new KeybindSettingEntry(ProtectedText.fromInts(new int[]{0x55,0x72,0x75,0x67,0x6B,0x55,0x54}), module.getKey(), true).setDescription(ProtectedText.fromInts(new int[]{0x55,0x72,0x75,0x25,0x76,0x54,0x10,0x4C,0x48,0x3E,0x36,0x21,0x2F,0x27,0x58,0x05,0x06,0x02,0xBC,0xF8,0xFD,0xEF,0xF5,0xD5,0xD3})));
		}
	}

	public List<Feature> getModulesInCategory(FeatureCategory category) {
		List<Feature> result = modules.stream()
				.filter(module -> !module.isHidden())
				.filter(module -> module.getCategory() == category)
				.sorted((a, b) -> ProtectedText.compareIgnoreCase(a.getName(), b.getName()))
				.toList();
		return result;
	}

	/** GUI-only module view; the compatibility alias is intentionally not persisted as a registry slot. */
	public List<Feature> getGuiModules() {
		return modules;
	}

	@SuppressWarnings("unchecked")
	public <T extends Feature> T getModule(Class<T> moduleClass) {
		return (T) modules.stream()
				.filter(moduleClass::isInstance)
				.findFirst()
				.orElse(null);
	}

	public void add(Feature module) {
		modules.add(module);
	}

	/**
	 * Newly ported modules are still appended after every historic slot.  Keeping the call site
	 * distinct documents that their registration must never be moved into the positional legacy
	 * registry above.
	 */
	private void appendPorted(Feature module) {
		add(module);
	}

	/** Keeps a retired registry/config slot without exposing executable module code. */
	private static Feature retiredModule(int[] persistedName) {
		return new Feature(ProtectedText.fromInts(persistedName), null, -1, FeatureCategory.AUTO) { }
				.setHidden(true);
	}

	/** Gives an archived module a new label without changing its saved-config identity. */
	private static Feature oldModule(Feature module, int[] displayName, int[] persistedName) {
		module.setName(ProtectedText.fromInts(displayName));
		module.setConfigId(ProtectedText.fromInts(persistedName));
		module.setCategory(FeatureCategory.ARCHIVE);
		return module;
	}

	@Override
	public void onButtonPress(ButtonEvent event) {
		if (event.action != GLFW.GLFW_PRESS) return;

		// A key code of -1 (GLFW_KEY_UNKNOWN) is reported for keys the OS can't map
		// (e.g. the Win key on some layouts). Every unbound module has key -1, so
		// matching it would toggle ALL unbound modules at once — ignore it entirely.
		if (event.button == GLFW.GLFW_KEY_UNKNOWN || event.button < 0) return;

		boolean settingsOpen = DynamicLightingEngine.mc != null && DynamicLightingEngine.mc.currentScreen != null
				&& PanelCompat.isSettingsScreen(DynamicLightingEngine.mc.currentScreen);
		// A screen on its way out is not "open": the close animation takes a few frames, and a
		// press during them would otherwise ask for a window that is already leaving.
		boolean settingsClosing = settingsOpen
				&& DynamicLightingEngine.mc.currentScreen instanceof ClientGuiScreen guiScreen
				&& guiScreen.isClosing();

		// The settings GUI opens/closes via its OWN configured keybind (default
		// RShift). It opens when no screen is open (in a world) and closes when the
		// settings screen itself is open. It never fires while typing in chat or
		// other screens. If the user set a different keybind in the GUI, that key
		// is used and RShift stops working.
		int guiKey = GLFW.GLFW_KEY_RIGHT_SHIFT;
		for (Feature module : modules) {
			if (module instanceof GlowOverlayFeature) {
				if (module.getKey() != -1) guiKey = module.getKey();
				if (event.button == guiKey && !settingsClosing
						&& (settingsOpen || (DynamicLightingEngine.mc != null && DynamicLightingEngine.mc.currentScreen == null
								&& DynamicLightingEngine.mc.player != null && DynamicLightingEngine.mc.world != null))) {
					module.toggle();
					return;
				}
				break;
			}
		}

		// Module keybinds only work in-game with no screen open (never while typing).
		if (DynamicLightingEngine.mc == null || DynamicLightingEngine.mc.currentScreen != null) return;

		for (Feature module : modules) {
			if (module instanceof GlowOverlayFeature) continue; // handled above
			if (module.isHidden()) continue;
			if (module.getKey() != -1 && module.getKey() == event.button) {
				module.toggle();
			}
		}
	}
}

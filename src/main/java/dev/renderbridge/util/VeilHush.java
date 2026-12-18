package dev.renderbridge.util;

import dev.renderbridge.engine.DynamicLightingEngine;
import dev.renderbridge.feature.FeatureRegistry;
import dev.renderbridge.feature.client.VeilHushFeature;
import dev.renderbridge.render.overlay.StageSurface;


/**
 * The render-side read of {@link VeilHushFeature}.
 *
 * <p>Every draw entry point asks this class instead of looking the module up itself, so the
 * answer is one place: the module is enabled and the family's switch is on. A null registry (the
 * very first frames, before the engine is built) reads as "not hidden", which is the safe default
 * for a feature that must never take the interface away from the player.
 *
 * <p>There is only one behaviour now, and the two answers are <b>where</b> the drawing goes:
 *
 * <ul>
 *   <li>The capture surface can carry the family ({@link #overlaysLedger()},
 *       {@link #overlaysPanels()}): {@code FrameManager} binds the excluded window's target and
 *       the player sees the pass on it while a recording does not.</li>
 *   <li>It cannot - an exclusive-fullscreen game, a refused window, or simply the first frames
 *       before it exists: the pass draws on the game window exactly as it would with the module
 *       off. The fallback is "the capture sees it too", never "the player sees nothing".</li>
 * </ul>
 *
 * <p><b>Only the passes this client draws itself can move.</b> A pass that draws through vanilla's
 * {@code DrawContext} lands in the game's own framebuffer no matter what - there is no second
 * context involved - so those hide locally through {@link #mutesNativeHud()}, and only while the
 * surface is actually carrying; with no surface up they keep drawing, so a fullscreen player is
 * never left looking at a HUD that lost half its pieces. The world-space families stay in the 3D
 * pass and answer to their own row ({@link #mutesVista()}).
 */
public final class VeilHush {
	private VeilHush() {
	}

	/** Stream Proof is on. This is the ask, not the ability: the surface may still be missing. */
	public static boolean streamProofOn() {
		return active() != null;
	}

	/** The 2D ledger family is carried by the capture surface right now. */
	public static boolean overlaysLedger() {
		return ledgerRowOn() && surfaceCarries();
	}

	/** The ClickGUI family is carried by the capture surface right now. */
	public static boolean overlaysPanels() {
		return panelRowOn() && surfaceCarries();
	}

	/**
	 * The HUD pieces that go through vanilla's {@code DrawContext} hide <b>only while the surface
	 * carries</b>.
	 *
	 * <p>They are composited into the game's own framebuffer before the frame is blitted, so there
	 * is no way to lift them into the capture-excluded window - a piece that kept drawing locally
	 * while the rest moved would sit on the stream. With no surface up (exclusive fullscreen, a
	 * refused window) nothing is protected anyway, so hiding them would only blind the player.
	 */
	public static boolean mutesNativeHud() {
		return ledgerRowOn() && surfaceCarries();
	}

	/** World-space overlays: they live in the 3D pass and can only ever be hidden. */
	public static boolean mutesVista() {
		VeilHushFeature feature = active();
		return feature != null && feature.mutesVista();
	}

	private static boolean ledgerRowOn() {
		VeilHushFeature feature = active();
		return feature != null && feature.carriesLedger();
	}

	private static boolean panelRowOn() {
		VeilHushFeature feature = active();
		return feature != null && feature.carriesPanels();
	}

	private static boolean surfaceCarries() {
		return active() != null && StageSurface.INSTANCE.ready();
	}

	private static VeilHushFeature active() {
		DynamicLightingEngine engine = DynamicLightingEngine.INSTANCE;
		if (engine == null) return null;
		FeatureRegistry registry = engine.getFeatureRegistry();
		if (registry == null) return null;
		VeilHushFeature feature = registry.getModule(VeilHushFeature.class);
		return feature != null && feature.isEnabled() ? feature : null;
	}
}

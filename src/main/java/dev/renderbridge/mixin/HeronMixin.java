package dev.renderbridge.mixin;

import dev.renderbridge.compat.CompatFacade;
import net.minecraft.client.gui.hud.InGameOverlayRenderer;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(InGameOverlayRenderer.class)
public class HeronMixin {
	@Inject(method = "renderFireOverlay", at = @At("HEAD"), cancellable = true)
	private static void removeFire(CallbackInfo ci) {
		if (CompatFacade.removesVisual(CompatFacade.REMOVE_FIRE)) ci.cancel();
	}

	@Inject(method = "renderInWallOverlay", at = @At("HEAD"), cancellable = true)
	private static void removeWall(CallbackInfo ci) {
		if (CompatFacade.removesVisual(CompatFacade.REMOVE_WALL)) ci.cancel();
	}

	@Inject(method = "renderUnderwaterOverlay", at = @At("HEAD"), cancellable = true)
	private static void removeWater(CallbackInfo ci) {
		if (CompatFacade.removesVisual(CompatFacade.REMOVE_WATER)) ci.cancel();
	}
	/**
	 * No Overlay: skips the whole {@code screenEffects} pass of
	 * {@code InGameOverlayRenderer.renderOverlays}, which is what covers the first-person view:
	 *
	 * <ul>
	 *   <li>the block texture drawn while your head is inside a block;</li>
	 *   <li>the underwater tint;</li>
	 *   <li>the fire on the camera;</li>
	 *   <li>the floating item image — this is the totem pop: the packet handler calls
	 *       {@code GameRenderer.showFloatingItem}, which only ever draws from here, so with the
	 *       pass cancelled the pop simply never appears. Its 40-tick timer still runs down in
	 *       {@code GameRenderer.tick}, so nothing is left pending when the module is switched
	 *       off.</li>
	 * </ul>
	 *
	 * <p>Everything is gated on the module flag, so the pass runs untouched while No Overlay is
	 * off, and the argument vanilla passes in ({@code hideHud}) is left alone.
	 */
	@Inject(method = "renderOverlays(ZFLnet/minecraft/client/render/command/OrderedRenderCommandQueue;)V",
			at = @At("HEAD"), cancellable = true)
	private void renderbridge$skipScreenEffects(boolean hideHud, float tickDelta, OrderedRenderCommandQueue queue, CallbackInfo ci) {
		if (CompatFacade.screenVeil) ci.cancel();
	}
}

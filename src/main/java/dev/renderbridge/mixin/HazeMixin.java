package dev.renderbridge.mixin;

import dev.renderbridge.compat.CompatFacade;
import dev.renderbridge.compat.PanelCompat;
import dev.renderbridge.event.EventDispatcher;
import dev.renderbridge.event.events.HudListener;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.render.RenderTickCounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(InGameHud.class)
public class HazeMixin {
	@Inject(method = "renderScoreboardSidebar(Lnet/minecraft/client/gui/DrawContext;Lnet/minecraft/client/render/RenderTickCounter;)V",
			at = @At("HEAD"), cancellable = true)
	private void removeScoreboard(CallbackInfo ci) {
		if (CompatFacade.removesVisual(CompatFacade.REMOVE_SCOREBOARD)) ci.cancel();
	}

	@Inject(method = "renderBossBarHud", at = @At("HEAD"), cancellable = true)
	private void removeBossBar(CallbackInfo ci) {
		if (CompatFacade.removesVisual(CompatFacade.REMOVE_BOSS)) ci.cancel();
	}

	@Inject(method = "renderNauseaOverlay", at = @At("HEAD"), cancellable = true)
	private void removeNauseaOverlay(CallbackInfo ci) {
		if (CompatFacade.removesVisual(CompatFacade.REMOVE_EFFECTS)) ci.cancel();
	}
	/**
	 * The client's own screens are complete panels, so the vanilla HUD underneath them
	 * (hearts, hunger, armour, XP, hotbar, scoreboard, chat) is dropped for the frames
	 * they are open instead of showing through the panels. Only the client's screens are
	 * affected: vanilla screens keep the normal HUD.
	 */
	@Inject(method = "render", at = @At("HEAD"), cancellable = true)
	private void onRenderStart(DrawContext context, RenderTickCounter tickCounter, CallbackInfo ci) {
		if (CompatFacade.hideVanillaHud
				&& PanelCompat.isSettingsScreen(MinecraftClient.getInstance().currentScreen)) ci.cancel();
	}

	/**
	 * No Overlay: drops the HUD's *misc overlay* pass — the vignette, the carved-pumpkin (or
	 * other equipped camera-overlay) visor, the powder-snow outline, the portal swirl and the
	 * nausea wave. These all sit over the world rather than being HUD furniture (hearts, hotbar,
	 * chat, crosshair), which stays. The two fields the pass updates in passing
	 * ({@code spyglassScale}, the vignette lerp target) simply freeze while it is off and resume
	 * where they left off, so switching the module back on shows the current value, not a
	 * stale one.
	 */
	@Inject(method = "renderMiscOverlays", at = @At("HEAD"), cancellable = true)
	private void renderbridge$skipMiscOverlays(DrawContext context, RenderTickCounter tickCounter, CallbackInfo ci) {
		if (CompatFacade.screenVeil) ci.cancel();
	}

	// Fires at RETURN so HUD text renders ON TOP of hotbar, XP bar, etc.
	@Inject(method = "render", at = @At("RETURN"))
	private void onRenderHud(DrawContext context, RenderTickCounter tickCounter, CallbackInfo ci) {
		if (PanelCompat.isSettingsScreen(MinecraftClient.getInstance().currentScreen)) return;
		HudListener.HudEvent event = new HudListener.HudEvent(context, tickCounter.getTickProgress(true));

		EventDispatcher.fire(event);
	}

	/**
	 * The hotbar sits exactly where the ClickGUI's search bar lives, so it is dropped
	 * from the HUD while one of the client's own screens is open. Everything else the
	 * HUD draws (health, XP bar, crosshair) still renders behind the panels.
	 */
	@Inject(method = "renderHotbar", at = @At("HEAD"), cancellable = true)
	private void onRenderHotbar(DrawContext context, RenderTickCounter tickCounter, CallbackInfo ci) {
		if (CompatFacade.hideVanillaHud
				&& PanelCompat.isSettingsScreen(MinecraftClient.getInstance().currentScreen)) ci.cancel();
	}
}

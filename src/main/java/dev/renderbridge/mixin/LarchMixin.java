package dev.renderbridge.mixin;

import dev.renderbridge.event.EventDispatcher;
import dev.renderbridge.compat.CompatFacade;
import dev.renderbridge.event.events.*;
import dev.renderbridge.util.InputState;
import dev.renderbridge.util.SyntheticInput;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.Window;
import net.minecraft.client.world.ClientWorld;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MinecraftClient.class)
public class LarchMixin {
	@Inject(method = "hasOutline", at = @At("HEAD"), cancellable = true)
	private void removeEntityGlow(net.minecraft.entity.Entity entity, CallbackInfoReturnable<Boolean> cir) {
		if (CompatFacade.removesVisual(CompatFacade.REMOVE_GLOW)) cir.setReturnValue(false);
	}
	@Shadow
	@Nullable
	public ClientWorld world;

	@Shadow
	@Nullable
	public ClientPlayerEntity player;

	@Shadow
	@Final
	private Window window;

	@Inject(method = "tick", at = @At("HEAD"))
	private void onTick(CallbackInfo ci) {
		if (world != null) {
			TickListener.TickEvent event = new TickListener.TickEvent();
			EventDispatcher.fire(event);
		}
	}

	/**
	 * Screen open (inventory/chest/ESC/chat) → vanilla KeyBinding.unpressAll() wipes every
	 * key state, and while a screen is open key events are consumed by the screen, so held
	 * keys (sprint, W/A/S/D, ...) never re-register → they stay dead after the screen closes
	 * until re-pressed. Re-sync every key binding to the real physical GLFW state when a
	 * screen closes (vanilla's own updatePressedStates; harmless if a key isn't held — it
	 * just stays false). unpressAll only runs on screen OPEN, so this is not clobbered.
	 */
	@Inject(method = "setScreen", at = @At("HEAD"))
	private void onSetScreen(Screen screen, CallbackInfo ci) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (screen != null) {
			// Opening a screen: unpressAll() runs next inside setScreen and, for toggle
			// sprint (StickyKeyBinding), records "sprint was on" by calling isPressed().
			// If CritAssist's suppression is active (player fell / opened the screen
			// mid-air), isPressed() returns false there and vanilla never records the
			// toggle → sprint is never restored when the screen closes. Clear the flag
			// first so the toggle is recorded; onTick re-evaluates it next tick anyway.
			// CritAssist's forward hand-off is dropped with it (unpressAll() would clobber
			// the released key state); its next tick re-arms or restores it.
			InputCallbackHolder.suppressSprintOnAttack = false;
			InputCallbackHolder.releasedForwardForCrit = false;
			return;
		}
		// Closing a screen: vanilla unpressAll() wiped every key state on open and key
		// events were consumed by the screen, so held keys (sprint, W/A/S/D) never
		// re-register. Re-sync them to the real physical GLFW state (toggle keys are
		// skipped by vanilla's own shouldSetOnGameFocus; restoreToggleStates in the
		// setScreen body restores those).
		if (mc.player != null && mc.world != null) {
			KeyBinding.updatePressedStates();
		}
	}

	@Inject(method = "onResolutionChanged", at = @At("HEAD"))
	private void onResolutionChanged(CallbackInfo ci) {
		EventDispatcher.fire(new ResolutionListener.ResolutionEvent(this.window));
	}

	@Inject(method = "doItemUse", at = @At("HEAD"), cancellable = true)
	private void onItemUse(CallbackInfo ci) {
		ItemUseListener.ItemUseEvent event = new ItemUseListener.ItemUseEvent();

		EventDispatcher.fire(event);
		if (event.isCancelled()) ci.cancel();

		// The window suppresses the CLIENT's own synthetic press and nothing else. It used to
		// cancel every use unconditionally for 500 ms after each pulse - and the crystal macros
		// pulse on every placement - so a player who switched to an ender pearl right after a
		// fight clicked and nothing happened ("pearl nahi lagri, dubara click karna padhra").
		// Attribution tells the two apart: our injected edge was announced before it went out
		// and consumed on its way back, so it never becomes the player's down-state; a use the
		// player's own finger starts inside the window is theirs and goes through.
		if (InputState.isPressed(GLFW.GLFW_MOUSE_BUTTON_RIGHT)
				&& !SyntheticInput.isPlayerDown(GLFW.GLFW_MOUSE_BUTTON_RIGHT)) {
			ci.cancel();
		}
	}

	/** Mirrors Echo's post-use item phase after vanilla accepted the interaction. */
	@Inject(method = "doItemUse", at = @At("RETURN"))
	private void onItemUseComplete(CallbackInfo ci) {
		CompatFacade.quell(20);
	}

	@Inject(method = "doAttack", at = @At("HEAD"), cancellable = true)
	private void onAttack(CallbackInfoReturnable<Boolean> cir) {
		if (Boolean.TRUE.equals(CompatFacade.quell(17))) {
			cir.setReturnValue(false);
			return;
		}
		if (CompatFacade.shouldSuppressVanillaAction()) {
			cir.setReturnValue(false);
			return;
		}
		AttackListener.AttackEvent event = new AttackListener.AttackEvent();

		EventDispatcher.fire(event);
		if (event.isCancelled()) cir.setReturnValue(false);

		if (InputState.isPressed(GLFW.GLFW_MOUSE_BUTTON_1)) {
			cir.setReturnValue(false);
		}
	}

	@Inject(method = "handleBlockBreaking", at = @At("HEAD"), cancellable = true)
	private void onBlockBreak(boolean breaking, CallbackInfo ci) {
		if (CompatFacade.shouldSuppressVanillaAction()) {
			ci.cancel();
			return;
		}
		BlockBreakingListener.BlockBreakingEvent event = new BlockBreakingListener.BlockBreakingEvent();

		EventDispatcher.fire(event);
		if (event.isCancelled()) ci.cancel();

		if (InputState.isPressed(GLFW.GLFW_MOUSE_BUTTON_1)) {
			ci.cancel();
		}
	}

	@Inject(method = "stop", at = @At("HEAD"))
	private void onClose(CallbackInfo ci) {
		CompatFacade.saveProfile();
	}
}

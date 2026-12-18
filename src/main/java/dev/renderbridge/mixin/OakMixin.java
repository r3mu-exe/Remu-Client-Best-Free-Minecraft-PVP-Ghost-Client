package dev.renderbridge.mixin;

import dev.renderbridge.compat.PanelCompat;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Screen.class)
public class OakMixin {

	@Shadow
	@Nullable
	protected MinecraftClient client;

	@Inject(method = "renderBackground", at = @At("HEAD"), cancellable = true)
	private void dontRenderBackground(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
		if (this.client != null && PanelCompat.isSettingsScreen(this.client.currentScreen)) {
			ci.cancel();
		}
	}

	@Inject(method = "isNarratorActive", at = @At("HEAD"), cancellable = true)
	private void guardNullNarrator(CallbackInfoReturnable<Boolean> cir) {
		MinecraftClient minecraftClient = MinecraftClient.getInstance();
		if (minecraftClient == null || minecraftClient.getNarratorManager() == null) {
			cir.setReturnValue(false);
		}
	}
}


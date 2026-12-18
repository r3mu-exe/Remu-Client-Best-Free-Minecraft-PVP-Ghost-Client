package dev.renderbridge.mixin;

import dev.renderbridge.compat.CompatFacade;
import dev.renderbridge.event.EventDispatcher;
import dev.renderbridge.event.events.GameRenderListener;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.util.math.MatrixStack;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameRenderer.class)
public abstract class FlintMixin {
	@Inject(method = "tiltViewWhenHurt", at = @At("HEAD"), cancellable = true)
	private void removeHurtTilt(CallbackInfo ci) {
		if (CompatFacade.removesVisual(CompatFacade.REMOVE_HURT)) ci.cancel();
	}
	@Inject(method = "renderWorld", at = @At(value = "INVOKE_STRING", target = "Lnet/minecraft/util/profiler/Profiler;swap(Ljava/lang/String;)V", args = "ldc=hand"))
	private void onWorldRender(RenderTickCounter tickCounter, CallbackInfo ci) {
		MatrixStack matrixStack = new MatrixStack();
		EventDispatcher.fire(new GameRenderListener.GameRenderEvent(matrixStack, tickCounter.getTickProgress(true)));
	}

	/**
	 * Aspect Ratio's own half, and the only place a world projection can be changed.
	 *
	 * <p>{@code getBasicProjectionMatrix} is where vanilla builds the perspective the world is drawn
	 * through - it is the method whose result {@code renderWorld} hands to
	 * {@code worldProjectionMatrix.set(...)} and on to {@code RenderSystem.setProjectionMatrix}. The
	 * source hooks exactly this method (its own mapping's name for it), and at its tail, because that is
	 * the matrix the aspect has already been baked into: the returned copy's {@code m00} is scaled and
	 * the original is left alone.
	 *
	 * <p>Nothing is read unless the module has published a ratio, so a client that never touches the row
	 * pays one volatile float load per frame and gets its own matrix back unchanged.
	 *
	 * <p>The arithmetic itself is in {@link CompatFacade#aspectRatioProjection}, not here: a mixin may
	 * only hold injection handlers and private members, and a mixin that carries anything else is a whole
	 * mixin the transformer refuses to apply.
	 */
	@Inject(method = "getBasicProjectionMatrix(F)Lorg/joml/Matrix4f;", at = @At("TAIL"), cancellable = true)
	private void renderbridge$aspectRatio(float fov, CallbackInfoReturnable<Matrix4f> cir) {
		MinecraftClient client = MinecraftClient.getInstance();
		if (client == null || client.getWindow() == null) {
			return;
		}
		Matrix4f stretched = CompatFacade.aspectRatioProjection(cir.getReturnValue(),
				client.getWindow().getFramebufferWidth(), client.getWindow().getFramebufferHeight());
		if (stretched != null) {
			cir.setReturnValue(stretched);
		}
	}

	// The post-frame pass is not fired here. The return of render() sits *before* MinecraftClient's
	// Framebuffer.blitToScreen(), which paints over anything a raw-GL overlay drew into FBO 0 - see
	// PostHudListener, and RenderSystemMixin for the hook that is after the blit.
}


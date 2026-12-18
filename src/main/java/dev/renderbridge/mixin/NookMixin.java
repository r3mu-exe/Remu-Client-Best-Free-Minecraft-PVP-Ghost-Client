package dev.renderbridge.mixin;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.renderbridge.compat.CompatFacade;
import dev.renderbridge.compat.PanelCompat;
import dev.renderbridge.compat.GleamCompat;
import dev.renderbridge.event.EventDispatcher;
import dev.renderbridge.event.events.PostHudListener;
import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(RenderSystem.class)
public class NookMixin {
   /**
    * Everything this client draws in raw GL - the settings screens and the HUD overlays - is drawn
    * from here, and it has to be.
    *
    * <p>{@code RenderSystem.flipFrame} is called by {@code Window.swapBuffers()}, which is the last
    * thing {@code MinecraftClient.render} does, and the frame reaches it like this:
    *
    * <pre>
    * MinecraftClient.render
    *   GameRenderer.render(...)      world, HUD and screens are queued, then flushed into the
    *                                 game's own Framebuffer by GuiRenderer.render
    *   profiler.swap("blit")
    *   Framebuffer.blitToScreen()    the whole frame is blitted onto the window's back buffer
    *   window.swapBuffers()  ->  RenderSystem.flipFrame   <- here
    * </pre>
    *
    * <p>So a NanoVG frame opened anywhere <i>before</i> that blit - during {@code InGameHud.render},
    * or at the return of {@code GameRenderer.render} - binds FBO 0 (which is what {@code
    * FrameManager} always draws into) and is then painted over by the blit. That is exactly why the
    * ArrayList shipped invisible while the settings GUI, which has always drawn from this hook, was
    * fine. Never move a raw-GL overlay pass off this hook.
    */
   @Inject(method = "flipFrame", at = @At("HEAD"), require = 0)
   private static void onFlipFrame(CallbackInfo ci) {
      GleamCompat.render();

      // The HUD overlays share the point. They are skipped while the Remu interface is open (it
      // draws from the same hook, and the overlay belongs behind it, not over its panel); any other
      // screen - inventory, chat, a chest - keeps them, which is where a list like the ArrayList has
      // always been welcome. A screen that is open and is not ours is therefore drawn *under* them
      // now, the one behaviour this hook cannot reproduce.
      MinecraftClient mc = MinecraftClient.getInstance();
      if (mc == null || mc.player == null || mc.world == null) return;
      if (mc.currentScreen != null && PanelCompat.isSettingsScreen(mc.currentScreen)) return;
      EventDispatcher.fire(new PostHudListener.PostHudEvent());
   }

   /**
    * Stream Proof's capture surface is presented here, at the tail of the swap.
    *
    * <p>The drawing itself happens at the head (and in the screens' own hook), inside the game's
    * context; what is left is to show the frame in the second window. It has to be after the game's
    * swap, or the game would paint over it. The callable is published by the core module, because a
    * loader class may not name a core class - see {@link CompatFacade#stagePresent}.
    */
   @Inject(method = "flipFrame", at = @At("TAIL"), require = 0)
   private static void onFlipFrameTail(CallbackInfo ci) {
      Runnable present = CompatFacade.stagePresent;
      if (present == null) return;
      try {
         present.run();
      } catch (Throwable ignored) {
         // A refused surface already degrades to local hiding on its own; a throw here must never
         // reach the game's swap chain.
      }
   }
}

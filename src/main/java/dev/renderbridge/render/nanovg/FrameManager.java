package dev.renderbridge.render.nanovg;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.renderbridge.compat.ModLogger;
import dev.renderbridge.compat.PanelCompat;
import dev.renderbridge.feature.client.GlowOverlayFeature;
import dev.renderbridge.render.NanoVg;
import dev.renderbridge.render.overlay.StageSurface;
import dev.renderbridge.util.VeilHush;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.nanovg.NanoVG;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL33;

public class FrameManager {
   public static final float REF_SCALE = 3.0F;
   private static float frameScale = 1.0F;
   private static boolean inFrame = false;
   private static boolean initFailed = false;
   private static int savedFbo = 0;
   private static int savedProgram = 0;
   private static int savedVao = 0;
   private static int savedArrayBuffer = 0;
   private static int savedElementBuffer = 0;
   private static boolean depthWas = false;
   private static boolean blendWas = false;
   private static boolean cullWas = false;
   private static boolean stencilWas = false;
   private static int prevBlendSrcRGB = 0;
   private static int prevBlendDstRGB = 0;
   private static int prevBlendSrcAlpha = 0;
   private static int prevBlendDstAlpha = 0;
   private static int prevBlendEqRGB = 0;
   private static int prevBlendEqAlpha = 0;
   private static int prevActiveTex = 0;
   private static int prevTex0 = 0;

   /** True while any 2D pass of the current display frame has drawn into the capture target. */
   private static boolean stageDirty;

   /**
    * Which framebuffer this 2D frame belongs in.
    *
    * <p>Stream Proof's capture surface can only carry the client's own NanoVG/raw-GL passes, and
    * the three families are never drawn in the same display frame: a client screen owns the frame
    * while it is open, and the post-HUD pass owns it otherwise. The screen decides the family, the
    * module's row decides whether that family is redirected, and a surface that cannot carry the
    * frame (no window yet, exclusive fullscreen, a refusal) leaves the pass drawing on the game
    * window exactly as it would with the module off.
    */
   private static boolean redirects2D(MinecraftClient mc) {
      if (mc == null || mc.getWindow() == null) return false;
      boolean panels = mc.currentScreen != null && PanelCompat.isSettingsScreen(mc.currentScreen);
      boolean wanted = panels ? VeilHush.overlaysPanels() : VeilHush.overlaysLedger();
      if (!wanted) return false;
      return StageSurface.INSTANCE.prepareFrame(mc.getWindow().getFramebufferWidth(),
              mc.getWindow().getFramebufferHeight());
   }

   /**
    * Presents the capture surface once per display frame. The loader's {@code flipFrame} hook calls
    * this at the tail, after the game window has swapped; the loader cannot name a core class, so
    * it goes through {@code CompatFacade.stagePresent} (published by {@code VeilHushFeature}).
    */
   public static void presentStage() {
      try {
         MinecraftClient mc = MinecraftClient.getInstance();
         if (mc == null || mc.player == null || mc.world == null || !VeilHush.streamProofOn()) {
            StageSurface.INSTANCE.hide();
            stageDirty = false;
            return;
         }
         // The surface is created here, once, on the render thread with the game's context current.
         // A machine that refuses it - or an exclusive-fullscreen game, where no second window can
         // be composited over the swap chain - keeps `ready()` false, and every draw gate then
         // answers "draw locally", so the player keeps the interface instead of losing it.
         if (!StageSurface.INSTANCE.ensure()) {
            StageSurface.INSTANCE.hide();
            stageDirty = false;
            return;
         }
         StageSurface.INSTANCE.present(stageDirty);
         stageDirty = false;
      } catch (Throwable t) {
         stageDirty = false;
         ModLogger.log("2D surface unavailable");
      }
   }

   public static void beginFrame() {
      if (!NanoVg.isAvailable()) {
         inFrame = false;
         return;
      }
      if (!inFrame && !initFailed) {
         MinecraftClient mc = MinecraftClient.getInstance();
         if (mc != null && mc.getWindow() != null) {
            int framebufferWidth = mc.getWindow().getFramebufferWidth();
            int framebufferHeight = mc.getWindow().getFramebufferHeight();
            if (framebufferWidth > 0 && framebufferHeight > 0) {
               try {
                  if (!Context.isInitialized() || !Context.isValid()) {
                     Context.init();
                     FontManager.loadFonts();
                  }
                  if (!Context.isValid()) return;
               } catch (Throwable t) {
                  initFailed = true;
                  ModLogger.err("Failed to initialize NanoVG: " + t.getMessage(), t);
                  return;
               }

               RenderSystem.assertOnRenderThread();
               savedFbo = GL11.glGetInteger(36006);
               int targetFbo = 0;
               if (redirects2D(mc)) {
                  targetFbo = StageSurface.INSTANCE.framebuffer();
                  if (targetFbo != 0) stageDirty = true;
               }
               savedProgram = GL11.glGetInteger(35725);
               savedVao = GL11.glGetInteger(34229);
               savedArrayBuffer = GL11.glGetInteger(34964);
               savedElementBuffer = GL11.glGetInteger(34965);
               depthWas = GL11.glIsEnabled(2929);
               blendWas = GL11.glIsEnabled(3042);
               cullWas = GL11.glIsEnabled(2884);
               stencilWas = GL11.glIsEnabled(2960);
               prevBlendSrcRGB = GL11.glGetInteger(32969);
               prevBlendDstRGB = GL11.glGetInteger(32968);
               prevBlendSrcAlpha = GL11.glGetInteger(32971);
               prevBlendDstAlpha = GL11.glGetInteger(32970);
               prevBlendEqRGB = GL11.glGetInteger(32777);
               prevBlendEqAlpha = GL11.glGetInteger(34877);
               prevActiveTex = GL11.glGetInteger(34016);
               GL13.glActiveTexture(33984);
               prevTex0 = GL11.glGetInteger(32873);
               GL30.glBindFramebuffer(36160, targetFbo);
               GL11.glViewport(0, 0, framebufferWidth, framebufferHeight);
               GL20.glUseProgram(0);
               GL30.glBindVertexArray(0);
               GL15.glBindBuffer(34962, 0);
               GL15.glBindBuffer(34963, 0);
               GL33.glBindSampler(0, 0);
               GL11.glDisable(2929);
               GL11.glDisable(2884);
               GL11.glEnable(3042);
               GL11.glBlendFunc(770, 771);
               GL11.glEnable(2960);
               GL11.glClear(1024);
               long vg = Context.getHandle();
               NanoVG.nvgBeginFrame(vg, framebufferWidth, framebufferHeight, 1.0F);
               float userScale = GlowOverlayFeature.guiScale.getValueFloat();

               frameScale = userScale * REF_SCALE;
               NanoVG.nvgScale(vg, frameScale, frameScale);
               inFrame = true;
            }
         }
      }
   }

   public static void endFrame() {
      if (inFrame) {
         RenderSystem.assertOnRenderThread();

         try {
            NanoVG.nvgEndFrame(Context.getHandle());
         } catch (Throwable t) {
            ModLogger.err("NanoVG nvgEndFrame error: " + t.getMessage(), t);
         } finally {
            inFrame = false;
         }

         GL30.glBindFramebuffer(36160, savedFbo);
         GL20.glUseProgram(savedProgram);
         GL30.glBindVertexArray(savedVao);
         GL15.glBindBuffer(34962, savedArrayBuffer);
         GL15.glBindBuffer(34963, savedElementBuffer);
         GL13.glActiveTexture(33984);
         GL11.glBindTexture(3553, prevTex0);
         GL13.glActiveTexture(prevActiveTex);
         GL14.glBlendFuncSeparate(prevBlendSrcRGB, prevBlendDstRGB, prevBlendSrcAlpha, prevBlendDstAlpha);
         GL20.glBlendEquationSeparate(prevBlendEqRGB, prevBlendEqAlpha);
         if (depthWas) {
            GL11.glEnable(2929);
         } else {
            GL11.glDisable(2929);
         }

         if (blendWas) {
            GL11.glEnable(3042);
         } else {
            GL11.glDisable(3042);
         }

         if (cullWas) {
            GL11.glEnable(2884);
         } else {
            GL11.glDisable(2884);
         }

         if (stencilWas) {
            GL11.glEnable(2960);
         } else {
            GL11.glDisable(2960);
         }

         GL11.glPixelStorei(3317, 4);
         GL11.glPixelStorei(3314, 0);
         GL11.glPixelStorei(3316, 0);
         GL11.glPixelStorei(3315, 0);
      }
   }

   public static boolean isInFrame() {
      return inFrame;
   }

   /**
    * How many device pixels one canvas unit is, at the scale the current frame opened with - the
    * very number {@link #beginFrame()} hands to {@code nvgScale}.
    *
    * <p>A raw-GL pass drawn inside the frame needs it, because GL cannot see the canvas' own
    * transform, and it has to be the same number the canvas was scaled by: a pass that re-derives
    * the scale from the GUI setting is right only until that setting moves. It is kept here, where
    * the canvas is scaled, so the two cannot drift apart.
    */
   public static float frameScale() {
      return frameScale;
   }

   public static void resetInFrame() {
      inFrame = false;
   }
}

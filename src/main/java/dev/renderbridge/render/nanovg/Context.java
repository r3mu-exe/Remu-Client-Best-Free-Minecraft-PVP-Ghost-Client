package dev.renderbridge.render.nanovg;

import dev.renderbridge.render.NanoVg;
import com.mojang.blaze3d.systems.RenderSystem;
import org.lwjgl.nanovg.NanoVGGL3;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL;

public class Context {
   private static long handle = 0L;
   private static boolean initialized = false;

   public static long getHandle() {
      return handle;
   }

   public static void init() {
      // No NanoVG on the runtime classpath: every legacy draw path is a no-op.
      if (!NanoVg.isAvailable()) {
         return;
      }
      if (!initialized || !isValid()) {
         RenderSystem.assertOnRenderThread();
         // Some launchers (notably Vulkan-backed clients) render without a current
         // OpenGL context. NanoVGGL3 dereferences GL function pointers natively in
         // that situation; guard the call instead of allowing a JVM-level crash.
         if (!hasOpenGlContext()) {
            return;
         }
         if (handle != 0L) {
            cleanup();
         }

         handle = NanoVGGL3.nvgCreate(3);
         if (!isValid()) {
            throw new RuntimeException("Failed to initialize NanoVG");
         }

         initialized = true;
      }
   }

   private static boolean hasOpenGlContext() {
      try {
         return GLFW.glfwGetCurrentContext() != 0L && GL.getCapabilities() != null;
      } catch (Throwable unavailable) {
         return false;
      }
   }

   public static void reinit() {
      cleanup();
      init();
   }

   public static boolean isValid() {
      return handle != 0L && handle != -1L;
   }

   public static void assertValid() {
      if (!isValid()) {
         throw new IllegalStateException("Invalid NanoVG context");
      }
   }

   public static boolean isInitialized() {
      return initialized;
   }

   public static void cleanup() {
      // Image/TextMetrics belong to NanoVG; do not even initialize those classes when
      // the renderer was never shipped.
      if (!NanoVg.isAvailable()) {
         handle = 0L;
         initialized = false;
         return;
      }
      if (handle != 0L) {
         try {
            NanoVGGL3.nvgDelete(handle);
         } catch (Exception var1) {
         }

         handle = 0L;
      }

      // Image ids belong to the context that created them: keeping them across a rebuild
      // would hand stale handles to the next frame. Measured advances are font-and-context
      // specific for the same reason, so the memo goes with them.
      Image.clearCache();
      TextMetrics.clear();
      initialized = false;
   }
}

package dev.renderbridge.render;

import dev.renderbridge.render.nanovg.Context;
import dev.renderbridge.render.nanovg.FontManager;
import org.lwjgl.nanovg.NanoVG;

public class RenderService {
   public static long get() {
      if (!NanoVg.isAvailable()) {
         return 0L;
      }
      if (!Context.isInitialized() || !Context.isValid()) {
         Context.init();
         if (!Context.isValid()) {
            return 0L;
         }
         FontManager.loadFonts();
      }

      return Context.getHandle();
   }

   public static boolean hasIconFont() {
      long vg = get();
      return vg <= 0L ? false : FontManager.getIconFont() > 0 || NanoVG.nvgFindFont(vg, "icons") != -1 || NanoVG.nvgFindFont(vg, "fa-solid") != -1;
   }
}

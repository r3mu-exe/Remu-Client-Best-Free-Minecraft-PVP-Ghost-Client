package dev.renderbridge.render.nanovg;

import org.lwjgl.nanovg.NanoVG;

public class Transform {
   public static void save() {
      if (Context.isValid()) {
         NanoVG.nvgSave(Context.getHandle());
      }
   }

   public static void restore() {
      if (Context.isValid()) {
         NanoVG.nvgRestore(Context.getHandle());
      }
   }

   public static void translate(float x, float y) {
      if (Context.isValid()) {
         NanoVG.nvgTranslate(Context.getHandle(), x, y);
      }
   }

   public static void scale(float x, float y) {
      if (Context.isValid()) {
         NanoVG.nvgScale(Context.getHandle(), x, y);
      }
   }

   public static void scissor(float x, float y, float width, float height) {
      if (Context.isValid()) {
         NanoVG.nvgScissor(Context.getHandle(), x, y, width, height);
      }
   }

   public static void resetScissor() {
      if (Context.isValid()) {
         NanoVG.nvgResetScissor(Context.getHandle());
      }
   }

   public static void intersectScissor(float x, float y, float width, float height) {
      if (Context.isValid()) {
         NanoVG.nvgIntersectScissor(Context.getHandle(), x, y, width, height);
      }
   }
}

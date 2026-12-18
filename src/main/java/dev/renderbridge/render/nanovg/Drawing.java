package dev.renderbridge.render.nanovg;

import java.awt.Color;
import org.lwjgl.nanovg.NVGColor;
import org.lwjgl.nanovg.NVGPaint;
import org.lwjgl.nanovg.NanoVG;

public class Drawing {
   private static final float INV_255 = 0.003921569F;
   private static final ThreadLocal<NVGColor> COLOR_1 = ThreadLocal.withInitial(NVGColor::create);
   private static final ThreadLocal<NVGColor> COLOR_2 = ThreadLocal.withInitial(NVGColor::create);
   private static final ThreadLocal<NVGPaint> PAINT = ThreadLocal.withInitial(NVGPaint::create);

   private static NVGColor getColor1(Color color) {
      NVGColor c = COLOR_1.get();
      c.r(color.getRed() * 0.003921569F);
      c.g(color.getGreen() * 0.003921569F);
      c.b(color.getBlue() * 0.003921569F);
      c.a(color.getAlpha() * 0.003921569F);
      return c;
   }

   private static NVGColor getColor2(Color color) {
      NVGColor c = COLOR_2.get();
      c.r(color.getRed() * 0.003921569F);
      c.g(color.getGreen() * 0.003921569F);
      c.b(color.getBlue() * 0.003921569F);
      c.a(color.getAlpha() * 0.003921569F);
      return c;
   }

   private static NVGColor getColor1Int(int argb) {
      NVGColor c = COLOR_1.get();
      c.r((argb >>> 16 & 0xFF) * 0.003921569F);
      c.g((argb >>> 8 & 0xFF) * 0.003921569F);
      c.b((argb & 0xFF) * 0.003921569F);
      c.a((argb >>> 24 & 0xFF) * 0.003921569F);
      return c;
   }

   public static void drawRoundedRect(float x, float y, float width, float height, float radius, Color color) {
      if (FrameManager.isInFrame()) {
         long vg = Context.getHandle();
         NanoVG.nvgBeginPath(vg);
         NanoVG.nvgRoundedRect(vg, x, y, width, height, radius);
         NanoVG.nvgFillColor(vg, getColor1(color));
         NanoVG.nvgFill(vg);
      }
   }

   public static void drawRoundedRect(float x, float y, float width, float height, float radius, int argb) {
      if (FrameManager.isInFrame()) {
         long vg = Context.getHandle();
         NanoVG.nvgBeginPath(vg);
         NanoVG.nvgRoundedRect(vg, x, y, width, height, radius);
         NanoVG.nvgFillColor(vg, getColor1Int(argb));
         NanoVG.nvgFill(vg);
      }
   }

   public static void drawRoundedRectVarying(
      float x, float y, float width, float height, float radTopLeft, float radTopRight, float radBottomRight, float radBottomLeft, Color color
   ) {
      if (FrameManager.isInFrame()) {
         long vg = Context.getHandle();
         NanoVG.nvgBeginPath(vg);
         NanoVG.nvgRoundedRectVarying(vg, x, y, width, height, radTopLeft, radTopRight, radBottomRight, radBottomLeft);
         NanoVG.nvgFillColor(vg, getColor1(color));
         NanoVG.nvgFill(vg);
      }
   }

   public static void drawRoundedRectOutline(float x, float y, float width, float height, float radius, float strokeWidth, Color color) {
      if (FrameManager.isInFrame()) {
         long vg = Context.getHandle();
         NanoVG.nvgBeginPath(vg);
         NanoVG.nvgRoundedRect(vg, x, y, width, height, radius);
         NanoVG.nvgStrokeColor(vg, getColor1(color));
         NanoVG.nvgStrokeWidth(vg, strokeWidth);
         NanoVG.nvgStroke(vg);
      }
   }

   public static void drawRoundedRectGradient(float x, float y, float width, float height, float radius, Color colorTop, Color colorBottom) {
      if (FrameManager.isInFrame()) {
         long vg = Context.getHandle();
         NVGColor c1 = getColor1(colorTop);
         NVGColor c2 = getColor2(colorBottom);
         NVGPaint p = NanoVG.nvgLinearGradient(vg, x, y, x, y + height, c1, c2, PAINT.get());
         NanoVG.nvgBeginPath(vg);
         NanoVG.nvgRoundedRect(vg, x, y, width, height, radius);
         NanoVG.nvgFillPaint(vg, p);
         NanoVG.nvgFill(vg);
      }
   }

   /** Horizontal (left→right) linear gradient rounded rect. */
   public static void drawRoundedRectGradientH(float x, float y, float width, float height, float radius, Color colorLeft, Color colorRight) {
      if (FrameManager.isInFrame()) {
         long vg = Context.getHandle();
         NVGColor c1 = getColor1(colorLeft);
         NVGColor c2 = getColor2(colorRight);
         NVGPaint p = NanoVG.nvgLinearGradient(vg, x, y, x + width, y, c1, c2, PAINT.get());
         NanoVG.nvgBeginPath(vg);
         NanoVG.nvgRoundedRect(vg, x, y, width, height, radius);
         NanoVG.nvgFillPaint(vg, p);
         NanoVG.nvgFill(vg);
      }
   }

   /** ARGB int version of horizontal gradient. */
   public static void drawRoundedRectGradientH(float x, float y, float width, float height, float radius, int argbLeft, int argbRight) {
      drawRoundedRectGradientH(x, y, width, height, radius,
              new Color(argbLeft >>> 16 & 0xFF, argbLeft >>> 8 & 0xFF, argbLeft & 0xFF, argbLeft >>> 24 & 0xFF),
              new Color(argbRight >>> 16 & 0xFF, argbRight >>> 8 & 0xFF, argbRight & 0xFF, argbRight >>> 24 & 0xFF));
   }

   /**
    * The X coordinate the two halves of a 3-stop gradient meet on, rounded to a whole unit.
    *
    * <p>Rounded on purpose. Two shapes that abut on a fractional coordinate each antialias
    * their shared edge to roughly half coverage, and the two half-covered columns do not add up
    * to a full one - that is the faint vertical line that used to appear in the middle of every
    * enabled module row. On a whole unit the pixel grid decides the boundary instead, the two
    * edges are exactly complementary, and there is nothing left to see. It also makes the
    * halves non-overlapping by construction, which is what keeps a partial-alpha wash from
    * being composited twice over its own seam.
    */
   public static float seamX(float x, float width) {
      return Math.round(x + width * 0.5F);
   }

   /**
    * 3-stop horizontal gradient (left→center→right) for accent bars and module rows.
    *
    * <p>NanoVG has no three-stop gradient, so the shape is filled by two abutting half-rects.
    * Each half rounds only the corners it actually owns - the old two-<b>full-width</b>-pass
    * version painted square inner corners outside the rounding (four little nubs on an enabled
    * module row) and composited its left half twice.
    *
    * <p>The halves meet on {@link #seamX} with no overlap at all. An earlier revision overlapped
    * them by up to 0.75 units "so the antialiased edges never leave a visible line", which is
    * backwards: the overlapping band carries two paints, and at a wash alpha of {@code a} it
    * composites {@code 1-(1-a)^2} instead of {@code a} - a darker bar exactly in the middle of
    * the row, which is what "the line is in the centre of the module's gradient" was.
    */
   public static void drawRoundedRectGradient3H(float x, float y, float width, float height, float radius, Color colorLeft, Color colorCenter, Color colorRight) {
      if (FrameManager.isInFrame() && width > 0.0F && height > 0.0F) {
         long vg = Context.getHandle();
         float limit = Math.max(0.0F, Math.min(radius, Math.min(width, height) * 0.5F));
         if (width < 2.0F) {
            // Too thin to split: one flat centre-coloured bar, rather than a half that rounds
            // away to nothing and leaves a gap.
            NVGColor only = getColor1(colorCenter);
            NVGPaint paint = NanoVG.nvgLinearGradient(vg, x, y, x + width, y, only, getColor2(colorCenter), PAINT.get());
            NanoVG.nvgBeginPath(vg);
            NanoVG.nvgRoundedRect(vg, x, y, width, height, limit);
            NanoVG.nvgFillPaint(vg, paint);
            NanoVG.nvgFill(vg);
            return;
         }
         float seam = seamX(x, width);
         NVGColor c3 = getColor1(colorCenter);
         NVGColor c4 = getColor2(colorRight);
         NVGPaint p2 = NanoVG.nvgLinearGradient(vg, seam, y, x + width, y, c3, c4, PAINT.get());
         NanoVG.nvgBeginPath(vg);
         NanoVG.nvgRoundedRectVarying(vg, seam, y, x + width - seam, height, 0.0F, limit, limit, 0.0F);
         NanoVG.nvgFillPaint(vg, p2);
         NanoVG.nvgFill(vg);
         NVGColor c1 = getColor1(colorLeft);
         NVGColor c2 = getColor2(colorCenter);
         NVGPaint p1 = NanoVG.nvgLinearGradient(vg, x, y, seam, y, c1, c2, PAINT.get());
         NanoVG.nvgBeginPath(vg);
         NanoVG.nvgRoundedRectVarying(vg, x, y, seam - x, height, limit, 0.0F, 0.0F, limit);
         NanoVG.nvgFillPaint(vg, p1);
         NanoVG.nvgFill(vg);
      }
   }

   /** ARGB int version of 3-stop horizontal gradient. */
   public static void drawRoundedRectGradient3H(float x, float y, float width, float height, float radius, int argbLeft, int argbCenter, int argbRight) {
      drawRoundedRectGradient3H(x, y, width, height, radius,
              new Color(argbLeft >>> 16 & 0xFF, argbLeft >>> 8 & 0xFF, argbLeft & 0xFF, argbLeft >>> 24 & 0xFF),
              new Color(argbCenter >>> 16 & 0xFF, argbCenter >>> 8 & 0xFF, argbCenter & 0xFF, argbCenter >>> 24 & 0xFF),
              new Color(argbRight >>> 16 & 0xFF, argbRight >>> 8 & 0xFF, argbRight & 0xFF, argbRight >>> 24 & 0xFF));
   }

   /** Box-gradient glow (shadow that radiates outward). */
   public static void drawGlowShadow(float x, float y, float width, float height, float radius, Color glowColor, float blur) {
      if (FrameManager.isInFrame()) {
         long vg = Context.getHandle();
         NVGColor gc = getColor1(glowColor);
         NVGColor transparent = getColor2(new Color(0, 0, 0, 0));
         NVGPaint p = NanoVG.nvgBoxGradient(vg, x, y, width, height, radius, blur, gc, transparent, PAINT.get());
         NanoVG.nvgBeginPath(vg);
         NanoVG.nvgRect(vg, x - blur, y - blur, width + blur * 2.0F, height + blur * 2.0F);
         NanoVG.nvgFillPaint(vg, p);
         NanoVG.nvgFill(vg);
      }
   }

   /** ARGB int version of glow shadow. */
   public static void drawGlowShadow(float x, float y, float width, float height, float radius, int argbGlow, float blur) {
      drawGlowShadow(x, y, width, height, radius,
              new Color(argbGlow >>> 16 & 0xFF, argbGlow >>> 8 & 0xFF, argbGlow & 0xFF, argbGlow >>> 24 & 0xFF), blur);
   }

   /** ARGB int version of vertical gradient. */
   public static void drawRoundedRectGradient(float x, float y, float width, float height, float radius, int argbTop, int argbBottom) {
      if (FrameManager.isInFrame()) {
         long vg = Context.getHandle();
         NVGColor c1 = getColor1Int(argbTop);
         NVGColor c2 = getColor2(new Color(argbBottom >>> 16 & 0xFF, argbBottom >>> 8 & 0xFF, argbBottom & 0xFF, argbBottom >>> 24 & 0xFF));
         NVGPaint p = NanoVG.nvgLinearGradient(vg, x, y, x, y + height, c1, c2, PAINT.get());
         NanoVG.nvgBeginPath(vg);
         NanoVG.nvgRoundedRect(vg, x, y, width, height, radius);
         NanoVG.nvgFillPaint(vg, p);
         NanoVG.nvgFill(vg);
      }
   }

    public static void drawCircle(float x, float y, float radius, Color color) {
       if (FrameManager.isInFrame()) {
          long vg = Context.getHandle();
          NanoVG.nvgBeginPath(vg);
          NanoVG.nvgCircle(vg, x, y, radius);
          NanoVG.nvgFillColor(vg, getColor1(color));
          NanoVG.nvgFill(vg);
       }
    }

    public static void drawCircleOutline(float x, float y, float radius, float strokeWidth, Color color) {
       if (FrameManager.isInFrame()) {
          long vg = Context.getHandle();
          NanoVG.nvgBeginPath(vg);
          NanoVG.nvgCircle(vg, x, y, radius);
          NanoVG.nvgStrokeColor(vg, getColor1(color));
          NanoVG.nvgStrokeWidth(vg, strokeWidth);
          NanoVG.nvgStroke(vg);
       }
    }

   public static void drawRect(float x, float y, float width, float height, Color color) {
      if (FrameManager.isInFrame()) {
         long vg = Context.getHandle();
         NanoVG.nvgBeginPath(vg);
         NanoVG.nvgRect(vg, x, y, width, height);
         NanoVG.nvgFillColor(vg, getColor1(color));
         NanoVG.nvgFill(vg);
      }
   }

   public static void drawRectOutline(float x, float y, float width, float height, float strokeWidth, Color color) {
      if (FrameManager.isInFrame()) {
         long vg = Context.getHandle();
         NanoVG.nvgBeginPath(vg);
         NanoVG.nvgRect(vg, x, y, width, height);
         NanoVG.nvgStrokeColor(vg, getColor1(color));
         NanoVG.nvgStrokeWidth(vg, strokeWidth);
         NanoVG.nvgStroke(vg);
      }
   }

   public static void drawLine(float x1, float y1, float x2, float y2, float strokeWidth, Color color) {
      if (FrameManager.isInFrame()) {
         long vg = Context.getHandle();
         NanoVG.nvgBeginPath(vg);
         NanoVG.nvgMoveTo(vg, x1, y1);
         NanoVG.nvgLineTo(vg, x2, y2);
         NanoVG.nvgStrokeColor(vg, getColor1(color));
         NanoVG.nvgStrokeWidth(vg, strokeWidth);
         NanoVG.nvgStroke(vg);
      }
   }

   public static void drawRoundedRectWithShadow(
      float x, float y, float width, float height, float radius, Color color, Color shadowColor, float shadowBlur, float shadowSpread
   ) {
      if (FrameManager.isInFrame()) {
         long vg = Context.getHandle();
         NVGColor shadowC = getColor1(shadowColor);
         NVGColor transparentC = getColor2(new Color(0, 0, 0, 0));
         NVGPaint shadowPaint = NanoVG.nvgBoxGradient(vg, x, y + shadowSpread, width, height, radius, shadowBlur, shadowC, transparentC, PAINT.get());
         NanoVG.nvgBeginPath(vg);
         NanoVG.nvgRect(vg, x - shadowBlur, y - shadowBlur, width + shadowBlur * 2.0F, height + shadowBlur * 2.0F + shadowSpread);
         NanoVG.nvgRoundedRect(vg, x, y, width, height, radius);
         NanoVG.nvgPathWinding(vg, 2);
         NanoVG.nvgFillPaint(vg, shadowPaint);
         NanoVG.nvgFill(vg);
         NanoVG.nvgBeginPath(vg);
         NanoVG.nvgRoundedRect(vg, x, y, width, height, radius);
         NanoVG.nvgFillColor(vg, getColor1(color));
         NanoVG.nvgFill(vg);
      }
   }

   public static void drawQuad(float x1, float y1, float x2, float y2, float x3, float y3, float x4, float y4, Color color) {
      if (FrameManager.isInFrame()) {
         long vg = Context.getHandle();
         NanoVG.nvgBeginPath(vg);
         NanoVG.nvgMoveTo(vg, x1, y1);
         NanoVG.nvgLineTo(vg, x2, y2);
         NanoVG.nvgLineTo(vg, x3, y3);
         NanoVG.nvgLineTo(vg, x4, y4);
         NanoVG.nvgClosePath(vg);
         NanoVG.nvgFillColor(vg, getColor1(color));
         NanoVG.nvgFill(vg);
      }
   }
}

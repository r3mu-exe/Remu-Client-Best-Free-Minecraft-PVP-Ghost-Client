package dev.renderbridge.render.nanovg;

import java.awt.Color;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.lwjgl.nanovg.NVGColor;
import org.lwjgl.nanovg.NVGPaint;
import org.lwjgl.nanovg.NanoVG;

public class Text {
   private static final float INV_255 = 0.003921569F;
   private static final int PUA_BASE = 0xE100;
   private static final ThreadLocal<NVGColor> COLOR = ThreadLocal.withInitial(NVGColor::create);
   private static final ThreadLocal<NVGPaint> PAINT = ThreadLocal.withInitial(NVGPaint::create);
   private static final ThreadLocal<float[]> BOUNDS_BUFFER = ThreadLocal.withInitial(() -> new float[4]);
   /**
    * How far a line has to drop so its capitals sit on a row's centre line, per (font size, face).
    *
    * <p>Keyed by the face as well as the size: a cap height is a property of the font, and the
    * ported list draws its rows in a face of its own - one nudge measured from the interface's sans
    * would set every row of that list a fraction of a unit off its own centre line.
    */
   private static final Map<Long, Float> CAP_CENTERS = new ConcurrentHashMap<>();

   /**
    * The alternative to {@link #run(CharSequence)}: draw a PUA line one glyph at a time.
    *
    * <p>Kept as the escape hatch behind {@link #PER_CHARACTER_DRAW}. It is the strictest form of
    * the anti-scan property - every NanoVG call sees exactly one character, so no multi-character
    * plaintext exists anywhere, not even in a native scratch buffer - but each glyph is its own
    * NanoVG fill and therefore its own GL draw call, which is what made a screen full of text
    * stutter. Uses nvgText's return value for the advance.
    */
   static void drawPUATextCharByChar(CharSequence puaText, float x, float y, float size, Color color, int fontId) {
       long vg = Context.getHandle();
       float currentX = x;
       for (int i = 0; i < puaText.length(); i++) {
          // nvgText returns the x position after the last glyph — the correct advance
          currentX = NanoVG.nvgText(vg, currentX, y, singleChar(decodePua(puaText.charAt(i))));
       }
   }

   /**
    * Whether to draw encoded text one character at a time.
    *
    * <p>Off, because a glyph-per-call means a GL draw call per glyph (hundreds per panel, per
    * frame). The default path hands NanoVG a {@link Decoded} view instead: LWJGL encodes a
    * {@link CharSequence} character by character into a native scratch buffer without ever
    * calling {@code toString()} - {@code TextBatchSafetyTest} pins that - so the JVM heap still
    * never holds a multi-character plaintext, which is what the string scanner walks. Flip this
    * if a scanner ever starts reading native memory instead.
    */
   static final boolean PER_CHARACTER_DRAW = false;

   /**
    * A view over a PUA line that decodes one character at a time.
    *
    * <p>{@code charAt} is the only thing the renderer ever reads out of it: the plaintext is
    * never assembled. Note that this view reports <b>decoded</b> characters, so it must never be
    * passed to {@link #hasPUA(CharSequence)} or to a measurement that branches on it - the
    * measurement path builds its own view through {@link #decode(CharSequence)}.
    */
   static final class Decoded implements CharSequence {
      private final CharSequence encoded;
      private final int start;
      private final int end;

      private Decoded(CharSequence encoded, int start, int end) {
         this.encoded = encoded;
         this.start = start;
         this.end = end;
      }

      @Override
      public int length() {
         return end - start;
      }

      @Override
      public char charAt(int index) {
         return decodePua(encoded.charAt(start + index));
      }

      @Override
      public CharSequence subSequence(int from, int to) {
         return new Decoded(encoded, start + from, start + to);
      }

      /**
       * The plaintext - for debugging and for a caller that genuinely needs a String.
       *
       * <p>Nothing in the render path may call this: it would put the whole line in the heap,
       * which is the one thing the encoded text is there to avoid.
       */
      @Override
      public String toString() {
         StringBuilder builder = new StringBuilder(length());
         for (int i = 0; i < length(); i++) builder.append(charAt(i));
         return builder.toString();
      }
   }

   /** A lazily-decoded view of {@code encoded}, for drawing and measuring. */
   static CharSequence decode(CharSequence encoded) {
      return new Decoded(encoded, 0, encoded.length());
   }

   /**
    * What to hand NanoVG for {@code text}: a decoding view when it is encoded, the text itself
    * when it is not. One call, one draw, and no plaintext String either way.
    */
   private static CharSequence run(CharSequence text) {
      if (text instanceof Decoded) return text;
      return hasPUA(text) ? decode(text) : text;
   }

   /**
    * The plain character a PUA code point stands for; anything else is passed through.
    *
    * <p>{@code ProtectedText} encodes a character as {@code 0xE100 + (c ^ 0x5A)}, so decoding is
    * one subtraction and one XOR and never needs the encoded String's plaintext form.
    */
   static char decodePua(char encoded) {
      int offset = encoded - PUA_BASE;
      return offset >= 0 && offset < 0x80 ? (char) (offset ^ 0x5A) : encoded;
   }

   /** One String per character code, built once so drawing a line allocates nothing. */
   private static final String[] SINGLE_CHARS = buildSingleChars();

   private static String[] buildSingleChars() {
      String[] chars = new String[0x80];
      for (int code = 0; code < chars.length; code++) chars[code] = String.valueOf((char) code);
      return chars;
   }

   static String singleChar(int code) {
      return code >= 0 && code < SINGLE_CHARS.length ? SINGLE_CHARS[code] : String.valueOf((char) code);
   }

   /**
    * Check if a string contains PUA-encoded chars.
    */    static boolean hasPUA(CharSequence text) {
       for (int i = 0; i < text.length(); i++) {
          int v = text.charAt(i) - PUA_BASE;
          if (v >= 0 && v < 0x80) return true;
       }
       return false;
   }

   private static NVGColor getColor(Color color) {
      NVGColor c = COLOR.get();
      c.r(color.getRed() * 0.003921569F);
      c.g(color.getGreen() * 0.003921569F);
      c.b(color.getBlue() * 0.003921569F);
      c.a(color.getAlpha() * 0.003921569F);
      return c;
   }

   /**
    * Draws a {@link CharSequence} — a {@link dev.renderbridge.util.ProtectedText}
    * can be passed straight in, so no encoded String ever has to be materialized for rendering.
    */
   public static void drawText(CharSequence text, float x, float y, float size, Color color, boolean bold) {
      if (FrameManager.isInFrame()) {
         long vg = Context.getHandle();
         int fontId = FontManager.getFontId(bold);
         NanoVG.nvgFontFaceId(vg, fontId);
         NanoVG.nvgFontSize(vg, size);
         NanoVG.nvgTextAlign(vg, 9);
         NanoVG.nvgFillColor(vg, getColor(color));
         if (PER_CHARACTER_DRAW && hasPUA(text)) {
            drawPUATextCharByChar(text, x, y, size, color, fontId);
         } else {
            NanoVG.nvgText(vg, x, y, run(text));
         }
      }
   }

   public static void drawText(CharSequence text, float x, float y, float size, Color color) {
      drawText(text, x, y, size, color, false);
   }

   public static void drawTextWithFont(CharSequence text, float x, float y, float size, Color color, int fontId) {
      if (FrameManager.isInFrame()) {
         long vg = Context.getHandle();
         NanoVG.nvgFontFaceId(vg, fontId);
         NanoVG.nvgFontSize(vg, size);
         NanoVG.nvgTextAlign(vg, 9);
         NanoVG.nvgFillColor(vg, getColor(color));
         if (PER_CHARACTER_DRAW && hasPUA(text)) {
            drawPUATextCharByChar(text, x, y, size, color, fontId);
         } else {
            NanoVG.nvgText(vg, x, y, run(text));
         }
      }
   }

   /**
    * Draws a line filled with a left-to-right linear gradient - the website's headline look,
    * used for the category title and the sidebar wordmark.
    *
    * @param span the gradient's width in canvas units, measured from {@code x}
    */
   public static void drawTextGradient(CharSequence text, float x, float y, float size, Color left, Color right, float span) {
      drawTextGradientFrom(text, x, y, size, left, right, x, span);
   }

   /**
    * The same, with the gradient's own origin separate from the text's.
    *
    * <p>A text run is painted with one linear gradient, so a three-stop ramp is two passes - and
    * the second pass needs the run drawn at {@code x} while its gradient starts at the seam, not
    * at the first glyph. Since {@code nvgLinearGradient} takes the gradient's own geometry and
    * {@code nvgText} takes the pen position independently, the two only have to be separated here.
    * The interface uses it through {@code UiText.drawGradient3} to give the wordmark the same
    * orange → rose → blue-violet ramp the mark beside it is drawn in.
    *
    * @param gradientX where the gradient starts, in canvas units
    * @param span      the gradient's width, measured from {@code gradientX}
    */
   public static void drawTextGradientFrom(CharSequence text, float x, float y, float size,
                                           Color left, Color right, float gradientX, float span) {
      if (FrameManager.isInFrame() && text.length() != 0) {
         long vg = Context.getHandle();
         int fontId = FontManager.getFontId(false);
         NanoVG.nvgFontFaceId(vg, fontId);
         NanoVG.nvgFontSize(vg, size);
         NanoVG.nvgTextAlign(vg, 9);
         NVGPaint paint = NanoVG.nvgLinearGradient(vg, gradientX, y, gradientX + Math.max(1.0F, span), y,
            getColor(left), getColor(right), PAINT.get());
         NanoVG.nvgFillPaint(vg, paint);
         if (PER_CHARACTER_DRAW && hasPUA(text)) {
            drawPUATextCharByChar(text, x, y, size, left, fontId);
         } else {
            NanoVG.nvgText(vg, x, y, run(text));
         }
      }
   }

   /**
    * The vertical offset of a font size's cap-height centre, measured once per size from the
    * letter "H". Layout code uses it to centre a label on a row without hard-coded nudges.
    */
   public static float getCapCenter(float size) {
      return getCapCenter(size, FontManager.getFontId(false));
   }

   /**
    * The same measurement in a specific face.
    *
    * <p>Everything that centres a line vertically goes through this, and it has to be asked per
    * face: one face's capitals do not sit where another's do, so a line set in one face but lined
    * up on the sans's cap centre is a few tenths of a unit off centre.
    */
   public static float getCapCenter(float size, int fontId) {
      long key = ((long) Float.floatToIntBits(size) << 32) ^ (fontId & 0xFFFFFFFFL);
      Float cached = CAP_CENTERS.get(key);
      if (cached != null) return cached;
      float center = size * 0.36F;
      try {
         long vg = Context.getHandle();
         if (vg != 0L) {
            NanoVG.nvgFontFaceId(vg, fontId);
            NanoVG.nvgFontSize(vg, size);
            NanoVG.nvgTextAlign(vg, 9);
            float[] bounds = BOUNDS_BUFFER.get();
            NanoVG.nvgTextBounds(vg, 0.0F, 0.0F, "H", bounds);
            center = (bounds[1] + bounds[3]) * 0.5F;
         }
      } catch (Throwable ignored) {
      }
      if (CAP_CENTERS.size() < 64) CAP_CENTERS.put(key, center);
      return center;
   }

   /**
    * Where a run's <b>ink</b> sits relative to the pen position, as {@code [x, y]} packed float
    * bits.
    *
    * <p>{@link #getCapCenter} answers "where is the middle of the capitals" for a whole line, and
    * that is what a label wants. A single glyph is a different question: its ink is not centred in
    * its advance, and for a {@code ?} it is not centred in the cap box either - so drawing one on
    * the cap centre leaves it visibly off-centre in the circle it sits in (the "question mark aik
    * dam centre me nahi" report).
    *
    * <p>The measurement is {@code nvgTextBounds} - never {@code nvgText}, which is the draw call
    * and would rasterise the glyph into the live frame at y = 0. The offsets are relative to the
    * same left/top alignment {@link #drawText} draws with, so subtracting them from a target point
    * lands the ink exactly on it. Without a NanoVG context the fallback is "centred in its
    * advance, on the cap centre", which is what every centred label did before this existed.
    *
    * <p>Memoised by the caller ({@link TextMetrics#inkCenter}).
    */
   static int[] inkCenter(CharSequence text, float size, int fontId) {
      float x = 0.0F;
      float y = size * 0.36F;
      if (text != null && text.length() != 0 && size > 0.0F) {
         try {
            long vg = Context.getHandle();
            if (vg != 0L) {
               NanoVG.nvgFontFaceId(vg, fontId);
               NanoVG.nvgFontSize(vg, size);
               NanoVG.nvgTextAlign(vg, 9);
               float[] bounds = BOUNDS_BUFFER.get();
               NanoVG.nvgTextBounds(vg, 0.0F, 0.0F, run(text), bounds);
               x = (bounds[0] + bounds[2]) * 0.5F;
               y = (bounds[1] + bounds[3]) * 0.5F;
            }
         } catch (Throwable ignored) {
            // Same contract as getCapCenter: a failed measurement falls back, never throws.
         }
      }
      return new int[] {Float.floatToRawIntBits(x), Float.floatToRawIntBits(y)};
   }

   public static void drawIcon(String icon, float x, float y, float size, Color color) {
      if (FrameManager.isInFrame()) {
         int fontId = FontManager.getIconFont() > 0 ? FontManager.getIconFont() : FontManager.getRegularFont();
         long vg = Context.getHandle();
         NanoVG.nvgFontFaceId(vg, fontId);
         NanoVG.nvgFontSize(vg, size);
         NanoVG.nvgTextAlign(vg, 18);
         NanoVG.nvgFillColor(vg, getColor(color));
         NanoVG.nvgText(vg, x, y, icon);
      }
   }

   /**
    * Measures a line straight through NanoVG.
    *
    * <p>This used to sum {@code nvgText}'s advance over the characters of an encoded line - and
    * {@code nvgText} is the <b>draw</b> call, so measuring a label was rasterising every one of
    * its glyphs (at y = 0, into the live frame) once per cache miss. {@link #decode(CharSequence)}
    * keeps the plaintext out of the heap while letting NanoVG lay the whole run out in one go, and
    * {@code nvgTextBounds} is the measurement that matches what {@code nvgText} draws - the two
    * have to agree, or every centred and fitted label drifts.
    *
    * <p>Still expensive (one NanoVG layout per call), so nothing that draws every frame should
    * call it directly - go through {@link TextMetrics}, which remembers the answer per
    * (text, size, font).
    */
   static float rawWidth(CharSequence text, float size, int fontId) {
      if (text == null || text.length() == 0 || size <= 0.0F) {
         return 0.0F;
      }
      long vg = Context.getHandle();
      if (vg == 0L) {
         return 0.0F;
      }

      NanoVG.nvgFontFaceId(vg, fontId);
      NanoVG.nvgFontSize(vg, size);
      float[] bounds = BOUNDS_BUFFER.get();
      NanoVG.nvgTextBounds(vg, 0.0F, 0.0F, run(text), bounds);
      // The tight ink box, so a line made only of spaces measures as zero - which is what a
      // caller that draws nothing for it wants anyway. This must never be replaced by summing
      // nvgText advances: that is a draw call, and measuring is not allowed to draw.
      return bounds[2] - bounds[0];
   }

   public static float getTextWidth(CharSequence text, float size, boolean bold) {
      return TextMetrics.width(text, size, FontManager.getFontId(bold));
   }

   public static float getTextWidth(CharSequence text, float size) {
      return getTextWidth(text, size, false);
   }

   public static float getTextWidthWithFont(CharSequence text, float size, int fontId) {
      return TextMetrics.width(text, size, fontId);
   }

   public static float getTextHeight(float size) {
      return size;
   }
}

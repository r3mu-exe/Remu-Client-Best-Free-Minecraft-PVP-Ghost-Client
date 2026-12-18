package dev.renderbridge.render.nanovg;

import java.awt.Color;

public class Renderer {
   private Renderer() {
   }

   public static void init() {
      Context.init();
      FontManager.loadFonts();
   }

   public static void reinit() {
      Context.reinit();
      FontManager.loadFonts();
   }

   public static void beginFrame() {
      FrameManager.beginFrame();
   }

   public static void endFrame() {
      FrameManager.endFrame();
   }

   public static boolean isInFrame() {
      return FrameManager.isInFrame();
   }

   public static void drawRoundedRect(float x, float y, float width, float height, float radius, Color color) {
      Drawing.drawRoundedRect(x, y, width, height, radius, color);
   }

   public static void drawRoundedRect(float x, float y, float width, float height, float radius, int argb) {
      Drawing.drawRoundedRect(x, y, width, height, radius, argb);
   }

   public static void drawRoundedRectVarying(
      float x, float y, float width, float height, float radTopLeft, float radTopRight, float radBottomRight, float radBottomLeft, Color color
   ) {
      Drawing.drawRoundedRectVarying(x, y, width, height, radTopLeft, radTopRight, radBottomRight, radBottomLeft, color);
   }

   public static void drawRoundedRectOutline(float x, float y, float width, float height, float radius, float strokeWidth, Color color) {
      Drawing.drawRoundedRectOutline(x, y, width, height, radius, strokeWidth, color);
   }

   public static void drawRoundedRectGradient(float x, float y, float width, float height, float radius, Color colorTop, Color colorBottom) {
      Drawing.drawRoundedRectGradient(x, y, width, height, radius, colorTop, colorBottom);
   }

   public static void drawRoundedRectGradient(float x, float y, float width, float height, float radius, int argbTop, int argbBottom) {
      Drawing.drawRoundedRectGradient(x, y, width, height, radius, argbTop, argbBottom);
   }

   public static void drawRoundedRectGradientH(float x, float y, float width, float height, float radius, Color colorLeft, Color colorRight) {
      Drawing.drawRoundedRectGradientH(x, y, width, height, radius, colorLeft, colorRight);
   }

   public static void drawRoundedRectGradientH(float x, float y, float width, float height, float radius, int argbLeft, int argbRight) {
      Drawing.drawRoundedRectGradientH(x, y, width, height, radius, argbLeft, argbRight);
   }

   public static void drawRoundedRectGradient3H(float x, float y, float width, float height, float radius, Color colorLeft, Color colorCenter, Color colorRight) {
      Drawing.drawRoundedRectGradient3H(x, y, width, height, radius, colorLeft, colorCenter, colorRight);
   }

   public static void drawRoundedRectGradient3H(float x, float y, float width, float height, float radius, int argbLeft, int argbCenter, int argbRight) {
      Drawing.drawRoundedRectGradient3H(x, y, width, height, radius, argbLeft, argbCenter, argbRight);
   }

   public static void drawGlowShadow(float x, float y, float width, float height, float radius, Color glowColor, float blur) {
      Drawing.drawGlowShadow(x, y, width, height, radius, glowColor, blur);
   }

   public static void drawGlowShadow(float x, float y, float width, float height, float radius, int argbGlow, float blur) {
      Drawing.drawGlowShadow(x, y, width, height, radius, argbGlow, blur);
   }

    public static void drawCircle(float x, float y, float radius, Color color) {
       Drawing.drawCircle(x, y, radius, color);
    }

    public static void drawCircleOutline(float x, float y, float radius, float strokeWidth, Color color) {
       Drawing.drawCircleOutline(x, y, radius, strokeWidth, color);
    }

   public static void drawRect(float x, float y, float width, float height, Color color) {
      Drawing.drawRect(x, y, width, height, color);
   }

   public static void drawRectOutline(float x, float y, float width, float height, float strokeWidth, Color color) {
      Drawing.drawRectOutline(x, y, width, height, strokeWidth, color);
   }

   public static void drawLine(float x1, float y1, float x2, float y2, float strokeWidth, Color color) {
      Drawing.drawLine(x1, y1, x2, y2, strokeWidth, color);
   }

   public static void drawRoundedRectWithShadow(
      float x, float y, float width, float height, float radius, Color color, Color shadowColor, float shadowBlur, float shadowSpread
   ) {
      Drawing.drawRoundedRectWithShadow(x, y, width, height, radius, color, shadowColor, shadowBlur, shadowSpread);
   }

   /**
    * Text is a {@link CharSequence}: pass a
    * {@link dev.renderbridge.util.ProtectedText} directly instead of its
    * {@code raw()} PUA String — the renderer decodes one char at a time, so the encoded
    * word never exists in the heap.
    */
   public static void drawText(CharSequence text, float x, float y, float size, Color color, boolean bold) {
      Text.drawText(text, x, y, size, color, bold);
   }

   public static void drawText(CharSequence text, float x, float y, float size, Color color) {
      Text.drawText(text, x, y, size, color);
   }

   public static void drawTextWithFont(CharSequence text, float x, float y, float size, Color color, int fontId) {
      Text.drawTextWithFont(text, x, y, size, color, fontId);
   }

   /**
    * A line filled with a left-to-right gradient (the site's headline treatment).
    *
    * @param span the gradient's width, measured from {@code x}
    */
   public static void drawTextGradient(CharSequence text, float x, float y, float size, Color left, Color right, float span) {
      Text.drawTextGradient(text, x, y, size, left, right, span);
   }

   /**
    * A line filled with a gradient whose own origin is not the text's - the second half of a
    * three-stop ramp (see {@code UiText.drawGradient3}).
    */
   public static void drawTextGradientFrom(CharSequence text, float x, float y, float size,
                                           Color left, Color right, float gradientX, float span) {
      Text.drawTextGradientFrom(text, x, y, size, left, right, gradientX, span);
   }

   /** Vertical offset that centres a font size's capitals on a row's centre line. */
   public static float getCapCenter(float size) {
      return Text.getCapCenter(size);
   }

   /** The same, in a specific face - see {@link Text#getCapCenter(float, int)}. */
   public static float getCapCenter(float size, int fontId) {
      return Text.getCapCenter(size, fontId);
   }

   public static void drawIcon(String icon, float x, float y, float size, Color color) {
      Text.drawIcon(icon, x, y, size, color);
   }

   public static float getTextWidth(CharSequence text, float size, boolean bold) {
      return Text.getTextWidth(text, size, bold);
   }

   public static float getTextWidth(CharSequence text, float size) {
      return Text.getTextWidth(text, size);
   }

   public static float getTextWidthWithFont(CharSequence text, float size, int fontId) {
      return Text.getTextWidthWithFont(text, size, fontId);
   }

   public static float getTextHeight(float size) {
      return Text.getTextHeight(size);
   }

   public static int getPoppinsFontId() {
      return FontManager.getPoppinsFont() > 0 ? FontManager.getPoppinsFont() : FontManager.getRegularFont();
   }

   public static int getJetBrainsFontId() {
      return FontManager.getJetbrainsFont() > 0 ? FontManager.getJetbrainsFont() : FontManager.getRegularFont();
   }

   public static int getRegularFontId() {
      return FontManager.getRegularFont() > 0 ? FontManager.getRegularFont() : 0;
   }

   public static int getMonacoFontId() {
      return FontManager.getMonacoFont() > 0 ? FontManager.getMonacoFont() : FontManager.getRegularFont();
   }

   /**
    * Comfortaa Bold - a face of its own, loaded beside the client's own.
    *
    * <p>The arraylist drew in it while the list was a port of adin's block; the ported pre-block
    * look draws in the client's sans, so nothing on the HUD asks for this id any more. It stays a
    * resolvable face (and an asset in the jar) for any drawing code that wants that type.
    *
    * <p>{@link FontManager} resolves a missing file to the bold sans, so this is always a drawable
    * id rather than a face that disappears with its file.
    */
   public static int getComfortaaFontId() {
      return FontManager.getComfortaaFont() > 0 ? FontManager.getComfortaaFont() : FontManager.getFontId(true);
   }

   public static int loadImage(String path) {
      return Image.loadImage(path);
   }

   public static void drawImage(int imageId, float x, float y, float width, float height, Color tint) {
      Image.drawImage(imageId, x, y, width, height, tint);
   }

   public static void drawImageRounded(int imageId, float x, float y, float width, float height, float radius, Color tint) {
      Image.drawImageRounded(imageId, x, y, width, height, radius, tint);
   }    public static void drawImageTinted(int imageId, float x, float y, float width, float height, Color color) {
        Image.drawImageTinted(imageId, x, y, width, height, color);
    }

    public static void drawImageTintedRounded(int imageId, float x, float y, float width, float height, float radius, Color color) {
        Image.drawImageTintedRounded(imageId, x, y, width, height, radius, color);
    }

    /** Uploads raw RGBA pixels as an image (the live player head has no file to load). */
    public static int createImageRGBA(int width, int height, java.nio.ByteBuffer pixels) {
        return Image.createImageRGBA(width, height, pixels);
    }

    /** {@link #createImageRGBA(int, int, java.nio.ByteBuffer)} with NanoVG image flags. */
    public static int createImageRGBA(int width, int height, java.nio.ByteBuffer pixels, int flags) {
        return Image.createImageRGBA(width, height, pixels, flags);
    }

    /** Refreshes the pixels of an image created by {@link #createImageRGBA}. */
    public static void updateImageRGBA(int imageId, int width, int height, java.nio.ByteBuffer pixels) {
        Image.updateImageRGBA(imageId, width, height, pixels);
    }

    /** {@link #updateImageRGBA(int, int, int, java.nio.ByteBuffer)} with NanoVG image flags. */
    public static void updateImageRGBA(int imageId, int width, int height, java.nio.ByteBuffer pixels, int flags) {
        Image.updateImageRGBA(imageId, width, height, pixels, flags);
    }

   public static void save() {
      Transform.save();
   }

   public static void restore() {
      Transform.restore();
   }

   public static void translate(float x, float y) {
      Transform.translate(x, y);
   }

   public static void scale(float x, float y) {
      Transform.scale(x, y);
   }

   public static void scissor(float x, float y, float width, float height) {
      Transform.scissor(x, y, width, height);
   }

   public static void intersectScissor(float x, float y, float width, float height) {
      Transform.intersectScissor(x, y, width, height);
   }

   public static void drawQuad(float x1, float y1, float x2, float y2, float x3, float y3, float x4, float y4, Color color) {
      Drawing.drawQuad(x1, y1, x2, y2, x3, y3, x4, y4, color);
   }

   public static void resetScissor() {
      Transform.resetScissor();
   }

   public static void cleanup() {
      FrameManager.resetInFrame();
      Context.cleanup();
   }
}

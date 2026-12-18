package dev.renderbridge.render.nanovg;

import java.awt.Color;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import dev.renderbridge.render.RenderService;
import org.lwjgl.nanovg.NVGPaint;
import org.lwjgl.nanovg.NanoVG;
import org.lwjgl.system.MemoryUtil;

import javax.imageio.ImageIO;

public class Image {
   /**
    * Levels the tint colour is snapped to before it becomes a cache key.
    *
    * <p>A tinted copy is keyed by its exact RGB, which is right for the handful of fixed icon
    * colours but wrong for the one place that animates them: the sidebar lerps a category icon's
    * colour for the whole 220 ms palette cross-fade, so every frame of a theme change asked for a
    * brand new colour, decoded the PNG again and uploaded another copy - and the map grew by one
    * entry per icon per frame, forever. Snapping to steps of {@code 8} puts the whole fade back
    * on a handful of copies without a step you can see on an 8x-downsampled glyph.
    */
   private static final int TINT_STEP = 8;
   private static final Map<String, Integer> IMAGE_CACHE = new ConcurrentHashMap<>();
   /** Reverse index: a loaded image id -> the resource it came from, for tinted copies. */
   private static final Map<Integer, String> IMAGE_PATHS = new ConcurrentHashMap<>();
   /** Tinted copies, keyed by {@code path#RRGGBB}; the alpha is applied at draw time. */
   private static final Map<String, Integer> TINTED_CACHE = new ConcurrentHashMap<>();
   /** The same tinted copies, keyed by {@code (id << 24) | rgb}. */
   private static final Map<Long, Integer> TINTED_BY_ID = new ConcurrentHashMap<>();
   private static final ThreadLocal<NVGPaint> PAINT = ThreadLocal.withInitial(NVGPaint::create);

   /**
    * Forgets every cached image id. Called when the NanoVG context is (re)created: ids are
    * context-local, so a surviving id would draw garbage - or nothing - after a rebuild.
    */
   public static void clearCache() {
      IMAGE_CACHE.clear();
      IMAGE_PATHS.clear();
      TINTED_CACHE.clear();
      TINTED_BY_ID.clear();
   }

   public static int loadImage(String path) {
      if (path != null && !path.isEmpty()) {
         Integer cached = IMAGE_CACHE.get(path);
         if (cached != null) {
            return cached;
         }

         long vg = RenderService.get();
         if (vg == 0L) {
            return -1;
         }

         ByteBuffer buffer = null;

         try {
            String cleanPath = path.startsWith("/") ? path.substring(1) : path;
            InputStream is = openResource(cleanPath);

            if (is == null) {
               return -1;
            }

            byte[] bytes = is.readAllBytes();
            is.close();
            buffer = MemoryUtil.memAlloc(bytes.length);
            buffer.put(bytes).flip();
            int image = NanoVG.nvgCreateImageMem(vg, 1, buffer);
            if (image > 0) {
               IMAGE_CACHE.put(path, image);
               IMAGE_PATHS.put(image, cleanPath);
            }

            return image;
         } catch (Exception e) {
            return -1;
         } finally {
            if (buffer != null) {
               MemoryUtil.nmemFree(MemoryUtil.memAddress(buffer));
            }
         }
      } else {
         return -1;
      }
   }

   public static void drawImage(int imageId, float x, float y, float width, float height, Color tint) {
      if (tint != null && !isWhite(tint)) {
         // A tint that carries colour is a recolour, not an opacity. The plain image pattern can
         // only apply the alpha byte, so a caller asking for black silently got the glyph's own
         // colour back - which is how the panel's category icons stayed white on the light
         // palette even once GuiTheme.iconOnSurface() had started returning black. Any non-white
         // tint goes through the CPU-tinted path; white keeps the cheap pattern, and an image
         // with no source file (the player's head) falls back to the plain one inside it.
         drawTinted(imageId, x, y, width, height, 0.0F, tint);
         return;
      }
      if (imageId > 0) {
         long vg = RenderService.get();
         if (vg != 0L) {
            float alpha = tint == null ? 1.0F : tint.getAlpha() * 0.003921569F;
            NVGPaint paint = NanoVG.nvgImagePattern(vg, x, y, width, height, 0.0F, imageId, alpha, PAINT.get());
            NanoVG.nvgBeginPath(vg);
            NanoVG.nvgRect(vg, x, y, width, height);
            NanoVG.nvgFillPaint(vg, paint);
            NanoVG.nvgFill(vg);
         }
      }
   }    /**
     * Uploads raw RGBA pixels as a NanoVG image (used for the live player head, which only
     * exists as pixels in the texture manager - NanoVG can only load files by path).
     *
     * @return the image id, or -1 when the context is not ready
     */
    public static int createImageRGBA(int width, int height, java.nio.ByteBuffer pixels) {
        return createImageRGBA(width, height, pixels, 0);
    }

    /**
     * Same as {@link #createImageRGBA(int, int, java.nio.ByteBuffer)} but with NanoVG image
     * flags, so pixel art (the player head) can be sampled with {@code NVG_IMAGE_NEAREST}.
     *
     * @return the image id, or -1 when the context is not ready
     */
    public static int createImageRGBA(int width, int height, java.nio.ByteBuffer pixels, int flags) {
        if (width <= 0 || height <= 0 || pixels == null) return -1;
        try {
            long vg = RenderService.get();
            if (vg == 0L) return -1;
            return NanoVG.nvgCreateImageRGBA(vg, width, height, flags, pixels);
        } catch (Throwable t) {
            return -1;
        }
    }

    /** Replaces the pixels of an image previously created by {@link #createImageRGBA}. */
    public static void updateImageRGBA(int imageId, int width, int height, java.nio.ByteBuffer pixels) {
        if (imageId <= 0 || width <= 0 || height <= 0 || pixels == null) return;
        try {
            long vg = RenderService.get();
            if (vg != 0L) NanoVG.nvgUpdateImage(vg, imageId, pixels);
        } catch (Throwable ignored) {
        }
    }

    /**
     * Same as {@link #updateImageRGBA(int, int, int, java.nio.ByteBuffer)}; the image flags
     * were fixed when the image was created, so this overload only exists to keep the call
     * sites of the player head readable.
     */
    public static void updateImageRGBA(int imageId, int width, int height, java.nio.ByteBuffer pixels, int flags) {
        updateImageRGBA(imageId, width, height, pixels);
    }

    public static void drawImageRounded(int imageId, float x, float y, float width, float height, float radius, Color tint) {
      if (tint != null && !isWhite(tint)) {
         drawTinted(imageId, x, y, width, height, radius, tint);
         return;
      }
      if (imageId > 0) {
         long vg = RenderService.get();
         if (vg != 0L) {
            float alpha = tint == null ? 1.0F : tint.getAlpha() * 0.003921569F;
            NVGPaint paint = NanoVG.nvgImagePattern(vg, x, y, width, height, 0.0F, imageId, alpha, PAINT.get());
            NanoVG.nvgBeginPath(vg);
            NanoVG.nvgRoundedRect(vg, x, y, width, height, radius);
            NanoVG.nvgFillPaint(vg, paint);
            NanoVG.nvgFill(vg);
         }
      }
   }

   /**
    * Draws an image recoloured to {@code color} (its RGB; the alpha is the pattern's opacity).
    *
    * <p>The previous implementation filled the icon's rectangle with the tint and then switched
    * the whole framebuffer to {@code NVG_DESTINATION_IN} before drawing the glyph. Because the
    * NanoVG frame is rendered straight into the main framebuffer, every transparent pixel of the
    * glyph erased what was underneath to black - a black square behind every tinted icon. The
    * tint is now baked into a cached copy of the image instead, and the draw is a plain
    * {@code SOURCE_OVER} image fill, so nothing outside the glyph is ever touched.
    */
   public static void drawImageTinted(int imageId, float x, float y, float width, float height, Color color) {
      drawTinted(imageId, x, y, width, height, 0.0F, color);
   }

   /** Rounded variant of {@link #drawImageTinted(int, float, float, float, float, Color)}. */
   public static void drawImageTintedRounded(int imageId, float x, float y, float width, float height,
                                             float radius, Color color) {
      drawTinted(imageId, x, y, width, height, radius, color);
   }

   private static void drawTinted(int imageId, float x, float y, float width, float height, float radius, Color color) {
      if (imageId <= 0 || width <= 0.0F || height <= 0.0F) return;
      float alpha = color == null ? 1.0F : color.getAlpha() * 0.003921569F;
      if (alpha <= 0.0F) return;
      long vg = RenderService.get();
      if (vg == 0L) return;
      int target = tintedImage(imageId, color);
      if (target <= 0) return;
      NVGPaint paint = NanoVG.nvgImagePattern(vg, x, y, width, height, 0.0F, target, alpha, PAINT.get());
      NanoVG.nvgBeginPath(vg);
      if (radius > 0.0F) {
         NanoVG.nvgRoundedRect(vg, x, y, width, height, radius);
      } else {
         NanoVG.nvgRect(vg, x, y, width, height);
      }
      NanoVG.nvgFillPaint(vg, paint);
      NanoVG.nvgFill(vg);
   }

   /**
    * The id to draw for {@code imageId} when it has to come out in {@code color}.
    *
    * @return a cached tinted copy, {@code imageId} itself for a white tint (or for an image
    *         that has no source file, such as the player's head), or {@code -1} to draw nothing
    */
   private static int tintedImage(int imageId, Color color) {
      if (color == null || isWhite(color)) return imageId;
      String path = IMAGE_PATHS.get(imageId);
      if (path == null) return imageId;
      int rgb = quantiseTint(color.getRed() << 16 | color.getGreen() << 8 | color.getBlue());
      // Keyed by id rather than path: the icons are drawn tinted many times per frame, and
      // building "path#RRGGBB" for each of them was pure garbage.
      long key = (long) imageId << 24 | rgb & 0xFFFFFFL;
      Integer cached = TINTED_BY_ID.get(key);
      if (cached != null) return cached;
      int id = tintedImage(path, rgb);
      if (id > 0) TINTED_BY_ID.put(key, id);
      return id;
   }

   /**
    * A tinted copy of the image at {@code path}: the source glyph's RGB multiplied by
    * {@code rgb}, its alpha untouched (opacity is applied by the draw). Cached, so a colour
    * costs one decode for the lifetime of the context.
    *
    * @return the tinted image id, or {@code -1} when the resource cannot be read
    */
   public static int tintedImage(String path, int rgb) {
      if (path == null || path.isEmpty()) return -1;
      String key = path + "#" + (rgb & 0xFFFFFF);
      Integer cached = TINTED_CACHE.get(key);
      if (cached != null) return cached;
      int id = uploadTinted(path, rgb);
      if (id > 0) TINTED_CACHE.put(key, id);
      return id;
   }

   /** True for a tint that means "no recolour" - the plain image pattern then keeps the glyph. */
   private static boolean isWhite(Color color) {
      return color.getRed() >= 255 && color.getGreen() >= 255 && color.getBlue() >= 255;
   }

   /** Snaps a tint's channels to {@link #TINT_STEP}, so a fading tint reuses cached copies. */
   static int quantiseTint(int rgb) {
      return snap(rgb >>> 16 & 0xFF) << 16 | snap(rgb >>> 8 & 0xFF) << 8 | snap(rgb & 0xFF);
   }

   private static int snap(int channel) {
      return Math.min(255, (channel + TINT_STEP / 2) / TINT_STEP * TINT_STEP);
   }

   /** Multiplies one ARGB pixel's colour by {@code rgb}; alpha is carried through as-is. */
   public static int tintPixel(int argb, int rgb) {
      int alpha = argb >>> 24;
      if (alpha == 0) return 0;
      int red = (argb >>> 16 & 0xFF) * (rgb >>> 16 & 0xFF) / 255;
      int green = (argb >>> 8 & 0xFF) * (rgb >>> 8 & 0xFF) / 255;
      int blue = (argb & 0xFF) * (rgb & 0xFF) / 255;
      return alpha << 24 | red << 16 | green << 8 | blue;
   }

   private static int uploadTinted(String path, int rgb) {
      try {
         long vg = RenderService.get();
         if (vg == 0L) return -1;
         InputStream is = openResource(path);
         if (is == null) return -1;
         java.awt.image.BufferedImage source = javax.imageio.ImageIO.read(is);
         is.close();
         if (source == null) return -1;
         int width = source.getWidth();
         int height = source.getHeight();
         if (width <= 0 || height <= 0) return -1;
         ByteBuffer buffer = MemoryUtil.memAlloc(width * height * 4);
         try {
            int[] row = new int[width];
            for (int line = 0; line < height; line++) {
               source.getRGB(0, line, width, 1, row, 0, width);
               for (int column = 0; column < width; column++) {
                  int tinted = tintPixel(row[column], rgb);
                  // NanoVG wants RGBA bytes, top row first.
                  buffer.put((byte) (tinted >>> 16 & 0xFF));
                  buffer.put((byte) (tinted >>> 8 & 0xFF));
                  buffer.put((byte) (tinted & 0xFF));
                  buffer.put((byte) (tinted >>> 24));
               }
            }
            buffer.flip();
            return NanoVG.nvgCreateImageRGBA(vg, width, height, 0, buffer);
         } finally {
            MemoryUtil.nmemFree(MemoryUtil.memAddress(buffer));
         }
      } catch (Throwable t) {
         return -1;
      }
   }

   /** Resolves a resource path on the classpath, in the order {@link #loadImage} tries. */
   private static InputStream openResource(String cleanPath) {
      InputStream is = Image.class.getClassLoader().getResourceAsStream(cleanPath);
      if (is == null) is = Thread.currentThread().getContextClassLoader().getResourceAsStream(cleanPath);
      if (is == null) is = Image.class.getResourceAsStream("/" + cleanPath);
      return is;
   }

   public static void drawImageCentered(int imageId, float cx, float cy, float size, Color tint) {
      drawImage(imageId, cx - size / 2.0F, cy - size / 2.0F, size, size, tint);
   }

   public static void drawImageSized(int imageId, float x, float y, float w, float h) {
      drawImage(imageId, x, y, w, h, null);
   }
}

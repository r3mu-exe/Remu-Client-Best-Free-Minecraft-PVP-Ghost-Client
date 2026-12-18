package dev.renderbridge.render.nanovg;

import dev.renderbridge.render.NanoVg;
import java.io.InputStream;
import java.nio.ByteBuffer;
import org.lwjgl.nanovg.NanoVG;
import org.lwjgl.system.MemoryUtil;

public class FontManager {
   private static int regularFont = -1;
   private static int boldFont = -1;
   private static int iconFont = -1;
   private static int jetbrainsFont = -1;
   private static int poppinsFont = -1;
   private static int monacoFont = -1;
   private static int customFont = -1;
   private static int comfortaaFont = -1;
   private static int dashboardBodyFont = -1;

   public static int getDashboardBodyFont() {
      return dashboardBodyFont >= 0 ? dashboardBodyFont : getFontId(false);
   }

   public static int getRegularFont() {
      return regularFont;
   }

   public static int getBoldFont() {
      return boldFont;
   }

   public static int getIconFont() {
      return iconFont;
   }

   public static int getJetbrainsFont() {
      return jetbrainsFont;
   }

   public static int getPoppinsFont() {
      return poppinsFont;
   }

   public static int getMonacoFont() {
      return monacoFont;
   }

   public static int getCustomFont() {
      return customFont;
   }

   /**
    * <b>Comfortaa Bold</b> - a face of its own, loaded beside the client's own.
    *
    * <p>It was added for the arraylist's port of adin's block, whose every label is set in it; that
    * look was replaced by the pre-block list, which is drawn in the client's sans, so nothing on the
    * HUD asks for this face any more. It is kept loaded because it is a real asset in the jar (with
    * its license beside it) and a resolvable face for any drawing code that wants that type.
    *
    * <p>It is the same kind of asset as the other faces here - a TTF loaded into the NanoVG context,
    * not an MSDF atlas - and it falls back to the bold sans when the file is missing, so a stripped
    * build draws rather than fails.
    */
    public static int getComfortaaFont() {
      return comfortaaFont;
   }

   public static void loadFonts() {
      if (!NanoVg.isAvailable()) {
         return;
      }
      Context.assertValid();

      try {
         regularFont = loadFont("default", "/assets/renderbridge/font/sans.ttf");
         boldFont = loadFont("sans", "/assets/renderbridge/font/sans.ttf");

         try {
            dashboardBodyFont = loadFont("dashboard-body", "/assets/renderbridge/font/lexend-regular.ttf");
         } catch (Exception unavailable) {
            dashboardBodyFont = -1;
         }

         try {
            customFont = loadFont("custom", "/assets/renderbridge/font/custom.ttf");
         } catch (Exception e) {
            customFont = regularFont;
         }

         jetbrainsFont = regularFont;
         poppinsFont = regularFont;
         monacoFont = regularFont;

         try {
            comfortaaFont = loadFont("comfortaa", "/assets/renderbridge/font/comfortaa-bold.ttf");
         } catch (Exception e) {
            comfortaaFont = -1;
         }

         try {
            iconFont = loadFont("fa-solid", "/assets/renderbridge/font/fa-solid-900.ttf");
         } catch (Exception e) {
            iconFont = regularFont;
         }

         if (regularFont == -1) {
            regularFont = 0;
         }

         if (boldFont == -1) {
            boldFont = regularFont;
         }

         // A missing Comfortaa is not a reason for a row to draw nothing: the face resolves to the
         // bold sans, which is what the list was drawn in before the port.
         if (comfortaaFont <= 0) {
            comfortaaFont = boldFont;
         }
      } catch (Exception e) {
         e.printStackTrace();
         regularFont = 0;
         boldFont = 0;
      }
   }

   private static int loadFont(String name, String path) throws Exception {
      String cleanPath = path.startsWith("/") ? path : "/" + path;

      try (InputStream is = FontManager.class.getResourceAsStream(cleanPath)) {
         InputStream stream = is != null ? is : Thread.currentThread().getContextClassLoader().getResourceAsStream(cleanPath.substring(1));
         if (stream == null) {
            throw new RuntimeException("Font not found on classpath: " + cleanPath);
         } else {
            return createFontFromStream(name, stream);
         }
      }
   }

   private static int createFontFromStream(String name, InputStream is) throws Exception {
      byte[] bytes = is.readAllBytes();
      ByteBuffer buffer = MemoryUtil.memAlloc(bytes.length);
      buffer.put(bytes).flip();
      int font = NanoVG.nvgCreateFontMem(Context.getHandle(), name, buffer, true);
      if (font == -1) {
         MemoryUtil.nmemFree(MemoryUtil.memAddress(buffer));
         throw new RuntimeException("Failed to create NanoVG font: " + name);
      } else {
         return font;
      }
   }

   public static int getFontId(boolean bold) {
      int fontId = bold ? boldFont : regularFont;
      if (fontId <= 0) {
         fontId = regularFont > 0 ? regularFont : boldFont;
      }

      if (fontId <= 0) {
         fontId = 1;
      }

      return fontId;
   }
}

package dev.renderbridge.compat;

import java.io.FileOutputStream;
import java.io.PrintStream;
import java.text.SimpleDateFormat;
import java.util.Date;

public final class ModLogger {
   private static final SimpleDateFormat fmt = new SimpleDateFormat("HH:mm:ss.SSS");
   private static PrintStream file;

   static {
      try {
         file = new PrintStream(new FileOutputStream("renderbridge-diag.log", true));
         log("=== core diag log started ===");
      } catch (Exception e) {
         file = null;
      }
   }

   private ModLogger() {}

   public static void log(String msg) {
      String line = "[" + fmt.format(new Date()) + "] " + msg;
      System.out.println("[core] " + msg);
      if (file != null) {
         try {
            file.println(line);
            file.flush();
         } catch (Exception ignored) {
         }
      }
   }

   public static void err(String msg, Throwable t) {
      String line = "[" + fmt.format(new Date()) + "] ERROR: " + msg;
      System.out.println("[core] ERROR: " + msg);
      if (t != null) {
         t.printStackTrace();
      }
      if (file != null) {
         try {
            file.println(line);
            if (t != null) {
               t.printStackTrace(file);
            }
            file.flush();
         } catch (Exception ignored) {
         }
      }
   }
}

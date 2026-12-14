package net.augustus.utils;

import com.sun.jna.Library;
import com.sun.jna.Native;
import java.util.Locale;

/**
 * Windows draws every process that is not DPI aware into a virtual 96 DPI coordinate space. On a
 * scaled display (for example 2560x1600 at 150%) a Java 8 process therefore sees a 1707x1067
 * desktop, while LWJGL still gets the real 2560x1600 display mode. Going fullscreen then builds a
 * 2560x1600 framebuffer for a 1707x1067 canvas: the picture is cropped/zoomed and the mouse
 * coordinates no longer match the framebuffer, which makes the game impossible to control.
 *
 * <p>Opting into DPI awareness before the AWT/LWJGL window exists makes every size report real
 * pixels, so fullscreen renders at the native resolution with correct mouse mapping.
 */
public final class WindowsDpi {
   private static boolean initialized;

   private WindowsDpi() {
   }

   /**
    * Must be called before the first window (AWT frame or LWJGL Display) is created. Safe to call
    * multiple times, does nothing on other operating systems and never throws.
    */
   public static synchronized void enable() {
      if (initialized) {
         return;
      }

      initialized = true;
      String osName = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
      if (!osName.contains("win")) {
         return;
      }

      try {
         User32.INSTANCE.SetProcessDPIAware();
      } catch (Throwable ignored) {
         // JNA missing, native dispatch blocked or the process is already DPI aware - the game
         // still runs, only the DPI virtualisation on scaled displays stays in place.
      }
   }

   private interface User32 extends Library {
      User32 INSTANCE = Native.load("user32", User32.class);

      boolean SetProcessDPIAware();
   }

   /**
    * Scale factor of the primary display, for example 1.5 at 150%. Only meaningful once the process
    * is DPI aware, otherwise AWT keeps reporting 96 DPI.
    */
   public static double getScale() {
      try {
         double scale = java.awt.Toolkit.getDefaultToolkit().getScreenResolution() / 96.0D;
         return scale > 1.0D ? scale : 1.0D;
      } catch (Throwable ignored) {
         return 1.0D;
      }
   }
}
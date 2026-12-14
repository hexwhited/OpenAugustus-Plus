package net.augustus.utils;

import com.sun.jna.Library;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import java.util.Locale;

/**
 * Borderless fullscreen that keeps the existing window alive.
 *
 * <p>LWJGL 2 implements {@code Display.setFullscreen(true)} by destroying the whole native window
 * and creating a new one. On this client that also recreates the GL surface and re-registers the
 * input objects, and the fresh window does not always end up activated again - the picture looks
 * right while the keyboard and the mouse stay dead.
 *
 * <p>Instead of recreating anything, the window style is switched to a popup and the window is
 * stretched over the monitor, which is what "borderless fullscreen" games do. The render thread
 * keeps the same window, the same GL context and the same input state.
 */
public final class WindowsFullscreen {
   private static final int GWL_STYLE = -16;
   private static final long WS_POPUP = 0x80000000L;
   private static final long WS_VISIBLE = 0x10000000L;
   private static final long WS_CLIPSIBLINGS = 0x04000000L;
   private static final long WS_CLIPCHILDREN = 0x02000000L;
   private static final int SWP_FRAMECHANGED = 0x0020;
   private static final int SWP_SHOWWINDOW = 0x0040;
   private static final int SWP_NOZORDER = 0x0004;
   private static final int SWP_NOOWNERZORDER = 0x0200;

   private static Pointer window;
   private static long savedStyle;
   private static int savedLeft;
   private static int savedTop;
   private static int savedWidth;
   private static int savedHeight;
   private static boolean borderless;

   private WindowsFullscreen() {
   }

   public static boolean isBorderless() {
      return borderless;
   }

   /**
    * Switches the game window to borderless fullscreen. Returns false when the window could not be
    * found or the native calls failed, so the caller can fall back to the LWJGL implementation.
    */
   public static boolean enter(int width, int height) {
      if (borderless) {
         return true;
      }

      if (!isWindows()) {
         return false;
      }

      try {
         Pointer hWnd = findWindow();
         if (hWnd == null) {
            return false;
         }

         int[] rect = getWindowRect(hWnd);
         if (rect == null) {
            return false;
         }

         long style = User32.INSTANCE.GetWindowLongPtrA(hWnd, GWL_STYLE);
         if (!User32.INSTANCE.SetWindowLongPtrA(hWnd, GWL_STYLE, WS_POPUP | WS_VISIBLE | WS_CLIPSIBLINGS | WS_CLIPCHILDREN)) {
            return false;
         }

         if (!User32.INSTANCE.SetWindowPos(hWnd, null, 0, 0, width, height, SWP_FRAMECHANGED | SWP_SHOWWINDOW | SWP_NOOWNERZORDER)) {
            User32.INSTANCE.SetWindowLongPtrA(hWnd, GWL_STYLE, style);
            return false;
         }

         window = hWnd;
         savedStyle = style;
         savedLeft = rect[0];
         savedTop = rect[1];
         savedWidth = rect[2] - rect[0];
         savedHeight = rect[3] - rect[1];
         borderless = true;
         return true;
      } catch (Throwable ignored) {
         return false;
      }
   }

   /** Restores the decorated window at its previous position and size. */
   public static boolean exit() {
      if (!borderless) {
         return false;
      }

      try {
         User32.INSTANCE.SetWindowLongPtrA(window, GWL_STYLE, savedStyle);
         User32.INSTANCE.SetWindowPos(
            window, null, savedLeft, savedTop, savedWidth, savedHeight, SWP_FRAMECHANGED | SWP_NOZORDER
         );
         return true;
      } catch (Throwable ignored) {
         return false;
      } finally {
         borderless = false;
         window = null;
      }
   }

   /**
    * Screen size in the coordinate space this process uses for windows: real pixels when the JVM is
    * DPI aware, the virtualised 96 DPI pixels when it is not. Always use this for window geometry,
    * {@code Display.getDesktopDisplayMode()} reports physical pixels and mismatches on scaled or
    * 1080p displays.
    */
   public static int getScreenWidth() {
      if (!isWindows()) {
         return 0;
      }

      try {
         return User32.INSTANCE.GetSystemMetrics(0);
      } catch (Throwable ignored) {
         return 0;
      }
   }

   public static int getScreenHeight() {
      if (!isWindows()) {
         return 0;
      }

      try {
         return User32.INSTANCE.GetSystemMetrics(1);
      } catch (Throwable ignored) {
         return 0;
      }
   }

   /** Real client area of the game window, in pixels. */
   public static int getClientWidth() {
      return getClientRect()[0];
   }

   public static int getClientHeight() {
      return getClientRect()[1];
   }

   private static int[] getClientRect() {
      if (!isWindows()) {
         return new int[]{0, 0};
      }

      try {
         Pointer hWnd = window != null ? window : findWindow();
         if (hWnd == null) {
            return new int[]{0, 0};
         }

         com.sun.jna.Memory memory = new com.sun.jna.Memory(16L);
         if (!User32.INSTANCE.GetClientRect(hWnd, memory)) {
            return new int[]{0, 0};
         }

         return new int[]{memory.getInt(8L), memory.getInt(12L)};
      } catch (Throwable ignored) {
         return new int[]{0, 0};
      }
   }

   /** Brings the game window back to the foreground, used when the resize loses the activation. */
   public static void focus() {
      if (!isWindows()) {
         return;
      }

      try {
         Pointer hWnd = window != null ? window : findWindow();
         if (hWnd == null) {
            return;
         }

         User32.INSTANCE.SetForegroundWindow(hWnd);
         User32.INSTANCE.SetActiveWindow(hWnd);
         User32.INSTANCE.SetFocus(hWnd);
      } catch (Throwable ignored) {
      }
   }

   private static Pointer findWindow() {
      Pointer hWnd = User32.INSTANCE.GetActiveWindow();
      if (!isOwnWindow(hWnd)) {
         hWnd = User32.INSTANCE.GetForegroundWindow();
      }

      return isOwnWindow(hWnd) ? hWnd : null;
   }

   private static boolean isOwnWindow(Pointer hWnd) {
      if (hWnd == null || !User32.INSTANCE.IsWindow(hWnd)) {
         return false;
      }

      try {
         int[] processId = new int[1];
         User32.INSTANCE.GetWindowThreadProcessId(hWnd, processId);
         return processId[0] == Kernel32.INSTANCE.GetCurrentProcessId();
      } catch (Throwable ignored) {
         return true;
      }
   }

   private static int[] getWindowRect(Pointer hWnd) {
      int[] rect = new int[4];
      com.sun.jna.Memory memory = new com.sun.jna.Memory(16L);
      if (!User32.INSTANCE.GetWindowRect(hWnd, memory)) {
         return null;
      }

      for (int i = 0; i < 4; i++) {
         rect[i] = memory.getInt(i * 4L);
      }

      return rect;
   }

   private static boolean isWindows() {
      return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
   }

   private interface User32 extends Library {
      User32 INSTANCE = Native.load("user32", User32.class);

      Pointer GetActiveWindow();

      Pointer GetForegroundWindow();

      boolean IsWindow(Pointer hWnd);

      boolean SetForegroundWindow(Pointer hWnd);

      Pointer SetActiveWindow(Pointer hWnd);

      Pointer SetFocus(Pointer hWnd);

      long GetWindowLongPtrA(Pointer hWnd, int index);

      boolean SetWindowLongPtrA(Pointer hWnd, int index, long value);

      boolean SetWindowPos(Pointer hWnd, Pointer insertAfter, int x, int y, int width, int height, int flags);

      boolean GetWindowRect(Pointer hWnd, Pointer rect);

      boolean GetClientRect(Pointer hWnd, Pointer rect);

      int GetSystemMetrics(int index);

      int GetWindowThreadProcessId(Pointer hWnd, int[] processId);
   }

   private interface Kernel32 extends Library {
      Kernel32 INSTANCE = Native.load("kernel32", Kernel32.class);

      int GetCurrentProcessId();
   }
}
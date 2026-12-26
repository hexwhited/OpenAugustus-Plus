package net.augustus.clickgui;

import java.util.HashMap;
import java.util.Map;
import net.augustus.ClientManagers;
import net.augustus.modules.render.ClickGui;
import net.augustus.render.RenderUtil;
import net.augustus.render.WindowFadeRenderer;
import net.augustus.utils.audio.ClientSounds;
import net.augustus.utils.render.BlurShadowManager;
import net.augustus.utils.render.ColorUtil;
import net.augustus.utils.shader.RoundRectShader;
import net.augustus.font.FontManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import org.lwjgl.opengl.GL11;

public final class NewPanelChrome {
   public static final int HEADER_HEIGHT = 52;
   public static int TEXT = 0xFFF0EEEE;
   public static int TEXT_DIM = 0xFFC6C3C3;
   public static int MUTED = 0xFF8B8888;
   public static int LINE = 0xFF2D2C2C;
   public static int ACCENT = 0xFF2F90D5;
   public static int ACCENT_BRIGHT = 0xFF52A9E3;
   public static int ACCENT_DIM = 0xFF263C4A;
   public static int ROW_SELECTED = 0xFF383737;
   public static int INPUT_BG = 0xFF191818;
   public static int GOLD = 0xFFD8A444;
   public static int RED = 0xFFE05A5A;
      private static final Map<Object, Float> ANIMATIONS = new HashMap<>();
   private static long lastFrameNanos;
   private static float frameDelta = 0.016F;

   private NewPanelChrome() {
   }

   public static boolean isNewMode() {
      return ClientManagers.moduleManager.clickGui.isNewGuiMode();
   }

   public static float animate(Object key, float target, float speed) {
      Float previous = ANIMATIONS.get(key);
      float current = previous == null ? target : previous;
      float factor = (float)(1.0 - Math.exp(-(double)(speed * frameDelta)));
      current += (target - current) * factor;
      if (Math.abs(current - target) < 0.0015F) {
         current = target;
      }

      ANIMATIONS.put(key, current);
      return current;
   }

   public static int withAlpha(int color, float alpha) {
      int a = (int)((float)(color >>> 24 & 255) * Math.max(0.0F, Math.min(1.0F, alpha)));
      return a <= 0 ? 0 : a << 24 | color & 16777215;
   }

   public static int mixColor(int from, int to, float t) {
      t = Math.max(0.0F, Math.min(1.0F, t));
      int a = (int)((float)(from >>> 24 & 255) + (float)((to >>> 24 & 255) - (from >>> 24 & 255)) * t);
      int r = (int)((float)(from >>> 16 & 255) + (float)((to >>> 16 & 255) - (from >>> 16 & 255)) * t);
      int g = (int)((float)(from >>> 8 & 255) + (float)((to >>> 8 & 255) - (from >>> 8 & 255)) * t);
      int b = (int)((float)(from & 255) + (float)((to & 255) - (from & 255)) * t);
      return a << 24 | r << 16 | g << 8 | b;
   }

   public static boolean inside(int x1, int y1, int x2, int y2, int x, int y) {
      return x >= x1 && y >= y1 && x < x2 && y < y2;
   }

   private static int opaque(int color) {
      return color | 0xFF000000;
   }

   public static void refreshTheme(ClickGui clickGui) {
      int header = clickGui.headerColor.getColorInt((byte)0);
      int text = clickGui.textColor.getColorInt((byte)0);
      int accent = clickGui.hoverTextColor.getColorInt((byte)0);
      int disabled = clickGui.disabledColor.getColorInt((byte)0);
      TEXT = text;
      TEXT_DIM = withAlpha(text, 0.86F);
      MUTED = withAlpha(text, 0.62F);
      LINE = withAlpha(mixColor(opaque(header), 0xFFFFFFFF, 0.10F), 0.55F);
      ACCENT = accent;
      ACCENT_BRIGHT = mixColor(accent, 0xFFFFFFFF, 0.24F);
      ACCENT_DIM = mixColor(opaque(header), accent, 0.32F);
      ROW_SELECTED = mixColor(opaque(header), accent, 0.18F);
      INPUT_BG = mixColor(opaque(header), 0xFF000000, 0.26F);
      GOLD = accent;
      RED = mixColor(disabled, 0xFFFFFFFF, 0.22F);
   }

   private static int outlineBorderColor(ClickGui clickGui) {
      return withAlpha(mixColor(opaque(clickGui.outlineColor.getColorInt((byte)0)), 0xFFFFFFFF, 0.22F), 0.85F);
   }

   public static int[] mouseClicked(ClickGuiWindow window, int mouseX, int mouseY, int mouseButton) {
      ScaledResolution sr = new ScaledResolution(Minecraft.getMinecraft());
      int scale = sr.getScaleFactor();
      int scaledMouseX = mouseX * scale;
      int scaledMouseY = mouseY * scale;
      int localX = scaledMouseX - window.getX();
      int localY = scaledMouseY - window.getY();
      int width = window.getWidth();
      int height = window.getHeight();
      window.dragStartMouseX = scaledMouseX;
      window.dragStartMouseY = scaledMouseY;
      window.dragStartWindowX = window.getX();
      window.dragStartWindowY = window.getRawY();
      boolean overControls = localY >= 11 && localY < 41 && localX >= width - 105 && localX < width - 11;
      window.draggingTitleBar = localY >= 0
         && localY < HEADER_HEIGHT
         && localX >= 0
         && localX < width - 116
         && !overControls
         && window.isVisible();
      window.resizing = localX >= width - 15 && localY >= height - 15 && localX < width && localY < height;
      if (mouseButton == 0 && localY >= 11 && localY < 41) {
         if (localX >= width - 41 && localX < width - 11) {
            window.closeWindow();
            window.closed = true;
            ClientSounds.playSound(ClientSounds.AUGUSTUS_TEXTURE);
         } else if (localX >= width - 73 && localX < width - 43) {
            if (window.isFullScreen()) {
               window.setWidth(window.getWindowWidth());
               window.setHeight(window.getWindowHeight());
               window.setX(window.getWindowX());
               window.setY(window.getWindowY());
            } else {
               window.saveWindowedLayout();
               Minecraft mc = Minecraft.getMinecraft();
               window.setWidth(mc.getFramebuffer().framebufferWidth);
               window.setHeight(mc.getFramebuffer().framebufferHeight);
               window.setX(0);
               window.setY(0);
            }

            window.setFullScreen(!window.isFullScreen());
            ClientSounds.playSound(ClientSounds.AUGUSTUS_TEXTURE);
         } else if (localX >= width - 105 && localX < width - 75) {
            window.closeWindow();
            window.closed = true;
            ClientSounds.playSound(ClientSounds.AUGUSTUS_TEXTURE);
         }
      }

      return new int[]{localX, localY};
   }

   public static void render(ClickGuiWindow window, int mouseX, int mouseY, String title, BodyRenderer body) {
      if (!window.isRendered()) {
         return;
      }

      long now = System.nanoTime();
      if (lastFrameNanos == 0L) {
         frameDelta = 0.016F;
         lastFrameNanos = now;
      } else {
         long elapsed = now - lastFrameNanos;
         if (elapsed > 2000000L) {
            frameDelta = Math.max(0.004F, Math.min(0.05F, (float)elapsed / 1.0E9F));
            lastFrameNanos = now;
         }
      }
      ScaledResolution sr = new ScaledResolution(Minecraft.getMinecraft());
      int scale = sr.getScaleFactor();
      int scaledMouseX = mouseX * scale;
      int scaledMouseY = mouseY * scale;
      if (window.mouseDragging && !window.isFullScreen()) {
         if (window.draggingTitleBar) {
            window.setX(scaledMouseX - (window.dragStartMouseX - window.dragStartWindowX));
            window.setY(scaledMouseY - (window.dragStartMouseY - window.dragStartWindowY));
            window.setWindowX(window.getX());
            window.setWindowY(window.getRawY());
         }

         if (window.resizing) {
            window.setWidth(Math.max(550, scaledMouseX - window.getX()));
            window.setHeight(Math.max(300, scaledMouseY - window.getY()));
         }
      }

      int localMouseX = scaledMouseX - window.getX();
      int localMouseY = scaledMouseY - window.getY();
      int width = window.getWidth();
      int height = window.getHeight();
      float radius = window.frameRadius();
      GlStateManager.pushMatrix();
      GL11.glScaled(1.0 / (double)scale, 1.0 / (double)scale, 1.0);
      GlStateManager.translate((float)window.getX(), (float)window.getY(), 0.0F);
      ClickGui clickGui = ClientManagers.moduleManager.clickGui;
      refreshTheme(clickGui);
      float fadeAlpha = window.getFadeAlpha();
      boolean fadeVisible = fadeAlpha > 0.0F;
      int bgColor = clickGui.backgroundColor.getColorInt((byte)0);
      if (!WindowFadeRenderer.isCapturingSnapshot()) {
         BlurShadowManager.enableOneShotPass(fadeVisible && clickGui.clickGui.isBlurActive(), fadeVisible && clickGui.clickGui.isShadowActive());
         BlurShadowManager.submitRenderTask(false, pass -> window.renderBackgroundPass(bgColor, clickGui, pass, fadeAlpha));
      }
      float topInset = radius > 0.5F ? 1.0F : 0.0F;
      RenderUtil.drawTopRoundedRect(
         topInset,
         topInset,
         (float)width - topInset * 2.0F,
         (float)HEADER_HEIGHT - topInset,
         Math.max(0.0F, radius - topInset),
         (byte)1,
         clickGui.headerColor.getColorInt((byte)0)
      );
      if (!window.isFullScreen() && clickGui.backgroundColor.getAlpha() > 0) {
         RenderUtil.drawResizeCornerTriangle(
            (float)(width - 20),
            (float)(height - 20),
            (float)width,
            (float)height,
            radius,
            (byte)1,
            ColorUtil.applyAlphaMask(clickGui.headerColor.getColorInt((byte)0), 80)
         );
      }

      if (!window.isFullScreen() && clickGui.outline.getValue()) {
         RoundRectShader.getInstance().drawRoundedOutline2(0.5F, 0.5F, (float)width - 1.0F, (float)height - 1.0F, radius, 1.0F, outlineBorderColor(clickGui));
      }

      FontManager.rubikGuiBold.drawString(title, 22, (HEADER_HEIGHT - (int)FontManager.rubikGuiBold.getFontHeight()) / 2 + 1, TEXT);
      RoundRectShader.getInstance().drawRoundedRect2(0.0F, (float)HEADER_HEIGHT, (float)width, 1.0F, 0.0F, LINE);
      clickGuiControls(window, width, localMouseX, localMouseY);
      body.render(localMouseX, localMouseY);
      GlStateManager.popMatrix();
   }

   private static void clickGuiControls(ClickGuiWindow window, int width, int mouseX, int mouseY) {
      RoundRectShader shader = RoundRectShader.getInstance();
      int closeCx = width - 26;
      int maxCx = width - 58;
      int minCx = width - 90;
      int controlCy = 26;
      int[] centers = new int[]{minCx, maxCx, closeCx};
      int windowKey = System.identityHashCode(window);

      for (int i = 0; i < 3; i++) {
         int cx = centers[i];
         boolean hovered = inside(cx - 15, 11, cx + 15, 41, mouseX, mouseY);
         float hover = animate(windowKey + "#ctrl#" + i, hovered ? 1.0F : 0.0F, 20.0F);
         if (hover > 0.01F) {
            shader.drawRoundedRect2((float)(cx - 15), 11.0F, 30.0F, 30.0F, 6.0F, withAlpha(i == 2 ? RED : 0xFFFFFF, (i == 2 ? 0.30F : 0.11F) * hover));
         }

         int color = mixColor(TEXT_DIM, 0xFFFFFFFF, hover);
         if (i == 0) {
            RenderUtil.drawLine2(cx - 6, controlCy, cx + 6, controlCy, 1.5F, color);
         } else if (i == 1) {
            shader.drawRoundedOutline2((float)(cx - 5), (float)(controlCy - 5), 10.0F, 10.0F, 1.5F, 1.2F, color);
         } else {
            RenderUtil.drawLine2(cx - 5, controlCy - 5, cx + 5, controlCy + 5, 1.5F, color);
            RenderUtil.drawLine2(cx + 5, controlCy - 5, cx - 5, controlCy + 5, 1.5F, color);
         }
      }
   }

   public interface BodyRenderer {
      void render(int mouseX, int mouseY);
   }
}
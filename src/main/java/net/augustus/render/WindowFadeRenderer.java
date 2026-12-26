package net.augustus.render;

import java.util.IdentityHashMap;
import java.util.Map;
import net.augustus.utils.interfaces.MC;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.shader.Framebuffer;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;

public final class WindowFadeRenderer implements MC {
   private static final int GL_SRC_ALPHA = 770;
   private static final int GL_ONE = 1;
   private static final int GL_ONE_MINUS_SRC_ALPHA = 771;
   private static final int GL_CONSTANT_ALPHA = 0x8003;
   private static final int GL_ONE_MINUS_CONSTANT_ALPHA = 0x8004;
   private static final int GL_BLEND_DST_RGB = 0x80C8;
   private static final int GL_BLEND_SRC_RGB = 0x80C9;
   private static final int GL_BLEND_DST_ALPHA = 0x80CA;
   private static final int GL_BLEND_SRC_ALPHA = 0x80CB;
   private static Framebuffer buffer;
   private static final Map<Object, Snapshot> snapshots = new IdentityHashMap<>();
   private static boolean capturingSnapshot;

   private static final class Snapshot {
      Framebuffer framebuffer;
      int width;
      int height;
      int captureX;
      int captureY;
      float captureFade = 1.0F;
      boolean valid;
   }

   private WindowFadeRenderer() {
   }

   public static boolean canUseSnapshots() {
      return mc != null && mc.getFramebuffer() != null && OpenGlHelper.isFramebufferEnabled();
   }

   public static boolean isCapturingSnapshot() {
      return capturingSnapshot;
   }

   public static boolean hasSnapshot(Object key) {
      Snapshot snapshot = snapshots.get(key);
      return snapshot != null && snapshot.valid && snapshot.framebuffer != null;
   }

   public static void clearSnapshot(Object key) {
      Snapshot snapshot = snapshots.get(key);
      if (snapshot != null) {
         snapshot.valid = false;
      }
   }

   public static void clearAllSnapshots() {
      for (Snapshot snapshot : snapshots.values()) {
         snapshot.valid = false;
      }
   }

   /**
    * Captures the foreground of a closing window once, into a transparent full-screen buffer.
    * While the close animation runs the cached texture is reused and only faded/translated, so
    * the number of expanded settings rows no longer affects the closing frame rate.
    */
   public static void captureSnapshot(Object key, float captureFade, int captureX, int captureY, Runnable drawer) {
      if (!canUseSnapshots() || drawer == null) {
         return;
      }

      Framebuffer main = mc.getFramebuffer();
      int screenWidth = main.framebufferWidth;
      int screenHeight = main.framebufferHeight;
      if (screenWidth <= 0 || screenHeight <= 0) {
         return;
      }

      Snapshot snapshot = snapshots.get(key);
      if (snapshot == null) {
         snapshot = new Snapshot();
         snapshots.put(key, snapshot);
      }

      snapshot.valid = false;
      if (snapshot.framebuffer == null || snapshot.framebuffer.needsResize(screenWidth, screenHeight)) {
         if (snapshot.framebuffer != null) {
            snapshot.framebuffer.deleteFramebuffer();
         }

         snapshot.framebuffer = new Framebuffer(screenWidth, screenHeight, false);
         snapshot.width = screenWidth;
         snapshot.height = screenHeight;
      }

      boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
      boolean alphaTest = GL11.glIsEnabled(GL11.GL_ALPHA_TEST);
      boolean depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
      boolean scissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
      int srcRgb = GL11.glGetInteger(GL_BLEND_SRC_RGB);
      int dstRgb = GL11.glGetInteger(GL_BLEND_DST_RGB);
      int srcAlpha = GL11.glGetInteger(GL_BLEND_SRC_ALPHA);
      int dstAlpha = GL11.glGetInteger(GL_BLEND_DST_ALPHA);
      Framebuffer framebuffer = snapshot.framebuffer;
      framebuffer.bindFramebuffer(false);
      try {
         GlStateManager.viewport(0, 0, screenWidth, screenHeight);
         setScissor(false);
         setDepth(false);
         setAlphaTest(false);
         setBlend(false);
         GL11.glColorMask(true, true, true, true);
         GlStateManager.clearColor(0.0F, 0.0F, 0.0F, 0.0F);
         GlStateManager.clear(GL11.GL_COLOR_BUFFER_BIT);
         setBlend(true);
         setBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA, GL_ONE, GL_ONE_MINUS_SRC_ALPHA);
         capturingSnapshot = true;
         drawer.run();
         snapshot.valid = true;
         snapshot.captureX = captureX;
         snapshot.captureY = captureY;
         snapshot.captureFade = captureFade > 0.001F ? captureFade : 1.0F;
      } finally {
         capturingSnapshot = false;
         main.bindFramebuffer(false);
         GlStateManager.viewport(0, 0, screenWidth, screenHeight);
         restoreState(blend, alphaTest, depth, scissor, srcRgb, dstRgb, srcAlpha, dstAlpha);
      }
   }

   public static void renderSnapshot(Object key, float fadeAlpha, int currentX, int currentY, int width, int height) {
      Snapshot snapshot = snapshots.get(key);
      if (snapshot == null || !snapshot.valid || snapshot.framebuffer == null || fadeAlpha <= 0.0F) {
         return;
      }

      float alpha = Math.max(0.0F, Math.min(1.0F, fadeAlpha / snapshot.captureFade));
      if (alpha <= 0.001F) {
         return;
      }

      int offsetX = currentX - snapshot.captureX;
      int offsetY = currentY - snapshot.captureY;
      Framebuffer main = mc.getFramebuffer();
      boolean canBufferFade = alpha < 0.999F
         && OpenGlHelper.isFramebufferEnabled()
         && FramebufferStack.getCurrentFramebuffer() == main.framebufferObject;
      if (!canBufferFade) {
         drawSnapshotTexture(snapshot, offsetX, offsetY, alpha);
         return;
      }

      render(alpha, currentX, currentY, width, height, () -> drawSnapshotTexture(snapshot, offsetX, offsetY, 1.0F));
   }

   private static void drawSnapshotTexture(Snapshot snapshot, int offsetX, int offsetY, float directAlpha) {
      Framebuffer source = snapshot.framebuffer;
      boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
      boolean alphaTest = GL11.glIsEnabled(GL11.GL_ALPHA_TEST);
      boolean depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
      boolean scissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
      int srcRgb = GL11.glGetInteger(GL_BLEND_SRC_RGB);
      int dstRgb = GL11.glGetInteger(GL_BLEND_DST_RGB);
      int srcAlpha = GL11.glGetInteger(GL_BLEND_SRC_ALPHA);
      int dstAlpha = GL11.glGetInteger(GL_BLEND_DST_ALPHA);
      try {
         setScissor(false);
         setDepth(false);
         setAlphaTest(false);
         setBlend(true);
         if (directAlpha >= 0.999F) {
            setBlendFunc(GL_ONE, GL_ONE_MINUS_SRC_ALPHA, GL_ONE, GL_ONE_MINUS_SRC_ALPHA);
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
         } else {
            // Fallback when a temporary framebuffer is unavailable. Source alpha is scaled by
            // the vertex colour, which keeps bright text from flashing while the window fades.
            setBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA, GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
            GlStateManager.color(1.0F, 1.0F, 1.0F, directAlpha);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, directAlpha);
         }

         OpenGlHelper.glUseProgram(0);
         GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
         GlStateManager.enableTexture2D();
         GL11.glEnable(GL11.GL_TEXTURE_2D);
         GlStateManager.bindTexture(source.framebufferTexture);
         GL11.glBindTexture(GL11.GL_TEXTURE_2D, source.framebufferTexture);
         float textureWidth = (float)source.framebufferTextureWidth;
         float textureHeight = (float)source.framebufferTextureHeight;
         float u0 = 0.0F;
         float u1 = (float)snapshot.width / textureWidth;
         float vTop = (float)source.framebufferHeight / textureHeight;
         float vBottom = (float)(source.framebufferHeight - snapshot.height) / textureHeight;
         float left = (float)offsetX;
         float top = (float)offsetY;
         float right = left + (float)snapshot.width;
         float bottom = top + (float)snapshot.height;
         float scale = (float)new ScaledResolution(mc).getScaleFactor();
         GlStateManager.pushMatrix();
         GlStateManager.scale(1.0F / scale, 1.0F / scale, 1.0F);
         Tessellator tessellator = Tessellator.getInstance();
         WorldRenderer worldRenderer = tessellator.getWorldRenderer();
         worldRenderer.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
         worldRenderer.pos((double)left, (double)bottom, 0.0).tex((double)u0, (double)vBottom).endVertex();
         worldRenderer.pos((double)right, (double)bottom, 0.0).tex((double)u1, (double)vBottom).endVertex();
         worldRenderer.pos((double)right, (double)top, 0.0).tex((double)u1, (double)vTop).endVertex();
         worldRenderer.pos((double)left, (double)top, 0.0).tex((double)u0, (double)vTop).endVertex();
         tessellator.draw();
         GlStateManager.popMatrix();
         GlStateManager.bindTexture(0);
         GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
      } finally {
         GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
         GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
         restoreState(blend, alphaTest, depth, scissor, srcRgb, dstRgb, srcAlpha, dstAlpha);
      }
   }

   private static void setScissor(boolean enabled) {
      if (enabled) {
         GL11.glEnable(GL11.GL_SCISSOR_TEST);
      } else {
         GL11.glDisable(GL11.GL_SCISSOR_TEST);
      }
   }

   public static void render(float alpha, int x, int y, int width, int height, Runnable drawer) {
      Framebuffer main = mc.getFramebuffer();
      if (alpha >= 1.0F || !OpenGlHelper.isFramebufferEnabled() || FramebufferStack.getCurrentFramebuffer() != main.framebufferObject) {
         drawer.run();
         return;
      }

      boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
      boolean alphaTest = GL11.glIsEnabled(GL11.GL_ALPHA_TEST);
      boolean depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
      boolean scissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
      int srcRgb = GL11.glGetInteger(GL_BLEND_SRC_RGB);
      int dstRgb = GL11.glGetInteger(GL_BLEND_DST_RGB);
      int srcAlpha = GL11.glGetInteger(GL_BLEND_SRC_ALPHA);
      int dstAlpha = GL11.glGetInteger(GL_BLEND_DST_ALPHA);
      int screenWidth = main.framebufferWidth;
      int screenHeight = main.framebufferHeight;
      if (buffer == null || buffer.needsResize(screenWidth, screenHeight)) {
         if (buffer != null) {
            buffer.deleteFramebuffer();
         }

         buffer = new Framebuffer(screenWidth, screenHeight, true);
         main.bindFramebuffer(true);
      }

      buffer.bindFramebuffer(false);
      try {
         setBlend(false);
         drawTexture(main, 0, 0, screenWidth, screenHeight);
         GlStateManager.clear(GL11.GL_DEPTH_BUFFER_BIT);
         restoreState(blend, alphaTest, depth, scissor, srcRgb, dstRgb, srcAlpha, dstAlpha);
         drawer.run();
      } finally {
         main.bindFramebuffer(false);
      }

      int left = Math.max(0, x);
      int top = Math.max(0, y);
      int right = Math.min(screenWidth, x + width);
      int bottom = Math.min(screenHeight, y + height);
      if (right > left && bottom > top) {
         setBlend(true);
         GL14.glBlendColor(0.0F, 0.0F, 0.0F, Math.max(0.0F, alpha));
         setBlendFunc(GL_CONSTANT_ALPHA, GL_ONE_MINUS_CONSTANT_ALPHA, GL_CONSTANT_ALPHA, GL_ONE_MINUS_CONSTANT_ALPHA);
         drawTexture(buffer, left, top, right, bottom);
         GL14.glBlendColor(0.0F, 0.0F, 0.0F, 0.0F);
      }

      restoreState(blend, alphaTest, depth, scissor, srcRgb, dstRgb, srcAlpha, dstAlpha);
   }

   private static void drawTexture(Framebuffer source, int left, int top, int right, int bottom) {
      setAlphaTest(false);
      setDepth(false);
      GL11.glDisable(GL11.GL_SCISSOR_TEST);
      OpenGlHelper.glUseProgram(0);
      GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
      GlStateManager.enableTexture2D();
      GL11.glEnable(GL11.GL_TEXTURE_2D);
      GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
      GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
      GlStateManager.bindTexture(source.framebufferTexture);
      GL11.glBindTexture(GL11.GL_TEXTURE_2D, source.framebufferTexture);
      float textureWidth = (float)source.framebufferTextureWidth;
      float textureHeight = (float)source.framebufferTextureHeight;
      float height = (float)source.framebufferHeight;
      double u0 = (double)((float)left / textureWidth);
      double u1 = (double)((float)right / textureWidth);
      double vTop = (double)((height - (float)top) / textureHeight);
      double vBottom = (double)((height - (float)bottom) / textureHeight);
      float scale = (float)new ScaledResolution(mc).getScaleFactor();
      GlStateManager.pushMatrix();
      GlStateManager.scale(1.0F / scale, 1.0F / scale, 1.0F);
      Tessellator tessellator = Tessellator.getInstance();
      WorldRenderer worldRenderer = tessellator.getWorldRenderer();
      worldRenderer.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
      worldRenderer.pos((double)left, (double)bottom, 0.0).tex(u0, vBottom).endVertex();
      worldRenderer.pos((double)right, (double)bottom, 0.0).tex(u1, vBottom).endVertex();
      worldRenderer.pos((double)right, (double)top, 0.0).tex(u1, vTop).endVertex();
      worldRenderer.pos((double)left, (double)top, 0.0).tex(u0, vTop).endVertex();
      tessellator.draw();
      GlStateManager.popMatrix();
      GlStateManager.bindTexture(0);
      GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
   }

   private static void restoreState(boolean blend, boolean alphaTest, boolean depth, boolean scissor, int srcRgb, int dstRgb, int srcAlpha, int dstAlpha) {
      setBlend(blend);
      setAlphaTest(alphaTest);
      setDepth(depth);
      if (scissor) {
         GL11.glEnable(GL11.GL_SCISSOR_TEST);
      } else {
         GL11.glDisable(GL11.GL_SCISSOR_TEST);
      }

      setBlendFunc(srcRgb, dstRgb, srcAlpha, dstAlpha);
      GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
   }

   private static void setBlend(boolean enabled) {
      if (enabled) {
         GlStateManager.enableBlend();
         GL11.glEnable(GL11.GL_BLEND);
      } else {
         GlStateManager.disableBlend();
         GL11.glDisable(GL11.GL_BLEND);
      }
   }

   private static void setAlphaTest(boolean enabled) {
      if (enabled) {
         GlStateManager.enableAlpha();
         GL11.glEnable(GL11.GL_ALPHA_TEST);
      } else {
         GlStateManager.disableAlpha();
         GL11.glDisable(GL11.GL_ALPHA_TEST);
      }
   }

   private static void setDepth(boolean enabled) {
      if (enabled) {
         GlStateManager.enableDepth();
         GL11.glEnable(GL11.GL_DEPTH_TEST);
      } else {
         GlStateManager.disableDepth();
         GL11.glDisable(GL11.GL_DEPTH_TEST);
      }
   }

   private static void setBlendFunc(int srcRgb, int dstRgb, int srcAlpha, int dstAlpha) {
      GlStateManager.tryBlendFuncSeparate(srcRgb, dstRgb, srcAlpha, dstAlpha);
      OpenGlHelper.glBlendFunc(srcRgb, dstRgb, srcAlpha, dstAlpha);
   }
}

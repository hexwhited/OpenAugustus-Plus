package net.augustus.utils.shader;

import java.nio.FloatBuffer;
import net.augustus.ClientManagers;
import net.augustus.modules.render.LiquidGlassModule;
import net.augustus.utils.interfaces.MC;
import net.augustus.utils.render.BlurShadowManager;
import net.augustus.utils.render.RenderSystemAssetLoader;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL30;

public final class LiquidGlass implements MC {

    private static final float EDGE_PAD = 2.0F;
    private static final float RIM_LINE = 1.2F;
    private static final float CAPTURE_SLACK = 4.0F;
    private static final FloatBuffer MODEL_VIEW = BufferUtils.createFloatBuffer(16);
    private static final FloatBuffer PROJECTION = BufferUtils.createFloatBuffer(16);

    private static ShaderProgram shader;
    private static boolean shaderFailed;
    private static int backdropTexture;

    private LiquidGlass() {
    }

    public static boolean isSupported() {
        return ClientManagers.moduleManager.liquidGlass.isToggled() && GL.getCapabilities().OpenGL30 && shader() != null;
    }

    public static boolean draw(float x, float y, float width, float height, float radius, Style style) {
        return draw(x, y, width, height, radius, style, 1.0F);
    }

    public static boolean draw(float x, float y, float width, float height, float radius, Style style, float opacity) {
        if (width <= 0.0F || height <= 0.0F || opacity <= 0.0F || !GL.getCapabilities().OpenGL30) {
            return false;
        }
        LiquidGlassModule settings = ClientManagers.moduleManager.liquidGlass;
        if (!settings.isToggled()) {
            return false;
        }
        ShaderProgram program = shader();
        if (program == null) {
            return false;
        }

        GL11.glGetFloatv(GL11.GL_MODELVIEW_MATRIX, MODEL_VIEW);
        GL11.glGetFloatv(GL11.GL_PROJECTION_MATRIX, PROJECTION);
        int targetWidth = mc.displayWidth;
        int targetHeight = mc.displayHeight;
        float[] first = toWindow(x, y, targetWidth, targetHeight);
        float[] second = toWindow(x + width, y + height, targetWidth, targetHeight);
        float left = Math.min(first[0], second[0]);
        float top = Math.min(first[1], second[1]);
        float pixelWidth = Math.abs(second[0] - first[0]);
        float pixelHeight = Math.abs(second[1] - first[1]);
        if (!(pixelWidth >= 1.0F) || !(pixelHeight >= 1.0F)) {
            return false;
        }

        float scaleX = pixelWidth / width;
        float scaleY = pixelHeight / height;
        float scale = (float) Math.sqrt(scaleX * scaleY);
        float lengths = scale * style.lengthScale;
        float halfExtent = Math.min(pixelWidth, pixelHeight) / 2.0F;
        float radiusPixels = Math.min(Math.max(radius, 0.0F) * scale, halfExtent);
        float baseBezel = Math.max(0.001F, style.bezelDepth * lengths * (float) settings.edgeWidth.getValue());
        float bezel = Math.max(1.0F, Math.min(Math.max(baseBezel, halfExtent * (float) settings.edgeShare.getValue()), halfExtent));
        float bend = style.bend * lengths * Math.min(Math.max(1.0F, bezel / baseBezel), (float) settings.maxGrowth.getValue()) * (float) settings.distortion.getValue();
        float dispersion = style.dispersion * (float) settings.dispersion.getValue();
        float shadowAlpha = Math.min(1.0F, style.shadowAlpha * (float) settings.shadowAlpha.getValue());
        float blur = Math.max(0.0F, style.blur * lengths * (float) settings.blur.getValue());
        float zoom = Math.max(0.05F, style.zoom * (float) settings.zoom.getValue());
        float shadowBlur = Math.max(0.0F, style.shadowBlur * lengths * (float) settings.shadowSize.getValue());
        float shadowOffset = style.shadowOffsetY * lengths;
        boolean shadowed = shadowAlpha > 0.0F;
        float pad = EDGE_PAD + (shadowed ? shadowBlur + Math.abs(shadowOffset) : 0.0F);

        float reach = Math.abs(bend) * (1.0F + Math.abs(dispersion)) + blur * 1.25F + CAPTURE_SLACK
            + Math.max(0.0F, 1.0F / zoom - 1.0F) * Math.max(pixelWidth, pixelHeight) / 2.0F;
        int captureLeft = Math.max(0, (int) Math.floor(left - reach));
        int captureTop = Math.max(0, (int) Math.floor(top - reach));
        int captureRight = Math.min(targetWidth, (int) Math.ceil(left + pixelWidth + reach));
        int captureBottom = Math.min(targetHeight, (int) Math.ceil(top + pixelHeight + reach));
        int captureWidth = captureRight - captureLeft;
        int captureHeight = captureBottom - captureTop;
        if (captureWidth < 2 || captureHeight < 2) {
            return false;
        }

        boolean blendEnabled = GlStateManager.isBlendEnabled();
        boolean alphaEnabled = GlStateManager.isAlphaEnabled();
        boolean textureEnabled = GlStateManager.isTexture2DEnabled();
        GlStateManager.enableTexture2D();
        captureBackdrop(captureLeft, targetHeight - captureBottom, captureWidth, captureHeight);

        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);
        GlStateManager.disableAlpha();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);

        int tint = style.tint;
        program.bind();
        program.setUniform2f("size", pixelWidth + pad * 2.0F, pixelHeight + pad * 2.0F);
        program.setUniform1f("pad", pad);
        program.setUniform1f("radius", radiusPixels);
        program.setUniform1f("opacity", Math.min(opacity, 1.0F));
        program.setUniform1i("backdrop", 0);
        program.setUniform2f("backdropOrigin", left - pad - captureLeft, top - pad - captureTop);
        program.setUniform2f("backdropSize", captureWidth, captureHeight);
        program.setUniform4f("lens", bezel, bend, zoom, dispersion);
        program.setUniform4f("look", blur, style.saturation * (float) settings.saturation.getValue(), style.shine * (float) settings.shine.getValue(), Math.min(1.0F, style.border * (float) settings.border.getValue()));
        program.setUniform4f("tint", (tint >> 16 & 0xFF) / 255.0F, (tint >> 8 & 0xFF) / 255.0F, (tint & 0xFF) / 255.0F, (tint >>> 24) / 255.0F);
        program.setUniform4f("shadow", shadowed ? shadowAlpha : 0.0F, shadowBlur, shadowOffset, Math.max(1.0F, RIM_LINE * lengths));

        float padX = pad / scaleX;
        float padY = pad / scaleY;
        Tessellator tessellator = Tessellator.getInstance();
        WorldRenderer buffer = tessellator.getWorldRenderer();
        buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
        buffer.pos(x - padX, y + height + padY, 0.0).tex(0.0, 1.0).endVertex();
        buffer.pos(x + width + padX, y + height + padY, 0.0).tex(1.0, 1.0).endVertex();
        buffer.pos(x + width + padX, y - padY, 0.0).tex(1.0, 0.0).endVertex();
        buffer.pos(x - padX, y - padY, 0.0).tex(0.0, 0.0).endVertex();
        tessellator.draw();
        program.unbind();

        if (!textureEnabled) {
            GlStateManager.disableTexture2D();
        }
        if (alphaEnabled) {
            GlStateManager.enableAlpha();
        }
        if (!blendEnabled) {
            GlStateManager.disableBlend();
        }
        return true;
    }

    private static void captureBackdrop(int left, int bottom, int width, int height) {
        boolean created = backdropTexture == 0;
        if (created) {
            backdropTexture = GL11.glGenTextures();
        }
        GlStateManager.bindTexture(backdropTexture);
        if (created) {
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR_MIPMAP_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        }

        int drawTarget = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int readTarget = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int scene = BlurShadowManager.isHudCompositionActive() ? mc.getWorldFramebuffer().framebufferObject : drawTarget;
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, scene);
        GL11.glCopyTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGB8, left, bottom, width, height, 0);
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, readTarget);
        GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
    }

    private static float[] toWindow(float x, float y, int targetWidth, int targetHeight) {
        float eyeX = MODEL_VIEW.get(0) * x + MODEL_VIEW.get(4) * y + MODEL_VIEW.get(12);
        float eyeY = MODEL_VIEW.get(1) * x + MODEL_VIEW.get(5) * y + MODEL_VIEW.get(13);
        float eyeZ = MODEL_VIEW.get(2) * x + MODEL_VIEW.get(6) * y + MODEL_VIEW.get(14);
        float eyeW = MODEL_VIEW.get(3) * x + MODEL_VIEW.get(7) * y + MODEL_VIEW.get(15);
        float clipX = PROJECTION.get(0) * eyeX + PROJECTION.get(4) * eyeY + PROJECTION.get(8) * eyeZ + PROJECTION.get(12) * eyeW;
        float clipY = PROJECTION.get(1) * eyeX + PROJECTION.get(5) * eyeY + PROJECTION.get(9) * eyeZ + PROJECTION.get(13) * eyeW;
        float clipW = PROJECTION.get(3) * eyeX + PROJECTION.get(7) * eyeY + PROJECTION.get(11) * eyeZ + PROJECTION.get(15) * eyeW;
        return new float[]{
            (clipX / clipW * 0.5F + 0.5F) * targetWidth,
            (0.5F - clipY / clipW * 0.5F) * targetHeight
        };
    }

    private static ShaderProgram shader() {
        if (shader == null && !shaderFailed) {
            try {
                shader = new ShaderProgram(
                    RenderSystemAssetLoader.loadAssetString("roundrect.vert"), RenderSystemAssetLoader.loadAssetString("liquid_glass.frag")
                );
            } catch (Throwable e) {
                shaderFailed = true;
                e.printStackTrace();
            }
        }
        return shader;
    }

    public static final class Style {

        private float bezelDepth = 22.0F;
        private float bend = 26.0F;
        private float zoom = 1.0F;
        private float dispersion = 0.2F;
        private float blur = 0.0F;
        private float saturation = 1.15F;
        private float shine = 0.7F;
        private float border = 0.16F;
        private int tint = 0x0FFFFFFF;
        private float shadowAlpha = 0.3F;
        private float shadowBlur = 14.0F;
        private float shadowOffsetY = 0.0F;
        private float lengthScale = 1.0F;

        public static Style clear() {
            return new Style();
        }

        public static Style liquid() {
            return new Style().blur(3.0F).tint(0x9E1C1C1E);
        }

        public static Style frosted() {
            return new Style().blur(9.0F).bend(14.0F).dispersion(0.0F).saturation(1.5F).shine(0.3F).tint(0x38FFFFFF);
        }

        public static Style hybrid() {
            return frosted().shine(1.0F).border(0.3F);
        }

        public Style bezelDepth(float bezelDepth) {
            this.bezelDepth = bezelDepth;
            return this;
        }

        public Style bend(float bend) {
            this.bend = bend;
            return this;
        }

        public Style zoom(float zoom) {
            this.zoom = zoom;
            return this;
        }

        public Style dispersion(float dispersion) {
            this.dispersion = dispersion;
            return this;
        }

        public Style blur(float blur) {
            this.blur = blur;
            return this;
        }

        public Style saturation(float saturation) {
            this.saturation = saturation;
            return this;
        }

        public Style shine(float shine) {
            this.shine = shine;
            return this;
        }

        public Style border(float border) {
            this.border = border;
            return this;
        }

        public Style tint(int argb) {
            this.tint = argb;
            return this;
        }

        public Style shadow(float alpha, float blur, float offsetY) {
            this.shadowAlpha = alpha;
            this.shadowBlur = blur;
            this.shadowOffsetY = offsetY;
            return this;
        }

        public Style noShadow() {
            this.shadowAlpha = 0.0F;
            return this;
        }

        public Style lengthScale(float lengthScale) {
            this.lengthScale = lengthScale;
            return this;
        }
    }
}

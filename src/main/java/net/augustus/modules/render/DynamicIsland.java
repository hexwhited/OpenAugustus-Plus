package net.augustus.modules.render;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.RejectedExecutionException;
import net.augustus.events.listeners.RenderListener;
import net.augustus.font.DynamicFontUtil;
import net.augustus.font.FontManager;
import net.augustus.modules.Categorys;
import net.augustus.modules.Module;
import net.augustus.render.RenderUtil;
import net.augustus.settings.MultiOptionSetting;
import net.augustus.settings.BlurShadowSettings;
import net.augustus.settings.BooleanValue;
import net.augustus.settings.ColorSetting;
import net.augustus.settings.DoubleValue;
import net.augustus.settings.StringValue;
import net.augustus.settings.options.DynamicIslandHideOption;
import net.augustus.utils.render.BlurShadowManager;
import net.augustus.utils.render.ColorUtil;
import net.augustus.utils.render.RenderSystemAssetLoader;
import net.augustus.utils.render.ShaderRenderPass;
import net.augustus.utils.shader.LiquidGlass;
import net.augustus.utils.shader.RoundRectShader;
import net.augustus.utils.shader.ShaderProgram;
import net.minecraft.client.gui.GuiChat;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL30;
import smtc.MediaController;
import smtc.TrackInfo;

public class DynamicIsland extends Module implements RenderListener {

    private static final long NO_SESSION_VERSION = -253L;

    private static final int TEXT_PRIMARY = 0xFFFFFF;
    private static final int TEXT_SECONDARY = 0x9A9AA0;
    private static final int PLACEHOLDER_COLOR = 0x2C2C2E;

    private static final float IDLE_W = 58.0F;
    private static final float IDLE_H = 15.0F;
    private static final float COLLAPSED_H = 18.0F;
    private static final float COLLAPSED_ART = 12.0F;
    private static final float COLLAPSED_PAD = 4.0F;
    private static final float COLLAPSED_TEXT_X = COLLAPSED_PAD + COLLAPSED_ART + 5.0F;
    private static final float COLLAPSED_TITLE_MAX = 96.0F;
    private static final float EXPANDED_W = 176.0F;
    private static final float EXPANDED_H = 66.0F;
    private static final float EXPANDED_ART = 32.0F;
    private static final float EXPANDED_PAD = 9.0F;
    private static final float EXPANDED_RADIUS = 20.0F;
    private static final float CONTROLS_Y = 53.0F;
    private static final float BUTTON_SPACING = 36.0F;
    private static final float BUTTON_RADIUS = 10.0F;

    private static final int STYLE_COLLAPSED = 0;
    private static final int STYLE_TITLE = 1;
    private static final int STYLE_ARTIST = 2;
    private static final float[] FONT_SIZES = {16.0F, 20.0F, 17.0F};
    private static final float VANILLA_FONT_SIZE = 16.0F;
    private static final float VANILLA_FONT_H = 8.0F;
    private static final float LINE_GAP = 3.0F;
    private static final String ELLIPSIS = "...";

    private static final int EQ_BARS = 4;
    private static final float EQ_BAR_W = 1.6F;
    private static final float EQ_GAP = 1.5F;
    private static final float EQ_W = EQ_BARS * EQ_BAR_W + (EQ_BARS - 1) * EQ_GAP;
    private static final float EQ_H = 9.0F;
    private static final double[] EQ_SPEEDS = {5.1, 7.3, 4.2, 6.4};
    private static final float EQ_EXPANDED_SCALE = 1.4F;
    private static final float GLASS_LENGTHS = 0.55F;

    private static final float MARQUEE_HOLD = 2.0F;
    private static final float MARQUEE_SPEED = 22.0F;
    private static final float MARQUEE_GAP = 24.0F;

    private static final float SPRING_STIFFNESS = 230.0F;
    private static final float SPRING_DAMPING = 20.0F;

    private static final float TRACK_ANIM_SECONDS = 0.45F;
    private static final float TRACK_SLIDE = 7.0F;
    private static final float ARTWORK_ANIM_SECONDS = 0.4F;
    private static final long ARTWORK_GRACE_NANOS = 600_000_000L;
    private static final long SKIP_DIRECTION_NANOS = 3_000_000_000L;

    private static final float SHAPE_PAD = 2.0F;
    private static final float TRIANGLE_FRINGE = 1.0F;
    private static final float SHADOW_MASK_INSET = 1.5F;
    private static final int ARTWORK_TEXTURE_SIZE = 256;

    private final MediaController controller = MediaController.getInstance();

    private final DoubleValue posY;
    private final DoubleValue scale;
    private final StringValue font;
    private final ColorSetting islandColor;
    private final ColorSetting equalizerColor;
    private final BooleanValue liquidGlass;
    private final StringValue glassSurface;
    private final BlurShadowSettings effects;
    private final MultiOptionSetting hideWhen;

    private final Map<String, DynamicFontUtil[]> fontCache = new HashMap<>();
    private String fontName;
    private DynamicFontUtil[] fonts;
    private final String[] fitKeys = {"", ""};
    private final String[] fitValues = {"", ""};

    private ShaderProgram shapeShader;
    private boolean shapeShaderFailed;

    private BufferedImage artworkSource;
    private long artworkFingerprint;
    private long artworkMissingNanos;
    private DynamicTexture artworkTexture;
    private DynamicTexture previousArtwork;
    private float artworkAnim = 1.0F;
    private int accentTarget = TEXT_PRIMARY;
    private float accentRed = 1.0F;
    private float accentGreen = 1.0F;
    private float accentBlue = 1.0F;

    private boolean expanded;
    private boolean hasMedia;
    private boolean playing;
    private String title = "";
    private String artist = "";

    private String outgoingTitle = "";
    private String outgoingArtist = "";
    private long outgoingMarqueeNanos;
    private float trackAnim = 1.0F;
    private int trackDirection = 1;
    private int skipDirection;
    private long skipNanos;

    private float progress;
    private float velocity;
    private float presence;
    private float visibility;
    private float hover;
    private float eqActivity;
    private float playAnim;
    private final float[] controlHover = new float[3];
    private final float[] controlPress = new float[3];
    private float collapsedWidth = IDLE_W;
    private long lastFrameNanos;
    private long marqueeStartNanos;

    private float boundsX;
    private float boundsY;
    private float boundsW;
    private float boundsH;
    private float controlsX;
    private float controlsY;
    private float controlsUnit;

    private float frameUnit;
    private float frameWidth;
    private float frameRestHeight;
    private float frameEased;
    private float frameRadius;
    private long frameNanos;
    private int frameBodyColor;
    private boolean frameGlass;

    public DynamicIsland() {
        super("DynamicIsland", "DynamicIsland", new Color(157, 153, 106), Categorys.RENDER);
        this.posY = new DoubleValue(this, "PosY", 4.0, 0.0, 200.0, 1);
        this.scale = new DoubleValue(this, "Scale", 1.0, 0.5, 3.0, 2);
        this.font = new StringValue(this, "Font", "Rubik", FontManager.getFontOptions());
        this.islandColor = new ColorSetting(this, "Color", new Color(0, 0, 0, 190));
        this.equalizerColor = new ColorSetting(this, "EqualizerColor", new Color(255, 255, 255, 255));
        this.liquidGlass = new BooleanValue(this, "LiquidGlass", true);
        this.glassSurface = (StringValue) new StringValue(this, "GlassSurface", "Liquid", new String[]{"Liquid", "Clear", "Frosted", "Hybrid"}).withVisibility(() -> this.liquidGlass.getValue());
        this.effects = new BlurShadowSettings(this).withCustomShadowColor(Color.BLACK);
        this.hideWhen = new MultiOptionSetting(this, "HideWhen", DynamicIslandHideOption.values());
    }

    private boolean isHideOptionSelected(DynamicIslandHideOption option) {
        for (DynamicIslandHideOption candidate : (DynamicIslandHideOption[]) this.hideWhen.getOptions()) {
            if (candidate == option) {
                return candidate.isSelected();
            }
        }

        return false;
    }

    @Override
    public void onEnable() {
        FontManager.reloadCustomFonts();
        this.font.setOptions(FontManager.getFontOptions());
        lastFrameNanos = 0L;
    }

    @Override
    public void onDisable() {
        expanded = false;
        progress = 0.0F;
        velocity = 0.0F;
        hover = 0.0F;
        visibility = 0.0F;
        trackAnim = 1.0F;
        boundsW = 0.0F;
    }

    @Override
    public void updateEventSubscriptions() {
        this.toggleEventSubscription((byte) 32, 1000000);
    }

    public boolean handleClick(int mouseButton) {
        if (!isToggled() || mouseButton != 0 || boundsW <= 0.0F) {
            return false;
        }

        float mouseX = Mouse.getX();
        float mouseY = mc.displayHeight - Mouse.getY() - 1;

        if (!contains(mouseX, mouseY)) {
            expanded = false;
            return false;
        }
        if (!hasMedia) {
            return false;
        }
        if (!expanded) {
            expanded = true;
            return true;
        }

        int control = progress > 0.6F ? controlAt(mouseX, mouseY) : -1;
        if (control >= 0) {
            pressControl(control);
        } else {
            expanded = false;
        }
        return true;
    }

    private void pressControl(int control) {
        controlPress[control] = 1.0F;
        if (control == 1) {
            runControl(controller::playPause);
            return;
        }
        skipDirection = control - 1;
        skipNanos = System.nanoTime();
        runControl(control == 0 ? controller::prev : controller::next);
    }

    private void runControl(Runnable action) {
        try {
            controller.getExecutor().execute(action);
        } catch (RejectedExecutionException ignored) {
        }
    }

    @Override
    public void onRender(float partialTicks, ScaledResolution sr) {
        long now = System.nanoTime();
        float dt = lastFrameNanos == 0L ? 0.0F : Math.min((now - lastFrameNanos) / 1.0E9F, 0.05F);
        lastFrameNanos = now;

        TrackInfo track = controller.getCurrentInfo();
        String trackTitle = track.getTitle() == null ? "" : track.getTitle().trim();
        hasMedia = controller.isActive()
            && track.isAvailable()
            && track.getVersion() != NO_SESSION_VERSION
            && !trackTitle.isEmpty();
        boolean interactive = mc.currentScreen instanceof GuiChat;

        if (hasMedia) {
            if (!trackTitle.equals(title)) {
                if (!title.isEmpty()) {
                    beginTrackTransition(now);
                }
                skipDirection = 0;
                title = trackTitle;
                marqueeStartNanos = now;
            }
            artist = track.getArtist() == null ? "" : track.getArtist().trim();
        }
        playing = hasMedia && track.isPlaying();

        if (!hasMedia || !interactive) {
            expanded = false;
        }

        boolean hideIdle = isHideOptionSelected(DynamicIslandHideOption.IDLE);
        boolean hideNotPlaying = isHideOptionSelected(DynamicIslandHideOption.NOT_PLAYING);
        boolean shown = hasMedia ? (playing || !hideNotPlaying) : !hideIdle;
        stepSpring(expanded ? 1.0F : 0.0F, dt);
        presence = approach(presence, hasMedia ? 1.0F : 0.0F, dt, 9.0F);
        visibility = approach(visibility, shown ? 1.0F : 0.0F, dt, 10.0F);
        eqActivity = approach(eqActivity, playing ? 1.0F : 0.0F, dt, 8.0F);
        playAnim = approach(playAnim, playing ? 1.0F : 0.0F, dt, 14.0F);
        trackAnim = Math.min(1.0F, trackAnim + dt / TRACK_ANIM_SECONDS);

        if (!shown && visibility < 0.005F) {
            boundsW = 0.0F;
            return;
        }

        float unit = (float) (sr.getScaleFactor() * scale.getValue());
        updateFonts(unit);
        updateArtwork(now, dt);

        float titleWidth = Math.min(textWidth(title, STYLE_COLLAPSED, unit), COLLAPSED_TITLE_MAX);
        float collapsedTarget = COLLAPSED_TEXT_X + titleWidth + 6.0F + EQ_W + COLLAPSED_PAD + 2.0F;
        collapsedWidth = approach(collapsedWidth, collapsedTarget, dt, 12.0F);

        float eased = clamp01(progress);
        float restW = lerp(IDLE_W, collapsedWidth, presence) + hover * 4.0F;
        float restH = lerp(IDLE_H, COLLAPSED_H, presence) + hover;
        float w = Math.max(lerp(restW, EXPANDED_W, progress), IDLE_H);
        float h = Math.max(lerp(restH, EXPANDED_H, progress), IDLE_H * 0.8F);
        float radius = Math.min(lerp(restH / 2.0F, EXPANDED_RADIUS, eased), h / 2.0F);

        boundsW = w * unit;
        boundsH = h * unit;
        boundsX = Math.round((mc.displayWidth - boundsW) / 2.0F);
        float restY = (float) posY.getValue() * unit;
        boundsY = Math.round(restY - (1.0F - visibility) * (restY + boundsH + 4.0F * unit));

        float mouseX = Mouse.getX();
        float mouseY = mc.displayHeight - Mouse.getY() - 1;
        boolean hovered = interactive && hasMedia && !expanded && contains(mouseX, mouseY);
        hover = approach(hover, hovered ? 1.0F : 0.0F, dt, 14.0F);

        int hoveredControl = interactive && eased > 0.6F ? controlAt(mouseX, mouseY) : -1;
        for (int i = 0; i < 3; i++) {
            controlHover[i] = approach(controlHover[i], i == hoveredControl ? 1.0F : 0.0F, dt, 16.0F);
            controlPress[i] = approach(controlPress[i], 0.0F, dt, 9.0F);
        }

        frameUnit = unit;
        frameWidth = w;
        frameRestHeight = restH;
        frameEased = eased;
        frameRadius = radius * unit;
        frameNanos = now;
        frameBodyColor = islandColor.getColorInt(0);
        frameGlass = liquidGlass.getValue() && LiquidGlass.isSupported();

        GlStateManager.pushMatrix();
        float inverse = 1.0F / sr.getScaleFactor();
        GlStateManager.scale(inverse, inverse, 1.0F);
        BlurShadowManager.enableOneShotPass(!frameGlass && effects.isBlurActive(), !frameGlass && effects.isShadowActive());
        BlurShadowManager.submitRenderTask(false, this::renderPass);
        GlStateManager.popMatrix();
        RenderUtil.resetGlColorState();
    }

    public float getTabListBottomRaw() {
        if (!isToggled() || boundsW <= 0.0F || boundsH <= 0.0F) {
            return 0.0F;
        }

        return Math.max(0.0F, boundsY + boundsH);
    }

    public int getVanillaTabListOffset() {
        float bottom = getTabListBottomRaw();
        if (bottom <= 0.0F) {
            return 0;
        }

        ScaledResolution sr = new ScaledResolution(mc);
        return (int) Math.ceil(bottom / sr.getScaleFactor()) + 4;
    }

    public int getScaledTabListOffset(double tabListScale) {
        float bottom = getTabListBottomRaw();
        if (bottom <= 0.0F || tabListScale <= 0.0) {
            return 0;
        }

        return (int) Math.ceil(bottom / tabListScale) + 4;
    }

    private void beginTrackTransition(long now) {
        outgoingTitle = title;
        outgoingArtist = artist;
        outgoingMarqueeNanos = marqueeStartNanos;
        trackAnim = 0.0F;
        trackDirection = skipDirection != 0 && now - skipNanos < SKIP_DIRECTION_NANOS ? skipDirection : 1;
        if (!expanded) {
            velocity += 2.5F;
        }
    }

    private void renderPass(ShaderRenderPass pass) {
        if (frameGlass && pass == ShaderRenderPass.SHADOW) {
            return;
        }
        if (pass != ShaderRenderPass.NONE) {
            int maskColor = effects.resolvePassColor(pass, ColorUtil.resolvePassColor(pass, frameBodyColor));
            float inset = pass == ShaderRenderPass.SHADOW ? Math.min(SHADOW_MASK_INSET, Math.min(boundsW, boundsH) / 4.0F) : 0.0F;
            RenderUtil.drawRoundedRect(
                boundsX + inset, boundsY + inset, boundsX + boundsW - inset, boundsY + boundsH - inset,
                Math.max(0.0F, frameRadius - inset), 1, maskColor
            );
            return;
        }

        GlStateManager.disableCull();
        if (!frameGlass || !LiquidGlass.draw(boundsX, boundsY, boundsW, boundsH, frameRadius, glassStyle())) {
            drawShape(boundsX, boundsY, boundsW, boundsH, frameRadius, frameBodyColor, false);
        }

        if (presence > 0.01F) {
            GL11.glEnable(GL11.GL_SCISSOR_TEST);
            clip(boundsX, boundsY, boundsW, boundsH);
            drawContent();
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
        }

        GlStateManager.enableCull();
    }

    private LiquidGlass.Style glassStyle() {
        LiquidGlass.Style style;
        switch (glassSurface.getSelectedValue()) {
            case "Clear":
                style = LiquidGlass.Style.clear();
                break;
            case "Frosted":
                style = LiquidGlass.Style.frosted();
                break;
            case "Hybrid":
                style = LiquidGlass.Style.hybrid();
                break;
            default:
                style = LiquidGlass.Style.liquid();
                break;
        }
        style.tint(frameBodyColor).lengthScale(frameUnit * GLASS_LENGTHS);
        return effects.isShadowActive() ? style : style.noShadow();
    }

    private void drawContent() {
        float unit = frameUnit;
        float w = frameWidth;
        float restH = frameRestHeight;
        float eased = frameEased;
        float x = boundsX;
        float y = boundsY;

        float collapsedPhase = clamp01(1.0F - eased * 3.0F);
        float textPhase = clamp01((eased - 0.35F) / 0.5F);
        float controlsPhase = clamp01((eased - 0.55F) / 0.45F);

        float artSize = lerp(COLLAPSED_ART, EXPANDED_ART, eased);
        float artX = lerp(COLLAPSED_PAD, EXPANDED_PAD, eased);
        float artY = lerp((restH - COLLAPSED_ART) / 2.0F, EXPANDED_PAD, eased);
        float artRadius = lerp(3.5F, 8.0F, eased);
        drawArtwork(x + artX * unit, y + artY * unit, artSize * unit, artRadius * unit, presence);

        float eqScale = lerp(1.0F, EQ_EXPANDED_SCALE, eased);
        float eqLeft = w - lerp(COLLAPSED_PAD, EXPANDED_PAD, eased) - 2.0F - EQ_W * eqScale;
        float eqCenterY = lerp(restH / 2.0F, EXPANDED_PAD + EXPANDED_ART / 2.0F, eased);
        drawEqualizer(x + eqLeft * unit, y + eqCenterY * unit, unit * eqScale, presence);

        if (collapsedPhase > 0.02F) {
            float alpha = presence * collapsedPhase;
            float lift = (1.0F - collapsedPhase) * 3.0F * unit;
            float eqX = w - COLLAPSED_PAD - 2.0F - EQ_W;
            float textMax = eqX - 5.0F - COLLAPSED_TEXT_X;
            float textY = y + (restH - lineHeight(STYLE_COLLAPSED, unit)) / 2.0F * unit - lift;
            drawTrackText(x + COLLAPSED_TEXT_X * unit, textY, textMax, unit, alpha, false);
        }

        if (textPhase > 0.02F) {
            float alpha = presence * textPhase;
            float rise = (1.0F - textPhase) * 5.0F * unit;
            float textX = EXPANDED_PAD + EXPANDED_ART + 8.0F;
            float eqX = w - EXPANDED_PAD - 2.0F - EQ_W * EQ_EXPANDED_SCALE;
            float textMax = eqX - 6.0F - textX;
            float titleHeight = lineHeight(STYLE_TITLE, unit);
            float textBlock = artist.isEmpty() ? titleHeight : titleHeight + LINE_GAP + lineHeight(STYLE_ARTIST, unit);
            float textTop = EXPANDED_PAD + (EXPANDED_ART - textBlock) / 2.0F;
            drawTrackText(x + textX * unit, y + textTop * unit + rise, textMax, unit, alpha, true);
        }

        if (controlsPhase > 0.02F) {
            float rise = (1.0F - controlsPhase) * 6.0F * unit;
            drawControls(x + boundsW / 2.0F, y + CONTROLS_Y * unit + rise, unit, presence * controlsPhase);
        }
    }

    private void drawTrackText(float x, float y, float maxWidth, float unit, float alpha, boolean withArtist) {
        float slide = trackDirection * TRACK_SLIDE * unit;
        if (trackAnim < 1.0F) {
            float leave = clamp01(trackAnim / 0.5F);
            drawTrackLines(
                outgoingTitle, outgoingArtist, 1, outgoingMarqueeNanos, x, y - slide * leave * leave, maxWidth, unit, alpha * (1.0F - leave), withArtist
            );
        }
        float enter = clamp01((trackAnim - 0.25F) / 0.75F);
        drawTrackLines(title, artist, 0, marqueeStartNanos, x, y + slide * (1.0F - easeOutCubic(enter)), maxWidth, unit, alpha * enter, withArtist);
    }

    private void drawTrackLines(
        String titleText, String artistText, int fitSlot, long marqueeNanos,
        float x, float y, float maxWidth, float unit, float alpha, boolean withArtist
    ) {
        int titleStyle = withArtist ? STYLE_TITLE : STYLE_COLLAPSED;
        drawMarquee(titleText, x, y, maxWidth, unit, titleStyle, TEXT_PRIMARY, alpha, marqueeNanos);
        if (withArtist && !artistText.isEmpty() && maxWidth >= 4.0F) {
            float artistY = y + (lineHeight(titleStyle, unit) + LINE_GAP) * unit;
            drawText(fitText(artistText, fitSlot, maxWidth, unit), x, artistY, unit, STYLE_ARTIST, TEXT_SECONDARY, alpha);
        }
    }

    private void drawArtwork(float x, float y, float size, float radius, float alpha) {
        if (artworkAnim < 1.0F) {
            drawArtworkLayer(previousArtwork, x, y, size, radius, alpha);
        }
        float pop = lerp(0.8F, 1.0F, easeOutBack(artworkAnim));
        float inset = size * (1.0F - pop) / 2.0F;
        drawArtworkLayer(artworkTexture, x + inset, y + inset, size * pop, radius * pop, alpha * clamp01(artworkAnim * 2.5F));
    }

    private void drawArtworkLayer(DynamicTexture texture, float x, float y, float size, float radius, float alpha) {
        if (texture == null) {
            fillRounded(x, y, size, size, radius, PLACEHOLDER_COLOR, alpha);
            drawNote(x, y, size, alpha);
            return;
        }
        GlStateManager.enableTexture2D();
        GlStateManager.bindTexture(texture.getGlTextureId());
        drawShape(x, y, size, size, radius, withAlpha(0xFFFFFF, alpha), true);
    }

    private void drawNote(float x, float y, float size, float alpha) {
        float stem = size * 0.065F;
        float head = size * 0.19F;
        fillRounded(x + size * 0.34F, y + size * 0.26F, size * 0.40F, size * 0.09F, stem / 2.0F, TEXT_SECONDARY, alpha);
        fillRounded(x + size * 0.34F, y + size * 0.26F, stem, size * 0.42F, stem / 2.0F, TEXT_SECONDARY, alpha);
        fillRounded(x + size * 0.675F, y + size * 0.26F, stem, size * 0.36F, stem / 2.0F, TEXT_SECONDARY, alpha);
        fillRounded(x + size * 0.215F, y + size * 0.59F, head, head, head / 2.0F, TEXT_SECONDARY, alpha);
        fillRounded(x + size * 0.55F, y + size * 0.53F, head, head, head / 2.0F, TEXT_SECONDARY, alpha);
    }

    private void updateArtwork(long now, float dt) {
        artworkAnim = Math.min(1.0F, artworkAnim + dt / ARTWORK_ANIM_SECONDS);
        if (artworkAnim >= 1.0F && previousArtwork != null) {
            previousArtwork.deleteGlTexture();
            previousArtwork = null;
        }
        accentRed = approach(accentRed, (accentTarget >> 16 & 0xFF) / 255.0F, dt, 6.0F);
        accentGreen = approach(accentGreen, (accentTarget >> 8 & 0xFF) / 255.0F, dt, 6.0F);
        accentBlue = approach(accentBlue, (accentTarget & 0xFF) / 255.0F, dt, 6.0F);

        BufferedImage image = controller.getArtworkImage();
        if (image == null) {
            if (artworkTexture != null) {
                if (artworkMissingNanos == 0L) {
                    artworkMissingNanos = now;
                }
                if (now - artworkMissingNanos < ARTWORK_GRACE_NANOS) {
                    return;
                }
                swapArtwork(null);
                accentTarget = TEXT_PRIMARY;
            }
            artworkMissingNanos = 0L;
            artworkSource = null;
            return;
        }
        artworkMissingNanos = 0L;
        if (image == artworkSource) {
            return;
        }
        artworkSource = image;

        long fingerprint = sampleArtwork(image);
        if (artworkTexture != null && fingerprint == artworkFingerprint) {
            return;
        }
        artworkFingerprint = fingerprint;

        DynamicTexture texture = new DynamicTexture(buildThumbnail(image));
        GlStateManager.bindTexture(texture.getGlTextureId());
        boolean mipmaps = GL.getCapabilities().OpenGL30;
        if (mipmaps) {
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, 1000);
            GL11.glTexParameterf(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LOD, 1000.0F);
            GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
        }
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, mipmaps ? GL11.GL_LINEAR_MIPMAP_LINEAR : GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        swapArtwork(texture);
    }

    private void swapArtwork(DynamicTexture next) {
        if (previousArtwork != null) {
            previousArtwork.deleteGlTexture();
        }
        previousArtwork = artworkTexture;
        artworkTexture = next;
        artworkAnim = 0.0F;
    }

    private static BufferedImage buildThumbnail(BufferedImage image) {
        int side = Math.min(image.getWidth(), image.getHeight());
        int target = Math.min(side, ARTWORK_TEXTURE_SIZE);
        BufferedImage current = image.getSubimage((image.getWidth() - side) / 2, (image.getHeight() - side) / 2, side, side);
        int size = side;
        do {
            size = Math.max(target, size / 2);
            BufferedImage next = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
            Graphics2D graphics = next.createGraphics();
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            graphics.drawImage(current, 0, 0, size, size, null);
            graphics.dispose();
            current = next;
        } while (size > target);
        return current;
    }

    private long sampleArtwork(BufferedImage image) {
        int stepX = Math.max(1, image.getWidth() / 16);
        int stepY = Math.max(1, image.getHeight() / 16);
        long fingerprint = image.getWidth() * 31L + image.getHeight();
        long red = 0L;
        long green = 0L;
        long blue = 0L;
        int samples = 0;

        for (int py = stepY / 2; py < image.getHeight(); py += stepY) {
            for (int px = stepX / 2; px < image.getWidth(); px += stepX) {
                int argb = image.getRGB(px, py);
                fingerprint = fingerprint * 31L + argb;
                if ((argb >>> 24) < 128) {
                    continue;
                }
                red += argb >> 16 & 0xFF;
                green += argb >> 8 & 0xFF;
                blue += argb & 0xFF;
                samples++;
            }
        }

        if (samples == 0) {
            accentTarget = TEXT_PRIMARY;
        } else {
            float[] hsb = Color.RGBtoHSB((int) (red / samples), (int) (green / samples), (int) (blue / samples), null);
            accentTarget = Color.HSBtoRGB(hsb[0], Math.min(1.0F, hsb[1] * 1.4F), Math.max(0.85F, hsb[2])) & 0xFFFFFF;
        }
        return fingerprint;
    }

    private void drawEqualizer(float x, float centerY, float unit, float alpha) {
        int argb = equalizerColor.getColorInt(0);
        int barColor = argb & 0xFFFFFF;
        float barAlpha = ((argb >>> 24) & 0xFF) / 255.0F;
        double time = frameNanos / 1.0E9;
        for (int i = 0; i < EQ_BARS; i++) {
            float wave = 0.6F + 0.27F * (float) Math.sin(time * EQ_SPEEDS[i]) + 0.13F * (float) Math.sin(time * EQ_SPEEDS[i] * 1.7 + i);
            float barH = EQ_H * lerp(0.22F, wave, eqActivity) * unit;
            float barW = EQ_BAR_W * unit;
            float barX = x + i * (EQ_BAR_W + EQ_GAP) * unit;
            fillRounded(barX, centerY - barH / 2.0F, barW, barH, Math.min(barW, barH) / 2.0F, barColor, alpha * barAlpha);
        }
    }

    private void drawControls(float centerX, float centerY, float unit, float alpha) {
        controlsX = centerX;
        controlsY = centerY;
        controlsUnit = unit;

        for (int i = 0; i < 3; i++) {
            float buttonX = centerX + (i - 1) * BUTTON_SPACING * unit;
            float press = controlPress[i];
            float glow = controlHover[i] * 0.14F + press * 0.2F;
            if (glow > 0.005F) {
                float r = BUTTON_RADIUS * unit * (1.0F + press * 0.15F);
                fillRounded(buttonX - r, centerY - r, r * 2.0F, r * 2.0F, r, TEXT_PRIMARY, alpha * glow);
            }

            float iconScale = 1.0F - press * 0.22F;
            GlStateManager.pushMatrix();
            GlStateManager.translate(buttonX + (i - 1) * press * 2.5F * unit, centerY, 0.0F);
            GlStateManager.scale(iconScale, iconScale, 1.0F);
            if (i == 1) {
                drawPlayPause(unit, alpha);
            } else {
                drawSkip(i - 1, unit, alpha);
            }
            GlStateManager.popMatrix();
        }
    }

    private void drawSkip(int direction, float unit, float alpha) {
        float tip = direction * 6.0F * unit;
        float half = 4.5F * unit;
        fillTriangle(alpha, -tip, -half, -tip, half, 0.0F, 0.0F);
        fillTriangle(alpha, 0.0F, -half, 0.0F, half, tip, 0.0F);
    }

    private void drawPlayPause(float unit, float alpha) {
        float pause = playAnim;
        float play = 1.0F - playAnim;
        if (pause > 0.02F) {
            float iconScale = lerp(0.55F, 1.0F, pause);
            GlStateManager.pushMatrix();
            GlStateManager.scale(iconScale, iconScale, 1.0F);
            fillRounded(-4.5F * unit, -5.0F * unit, 3.0F * unit, 10.0F * unit, unit, TEXT_PRIMARY, alpha * pause);
            fillRounded(1.5F * unit, -5.0F * unit, 3.0F * unit, 10.0F * unit, unit, TEXT_PRIMARY, alpha * pause);
            GlStateManager.popMatrix();
        }
        if (play > 0.02F) {
            float iconScale = lerp(0.55F, 1.0F, play);
            GlStateManager.pushMatrix();
            GlStateManager.scale(iconScale, iconScale, 1.0F);
            fillTriangle(alpha * play, -3.5F * unit, -5.5F * unit, -3.5F * unit, 5.5F * unit, 5.5F * unit, 0.0F);
            GlStateManager.popMatrix();
        }
    }

    private int controlAt(float mouseX, float mouseY) {
        if (controlsUnit <= 0.0F || Math.abs(mouseY - controlsY) > BUTTON_RADIUS * controlsUnit) {
            return -1;
        }
        for (int i = 0; i < 3; i++) {
            float buttonX = controlsX + (i - 1) * BUTTON_SPACING * controlsUnit;
            if (Math.abs(mouseX - buttonX) <= BUTTON_RADIUS * 1.3F * controlsUnit) {
                return i;
            }
        }
        return -1;
    }

    private void updateFonts(float unit) {
        String selected = font.getSelectedValue();
        if (!selected.equals(fontName)) {
            DynamicFontUtil[] styled = fontCache.get(selected);
            if (styled == null) {
                DynamicFontUtil source = FontManager.getDynamicFont(selected);
                if (source != null) {
                    styled = new DynamicFontUtil[FONT_SIZES.length];
                    for (int i = 0; i < styled.length; i++) {
                        styled[i] = source.copy(fontSize(i, unit));
                    }
                    fontCache.put(selected, styled);
                }
            }
            fontName = selected;
            fonts = styled;
        }

        if (fonts != null) {
            for (int i = 0; i < fonts.length; i++) {
                fonts[i].setFontSize(fontSize(i, unit));
            }
        }
    }

    private static int fontSize(int style, float unit) {
        return Math.max(1, Math.round(FONT_SIZES[style] * unit));
    }

    private static float vanillaScale(int style) {
        return FONT_SIZES[style] / VANILLA_FONT_SIZE;
    }

    private float textWidth(String text, int style, float unit) {
        return fonts != null ? fonts[style].getStringWidth(text) / unit : mc.fontRendererObj.getStringWidth(text) * vanillaScale(style);
    }

    private float lineHeight(int style, float unit) {
        return fonts != null ? fonts[style].getFontHeight() / unit : VANILLA_FONT_H * vanillaScale(style);
    }

    private String fitText(String text, int slot, float maxWidth, float unit) {
        String key = fontName + '|' + unit + '|' + (int) maxWidth + '|' + text;
        if (!key.equals(fitKeys[slot])) {
            String fitted = text;
            if (textWidth(text, STYLE_ARTIST, unit) > maxWidth) {
                int end = text.length();
                while (end > 0 && textWidth(text.substring(0, end).trim() + ELLIPSIS, STYLE_ARTIST, unit) > maxWidth) {
                    end--;
                }
                fitted = end == 0 ? "" : text.substring(0, end).trim() + ELLIPSIS;
            }
            fitKeys[slot] = key;
            fitValues[slot] = fitted;
        }
        return fitValues[slot];
    }

    private void drawMarquee(
        String text, float x, float y, float maxWidth, float unit, int style, int rgb, float alpha, long startNanos
    ) {
        if (maxWidth < 4.0F) {
            return;
        }
        float width = textWidth(text, style, unit);
        if (width <= maxWidth + 1.0F) {
            drawText(text, x, y, unit, style, rgb, alpha);
            return;
        }

        float cycle = width + MARQUEE_GAP;
        float elapsed = (frameNanos - startNanos) / 1.0E9F;
        float local = elapsed % (MARQUEE_HOLD + cycle / MARQUEE_SPEED);
        float offset = Math.max(0.0F, local - MARQUEE_HOLD) * MARQUEE_SPEED;

        clip(x, y - unit, maxWidth * unit, (lineHeight(style, unit) + 2.0F) * unit);
        drawText(text, x - offset * unit, y, unit, style, rgb, alpha);
        drawText(text, x + (cycle - offset) * unit, y, unit, style, rgb, alpha);
        clip(boundsX, boundsY, boundsW, boundsH);
    }

    private void drawText(String text, float x, float y, float unit, int style, int rgb, float alpha) {
        int a = (int) (clamp01(alpha) * 255.0F);
        if (a < 8 || text.isEmpty()) {
            return;
        }
        int argb = a << 24 | rgb;
        alphaBlend();
        if (fonts != null) {
            fonts[style].drawString(text, Math.round(x), Math.round(y), argb);
            return;
        }
        float vanilla = unit * vanillaScale(style);
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, 0.0F);
        GlStateManager.scale(vanilla, vanilla, 1.0F);
        mc.fontRendererObj.drawString(text, 0, 0, argb);
        GlStateManager.popMatrix();
    }

    private void fillRounded(float x, float y, float w, float h, float radius, int rgb, float alpha) {
        drawShape(x, y, w, h, radius, withAlpha(rgb, alpha), false);
    }

    private void drawShape(float x, float y, float w, float h, float radius, int argb, boolean textured) {
        float alpha = (argb >>> 24) / 255.0F;
        if (alpha <= 0.0F || w <= 0.0F || h <= 0.0F) {
            return;
        }
        radius = Math.min(radius, Math.min(w, h) / 2.0F);
        alphaBlend();

        ShaderProgram shader = shapeShader();
        if (shader == null) {
            drawShapeFallback(x, y, w, h, radius, argb, textured);
            return;
        }

        GlStateManager.disableAlpha();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        shader.bind();
        shader.setUniform2f("size", w + SHAPE_PAD * 2.0F, h + SHAPE_PAD * 2.0F);
        shader.setUniform1f("pad", SHAPE_PAD);
        shader.setUniform1f("radius", radius);
        shader.setUniform4f("color", (argb >> 16 & 0xFF) / 255.0F, (argb >> 8 & 0xFF) / 255.0F, (argb & 0xFF) / 255.0F, alpha);
        shader.setUniform1i("textured", textured ? 1 : 0);
        shader.setUniform1i("tex", 0);
        texturedQuad(x - SHAPE_PAD, y - SHAPE_PAD, x + w + SHAPE_PAD, y + h + SHAPE_PAD);
        shader.unbind();
    }

    private ShaderProgram shapeShader() {
        if (shapeShader == null && !shapeShaderFailed) {
            try {
                shapeShader = new ShaderProgram(
                    RenderSystemAssetLoader.loadAssetString("roundrect.vert"), RenderSystemAssetLoader.loadAssetString("island.frag")
                );
            } catch (Throwable e) {
                shapeShaderFailed = true;
                e.printStackTrace();
            }
        }
        return shapeShader;
    }

    private void drawShapeFallback(float x, float y, float w, float h, float radius, int argb, boolean textured) {
        if (!textured) {
            RoundRectShader.getInstance().drawRoundedRect2(x, y, w, h, radius, argb);
            return;
        }
        GlStateManager.enableTexture2D();
        GlStateManager.color(1.0F, 1.0F, 1.0F, (argb >>> 24) / 255.0F);
        texturedQuad(x, y, x + w, y + h);
    }

    private void texturedQuad(float left, float top, float right, float bottom) {
        Tessellator tessellator = Tessellator.getInstance();
        WorldRenderer buffer = tessellator.getWorldRenderer();
        buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
        buffer.pos(left, bottom, 0.0).tex(0.0, 1.0).endVertex();
        buffer.pos(right, bottom, 0.0).tex(1.0, 1.0).endVertex();
        buffer.pos(right, top, 0.0).tex(1.0, 0.0).endVertex();
        buffer.pos(left, top, 0.0).tex(0.0, 0.0).endVertex();
        tessellator.draw();
    }

    private void fillTriangle(float alpha, float x1, float y1, float x2, float y2, float x3, float y3) {
        float a = clamp01(alpha);
        if (a <= 0.0F) {
            return;
        }
        float[] px = {x1, x2, x3};
        float[] py = {y1, y2, y3};
        float centerX = (x1 + x2 + x3) / 3.0F;
        float centerY = (y1 + y2 + y3) / 3.0F;

        alphaBlend();
        GlStateManager.disableAlpha();
        GlStateManager.disableTexture2D();
        GlStateManager.shadeModel(GL11.GL_SMOOTH);
        Tessellator tessellator = Tessellator.getInstance();
        WorldRenderer buffer = tessellator.getWorldRenderer();
        buffer.begin(GL11.GL_TRIANGLES, DefaultVertexFormats.POSITION_COLOR);
        for (int i = 0; i < 3; i++) {
            buffer.pos(px[i], py[i], 0.0).color(1.0F, 1.0F, 1.0F, a).endVertex();
        }
        for (int i = 0; i < 3; i++) {
            int j = (i + 1) % 3;
            float edgeX = px[j] - px[i];
            float edgeY = py[j] - py[i];
            float length = (float) Math.sqrt(edgeX * edgeX + edgeY * edgeY);
            if (length < 1.0E-4F) {
                continue;
            }
            float normalX = edgeY / length;
            float normalY = -edgeX / length;
            if (normalX * (px[i] - centerX) + normalY * (py[i] - centerY) < 0.0F) {
                normalX = -normalX;
                normalY = -normalY;
            }
            float outX = normalX * TRIANGLE_FRINGE;
            float outY = normalY * TRIANGLE_FRINGE;
            buffer.pos(px[i], py[i], 0.0).color(1.0F, 1.0F, 1.0F, a).endVertex();
            buffer.pos(px[j], py[j], 0.0).color(1.0F, 1.0F, 1.0F, a).endVertex();
            buffer.pos(px[j] + outX, py[j] + outY, 0.0).color(1.0F, 1.0F, 1.0F, 0.0F).endVertex();
            buffer.pos(px[i], py[i], 0.0).color(1.0F, 1.0F, 1.0F, a).endVertex();
            buffer.pos(px[j] + outX, py[j] + outY, 0.0).color(1.0F, 1.0F, 1.0F, 0.0F).endVertex();
            buffer.pos(px[i] + outX, py[i] + outY, 0.0).color(1.0F, 1.0F, 1.0F, 0.0F).endVertex();
        }
        tessellator.draw();
        GlStateManager.shadeModel(GL11.GL_FLAT);
        GlStateManager.enableTexture2D();
    }

    private static void alphaBlend() {
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);
    }

    private static int withAlpha(int rgb, float alpha) {
        return (int) (clamp01(alpha) * 255.0F) << 24 | rgb & 0xFFFFFF;
    }

    private void clip(float x, float y, float w, float h) {
        int left = (int) Math.floor(Math.max(x, boundsX));
        int top = (int) Math.floor(Math.max(y, boundsY));
        int right = (int) Math.ceil(Math.min(x + w, boundsX + boundsW));
        int bottom = (int) Math.ceil(Math.min(y + h, boundsY + boundsH));
        int clipW = Math.max(0, right - left);
        int clipH = Math.max(0, bottom - top);
        GL11.glScissor(left, mc.displayHeight - top - clipH, clipW, clipH);
    }

    private boolean contains(float mouseX, float mouseY) {
        return mouseX >= boundsX && mouseX <= boundsX + boundsW && mouseY >= boundsY && mouseY <= boundsY + boundsH;
    }

    private void stepSpring(float target, float dt) {
        int steps = Math.max(1, (int) Math.ceil(dt / 0.004F));
        float stepTime = dt / steps;
        for (int i = 0; i < steps; i++) {
            velocity += (SPRING_STIFFNESS * (target - progress) - SPRING_DAMPING * velocity) * stepTime;
            progress += velocity * stepTime;
        }
        if (Math.abs(target - progress) < 0.001F && Math.abs(velocity) < 0.01F) {
            progress = target;
            velocity = 0.0F;
        }
    }

    private static float approach(float current, float target, float dt, float speed) {
        return current + (target - current) * (1.0F - (float) Math.exp(-speed * dt));
    }

    private static float easeOutCubic(float t) {
        float inverse = 1.0F - t;
        return 1.0F - inverse * inverse * inverse;
    }

    private static float easeOutBack(float t) {
        float shifted = t - 1.0F;
        return 1.0F + 2.70158F * shifted * shifted * shifted + 1.70158F * shifted * shifted;
    }

    private static float lerp(float from, float to, float t) {
        return from + (to - from) * t;
    }

    private static float clamp01(float value) {
        return value < 0.0F ? 0.0F : Math.min(value, 1.0F);
    }
}

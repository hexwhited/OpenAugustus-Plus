package smtc;

import lombok.Getter;
import lombok.Setter;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.util.ResourceLocation;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import static net.augustus.utils.interfaces.MC.mc;

public final class MediaController {

    @Getter
    private static final MediaController instance = new MediaController();

    @Getter private final ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor();;
    @Getter private volatile TrackInfo current = TrackInfo.EMPTY;
    @Getter private volatile BufferedImage artworkImage;

    @Getter @Setter
    private volatile BufferedImage lastArtworkImage;

    @Getter private volatile long lastVersion = -1L;
    @Getter private volatile long artworkVersion = -1L;

    @Getter @Setter
    private volatile ResourceLocation songLocation;

    private volatile DynamicTexture dynamicTexture;

    public void start() {
        if (!SmtcNative.nInit()) return;
        executor.scheduleWithFixedDelay(this::tick, 0L, 200L, TimeUnit.MILLISECONDS);
    }

    private void tick() {
        try {
            TrackInfo changed = SmtcNative.nFetchIfChanged(lastVersion);

            if (changed == null) return;

            if (!changed.isAvailable()) {
                current = new TrackInfo(-253, "No information.", "", TrackInfo.Status.CLOSED.ordinal(), true, null);
                setLastArtworkImage(null);
            }

            if (changed.isAvailable()) {
                lastVersion = changed.getVersion();
                current = changed;
            }

            byte[] bytes = changed.getArtworkBytes();

            if (bytes != null && bytes.length > 0) {
                BufferedImage image = ImageIO.read(new ByteArrayInputStream(bytes));

                if (image != null) {
                    mc.addScheduledTask(() -> updateTexture(image));
                }
            } else {
                if (current.getVersion() != -253) {
                    mc.addScheduledTask(this::deleteTexture);
                }
            }

            artworkVersion = changed.getVersion();

        } catch (Throwable e) {
            System.out.println(e.getMessage());
        }
    }

    private void deleteTexture() {
        artworkImage = null;

        if (getSongLocation() != null) {
            mc.getTextureManager().deleteTexture(getSongLocation());
            setSongLocation(null);
        }
    }

    private void updateTexture(BufferedImage image) {
        artworkImage = image;

        BufferedImage lastImage = getLastArtworkImage();

        if (image == lastImage) {
            return;
        }

        if (getSongLocation() != null) {
            mc.getTextureManager().deleteTexture(getSongLocation());
        }

        dynamicTexture = new DynamicTexture(image);

        String name = "song_image_" + current.getTitle();

        ResourceLocation songImage =
            mc.getTextureManager().getDynamicTextureLocation(
                name,
                dynamicTexture
            );

        setSongLocation(songImage);
        setLastArtworkImage(image);
    }

    public boolean next() {
        if (!current.isAvailable()) return false;
        return SmtcNative.nNext();
    }

    public boolean prev() {
        if (!current.isAvailable()) return false;
        return SmtcNative.nPrev();
    }

    public boolean stop() {
        if (!current.isAvailable()) return false;
        return SmtcNative.nStop();
    }

    public boolean playPause() {
        if (!current.isAvailable()) return false;
        return SmtcNative.nTogglePlayPause();
    }

    public boolean play() {
        if (!current.isAvailable()) return false;
        return SmtcNative.nPlay();
    }

    public boolean pause() {
        if (!current.isAvailable()) return false;
        return SmtcNative.nPause();
    }

    public void close() {
        executor.shutdown();
        SmtcNative.nShutdown();
    }
}
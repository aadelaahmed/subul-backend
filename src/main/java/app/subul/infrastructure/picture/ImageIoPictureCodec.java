package app.subul.infrastructure.picture;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;
import java.util.Optional;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import app.subul.application.catalog.PictureCodec;

/**
 * {@link PictureCodec} with the JDK's own ImageIO (JPEG, PNG, GIF, BMP; no extra library). The picture is turned
 * upright from the EXIF orientation a phone camera writes (ImageIO ignores it, so a portrait photo would come out on
 * its side), drawn on white (PNG transparency), made smaller when needed and written as a new JPEG: nothing of the
 * original file's metadata is kept.
 */
@Component
public class ImageIoPictureCodec implements PictureCodec {

    private static final Logger log = LoggerFactory.getLogger(ImageIoPictureCodec.class);

    /** Larger images are refused before they are decoded: a small file can claim a huge size and fill the memory. */
    static final long MAX_PIXELS = 40_000_000L;

    static final float QUALITY = 0.85f;

    @Override
    public Optional<Jpeg> toJpeg(byte[] image, int maxSide) {
        if (image == null || image.length == 0) {
            return Optional.empty();
        }
        try {
            BufferedImage decoded = decode(image, maxSide);
            if (decoded == null) {
                return Optional.empty();
            }
            BufferedImage upright = upright(decoded, ExifOrientation.read(image));
            BufferedImage small = fit(upright, maxSide);
            return Optional.of(new Jpeg(writeJpeg(small), small.getWidth(), small.getHeight()));
        } catch (IOException | RuntimeException e) {
            log.info("Picture refused: {}", e.toString());
            return Optional.empty();
        }
    }

    /**
     * The image, or null when no reader knows it or it is too large to decode safely. A picture far larger than
     * needed is read at a fraction of its size (every 2nd or 3rd pixel...), still at least twice {@code maxSide}:
     * a 12-megapixel photo would otherwise take some 50 MB of memory on a small server.
     */
    private static BufferedImage decode(byte[] bytes, int maxSide) throws IOException {
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            if (in == null) {
                return null;
            }
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) {
                return null;
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(in, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                long pixels = (long) width * height;
                if (pixels <= 0 || pixels > MAX_PIXELS) {
                    return null;
                }
                ImageReadParam param = reader.getDefaultReadParam();
                int step = Math.max(1, Math.max(width, height) / (2 * maxSide));
                if (step > 1) {
                    param.setSourceSubsampling(step, step, 0, 0);
                }
                return reader.read(0, param);
            } finally {
                reader.dispose();
            }
        }
    }

    /**
     * The picture as it should be seen, for EXIF orientations 1 to 8 (2, 4, 5 and 7 are mirrored; 5 to 8 swap width
     * and height), on a white RGB ground.
     */
    static BufferedImage upright(BufferedImage src, int orientation) {
        int w = src.getWidth();
        int h = src.getHeight();
        AffineTransform t = switch (orientation) {
            case 2 -> new AffineTransform(-1, 0, 0, 1, w, 0);
            case 3 -> new AffineTransform(-1, 0, 0, -1, w, h);
            case 4 -> new AffineTransform(1, 0, 0, -1, 0, h);
            case 5 -> new AffineTransform(0, 1, 1, 0, 0, 0);
            case 6 -> new AffineTransform(0, 1, -1, 0, h, 0);
            case 7 -> new AffineTransform(0, -1, -1, 0, h, w);
            case 8 -> new AffineTransform(0, -1, 1, 0, 0, w);
            default -> new AffineTransform();
        };
        boolean swap = orientation >= 5 && orientation <= 8;
        BufferedImage out = new BufferedImage(swap ? h : w, swap ? w : h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        try {
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, out.getWidth(), out.getHeight());
            g.drawImage(src, t, null);
        } finally {
            g.dispose();
        }
        return out;
    }

    /**
     * No larger than {@code maxSide} on the long side. Large steps are taken in halves: one bicubic step from a
     * phone photo to a thumbnail drops pixels and looks grainy.
     */
    static BufferedImage fit(BufferedImage src, int maxSide) {
        int w = src.getWidth();
        int h = src.getHeight();
        int longSide = Math.max(w, h);
        if (longSide <= maxSide) {
            return src;
        }
        double scale = (double) maxSide / longSide;
        int targetW = Math.max(1, (int) Math.round(w * scale));
        int targetH = Math.max(1, (int) Math.round(h * scale));
        BufferedImage current = src;
        while (current.getWidth() / 2 >= targetW && current.getHeight() / 2 >= targetH) {
            current = resize(current, current.getWidth() / 2, current.getHeight() / 2);
        }
        return current.getWidth() == targetW && current.getHeight() == targetH
                ? current : resize(current, targetW, targetH);
    }

    private static BufferedImage resize(BufferedImage src, int w, int h) {
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.drawImage(src, 0, 0, w, h, null);
        } finally {
            g.dispose();
        }
        return out;
    }

    private static byte[] writeJpeg(BufferedImage image) throws IOException {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (MemoryCacheImageOutputStream out = new MemoryCacheImageOutputStream(bytes)) {
            writer.setOutput(out);
            ImageWriteParam param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(QUALITY);
            writer.write(null, new IIOImage(image, null, null), param);
        } finally {
            writer.dispose();
        }
        return bytes.toByteArray();
    }
}

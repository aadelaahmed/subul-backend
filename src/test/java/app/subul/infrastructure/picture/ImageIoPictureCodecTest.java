package app.subul.infrastructure.picture;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.zip.CRC32;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import app.subul.application.catalog.PictureCodec.Jpeg;

/**
 * The picture the server keeps from an admin's upload (doc 38): a JPEG, upright, at most maxSide a side, without
 * the original's metadata; anything that is not a readable image is refused.
 */
class ImageIoPictureCodecTest {

    final ImageIoPictureCodec codec = new ImageIoPictureCodec();

    /** Left half red, right half blue. */
    static BufferedImage halves(int w, int h, int type) {
        BufferedImage img = new BufferedImage(w, h, type);
        Graphics2D g = img.createGraphics();
        g.setColor(Color.RED);
        g.fillRect(0, 0, w / 2, h);
        g.setColor(Color.BLUE);
        g.fillRect(w / 2, 0, w - w / 2, h);
        g.dispose();
        return img;
    }

    static byte[] encode(BufferedImage img, String format) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        assertThat(ImageIO.write(img, format, out)).isTrue();
        return out.toByteArray();
    }

    static BufferedImage decode(byte[] jpeg) throws IOException {
        return ImageIO.read(new ByteArrayInputStream(jpeg));
    }

    static boolean reddish(int rgb) {
        Color c = new Color(rgb);
        return c.getRed() > 180 && c.getBlue() < 90;
    }

    static boolean bluish(int rgb) {
        Color c = new Color(rgb);
        return c.getBlue() > 180 && c.getRed() < 90;
    }

    /** A JPEG with an APP1 Exif block whose orientation is [orientation], in either byte order. */
    static byte[] withExifOrientation(byte[] jpeg, int orientation, boolean littleEndian) {
        ByteBuffer tiff = ByteBuffer.allocate(26).order(littleEndian
                ? java.nio.ByteOrder.LITTLE_ENDIAN : java.nio.ByteOrder.BIG_ENDIAN);
        tiff.put(littleEndian ? (byte) 'I' : (byte) 'M').put(littleEndian ? (byte) 'I' : (byte) 'M');
        tiff.putShort((short) 42).putInt(8);           // TIFF header, first directory at 8
        tiff.putShort((short) 1);                       // one entry
        tiff.putShort((short) 0x0112).putShort((short) 3).putInt(1).putShort((short) orientation).putShort((short) 0);
        tiff.putInt(0);                                 // no next directory
        byte[] exif = "Exif\0\0".getBytes(StandardCharsets.ISO_8859_1);
        int length = 2 + exif.length + tiff.capacity();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(0xFF);
        out.write(0xD8);
        out.write(0xFF);
        out.write(0xE1);
        out.write(length >> 8);
        out.write(length & 0xFF);
        out.writeBytes(exif);
        out.writeBytes(tiff.array());
        out.write(jpeg, 2, jpeg.length - 2);            // the rest of the original, after its own SOI
        return out.toByteArray();
    }

    @Test
    void aLargePngBecomesASmallerJpeg_onWhite() throws IOException {
        BufferedImage png = new BufferedImage(2000, 1000, BufferedImage.TYPE_INT_ARGB);  // fully transparent
        Jpeg jpeg = codec.toJpeg(encode(png, "png"), 1280).orElseThrow();

        assertThat(jpeg.width()).isEqualTo(1280);
        assertThat(jpeg.height()).isEqualTo(640);
        BufferedImage back = decode(jpeg.bytes());
        assertThat(back.getWidth()).isEqualTo(1280);
        assertThat(new Color(back.getRGB(640, 320)).getRed()).isGreaterThan(240);  // transparency drawn on white
        assertThat(jpeg.bytes()[0] & 0xFF).isEqualTo(0xFF);
        assertThat(jpeg.bytes()[1] & 0xFF).isEqualTo(0xD8);
    }

    @Test
    void aSmallPictureKeepsItsSize() throws IOException {
        Jpeg jpeg = codec.toJpeg(encode(halves(300, 200, BufferedImage.TYPE_INT_RGB), "png"), 1280).orElseThrow();
        assertThat(jpeg.width()).isEqualTo(300);
        assertThat(jpeg.height()).isEqualTo(200);
    }

    @Test
    void aHugePhotoIsReadAtAFractionOfItsSize_andStillComesOutAtMaxSide() throws IOException {
        Jpeg jpeg = codec.toJpeg(encode(halves(6000, 3000, BufferedImage.TYPE_INT_RGB), "jpg"), 1280).orElseThrow();
        assertThat(jpeg.width()).isEqualTo(1280);
        assertThat(jpeg.height()).isEqualTo(640);
        BufferedImage back = decode(jpeg.bytes());
        assertThat(reddish(back.getRGB(100, 320))).isTrue();
        assertThat(bluish(back.getRGB(1180, 320))).isTrue();
    }

    @Test
    void aPhoneCameraPortrait_storedSideways_comesOutUpright() throws IOException {
        // Stored landscape (400x200, red left, blue right) with "turn 90 degrees clockwise" (6).
        byte[] sideways = withExifOrientation(encode(halves(400, 200, BufferedImage.TYPE_INT_RGB), "jpg"), 6, false);
        assertThat(ExifOrientation.read(sideways)).isEqualTo(6);

        Jpeg jpeg = codec.toJpeg(sideways, 1280).orElseThrow();
        assertThat(jpeg.width()).isEqualTo(200);
        assertThat(jpeg.height()).isEqualTo(400);
        BufferedImage back = decode(jpeg.bytes());
        assertThat(reddish(back.getRGB(100, 50))).as("the left side went to the top").isTrue();
        assertThat(bluish(back.getRGB(100, 350))).isTrue();
    }

    @Test
    void upsideDownAndCounterClockwise_littleEndianToo() throws IOException {
        byte[] stored = encode(halves(400, 200, BufferedImage.TYPE_INT_RGB), "jpg");

        BufferedImage turned = decode(codec.toJpeg(withExifOrientation(stored, 3, true), 1280).orElseThrow().bytes());
        assertThat(turned.getWidth()).isEqualTo(400);
        assertThat(bluish(turned.getRGB(50, 100))).as("180 degrees: blue on the left").isTrue();

        BufferedImage ccw = decode(codec.toJpeg(withExifOrientation(stored, 8, true), 1280).orElseThrow().bytes());
        assertThat(ccw.getWidth()).isEqualTo(200);
        assertThat(bluish(ccw.getRGB(100, 50))).as("90 degrees counter-clockwise: the right side at the top").isTrue();
        assertThat(reddish(ccw.getRGB(100, 350))).isTrue();
    }

    @Test
    void theOriginalsMetadataIsNotKept() throws IOException {
        byte[] withExif = withExifOrientation(encode(halves(400, 200, BufferedImage.TYPE_INT_RGB), "jpg"), 1, false);
        byte[] kept = codec.toJpeg(withExif, 1280).orElseThrow().bytes();
        assertThat(new String(kept, StandardCharsets.ISO_8859_1)).doesNotContain("Exif");
    }

    @Test
    void notAPicture_isRefused() {
        assertThat(codec.toJpeg("<html>not a picture</html>".getBytes(StandardCharsets.UTF_8), 1280)).isEmpty();
        assertThat(codec.toJpeg(new byte[0], 1280)).isEmpty();
        assertThat(codec.toJpeg(null, 1280)).isEmpty();
        // A JPEG cut short after its first bytes.
        assertThat(codec.toJpeg(new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 16}, 1280)).isEmpty();
    }

    @Test
    void aFileClaimingAnEnormousSize_isRefusedBeforeItIsDecoded() {
        assertThat(codec.toJpeg(pngHeaderOnly(50_000, 50_000), 1280)).isEmpty();
    }

    /** A PNG that is only a signature and a header claiming [w] x [h]. */
    static byte[] pngHeaderOnly(int w, int h) {
        ByteBuffer ihdr = ByteBuffer.allocate(17);
        ihdr.put("IHDR".getBytes(StandardCharsets.ISO_8859_1)).putInt(w).putInt(h)
                .put((byte) 8).put((byte) 2).put((byte) 0).put((byte) 0).put((byte) 0);
        CRC32 crc = new CRC32();
        crc.update(ihdr.array());
        ByteBuffer png = ByteBuffer.allocate(8 + 4 + 17 + 4);
        png.put(new byte[] {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'});
        png.putInt(13).put(ihdr.array()).putInt((int) crc.getValue());
        return png.array();
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 9, 255})
    void anOrientationOutsideOneToEight_meansUpright(int orientation) throws IOException {
        byte[] stored = withExifOrientation(encode(halves(40, 20, BufferedImage.TYPE_INT_RGB), "jpg"), orientation, false);
        assertThat(ExifOrientation.read(stored)).isEqualTo(1);
    }

    @Test
    void exifReader_withoutExifOrOnAnythingElse_saysUpright() throws IOException {
        assertThat(ExifOrientation.read(encode(halves(40, 20, BufferedImage.TYPE_INT_RGB), "jpg"))).isEqualTo(1);
        assertThat(ExifOrientation.read(encode(halves(40, 20, BufferedImage.TYPE_INT_RGB), "png"))).isEqualTo(1);
        assertThat(ExifOrientation.read(new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE1, 0, 40})).isEqualTo(1);
        assertThat(ExifOrientation.read(null)).isEqualTo(1);
    }
}

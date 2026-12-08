package app.subul.application.catalog;

import java.util.Optional;

/**
 * Port: turns an uploaded image (JPEG, PNG, GIF or BMP, as phones send them) into the small JPEG the server keeps:
 * turned upright from the photo's EXIF orientation, no larger than {@code maxSide} on its long side, and without the
 * photo's metadata (a phone photo can carry the place it was taken). Implemented by
 * {@code infrastructure.picture.ImageIoPictureCodec}.
 */
public interface PictureCodec {

    record Jpeg(byte[] bytes, int width, int height) {
    }

    /** Empty when the bytes are not an image it can read. */
    Optional<Jpeg> toJpeg(byte[] image, int maxSide);
}

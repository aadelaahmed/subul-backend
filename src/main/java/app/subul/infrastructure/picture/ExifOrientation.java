package app.subul.infrastructure.picture;

/**
 * Reads the EXIF orientation (tag 0x0112, values 1 to 8) of a JPEG: how a phone camera says to turn the picture,
 * since it stores it as the sensor saw it. Only what that needs: the JPEG markers up to the APP1 "Exif" block, its
 * TIFF header (either byte order) and the first directory. Anything else, or anything unexpected, means 1 (upright).
 */
final class ExifOrientation {

    private static final int TAG_ORIENTATION = 0x0112;

    private ExifOrientation() {
    }

    static int read(byte[] b) {
        if (b == null || b.length < 4 || u8(b, 0) != 0xFF || u8(b, 1) != 0xD8) {
            return 1;
        }
        int i = 2;
        while (i + 4 <= b.length) {
            if (u8(b, i) != 0xFF) {
                return 1;
            }
            int marker = u8(b, i + 1);
            if (marker == 0xFF) {  // fill byte before a marker
                i++;
                continue;
            }
            if (marker == 0xD9 || marker == 0xDA) {  // end of image, start of the image data: no EXIF before it
                return 1;
            }
            int length = (u8(b, i + 2) << 8) | u8(b, i + 3);
            int end = i + 2 + length;
            if (length < 2 || end > b.length) {
                return 1;
            }
            if (marker == 0xE1 && length >= 16 && isExif(b, i + 4)) {
                return fromTiff(b, i + 10, end);
            }
            i = end;
        }
        return 1;
    }

    private static boolean isExif(byte[] b, int at) {
        return b[at] == 'E' && b[at + 1] == 'x' && b[at + 2] == 'i' && b[at + 3] == 'f' && b[at + 4] == 0 && b[at + 5] == 0;
    }

    private static int fromTiff(byte[] b, int tiff, int end) {
        if (tiff + 8 > end) {
            return 1;
        }
        boolean little;
        if (b[tiff] == 'I' && b[tiff + 1] == 'I') {
            little = true;
        } else if (b[tiff] == 'M' && b[tiff + 1] == 'M') {
            little = false;
        } else {
            return 1;
        }
        long offset = u32(b, tiff + 4, little);
        if (offset < 8 || tiff + offset + 2 > end) {
            return 1;
        }
        int dir = (int) (tiff + offset);
        int entries = u16(b, dir, little);
        for (int k = 0; k < entries; k++) {
            int entry = dir + 2 + k * 12;
            if (entry + 12 > end) {
                return 1;
            }
            if (u16(b, entry, little) == TAG_ORIENTATION) {
                int value = u16(b, entry + 8, little);
                return value >= 1 && value <= 8 ? value : 1;
            }
        }
        return 1;
    }

    private static int u8(byte[] b, int i) {
        return b[i] & 0xFF;
    }

    private static int u16(byte[] b, int i, boolean little) {
        return little ? u8(b, i) | (u8(b, i + 1) << 8) : (u8(b, i) << 8) | u8(b, i + 1);
    }

    private static long u32(byte[] b, int i, boolean little) {
        return little
                ? u8(b, i) | (u8(b, i + 1) << 8) | (u8(b, i + 2) << 16) | ((long) u8(b, i + 3) << 24)
                : ((long) u8(b, i) << 24) | (u8(b, i + 1) << 16) | (u8(b, i + 2) << 8) | u8(b, i + 3);
    }
}

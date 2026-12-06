package app.subul.domain.catalog;

import java.net.URI;
import java.util.Locale;
import java.util.Set;

/**
 * Builds the link the app opens for a clip. Done on the server so the mobile app never needs to know
 * platform-specific URL rules, and adding a platform later needs no app release.
 * <p>
 * Links can carry a start time on YouTube ({@code &t=90s}), Vimeo ({@code #t=90s}), SoundCloud
 * ({@code #t=1:30}) and direct media files ({@code #t=90}, W3C media fragments). Other sites (TikTok,
 * Instagram, Facebook, Spotify...) have no such link:
 * those open at the beginning, and {@link #opensAtStart} tells the app so it can say so.
 */
public final class OpenUrls {

    private static final Set<String> MEDIA_EXTENSIONS =
            Set.of(".mp4", ".m4v", ".webm", ".mov", ".mp3", ".m4a", ".ogg", ".oga", ".opus", ".wav");

    private OpenUrls() {
    }

    public static String forClip(String platform, String externalId, String storedUrl, int startSec) {
        if (VideoRef.YOUTUBE.equals(platform)) {
            String base = "https://www.youtube.com/watch?v=" + externalId;
            // YouTube links accept a start time only; the end time is shown in the app instead.
            return startSec > 0 ? base + "&t=" + startSec + "s" : base;
        }
        if (startSec <= 0 || storedUrl == null) {
            return storedUrl;
        }
        return switch (kind(storedUrl)) {
            case VIMEO -> storedUrl + "#t=" + startSec + "s";
            case SOUNDCLOUD -> storedUrl + "#t=" + clock(startSec);
            case MEDIA_FILE -> storedUrl + "#t=" + startSec;
            case OTHER -> storedUrl;
        };
    }

    /** Whether {@link #forClip} lands on the clip's start (always true for a clip starting at 0). */
    public static boolean opensAtStart(String platform, String storedUrl, int startSec) {
        return startSec <= 0 || VideoRef.YOUTUBE.equals(platform)
                || (storedUrl != null && kind(storedUrl) != Kind.OTHER);
    }

    private enum Kind { VIMEO, SOUNDCLOUD, MEDIA_FILE, OTHER }

    /** {@code 90} -> {@code 1:30}, {@code 3725} -> {@code 1:02:05}: SoundCloud's time format. */
    static String clock(int seconds) {
        int h = seconds / 3600, m = seconds % 3600 / 60, s = seconds % 60;
        return h > 0 ? "%d:%02d:%02d".formatted(h, m, s) : "%d:%02d".formatted(m, s);
    }

    private static Kind kind(String url) {
        URI uri;
        try {
            uri = URI.create(url);
        } catch (IllegalArgumentException e) {
            return Kind.OTHER;
        }
        String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
        if (host.equals("vimeo.com") || host.endsWith(".vimeo.com")) {
            return Kind.VIMEO;
        }
        if (host.equals("soundcloud.com")) {
            return Kind.SOUNDCLOUD;
        }
        String path = uri.getPath() == null ? "" : uri.getPath().toLowerCase(Locale.ROOT);
        int dot = path.lastIndexOf('.');
        return dot >= 0 && MEDIA_EXTENSIONS.contains(path.substring(dot)) ? Kind.MEDIA_FILE : Kind.OTHER;
    }
}

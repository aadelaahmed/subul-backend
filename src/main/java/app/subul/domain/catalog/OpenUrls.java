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
 * <p>
 * A YouTube link used as a clip's audio link opens in YouTube Music ({@code music.youtube.com}), which keeps
 * playing with the screen off. No start time is put in that link: we have not confirmed YouTube Music honours one.
 */
public final class OpenUrls {

    private static final Set<String> MEDIA_EXTENSIONS =
            Set.of(".mp4", ".m4v", ".webm", ".mov", ".mp3", ".m4a", ".ogg", ".oga", ".opus", ".wav");

    private OpenUrls() {
    }

    /** The link a person types for this media, without a time: the audio form of a YouTube video is YouTube Music. */
    public static String plain(String platform, String externalId, String storedUrl, LinkSites.Kind kind) {
        if (VideoRef.YOUTUBE.equals(platform)) {
            return (kind == LinkSites.Kind.AUDIO ? "https://music.youtube.com/watch?v=" : "https://www.youtube.com/watch?v=")
                    + externalId;
        }
        return storedUrl;
    }

    /** The link to open for a clip's link of this kind, at the clip's start where the site allows it. */
    public static String forLink(String platform, String externalId, String storedUrl, int startSec,
                                 LinkSites.Kind kind) {
        if (VideoRef.YOUTUBE.equals(platform) && kind == LinkSites.Kind.AUDIO) {
            return plain(platform, externalId, storedUrl, kind);
        }
        return forClip(platform, externalId, storedUrl, startSec);
    }

    /** Whether {@link #forLink} lands on the clip's start (always true for a clip starting at 0). */
    public static boolean opensAtStart(String platform, String storedUrl, int startSec, LinkSites.Kind kind) {
        if (VideoRef.YOUTUBE.equals(platform) && kind == LinkSites.Kind.AUDIO) {
            return startSec <= 0;
        }
        return opensAtStart(platform, storedUrl, startSec);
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
        return switch (timeLink(storedUrl)) {
            case VIMEO -> storedUrl + "#t=" + startSec + "s";
            case SOUNDCLOUD -> storedUrl + "#t=" + clock(startSec);
            case MEDIA_FILE -> storedUrl + "#t=" + startSec;
            case OTHER -> storedUrl;
        };
    }

    /** Whether {@link #forClip} lands on the clip's start (always true for a clip starting at 0). */
    public static boolean opensAtStart(String platform, String storedUrl, int startSec) {
        return startSec <= 0 || VideoRef.YOUTUBE.equals(platform)
                || (storedUrl != null && timeLink(storedUrl) != TimeLink.OTHER);
    }

    private enum TimeLink { VIMEO, SOUNDCLOUD, MEDIA_FILE, OTHER }

    /** {@code 90} -> {@code 1:30}, {@code 3725} -> {@code 1:02:05}: SoundCloud's time format. */
    static String clock(int seconds) {
        int h = seconds / 3600, m = seconds % 3600 / 60, s = seconds % 60;
        return h > 0 ? "%d:%02d:%02d".formatted(h, m, s) : "%d:%02d".formatted(m, s);
    }

    private static TimeLink timeLink(String url) {
        URI uri;
        try {
            uri = URI.create(url);
        } catch (IllegalArgumentException e) {
            return TimeLink.OTHER;
        }
        String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
        if (host.equals("vimeo.com") || host.endsWith(".vimeo.com")) {
            return TimeLink.VIMEO;
        }
        if (host.equals("soundcloud.com")) {
            return TimeLink.SOUNDCLOUD;
        }
        String path = uri.getPath() == null ? "" : uri.getPath().toLowerCase(Locale.ROOT);
        int dot = path.lastIndexOf('.');
        return dot >= 0 && MEDIA_EXTENSIONS.contains(path.substring(dot)) ? TimeLink.MEDIA_FILE : TimeLink.OTHER;
    }
}

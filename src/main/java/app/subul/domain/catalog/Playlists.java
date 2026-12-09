package app.subul.domain.catalog;

import java.util.regex.Pattern;

/**
 * Whether a link is a whole playlist rather than one episode (NEXT-TASKS N17): a YouTube playlist
 * ({@code youtube.com/playlist?list=…}, also on music.youtube.com), a SoundCloud set ({@code soundcloud.com/<user>/sets/…})
 * or a Spotify playlist, album or show. Such a clip has no start or end time, counts as long, and the apps mark it
 * «قائمة تشغيل». A video link that also carries {@code &list=} (watch?v=…&list=…) is that one video, not a playlist.
 * The app has the same rule ({@code lib/common/playlists.dart}).
 */
public final class Playlists {

    static final Pattern PLAYLIST = Pattern.compile(
            "^(?:https?://)?(?:(?:www|m|music)[.])?(?:"
                    + "youtube[.]com/playlist/?[?](?:[^#]*&)?list=[^&#]+"
                    + "|soundcloud[.]com/[^/?#]+/sets/[^/?#]+"
                    + "|open[.]spotify[.]com/(?:intl-[a-z]{2}(?:-[a-z]{2})?/)?(?:playlist|album|show)/[^/?#]+)",
            Pattern.CASE_INSENSITIVE);

    private Playlists() {
    }

    public static boolean isPlaylist(String url) {
        return url != null && PLAYLIST.matcher(url.strip()).find();
    }

    /** The clip's main link (the first one given: the video link, else the audio one) is a playlist. */
    public static boolean mainIsPlaylist(String... urls) {
        for (String url : urls) {
            if (url != null && !url.isBlank()) {
                return isPlaylist(url);
            }
        }
        return false;
    }
}

package app.subul.domain.catalog;

import java.util.List;

/**
 * A clip as the app shows it. {@code openUrl} is ready to open: the app never builds links itself.
 * {@code opensAtStart} is false when the site has no way to link to a time (e.g. TikTok): the link then
 * opens at the beginning, and the app should not promise "watch from minute X".
 * {@code length} is {@code "short"}, {@code "medium"} or {@code "long"} (see {@link ClipLength}).
 * <p>
 * A clip has a video link, an audio link, or both: {@code links}, the video one first. {@code openUrl},
 * {@code opensAtStart} and {@code video} describe the main link: the video one, or the audio one when there is
 * no video link. {@code video}'s picture and length fall back to the audio link's when the video link has none.
 * {@code useVideoPicture} is the admin's «استخدم صورة الفيديو»: false means the app shows Subul's own picture.
 * <p>
 * {@code ownPicture} is the picture an admin gave the clip (doc 38), as a path on this server
 * ({@code /api/v1/clips/12/picture?v=…}, see {@link #picturePath}), or null. When there is one, the app shows it
 * before anything else: the link's picture or Subul's own.
 */
public record ClipView(
        long id,
        String title,
        String summary,
        int startSec,
        Integer endSec,
        String openUrl,
        boolean opensAtStart,
        String length,
        VideoInfo video,
        SourceInfo source,
        List<Link> links,
        boolean useVideoPicture,
        String ownPicture) {

    /** A clip that shows its link's picture (the default). */
    public ClipView(long id, String title, String summary, int startSec, Integer endSec, String openUrl,
                    boolean opensAtStart, String length, VideoInfo video, SourceInfo source, List<Link> links) {
        this(id, title, summary, startSec, endSec, openUrl, opensAtStart, length, video, source, links, true, null);
    }

    /** A clip without a picture of its own. */
    public ClipView(long id, String title, String summary, int startSec, Integer endSec, String openUrl,
                    boolean opensAtStart, String length, VideoInfo video, SourceInfo source, List<Link> links,
                    boolean useVideoPicture) {
        this(id, title, summary, startSec, endSec, openUrl, opensAtStart, length, video, source, links,
                useVideoPicture, null);
    }

    /**
     * Where the app loads a clip's own picture: on this server, with the time it was last changed, so a new picture
     * has a new address and phones never keep showing the old one from their cache.
     */
    public static String picturePath(long clipId, long version) {
        return "/api/v1/clips/" + clipId + "/picture?v=" + version;
    }

    /**
     * The clip as users see it: without the link's picture when an admin switched it off, so the app shows Subul's
     * own. Admin views keep the picture, to show it beside the switch.
     */
    public ClipView forUsers() {
        if (useVideoPicture || video == null || video.thumbnailUrl() == null) {
            return this;
        }
        return new ClipView(id, title, summary, startSec, endSec, openUrl, opensAtStart, length,
                new VideoInfo(video.id(), video.platform(), video.title(), video.channelTitle(), video.durationSec(), null),
                source, links, false, ownPicture);
    }

    public record VideoInfo(long id, String platform, String title, String channelTitle,
                            Integer durationSec, String thumbnailUrl) {
    }

    /** Null when the video has no source. */
    public record SourceInfo(long id, String name) {
    }

    /**
     * One way to follow the clip.
     *
     * @param kind         "video" (to watch) or "audio" (to listen to)
     * @param site         the site's short name, which the app names in words: youtube, youtube-music, soundcloud,
     *                     spotify... or a domain it has no name for ({@link LinkSites#siteName})
     * @param url          the plain link, as an admin would type it (no time)
     * @param openUrl      the link to open, at the clip's start where the site allows it
     * @param opensAtStart false when {@code openUrl} opens at the beginning instead of the clip's start
     */
    public record Link(String kind, String site, String url, String openUrl, boolean opensAtStart) {
    }
}

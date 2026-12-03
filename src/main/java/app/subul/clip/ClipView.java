package app.subul.clip;

/**
 * A clip as the app shows it. {@code openUrl} is ready to open: the app never builds links itself.
 * {@code opensAtStart} is false when the site has no way to link to a time (e.g. TikTok): the link then
 * opens at the beginning, and the app should not promise "watch from minute X".
 */
public record ClipView(
        long id,
        String title,
        String summary,
        int startSec,
        Integer endSec,
        String openUrl,
        boolean opensAtStart,
        VideoInfo video,
        SourceInfo source) {

    public record VideoInfo(long id, String platform, String title, String channelTitle,
                            Integer durationSec, String thumbnailUrl) {
    }

    /** Null when the video has no source. */
    public record SourceInfo(long id, String name) {
    }
}

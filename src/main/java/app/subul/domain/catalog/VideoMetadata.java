package app.subul.domain.catalog;

/** What a site tells us about a link (YouTube, or the oEmbed preview of SoundCloud and Spotify). Any part may be null. */
public record VideoMetadata(String title, String channelTitle, Integer durationSec, String thumbnailUrl) {
}

package app.subul.domain.catalog;

/** What a video site tells us about a video (today only YouTube). Any part may be null. */
public record VideoMetadata(String title, String channelTitle, Integer durationSec, String thumbnailUrl) {
}

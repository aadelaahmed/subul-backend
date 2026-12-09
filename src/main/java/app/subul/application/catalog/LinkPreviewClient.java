package app.subul.application.catalog;

import java.util.Optional;

import app.subul.domain.catalog.VideoMetadata;

/**
 * Port: asks a site about a link without an account: the free oEmbed preview of SoundCloud, Spotify and YouTube (the
 * last only when the YouTube API gave nothing), and yt-dlp for TikTok, Instagram and Facebook titles (doc 41). Mainly
 * the title, so the admin need not type it, and the picture, so an audio-only clip shows the episode's artwork.
 * Implemented by {@code infrastructure.linkpreview.LinkPreviews}.
 */
public interface LinkPreviewClient {

    /** Empty for a site with no free preview, an unknown link, previews turned off, or a failed call. */
    Optional<VideoMetadata> fetch(String url);
}

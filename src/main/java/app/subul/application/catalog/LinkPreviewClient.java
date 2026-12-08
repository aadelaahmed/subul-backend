package app.subul.application.catalog;

import java.util.Optional;

import app.subul.domain.catalog.VideoMetadata;

/**
 * Port: asks a non-YouTube site about a link, through its free oEmbed preview (SoundCloud and Spotify today):
 * mainly its picture, so an audio-only clip shows the episode's artwork. Implemented by
 * {@code infrastructure.oembed.OEmbedClient}.
 */
public interface LinkPreviewClient {

    /** Empty for a site with no free preview, an unknown link, previews turned off, or a failed call. */
    Optional<VideoMetadata> fetch(String url);
}

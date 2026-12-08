package app.subul.application.catalog;

import java.util.Optional;

import app.subul.domain.catalog.VideoMetadata;

/**
 * Port: asks YouTube about a video. Implemented by {@code infrastructure.youtube.YouTubeClient}. Other sites'
 * previews (SoundCloud, Spotify) go through {@link LinkPreviewClient}.
 */
public interface VideoMetadataClient {

    /** Empty when the site is not set up (no API key), the video is unknown, or the call failed. */
    Optional<VideoMetadata> fetch(String youtubeId);
}

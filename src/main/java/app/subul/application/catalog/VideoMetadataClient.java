package app.subul.application.catalog;

import java.util.Optional;

import app.subul.domain.catalog.VideoMetadata;

/**
 * Port: asks a video site about a video. Implemented by {@code infrastructure.youtube.YouTubeClient}; an
 * oEmbed client for other sites (P2-23) would be another adapter behind the same port.
 */
public interface VideoMetadataClient {

    /** Empty when the site is not set up (no API key), the video is unknown, or the call failed. */
    Optional<VideoMetadata> fetch(String youtubeId);
}

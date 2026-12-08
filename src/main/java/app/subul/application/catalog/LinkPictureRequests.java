package app.subul.application.catalog;

/**
 * Port: asks for a link's picture to be fetched soon (doc 38), when a clip is saved with a TikTok, Instagram or
 * Facebook link that has none ({@link ClipService}). Implemented by {@code infrastructure.scheduling.LinkPictureJob}: it runs
 * {@link LinkPictureService#fetchWanted()} on a thread of its own once the change is saved, so the admin's request
 * never waits for yt-dlp.
 */
public interface LinkPictureRequests {

    void wanted(long videoId);
}

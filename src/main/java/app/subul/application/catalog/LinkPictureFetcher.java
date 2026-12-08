package app.subul.application.catalog;

/**
 * Port: gets a link's picture from its site when the site's preview gives none (TikTok, Instagram, Facebook; doc 38).
 * Implemented by {@code infrastructure.linkpicture.YtDlpLinkPictureFetcher}: yt-dlp reads the post's page for its
 * picture, and the picture is downloaded at once (the links those pages carry expire within days).
 */
public interface LinkPictureFetcher {

    /** What came of one try. */
    sealed interface Result {
    }

    /** The picture file, as the site served it (the caller makes the JPEG to keep). */
    record Picture(byte[] bytes) implements Result {
    }

    /** The site gave no picture for this link (private, deleted, blocked, or the site changed): try later. */
    record NoPicture(String why) implements Result {
    }

    /** The tool is missing or turned off on this server: not the link's fault, so it does not count as a try. */
    record Unavailable(String why) implements Result {
    }

    Result fetch(String url);
}

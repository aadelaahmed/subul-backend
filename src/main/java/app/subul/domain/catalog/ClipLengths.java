package app.subul.domain.catalog;

import java.util.regex.Pattern;

/**
 * Works out whether a clip is short, medium or long, so nobody has to choose it.
 * <p>
 * A Short, TikTok or Reel link is short. Otherwise the span is the end time (or, without one, the video's
 * length) minus the start: under {@code shortUnderMinutes} is short, up to {@code longOverMinutes} (included)
 * is medium, longer is long ({@link LengthBands}). Null when the span can't be known: no end time
 * and a site that does not tell us the video's length (Facebook, SoundCloud, Spotify...). The admin then
 * picks it while reviewing. Migrations V3 and V4 use the same rule in SQL. A playlist ({@link Playlists}) is long.
 */
public class ClipLengths {

    /** Short-form links: YouTube Shorts, TikTok, Instagram Reels, Facebook Reels. */
    static final Pattern SHORT_FORM = Pattern.compile(
            "(^|//|\\.)(youtube\\.com/shorts/|tiktok\\.com/|instagram\\.com/([^/?#]+/)?reels?/"
                    + "|instagr\\.am/([^/?#]+/)?reels?/|facebook\\.com/reel/)",
            Pattern.CASE_INSENSITIVE);

    private final LengthBands bands;

    public ClipLengths(LengthBands bands) {
        this.bands = bands;
    }

    /**
     * @param durationSec the video's length, if known
     * @param urls        the links to look at for a short-form address (the one a person sent and the clean one)
     */
    public String compute(Integer durationSec, int startSec, Integer endSec, String... urls) {
        if (Playlists.mainIsPlaylist(urls)) {
            return ClipLength.LONG;  // a whole playlist: no times, and many episodes (N17)
        }
        for (String url : urls) {
            if (url != null && SHORT_FORM.matcher(url).find()) {
                return ClipLength.SHORT;
            }
        }
        Integer stop = endSec != null ? endSec : durationSec;
        if (stop == null) {
            return null;
        }
        int span = stop - startSec;
        if (span < bands.shortUnderMinutes() * 60) {
            return ClipLength.SHORT;
        }
        return span <= bands.longOverMinutes() * 60 ? ClipLength.MEDIUM : ClipLength.LONG;
    }
}

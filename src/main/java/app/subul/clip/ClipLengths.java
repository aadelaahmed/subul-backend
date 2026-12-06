package app.subul.clip;

import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

/**
 * Works out whether a clip is short, medium or long, so nobody has to choose it.
 * <p>
 * A Short, TikTok or Reel link is short. Otherwise the span is the end time (or, without one, the video's
 * length) minus the start: under {@code shortUnderMinutes} is short, up to {@code longOverMinutes} (included)
 * is medium, longer is long ({@link ClipLengthProperties}). Null when the span can't be known: no end time
 * and a site that does not tell us the video's length (Facebook, SoundCloud, Spotify...). The admin then
 * picks it while reviewing. Migrations V3 and V4 use the same rule in SQL.
 */
@Component
public class ClipLengths {

    /** Short-form links: YouTube Shorts, TikTok, Instagram Reels, Facebook Reels. */
    static final Pattern SHORT_FORM = Pattern.compile(
            "(^|//|\\.)(youtube\\.com/shorts/|tiktok\\.com/|instagram\\.com/([^/?#]+/)?reels?/"
                    + "|instagr\\.am/([^/?#]+/)?reels?/|facebook\\.com/reel/)",
            Pattern.CASE_INSENSITIVE);

    private final ClipLengthProperties bands;

    public ClipLengths(ClipLengthProperties bands) {
        this.bands = bands;
    }

    /**
     * @param durationSec the video's length, if known
     * @param urls        the links to look at for a short-form address (the one a person sent and the clean one)
     */
    public String compute(Integer durationSec, int startSec, Integer endSec, String... urls) {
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

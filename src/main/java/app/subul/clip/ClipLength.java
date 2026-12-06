package app.subul.clip;

import java.util.Set;
import java.util.regex.Pattern;

import app.subul.common.ApiException;

/**
 * Whether a clip is short (a few minutes, or a Short, Reel or TikTok) or long (a lesson or an episode).
 * <p>
 * People choose it when they suggest a clip and admins can change it; {@link #guess} only fills the
 * choice in when nobody gave one, e.g. for clips that existed before the flag (see V3 migration).
 */
public final class ClipLength {

    public static final String SHORT = "short";
    public static final String LONG = "long";
    public static final Set<String> VALUES = Set.of(SHORT, LONG);

    /** Up to this many seconds counts as short: the most YouTube allows for a Short. */
    public static final int SHORT_MAX_SEC = 180;

    /**
     * Links to formats that are short by nature. The same expression is in V3__clip_length.sql, so old
     * rows and new ones are guessed alike. A dot, "//" or the start must come before the site name, so
     * "notyoutube.com" does not match.
     */
    private static final Pattern SHORT_FORM_LINK = Pattern.compile(
            "(^|//|\\.)(youtube\\.com/shorts/|tiktok\\.com/|instagram\\.com/([^/?#]+/)?reels?/"
                    + "|instagr\\.am/([^/?#]+/)?reels?/|facebook\\.com/reel/)",
            Pattern.CASE_INSENSITIVE);

    private ClipLength() {
    }

    /** True for a YouTube Short, a TikTok, an Instagram Reel or a Facebook Reel. */
    public static boolean isShortFormLink(String url) {
        return url != null && SHORT_FORM_LINK.matcher(url.strip()).find();
    }

    /**
     * The best guess when nobody chose: short-form links are short; otherwise the clip is short when we
     * know it lasts {@value #SHORT_MAX_SEC} seconds or less. Unknown length counts as long.
     *
     * @param endSec           the clip's end, or null for "to the end of the video"
     * @param videoDurationSec the whole video's length if known, used when endSec is null
     */
    public static String guess(String url, Integer startSec, Integer endSec, Integer videoDurationSec) {
        if (isShortFormLink(url)) {
            return SHORT;
        }
        int start = startSec == null ? 0 : startSec;
        Integer end = endSec != null ? endSec : videoDurationSec;
        return end != null && end - start <= SHORT_MAX_SEC ? SHORT : LONG;
    }

    /** Null stays null (not given); anything else must be "short" or "long". */
    public static String parse(String value, String field) {
        if (value == null) {
            return null;
        }
        String v = value.strip();
        if (!VALUES.contains(v)) {
            throw ApiException.badRequest(field, field + " must be short or long");
        }
        return v;
    }
}

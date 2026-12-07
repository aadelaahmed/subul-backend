package app.subul.domain.catalog;

import java.net.URI;
import java.net.URISyntaxException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns whatever link a person pastes into a {@link VideoRef}.
 * <p>
 * Every YouTube form (watch, youtu.be, shorts, live, embed, mobile, music, nocookie) maps to the same
 * {@code youtube:<id>} key, which is what lets duplicate suggestions be grouped and lets the
 * {@code videos} table keep one row per video. Pure Java on purpose: no Spring, easy to unit test.
 */
public final class VideoLinkParser {

    private static final Pattern YOUTUBE_ID = Pattern.compile("[A-Za-z0-9_-]{11}");
    private static final Pattern HMS = Pattern.compile("^(?:(\\d+)h)?(?:(\\d+)m)?(?:(\\d+)s?)?$");
    /** {@code 1:30} or {@code 1:02:03}, as people type times. */
    private static final Pattern CLOCK = Pattern.compile("^(?:(\\d+):)?(\\d{1,2}):(\\d{2})$");
    private static final Set<String> YOUTUBE_HOSTS = Set.of(
            "youtube.com", "m.youtube.com", "music.youtube.com", "youtube-nocookie.com");
    private static final Set<String> PATH_ID_PREFIXES = Set.of("shorts", "live", "embed", "v", "e");
    /** Share and tracking parameters that never change which video a link points to. */
    private static final Set<String> TRACKING_PARAMS =
            Set.of("si", "feature", "fbclid", "gclid", "pp", "igsh", "igshid", "mibextid");
    /** Extra share parameters that only mean "tracking" on one site (elsewhere they may matter). */
    private static final Map<String, Set<String>> SITE_TRACKING_PARAMS = Map.of(
            "x.com", Set.of("s", "ref_src", "ref_url"),
            "tiktok.com", Set.of("_r", "_t", "is_from_webapp", "sender_device", "sender_web_id", "is_copy_url",
                    "refer"),
            "facebook.com", Set.of("rdid", "sfnsn", "ref", "__tn__"));
    /** Other names of the same site, so both forms of a link get one key. */
    private static final Map<String, String> HOST_ALIASES = Map.ofEntries(
            Map.entry("twitter.com", "x.com"),
            Map.entry("mobile.twitter.com", "x.com"),
            Map.entry("m.twitter.com", "x.com"),
            Map.entry("mobile.x.com", "x.com"),
            Map.entry("m.facebook.com", "facebook.com"),
            Map.entry("web.facebook.com", "facebook.com"),
            Map.entry("mbasic.facebook.com", "facebook.com"),
            Map.entry("touch.facebook.com", "facebook.com"),
            Map.entry("fb.com", "facebook.com"),
            Map.entry("m.instagram.com", "instagram.com"),
            Map.entry("instagr.am", "instagram.com"),
            Map.entry("m.tiktok.com", "tiktok.com"),
            Map.entry("m.soundcloud.com", "soundcloud.com"));
    /** Spotify's language prefix, e.g. {@code /intl-ar/episode/X}: the same episode as {@code /episode/X}. */
    private static final Pattern SPOTIFY_LOCALE = Pattern.compile("^/intl-[a-z]{2}(?:-[a-z]{2})?(/.*)$");
    /** Instagram post paths: {@code /reel/ID}, {@code /reels/ID}, {@code /p/ID}, optionally after {@code /<user>}. */
    private static final Pattern INSTAGRAM_POST = Pattern.compile("^(?:/[^/]+)?/(reels?|p)/([^/]+)/?$");

    private VideoLinkParser() {
    }

    /** Parses a link, or returns empty if it is not an http(s) URL we can work with. */
    public static Optional<VideoRef> parse(String input) {
        if (input == null || input.isBlank()) {
            return Optional.empty();
        }
        String trimmed = input.strip();
        if (!trimmed.contains("://")) {
            trimmed = "https://" + trimmed;
        }
        URI uri;
        try {
            uri = new URI(trimmed);
        } catch (URISyntaxException e) {
            return Optional.empty();
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!scheme.equals("http") && !scheme.equals("https")) {
            return Optional.empty();
        }
        String host = uri.getHost();
        // A real domain has a dot. Without this, a plain word like "hello" would become https://hello.
        if (host == null || host.isBlank() || !host.contains(".") || host.startsWith(".") || host.endsWith(".")) {
            return Optional.empty();
        }
        host = host.toLowerCase(Locale.ROOT);
        if (host.startsWith("www.")) {
            host = host.substring(4);
        }
        List<String[]> query = queryParams(uri.getRawQuery());
        Integer start = startTime(query, uri.getRawFragment());

        String youtubeId = youtubeId(host, uri.getRawPath(), query);
        if (youtubeId != null) {
            // music.youtube.com stays itself (an audio site); every other YouTube form is youtube.com.
            String site = host.equals("music.youtube.com") ? host : "youtube.com";
            return Optional.of(new VideoRef(VideoRef.YOUTUBE, youtubeId,
                    "https://www.youtube.com/watch?v=" + youtubeId, start, site));
        }
        String normalized = normalizeOther(host, uri.getRawPath(), query);
        return Optional.of(new VideoRef(VideoRef.OTHER, normalized, normalized, start,
                HOST_ALIASES.getOrDefault(host, host)));
    }

    private static String youtubeId(String host, String rawPath, List<String[]> query) {
        String path = rawPath == null ? "" : rawPath;
        String candidate = null;
        if (host.equals("youtu.be")) {
            candidate = firstSegment(path);
        } else if (YOUTUBE_HOSTS.contains(host)) {
            List<String> segments = segments(path);
            if (!segments.isEmpty() && segments.get(0).equals("watch")) {
                candidate = param(query, "v");
            } else if (segments.size() >= 2 && PATH_ID_PREFIXES.contains(segments.get(0))) {
                candidate = segments.get(1);
            } else if (segments.isEmpty() || segments.get(0).isEmpty()) {
                candidate = param(query, "v");
            }
        }
        return candidate != null && YOUTUBE_ID.matcher(candidate).matches() ? candidate : null;
    }

    /**
     * Lower-case host without "www." (and with known aliases unified, e.g. twitter.com -> x.com), no
     * fragment, no tracking or time params, parameters sorted, no trailing slash.
     */
    private static String normalizeOther(String rawHost, String rawPath, List<String[]> query) {
        String host = HOST_ALIASES.getOrDefault(rawHost, rawHost);
        Set<String> siteTracking = SITE_TRACKING_PARAMS.getOrDefault(host, Set.of());
        StringBuilder sb = new StringBuilder("https://").append(host);
        String path = rawPath == null ? "" : rawPath;
        while (path.length() > 1 && path.endsWith("/")) {
            path = path.substring(0, path.length() - 1);
        }
        if (host.equals("open.spotify.com")) {
            Matcher locale = SPOTIFY_LOCALE.matcher(path);
            if (locale.matches()) {
                path = locale.group(1);
            }
        }
        if (host.equals("instagram.com")) {
            // One post, several addresses: /reels/X, /<user>/reel/X and /reel/X are the same reel.
            Matcher post = INSTAGRAM_POST.matcher(path);
            if (post.matches()) {
                String kind = post.group(1).equals("p") ? "p" : "reel";
                path = "/" + kind + "/" + post.group(2);
            }
        }
        if (!path.equals("/")) {
            sb.append(path);
        }
        List<String> kept = new ArrayList<>();
        for (String[] kv : query) {
            String name = kv[0].toLowerCase(Locale.ROOT);
            if (name.startsWith("utm_") || TRACKING_PARAMS.contains(name) || siteTracking.contains(name)
                    || name.equals("t") || name.equals("start")) {
                continue;
            }
            kept.add(kv[1] == null ? kv[0] : kv[0] + "=" + kv[1]);
        }
        kept.sort(Comparator.naturalOrder()); // ?a=1&b=2 and ?b=2&a=1 are the same video
        if (!kept.isEmpty()) {
            sb.append('?').append(String.join("&", kept));
        }
        return sb.toString();
    }

    /** Reads {@code t=90}, {@code t=90s}, {@code t=1h2m3s}, {@code t=1:30}, {@code start=90} or {@code #t=90}. */
    private static Integer startTime(List<String[]> query, String fragment) {
        String value = param(query, "t");
        if (value == null) {
            value = param(query, "start");
        }
        if (value == null && fragment != null && fragment.startsWith("t=")) {
            value = fragment.substring(2);
        }
        return value == null ? null : parseSeconds(value);
    }

    static Integer parseSeconds(String rawValue) {
        String value;
        try {
            value = URLDecoder.decode(rawValue, StandardCharsets.UTF_8).strip().toLowerCase(Locale.ROOT);
        } catch (IllegalArgumentException e) {
            return null;
        }
        Matcher clock = CLOCK.matcher(value);
        if (clock.matches()) {
            long total = (clock.group(1) == null ? 0 : Long.parseLong(clock.group(1)) * 3600)
                    + Long.parseLong(clock.group(2)) * 60 + Long.parseLong(clock.group(3));
            return total > 0 && total < Integer.MAX_VALUE ? (int) total : null;
        }
        Matcher m = HMS.matcher(value);
        if (!m.matches() || value.isBlank()) {
            return null;
        }
        long total = 0;
        if (m.group(1) != null) {
            total += Long.parseLong(m.group(1)) * 3600;
        }
        if (m.group(2) != null) {
            total += Long.parseLong(m.group(2)) * 60;
        }
        if (m.group(3) != null) {
            total += Long.parseLong(m.group(3));
        }
        return total > 0 && total < Integer.MAX_VALUE ? (int) total : null;
    }

    private static List<String[]> queryParams(String rawQuery) {
        List<String[]> result = new ArrayList<>();
        if (rawQuery == null || rawQuery.isEmpty()) {
            return result;
        }
        for (String pair : rawQuery.split("&")) {
            if (pair.isEmpty()) {
                continue;
            }
            int eq = pair.indexOf('=');
            result.add(eq < 0 ? new String[] {pair, null} : new String[] {pair.substring(0, eq), pair.substring(eq + 1)});
        }
        return result;
    }

    private static String param(List<String[]> query, String name) {
        for (String[] kv : query) {
            if (kv[0].equals(name) && kv[1] != null && !kv[1].isEmpty()) {
                return kv[1];
            }
        }
        return null;
    }

    private static List<String> segments(String path) {
        List<String> result = new ArrayList<>();
        for (String s : path.split("/")) {
            if (!s.isEmpty()) {
                result.add(s);
            }
        }
        return result;
    }

    private static String firstSegment(String path) {
        List<String> segments = segments(path);
        return segments.isEmpty() ? null : segments.get(0);
    }
}

package app.subul.domain.catalog;

import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Which sites' links are accepted, and whether a site's links are for watching (video) or for listening (audio).
 * The two lists are server settings ({@code app.videos.allowed-hosts} and {@code app.videos.audio-hosts}), so a new
 * site needs no code change and no app release.
 * <p>
 * An entry covers its site and its subdomains ("facebook.com" covers web.facebook.com, and fb.watch, a short-link
 * domain of the site). When a link matches entries in both lists, the most specific entry decides: with
 * "youtube.com" for video and "music.youtube.com" for audio, YouTube Music links are audio and every other YouTube
 * link is video. A site in both lists can be either. "*" (or an empty list) stands for every other site.
 */
public final class LinkSites {

    /** What a link is for. A clip has at most one link of each kind, and at least one link. */
    public enum Kind {
        VIDEO, AUDIO;

        /** The request field a link of this kind arrives in, and that its errors are reported on. */
        public String field() {
            return this == VIDEO ? "url" : "audioUrl";
        }

        /** As the API writes it: "video" or "audio". */
        public String value() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** Short-link domains that belong to a site, so allowing the site allows them too. */
    private static final Map<String, String> SITE_OF = Map.of(
            "youtu.be", "youtube.com",
            "fb.watch", "facebook.com",
            "spotify.link", "spotify.com");

    /** Sites the app has an Arabic name for, most specific first: (domain, short name the app knows). */
    private static final List<Map.Entry<String, String>> NAMES = List.of(
            Map.entry("music.youtube.com", "youtube-music"),
            Map.entry("youtube.com", "youtube"),
            Map.entry("soundcloud.com", "soundcloud"),
            Map.entry("spotify.com", "spotify"),
            Map.entry("podcasts.apple.com", "apple-podcasts"),
            Map.entry("anghami.com", "anghami"),
            Map.entry("facebook.com", "facebook"),
            Map.entry("instagram.com", "instagram"),
            Map.entry("tiktok.com", "tiktok"),
            Map.entry("x.com", "x"),
            Map.entry("vimeo.com", "vimeo"));

    private final List<String> video;
    private final List<String> audio;

    public LinkSites(List<String> videoHosts, List<String> audioHosts) {
        this.video = normalize(videoHosts);
        this.audio = normalize(audioHosts);
    }

    /** The video sites as set; {@code ["*"]} when any site is accepted. */
    public List<String> videoHosts() {
        return video.isEmpty() ? List.of("*") : video;
    }

    /** The audio sites as set; {@code ["*"]} when any site is accepted. */
    public List<String> audioHosts() {
        return audio.isEmpty() ? List.of("*") : audio;
    }

    /** What a link on this site can be: video, audio, both, or nothing (the site is in neither list). */
    public Set<Kind> kindsOf(String host) {
        String site = siteOf(host);
        int v = specificity(site, video);
        int a = specificity(site, audio);
        if (v < 0 && a < 0) {
            return Set.of();
        }
        if (v == a) {
            return EnumSet.allOf(Kind.class);
        }
        return EnumSet.of(v > a ? Kind.VIDEO : Kind.AUDIO);
    }

    /** The site behind a host: lower-case, without "www.", and fb.watch is facebook.com. */
    public static String siteOf(String host) {
        String h = host == null ? "" : host.strip().toLowerCase(Locale.ROOT);
        if (h.startsWith("www.")) {
            h = h.substring(4);
        }
        return SITE_OF.getOrDefault(h, h);
    }

    /**
     * The short name of a link's site, which the app says in words (its buttons only show watch or listen): youtube,
     * youtube-music, soundcloud, spotify, apple-podcasts, anghami, facebook, instagram, tiktok, x or vimeo. Any other
     * site gives its domain (e.g. example.com), which the app does not name. A YouTube link used as audio opens in
     * YouTube Music.
     */
    public static String siteName(String platform, String url, Kind kind) {
        if (VideoRef.YOUTUBE.equals(platform)) {
            return kind == Kind.AUDIO ? "youtube-music" : "youtube";
        }
        String site = siteOf(hostOf(url));
        for (Map.Entry<String, String> e : NAMES) {
            if (covers(e.getKey(), site)) {
                return e.getValue();
            }
        }
        return site;
    }

    /** -1: no entry covers the site; otherwise the length of the longest entry that does ("*" or none: 0). */
    private static int specificity(String site, List<String> entries) {
        int best = entries.isEmpty() || entries.contains("*") ? 0 : -1;
        for (String entry : entries) {
            if (!entry.equals("*") && covers(entry, site)) {
                best = Math.max(best, entry.length());
            }
        }
        return best;
    }

    private static boolean covers(String entry, String site) {
        return site.equals(entry) || site.endsWith("." + entry);
    }

    private static List<String> normalize(List<String> hosts) {
        return hosts == null ? List.of() : hosts.stream()
                .map(h -> h == null ? "" : h.strip().toLowerCase(Locale.ROOT))
                .map(h -> h.startsWith("www.") ? h.substring(4) : h)
                .filter(h -> !h.isEmpty())
                .distinct()
                .toList();
    }

    private static String hostOf(String url) {
        if (url == null) {
            return "";
        }
        try {
            String host = java.net.URI.create(url).getHost();
            return host == null ? "" : host;
        } catch (IllegalArgumentException e) {
            return "";
        }
    }
}

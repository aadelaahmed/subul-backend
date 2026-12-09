package app.subul.infrastructure.linkpicture;

import java.io.IOException;
import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import app.subul.application.catalog.LinkPreviewClient;
import app.subul.domain.catalog.VideoMetadata;

/**
 * The title, author and length of a TikTok, Instagram or Facebook link, read with yt-dlp (doc 41), so the admin need
 * not type the title (it stays editable). Their own previews give no title any more. Runs with the same settings as
 * the pictures ({@code app.link-pictures}: off means never run). The picture is not taken here: those addresses
 * expire, so {@link YtDlpLinkPictureFetcher} keeps a copy after the clip is saved.
 * <p>
 * Asked while the admin waits (the clip editor, the review page), so it stops sooner than the picture job.
 */
@Component
public class YtDlpLinkPreviewClient implements LinkPreviewClient {

    private static final Logger log = LoggerFactory.getLogger(YtDlpLinkPreviewClient.class);

    /** The longest the admin waits for a title. */
    static final Duration MAX_WAIT = Duration.ofSeconds(20);

    private final LinkPictureProperties config;
    private final CommandRunner runner;

    @Autowired
    public YtDlpLinkPreviewClient(LinkPictureProperties config) {
        this(config, CommandRunner.PROCESS);
    }

    /** Tests pass a fake runner. */
    YtDlpLinkPreviewClient(LinkPictureProperties config, CommandRunner runner) {
        this.config = config;
        this.runner = runner;
    }

    /** One value per line, in this order; yt-dlp prints NA for a field the post lacks. The link is last, after "--". */
    List<String> command(String url) {
        List<String> c = new ArrayList<>();
        c.add(config.ytDlp());
        c.addAll(List.of("--skip-download", "--no-playlist", "--no-warnings", "--no-cache-dir", "--no-config",
                "--socket-timeout", "15", "--print", "%(title)s", "--print", "%(uploader)s", "--print", "%(duration)s",
                "--", url));
        return c;
    }

    @Override
    public Optional<VideoMetadata> fetch(String url) {
        if (!config.enabled() || !isAsked(url)) {
            return Optional.empty();
        }
        try {
            Duration wait = config.timeout().compareTo(MAX_WAIT) < 0 ? config.timeout() : MAX_WAIT;
            CommandRunner.Output out = runner.run(command(url), wait);
            if (out.exitCode() != 0) {
                log.info("yt-dlp gave no title for {} (exit {})", url, out.exitCode());
                return Optional.empty();
            }
            List<String> lines = out.stdout().strip().lines().map(String::strip).toList();
            if (lines.size() < 3) {
                return Optional.empty();
            }
            // A caption may run over several lines: everything before the last two (author, length) is the title.
            String title = value(String.join(" ", lines.subList(0, lines.size() - 2)));
            String author = value(lines.get(lines.size() - 2));
            Integer seconds = seconds(lines.get(lines.size() - 1));
            if (title == null && author == null && seconds == null) {
                return Optional.empty();
            }
            return Optional.of(new VideoMetadata(title == null ? null : shorten(title), author, seconds, null));
        } catch (IOException e) {
            log.info("Cannot start {}: {}", config.ytDlp(), e.getMessage());
            return Optional.empty();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        }
    }

    /** TikTok, Instagram and Facebook (fb.watch too): the sites whose previews give no title. */
    static boolean isAsked(String url) {
        String host;
        try {
            host = url == null ? null : URI.create(url).getHost();
        } catch (IllegalArgumentException e) {
            return false;
        }
        if (host == null || !YtDlpLinkPictureFetcher.isHttp(url)) {
            return false;
        }
        host = host.toLowerCase(Locale.ROOT);
        for (String site : List.of("tiktok.com", "instagram.com", "facebook.com", "fb.watch")) {
            if (host.equals(site) || host.endsWith("." + site)) {
                return true;
            }
        }
        return false;
    }

    private static String value(String s) {
        return s == null || s.isBlank() || s.equals("NA") ? null : s;
    }

    private static Integer seconds(String s) {
        try {
            double d = Double.parseDouble(s);
            return d > 0 ? (int) Math.round(d) : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** A post's caption can be long; the clip title field takes 200 characters. */
    private static String shorten(String title) {
        String one = title.replaceAll("\\s+", " ").strip();
        return one.length() <= 200 ? one : one.substring(0, 199).strip() + "…";
    }
}

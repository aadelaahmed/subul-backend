package app.subul.infrastructure.linkpicture;

import java.io.IOException;
import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import app.subul.application.catalog.LinkPictureFetcher;

/**
 * {@link LinkPictureFetcher} with yt-dlp (https://github.com/yt-dlp/yt-dlp, public domain): it reads a public TikTok,
 * Instagram or Facebook post and prints its picture's address ({@code --print thumbnail}), which is downloaded at once
 * because those addresses are signed and expire within days. Nothing is downloaded but the picture.
 * <p>
 * Sites change their pages often; a newer yt-dlp usually follows within days. The Docker image takes the latest
 * yt-dlp each time it is built, so redeploying updates it. Instagram and Facebook often refuse servers that are not
 * logged in: those links then give no picture and the admin can add one.
 */
@Component
public class YtDlpLinkPictureFetcher implements LinkPictureFetcher {

    private static final Logger log = LoggerFactory.getLogger(YtDlpLinkPictureFetcher.class);

    /** A picture larger than this is not a thumbnail. */
    static final int MAX_DOWNLOAD_BYTES = 10 * 1024 * 1024;

    private final LinkPictureProperties config;
    private final CommandRunner runner;
    private final RestClient http;

    @Autowired
    public YtDlpLinkPictureFetcher(LinkPictureProperties config) {
        this(config, CommandRunner.PROCESS, RestClient.builder().requestFactory(timeouts()));
    }

    /** Tests pass a fake runner and a builder bound to a mock server. */
    YtDlpLinkPictureFetcher(LinkPictureProperties config, CommandRunner runner, RestClient.Builder builder) {
        this.config = config;
        this.runner = runner;
        this.http = builder.build();
    }

    private static SimpleClientHttpRequestFactory timeouts() {
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(Duration.ofSeconds(5));
        f.setReadTimeout(Duration.ofSeconds(15));
        return f;
    }

    /** The command, each argument on its own (no shell), the link last after "--" so it can never be an option. */
    List<String> command(String url) {
        List<String> c = new ArrayList<>();
        c.add(config.ytDlp());
        c.addAll(List.of("--skip-download", "--no-playlist", "--no-warnings", "--no-cache-dir", "--no-config",
                "--socket-timeout", "15", "--print", "thumbnail", "--", url));
        return c;
    }

    @Override
    public Result fetch(String url) {
        if (!config.enabled()) {
            return new Unavailable("app.link-pictures.enabled is false");
        }
        if (!isHttp(url)) {
            return new NoPicture("not an http(s) link");
        }
        CommandRunner.Output out;
        try {
            out = runner.run(command(url), config.timeout());
        } catch (IOException e) {
            return new Unavailable("cannot start " + config.ytDlp() + ": " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new Unavailable("interrupted");
        }
        if (out.exitCode() != 0) {
            return new NoPicture(out.exitCode() == -1 ? "yt-dlp took too long" : "yt-dlp: " + lastLine(out.stderr()));
        }
        String picture = out.stdout().lines().map(String::strip).filter(YtDlpLinkPictureFetcher::isHttp)
                .reduce((first, second) -> second).orElse(null);
        if (picture == null) {
            return new NoPicture("the post has no picture");
        }
        return download(picture);
    }

    private Result download(String picture) {
        try {
            byte[] bytes = http.get().uri(URI.create(picture))
                    .header("User-Agent", "Mozilla/5.0 (compatible; Subul)")
                    .retrieve()
                    .body(byte[].class);
            if (bytes == null || bytes.length == 0) {
                return new NoPicture("the picture was empty");
            }
            if (bytes.length > MAX_DOWNLOAD_BYTES) {
                return new NoPicture("the picture was larger than 10 MB");
            }
            return new Picture(bytes);
        } catch (RestClientException | IllegalArgumentException e) {
            log.debug("Picture download failed: {}", e.getMessage());
            return new NoPicture("download failed: " + e.getMessage());
        }
    }

    static boolean isHttp(String s) {
        if (s == null) {
            return false;
        }
        String lower = s.toLowerCase(Locale.ROOT);
        return lower.startsWith("https://") || lower.startsWith("http://");
    }

    private static String lastLine(String text) {
        String last = text == null ? "" : text.strip().lines().reduce((a, b) -> b).orElse("");
        return last.length() > 300 ? last.substring(0, 300) : last;
    }
}

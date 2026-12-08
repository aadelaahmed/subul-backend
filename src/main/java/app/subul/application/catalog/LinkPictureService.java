package app.subul.application.catalog;

import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import app.subul.domain.DomainException;

/**
 * Pictures for TikTok, Instagram and Facebook links (NEXT-TASKS N12, doc 38). Their link previews give no picture
 * since 2025-2026, and the picture links their pages carry expire within days. So once a clip uses such a link, the
 * server fetches its picture ({@link LinkPictureFetcher}: yt-dlp), keeps a small JPEG of it ({@link PictureCodec}) and
 * every clip with that link shows it. Adel chose this (8 Dec 2026), knowing it reads the sites' pages, which their
 * terms do not allow: once per link, a few at a time.
 * <p>
 * A link that gives no picture is tried again later, {@value #MAX_TRIES} times at most; the admin can always give a
 * clip its own picture ({@link ClipPictureService}).
 */
@Service
public class LinkPictureService {

    /** The sites whose links get their picture this way (each covers its subdomains: vm.tiktok.com, m.facebook.com). */
    public static final List<String> HOSTS = List.of("tiktok.com", "instagram.com", "facebook.com", "fb.watch");

    static final int MAX_TRIES = 3;
    static final Duration RETRY_AFTER = Duration.ofHours(12);

    /** Links handled in one run: yt-dlp takes a few seconds each; the rest wait for the next run. */
    static final int BATCH = 10;

    private final VideoPictureRepository pictures;
    private final LinkPictureFetcher fetcher;
    private final PictureCodec codec;
    private final Clock clock;
    private final AtomicBoolean running = new AtomicBoolean();

    public LinkPictureService(VideoPictureRepository pictures, LinkPictureFetcher fetcher, PictureCodec codec,
                              Clock clock) {
        this.pictures = pictures;
        this.fetcher = fetcher;
        this.codec = codec;
        this.clock = clock;
    }

    /** Whether this link (a stored url) gets its picture fetched. */
    public static boolean wantsUrl(String url) {
        try {
            return url != null && wants(java.net.URI.create(url.strip()).getHost());
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /** Whether a link on this host gets its picture fetched. */
    public static boolean wants(String host) {
        if (host == null) {
            return false;
        }
        String h = host.toLowerCase(Locale.ROOT);
        return HOSTS.stream().anyMatch(site -> h.equals(site) || h.endsWith("." + site));
    }

    /**
     * What a run did, for the log: pictures kept, links without one ("id url: why"), and why nothing could run at all
     * (yt-dlp missing or turned off; null when it could).
     */
    public record Run(int kept, List<String> failed, String unavailable) {

        static final Run SKIPPED = new Run(0, List.of(), null);
    }

    /**
     * Fetches the pictures that are wanted (links in clips, without a picture, due for a try). Never two runs at once:
     * a run already going returns at once. Not one transaction: each picture is saved as soon as it arrives.
     */
    public Run fetchWanted() {
        if (!running.compareAndSet(false, true)) {
            return Run.SKIPPED;
        }
        try {
            OffsetDateTime now = now();
            List<VideoPictureRepository.Wanted> wanted = pictures.wanted(HOSTS, MAX_TRIES, now.minus(RETRY_AFTER), BATCH);
            int kept = 0;
            List<String> failed = new ArrayList<>();
            for (VideoPictureRepository.Wanted link : wanted) {
                LinkPictureFetcher.Result result = fetcher.fetch(link.url());
                if (result instanceof LinkPictureFetcher.Unavailable u) {
                    // not the links' fault: nothing is counted, the next run tries again
                    return new Run(kept, failed, u.why());
                }
                if (result instanceof LinkPictureFetcher.Picture p && keep(link.videoId(), p.bytes())) {
                    kept++;
                    continue;
                }
                String why = result instanceof LinkPictureFetcher.NoPicture n ? n.why() : "not a picture we can read";
                failed.add(link.videoId() + " " + link.url() + ": " + why);
                pictures.markTried(link.videoId(), now());
            }
            return new Run(kept, failed, null);
        } finally {
            running.set(false);
        }
    }

    private boolean keep(long videoId, byte[] bytes) {
        return codec.toJpeg(bytes, StoredPicture.MAX_SIDE)
                .map(jpeg -> {
                    pictures.save(videoId, jpeg.bytes(), jpeg.width(), jpeg.height(), now());
                    return true;
                })
                .orElse(false);
    }

    /** The picture to serve. 404 when the link has none (or does not exist). */
    @Transactional(readOnly = true)
    public StoredPicture get(long videoId) {
        return pictures.find(videoId).orElseThrow(() -> DomainException.notFound("Picture of video " + videoId));
    }

    private OffsetDateTime now() {
        return OffsetDateTime.now(clock).withOffsetSameInstant(ZoneOffset.UTC);
    }
}

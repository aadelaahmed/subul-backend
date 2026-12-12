package app.subul.application.submission;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import app.subul.application.account.UserRepository;
import app.subul.application.catalog.BabRepository;
import app.subul.application.catalog.ClipService;
import app.subul.application.catalog.VideoService;
import app.subul.application.shared.Cursor;
import app.subul.application.shared.Page;
import app.subul.domain.DomainException;
import app.subul.domain.catalog.Bab;
import app.subul.domain.catalog.ClipLength;
import app.subul.domain.catalog.ClipLengths;
import app.subul.domain.catalog.LinkSites.Kind;
import app.subul.domain.catalog.Playlists;
import app.subul.domain.catalog.Video;
import app.subul.domain.catalog.VideoRef;
import app.subul.domain.submission.ExistingClip;
import app.subul.domain.submission.Submission;

@Service
public class SubmissionService {

    static final Set<String> STATUSES = Submission.STATUSES;

    private final SubmissionRepository submissions;
    private final UserRepository users;
    private final BabRepository babs;
    private final ClipService clips;
    private final VideoService videos;
    private final ClipLengths lengths;
    private final SubmissionSettings config;
    private final Clock clock;
    private final PersonalPushes pushes;

    public SubmissionService(SubmissionRepository submissions, UserRepository users, BabRepository babs,
                             ClipService clips, VideoService videos, ClipLengths lengths, SubmissionSettings config,
                             Clock clock, PersonalPushes pushes) {
        this.submissions = submissions;
        this.users = users;
        this.babs = babs;
        this.clips = clips;
        this.videos = videos;
        this.lengths = lengths;
        this.config = config;
        this.clock = clock;
        this.pushes = pushes;
    }

    // ---------- Users ----------

    /**
     * What the user sends: a video link ({@code url}), an audio link ({@code audioUrl}), or both; at least one.
     * Short, medium or long is not theirs to choose: the server computes it.
     */
    public record NewSubmission(String url, String audioUrl, long babId, Integer startSec, Integer endSec,
                                String reason, String title) {

        /** Without a title (N17: optional). */
        public NewSubmission(String url, String audioUrl, long babId, Integer startSec, Integer endSec, String reason) {
            this(url, audioUrl, babId, startSec, endSec, reason, null);
        }
    }

    /** A suggestion's fields after the checks: links and their keys, times, length, reason. */
    private record Checked(String url, String videoKey, String audioUrl, String audioKey, long babId, Integer start,
                           Integer end, String length, String reason, String title) {
    }

    /** The same checks for a new suggestion and an edited one (400 on the field at fault). Creates nothing. */
    private Checked check(NewSubmission s) {
        String url = blankToNull(s.url());
        String audioUrl = blankToNull(s.audioUrl());
        if (url == null && audioUrl == null) {
            throw DomainException.invalid("url", "Send a video link (url) or an audio link (audioUrl)");
        }
        VideoRef videoRef = url == null ? null : checked(url, Kind.VIDEO);
        VideoRef audioRef = audioUrl == null ? null : checked(audioUrl, Kind.AUDIO);
        babs.findById(s.babId())
                .filter(Bab::published)
                .orElseThrow(() -> DomainException.invalid("babId", "Unknown bab " + s.babId()));
        // If the person pasted a link with &t=..., use it as the start unless they gave one (video link first).
        Integer start = s.startSec() != null ? s.startSec()
                : videoRef != null && videoRef.startSec() != null ? videoRef.startSec()
                : audioRef != null ? audioRef.startSec() : null;
        Integer end = s.endSec();
        if (Playlists.mainIsPlaylist(url, audioUrl)) {
            start = null;  // a whole playlist has no times (N17)
            end = null;
        }
        if (start != null && start < 0) {
            throw DomainException.invalid("startSec", "startSec must be 0 or more");
        }
        if (end != null && (end <= (start == null ? 0 : start))) {
            throw DomainException.invalid("endSec", "endSec must be after startSec");
        }
        // From what the user typed only (an end time, or a Shorts / Reel link): suggesting never calls
        // YouTube. Null otherwise: while reviewing, the admin opens the link, sets the end time, and the
        // length is computed from it (or the admin picks it).
        String length = lengths.compute(null, start == null ? 0 : start, end, url, audioUrl);
        return new Checked(url, videoRef == null ? null : videoRef.key(), audioUrl,
                audioRef == null ? null : audioRef.key(), s.babId(), start, end, length, blankToNull(s.reason()),
                blankToNull(s.title() == null ? null : s.title().strip()));
    }

    /** {@code reason} (why it fits the bab) is optional; blank is stored as none. */
    public Submission submit(long userId, NewSubmission s) {
        if (users.findById(userId).isEmpty()) {
            throw DomainException.unauthenticated("Your account no longer exists; please sign in again");
        }
        Checked c = check(s);
        OffsetDateTime now = now();
        if (submissions.countByUserSince(userId, now.minusDays(1)) >= config.maxPerDay()) {
            throw DomainException.limitReached(
                    "You can send up to " + config.maxPerDay() + " suggestions a day. Thank you, please try tomorrow.");
        }
        long id = submissions.insert(userId, c.url(), c.videoKey(), c.audioUrl(), c.audioKey(), c.babId(), c.start(),
                c.end(), c.length(), c.reason(), c.title(), now.plus(config.reviewWindow()));
        pushes.suggestionSent(id);  // the admins hear of it (N19)
        return submissions.findById(id).orElseThrow();
    }

    /**
     * The user changes a suggestion still waiting for review (doc 39): everything they sent can change, the same
     * checks apply, the daily limit does not, and the review window keeps its end. Its version goes up, so an admin
     * who opened the old one is stopped and shown the changes. Someone else's suggestion: 404; a decided or expired one: 409.
     */
    @Transactional
    public Submission edit(long userId, long id, NewSubmission s) {
        Submission current = submissions.findByIdForUpdate(id)
                .filter(r -> r.userId() == userId)
                .orElseThrow(() -> DomainException.notFound("Suggestion " + id));
        if (!Submission.PENDING.equals(current.status()) || !current.expiresAt().isAfter(now())) {
            throw DomainException.conflict("This suggestion was already reviewed (or expired): it can't be changed");
        }
        Checked c = check(s);
        submissions.update(id, c.url(), c.videoKey(), c.audioUrl(), c.audioKey(), c.babId(), c.start(), c.end(),
                c.length(), c.reason(), c.title(), now());
        return submissions.findById(id).orElseThrow();
    }

    public Page<Submission> mine(long userId, String cursor, Integer limit) {
        Cursor c = Cursor.decode(cursor);
        long beforeId = c == Cursor.START ? Long.MAX_VALUE : c.id();
        int size = Page.clampLimit(limit);
        return Page.of(submissions.pageForUser(userId, beforeId, size), size, r -> new Cursor(0, r.id()));
    }

    // ---------- Admin review ----------

    /** How many suggestions wait for review: the badge on the admin's screens. */
    public int pendingCount() {
        return submissions.countPending(now());
    }

    /**
     * Suggestions for the same link, shown together so the admin reads every reason at once. {@code videoKey} is
     * the group's key: the video link's, or the audio link's for suggestions with no video link. {@code existingClips}:
     * clips we already have with any of the group's links, video or audio.
     */
    public record ReviewGroup(String videoKey, int count, OffsetDateTime earliestExpiresAt,
                              List<ExistingClip> existingClips, List<Submission> items) {
    }

    public List<ReviewGroup> reviewQueue(String status) {
        if (!STATUSES.contains(status)) {
            throw DomainException.invalid("status", "status must be one of " + STATUSES);
        }
        List<Submission> rows = submissions.findByStatus(status, now(), 500);
        Map<String, List<Submission>> byLink = new LinkedHashMap<>();
        Set<String> allKeys = new HashSet<>();
        for (Submission r : rows) {
            byLink.computeIfAbsent(r.groupKey(), k -> new ArrayList<>()).add(r);
            allKeys.addAll(r.keys());
        }
        Map<String, List<ExistingClip>> existing = submissions.existingClipsFor(allKeys).stream()
                .collect(Collectors.groupingBy(ExistingClip::videoKey));

        List<ReviewGroup> groups = new ArrayList<>();
        byLink.forEach((key, items) -> {
            // A clip may share either link with any suggestion of the group: list each clip once.
            Map<Long, ExistingClip> clipsOfGroup = new LinkedHashMap<>();
            items.stream().flatMap(i -> i.keys().stream()).sorted()
                    .flatMap(k -> existing.getOrDefault(k, List.of()).stream())
                    .forEach(c -> clipsOfGroup.putIfAbsent(c.clipId(), c));
            groups.add(new ReviewGroup(key, items.size(),
                    items.stream().map(Submission::expiresAt).min(Comparator.naturalOrder()).orElse(null),
                    clipsOfGroup.values().stream().sorted(Comparator.comparingLong(ExistingClip::clipId)).toList(),
                    items));
        });
        // Pending: what runs out soonest first. Others: most recent first.
        Comparator<ReviewGroup> order = Submission.PENDING.equals(status)
                ? Comparator.comparing(ReviewGroup::earliestExpiresAt)
                : Comparator.comparing((ReviewGroup g) -> g.items().get(g.items().size() - 1).createdAt()).reversed();
        groups.sort(order);
        return groups;
    }

    /**
     * One suggestion in the review list (doc 39): its picture (the link's, as clips show it; null: Subul's own) and
     * how many suggestions in the list share its link (1: only this one).
     */
    public record ReviewRow(Submission submission, String picture, int sameLinkCount) {
    }

    /** One suggestion opened for review: as in the list, with the clips we already have from its links. */
    public record ReviewItem(Submission submission, String picture, int sameLinkCount, List<ExistingClip> existingClips) {
    }

    /** Every suggestion in one status, newest first, one row each (Adel, 8 Dec 2026). */
    public List<ReviewRow> reviewList(String status) {
        if (!STATUSES.contains(status)) {
            throw DomainException.invalid("status", "status must be one of " + STATUSES);
        }
        List<Submission> rows = submissions.listByStatus(status, now(), 500);
        Map<String, Long> sameLink = rows.stream().collect(Collectors.groupingBy(Submission::groupKey, Collectors.counting()));
        Map<String, String> pictures = videos.picturesByKey(rows.stream().flatMap(r -> r.keys().stream()).collect(Collectors.toSet()));
        return rows.stream()
                .map(r -> new ReviewRow(r, pictureOf(r, pictures), sameLink.get(r.groupKey()).intValue()))
                .toList();
    }

    /** One suggestion to review, in any status. 404 when it does not exist. */
    public ReviewItem reviewItem(long id) {
        Submission s = submissions.findById(id).orElseThrow(() -> DomainException.notFound("Suggestion " + id));
        int sameLink = submissions.countSameLink(s.groupKey(), s.status(), now());
        Map<Long, ExistingClip> existing = new LinkedHashMap<>();
        submissions.existingClipsFor(s.keys()).forEach(c -> existing.putIfAbsent(c.clipId(), c));
        return new ReviewItem(s, pictureOf(s, videos.picturesByKey(s.keys())), Math.max(sameLink, 1),
                List.copyOf(existing.values()));
    }

    private static String pictureOf(Submission s, Map<String, String> pictures) {
        String video = s.videoKey() == null ? null : pictures.get(s.videoKey());
        return video != null ? video : (s.audioKey() == null ? null : pictures.get(s.audioKey()));
    }

    /**
     * How the admin accepts a suggestion: either create a new clip from it, or attach it to a clip
     * we already have ({@code existingClipId}). Omitted times and abwab fall back to what the user sent.
     * length: the admin's pick; omitted, it is computed from the final times (required when it can't be).
     * An existing clip keeps its own length.
     * <p>
     * Links, {@code url} (video) and {@code audioUrl}: null keeps the one the user sent, blank drops it, a link
     * replaces it or adds the one the user did not send. At least one must remain. When attaching to a clip we
     * already have, a link of a kind that clip lacks is added to it; its own links are never replaced. That clip must
     * share a link with the suggestion, or (found by search, doc 41) lack every kind of link the suggestion brings.
     * {@code useVideoPicture} («استخدم صورة الفيديو») is for a new clip: null keeps it on.
     */
    public record Acceptance(Long existingClipId, String url, String audioUrl, String title, String summary,
                             Integer startSec, Integer endSec, String length, List<Long> babIds, Long sourceId,
                             String note, Boolean useVideoPicture) {

        /** An acceptance that leaves the new clip showing its link's picture. */
        public Acceptance(Long existingClipId, String url, String audioUrl, String title, String summary,
                          Integer startSec, Integer endSec, String length, List<Long> babIds, Long sourceId,
                          String note) {
            this(existingClipId, url, audioUrl, title, summary, startSec, endSec, length, babIds, sourceId, note, null);
        }
    }

    @Transactional
    public Submission accept(long id, long adminId, Acceptance a) {
        return accept(id, adminId, a, null);
    }

    /**
     * {@code version}: the suggestion's version the admin decided on (doc 39); a newer one (the user edited it since)
     * refuses the decision with 409 and {@code errors.version}, so the admin looks at the changes first. Null skips
     * the check (older apps).
     */
    @Transactional
    public Submission accept(long id, long adminId, Acceptance a, Integer version) {
        Submission s = lockPending(id, version);
        if ((a.babIds() == null || a.babIds().isEmpty()) && s.babId() == null) {
            throw DomainException.invalid("babIds", "The bab this was suggested for was deleted: choose one");
        }
        List<Long> babIds = a.babIds() == null || a.babIds().isEmpty() ? List.of(s.babId()) : a.babIds();
        String url = a.url() == null ? s.url() : blankToNull(a.url());
        String audioUrl = a.audioUrl() == null ? s.audioUrl() : blankToNull(a.audioUrl());
        if (url == null && audioUrl == null) {
            throw DomainException.invalid("url", "A clip needs a video link (url) or an audio link (audioUrl)");
        }
        // Both links are checked before any row is created.
        VideoRef videoRef = url == null ? null : checked(url, Kind.VIDEO);
        VideoRef audioRef = audioUrl == null ? null : checked(audioUrl, Kind.AUDIO);
        long clipId;
        if (a.existingClipId() != null) {
            ClipService.Links current = clips.links(a.existingClipId());  // 404 if it does not exist
            Set<String> clipKeys = new HashSet<>();
            for (Video v : new Video[] {current.video(), current.audio()}) {
                if (v != null) {
                    clipKeys.add(v.platform() + ":" + v.externalId());
                }
            }
            Set<String> ours = new HashSet<>(s.keys());
            for (VideoRef r : new VideoRef[] {videoRef, audioRef}) {
                if (r != null) {
                    ours.add(r.key());
                }
            }
            // No link in common: the admin found the clip by search (doc 41: the same episode under another link, a
            // SoundCloud episode of a YouTube clip). Allowed only when each of the suggestion's links fills a kind the clip
            // lacks, so no link is silently dropped.
            boolean fillsGaps = (videoRef == null || current.video() == null) && (audioRef == null || current.audio() == null);
            if (Collections.disjoint(clipKeys, ours) && !fillsGaps) {
                throw DomainException.invalid("existingClipId", "Clip " + a.existingClipId()
                        + " shares no link with this suggestion and already has a link of the same kind");
            }
            clips.addToBabs(a.existingClipId(), babIds);
            Video addVideo = current.video() == null && url != null ? videos.resolve(url, a.sourceId(), Kind.VIDEO) : null;
            Video addAudio = current.audio() == null && audioUrl != null
                    ? videos.resolve(audioUrl, a.sourceId(), Kind.AUDIO) : null;
            if (addVideo != null || addAudio != null) {
                clips.addMissingLinks(a.existingClipId(), new ClipService.Links(addVideo, addAudio));
            }
            clipId = a.existingClipId();
        } else {
            if (a.title() == null || a.title().isBlank()) {
                throw DomainException.invalid("title", "title is required when creating a new clip");
            }
            Video video = url == null ? null : videos.resolve(url, a.sourceId(), Kind.VIDEO);
            Video audio = audioUrl == null ? null : videos.resolve(audioUrl, a.sourceId(), Kind.AUDIO);
            int start = a.startSec() != null ? a.startSec() : (s.startSec() != null ? s.startSec() : 0);
            Integer end = a.endSec() != null ? a.endSec() : s.endSec();
            String picked = ClipLength.parse(a.length(), "length");
            clipId = clips.create(new ClipService.Links(video, audio),
                    new ClipService.ClipFields(start, end, a.title(), a.summary(), picked, true, babIds,
                            a.useVideoPicture()), adminId,
                    s.url(), s.audioUrl()).clip().id();
        }
        submissions.markAccepted(id, clipId, adminId, blankToNull(a.note()), now());
        pushes.suggestionAccepted(id);  // the person who suggested it hears of it (N19), once this is saved
        return submissions.findById(id).orElseThrow();
    }

    @Transactional
    public Submission reject(long id, long adminId, String note) {
        return reject(id, adminId, note, null);
    }

    /** {@code version}: as for {@link #accept(long, long, Acceptance, Integer)}. */
    @Transactional
    public Submission reject(long id, long adminId, String note, Integer version) {
        lockPending(id, version);
        submissions.markRejected(id, adminId, blankToNull(note), now());
        return submissions.findById(id).orElseThrow();
    }

    /** Runs every hour from {@code infrastructure.scheduling.SubmissionExpiryJob}. */
    public int expireDue() {
        return submissions.expireDue(now());
    }

    private Submission lockPending(long id, Integer version) {
        Submission s = submissions.findByIdForUpdate(id)
                .orElseThrow(() -> DomainException.notFound("Suggestion " + id));
        if (version != null && Submission.PENDING.equals(s.status()) && version != s.version()) {
            throw new DomainException(DomainException.Reason.CONFLICT,
                    "The user changed this suggestion after you opened it: look at the changes and decide again",
                    Map.of("version", "Now version " + s.version() + ", you decided on version " + version));
        }
        if (!Submission.PENDING.equals(s.status())) {
            throw DomainException.conflict("This suggestion is already " + s.status());
        }
        if (!s.expiresAt().isAfter(now())) {
            throw DomainException.conflict("This suggestion expired before it was reviewed");
        }
        return s;
    }

    private OffsetDateTime now() {
        return OffsetDateTime.now(clock).withOffsetSameInstant(ZoneOffset.UTC);
    }

    /** Parses the link (400 on url or audioUrl) and checks its site is accepted for this kind. Creates nothing. */
    private VideoRef checked(String url, Kind kind) {
        VideoRef ref = VideoService.parseOrReject(url, kind.field());
        videos.requireAllowed(ref, kind);
        return ref;
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }
}

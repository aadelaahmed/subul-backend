package app.subul.application.submission;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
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

    public SubmissionService(SubmissionRepository submissions, UserRepository users, BabRepository babs,
                             ClipService clips, VideoService videos, ClipLengths lengths, SubmissionSettings config,
                             Clock clock) {
        this.submissions = submissions;
        this.users = users;
        this.babs = babs;
        this.clips = clips;
        this.videos = videos;
        this.lengths = lengths;
        this.config = config;
        this.clock = clock;
    }

    // ---------- Users ----------

    /** What the user sends. Short, medium or long is not theirs to choose: the server computes it. */
    public record NewSubmission(String url, long babId, Integer startSec, Integer endSec, String reason) {
    }

    /** {@code reason} (why it fits the bab) is optional; blank is stored as none. */
    public Submission submit(long userId, NewSubmission s) {
        String reason = blankToNull(s.reason());
        if (users.findById(userId).isEmpty()) {
            throw DomainException.unauthenticated("Your account no longer exists; please sign in again");
        }
        VideoRef ref = VideoService.parseOrReject(s.url());
        videos.requireAllowedHost(ref);
        babs.findById(s.babId())
                .filter(Bab::published)
                .orElseThrow(() -> DomainException.invalid("babId", "Unknown bab " + s.babId()));

        OffsetDateTime now = now();
        if (submissions.countByUserSince(userId, now.minusDays(1)) >= config.maxPerDay()) {
            throw DomainException.limitReached(
                    "You can send up to " + config.maxPerDay() + " suggestions a day. Thank you, please try tomorrow.");
        }
        // If the person pasted a link with &t=..., use it as the start unless they gave one.
        Integer start = s.startSec() != null ? s.startSec() : ref.startSec();
        Integer end = s.endSec();
        if (start != null && start < 0) {
            throw DomainException.invalid("startSec", "startSec must be 0 or more");
        }
        if (end != null && (end <= (start == null ? 0 : start))) {
            throw DomainException.invalid("endSec", "endSec must be after startSec");
        }
        // From what the user typed only (an end time, or a Shorts / Reel link): suggesting never calls
        // YouTube. Null otherwise: while reviewing, the admin opens the link, sets the end time, and the
        // length is computed from it (or the admin picks it).
        String length = lengths.compute(null, start == null ? 0 : start, end, s.url());
        long id = submissions.insert(userId, s.url().strip(), ref.key(), s.babId(), start, end, length,
                reason, now.plus(config.reviewWindow()));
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

    /** Suggestions for the same video, shown together so the admin reads every reason at once. */
    public record ReviewGroup(String videoKey, int count, OffsetDateTime earliestExpiresAt,
                              List<ExistingClip> existingClips, List<Submission> items) {
    }

    public List<ReviewGroup> reviewQueue(String status) {
        if (!STATUSES.contains(status)) {
            throw DomainException.invalid("status", "status must be one of " + STATUSES);
        }
        List<Submission> rows = submissions.findByStatus(status, now(), 500);
        Map<String, List<Submission>> byVideo = new LinkedHashMap<>();
        for (Submission r : rows) {
            byVideo.computeIfAbsent(r.videoKey(), k -> new ArrayList<>()).add(r);
        }
        Map<String, List<ExistingClip>> existing = submissions.existingClipsFor(byVideo.keySet()).stream()
                .collect(Collectors.groupingBy(ExistingClip::videoKey));

        List<ReviewGroup> groups = new ArrayList<>();
        byVideo.forEach((key, items) -> groups.add(new ReviewGroup(key, items.size(),
                items.stream().map(Submission::expiresAt).min(Comparator.naturalOrder()).orElse(null),
                existing.getOrDefault(key, List.of()), items)));
        // Pending: what runs out soonest first. Others: most recent first.
        Comparator<ReviewGroup> order = Submission.PENDING.equals(status)
                ? Comparator.comparing(ReviewGroup::earliestExpiresAt)
                : Comparator.comparing((ReviewGroup g) -> g.items().get(g.items().size() - 1).createdAt()).reversed();
        groups.sort(order);
        return groups;
    }

    /**
     * How the admin accepts a suggestion: either create a new clip from it, or attach it to a clip
     * we already have ({@code existingClipId}). Omitted times and abwab fall back to what the user sent.
     * length: the admin's pick; omitted, it is computed from the final times (required when it can't be).
     * An existing clip keeps its own length.
     */
    public record Acceptance(Long existingClipId, String title, String summary, Integer startSec, Integer endSec,
                             String length, List<Long> babIds, Long sourceId, String note) {
    }

    @Transactional
    public Submission accept(long id, long adminId, Acceptance a) {
        Submission s = lockPending(id);
        List<Long> babIds = a.babIds() == null || a.babIds().isEmpty() ? List.of(s.babId()) : a.babIds();
        long clipId;
        if (a.existingClipId() != null) {
            ClipService.AdminClip existing = clips.get(a.existingClipId());  // 404 if it does not exist
            Video video = videos.get(existing.clip().video().id());
            if (!s.videoKey().equals(video.platform() + ":" + video.externalId())) {
                throw DomainException.invalid("existingClipId", "Clip " + a.existingClipId() + " is from a different video than this suggestion");
            }
            clips.addToBabs(a.existingClipId(), babIds);
            clipId = a.existingClipId();
        } else {
            if (a.title() == null || a.title().isBlank()) {
                throw DomainException.invalid("title", "title is required when creating a new clip");
            }
            Video video = videos.resolve(s.url(), a.sourceId());
            int start = a.startSec() != null ? a.startSec() : (s.startSec() != null ? s.startSec() : 0);
            Integer end = a.endSec() != null ? a.endSec() : s.endSec();
            String picked = ClipLength.parse(a.length(), "length");
            clipId = clips.create(video,
                    new ClipService.ClipFields(start, end, a.title(), a.summary(), picked, true, babIds), adminId,
                    s.url()).clip().id();
        }
        submissions.markAccepted(id, clipId, adminId, blankToNull(a.note()), now());
        return submissions.findById(id).orElseThrow();
    }

    @Transactional
    public Submission reject(long id, long adminId, String note) {
        lockPending(id);
        submissions.markRejected(id, adminId, blankToNull(note), now());
        return submissions.findById(id).orElseThrow();
    }

    /** Runs every hour from {@code infrastructure.scheduling.SubmissionExpiryJob}. */
    public int expireDue() {
        return submissions.expireDue(now());
    }

    private Submission lockPending(long id) {
        Submission s = submissions.findByIdForUpdate(id)
                .orElseThrow(() -> DomainException.notFound("Suggestion " + id));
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

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }
}

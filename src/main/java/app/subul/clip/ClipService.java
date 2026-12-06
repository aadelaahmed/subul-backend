package app.subul.clip;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import app.subul.bab.BabRepository;
import app.subul.common.ApiException;
import app.subul.video.VideoRepository.VideoRow;
import app.subul.video.VideoService;

/** Creating and editing clips. Shared by the admin clip API and by accepting a suggestion. */
@Service
public class ClipService {

    private final ClipRepository clips;
    private final BabRepository babs;
    private final VideoService videos;
    private final ClipLengths lengths;

    public ClipService(ClipRepository clips, BabRepository babs, VideoService videos, ClipLengths lengths) {
        this.clips = clips;
        this.babs = babs;
        this.videos = videos;
        this.lengths = lengths;
    }

    /**
     * What an admin fills in for a clip. Times are whole seconds from the start of the video.
     * {@code length} is "short", "medium" or "long" when the admin picks it, null to compute it.
     */
    public record ClipFields(int startSec, Integer endSec, String title, String summary, String length,
                             boolean published, List<Long> babIds) {
    }

    /** Admin view: the clip plus the fields the app never sees. */
    public record AdminClip(ClipView clip, boolean published, List<Long> babIds) {
    }

    public AdminClip create(VideoRow video, ClipFields f, Long createdBy) {
        return create(video, f, createdBy, null);
    }

    /**
     * @param sentUrl the link as a person sent it, if any: a Shorts link becomes a plain watch link in
     *                {@code video.url()}, so it is looked at too
     */
    @Transactional
    public AdminClip create(VideoRow video, ClipFields f, Long createdBy, String sentUrl) {
        Set<Long> babIds = validate(video, f);
        String picked = ClipLength.parse(f.length(), "length");
        String computed = lengths.compute(video.durationSec(), f.startSec(), f.endSec(), sentUrl, video.url());
        String length = picked != null ? picked : computed;
        if (length == null) {
            throw ApiException.badRequest("length",
                    "We can't tell how long this clip is (no end time, and the site gives no length): choose short, medium or long");
        }
        long id = clips.insert(video.id(), f.startSec(), f.endSec(), f.title().strip(), blankToNull(f.summary()),
                length, picked != null && !picked.equals(computed), f.published(), createdBy);
        for (long babId : babIds) {
            clips.appendToBab(id, babId);
        }
        return get(id);
    }

    @Transactional
    public AdminClip update(long id, ClipFields f) {
        ClipRepository.Ranked existing = clips.findById(id).orElseThrow(() -> ApiException.notFound("Clip " + id));
        VideoRow video = videos.get(existing.clip().video().id());
        Set<Long> babIds = validate(video, f);
        String picked = ClipLength.parse(f.length(), "length");
        String current = existing.clip().length();
        String computed = lengths.compute(video.durationSec(), f.startSec(), f.endSec(), video.url());
        String length = current;
        boolean manual = existing.lengthManual();
        if (picked != null && !picked.equals(current)) {
            // The admin changed it: theirs from now on (unless they picked what the times give anyway).
            length = picked;
            manual = !picked.equals(computed);
        } else if (!manual && computed != null) {
            length = computed;  // follows the times
        }
        clips.update(id, f.startSec(), f.endSec(), f.title().strip(), blankToNull(f.summary()), length, manual,
                f.published());
        clips.unlinkFromOtherBabs(id, babIds);
        for (long babId : babIds) {
            clips.appendToBab(id, babId);  // no-op for abwab it is already in, so their order is kept
        }
        return get(id);
    }

    /** The admin's show/hide switch. Nothing else about the clip changes, so it can be flipped back at any time. */
    @Transactional
    public AdminClip setPublished(long id, boolean published) {
        if (clips.setPublished(id, published) == 0) {
            throw ApiException.notFound("Clip " + id);
        }
        return get(id);
    }

    /** The admin's length switch, for fixing one clip without opening the editor. */
    @Transactional
    public AdminClip setLength(long id, String length) {
        String value = ClipLength.require(length, "length");
        if (clips.setLength(id, value) == 0) {
            throw ApiException.notFound("Clip " + id);
        }
        return get(id);
    }

    /** Adds an existing clip to more abwab (used when a suggestion duplicates a clip we already have). */
    @Transactional
    public void addToBabs(long clipId, List<Long> babIds) {
        requireBabs(babIds);
        for (long babId : babIds) {
            clips.appendToBab(clipId, babId);
        }
    }

    public AdminClip get(long id) {
        ClipRepository.Ranked r = clips.findById(id).orElseThrow(() -> ApiException.notFound("Clip " + id));
        return new AdminClip(r.clip(), r.published(), clips.babIdsOf(id));
    }

    @Transactional
    public void delete(long id) {
        if (clips.delete(id) == 0) {
            throw ApiException.notFound("Clip " + id);
        }
    }

    private Set<Long> validate(VideoRow video, ClipFields f) {
        if (f.title() == null || f.title().isBlank()) {
            throw ApiException.badRequest("title", "title is required");
        }
        if (f.startSec() < 0) {
            throw ApiException.badRequest("startSec", "startSec must be 0 or more");
        }
        if (f.endSec() != null && f.endSec() <= f.startSec()) {
            throw ApiException.badRequest("endSec", "endSec must be after startSec");
        }
        ClipLength.parse(f.length(), "length");
        Integer duration = video.durationSec();
        if (duration != null && (f.startSec() >= duration || (f.endSec() != null && f.endSec() > duration))) {
            // Blame the field that is past the end, so the form marks the right one.
            throw ApiException.badRequest(f.startSec() >= duration ? "startSec" : "endSec",
                    "The clip runs past the end of the video (" + duration + "s long)");
        }
        return requireBabs(f.babIds());
    }

    private Set<Long> requireBabs(List<Long> babIds) {
        if (babIds == null || babIds.isEmpty()) {
            throw ApiException.badRequest("babIds", "A clip must be in at least one bab");
        }
        Set<Long> unique = new LinkedHashSet<>(babIds);
        if (babs.countExisting(unique) != unique.size()) {
            throw ApiException.badRequest("babIds", "Unknown bab id in " + babIds);
        }
        return unique;
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }
}

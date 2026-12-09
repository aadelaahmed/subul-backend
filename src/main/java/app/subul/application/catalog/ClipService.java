package app.subul.application.catalog;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import app.subul.domain.DomainException;
import app.subul.domain.catalog.ClipLength;
import app.subul.domain.catalog.ClipLengths;
import app.subul.domain.catalog.ClipView;
import app.subul.domain.catalog.Playlists;
import app.subul.domain.catalog.RankedClip;
import app.subul.domain.catalog.Video;

/** Creating and editing clips. Shared by the admin clip API and by accepting a suggestion. */
@Service
public class ClipService {

    private final ClipRepository clips;
    private final BabRepository babs;
    private final VideoService videos;
    private final ClipLengths lengths;
    private final LinkPictureRequests linkPictures;

    public ClipService(ClipRepository clips, BabRepository babs, VideoService videos, ClipLengths lengths,
                       LinkPictureRequests linkPictures) {
        this.clips = clips;
        this.babs = babs;
        this.videos = videos;
        this.lengths = lengths;
        this.linkPictures = linkPictures;
    }

    /**
     * What an admin fills in for a clip. Times are whole seconds from the start of the video.
     * {@code length} is "short", "medium" or "long" when the admin picks it, null to compute it.
     * {@code useVideoPicture} is «استخدم صورة الفيديو»: null keeps the clip's (on for a new clip).
     */
    public record ClipFields(int startSec, Integer endSec, String title, String summary, String length,
                             boolean published, List<Long> babIds, Boolean useVideoPicture) {

        /** A playlist has no start or end time (N17): whatever was sent, it is kept from the start. */
        public ClipFields withoutTimes() {
            return new ClipFields(0, null, title, summary, length, published, babIds, useVideoPicture);
        }

        /** Fields that leave the picture switch as it is. */
        public ClipFields(int startSec, Integer endSec, String title, String summary, String length,
                          boolean published, List<Long> babIds) {
            this(startSec, endSec, title, summary, length, published, babIds, null);
        }
    }

    /** Admin view: the clip plus the fields the app never sees. */
    public record AdminClip(ClipView clip, boolean published, List<Long> babIds) {
    }

    /**
     * A clip's links: its video link (to watch) and its audio link (to listen to), each null when missing. A clip
     * always has at least one. One start and end time serves both: they are the same recording.
     */
    public record Links(Video video, Video audio) {

        public static Links videoOnly(Video video) {
            return new Links(video, null);
        }

        /** The link the clip opens by default, and whose picture it shows: the video one, else the audio one. */
        public Video main() {
            return video != null ? video : audio;
        }

        /** The clip's length to compute from: the main link's, else the other's when only it is known. */
        Integer durationSec() {
            return Stream.of(video, audio).filter(Objects::nonNull).map(Video::durationSec).filter(Objects::nonNull)
                    .findFirst().orElse(null);
        }

        /** The stored links, for spotting a Shorts or Reel address. */
        List<String> urls() {
            List<String> urls = new ArrayList<>();
            Stream.of(video, audio).filter(Objects::nonNull).forEach(v -> urls.add(v.url()));
            return urls;
        }

        Long videoId() {
            return video == null ? null : video.id();
        }

        Long audioId() {
            return audio == null ? null : audio.id();
        }
    }

    public AdminClip create(Video video, ClipFields f, Long createdBy) {
        return create(Links.videoOnly(video), f, createdBy);
    }

    /**
     * @param sentUrls the links as a person sent them, if any: a Shorts link becomes a plain watch link in the
     *                 {@code videos} row, so they are looked at too
     */
    @Transactional
    public AdminClip create(Links links, ClipFields f, Long createdBy, String... sentUrls) {
        f = playlistTimes(links, f);
        Set<Long> babIds = validate(links, f);
        String picked = ClipLength.parse(f.length(), "length");
        String computed = compute(links, f, sentUrls);
        String length = picked != null ? picked : computed;
        if (length == null) {
            throw DomainException.invalid("length",
                    "We can't tell how long this clip is (no end time, and the site gives no length): choose short, medium or long");
        }
        long id = clips.insert(links.videoId(), links.audioId(), f.startSec(), f.endSec(), f.title().strip(),
                blankToNull(f.summary()), length, picked != null && !picked.equals(computed), f.published(), createdBy);
        if (Boolean.FALSE.equals(f.useVideoPicture())) {
            clips.setUseVideoPicture(id, false);  // the column defaults to on
        }
        for (long babId : babIds) {
            clips.appendToBab(id, babId);
        }
        askForPictures(links);
        return get(id);
    }

    /**
     * A TikTok, Instagram or Facebook link without a picture: ask for it (doc 38). It is fetched once this
     * transaction is saved, so the clip is there to be found.
     */
    private void askForPictures(Links links) {
        for (Video v : new Video[] {links.video(), links.audio()}) {
            if (v != null && v.thumbnailUrl() == null && LinkPictureService.wantsUrl(v.url())) {
                linkPictures.wanted(v.id());
            }
        }
    }

    /** Edits a clip and keeps its links. */
    @Transactional
    public AdminClip update(long id, ClipFields f) {
        return update(id, links(id), f);
    }

    /** Edits a clip, its links included ({@code links} is the full set after the edit). */
    @Transactional
    public AdminClip update(long id, Links links, ClipFields f) {
        RankedClip existing = clips.findById(id).orElseThrow(() -> DomainException.notFound("Clip " + id));
        f = playlistTimes(links, f);
        Set<Long> babIds = validate(links, f);
        String picked = ClipLength.parse(f.length(), "length");
        String current = existing.clip().length();
        String computed = compute(links, f);
        String length = current;
        boolean manual = existing.lengthManual();
        if (picked != null && !picked.equals(current)) {
            // The admin changed it: theirs from now on (unless they picked what the times give anyway).
            length = picked;
            manual = !picked.equals(computed);
        } else if (!manual && computed != null) {
            length = computed;  // follows the times
        }
        clips.update(id, links.videoId(), links.audioId(), f.startSec(), f.endSec(), f.title().strip(),
                blankToNull(f.summary()), length, manual, f.published());
        if (f.useVideoPicture() != null && f.useVideoPicture() != existing.clip().useVideoPicture()) {
            clips.setUseVideoPicture(id, f.useVideoPicture());
        }
        clips.unlinkFromOtherBabs(id, babIds);
        for (long babId : babIds) {
            clips.appendToBab(id, babId);  // no-op for abwab it is already in, so their order is kept
        }
        askForPictures(links);
        return get(id);
    }

    /** The clip's links as they are now (404 for an unknown clip). */
    public Links links(long id) {
        RankedClip r = clips.findById(id).orElseThrow(() -> DomainException.notFound("Clip " + id));
        return new Links(r.videoId() == null ? null : videos.get(r.videoId()),
                r.audioId() == null ? null : videos.get(r.audioId()));
    }

    /**
     * Gives a clip the links it lacks (used when a suggestion is attached to a clip we already have and brings
     * the other kind of link). A link the clip already has is never replaced.
     */
    @Transactional
    public void addMissingLinks(long id, Links offered) {
        Links current = links(id);
        Video video = current.video() != null ? current.video() : offered.video();
        Video audio = current.audio() != null ? current.audio() : offered.audio();
        if (video != current.video() || audio != current.audio()) {
            clips.setLinks(id, video == null ? null : video.id(), audio == null ? null : audio.id());
            askForPictures(new Links(video, audio));
        }
    }

    /** The admin's show/hide switch. Nothing else about the clip changes, so it can be flipped back at any time. */
    @Transactional
    public AdminClip setPublished(long id, boolean published) {
        if (clips.setPublished(id, published) == 0) {
            throw DomainException.notFound("Clip " + id);
        }
        return get(id);
    }

    /** The admin's length switch, for fixing one clip without opening the editor. */
    @Transactional
    public AdminClip setLength(long id, String length) {
        String value = ClipLength.require(length, "length");
        if (clips.setLength(id, value) == 0) {
            throw DomainException.notFound("Clip " + id);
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
        RankedClip r = clips.findById(id).orElseThrow(() -> DomainException.notFound("Clip " + id));
        return new AdminClip(r.clip(), r.published(), clips.babIdsOf(id));
    }

    @Transactional
    public void delete(long id) {
        if (clips.delete(id) == 0) {
            throw DomainException.notFound("Clip " + id);
        }
    }

    /**
     * Deletes clips, one or many (doc 39), those from accepted suggestions too: the suggestion stays, without its clip
     * (the app says «لم يعد هذا المقطع متاحًا»). An unknown id: 404, and nothing is deleted.
     *
     * @return how many were deleted
     */
    @Transactional
    public int delete(java.util.Collection<Long> ids) {
        java.util.Set<Long> unique = new java.util.LinkedHashSet<>(ids);
        if (unique.isEmpty()) {
            throw DomainException.invalid("ids", "Choose at least one clip");
        }
        for (long id : unique) {
            if (clips.findById(id).isEmpty()) {
                throw DomainException.notFound("Clip " + id);
            }
        }
        unique.forEach(clips::delete);
        return unique.size();
    }

    /** A clip whose main link is a whole playlist keeps no times (N17). */
    private static ClipFields playlistTimes(Links links, ClipFields f) {
        return links.main() != null && Playlists.isPlaylist(links.main().url()) ? f.withoutTimes() : f;
    }

    private String compute(Links links, ClipFields f, String... sentUrls) {
        List<String> urls = new ArrayList<>(links.urls());
        Stream.of(sentUrls).filter(Objects::nonNull).forEach(urls::add);
        return lengths.compute(links.durationSec(), f.startSec(), f.endSec(), urls.toArray(String[]::new));
    }

    private Set<Long> validate(Links links, ClipFields f) {
        if (links.main() == null) {
            throw DomainException.invalid("url", "A clip needs a video link or an audio link");
        }
        if (f.title() == null || f.title().isBlank()) {
            throw DomainException.invalid("title", "title is required");
        }
        if (f.startSec() < 0) {
            throw DomainException.invalid("startSec", "startSec must be 0 or more");
        }
        if (f.endSec() != null && f.endSec() <= f.startSec()) {
            throw DomainException.invalid("endSec", "endSec must be after startSec");
        }
        ClipLength.parse(f.length(), "length");
        // One time span serves both links (the same recording), so it must fit in each one we know the length of.
        for (Video v : new Video[] {links.video(), links.audio()}) {
            Integer duration = v == null ? null : v.durationSec();
            if (duration != null && (f.startSec() >= duration || (f.endSec() != null && f.endSec() > duration))) {
                // Blame the field that is past the end, so the form marks the right one.
                throw DomainException.invalid(f.startSec() >= duration ? "startSec" : "endSec",
                        "The clip runs past the end of the video (" + duration + "s long)");
            }
        }
        return requireBabs(f.babIds());
    }

    private Set<Long> requireBabs(List<Long> babIds) {
        if (babIds == null || babIds.isEmpty()) {
            throw DomainException.invalid("babIds", "A clip must be in at least one bab");
        }
        Set<Long> unique = new LinkedHashSet<>(babIds);
        if (babs.countExisting(unique) != unique.size()) {
            throw DomainException.invalid("babIds", "Unknown bab id in " + babIds);
        }
        return unique;
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }
}

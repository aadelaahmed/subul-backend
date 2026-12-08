package app.subul.application.catalog;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import app.subul.application.shared.Cursor;
import app.subul.domain.catalog.RankedClip;

/**
 * Port: where clips and their place in each bab are stored. Implemented in {@code infrastructure.persistence}.
 * Methods that change rows return how many changed, so callers can answer 404 for an unknown id.
 */
public interface ClipRepository {

    /** Published clips of a bab after {@code after}, in the admin's order; {@code length} null = every kind. */
    List<RankedClip> pageForBab(long babId, String length, Cursor after, int limit);

    /** Every clip of a bab, published or not, in order (the admin's list). */
    List<RankedClip> allForBab(long babId);

    /** Published clips from one source, newest first. */
    List<RankedClip> pageForSource(long sourceId, Cursor after, int limit);

    Optional<RankedClip> findById(long id);

    List<Long> babIdsOf(long clipId);

    /** Every clip, published or not, newest first: what the admin's search looks through. */
    List<RankedClip> all();

    /** Each clip's abwab (clip id -> bab ids), for every clip that is in one. */
    Map<Long, List<Long>> babIdsByClip();

    /** {@code videoId} and {@code audioId}: the clip's links in {@code videos}; null for none, never both. */
    long insert(Long videoId, Long audioId, int startSec, Integer endSec, String title, String summary, String length,
                boolean lengthManual, boolean published, Long createdBy);

    int update(long id, Long videoId, Long audioId, int startSec, Integer endSec, String title, String summary,
               String length, boolean lengthManual, boolean published);

    /** Only the links change. */
    int setLinks(long id, Long videoId, Long audioId);

    /** The admin's «استخدم صورة الفيديو»: only this changes. */
    int setUseVideoPicture(long id, boolean useVideoPicture);

    /** The admin's pick: also marks the length as chosen by hand. */
    int setLength(long id, String length);

    int setPublished(long id, boolean published);

    int delete(long id);

    /** Adds the clip at the end of the bab; no-op when it is already there (its place is kept). */
    void appendToBab(long clipId, long babId);

    void unlinkFromOtherBabs(long clipId, Collection<Long> keepBabIds);

    List<Long> clipIdsInBab(long babId);

    /** Clips that are in this bab and no other: deleting the bab would leave them in none. */
    List<Long> clipIdsOnlyInBab(long babId);

    /** Clips in at least one of these abwab and in no other bab: they go when these abwab are deleted. */
    List<Long> clipIdsOnlyIn(java.util.Collection<Long> babIds);

    void setSortOrder(long clipId, long babId, int sortOrder);
}

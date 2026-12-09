package app.subul.domain.submission;

import java.util.List;

/**
 * A clip we already have from the same video (or audio) link as a suggestion, so the admin can attach instead of
 * duplicate. Since doc 41 it carries what the admin compares on the review page: its minutes, the abwab it is in,
 * whether users see it, and the length of the episode it was matched by (null when unknown).
 */
public record ExistingClip(String videoKey, long clipId, String title, int startSec, Integer endSec, boolean published,
                           List<String> babs, Integer durationSec) {

    public ExistingClip {
        babs = babs == null ? List.of() : List.copyOf(babs);
    }

    /** Only what grouping needs (tests). */
    public ExistingClip(String videoKey, long clipId, String title) {
        this(videoKey, clipId, title, 0, null, true, List.of(), null);
    }
}

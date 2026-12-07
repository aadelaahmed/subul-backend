package app.subul.domain.catalog;

/**
 * A clip as it stands in a list: the value the list is sorted by (its place in a bab, or when it was added),
 * whether users see it, and whether an admin picked its length by hand ({@code clips.length_manual}).
 * {@code videoId} and {@code audioId} are its two links' rows in {@code videos} (null: no link of that kind).
 */
public record RankedClip(ClipView clip, long sortKey, boolean published, boolean lengthManual, Long videoId,
                         Long audioId) {
}

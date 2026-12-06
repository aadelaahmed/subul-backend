package app.subul.domain.submission;

/** A clip we already have from the same video as a suggestion, so the admin can attach instead of duplicate. */
public record ExistingClip(String videoKey, long clipId, String title) {
}

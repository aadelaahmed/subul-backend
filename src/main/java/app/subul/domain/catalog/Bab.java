package app.subul.domain.catalog;

/**
 * A bab (topic) with how many published clips it has, and how many of those are short and medium
 * (long = clipCount - shortCount - mediumCount).
 */
public record Bab(long id, String slug, String name, String description, int sortOrder,
                  boolean published, int clipCount, int shortCount, int mediumCount) {
}

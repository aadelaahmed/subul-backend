package app.subul.application.shared;

import java.util.List;
import java.util.function.Function;

/** One page of results plus the cursor for the next page (null on the last page). */
public record Page<T>(List<T> items, String nextCursor) {

    /**
     * Builds a page from a query that fetched {@code limit + 1} rows: the extra row only tells us
     * there is a next page, and is dropped.
     */
    public static <T> Page<T> of(List<T> rowsPlusOne, int limit, Function<T, Cursor> cursorOf) {
        if (rowsPlusOne.size() <= limit) {
            return new Page<>(List.copyOf(rowsPlusOne), null);
        }
        List<T> items = List.copyOf(rowsPlusOne.subList(0, limit));
        return new Page<>(items, cursorOf.apply(items.get(items.size() - 1)).encode());
    }

    /** The same page with each item converted; the cursor is unchanged. */
    public <R> Page<R> map(Function<T, R> convert) {
        return new Page<>(items.stream().map(convert).toList(), nextCursor);
    }

    /** Clamps a client-supplied page size to 1..100, default 20. */
    public static int clampLimit(Integer requested) {
        if (requested == null) {
            return 20;
        }
        return Math.max(1, Math.min(100, requested));
    }
}

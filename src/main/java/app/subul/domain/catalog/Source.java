package app.subul.domain.catalog;

/** Where clips come from: a show or a channel (e.g. بودكاست وعي). */
public record Source(long id, String name, String url, String imageUrl, String description) {
}

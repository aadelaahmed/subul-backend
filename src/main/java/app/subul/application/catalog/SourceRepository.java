package app.subul.application.catalog;

import java.util.List;
import java.util.Optional;

import app.subul.domain.catalog.Source;

/** Port: where sources (shows, channels) are stored. Implemented in {@code infrastructure.persistence}. */
public interface SourceRepository {

    List<Source> findAll();

    Optional<Source> findById(long id);

    long insert(String name, String url, String imageUrl, String description);

    /** @return rows changed: 0 when there is no such source */
    int update(long id, String name, String url, String imageUrl, String description);

    /** Its videos stay, without a source. @return rows removed: 0 when there is no such source */
    int delete(long id);
}

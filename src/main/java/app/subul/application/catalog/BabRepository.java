package app.subul.application.catalog;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import app.subul.domain.catalog.Bab;

/** Port: where abwab are stored. Implemented in {@code infrastructure.persistence}. */
public interface BabRepository {

    /** The home screen: published abwab in the admin's order. */
    List<Bab> findPublished();

    List<Bab> findAll();

    Optional<Bab> findBySlug(String slug);

    Optional<Bab> findById(long id);

    /** How many of the given ids exist; used to reject unknown bab ids with a clear 400. */
    int countExisting(Collection<Long> ids);

    long insert(String slug, String name, String description, int sortOrder, boolean published);

    /** @return rows changed: 0 when there is no such bab */
    int update(long id, String slug, String name, String description, int sortOrder, boolean published);

    /** @return rows removed: 0 when there is no such bab */
    int delete(long id);
}

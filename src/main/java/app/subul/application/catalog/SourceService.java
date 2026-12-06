package app.subul.application.catalog;

import org.springframework.stereotype.Service;

import app.subul.domain.DomainException;
import app.subul.domain.catalog.Source;

/** Admin rules for sources (shows and channels). Deleting one keeps its videos, without a source. */
@Service
public class SourceService {

    private final SourceRepository sources;

    public SourceService(SourceRepository sources) {
        this.sources = sources;
    }

    /** What an admin fills in. Blank optional fields are stored as none. */
    public record SourceFields(String name, String url, String imageUrl, String description) {
    }

    public Source get(long id) {
        return sources.findById(id).orElseThrow(() -> DomainException.notFound("Source " + id));
    }

    public Source create(SourceFields f) {
        return get(sources.insert(f.name().strip(), blankToNull(f.url()), blankToNull(f.imageUrl()),
                blankToNull(f.description())));
    }

    public Source update(long id, SourceFields f) {
        if (sources.update(id, f.name().strip(), blankToNull(f.url()), blankToNull(f.imageUrl()),
                blankToNull(f.description())) == 0) {
            throw DomainException.notFound("Source " + id);
        }
        return get(id);
    }

    public void delete(long id) {
        if (sources.delete(id) == 0) {
            throw DomainException.notFound("Source " + id);
        }
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }
}

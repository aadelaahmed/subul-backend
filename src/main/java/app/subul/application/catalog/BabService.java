package app.subul.application.catalog;

import java.util.HashSet;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import app.subul.domain.DomainException;
import app.subul.domain.catalog.Bab;
import app.subul.domain.catalog.RankedClip;

/** Admin rules for abwab: create, edit, delete and ordering their clips. */
@Service
public class BabService {

    private final BabRepository babs;
    private final ClipRepository clips;

    public BabService(BabRepository babs, ClipRepository clips) {
        this.babs = babs;
        this.clips = clips;
    }

    public record BabFields(String slug, String name, String description, int sortOrder, boolean published) {
    }

    public List<Bab> list() {
        return babs.findAll();
    }

    public Bab get(long id) {
        return babs.findById(id).orElseThrow(() -> DomainException.notFound("Bab " + id));
    }

    public Bab create(BabFields f) {
        long id = babs.insert(f.slug(), f.name().strip(), blankToNull(f.description()), f.sortOrder(), f.published());
        return get(id);
    }

    public Bab update(long id, BabFields f) {
        if (babs.update(id, f.slug(), f.name().strip(), blankToNull(f.description()), f.sortOrder(), f.published()) == 0) {
            throw DomainException.notFound("Bab " + id);
        }
        return get(id);
    }

    /**
     * Deletes a bab. Its clips are taken out of it and stay in their other abwab. Refused (409) when a
     * clip is only in this bab: it would be left in no bab and disappear from the app, for users and
     * admins alike. A bab that suggestions point to is refused by the database (409 too). Hide it instead.
     */
    @Transactional
    public void delete(long id) {
        get(id);
        int orphans = clips.clipIdsOnlyInBab(id).size();
        if (orphans > 0) {
            throw DomainException.conflict(orphans + " clip(s) are only in this bab and would disappear from the app. "
                    + "Add them to another bab or delete them first, or hide the bab instead.");
        }
        if (babs.delete(id) == 0) {
            throw DomainException.notFound("Bab " + id);
        }
    }

    public List<RankedClip> clipsOf(long id) {
        get(id);
        return clips.allForBab(id);
    }

    /** Sets the order of every clip in the bab. The list must name each clip in the bab exactly once. */
    @Transactional
    public List<RankedClip> reorder(long id, List<Long> clipIds) {
        get(id);
        var current = new HashSet<>(clips.clipIdsInBab(id));
        var requested = new HashSet<>(clipIds);
        if (requested.contains(null) || requested.size() != clipIds.size() || !current.equals(requested)) {
            throw DomainException.invalid("clipIds", "clipIds must list every clip in the bab exactly once");
        }
        for (int i = 0; i < clipIds.size(); i++) {
            clips.setSortOrder(clipIds.get(i), id, i + 1);
        }
        return clips.allForBab(id);
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }
}

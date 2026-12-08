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

    /** What deleting abwab does (or would do, for a dry run): how many abwab, and how many clips go with them. */
    public record DeleteResult(int babs, int clips) {
    }

    /** Deletes a bab: see {@link #delete(java.util.Collection, boolean)}. */
    @Transactional
    public DeleteResult delete(long id) {
        return delete(List.of(id), false);
    }

    /**
     * Deletes abwab, one or many (Adel, 8 Dec 2026, doc 39). Clips that are only in these abwab are deleted with them;
     * clips also in another bab stay there. Suggestions sent for them keep the bab's name. An unknown id: 404, and
     * nothing is deleted. {@code dryRun} deletes nothing and says what would go, for the confirm dialog.
     */
    @Transactional
    public DeleteResult delete(java.util.Collection<Long> ids, boolean dryRun) {
        java.util.Set<Long> unique = new java.util.LinkedHashSet<>(ids);
        if (unique.isEmpty()) {
            throw DomainException.invalid("ids", "Choose at least one bab");
        }
        unique.forEach(this::get);  // 404 before anything changes
        List<Long> clipsGoing = clips.clipIdsOnlyIn(List.copyOf(unique));
        if (dryRun) {
            return new DeleteResult(unique.size(), clipsGoing.size());
        }
        clipsGoing.forEach(clips::delete);
        unique.forEach(babs::delete);
        return new DeleteResult(unique.size(), clipsGoing.size());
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

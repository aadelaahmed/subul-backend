package app.subul.application.catalog;

import java.util.List;

import org.springframework.stereotype.Service;

import app.subul.application.shared.Cursor;
import app.subul.application.shared.Page;
import app.subul.domain.DomainException;
import app.subul.domain.catalog.Bab;
import app.subul.domain.catalog.ClipLength;
import app.subul.domain.catalog.ClipView;
import app.subul.domain.catalog.RankedClip;
import app.subul.domain.catalog.Source;

/**
 * What anyone may read without signing in: published abwab, their clips page by page, one clip, and the
 * sources. Hidden abwab and clips answer 404, as if they did not exist.
 */
@Service
public class BrowseService {

    private final BabRepository babs;
    private final ClipRepository clips;
    private final SourceRepository sources;

    public BrowseService(BabRepository babs, ClipRepository clips, SourceRepository sources) {
        this.babs = babs;
        this.clips = clips;
        this.sources = sources;
    }

    /** One page of a bab's clips, with the bab itself for the screen's header. */
    public record BabClips(Bab bab, Page<ClipView> clips) {
    }

    /** The home screen: published abwab in the admin's order. */
    public List<Bab> publishedBabs() {
        return babs.findPublished();
    }

    public Bab publishedBab(String slug) {
        return babs.findBySlug(slug)
                .filter(Bab::published)
                .orElseThrow(() -> DomainException.notFound("Bab '" + slug + "'"));
    }

    /**
     * Published clips of a published bab in the admin's order. {@code length} (short, medium or long) lists
     * only that kind; it is checked first, so a bad value is a 400 even for an unknown bab.
     */
    public BabClips babClips(String slug, String length, String cursor, Integer limit) {
        String only = ClipLength.parse(length, "length");
        Bab bab = publishedBab(slug);
        int size = Page.clampLimit(limit);
        Page<RankedClip> page = Page.of(
                clips.pageForBab(bab.id(), only, Cursor.decode(cursor), size), size, BrowseService::cursorOf);
        return new BabClips(bab, page.map(r -> r.clip().forUsers()));
    }

    public ClipView publishedClip(long id) {
        return clips.findById(id)
                .filter(RankedClip::published)
                .map(r -> r.clip().forUsers())
                .orElseThrow(() -> DomainException.notFound("Clip " + id));
    }

    public List<Source> sources() {
        return sources.findAll();
    }

    /** Published clips from one source, newest first. */
    public Page<ClipView> sourceClips(long sourceId, String cursor, Integer limit) {
        sources.findById(sourceId).orElseThrow(() -> DomainException.notFound("Source " + sourceId));
        int size = Page.clampLimit(limit);
        Page<RankedClip> page = Page.of(
                clips.pageForSource(sourceId, Cursor.decode(cursor), size), size, BrowseService::cursorOf);
        return page.map(r -> r.clip().forUsers());
    }

    /** Where the next page starts: after this row's sort value, ties broken by clip id. */
    private static Cursor cursorOf(RankedClip row) {
        return new Cursor(row.sortKey(), row.clip().id());
    }
}

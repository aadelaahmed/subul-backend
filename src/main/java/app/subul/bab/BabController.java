package app.subul.bab;

import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import app.subul.bab.BabRepository.BabRow;
import app.subul.clip.ClipLength;
import app.subul.clip.ClipRepository;
import app.subul.clip.ClipView;
import app.subul.common.ApiException;
import app.subul.common.Cursor;
import app.subul.common.Page;

/** Public, read-only endpoints for the app's home screen and bab screen. No sign-in needed. */
@RestController
@RequestMapping("/api/v1/babs")
@Tag(name = "Abwab")
class BabController {

    private final BabRepository babs;
    private final ClipRepository clips;

    BabController(BabRepository babs, ClipRepository clips) {
        this.babs = babs;
        this.clips = clips;
    }

    /** {@code shortCount + mediumCount + longCount == clipCount}; the app offers the filter when two kinds have clips. */
    record BabSummary(long id, String slug, String name, String description, int clipCount,
                      int shortCount, int mediumCount, int longCount) {

        static BabSummary of(BabRow row) {
            return new BabSummary(row.id(), row.slug(), row.name(), row.description(), row.clipCount(),
                    row.shortCount(), row.mediumCount(), row.clipCount() - row.shortCount() - row.mediumCount());
        }
    }

    record BabClips(BabSummary bab, List<ClipView> items, String nextCursor) {
    }

    @GetMapping
    @Operation(summary = "Published abwab for the home screen, with their clip counts")
    List<BabSummary> list() {
        return babs.findPublished().stream().map(BabSummary::of).toList();
    }

    @GetMapping("/{slug}")
    @Operation(summary = "One published bab")
    BabSummary get(@PathVariable String slug) {
        return BabSummary.of(findPublished(slug));
    }

    @GetMapping("/{slug}/clips")
    @Operation(summary = "Clips in a bab, in the admin's order. Pass nextCursor back to get the next page. "
            + "length=short, medium or long lists only those (keep it the same while paging).")
    BabClips clips(@PathVariable String slug,
                   @RequestParam(required = false) String length,
                   @RequestParam(required = false) String cursor,
                   @RequestParam(required = false) Integer limit) {
        String only = ClipLength.parse(length, "length");
        BabRow bab = findPublished(slug);
        int size = Page.clampLimit(limit);
        Page<ClipRepository.Ranked> page = Page.of(
                clips.pageForBab(bab.id(), only, Cursor.decode(cursor), size), size, ClipRepository.Ranked::cursor);
        return new BabClips(BabSummary.of(bab),
                page.items().stream().map(ClipRepository.Ranked::clip).toList(),
                page.nextCursor());
    }

    private BabRow findPublished(String slug) {
        return babs.findBySlug(slug)
                .filter(BabRow::published)
                .orElseThrow(() -> ApiException.notFound("Bab '" + slug + "'"));
    }
}

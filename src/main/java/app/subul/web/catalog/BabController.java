package app.subul.web.catalog;

import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import app.subul.application.catalog.BrowseService;
import app.subul.domain.catalog.Bab;
import app.subul.domain.catalog.ClipView;

/** Public, read-only endpoints for the app's home screen and bab screen. No sign-in needed. */
@RestController
@RequestMapping("/api/v1/babs")
@Tag(name = "Abwab")
class BabController {

    private final BrowseService browse;

    BabController(BrowseService browse) {
        this.browse = browse;
    }

    /** {@code shortCount + mediumCount + longCount == clipCount}; the app offers the filter when two kinds have clips. */
    record BabSummary(long id, String slug, String name, String description, int clipCount,
                      int shortCount, int mediumCount, int longCount) {
        static BabSummary of(Bab bab) {
            return new BabSummary(bab.id(), bab.slug(), bab.name(), bab.description(), bab.clipCount(),
                    bab.shortCount(), bab.mediumCount(), bab.clipCount() - bab.shortCount() - bab.mediumCount());
        }
    }

    record BabClips(BabSummary bab, List<ClipView> items, String nextCursor) {
    }

    @GetMapping
    @Operation(summary = "Published abwab for the home screen, with their clip counts")
    List<BabSummary> list() {
        return browse.publishedBabs().stream().map(BabSummary::of).toList();
    }

    @GetMapping("/{slug}")
    @Operation(summary = "One published bab")
    BabSummary get(@PathVariable String slug) {
        return BabSummary.of(browse.publishedBab(slug));
    }

    @GetMapping("/{slug}/clips")
    @Operation(summary = "Clips in a bab, in the admin's order. Pass nextCursor back to get the next page. "
            + "length=short, medium or long lists only those (keep it the same while paging).")
    BabClips clips(@PathVariable String slug,
                   @RequestParam(required = false) String length,
                   @RequestParam(required = false) String cursor,
                   @RequestParam(required = false) Integer limit) {
        BrowseService.BabClips page = browse.babClips(slug, length, cursor, limit);
        return new BabClips(BabSummary.of(page.bab()), page.clips().items(), page.clips().nextCursor());
    }
}

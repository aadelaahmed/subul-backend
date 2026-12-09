package app.subul.web.catalog;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import app.subul.application.catalog.SearchService;

/** The admin's search over abwab and clips (NEXT-TASKS N8). Under /api/v1/admin, so it needs the ADMIN role. */
@RestController
@RequestMapping("/api/v1/admin/search")
@Tag(name = "Admin: search")
class AdminSearchController {

    private final SearchService search;

    AdminSearchController(SearchService search) {
        this.search = search;
    }

    @GetMapping
    @Operation(summary = "Abwab and clips whose words match q, hidden ones too; Arabic tashkeel and letter forms are "
            + "ignored, a pasted link finds its clip, digits alone find a clip by id. At most `limit` (1-50, default 20) "
            + "of each kind, with the totals.")
    SearchService.Result search(@RequestParam(required = false) String q,
                                @RequestParam(required = false) Integer limit) {
        return search.search(q, Math.max(1, Math.min(50, limit == null ? 20 : limit)));
    }

    @GetMapping("/similar")
    @Operation(summary = "Clips that may be the same episode as a link titled `title` (doc 41): at least two words shared with "
            + "the clip's title or its video's title, 60% of the shorter one; best first, at most `limit` (1-10, default 3). "
            + "Empty for a title of fewer than two meaningful words.")
    java.util.List<SearchService.ClipHit> similar(@RequestParam(required = false) String title,
                                                  @RequestParam(required = false) Integer limit) {
        return search.similar(title, Math.max(1, Math.min(10, limit == null ? 3 : limit)));
    }
}

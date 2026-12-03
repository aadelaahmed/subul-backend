package app.subul.source;

import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import app.subul.clip.ClipRepository;
import app.subul.clip.ClipView;
import app.subul.common.ApiException;
import app.subul.common.Cursor;
import app.subul.common.Page;
import app.subul.source.SourceRepository.SourceRow;

@RestController
@Tag(name = "Sources")
class SourceController {

    private final SourceRepository sources;
    private final ClipRepository clips;

    SourceController(SourceRepository sources, ClipRepository clips) {
        this.sources = sources;
        this.clips = clips;
    }

    static final String HTTP_URL = "^https?://\\S+$";

    record SourceRequest(
            @NotBlank @Size(max = 120) String name,
            @Size(max = 500) @Pattern(regexp = HTTP_URL, message = "must be an http(s) link") String url,
            @Size(max = 500) @Pattern(regexp = HTTP_URL, message = "must be an http(s) link") String imageUrl,
            @Size(max = 500) String description) {
    }

    // ---- Public ----

    @GetMapping("/api/v1/sources")
    @Operation(summary = "All sources (shows and channels)")
    List<SourceRow> list() {
        return sources.findAll();
    }

    @GetMapping("/api/v1/sources/{id}/clips")
    @Operation(summary = "Published clips from one source, newest first")
    Page<ClipView> clips(@PathVariable long id,
                         @RequestParam(required = false) String cursor,
                         @RequestParam(required = false) Integer limit) {
        require(id);
        int size = Page.clampLimit(limit);
        Page<ClipRepository.Ranked> page = Page.of(
                clips.pageForSource(id, Cursor.decode(cursor), size), size, ClipRepository.Ranked::cursor);
        return new Page<>(page.items().stream().map(ClipRepository.Ranked::clip).toList(), page.nextCursor());
    }

    // ---- Admin ----

    @PostMapping("/api/v1/admin/sources")
    @ResponseStatus(HttpStatus.CREATED)
    @Tag(name = "Admin: sources")
    SourceRow create(@Valid @RequestBody SourceRequest r) {
        return require(sources.insert(r.name().strip(), blankToNull(r.url()), blankToNull(r.imageUrl()),
                blankToNull(r.description())));
    }

    @PutMapping("/api/v1/admin/sources/{id}")
    @Tag(name = "Admin: sources")
    SourceRow update(@PathVariable long id, @Valid @RequestBody SourceRequest r) {
        if (sources.update(id, r.name().strip(), blankToNull(r.url()), blankToNull(r.imageUrl()),
                blankToNull(r.description())) == 0) {
            throw ApiException.notFound("Source " + id);
        }
        return require(id);
    }

    @DeleteMapping("/api/v1/admin/sources/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Tag(name = "Admin: sources")
    @Operation(summary = "Delete a source. Its videos stay, without a source.")
    void delete(@PathVariable long id) {
        if (sources.delete(id) == 0) {
            throw ApiException.notFound("Source " + id);
        }
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }

    private SourceRow require(long id) {
        return sources.findById(id).orElseThrow(() -> ApiException.notFound("Source " + id));
    }
}

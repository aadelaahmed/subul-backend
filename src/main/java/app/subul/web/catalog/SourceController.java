package app.subul.web.catalog;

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

import app.subul.application.catalog.BrowseService;
import app.subul.application.catalog.SourceService;
import app.subul.application.shared.Page;
import app.subul.domain.catalog.ClipView;
import app.subul.domain.catalog.Source;

@RestController
@Tag(name = "Sources")
class SourceController {

    private final BrowseService browse;
    private final SourceService sources;

    SourceController(BrowseService browse, SourceService sources) {
        this.browse = browse;
        this.sources = sources;
    }

    static final String HTTP_URL = "^https?://\\S+$";

    record SourceRequest(
            @NotBlank @Size(max = 120) String name,
            @Size(max = 500) @Pattern(regexp = HTTP_URL, message = "must be an http(s) link") String url,
            @Size(max = 500) @Pattern(regexp = HTTP_URL, message = "must be an http(s) link") String imageUrl,
            @Size(max = 500) String description) {

        SourceService.SourceFields fields() {
            return new SourceService.SourceFields(name, url, imageUrl, description);
        }
    }

    // ---- Public ----

    @GetMapping("/api/v1/sources")
    @Operation(summary = "All sources (shows and channels)")
    List<Source> list() {
        return browse.sources();
    }

    @GetMapping("/api/v1/sources/{id}/clips")
    @Operation(summary = "Published clips from one source, newest first")
    Page<ClipView> clips(@PathVariable long id,
                         @RequestParam(required = false) String cursor,
                         @RequestParam(required = false) Integer limit) {
        return browse.sourceClips(id, cursor, limit);
    }

    // ---- Admin ----

    @PostMapping("/api/v1/admin/sources")
    @ResponseStatus(HttpStatus.CREATED)
    @Tag(name = "Admin: sources")
    Source create(@Valid @RequestBody SourceRequest r) {
        return sources.create(r.fields());
    }

    @PutMapping("/api/v1/admin/sources/{id}")
    @Tag(name = "Admin: sources")
    Source update(@PathVariable long id, @Valid @RequestBody SourceRequest r) {
        return sources.update(id, r.fields());
    }

    @DeleteMapping("/api/v1/admin/sources/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Tag(name = "Admin: sources")
    @Operation(summary = "Delete a source. Its videos stay, without a source.")
    void delete(@PathVariable long id) {
        sources.delete(id);
    }
}

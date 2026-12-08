package app.subul.web.catalog;

import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import app.subul.application.catalog.BabService;
import app.subul.domain.catalog.Bab;
import app.subul.domain.catalog.RankedClip;

@RestController
@RequestMapping("/api/v1/admin/babs")
@Tag(name = "Admin: abwab")
class AdminBabController {

    static final String SLUG = "^[a-z0-9]+(-[a-z0-9]+)*$";
    static final String SLUG_MESSAGE = "lowercase letters, digits and single dashes, e.g. 'tawba' or 'amr-bil-maruf'";

    private final BabService service;

    AdminBabController(BabService service) {
        this.service = service;
    }

    /** sortOrder defaults to 0 and published to false when left out. */
    record CreateBabRequest(
            @NotBlank @Size(max = 60) @Pattern(regexp = SLUG, message = SLUG_MESSAGE) String slug,
            @NotBlank @Size(max = 120) String name,
            @Size(max = 500) String description,
            Integer sortOrder,
            Boolean published) {
    }

    /** PUT replaces every field, so every field except description is required (no silent defaults). */
    record UpdateBabRequest(
            @NotBlank @Size(max = 60) @Pattern(regexp = SLUG, message = SLUG_MESSAGE) String slug,
            @NotBlank @Size(max = 120) String name,
            @Size(max = 500) String description,
            @NotNull Integer sortOrder,
            @NotNull Boolean published) {
    }

    record ReorderRequest(@NotNull List<Long> clipIds) {
    }

    @GetMapping
    @Operation(summary = "All abwab, published or not")
    List<Bab> list() {
        return service.list();
    }

    @GetMapping("/{id}")
    Bab get(@PathVariable long id) {
        return service.get(id);
    }

    @GetMapping("/{id}/clips")
    @Operation(summary = "Every clip in a bab, published or not, in order")
    List<RankedClip> clips(@PathVariable long id) {
        return service.clipsOf(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a bab. Unpublished unless published=true.")
    Bab create(@Valid @RequestBody CreateBabRequest r) {
        return service.create(new BabService.BabFields(r.slug(), r.name(), r.description(),
                r.sortOrder() == null ? 0 : r.sortOrder(), Boolean.TRUE.equals(r.published())));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Replace a bab's fields. Set published=true to show it on the home screen.")
    Bab update(@PathVariable long id, @Valid @RequestBody UpdateBabRequest r) {
        return service.update(id, new BabService.BabFields(r.slug(), r.name(), r.description(),
                r.sortOrder(), r.published()));
    }

    @PutMapping("/{id}/clips/order")
    @Operation(summary = "Set the order of clips in a bab. Send every clip id in the bab, first to last.")
    List<RankedClip> reorder(@PathVariable long id, @Valid @RequestBody ReorderRequest r) {
        return service.reorder(id, r.clipIds());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete a bab, with the clips that are only in it; clips also in other abwab stay there. Suggestions keep the bab's name.")
    void delete(@PathVariable long id) {
        service.delete(id);
    }

    /** {@code dryRun}: delete nothing, only say how many abwab and clips would go (for the confirm dialog). */
    record DeleteManyRequest(@jakarta.validation.constraints.NotEmpty List<@jakarta.validation.constraints.NotNull Long> ids,
                             Boolean dryRun) {
    }

    @PostMapping("/delete")
    @Operation(summary = "Delete several abwab at once, each with the clips only in it (or, with dryRun, say how many would go)")
    BabService.DeleteResult deleteMany(@Valid @RequestBody DeleteManyRequest r) {
        return service.delete(r.ids(), Boolean.TRUE.equals(r.dryRun()));
    }
}

package app.subul.web.catalog;

import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import app.subul.application.catalog.BrowseService;
import app.subul.application.catalog.ClipService;
import app.subul.application.catalog.VideoService;
import app.subul.domain.DomainException;
import app.subul.domain.catalog.ClipLength;
import app.subul.domain.catalog.ClipView;
import app.subul.domain.catalog.Video;
import app.subul.web.security.CurrentUser;

@RestController
class ClipController {

    private final BrowseService browse;
    private final ClipService service;
    private final VideoService videos;

    ClipController(BrowseService browse, ClipService service, VideoService videos) {
        this.browse = browse;
        this.service = service;
        this.videos = videos;
    }

    /**
     * Give exactly one of {@code url} (the video is found or created) or {@code videoId} (an existing video).
     * startSec defaults to the time in the link (?t=75), else 0; published defaults to true. length is computed
     * from the times and the video's length; give it to choose by hand (required when it can't be computed).
     */
    record CreateClipRequest(
            @Size(max = 500) String url,
            Long videoId,
            Long sourceId,
            @PositiveOrZero Integer startSec,
            @Positive Integer endSec,
            @NotBlank @Size(max = 200) String title,
            @Size(max = 1000) String summary,
            String length,
            Boolean published,
            @NotEmpty List<@NotNull Long> babIds) {
    }

    /**
     * PUT replaces every field, so they are all required except endSec (null = to the end), summary and
     * length. A length different from the clip's is the admin's pick and is kept from then on; otherwise
     * it is computed again from the new times.
     */
    record UpdateClipRequest(
            @NotNull @PositiveOrZero Integer startSec,
            @Positive Integer endSec,
            @NotBlank @Size(max = 200) String title,
            @Size(max = 1000) String summary,
            String length,
            @NotNull Boolean published,
            @NotEmpty List<@NotNull Long> babIds) {
    }

    /** The length switch: only {@code length} changes. */
    record LengthRequest(@NotNull String length) {
    }

    /** The show/hide switch: only {@code published} changes. */
    record PublishedRequest(@NotNull Boolean published) {
    }

    // ---- Public ----

    @GetMapping("/api/v1/clips/{id}")
    @Tag(name = "Clips")
    @Operation(summary = "One published clip")
    ClipView get(@PathVariable long id) {
        return browse.publishedClip(id);
    }

    // ---- Admin ----

    @GetMapping("/api/v1/admin/clips/{id}")
    @Tag(name = "Admin: clips")
    ClipService.AdminClip adminGet(@PathVariable long id) {
        return service.get(id);
    }

    @PostMapping("/api/v1/admin/clips")
    @ResponseStatus(HttpStatus.CREATED)
    @Tag(name = "Admin: clips")
    @Operation(summary = "Add a clip directly, from a link or an existing video")
    ClipService.AdminClip create(@Valid @RequestBody CreateClipRequest r, @AuthenticationPrincipal Jwt jwt) {
        // Checked first: an unknown value must not leave a new video row behind.
        String length = ClipLength.parse(r.length(), "length");  // null: computed
        boolean hasUrl = r.url() != null && !r.url().isBlank();
        if (hasUrl == (r.videoId() != null)) {
            throw DomainException.invalid("url", "Give exactly one of url or videoId");
        }
        Video video = hasUrl ? videos.resolve(r.url(), r.sourceId()) : videos.get(r.videoId());
        // Like suggestions: a time written in the link (?t=75) is the start unless startSec is given.
        Integer startInLink = hasUrl ? VideoService.parseOrReject(r.url()).startSec() : null;
        int start = r.startSec() != null ? r.startSec() : (startInLink != null ? startInLink : 0);
        boolean published = r.published() == null || r.published();
        return service.create(video,
                new ClipService.ClipFields(start, r.endSec(), r.title(), r.summary(), length, published, r.babIds()),
                CurrentUser.id(jwt), hasUrl ? r.url() : null);
    }

    @PutMapping("/api/v1/admin/clips/{id}")
    @Tag(name = "Admin: clips")
    @Operation(summary = "Edit a clip. babIds replaces the abwab it is in; order is kept for abwab it stays in.")
    ClipService.AdminClip update(@PathVariable long id, @Valid @RequestBody UpdateClipRequest r) {
        return service.update(id,
                new ClipService.ClipFields(r.startSec(), r.endSec(), r.title(), r.summary(), r.length(),
                        r.published(), r.babIds()));
    }

    @PutMapping("/api/v1/admin/clips/{id}/published")
    @Tag(name = "Admin: clips")
    @Operation(summary = "Show or hide a clip for users. Its abwab and order are kept, so it can be switched back at any time.")
    ClipService.AdminClip setPublished(@PathVariable long id, @Valid @RequestBody PublishedRequest r) {
        return service.setPublished(id, r.published());
    }

    @PutMapping("/api/v1/admin/clips/{id}/length")
    @Tag(name = "Admin: clips")
    @Operation(summary = "Mark a clip short, medium or long. Nothing else changes.")
    ClipService.AdminClip setLength(@PathVariable long id, @Valid @RequestBody LengthRequest r) {
        return service.setLength(id, r.length());
    }

    @DeleteMapping("/api/v1/admin/clips/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Tag(name = "Admin: clips")
    @Operation(summary = "Delete a clip. Refused (409) if it came from an accepted suggestion; unpublish instead.")
    void delete(@PathVariable long id) {
        service.delete(id);
    }
}

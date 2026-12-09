package app.subul.web.submission;

import java.time.OffsetDateTime;
import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import app.subul.application.shared.Page;
import app.subul.application.submission.SubmissionService;
import app.subul.domain.submission.Submission;
import app.subul.web.security.CurrentUser;

@RestController
class SubmissionController {

    private final SubmissionService service;

    SubmissionController(SubmissionService service) {
        this.service = service;
    }

    /** A video link ({@code url}, to watch), an audio link ({@code audioUrl}, to listen to), or both; at least one. */
    record SubmitRequest(
            @Size(max = 500) String url,
            @Size(max = 500) String audioUrl,
            @NotNull Long babId,
            @PositiveOrZero Integer startSec,
            @Positive Integer endSec,
            @Size(max = 1000) String reason,  // optional: why it fits the bab
            @Size(max = 200) String title) {  // optional: the clip's title as the user would call it (N17)
    }

    /**
     * What a user sees about their own suggestion. No reviewer identity. {@code url} or {@code audioUrl} may be null;
     * {@code babId} too, once that bab was deleted (babName stays). {@code editedAt}: their last edit (doc 39).
     */
    record MySubmission(long id, String url, String audioUrl, Long babId, String babName, Integer startSec,
                        Integer endSec, String length, String reason, String status, OffsetDateTime createdAt,
                        OffsetDateTime expiresAt, String reviewNote, Long clipId, int version,
                        OffsetDateTime editedAt, String title) {

        static MySubmission of(Submission r) {
            return new MySubmission(r.id(), r.url(), r.audioUrl(), r.babId(), r.babName(), r.startSec(), r.endSec(),
                    r.length(), r.reason(), r.status(), r.createdAt(), r.expiresAt(), r.reviewNote(), r.clipId(),
                    r.version(), r.editedAt(), r.title());
        }
    }

    /** {@code url} / {@code audioUrl}: omitted keeps the user's link, "" drops it, a link replaces or adds it. */
    record AcceptRequest(Long existingClipId, @Size(max = 500) String url, @Size(max = 500) String audioUrl,
                         @Size(max = 200) String title, @Size(max = 1000) String summary,
                         @PositiveOrZero Integer startSec, @Positive Integer endSec, String length,
                         List<@NotNull Long> babIds, Long sourceId, @Size(max = 500) String note,
                         Boolean useVideoPicture, Integer version) {
    }

    /** {@code version}: the suggestion's version the admin decided on (doc 39); omitted skips the check. */
    record RejectRequest(@Size(max = 500) String note, Integer version) {
    }

    // ---- Users ----

    @PostMapping("/api/v1/submissions")
    @ResponseStatus(HttpStatus.CREATED)
    @Tag(name = "Suggestions")
    @Operation(summary = "Suggest a clip for a bab, with a video link, an audio link or both. It waits for review for a week.")
    MySubmission submit(@Valid @RequestBody SubmitRequest r, @AuthenticationPrincipal Jwt jwt) {
        return MySubmission.of(service.submit(CurrentUser.id(jwt), new SubmissionService.NewSubmission(
                r.url(), r.audioUrl(), r.babId(), r.startSec(), r.endSec(), r.reason(), r.title())));
    }

    @PutMapping("/api/v1/me/submissions/{id}")
    @Tag(name = "Suggestions")
    @Operation(summary = "Change my suggestion while it waits for review (all of it, as when sending it). 409 once reviewed or expired.")
    MySubmission edit(@PathVariable long id, @Valid @RequestBody SubmitRequest r, @AuthenticationPrincipal Jwt jwt) {
        return MySubmission.of(service.edit(CurrentUser.id(jwt), id, new SubmissionService.NewSubmission(
                r.url(), r.audioUrl(), r.babId(), r.startSec(), r.endSec(), r.reason(), r.title())));
    }

    @GetMapping("/api/v1/me/submissions")
    @Tag(name = "Suggestions")
    @Operation(summary = "My suggestions, newest first, with their status")
    Page<MySubmission> mine(@AuthenticationPrincipal Jwt jwt,
                            @RequestParam(required = false) String cursor,
                            @RequestParam(required = false) Integer limit) {
        Page<Submission> page = service.mine(CurrentUser.id(jwt), cursor, limit);
        return new Page<>(page.items().stream().map(MySubmission::of).toList(), page.nextCursor());
    }

    // ---- Admin ----

    @GetMapping("/api/v1/admin/submissions")
    @Tag(name = "Admin: suggestions")
    @Operation(summary = "Suggestions grouped by link (the video link, else the audio link). Default status=pending, soonest to expire first.")
    List<SubmissionService.ReviewGroup> queue(@RequestParam(defaultValue = "pending") String status) {
        return service.reviewQueue(status);
    }

    @GetMapping("/api/v1/admin/submissions/list")
    @Tag(name = "Admin: suggestions")
    @Operation(summary = "Suggestions in one status, newest first, one row each, with the link's picture and how many share the link (doc 39)")
    List<SubmissionService.ReviewRow> list(@RequestParam(defaultValue = "pending") String status) {
        return service.reviewList(status);
    }

    @GetMapping("/api/v1/admin/submissions/{id}")
    @Tag(name = "Admin: suggestions")
    @Operation(summary = "One suggestion to review: its picture, how many share its link, and the clips we already have from them")
    SubmissionService.ReviewItem item(@PathVariable long id) {
        return service.reviewItem(id);
    }

    record PendingCount(int pending) {
    }

    @GetMapping("/api/v1/admin/submissions/count")
    @Tag(name = "Admin: suggestions")
    @Operation(summary = "How many suggestions wait for review (pending and not expired)")
    PendingCount pendingCount() {
        return new PendingCount(service.pendingCount());
    }

    @PostMapping("/api/v1/admin/submissions/{id}/accept")
    @Tag(name = "Admin: suggestions")
    @Operation(summary = "Accept: create a clip from the suggestion, or attach it to existingClipId. The admin may add, change or drop a link.")
    Submission accept(@PathVariable long id, @Valid @RequestBody AcceptRequest r, @AuthenticationPrincipal Jwt jwt) {
        return service.accept(id, CurrentUser.id(jwt), new SubmissionService.Acceptance(
                r.existingClipId(), r.url(), r.audioUrl(), r.title(), r.summary(), r.startSec(), r.endSec(),
                r.length(), r.babIds(), r.sourceId(), r.note(), r.useVideoPicture()), r.version());
    }

    @PostMapping("/api/v1/admin/submissions/{id}/reject")
    @Tag(name = "Admin: suggestions")
    Submission reject(@PathVariable long id, @Valid @RequestBody(required = false) RejectRequest r,
                         @AuthenticationPrincipal Jwt jwt) {
        return service.reject(id, CurrentUser.id(jwt), r == null ? null : r.note(), r == null ? null : r.version());
    }
}

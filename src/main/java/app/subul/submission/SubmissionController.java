package app.subul.submission;

import java.time.OffsetDateTime;
import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import app.subul.auth.CurrentUser;
import app.subul.common.Page;
import app.subul.submission.SubmissionRepository.SubmissionRow;

@RestController
class SubmissionController {

    private final SubmissionService service;

    SubmissionController(SubmissionService service) {
        this.service = service;
    }

    record SubmitRequest(
            @NotBlank @Size(max = 500) String url,
            @NotNull Long babId,
            @PositiveOrZero Integer startSec,
            @Positive Integer endSec,
            String length,
            @NotBlank @Size(min = 10, max = 1000, message = "Tell us in a sentence or two why this clip fits the bab")
            String reason) {
    }

    /** What a user sees about their own suggestion. No reviewer identity. */
    record MySubmission(long id, String url, long babId, String babName, Integer startSec, Integer endSec,
                        String length, String reason, String status, OffsetDateTime createdAt,
                        OffsetDateTime expiresAt, String reviewNote, Long clipId) {

        static MySubmission of(SubmissionRow r) {
            return new MySubmission(r.id(), r.url(), r.babId(), r.babName(), r.startSec(), r.endSec(), r.length(),
                    r.reason(), r.status(), r.createdAt(), r.expiresAt(), r.reviewNote(), r.clipId());
        }
    }

    record AcceptRequest(Long existingClipId, @Size(max = 200) String title, @Size(max = 1000) String summary,
                         @PositiveOrZero Integer startSec, @Positive Integer endSec, String length,
                         List<@NotNull Long> babIds, Long sourceId, @Size(max = 500) String note) {
    }

    record RejectRequest(@Size(max = 500) String note) {
    }

    // ---- Users ----

    @PostMapping("/api/v1/submissions")
    @ResponseStatus(HttpStatus.CREATED)
    @Tag(name = "Suggestions")
    @Operation(summary = "Suggest a clip for a bab. It waits for review for a week.")
    MySubmission submit(@Valid @RequestBody SubmitRequest r, @AuthenticationPrincipal Jwt jwt) {
        return MySubmission.of(service.submit(CurrentUser.id(jwt),
                new SubmissionService.NewSubmission(r.url(), r.babId(), r.startSec(), r.endSec(), r.length(),
                        r.reason())));
    }

    @GetMapping("/api/v1/me/submissions")
    @Tag(name = "Suggestions")
    @Operation(summary = "My suggestions, newest first, with their status")
    Page<MySubmission> mine(@AuthenticationPrincipal Jwt jwt,
                            @RequestParam(required = false) String cursor,
                            @RequestParam(required = false) Integer limit) {
        Page<SubmissionRow> page = service.mine(CurrentUser.id(jwt), cursor, limit);
        return new Page<>(page.items().stream().map(MySubmission::of).toList(), page.nextCursor());
    }

    // ---- Admin ----

    @GetMapping("/api/v1/admin/submissions")
    @Tag(name = "Admin: suggestions")
    @Operation(summary = "Suggestions grouped by video. Default status=pending, soonest to expire first.")
    List<SubmissionService.ReviewGroup> queue(@RequestParam(defaultValue = "pending") String status) {
        return service.reviewQueue(status);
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
    @Operation(summary = "Accept: create a clip from the suggestion, or attach it to existingClipId")
    SubmissionRow accept(@PathVariable long id, @Valid @RequestBody AcceptRequest r, @AuthenticationPrincipal Jwt jwt) {
        return service.accept(id, CurrentUser.id(jwt), new SubmissionService.Acceptance(
                r.existingClipId(), r.title(), r.summary(), r.startSec(), r.endSec(), r.length(), r.babIds(),
                r.sourceId(), r.note()));
    }

    @PostMapping("/api/v1/admin/submissions/{id}/reject")
    @Tag(name = "Admin: suggestions")
    SubmissionRow reject(@PathVariable long id, @Valid @RequestBody(required = false) RejectRequest r,
                         @AuthenticationPrincipal Jwt jwt) {
        return service.reject(id, CurrentUser.id(jwt), r == null ? null : r.note());
    }
}

package app.subul.web.broadcast;

import java.time.OffsetDateTime;
import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import app.subul.application.broadcast.BroadcastService;
import app.subul.domain.broadcast.Broadcast;
import app.subul.web.security.CurrentUser;

/**
 * NEXT-TASKS N18: the admin sends one message to every user (pushed through Firebase, and shown in the app for a
 * week); the app reads the newest one for its home screen.
 */
@RestController
class BroadcastController {

    private final BroadcastService service;

    BroadcastController(BroadcastService service) {
        this.service = service;
    }

    /** {@code clipId}: optional, the clip a tap opens (it must be shown to users). */
    record SendRequest(@Size(max = 80) String title, @Size(max = 300) String body, Long clipId) {
    }

    /** For the admin: {@code pushed} false with {@code pushError} when the phones were not reached. */
    record AdminBroadcast(long id, String title, String body, Long clipId, String clipTitle, OffsetDateTime sentAt,
                          boolean pushed, String pushError) {

        static AdminBroadcast of(Broadcast b) {
            return new AdminBroadcast(b.id(), b.title(), b.body(), b.clipId(), b.clipTitle(), b.sentAt(), b.pushed(),
                    b.pushError());
        }
    }

    /** For everyone: what the home screen shows. */
    record Announcement(long id, String title, String body, Long clipId, OffsetDateTime sentAt) {

        static Announcement of(Broadcast b) {
            return new Announcement(b.id(), b.title(), b.body(), b.clipId(), b.sentAt());
        }
    }

    @PostMapping("/api/v1/admin/broadcasts")
    @ResponseStatus(HttpStatus.CREATED)
    @Tag(name = "Admin: broadcasts")
    @Operation(summary = "Send a notification to every user (and show it in the app for a week). 429 past the daily limit.")
    AdminBroadcast send(@Valid @RequestBody SendRequest r, @AuthenticationPrincipal Jwt jwt) {
        return AdminBroadcast.of(service.send(CurrentUser.id(jwt),
                new BroadcastService.NewBroadcast(r.title(), r.body(), r.clipId())));
    }

    @GetMapping("/api/v1/admin/broadcasts")
    @Tag(name = "Admin: broadcasts")
    @Operation(summary = "The broadcasts sent, newest first, with whether the phones were reached")
    List<AdminBroadcast> recent() {
        return service.recent().stream().map(AdminBroadcast::of).toList();
    }

    @GetMapping("/api/v1/announcement")
    @Tag(name = "Public")
    @Operation(summary = "The newest broadcast of the last week, for the home screen; 204 when there is none")
    ResponseEntity<Announcement> announcement() {
        return service.announcement()
                .map(b -> ResponseEntity.ok(Announcement.of(b)))
                .orElseGet(() -> ResponseEntity.noContent().build());
    }
}

package app.subul.web.notification;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import app.subul.application.notification.PushDeviceService;
import app.subul.web.security.CurrentUser;

/**
 * NEXT-TASKS N19: a signed-in phone registers its Firebase token for personal notifications («تنبيهات حسابي»), and
 * removes it when the switch goes off or the user signs out. The token goes in the body, never in the address.
 */
@RestController
@Tag(name = "Account")
class PushDeviceController {

    private final PushDeviceService service;

    PushDeviceController(PushDeviceService service) {
        this.service = service;
    }

    /** {@code platform}: android or ios. */
    record Device(@Size(max = 4096) String token, String platform) {
    }

    record Token(@Size(max = 4096) String token) {
    }

    @PutMapping("/api/v1/me/push-device")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "This phone gets my personal notifications (a suggestion accepted; admins: a new suggestion)")
    void register(@Valid @RequestBody Device d, @AuthenticationPrincipal Jwt jwt) {
        service.register(CurrentUser.id(jwt), d.token(), d.platform());
    }

    @PostMapping("/api/v1/me/push-device/delete")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "This phone no longer gets my personal notifications (switched off, or signing out)")
    void unregister(@Valid @RequestBody Token t, @AuthenticationPrincipal Jwt jwt) {
        service.unregister(CurrentUser.id(jwt), t.token());
    }
}

package app.subul.auth;

import java.time.Instant;
import java.util.Locale;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import app.subul.auth.UserRepository.UserRow;
import app.subul.common.ApiException;
import app.subul.config.AppProperties;

@RestController
@Tag(name = "Auth")
class AuthController {

    private final IdTokenVerifier verifier;
    private final UserRepository users;
    private final TokenService tokens;
    private final AppProperties.Auth config;

    AuthController(IdTokenVerifier verifier, UserRepository users, TokenService tokens, AppProperties props) {
        this.verifier = verifier;
        this.users = users;
        this.tokens = tokens;
        this.config = props.auth();
    }

    record GoogleLogin(@NotBlank String idToken) {
    }

    /** Apple sends the person's name only to the app, and only on first sign-in; the app forwards it. */
    record AppleLogin(@NotBlank String idToken, @Size(max = 100) String displayName) {
    }

    record DevLogin(@NotBlank @Size(max = 100) String name, boolean admin) {
    }

    /** {@code displayName} is never null: see {@link DisplayNames}. */
    record Me(long id, String displayName, String email, String role) {

        static Me of(UserRow u) {
            return new Me(u.id(), DisplayNames.of(u.displayName(), u.email()), u.email(), u.role());
        }
    }

    record LoginResponse(String accessToken, Instant expiresAt, Me user) {
    }

    @PostMapping("/api/v1/auth/google")
    @Operation(summary = "Exchange a Google ID token for a Subul access token")
    LoginResponse google(@Valid @RequestBody GoogleLogin r) {
        IdTokenVerifier.Identity id = verifier.verifyGoogle(r.idToken());
        return login("google", id.subject(), id.name(), id.email());
    }

    @PostMapping("/api/v1/auth/apple")
    @Operation(summary = "Exchange an Apple ID token for a Subul access token")
    LoginResponse apple(@Valid @RequestBody AppleLogin r) {
        IdTokenVerifier.Identity id = verifier.verifyApple(r.idToken());
        String fromApp = DisplayNames.clean(r.displayName());
        String name = fromApp != null ? fromApp : id.name();
        return login("apple", id.subject(), name, id.email());
    }

    @PostMapping("/api/v1/auth/dev")
    @Operation(summary = "DEV ONLY: get a token without Google/Apple. Disabled unless app.auth.dev-login-enabled=true.")
    LoginResponse dev(@Valid @RequestBody DevLogin r) {
        if (!config.devLoginEnabled()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Not found");
        }
        String subject = r.name().strip().toLowerCase(Locale.ROOT);
        UserRow user = users.upsertOnLogin("dev", subject, r.name().strip(), null, r.admin());
        TokenService.IssuedToken token = tokens.issue(user);
        return new LoginResponse(token.accessToken(), token.expiresAt(), Me.of(user));
    }

    @GetMapping("/api/v1/me")
    @Operation(summary = "The signed-in user")
    Me me(@AuthenticationPrincipal Jwt jwt) {
        return users.findById(CurrentUser.id(jwt)).map(Me::of)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "User no longer exists"));
    }

    @DeleteMapping("/api/v1/me")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete my account and my suggestions. Clips accepted from them stay, unlinked. "
            + "The token stops working at once.")
    void deleteMe(@AuthenticationPrincipal Jwt jwt) {
        // A token of an already deleted user never gets here: UserRoles rejects it with 401.
        users.delete(CurrentUser.id(jwt));
    }

    private LoginResponse login(String provider, String subject, String name, String email) {
        boolean admin = email != null && config.adminEmails().stream()
                .anyMatch(a -> a != null && a.strip().equalsIgnoreCase(email));
        UserRow user = users.upsertOnLogin(provider, subject, DisplayNames.clean(name), email, admin);
        TokenService.IssuedToken token = tokens.issue(user);
        return new LoginResponse(token.accessToken(), token.expiresAt(), Me.of(user));
    }
}

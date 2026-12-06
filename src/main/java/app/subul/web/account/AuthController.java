package app.subul.web.account;

import java.time.Instant;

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

import app.subul.application.account.AccountService;
import app.subul.domain.account.DisplayNames;
import app.subul.domain.account.User;
import app.subul.web.security.CurrentUser;

@RestController
@Tag(name = "Auth")
class AuthController {

    private final AccountService accounts;

    AuthController(AccountService accounts) {
        this.accounts = accounts;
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

        static Me of(User u) {
            return new Me(u.id(), DisplayNames.of(u.displayName(), u.email()), u.email(), u.role());
        }
    }

    record LoginResponse(String accessToken, Instant expiresAt, Me user) {

        static LoginResponse of(AccountService.SignedIn s) {
            return new LoginResponse(s.accessToken(), s.expiresAt(), Me.of(s.user()));
        }
    }

    @PostMapping("/api/v1/auth/google")
    @Operation(summary = "Exchange a Google ID token for a Subul access token")
    LoginResponse google(@Valid @RequestBody GoogleLogin r) {
        return LoginResponse.of(accounts.signInWithGoogle(r.idToken()));
    }

    @PostMapping("/api/v1/auth/apple")
    @Operation(summary = "Exchange an Apple ID token for a Subul access token")
    LoginResponse apple(@Valid @RequestBody AppleLogin r) {
        return LoginResponse.of(accounts.signInWithApple(r.idToken(), r.displayName()));
    }

    @PostMapping("/api/v1/auth/dev")
    @Operation(summary = "DEV ONLY: get a token without Google/Apple. Disabled unless app.auth.dev-login-enabled=true.")
    LoginResponse dev(@Valid @RequestBody DevLogin r) {
        return LoginResponse.of(accounts.devSignIn(r.name(), r.admin()));
    }

    @GetMapping("/api/v1/me")
    @Operation(summary = "The signed-in user")
    Me me(@AuthenticationPrincipal Jwt jwt) {
        return Me.of(accounts.me(CurrentUser.id(jwt)));
    }

    @DeleteMapping("/api/v1/me")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete my account and my suggestions. Clips accepted from them stay, unlinked. "
            + "The token stops working at once.")
    void deleteMe(@AuthenticationPrincipal Jwt jwt) {
        // A token of an already deleted user never gets here: UserRoles rejects it with 401.
        accounts.delete(CurrentUser.id(jwt));
    }
}

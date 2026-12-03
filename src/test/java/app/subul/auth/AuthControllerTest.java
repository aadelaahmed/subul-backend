package app.subul.auth;

import static app.subul.TestFixtures.assertApiError;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import app.subul.TestFixtures;
import app.subul.config.AppProperties;

/** Sign-in decisions that don't need a server: admin bootstrap by email and the dev-login switch. */
class AuthControllerTest {

    final IdTokenVerifier verifier = mock(IdTokenVerifier.class);
    final UserRepository users = mock(UserRepository.class);
    final TokenService tokens = mock(TokenService.class);

    AuthController controller(List<String> adminEmails, boolean devLogin) {
        AppProperties props = new AppProperties(
                new AppProperties.Auth(TestFixtures.SECRET, Duration.ofDays(14), List.of(), List.of(), adminEmails, devLogin),
                TestFixtures.props().submissions(), TestFixtures.props().youtube(), TestFixtures.props().videos());
        when(users.upsertOnLogin(anyString(), anyString(), any(), any(), anyBoolean()))
                .thenReturn(new UserRepository.UserRow(1, "google", "Ali", "ali@example.com", "user"));
        when(tokens.issue(any())).thenReturn(new TokenService.IssuedToken("tok", Instant.now()));
        return new AuthController(verifier, users, tokens, props);
    }

    @Test
    void verifiedAdminEmailBecomesAdminCaseInsensitively() {
        when(verifier.verifyGoogle("id")).thenReturn(new IdTokenVerifier.Identity("g-1", "Admin@Example.com", "A"));
        controller(List.of(" admin@example.com "), false).google(new AuthController.GoogleLogin("id"));
        verify(users).upsertOnLogin("google", "g-1", "A", "Admin@Example.com", true);
    }

    @Test
    void otherEmailsAndMissingEmailsStayUsers() {
        when(verifier.verifyGoogle("id")).thenReturn(new IdTokenVerifier.Identity("g-2", "ali@example.com", "Ali"));
        when(verifier.verifyApple("id")).thenReturn(new IdTokenVerifier.Identity("a-1", null, null));
        AuthController c = controller(List.of("admin@example.com"), false);

        c.google(new AuthController.GoogleLogin("id"));
        c.apple(new AuthController.AppleLogin("id", "  Omar  "));

        verify(users).upsertOnLogin("google", "g-2", "Ali", "ali@example.com", false);
        verify(users).upsertOnLogin("apple", "a-1", "Omar", null, false);
    }

    @Test
    void loginReturnsOurToken() {
        when(verifier.verifyGoogle("id")).thenReturn(new IdTokenVerifier.Identity("g-2", null, "Ali"));
        AuthController.LoginResponse r = controller(List.of(), false).google(new AuthController.GoogleLogin("id"));
        assertThat(r.accessToken()).isEqualTo("tok");
        assertThat(r.user().id()).isEqualTo(1);
    }

    @Test
    void aMissingOrBlankNameIsStoredAsNullAndShownWithAFallback() {
        when(verifier.verifyGoogle("id")).thenReturn(new IdTokenVerifier.Identity("g-3", null, "   "));
        AuthController c = controller(List.of(), false);
        when(users.upsertOnLogin(anyString(), anyString(), any(), any(), anyBoolean()))
                .thenReturn(new UserRepository.UserRow(3, "google", null, null, "user"));

        AuthController.LoginResponse r = c.google(new AuthController.GoogleLogin("id"));

        verify(users).upsertOnLogin("google", "g-3", null, null, false);
        assertThat(r.user().displayName()).isEqualTo(DisplayNames.FALLBACK);
    }

    @Test
    void meFallsBackToTheEmailLocalPart() {
        AuthController c = controller(List.of(), false);
        when(users.upsertOnLogin(anyString(), anyString(), any(), any(), anyBoolean()))
                .thenReturn(new UserRepository.UserRow(4, "google", "", "sara@example.com", "user"));
        when(verifier.verifyGoogle("id")).thenReturn(new IdTokenVerifier.Identity("g-4", "sara@example.com", null));

        assertThat(c.google(new AuthController.GoogleLogin("id")).user().displayName()).isEqualTo("sara");
    }

    @Test
    void devLoginIsHiddenUnlessEnabled() {
        assertApiError(() -> controller(List.of(), false).dev(new AuthController.DevLogin("Ali", true)), HttpStatus.NOT_FOUND);
    }

    @Test
    void devLoginUsesTheLowercasedNameAsIdentity() {
        controller(List.of(), true).dev(new AuthController.DevLogin("  Ali  ", true));
        verify(users).upsertOnLogin(eq("dev"), eq("ali"), eq("Ali"), eq(null), eq(true));
    }
}

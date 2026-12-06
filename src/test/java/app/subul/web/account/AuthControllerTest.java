package app.subul.web.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;

import org.junit.jupiter.api.Test;

import app.subul.application.account.AccountService;
import app.subul.domain.account.DisplayNames;
import app.subul.domain.account.User;

/** What the app is sent after signing in: the name is never empty, whatever the provider gave us. */
class AuthControllerTest {

    final AccountService accounts = mock(AccountService.class);
    final AuthController controller = new AuthController(accounts);

    AuthController.LoginResponse signInAs(User user) {
        when(accounts.signInWithGoogle("id")).thenReturn(new AccountService.SignedIn("tok", Instant.now(), user));
        return controller.google(new AuthController.GoogleLogin("id"));
    }

    @Test
    void aMissingNameIsShownWithAFallback() {
        AuthController.LoginResponse r = signInAs(new User(3, "google", null, null, "user"));
        assertThat(r.accessToken()).isEqualTo("tok");
        assertThat(r.user().displayName()).isEqualTo(DisplayNames.FALLBACK);
    }

    @Test
    void aBlankNameFallsBackToTheEmailLocalPart() {
        assertThat(signInAs(new User(4, "google", "", "sara@example.com", "user")).user().displayName()).isEqualTo("sara");
    }
}

package app.subul.application.account;

import static app.subul.TestFixtures.assertDomainError;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import app.subul.domain.DomainException.Reason;
import app.subul.domain.account.User;

/** Sign-in decisions that don't need a server: admin bootstrap by email, names, and the dev-login switch. */
class AccountServiceTest {

    final IdentityVerifier verifier = mock(IdentityVerifier.class);
    final UserRepository users = mock(UserRepository.class);
    final TokenIssuer tokens = mock(TokenIssuer.class);

    AccountService service(List<String> adminEmails, boolean devLogin) {
        when(users.upsertOnLogin(anyString(), anyString(), any(), any(), anyBoolean()))
                .thenReturn(new User(1, "google", "Ali", "ali@example.com", "user"));
        when(tokens.issue(any())).thenReturn(new TokenIssuer.IssuedToken("tok", Instant.now()));
        return new AccountService(verifier, users, tokens, new AccountSettings(adminEmails, devLogin));
    }

    @Test
    void verifiedAdminEmailBecomesAdminCaseInsensitively() {
        when(verifier.verifyGoogle("id")).thenReturn(new IdentityVerifier.Identity("g-1", "Admin@Example.com", "A"));
        service(List.of(" admin@example.com "), false).signInWithGoogle("id");
        verify(users).upsertOnLogin("google", "g-1", "A", "Admin@Example.com", true);
    }

    @Test
    void otherEmailsAndMissingEmailsStayUsers() {
        when(verifier.verifyGoogle("id")).thenReturn(new IdentityVerifier.Identity("g-2", "ali@example.com", "Ali"));
        when(verifier.verifyApple("id")).thenReturn(new IdentityVerifier.Identity("a-1", null, null));
        AccountService s = service(List.of("admin@example.com"), false);

        s.signInWithGoogle("id");
        s.signInWithApple("id", "  Omar  ");

        verify(users).upsertOnLogin("google", "g-2", "Ali", "ali@example.com", false);
        verify(users).upsertOnLogin("apple", "a-1", "Omar", null, false);
    }

    @Test
    void appleUsesTheProviderNameWhenTheAppSendsNone() {
        when(verifier.verifyApple("id")).thenReturn(new IdentityVerifier.Identity("a-2", null, "Huda"));
        service(List.of(), false).signInWithApple("id", "   ");
        verify(users).upsertOnLogin("apple", "a-2", "Huda", null, false);
    }

    @Test
    void signInReturnsOurTokenAndTheUser() {
        when(verifier.verifyGoogle("id")).thenReturn(new IdentityVerifier.Identity("g-2", null, "Ali"));
        AccountService.SignedIn r = service(List.of(), false).signInWithGoogle("id");
        assertThat(r.accessToken()).isEqualTo("tok");
        assertThat(r.user().id()).isEqualTo(1);
    }

    @Test
    void aMissingOrBlankNameIsStoredAsNull() {
        when(verifier.verifyGoogle("id")).thenReturn(new IdentityVerifier.Identity("g-3", null, "   "));
        service(List.of(), false).signInWithGoogle("id");
        verify(users).upsertOnLogin("google", "g-3", null, null, false);
    }

    @Test
    void devLoginIsHiddenUnlessEnabled() {
        assertDomainError(() -> service(List.of(), false).devSignIn("Ali", true), Reason.NOT_FOUND);
    }

    @Test
    void devLoginUsesTheLowercasedNameAsIdentity() {
        service(List.of(), true).devSignIn("  Ali  ", true);
        verify(users).upsertOnLogin(eq("dev"), eq("ali"), eq("Ali"), eq(null), eq(true));
    }

    @Test
    void aDeletedAccountIsNoLongerSignedIn() {
        when(users.findById(9)).thenReturn(Optional.empty());
        assertDomainError(() -> service(List.of(), false).me(9), Reason.UNAUTHENTICATED);
    }
}

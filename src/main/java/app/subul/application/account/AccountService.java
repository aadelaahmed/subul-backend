package app.subul.application.account;

import java.time.Instant;
import java.util.Locale;
import java.util.Optional;

import org.springframework.stereotype.Service;

import app.subul.application.account.IdentityVerifier.Identity;
import app.subul.domain.DomainException;
import app.subul.domain.account.DisplayNames;
import app.subul.domain.account.User;

/**
 * Signing in and the signed-in user's own account. A verified email listed in {@code app.auth.admin-emails}
 * becomes admin on sign-in (never the other way: demoting is a deliberate database change).
 */
@Service
public class AccountService {

    private final IdentityVerifier verifier;
    private final UserRepository users;
    private final TokenIssuer tokens;
    private final AccountSettings settings;

    public AccountService(IdentityVerifier verifier, UserRepository users, TokenIssuer tokens,
                          AccountSettings settings) {
        this.verifier = verifier;
        this.users = users;
        this.tokens = tokens;
        this.settings = settings;
    }

    /** Our access token for the user who just signed in. */
    public record SignedIn(String accessToken, Instant expiresAt, User user) {
    }

    public SignedIn signInWithGoogle(String idToken) {
        Identity id = verifier.verifyGoogle(idToken);
        return signIn("google", id.subject(), id.name(), id.email());
    }

    /** Apple sends the person's name only to the app, and only on first sign-in; the app forwards it. */
    public SignedIn signInWithApple(String idToken, String nameFromApp) {
        Identity id = verifier.verifyApple(idToken);
        String fromApp = DisplayNames.clean(nameFromApp);
        return signIn("apple", id.subject(), fromApp != null ? fromApp : id.name(), id.email());
    }

    /** DEV ONLY: a token without Google or Apple. Answers 404 unless {@code app.auth.dev-login-enabled}. */
    public SignedIn devSignIn(String name, boolean admin) {
        if (!settings.devLoginEnabled()) {
            throw new DomainException(DomainException.Reason.NOT_FOUND, "Not found");
        }
        String subject = name.strip().toLowerCase(Locale.ROOT);
        return signedIn(users.upsertOnLogin("dev", subject, name.strip(), null, admin));
    }

    /** The signed-in user; 401 when the account was deleted while the token still lives. */
    public User me(long userId) {
        return users.findById(userId).orElseThrow(() -> DomainException.unauthenticated("User no longer exists"));
    }

    /** For checking a token's user on every signed-in request. */
    public Optional<User> find(long userId) {
        return users.findById(userId);
    }

    /** Deletes the account and its suggestions. Clips accepted from them stay, unlinked. */
    public void delete(long userId) {
        users.delete(userId);
    }

    private SignedIn signIn(String provider, String subject, String name, String email) {
        boolean admin = email != null && settings.adminEmails().stream()
                .anyMatch(a -> a != null && a.strip().equalsIgnoreCase(email));
        return signedIn(users.upsertOnLogin(provider, subject, DisplayNames.clean(name), email, admin));
    }

    private SignedIn signedIn(User user) {
        TokenIssuer.IssuedToken token = tokens.issue(user);
        return new SignedIn(token.accessToken(), token.expiresAt(), user);
    }
}

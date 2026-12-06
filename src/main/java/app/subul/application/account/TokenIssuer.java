package app.subul.application.account;

import java.time.Instant;

import app.subul.domain.account.User;

/** Port: issues our own access tokens. Implemented by {@code infrastructure.auth.JwtTokenIssuer}. */
public interface TokenIssuer {

    record IssuedToken(String accessToken, Instant expiresAt) {
    }

    IssuedToken issue(User user);
}

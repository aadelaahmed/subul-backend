package app.subul.web.security;

import org.springframework.security.oauth2.jwt.Jwt;

import app.subul.domain.DomainException;

/** Reads our user id from the JWT subject. */
public final class CurrentUser {

    private CurrentUser() {
    }

    public static long id(Jwt jwt) {
        if (jwt == null) {
            throw DomainException.unauthenticated("Sign in required");
        }
        return Long.parseLong(jwt.getSubject());
    }
}

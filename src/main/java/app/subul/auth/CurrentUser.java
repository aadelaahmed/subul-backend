package app.subul.auth;

import org.springframework.security.oauth2.jwt.Jwt;

import app.subul.common.ApiException;

/** Reads our user id from the JWT subject. */
public final class CurrentUser {

    private CurrentUser() {
    }

    public static long id(Jwt jwt) {
        if (jwt == null) {
            throw new ApiException(org.springframework.http.HttpStatus.UNAUTHORIZED, "Sign in required");
        }
        return Long.parseLong(jwt.getSubject());
    }
}

package app.subul.web.security;

import java.util.ArrayList;
import java.util.List;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import app.subul.application.account.AccountService;
import app.subul.domain.account.User;

/**
 * Turns a valid access token into the user's current authorities, read from the database on every
 * signed-in request (one primary-key lookup; public reads never get here).
 * <p>
 * The token's own "roles" claim is not trusted for authorization: a token lives 14 days, and an admin
 * who is demoted or deleted in that time must lose access at once. A deleted user's token is rejected
 * with 401, like an expired one.
 */
public class UserRoles implements Converter<Jwt, AbstractAuthenticationToken> {

    private final AccountService accounts;

    public UserRoles(AccountService accounts) {
        this.accounts = accounts;
    }

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        long id;
        try {
            id = Long.parseLong(jwt.getSubject());
        } catch (NumberFormatException e) {
            throw new InvalidBearerTokenException("Token subject is not a user id");
        }
        User user = accounts.find(id)
                .orElseThrow(() -> new InvalidBearerTokenException("User no longer exists"));
        return new JwtAuthenticationToken(jwt, authorities(user.role()), jwt.getSubject());
    }

    /** Every user is ROLE_USER; role "admin" (any case) adds ROLE_ADMIN. */
    static List<GrantedAuthority> authorities(String role) {
        List<GrantedAuthority> result = new ArrayList<>();
        result.add(new SimpleGrantedAuthority("ROLE_USER"));
        if ("admin".equalsIgnoreCase(role)) {
            result.add(new SimpleGrantedAuthority("ROLE_ADMIN"));
        }
        return result;
    }
}

package app.subul.web.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;

import app.subul.application.account.AccountService;
import app.subul.domain.account.User;

/** Authorities come from the database, not from the token's "roles" claim (audit P1-1). */
class UserRolesTest {

    final AccountService accounts = mock(AccountService.class);
    final UserRoles roles = new UserRoles(accounts);

    static Jwt token(String subject, String... claimedRoles) {
        return Jwt.withTokenValue("t").header("alg", "HS256").subject(subject)
                .claim("roles", java.util.List.of(claimedRoles)).build();
    }

    static java.util.List<String> names(java.util.Collection<? extends GrantedAuthority> authorities) {
        return authorities.stream().map(GrantedAuthority::getAuthority).toList();
    }

    @Test
    void anAdminInTheDatabaseIsAdmin() {
        when(accounts.find(7)).thenReturn(Optional.of(new User(7, "dev", "A", null, "admin")));
        assertThat(names(roles.convert(token("7", "USER")).getAuthorities())).containsExactly("ROLE_USER", "ROLE_ADMIN");
    }

    @Test
    void aTokenClaimingAdminForANormalUserIsNotTrusted() {
        when(accounts.find(8)).thenReturn(Optional.of(new User(8, "google", "U", null, "user")));
        assertThat(names(roles.convert(token("8", "USER", "ADMIN")).getAuthorities())).containsExactly("ROLE_USER");
    }

    @Test
    void aDeletedUsersTokenIsRejected() {
        when(accounts.find(9)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> roles.convert(token("9", "USER", "ADMIN")))
                .isInstanceOf(InvalidBearerTokenException.class);
    }

    @Test
    void aSubjectThatIsNotAnIdIsRejected() {
        assertThatThrownBy(() -> roles.convert(token("not-a-number"))).isInstanceOf(InvalidBearerTokenException.class);
    }

    @Test
    void theNameOfThePrincipalIsTheUserId() {
        when(accounts.find(7)).thenReturn(Optional.of(new User(7, "dev", "A", null, "ADMIN")));
        var auth = roles.convert(token("7"));
        assertThat(auth.getName()).isEqualTo("7");
        assertThat(names(auth.getAuthorities())).contains("ROLE_ADMIN"); // role compared case-insensitively
    }
}
